package com.example.ads

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.SecureIpv4DohDns
import com.unity3d.ads.core.domain.HttpClientProvider
import com.unity3d.services.core.di.IServicesRegistry
import com.unity3d.services.core.di.ServiceKey
import com.unity3d.services.core.di.ServiceProvider
import com.unity3d.services.core.domain.ISDKDispatchers
import com.unity3d.services.core.network.core.HttpClient
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Configures Unity Ads 4.x's internal DI network client ([HttpClientProvider] and [HttpClient])
 * to use Unity's `OkHttp3Client` backed by [SecureIpv4DohDns] (Cloudflare 1.1.1.1 + Google 8.8.8.8
 * DoH with IPv4 A-record prioritization) instead of system/Wi-Fi DNS or Cronet's system resolver.
 *
 * Also guards Unity Ads' optional AdServices Measurement check on emulators/unprovisioned devices
 * so Android does not emit `onNullBinding android.adservices.MEASUREMENT_SERVICE`.
 */
object UnityAdsNetworkConfigurator {

    private const val TAG = "KitsuneUnityAdsNet"
    private const val UNITY_OKHTTP3_CLIENT_CLASS =
        "com.unity3d.services.core.network.core.OkHttp3Client"
    private const val UNITY_ATTRIBUTION_CLASS =
        "com.unity3d.ads.core.domain.attribution.AndroidAttribution"
    private const val ACTION_MEASUREMENT_SERVICE = "android.adservices.MEASUREMENT_SERVICE"

    private val configured = AtomicBoolean(false)
    private val attributionGuarded = AtomicBoolean(false)

    internal val secureDns: SecureIpv4DohDns by lazy { SecureIpv4DohDns() }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(secureDns)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .build()
    }

    @Volatile
    internal var installedHttpClient: HttpClient? = null
        private set

    @Volatile
    internal var lastError: String? = null
        private set

    fun installSecureDohDns(
        context: Context? = null,
        registry: IServicesRegistry = ServiceProvider.getRegistry(),
        forceReapply: Boolean = false
    ): Boolean {
        guardAdServicesMeasurementIfNeeded(registry, context)

        if (!forceReapply && configured.get() && installedHttpClient != null) {
            return true
        }

        return runCatching {
            val dispatchers = registry.resolveServiceOrNull<ISDKDispatchers>(
                ServiceKey("", ISDKDispatchers::class)
            ) ?: run {
                lastError = "ISDKDispatchers not found in ServiceProvider registry (keys=${registry.services.keys.size})"
                return false
            }

            val okHttp3ClientClass = Class.forName(UNITY_OKHTTP3_CLIENT_CLASS)
            val constructor = okHttp3ClientClass.getDeclaredConstructor(
                ISDKDispatchers::class.java,
                OkHttpClient::class.java
            ).apply { isAccessible = true }

            val dohHttpClient = constructor.newInstance(dispatchers, okHttpClient) as HttpClient
            val dohProvider = object : HttpClientProvider {
                override suspend fun invoke(): HttpClient = dohHttpClient
            }

            replaceService(
                registry = registry,
                key = ServiceKey("", HttpClientProvider::class),
                instance = lazyOf(dohProvider)
            )
            replaceService(
                registry = registry,
                key = ServiceKey("", HttpClient::class),
                instance = lazyOf(dohHttpClient)
            )

            installedHttpClient = dohHttpClient
            lastError = null
            configured.set(true)
            Log.d(
                TAG,
                "Unity Ads HttpClientProvider/HttpClient configured with SecureIpv4DohDns (DoH + IPv4)"
            )
            true
        }.onFailure { err ->
            lastError = "${err.javaClass.simpleName}: ${err.message}"
            Log.w(TAG, "Failed to configure Unity Ads DoH HttpClient: ${err.message}", err)
        }.getOrDefault(false)
    }

    internal fun guardAdServicesMeasurementIfNeeded(
        registry: IServicesRegistry,
        context: Context?
    ) {
        if (!shouldDisableAdServicesMeasurement(context)) return
        if (!attributionGuarded.compareAndSet(false, true)) return

        runCatching {
            val attrClass = Class.forName(UNITY_ATTRIBUTION_CLASS)
            val attrKey = ServiceKey("", attrClass.kotlin)
            val originalLazy = registry.services[attrKey] ?: return
            // Wrap without evaluating immediately so SessionRepository/ApplicationContext is untouched until Unity init
            val wrappedLazy = lazy {
                val instance = originalLazy.value
                if (instance != null) {
                    runCatching {
                        val field = attrClass.getDeclaredField("measurementManager\$delegate")
                            .apply { isAccessible = true }
                        field.set(instance, lazyOf<Any?>(null))
                    }.onFailure { err ->
                        Log.w(TAG, "Could not clear AndroidAttribution measurementManager: ${err.message}")
                    }
                }
                instance
            }
            replaceService(registry, attrKey, wrappedLazy)
        }.onFailure { err ->
            Log.w(TAG, "Could not guard AndroidAttribution: ${err.message}")
        }
    }

    internal fun shouldDisableAdServicesMeasurement(context: Context?): Boolean {
        if (isProbablyEmulator()) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        if (context != null) {
            val hasPermission = runCatching {
                context.checkSelfPermission("android.permission.ACCESS_ADSERVICES_ATTRIBUTION") ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            if (!hasPermission) return true

            val hasService = runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.resolveService(Intent(ACTION_MEASUREMENT_SERVICE), 0) != null
            }.getOrDefault(false)
            if (!hasService) return true
        }
        return false
    }

    private fun isProbablyEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        val hardware = Build.HARDWARE.orEmpty().lowercase()
        val product = Build.PRODUCT.orEmpty().lowercase()
        val device = Build.DEVICE.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()

        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emulator") ||
            fingerprint.contains("sdk_gphone") ||
            fingerprint.contains("emu64") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            model.contains("sdk_gphone") ||
            model.contains("cuttlefish") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("cutf_cvm") ||
            hardware.contains("vsoc") ||
            hardware.contains("vbox86") ||
            product.contains("sdk") ||
            product.contains("cf_") ||
            product.contains("vsoc") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            product.contains("vbox86p") ||
            device.contains("vsoc") ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            manufacturer.contains("genymotion") ||
            "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    }

    @Suppress("UNCHECKED_CAST")
    private fun replaceService(
        registry: IServicesRegistry,
        key: ServiceKey,
        instance: Lazy<*>
    ) {
        val backingMap = registry.services as? MutableMap<ServiceKey, Lazy<*>>
        if (backingMap != null) {
            backingMap[key] = instance
            return
        }
        val field = registry.javaClass.getDeclaredField("_services").apply { isAccessible = true }
        val internalMap = field.get(registry) as MutableMap<ServiceKey, Lazy<*>>
        internalMap[key] = instance
    }
}
