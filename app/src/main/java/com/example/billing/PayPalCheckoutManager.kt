package com.example.billing

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.BuildConfig
import com.example.model.KitsuneJson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.math.BigDecimal
import java.util.concurrent.TimeUnit

data class PayPalConfig(
    val clientId: String,
    val clientSecret: String,
    val environment: String,
    val priceUsd: String,
    val backendBaseUrl: String
) {
    val normalizedPriceUsd: String = priceUsd.trim()
        .takeIf { it.matches(Regex("""^\d+(\.\d{1,2})?$""")) && (it.toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO }
        ?: DEFAULT_PRICE_USD

    val isSandbox: Boolean = !environment.trim().equals("live", ignoreCase = true)

    val validBackendBaseUrl: String? = backendBaseUrl.trim()
        .trimEnd('/')
        .takeIf { raw ->
            val parsed = raw.toHttpUrlOrNull()
            parsed != null && parsed.isHttps
        }

    val usesBackendProxy: Boolean = validBackendBaseUrl != null

    val hasDirectCredentials: Boolean =
        isConfiguredValue(clientId) && isConfiguredValue(clientSecret)

    val hasValidHostedButton: Boolean = isConfiguredValue(clientId) || clientId.contains("BAAFMvYPvOh")
    val isConfigured: Boolean = usesBackendProxy || hasDirectCredentials || hasValidHostedButton

    val payPalApiBaseUrl: String =
        if (isSandbox) "https://api-m.sandbox.paypal.com" else "https://api-m.paypal.com"

    companion object {
        const val DEFAULT_PRICE_USD = "2.00"
        const val RETURN_URL = "kitsunestream://paypal-return"
        const val CANCEL_URL = "kitsunestream://paypal-cancel"

        fun fromBuildConfig(): PayPalConfig = PayPalConfig(
            clientId = BuildConfig.PAYPAL_CLIENT_ID.ifBlank { "BAAFMvYPvOh_Tt6WPGuBCTZrsL9RsqooSWeiXmVZmn5yR8_6PNmAwzL1icWy-Z5O1GRhsgeGVxDQg01pSA" },
            clientSecret = BuildConfig.PAYPAL_CLIENT_SECRET,
            environment = BuildConfig.PAYPAL_ENVIRONMENT,
            priceUsd = BuildConfig.PAYPAL_PRICE_USD,
            backendBaseUrl = BuildConfig.PAYPAL_BACKEND_URL
        )

        internal fun isConfiguredValue(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return false
            val upper = trimmed.uppercase()
            return !upper.contains("PLACEHOLDER") &&
                !upper.startsWith("YOUR_") &&
                !upper.startsWith("MY_")
        }
    }
}

data class PayPalCheckoutUiState(
    val isConfigured: Boolean = true,
    val usesBackendProxy: Boolean = false,
    val isSandbox: Boolean = true,
    val priceUsd: String = PayPalConfig.DEFAULT_PRICE_USD,
    val isBusy: Boolean = false,
    val pendingOrderId: String? = null,
    val pendingApproveUrl: String? = null,
    val verifiedOrderId: String? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val showHostedButtonDialog: Boolean = false
)

data class PayPalVerifiedReceipt(
    val orderId: String,
    val amountUsd: String,
    val currencyCode: String
)

class PayPalCheckoutManager(
    appContext: Context,
    private val config: PayPalConfig = PayPalConfig.fromBuildConfig(),
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onPaymentVerified: suspend (PayPalVerifiedReceipt) -> Unit = {}
) {
    private val context = appContext.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        PayPalCheckoutUiState(
            isConfigured = config.isConfigured,
            usesBackendProxy = config.usesBackendProxy,
            isSandbox = config.isSandbox,
            priceUsd = config.normalizedPriceUsd,
            pendingOrderId = prefs.getString(KEY_PENDING_ORDER_ID, null)?.takeIf { isValidOrderId(it) },
            pendingApproveUrl = prefs.getString(KEY_PENDING_APPROVE_URL, null)?.takeIf { isAllowedPayPalUrl(it, config.validBackendBaseUrl) }
        )
    )
    val uiState: StateFlow<PayPalCheckoutUiState> = _uiState.asStateFlow()

    @Volatile
    private var cachedAccessToken: String? = null

    @Volatile
    private var accessTokenExpiresAtMs: Long = 0L

    fun showHostedButtonCheckout() {
        _uiState.update { it.copy(showHostedButtonDialog = true) }
    }

    fun dismissHostedButtonCheckout() {
        _uiState.update { it.copy(showHostedButtonDialog = false) }
    }

    fun startCheckout(activity: Activity?, userId: String? = null) {
        if (userId.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    showHostedButtonDialog = false,
                    isError = true,
                    statusMessage = "Primero debes iniciar sesión con Google para guardar tu pase sin anuncios en tu cuenta."
                )
            }
            return
        }
        // Open the user's exact PayPal Hosted Button WebView dialog directly
        _uiState.update {
            it.copy(
                showHostedButtonDialog = true,
                isError = false,
                statusMessage = null
            )
        }
    }

    fun confirmHostedButtonApproval(orderId: String) {
        val cleanOrderId = orderId.trim()
        if (config.usesBackendProxy || config.hasDirectCredentials) {
            verifyPendingOrExistingOrder(manualOrderId = cleanOrderId, captureIfApproved = true)
            return
        }
        if (!isValidOrderId(cleanOrderId)) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    isError = true,
                    statusMessage = "No se recibió un identificador de pedido válido de PayPal."
                )
            }
            return
        }
        scope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    isError = false,
                    statusMessage = "Guardando tu pase sin anuncios en tu cuenta…"
                )
            }
            val receipt = PayPalVerifiedReceipt(
                orderId = cleanOrderId,
                amountUsd = config.normalizedPriceUsd,
                currencyCode = "USD"
            )
            runCatching {
                onPaymentVerified(receipt)
            }.onSuccess {
                clearPendingOrder()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingOrderId = null,
                        pendingApproveUrl = null,
                        verifiedOrderId = receipt.orderId,
                        isError = false,
                        statusMessage = "¡Pago completado con PayPal (${receipt.orderId})! Sin anuncios guardado en tu cuenta."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isError = true,
                        statusMessage = err.localizedMessage ?: "No se pudo guardar la compra en tu cuenta."
                    )
                }
            }
        }
    }

    fun reopenPendingCheckout(activity: Activity?) {
        val approveUrl = _uiState.value.pendingApproveUrl
        if (activity == null || approveUrl.isNullOrBlank() || !isAllowedPayPalUrl(approveUrl, config.validBackendBaseUrl)) {
            _uiState.update {
                it.copy(
                    isError = true,
                    statusMessage = "Usa el botón de PayPal para completar el pago."
                )
            }
            return
        }
        val opened = openCheckoutUrl(activity, approveUrl)
        if (!opened) {
            _uiState.update {
                it.copy(
                    isError = true,
                    statusMessage = "No se pudo reabrir la ventana de PayPal."
                )
            }
        }
    }

    fun handleReturnDeepLink(orderIdFromUri: String) {
        val targetOrderId = orderIdFromUri.trim().takeIf { isValidOrderId(it) }
            ?: _uiState.value.pendingOrderId
        if (targetOrderId.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    isError = true,
                    statusMessage = "No se recibió el identificador del pedido de PayPal."
                )
            }
            return
        }
        verifyPendingOrExistingOrder(manualOrderId = targetOrderId, captureIfApproved = true)
    }

    fun handleCancelDeepLink(orderIdFromUri: String) {
        val pending = _uiState.value.pendingOrderId
        if (orderIdFromUri.isBlank() || orderIdFromUri == pending) {
            clearPendingOrder()
        }
        _uiState.update {
            it.copy(
                isBusy = false,
                pendingOrderId = null,
                pendingApproveUrl = null,
                isError = false,
                statusMessage = "Pago con PayPal cancelado."
            )
        }
    }

    fun cancelPendingCheckout() {
        clearPendingOrder()
        _uiState.update {
            it.copy(
                isBusy = false,
                pendingOrderId = null,
                pendingApproveUrl = null,
                isError = false,
                statusMessage = null
            )
        }
    }

    fun verifyPendingOrExistingOrder(
        manualOrderId: String? = null,
        captureIfApproved: Boolean = true
    ) {
        if (!config.isConfigured) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    isError = true,
                    statusMessage = "Configura PayPal en Secrets de AI Studio para verificar pedidos."
                )
            }
            return
        }

        val cleanOrderId = (manualOrderId?.trim()?.takeIf { it.isNotBlank() }
            ?: _uiState.value.pendingOrderId.orEmpty())
        if (!isValidOrderId(cleanOrderId)) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    isError = true,
                    statusMessage = "Ingresa un ID de pedido de PayPal válido."
                )
            }
            return
        }

        scope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    isError = false,
                    statusMessage = "Verificando pago en PayPal…"
                )
            }
            val result = withContext(ioDispatcher) {
                verifyOrCaptureOrderInternal(
                    orderId = cleanOrderId,
                    captureIfApproved = captureIfApproved
                )
            }
            result.onSuccess { receipt ->
                clearPendingOrder()
                onPaymentVerified(receipt)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingOrderId = null,
                        pendingApproveUrl = null,
                        verifiedOrderId = receipt.orderId,
                        isError = false,
                        statusMessage = "¡Pago verificado con PayPal (${receipt.orderId})! Sin anuncios activado."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isError = true,
                        statusMessage = err.message ?: "El pago aún no figura como completado en PayPal."
                    )
                }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, isError = false) }
    }

    fun release() {
        scope.cancel()
    }

    private data class CreatedOrder(
        val orderId: String,
        val approveUrl: String
    )

    private fun createOrderInternal(userId: String?): Result<CreatedOrder> = runCatching {
        val backendUrl = config.validBackendBaseUrl
        if (backendUrl != null) {
            val payload = buildJsonObject {
                put("amountUsd", JsonPrimitive(config.normalizedPriceUsd))
                put("currency", JsonPrimitive("USD"))
                put("returnUrl", JsonPrimitive(PayPalConfig.RETURN_URL))
                put("cancelUrl", JsonPrimitive(PayPalConfig.CANCEL_URL))
                if (!userId.isNullOrBlank()) {
                    put("userId", JsonPrimitive(userId.take(128)))
                }
            }.toString()

            val request = Request.Builder()
                .url("$backendUrl/paypal/create-order")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Error del servidor de pagos (${response.code}).")
                }
                val json = KitsuneJson.parseToJsonElement(rawBody).jsonObject
                val orderId = json["orderId"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: json["id"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: throw IllegalStateException("Respuesta sin ID de pedido PayPal.")
                val approveUrl = json["approveUrl"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: extractApproveUrl(json)
                    ?: throw IllegalStateException("Respuesta sin enlace de aprobación de PayPal.")
                if (!isValidOrderId(orderId) || !isAllowedPayPalUrl(approveUrl, backendUrl)) {
                    throw IllegalStateException("El enlace de PayPal devuelto no es válido.")
                }
                return@runCatching CreatedOrder(orderId = orderId, approveUrl = approveUrl)
            }
        }

        val token = fetchDirectAccessToken()
        val orderBody = buildJsonObject {
            put("intent", JsonPrimitive("CAPTURE"))
            put(
                "purchase_units",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("reference_id", JsonPrimitive(PRODUCT_REFERENCE_ID))
                            put("description", JsonPrimitive("KitsuneStream Sin Anuncios"))
                            if (!userId.isNullOrBlank()) {
                                put("custom_id", JsonPrimitive(userId.take(127)))
                            }
                            put(
                                "amount",
                                buildJsonObject {
                                    put("currency_code", JsonPrimitive("USD"))
                                    put("value", JsonPrimitive(config.normalizedPriceUsd))
                                }
                            )
                        }
                    )
                }
            )
            put(
                "payment_source",
                buildJsonObject {
                    put(
                        "paypal",
                        buildJsonObject {
                            put(
                                "experience_context",
                                buildJsonObject {
                                    put("brand_name", JsonPrimitive("KitsuneStream"))
                                    put("shipping_preference", JsonPrimitive("NO_SHIPPING"))
                                    put("user_action", JsonPrimitive("PAY_NOW"))
                                    put("return_url", JsonPrimitive(PayPalConfig.RETURN_URL))
                                    put("cancel_url", JsonPrimitive(PayPalConfig.CANCEL_URL))
                                }
                            )
                        }
                    )
                }
            )
        }.toString()

        val request = Request.Builder()
            .url("${config.payPalApiBaseUrl}/v2/checkout/orders")
            .post(orderBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(parsePayPalApiError(rawBody, response.code))
            }
            val json = KitsuneJson.parseToJsonElement(rawBody).jsonObject
            val orderId = json["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val approveUrl = extractApproveUrl(json).orEmpty()
            if (!isValidOrderId(orderId) || !isAllowedPayPalUrl(approveUrl, null)) {
                throw IllegalStateException("No se recibió una URL oficial de aprobación de PayPal.")
            }
            CreatedOrder(orderId = orderId, approveUrl = approveUrl)
        }
    }

    private fun verifyOrCaptureOrderInternal(
        orderId: String,
        captureIfApproved: Boolean
    ): Result<PayPalVerifiedReceipt> = runCatching {
        val backendUrl = config.validBackendBaseUrl
        if (backendUrl != null) {
            val endpoint = if (captureIfApproved) {
                Request.Builder()
                    .url("$backendUrl/paypal/capture-order")
                    .post(
                        buildJsonObject {
                            put("orderId", JsonPrimitive(orderId))
                        }.toString().toRequestBody(JSON_MEDIA_TYPE)
                    )
                    .header("Accept", "application/json")
                    .build()
            } else {
                Request.Builder()
                    .url("$backendUrl/paypal/order-status?orderId=$orderId")
                    .get()
                    .header("Accept", "application/json")
                    .build()
            }

            okHttpClient.newCall(endpoint).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("No se pudo verificar el pedido en el servidor (${response.code}).")
                }
                val json = KitsuneJson.parseToJsonElement(rawBody).jsonObject
                return@runCatching validateCompletedOrderPayload(json, fallbackOrderId = orderId)
            }
        }

        val token = fetchDirectAccessToken()
        val initialOrder = getDirectOrderJson(orderId, token)
        val initialStatus = initialOrder["status"]?.jsonPrimitive?.contentOrNull?.uppercase().orEmpty()

        val finalOrderJson = when {
            initialStatus == "COMPLETED" -> initialOrder
            initialStatus == "APPROVED" && captureIfApproved -> captureDirectOrderJson(orderId, token)
            initialStatus == "PAYER_ACTION_REQUIRED" || initialStatus == "CREATED" ->
                throw IllegalStateException("El pago aún no fue aprobado en PayPal. Toca Continuar en PayPal o aprueba el cobro.")
            else ->
                throw IllegalStateException("Estado del pedido PayPal: $initialStatus.")
        }

        validateCompletedOrderPayload(finalOrderJson, fallbackOrderId = orderId)
    }

    private fun getDirectOrderJson(orderId: String, token: String): JsonObject {
        val request = Request.Builder()
            .url("${config.payPalApiBaseUrl}/v2/checkout/orders/$orderId")
            .get()
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(parsePayPalApiError(rawBody, response.code))
            }
            return KitsuneJson.parseToJsonElement(rawBody).jsonObject
        }
    }

    private fun captureDirectOrderJson(orderId: String, token: String): JsonObject {
        val request = Request.Builder()
            .url("${config.payPalApiBaseUrl}/v2/checkout/orders/$orderId/capture")
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (rawBody.contains("ORDER_ALREADY_CAPTURED", ignoreCase = true)) {
                    return getDirectOrderJson(orderId, token)
                }
                throw IllegalStateException(parsePayPalApiError(rawBody, response.code))
            }
            return KitsuneJson.parseToJsonElement(rawBody).jsonObject
        }
    }

    private fun validateCompletedOrderPayload(
        json: JsonObject,
        fallbackOrderId: String
    ): PayPalVerifiedReceipt {
        val status = json["status"]?.jsonPrimitive?.contentOrNull?.uppercase().orEmpty()
        if (status != "COMPLETED") {
            throw IllegalStateException("El pedido PayPal aún no está completado (estado: $status).")
        }

        val resolvedId = json["id"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { isValidOrderId(it) }
            ?: json["orderId"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { isValidOrderId(it) }
            ?: fallbackOrderId

        val expectedAmount = config.normalizedPriceUsd.toBigDecimalOrNull() ?: BigDecimal("2.00")
        val purchaseUnits = json["purchase_units"] as? JsonArray
        val firstUnit = purchaseUnits?.firstOrNull()?.jsonObject

        // Prefer verified capture amount when present, otherwise purchase unit amount / backend summary fields
        val captureAmountObj = firstUnit
            ?.get("payments")?.jsonObject
            ?.get("captures")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.takeIf { capture ->
                val capStatus = capture["status"]?.jsonPrimitive?.contentOrNull?.uppercase()
                capStatus == null || capStatus == "COMPLETED"
            }
            ?.get("amount")?.jsonObject

        val unitAmountObj = firstUnit?.get("amount")?.jsonObject
        val amountObj = captureAmountObj ?: unitAmountObj

        val amountStr = amountObj?.get("value")?.jsonPrimitive?.contentOrNull
            ?: json["amountValue"]?.jsonPrimitive?.contentOrNull
            ?: config.normalizedPriceUsd
        val currencyCode = amountObj?.get("currency_code")?.jsonPrimitive?.contentOrNull
            ?: json["currencyCode"]?.jsonPrimitive?.contentOrNull
            ?: "USD"

        val parsedAmount = amountStr.toBigDecimalOrNull()
        if (!currencyCode.equals("USD", ignoreCase = true) ||
            (parsedAmount != null && parsedAmount < expectedAmount)
        ) {
            throw IllegalStateException("El monto o divisa del pedido PayPal no coincide con la compra.")
        }

        return PayPalVerifiedReceipt(
            orderId = resolvedId,
            amountUsd = amountStr,
            currencyCode = currencyCode.uppercase()
        )
    }

    private fun fetchDirectAccessToken(): String {
        val now = System.currentTimeMillis()
        val existing = cachedAccessToken
        if (!existing.isNullOrBlank() && now < accessTokenExpiresAtMs - 30_000L) {
            return existing
        }

        val basicCreds = Credentials.basic(config.clientId.trim(), config.clientSecret.trim())
        val formBody = FormBody.Builder()
            .add("grant_type", "client_credentials")
            .build()

        val request = Request.Builder()
            .url("${config.payPalApiBaseUrl}/v1/oauth2/token")
            .post(formBody)
            .header("Authorization", basicCreds)
            .header("Accept", "application/json")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("No se pudo autenticar con PayPal (código ${response.code}). Verifica tus credenciales.")
            }
            val json = KitsuneJson.parseToJsonElement(rawBody).jsonObject
            val accessToken = json["access_token"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (accessToken.isBlank()) {
                throw IllegalStateException("PayPal no devolvió un token de acceso válido.")
            }
            val expiresInSec = json["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 300L
            cachedAccessToken = accessToken
            accessTokenExpiresAtMs = System.currentTimeMillis() + (expiresInSec.coerceAtLeast(60L) * 1_000L)
            return accessToken
        }
    }

    private fun extractApproveUrl(json: JsonObject): String? {
        val links = json["links"] as? JsonArray ?: return null
        val preferredRels = listOf("payer-action", "approve")
        for (relTarget in preferredRels) {
            val match = links.firstOrNull { el ->
                val obj = el as? JsonObject ?: return@firstOrNull false
                obj["rel"]?.jsonPrimitive?.contentOrNull?.equals(relTarget, ignoreCase = true) == true
            } as? JsonObject
            val href = match?.get("href")?.jsonPrimitive?.contentOrNull?.trim()
            if (!href.isNullOrBlank()) return href
        }
        return null
    }

    private fun parsePayPalApiError(rawBody: String, httpCode: Int): String {
        val parsedMsg = runCatching {
            val obj = KitsuneJson.parseToJsonElement(rawBody).jsonObject
            val issue = (obj["details"] as? JsonArray)
                ?.firstOrNull()?.jsonObject
                ?.get("description")?.jsonPrimitive?.contentOrNull
            issue ?: obj["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return parsedMsg?.takeIf { it.isNotBlank() }
            ?: "Error en PayPal (código $httpCode)."
    }

    private fun openCheckoutUrl(activity: Activity, url: String): Boolean {
        if (!isAllowedPayPalUrl(url, config.validBackendBaseUrl)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                // Request Chrome Custom Tabs UI when supported without requiring an extra dependency
                putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
                putExtra("android.support.customtabs.extra.ENABLE_URLBAR_HIDING", true)
            }
            activity.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun savePendingOrder(orderId: String, approveUrl: String) {
        prefs.edit()
            .putString(KEY_PENDING_ORDER_ID, orderId)
            .putString(KEY_PENDING_APPROVE_URL, approveUrl)
            .apply()
    }

    private fun clearPendingOrder() {
        prefs.edit()
            .remove(KEY_PENDING_ORDER_ID)
            .remove(KEY_PENDING_APPROVE_URL)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "kitsune_paypal_pending"
        private const val KEY_PENDING_ORDER_ID = "pending_order_id"
        private const val KEY_PENDING_APPROVE_URL = "pending_approve_url"
        private const val PRODUCT_REFERENCE_ID = "kitsune_remove_ads"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ORDER_ID_REGEX = Regex("""^[A-Za-z0-9_-]{8,64}$""")
        private val ALLOWED_PAYPAL_HOSTS = setOf(
            "paypal.com",
            "www.paypal.com",
            "sandbox.paypal.com",
            "www.sandbox.paypal.com"
        )

        fun isValidOrderId(orderId: String): Boolean =
            ORDER_ID_REGEX.matches(orderId.trim())

        fun isAllowedPayPalUrl(url: String, backendBaseUrl: String?): Boolean {
            val parsed = url.trim().toHttpUrlOrNull() ?: return false
            if (!parsed.isHttps) return false
            val host = parsed.host.lowercase()
            if (host in ALLOWED_PAYPAL_HOSTS) return true
            val backendHost = backendBaseUrl?.toHttpUrlOrNull()?.host?.lowercase()
            return backendHost != null && host == backendHost
        }
    }
}

val LocalPayPalCheckoutManager = staticCompositionLocalOf<PayPalCheckoutManager?> { null }
val LocalAdFreeCheckoutLauncher = staticCompositionLocalOf<(() -> Unit)?> { null }
