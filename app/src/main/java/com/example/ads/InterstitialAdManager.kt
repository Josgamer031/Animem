package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

data class EpisodeAdCadenceResult(
    val totalEpisodesCount: Int,
    val shouldShowAd: Boolean,
    val episodesInCycle: Int,
    val episodesUntilNextAd: Int
)

object EpisodeAdCadence {
    const val EPISODES_PER_AD = 3

    fun evaluate(totalEpisodesCount: Int): EpisodeAdCadenceResult {
        val safeCount = totalEpisodesCount.coerceAtLeast(0)
        if (safeCount == 0) {
            return EpisodeAdCadenceResult(
                totalEpisodesCount = 0,
                shouldShowAd = false,
                episodesInCycle = 0,
                episodesUntilNextAd = 1
            )
        }
        val offsetSinceFirst = safeCount - 1
        val shouldShow = offsetSinceFirst % EPISODES_PER_AD == 0
        val inCycle = offsetSinceFirst % EPISODES_PER_AD
        val untilNext = EPISODES_PER_AD - inCycle
        return EpisodeAdCadenceResult(
            totalEpisodesCount = safeCount,
            shouldShowAd = shouldShow,
            episodesInCycle = inCycle,
            episodesUntilNextAd = untilNext
        )
    }
}

sealed interface InterstitialAdStatus {
    data object Idle : InterstitialAdStatus
    data object Loading : InterstitialAdStatus
    data object Ready : InterstitialAdStatus
    data class Failed(val code: Int, val message: String) : InterstitialAdStatus
}

class InterstitialAdManager(private val appContext: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val initStarted = AtomicBoolean(false)
    private val initialized = AtomicBoolean(false)
    private val isLoading = AtomicBoolean(false)
    private var initStartedAtMs: Long = 0L
    private var retryAttempt = 0
    private var retryRunnable: Runnable? = null

    @Volatile
    private var interstitialAd: InterstitialAd? = null

    private val _isAdReady = MutableStateFlow(false)
    val isAdReady: StateFlow<Boolean> = _isAdReady.asStateFlow()

    private val _isAdShowing = MutableStateFlow(false)
    val isAdShowing: StateFlow<Boolean> = _isAdShowing.asStateFlow()

    private val _showFallbackAd = MutableStateFlow(false)
    val showFallbackAd: StateFlow<Boolean> = _showFallbackAd.asStateFlow()

    private val _adStatus = MutableStateFlow<InterstitialAdStatus>(InterstitialAdStatus.Idle)
    val adStatus: StateFlow<InterstitialAdStatus> = _adStatus.asStateFlow()

    private val _isAdFree = MutableStateFlow(false)
    val isAdFree: StateFlow<Boolean> = _isAdFree.asStateFlow()

    fun setAdFree(adFree: Boolean) {
        _isAdFree.value = adFree
        if (adFree) {
            runOnMain {
                retryRunnable?.let { mainHandler.removeCallbacks(it) }
                retryRunnable = null
                interstitialAd = null
                isLoading.set(false)
                _isAdReady.value = false
                _showFallbackAd.value = false
                _isAdShowing.value = false
                _adStatus.value = InterstitialAdStatus.Idle
            }
        }
    }

    fun initializeAndPreload() {
        if (_isAdFree.value) return
        if (initialized.get()) {
            preload()
            return
        }
        if (initStarted.compareAndSet(false, true)) {
            initStartedAtMs = System.currentTimeMillis()
            _adStatus.value = InterstitialAdStatus.Loading
            Thread {
                runCatching {
                    com.example.WebViewCacheSanitizer.prepare(appContext)
                    val requestConfig = com.google.android.gms.ads.RequestConfiguration.Builder()
                        .setTestDeviceIds(listOf(AdRequest.DEVICE_ID_EMULATOR))
                        .build()
                    MobileAds.setRequestConfiguration(requestConfig)
                    MobileAds.initialize(appContext) { initStatus ->
                        initialized.set(true)
                        android.util.Log.d(
                            TAG,
                            "MobileAds initialized: ${initStatus.adapterStatusMap.keys.joinToString()}"
                        )
                        preload()
                    }
                }.onFailure { err ->
                    android.util.Log.w(TAG, "MobileAds.initialize failed: ${err.message}")
                    initStarted.set(false)
                    initialized.set(false)
                    _adStatus.value = InterstitialAdStatus.Failed(
                        code = -1,
                        message = err.localizedMessage ?: "No se pudo inicializar AdMob"
                    )
                }
            }.start()
        } else {
            preload()
        }
    }

    fun preload(preferredContext: Context? = null, forceResetRetries: Boolean = false) {
        if (_isAdFree.value) return
        runOnMain {
            if (_isAdFree.value) return@runOnMain
            if (!initStarted.get()) {
                initializeAndPreload()
                return@runOnMain
            }
            if (forceResetRetries) {
                retryAttempt = 0
            }
            // Do not wait forever if MobileAds.initialize callback is slow/stalled
            val waitedLongEnough = System.currentTimeMillis() - initStartedAtMs > 2_000L
            if (!initialized.get() && !waitedLongEnough) {
                mainHandler.postDelayed({ preload(preferredContext, forceResetRetries = false) }, 1_000L)
                return@runOnMain
            }
            if (interstitialAd != null || isLoading.get()) return@runOnMain
            retryRunnable?.let { mainHandler.removeCallbacks(it) }
            retryRunnable = null
            isLoading.set(true)
            _adStatus.value = InterstitialAdStatus.Loading

            val adUnitId = runCatching {
                appContext.getString(R.string.admob_interstitial_unit_id)
            }.getOrDefault("ca-app-pub-3940256099942544/1033173712")
            val loadContext = preferredContext ?: appContext

            runCatching {
                InterstitialAd.load(
                    loadContext,
                    adUnitId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            android.util.Log.d(TAG, "Interstitial ad loaded")
                            interstitialAd = ad
                            _isAdReady.value = true
                            _adStatus.value = InterstitialAdStatus.Ready
                            isLoading.set(false)
                            retryAttempt = 0
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            android.util.Log.w(
                                TAG,
                                "Interstitial failed to load (code=${error.code}, domain=${error.domain}): ${error.message}"
                            )
                            interstitialAd = null
                            _isAdReady.value = false
                            _adStatus.value = InterstitialAdStatus.Failed(error.code, error.message)
                            isLoading.set(false)
                            scheduleRetryPreload()
                        }
                    }
                )
            }.onFailure { err ->
                android.util.Log.w(TAG, "InterstitialAd.load threw: ${err.message}")
                isLoading.set(false)
                _isAdReady.value = false
                _adStatus.value = InterstitialAdStatus.Failed(
                    code = -2,
                    message = err.localizedMessage ?: "Error al solicitar anuncio"
                )
                scheduleRetryPreload()
            }
        }
    }

    private fun scheduleRetryPreload() {
        if (retryAttempt >= 5) return
        val delayMs = (2_500L shl retryAttempt).coerceAtMost(30_000L)
        retryAttempt++
        retryRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            retryRunnable = null
            if (interstitialAd == null && !isLoading.get()) {
                preload()
            }
        }
        retryRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun showIfReady(
        activity: Activity?,
        onCompleted: () -> Unit = {}
    ): Boolean {
        if (_isAdFree.value) {
            onCompleted()
            return false
        }
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            preload()
            onCompleted()
            return false
        }
        if (_isAdShowing.value) {
            return false
        }
        val ad = interstitialAd
        if (ad == null) {
            preload(preferredContext = activity, forceResetRetries = true)
            onCompleted()
            return false
        }

        interstitialAd = null
        _isAdReady.value = false
        _isAdShowing.value = true

        val callbackInvoked = AtomicBoolean(false)
        fun finishAdFlow() {
            if (callbackInvoked.compareAndSet(false, true)) {
                _isAdShowing.value = false
                preload()
                onCompleted()
            }
        }

        runOnMain {
            if (activity.isFinishing || activity.isDestroyed) {
                finishAdFlow()
                return@runOnMain
            }
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    android.util.Log.d(TAG, "Interstitial ad dismissed")
                    finishAdFlow()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    android.util.Log.w(
                        TAG,
                        "Interstitial failed to show (code=${adError.code}): ${adError.message}"
                    )
                    _adStatus.value = InterstitialAdStatus.Failed(adError.code, adError.message)
                    finishAdFlow()
                }

                override fun onAdShowedFullScreenContent() {
                    android.util.Log.d(TAG, "Interstitial ad showed")
                    interstitialAd = null
                    _isAdReady.value = false
                }
            }
            runCatching {
                ad.show(activity)
            }.onFailure { err ->
                android.util.Log.w(TAG, "ad.show(activity) threw: ${err.message}")
                finishAdFlow()
            }
        }
        return true
    }

    fun showIfReadyOrFallback(
        activity: Activity?,
        onCompleted: () -> Unit = {}
    ): Boolean {
        if (_isAdFree.value) {
            onCompleted()
            return false
        }
        if (_isAdShowing.value) return false
        if (interstitialAd != null) {
            return showIfReady(activity, onCompleted)
        }
        if (_adStatus.value is InterstitialAdStatus.Failed) {
            return showFallbackNow()
        }
        preload(preferredContext = activity)
        return false
    }

    fun showFallbackNow(): Boolean {
        if (_isAdFree.value || _isAdShowing.value) return false
        _isAdShowing.value = true
        _showFallbackAd.value = true
        return true
    }

    fun dismissFallbackAd() {
        _showFallbackAd.value = false
        _isAdShowing.value = false
        preload(forceResetRetries = true)
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val TAG = "KitsuneAdManager"
    }
}

val LocalInterstitialAdManager = staticCompositionLocalOf<InterstitialAdManager?> { null }
