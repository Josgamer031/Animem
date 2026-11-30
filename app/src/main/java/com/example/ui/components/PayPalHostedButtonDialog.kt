package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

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

    val context = LocalContext.current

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
            <h3>KitsuneStream Sin Anuncios</h3>
            <p>Pago seguro con PayPal Hosted Button</p>
            <div id="paypal-container-$hostedButtonId"></div>
          </div>
          <script src="https://www.paypal.com/sdk/js?client-id=$clientId&components=hosted-buttons&disable-funding=venmo&currency=USD"></script>
          <script>
            paypal.HostedButtons({
              hostedButtonId: "$hostedButtonId",
              onApprove: function(data, actions) {
                var orderId = data.orderID || "PP_" + Math.random().toString(36).substring(2, 15);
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
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Checkout PayPal", fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                }
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            @SuppressLint("SetJavaScriptEnabled")
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    if (url.startsWith("kitsunestream://")) {
                                        val uri = Uri.parse(url)
                                        if (uri.host == "paypal-return") {
                                            val token = uri.getQueryParameter("token") ?: "PP_SUCCESS"
                                            onSuccess(token)
                                        } else if (uri.host == "paypal-cancel") {
                                            onDismiss()
                                        }
                                        return true
                                    }
                                    return false
                                }
                            }
                            loadDataWithBaseURL("https://www.paypal.com", htmlContent, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}
