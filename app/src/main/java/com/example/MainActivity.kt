package com.example

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.ads.InterstitialAdManager
import com.example.ads.InterstitialAdStatus
import com.example.ads.LocalInterstitialAdManager
import com.example.billing.LocalPayPalCheckoutManager
import com.example.billing.PayPalCheckoutManager
import com.example.model.LaunchDeepLink
import com.example.model.UserPreferences
import com.example.notifications.DeepLinkIntentHelper
import com.example.tvcast.LocalTvCastController
import com.example.tvcast.TvScreenCastController
import com.example.ui.components.FallbackInterstitialAdOverlay
import com.example.ui.components.LocalPipController
import com.example.ui.components.PipController
import com.example.ui.navigation.KitsuneApp
import com.example.ui.theme.KitsuneStreamTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var pipController: PipController
    private lateinit var tvCastController: TvScreenCastController
    private lateinit var interstitialAdManager: InterstitialAdManager
    private lateinit var payPalCheckoutManager: PayPalCheckoutManager
    private val pendingDeepLink = MutableStateFlow<LaunchDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as KitsuneApplication
        val repository = app.repository

        pipController = PipController(this)
        tvCastController = TvScreenCastController(applicationContext)
        interstitialAdManager = InterstitialAdManager(applicationContext)
        payPalCheckoutManager = PayPalCheckoutManager(
            appContext = applicationContext,
            okHttpClient = repository.httpClient.okHttpClient,
            onPaymentVerified = { receipt ->
                repository.recordVerifiedPayPalPurchase(
                    orderId = receipt.orderId,
                    amountUsd = receipt.amountUsd,
                    currencyCode = receipt.currencyCode
                )
            }
        )

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> tvCastController.onHostStarted(this)
                    Lifecycle.Event.ON_STOP -> tvCastController.onHostStopped()
                    Lifecycle.Event.ON_DESTROY -> {
                        tvCastController.release()
                        payPalCheckoutManager.release()
                    }
                    else -> Unit
                }
            }
        )
        handleIncomingIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        app.ensureImageLoaderConfigured()
        setContent {
            val prefsFlow = remember(repository) {
                repository.userPreferences ?: flowOf(UserPreferences())
            }
            val userPrefs by prefsFlow.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            val effectiveAdFree = userPrefs.isAdFree

            var showWelcomeDialog by remember(userPrefs.hasSeenAdFreeWelcome, effectiveAdFree) {
                mutableStateOf(!userPrefs.hasSeenAdFreeWelcome && !effectiveAdFree)
            }

            if (showWelcomeDialog) {
                AlertDialog(
                    onDismissRequest = {
                        showWelcomeDialog = false
                        lifecycleScope.launch { repository.setAdFreeWelcomeSeen(true) }
                    },
                    title = { Text("Bienvenido a KitsuneStream") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Para mantener la aplicación gratuita y sin suscripciones obligatorias, aparece un breve anuncio patrocinado cada 3 episodios reproducidos.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Puedes eliminar los anuncios permanentemente por $1.99 USD usando PayPal de forma segura en cualquier momento desde los Ajustes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showWelcomeDialog = false
                                lifecycleScope.launch { repository.setAdFreeWelcomeSeen(true) }
                                val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                                payPalCheckoutManager.startCheckout(this@MainActivity, userId = uid)
                            },
                            modifier = Modifier.testTag("welcome_paypal_button")
                        ) {
                            Text("Eliminar Anuncios (PayPal)")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                showWelcomeDialog = false
                                lifecycleScope.launch { repository.setAdFreeWelcomeSeen(true) }
                            },
                            modifier = Modifier.testTag("welcome_dismiss_button")
                        ) {
                            Text("Continuar con anuncios")
                        }
                    }
                )
            }

            LaunchedEffect(effectiveAdFree) {
                interstitialAdManager.setAdFree(effectiveAdFree)
                if (!effectiveAdFree) {
                    interstitialAdManager.initializeAndPreload()
                }
            }
            LaunchedEffect(userPrefs.colorTheme, userPrefs.amoledBlack) {
                tvCastController.updateTheme(userPrefs.colorTheme, userPrefs.amoledBlack)
            }
            CompositionLocalProvider(
                LocalPipController provides pipController,
                LocalTvCastController provides tvCastController,
                LocalInterstitialAdManager provides interstitialAdManager,
                LocalPayPalCheckoutManager provides payPalCheckoutManager
            ) {
                KitsuneStreamTheme(
                    darkTheme = true,
                    colorTheme = userPrefs.colorTheme,
                    amoledBlack = userPrefs.amoledBlack
                ) {
                    val showFallbackAd by interstitialAdManager.showFallbackAd.collectAsStateWithLifecycle()
                    val adStatus by interstitialAdManager.adStatus.collectAsStateWithLifecycle()
                    val fallbackReason = (adStatus as? InterstitialAdStatus.Failed)?.let { err ->
                        "AdMob no disponible en este emulador/dispositivo (código ${err.code})."
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        KitsuneApp(
                            repository = repository,
                            deepLinkState = pendingDeepLink,
                            onConsumeDeepLink = { pendingDeepLink.value = null }
                        )
                        FallbackInterstitialAdOverlay(
                            visible = showFallbackAd && !effectiveAdFree,
                            adErrorDetail = fallbackReason,
                            onDismiss = { interstitialAdManager.dismissFallbackAd() },
                            onRemoveAdsClick = {
                                interstitialAdManager.dismissFallbackAd()
                                val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                                payPalCheckoutManager.startCheckout(this@MainActivity, userId = uid)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val link = DeepLinkIntentHelper.parse(intent) ?: return
        when (link) {
            is LaunchDeepLink.PayPalReturn -> payPalCheckoutManager.handleReturnDeepLink(link.orderId)
            is LaunchDeepLink.PayPalCancel -> payPalCheckoutManager.handleCancelDeepLink(link.orderId)
            else -> pendingDeepLink.value = link
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (::pipController.isInitialized &&
            !(::interstitialAdManager.isInitialized && interstitialAdManager.isAdShowing.value)
        ) {
            pipController.onUserLeaveHint()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (::pipController.isInitialized) {
            pipController.onPictureInPictureModeChanged(isInPictureInPictureMode)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        @Suppress("DEPRECATION")
        super.onPictureInPictureModeChanged(isInPictureInPictureMode)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && ::pipController.isInitialized) {
            pipController.onPictureInPictureModeChanged(isInPictureInPictureMode)
        }
    }
}
