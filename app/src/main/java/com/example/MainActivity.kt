package com.example

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ads.InterstitialAdManager
import com.example.ads.InterstitialAdStatus
import com.example.ads.LocalInterstitialAdManager
import com.example.data.JkAnimeRepository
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {

    private lateinit var pipController: PipController
    private lateinit var tvCastController: TvScreenCastController
    private lateinit var interstitialAdManager: InterstitialAdManager
    private val pendingDeepLink = MutableStateFlow<LaunchDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pipController = PipController(this)
        tvCastController = TvScreenCastController(applicationContext)
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> tvCastController.onHostStarted(this)
                    Lifecycle.Event.ON_STOP -> tvCastController.onHostStopped()
                    Lifecycle.Event.ON_DESTROY -> tvCastController.release()
                    else -> Unit
                }
            }
        )
        interstitialAdManager = InterstitialAdManager(applicationContext).apply {
            initializeAndPreload()
        }
        DeepLinkIntentHelper.parse(intent)?.let { link ->
            pendingDeepLink.value = link
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val repository = JkAnimeRepository(applicationContext)
        val imageClient = repository.httpClient.okHttpClient.newBuilder()
            .addInterceptor { chain ->
                val reqUrl = chain.request().url.toString()
                val referer = if (reqUrl.contains("latanime", ignoreCase = true)) {
                    "https://latanime.org/"
                } else {
                    "${repository.httpClient.baseUrl}/"
                }
                val req = chain.request().newBuilder()
                    .header("User-Agent", repository.httpClient.activeUserAgent)
                    .header("Referer", referer)
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(req)
            }
            .build()
        Coil.setImageLoader(
            ImageLoader.Builder(applicationContext)
                .okHttpClient(imageClient)
                .memoryCache {
                    MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.16)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(applicationContext.cacheDir.resolve("image_cache"))
                        .maxSizeBytes(80L * 1024L * 1024L)
                        .build()
                }
                .respectCacheHeaders(false)
                .allowRgb565(true)
                .allowHardware(true)
                .crossfade(160)
                .build()
        )
        setContent {
            val prefsFlow = remember(repository) {
                repository.userPreferences ?: flowOf(UserPreferences())
            }
            val userPrefs by prefsFlow.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            LaunchedEffect(userPrefs.colorTheme, userPrefs.amoledBlack) {
                tvCastController.updateTheme(userPrefs.colorTheme, userPrefs.amoledBlack)
            }
            CompositionLocalProvider(
                LocalPipController provides pipController,
                LocalTvCastController provides tvCastController,
                LocalInterstitialAdManager provides interstitialAdManager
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
                            visible = showFallbackAd,
                            adErrorDetail = fallbackReason,
                            onDismiss = { interstitialAdManager.dismissFallbackAd() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLinkIntentHelper.parse(intent)?.let { link ->
            pendingDeepLink.value = link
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
