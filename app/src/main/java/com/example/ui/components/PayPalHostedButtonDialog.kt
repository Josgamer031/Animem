package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.ClientCertRequest
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.credentials.CredentialManager
import kotlinx.coroutines.launch

@Composable
fun GoogleSignInForAdFreeDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onSyncAccountAndCheckAdFree: suspend () -> Boolean,
    onRestoredFromAccount: () -> Unit,
    onReadyForPayPalCheckout: () -> Unit
) {
    if (!visible) return

    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSigningIn) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Rounded.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Inicia sesión con Google primero",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Para pagar los $2 USD y eliminar los anuncios, primero debes iniciar sesión con Google.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Así tu suscripción sin anuncios quedará guardada en tu cuenta y, si abres KitsuneStream en otro dispositivo con la misma cuenta de Google, tampoco te saldrán anuncios.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSigningIn) return@Button
                    isSigningIn = true
                    errorMessage = null
                    scope.launch {
                        when (val outcome = GoogleAuthUiHelper.signInInteractive(context, credentialManager)) {
                            is GoogleSignInOutcome.Success -> {
                                val alreadyAdFree = runCatching { onSyncAccountAndCheckAdFree() }.getOrDefault(false)
                                isSigningIn = false
                                if (alreadyAdFree) {
                                    onRestoredFromAccount()
                                } else {
                                    onReadyForPayPalCheckout()
                                }
                            }
                            is GoogleSignInOutcome.Cancelled -> {
                                isSigningIn = false
                                errorMessage = "Debes iniciar sesión con Google para continuar con el pago."
                            }
                            is GoogleSignInOutcome.Error -> {
                                isSigningIn = false
                                errorMessage = outcome.message
                            }
                        }
                    }
                },
                enabled = !isSigningIn,
                modifier = Modifier.testTag("google_signin_required_adfree_button")
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(if (isSigningIn) "Conectando…" else "Iniciar sesión con Google")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSigningIn,
                modifier = Modifier.testTag("google_signin_required_cancel_button")
            ) {
                Text("Cancelar")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayPalHostedButtonDialog(
    visible: Boolean,
    clientId: String = "BAAFMvYPvOh_Tt6WPGuBCTZrsL9RsqooSWeiXmVZmn5yR8_6PNmAwzL1icWy-Z5O1GRhsgeGVxDQg01pSA",
    hostedButtonId: String = "GMBURZTRX3ANE",
    onDismiss: () -> Unit,
    onSuccess: (orderId: String) -> Unit
) {
    if (!visible) return

    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnSuccess by rememberUpdatedState(onSuccess)
    var isLoadingPage by remember { mutableStateOf(true) }
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val htmlContent = remember(clientId, hostedButtonId) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <style>
            body {
              background-color: #070910;
              color: #FFFFFF;
              font-family: system-ui, -apple-system, sans-serif;
              display: flex;
              flex-direction: column;
              align-items: center;
              justify-content: center;
              min-height: 100vh;
              margin: 0;
              padding: 16px;
              box-sizing: border-box;
            }
            .card {
              background: #0E1322;
              border: 1px solid rgba(255, 255, 255, 0.12);
              border-radius: 20px;
              padding: 24px;
              width: 100%;
              max-width: 400px;
              box-shadow: 0 10px 30px rgba(0,0,0,0.5);
              text-align: center;
            }
            h3 {
              font-size: 18px;
              margin: 0 0 8px 0;
              color: #FFFFFF;
            }
            p {
              font-size: 13px;
              color: #94A3B8;
              margin: 0 0 20px 0;
            }
          </style>
        </head>
        <body>
          <div class="card">
            <h3>KitsuneStream Sin Anuncios · $2 USD</h3>
            <p>Pago seguro con PayPal. Se guardará en tu cuenta de Google.</p>
            <div id="paypal-container-$hostedButtonId"></div>
          </div>
          <script src="https://www.paypal.com/sdk/js?client-id=$clientId&components=hosted-buttons&disable-funding=venmo&currency=USD"></script>
          <script>
            paypal.HostedButtons({
              hostedButtonId: "$hostedButtonId",
              onApprove: function(data, actions) {
                var orderId = data.orderID || data.paymentID || data.subscriptionID || ("PP_" + Date.now());
                window.location.href = "kitsunestream://paypal-return?token=" + orderId;
              },
              onCancel: function(data) {
                window.location.href = "kitsunestream://paypal-cancel?token=cancel";
              }
            }).render("#paypal-container-$hostedButtonId");
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    AlertDialog(
        onDismissRequest = { currentOnDismiss() },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Checkout PayPal · $2 USD", fontWeight = FontWeight.Bold)
                IconButton(
                    onClick = { currentOnDismiss() },
                    modifier = Modifier.testTag("paypal_dialog_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                }
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 340.dp, max = 460.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF070910))
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            @SuppressLint("SetJavaScriptEnabled")
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            setBackgroundColor(android.graphics.Color.parseColor("#070910"))
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?
                                ) {
                                    isLoadingPage = true
                                    loadErrorMessage = null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoadingPage = false
                                }

                                override fun onReceivedClientCertRequest(
                                    view: WebView?,
                                    request: ClientCertRequest?
                                ) {
                                    request?.ignore()
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoadingPage = false
                                        loadErrorMessage =
                                            "No se pudo cargar PayPal por conexión lenta o sin internet."
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    if (url.startsWith("kitsunestream://")) {
                                        val uri = url.toUri()
                                        if (uri.host == "paypal-return") {
                                            val token = uri.getQueryParameter("token")
                                                ?: "PP_${System.currentTimeMillis()}"
                                            currentOnSuccess(token)
                                        } else if (uri.host == "paypal-cancel") {
                                            currentOnDismiss()
                                        }
                                        return true
                                    }
                                    return !url.startsWith("https://", ignoreCase = true)
                                }
                            }
                            tag = reloadNonce
                            loadDataWithBaseURL(
                                "https://www.paypal.com",
                                htmlContent,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    },
                    update = { webView ->
                        if (webView.tag != reloadNonce) {
                            webView.tag = reloadNonce
                            isLoadingPage = true
                            loadErrorMessage = null
                            webView.loadDataWithBaseURL(
                                "https://www.paypal.com",
                                htmlContent,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    },
                    onRelease = { webView ->
                        webView.stopLoading()
                        webView.destroy()
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (isLoadingPage) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xE6070910)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = "Cargando PayPal…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                } else if (loadErrorMessage != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xF5070910))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = loadErrorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.size(14.dp))
                        Button(
                            onClick = { reloadNonce++ },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("paypal_dialog_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reintentar")
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}
