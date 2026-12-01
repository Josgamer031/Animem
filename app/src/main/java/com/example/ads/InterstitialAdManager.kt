package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.MainActivity
import com.example.R
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsLoadOptions
import com.unity3d.ads.UnityAdsShowOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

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
    private val shouldPreloadAfterInit = AtomicBoolean(false)
    private val loadGeneration = AtomicInteger(0)
    private val autoRetryCount = AtomicInteger(0)
    private var initStartedAtMs: Long = 0L
    private var showWatchdogRunnable: Runnable? = null
    private var pendingPreloadRunnable: Runnable? = null
    private var activeUnityShowCancelCallback: (() -> Unit)? = null
    private var unityShowRequestedAtMs: Long = 0L

    @Volatile
    private var hasLoadedPlacement: Boolean = false

    @Volatile
    private var isUnityActivityShowing: Boolean = false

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

    private fun gameId(): String = runCatching {
        appContext.getString(R.string.unity_ads_game_id).ifBlank { DEFAULT_UNITY_GAME_ID }
    }.getOrDefault(DEFAULT_UNITY_GAME_ID)

    private fun placementId(): String = runCatching {
        appContext.getString(R.string.unity_ads_placement_id).ifBlank { DEFAULT_UNITY_PLACEMENT_ID }
    }.getOrDefault(DEFAULT_UNITY_PLACEMENT_ID)

    fun hasInternetConnection(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    fun setAdFree(adFree: Boolean) {
        _isAdFree.value = adFree
        if (adFree) {
            runOnMain {
                shouldPreloadAfterInit.set(false)
                cancelShowWatchdog()
                cancelPendingPreloadRunnable()
                loadGeneration.incrementAndGet()
                hasLoadedPlacement = false
                isUnityActivityShowing = false
                activeUnityShowCancelCallback = null
                isLoading.set(false)
                _isAdReady.value = false
                _showFallbackAd.value = false
                _isAdShowing.value = false
                _adStatus.value = InterstitialAdStatus.Idle
            }
        }
    }

    /**
     * Initializes the Unity Ads SDK and optionally preloads the interstitial immediately
     * when initialization finishes so the ad is ready as soon as the user enters the app.
     */
    fun initializeSdkOnly(preloadWhenReady: Boolean = false) {
        if (_isAdFree.value) return
        if (preloadWhenReady) {
            shouldPreloadAfterInit.set(true)
        }
        if (initialized.get() || runCatching { UnityAds.isInitialized }.getOrDefault(false)) {
            initialized.set(true)
            if (shouldPreloadAfterInit.get()) {
                preload()
            }
            return
        }
        if (initStarted.compareAndSet(false, true)) {
            initStartedAtMs = System.currentTimeMillis()
            if (preloadWhenReady && _adStatus.value == InterstitialAdStatus.Idle) {
                _adStatus.value = InterstitialAdStatus.Loading
            }
            runOnMain {
                if (_isAdFree.value) return@runOnMain
                runCatching {
                    com.example.WebViewCacheSanitizer.prepare(appContext)
                    UnityAds.initialize(
                        appContext,
                        gameId(),
                        UNITY_TEST_MODE,
                        object : IUnityAdsInitializationListener {
                            override fun onInitializationComplete() {
                                initialized.set(true)
                                android.util.Log.d(
                                    TAG,
                                    "Unity Ads initialized (gameId=${gameId()}, testMode=$UNITY_TEST_MODE)"
                                )
                                if (shouldPreloadAfterInit.get() && !_isAdFree.value) {
                                    preload(forceResetRetries = true)
                                }
                            }

                            override fun onInitializationFailed(
                                error: UnityAds.UnityAdsInitializationError?,
                                message: String?
                            ) {
                                android.util.Log.w(
                                    TAG,
                                    "Unity Ads initialization failed ($error): $message"
                                )
                                initStarted.set(false)
                                initialized.set(false)
                                _adStatus.value = InterstitialAdStatus.Failed(
                                    code = error?.ordinal ?: -1,
                                    message = message ?: error?.name ?: "No se pudo inicializar Unity Ads"
                                )
                            }
                        }
                    )
                }.onFailure { err ->
                    android.util.Log.w(TAG, "UnityAds.initialize threw: ${err.message}")
                    initStarted.set(false)
                    initialized.set(false)
                    _adStatus.value = InterstitialAdStatus.Failed(
                        code = -1,
                        message = err.localizedMessage ?: "No se pudo inicializar Unity Ads"
                    )
                }
            }
        }
    }

    fun initializeAndPreload() {
        if (_isAdFree.value) return
        shouldPreloadAfterInit.set(true)
        autoRetryCount.set(0)
        if (initialized.get() || runCatching { UnityAds.isInitialized }.getOrDefault(false)) {
            initialized.set(true)
            preload(forceResetRetries = true)
            return
        }
        initializeSdkOnly(preloadWhenReady = true)
    }

    fun preload(preferredContext: Context? = null, forceResetRetries: Boolean = false) {
        if (_isAdFree.value) return
        if (forceResetRetries) {
            autoRetryCount.set(0)
        }
        shouldPreloadAfterInit.set(true)
        runOnMain {
            if (_isAdFree.value) return@runOnMain
            if (hasLoadedPlacement) {
                _isAdReady.value = true
                _adStatus.value = InterstitialAdStatus.Ready
                return@runOnMain
            }
            if (!hasInternetConnection()) {
                isLoading.set(false)
                _isAdReady.value = false
                _adStatus.value = InterstitialAdStatus.Failed(
                    code = CODE_NO_NETWORK,
                    message = "Sin conexión a internet; usando anuncio de respaldo sin consumo de datos."
                )
                return@runOnMain
            }
            if (!initStarted.get()) {
                initializeSdkOnly(preloadWhenReady = true)
                return@runOnMain
            }
            val sdkInitialized = initialized.get() || runCatching { UnityAds.isInitialized }.getOrDefault(false)
            if (sdkInitialized) {
                initialized.set(true)
            }
            val waitedLongEnough = System.currentTimeMillis() - initStartedAtMs > INIT_WAIT_MAX_MS
            if (!sdkInitialized && !waitedLongEnough) {
                _adStatus.value = InterstitialAdStatus.Loading
                scheduleDelayedPreload(preferredContext, delayMs = 900L)
                return@runOnMain
            }
            if (isLoading.get()) return@runOnMain

            cancelPendingPreloadRunnable()
            val generation = loadGeneration.incrementAndGet()
            isLoading.set(true)
            _adStatus.value = InterstitialAdStatus.Loading

            val unitId = placementId()
            runCatching {
                UnityAds.load(
                    unitId,
                    UnityAdsLoadOptions(),
                    object : IUnityAdsLoadListener {
                        override fun onUnityAdsAdLoaded(placementId: String?) {
                            if (loadGeneration.get() != generation || _isAdFree.value) {
                                isLoading.set(false)
                                return
                            }
                            android.util.Log.d(TAG, "Unity interstitial ready: $placementId")
                            autoRetryCount.set(0)
                            hasLoadedPlacement = true
                            _isAdReady.value = true
                            _adStatus.value = InterstitialAdStatus.Ready
                            isLoading.set(false)
                        }

                        override fun onUnityAdsFailedToLoad(
                            placementId: String?,
                            error: UnityAds.UnityAdsLoadError?,
                            message: String?
                        ) {
                            if (loadGeneration.get() != generation) {
                                isLoading.set(false)
                                return
                            }
                            android.util.Log.w(
                                TAG,
                                "Unity interstitial failed to load ($placementId, error=$error): $message"
                            )
                            hasLoadedPlacement = false
                            _isAdReady.value = false
                            isLoading.set(false)
                            // At most 1 automatic quiet retry after transient cold-start failures to avoid draining mobile data
                            if (autoRetryCount.incrementAndGet() <= MAX_AUTO_RETRIES &&
                                hasInternetConnection() &&
                                !_isAdFree.value
                            ) {
                                _adStatus.value = InterstitialAdStatus.Loading
                                scheduleDelayedPreload(preferredContext, delayMs = 3_500L)
                            } else {
                                _adStatus.value = InterstitialAdStatus.Failed(
                                    code = error?.ordinal ?: -2,
                                    message = message ?: error?.name ?: "Error al cargar Unity Ads"
                                )
                            }
                        }
                    }
                )
            }.onFailure { err ->
                android.util.Log.w(TAG, "UnityAds.load threw: ${err.message}")
                hasLoadedPlacement = false
                isLoading.set(false)
                _isAdReady.value = false
                _adStatus.value = InterstitialAdStatus.Failed(
                    code = -2,
                    message = err.localizedMessage ?: "Error al solicitar anuncio"
                )
            }
        }
    }

    fun cancelPendingLoad() {
        runOnMain {
            cancelPendingPreloadRunnable()
            loadGeneration.incrementAndGet()
            isLoading.set(false)
            hasLoadedPlacement = false
            _isAdReady.value = false
        }
    }

    private fun scheduleDelayedPreload(preferredContext: Context?, delayMs: Long) {
        cancelPendingPreloadRunnable()
        val retryRunnable = Runnable {
            pendingPreloadRunnable = null
            preload(preferredContext, forceResetRetries = false)
        }
        pendingPreloadRunnable = retryRunnable
        mainHandler.postDelayed(retryRunnable, delayMs)
    }

    private fun cancelPendingPreloadRunnable() {
        pendingPreloadRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingPreloadRunnable = null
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
            onCompleted()
            return false
        }
        if (_isAdShowing.value) {
            return false
        }
        if (!hasLoadedPlacement) {
            onCompleted()
            return false
        }

        hasLoadedPlacement = false
        _isAdReady.value = false
        _isAdShowing.value = true
        isUnityActivityShowing = true
        unityShowRequestedAtMs = System.currentTimeMillis()

        val callbackInvoked = AtomicBoolean(false)
        fun finishAdFlow(rescueToForeground: Boolean = false, preloadNext: Boolean = true) {
            if (callbackInvoked.compareAndSet(false, true)) {
                cancelShowWatchdog()
                activeUnityShowCancelCallback = null
                isUnityActivityShowing = false
                _isAdShowing.value = false
                if (rescueToForeground) {
                    bringHostActivityToFront()
                }
                onCompleted()
                if (preloadNext && !_isAdFree.value && hasInternetConnection()) {
                    preload(forceResetRetries = true)
                }
            }
        }

        activeUnityShowCancelCallback = {
            _adStatus.value = InterstitialAdStatus.Failed(
                code = CODE_SHOW_TIMEOUT,
                message = "Unity Ads tardó demasiado en responder por la red."
            )
            finishAdFlow(rescueToForeground = true, preloadNext = false)
        }
        scheduleShowWatchdog()

        val unitId = placementId()
        runOnMain {
            if (activity.isFinishing || activity.isDestroyed) {
                finishAdFlow(preloadNext = false)
                return@runOnMain
            }
            runCatching {
                UnityAds.show(
                    activity,
                    unitId,
                    UnityAdsShowOptions(),
                    object : IUnityAdsShowListener {
                        override fun onUnityAdsShowFailure(
                            placementId: String?,
                            error: UnityAds.UnityAdsShowError?,
                            message: String?
                        ) {
                            android.util.Log.w(
                                TAG,
                                "Unity interstitial failed to show ($placementId, error=$error): $message"
                            )
                            _adStatus.value = InterstitialAdStatus.Failed(
                                code = error?.ordinal ?: -3,
                                message = message ?: error?.name ?: "No se pudo mostrar el anuncio"
                            )
                            finishAdFlow(preloadNext = false)
                        }

                        override fun onUnityAdsShowStart(placementId: String?) {
                            android.util.Log.d(TAG, "Unity interstitial started: $placementId")
                            hasLoadedPlacement = false
                            _isAdReady.value = false
                        }

                        override fun onUnityAdsShowClick(placementId: String?) {
                            android.util.Log.d(TAG, "Unity interstitial clicked: $placementId")
                        }

                        override fun onUnityAdsShowComplete(
                            placementId: String?,
                            state: UnityAds.UnityAdsShowCompletionState?
                        ) {
                            android.util.Log.d(TAG, "Unity interstitial complete ($placementId): $state")
                            finishAdFlow(preloadNext = true)
                        }
                    }
                )
            }.onFailure { err ->
                android.util.Log.w(TAG, "UnityAds.show threw: ${err.message}")
                finishAdFlow(preloadNext = false)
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
        if (hasLoadedPlacement) {
            return showIfReady(activity, onCompleted)
        }
        if (!hasInternetConnection() || _adStatus.value is InterstitialAdStatus.Failed) {
            return showFallbackNow()
        }
        preload(preferredContext = activity)
        return false
    }

    fun showFallbackNow(): Boolean {
        if (_isAdFree.value || _isAdShowing.value) return false
        cancelPendingLoad()
        _isAdShowing.value = true
        _showFallbackAd.value = true
        return true
    }

    fun dismissFallbackAd() {
        _showFallbackAd.value = false
        _isAdShowing.value = false
        if (!_isAdFree.value && !hasLoadedPlacement && hasInternetConnection()) {
            preload(forceResetRetries = true)
        }
    }

    /**
     * Called from MainActivity ON_RESUME. If Unity's AdUnitActivity stalled or was dismissed via
     * system gesture without firing onUnityAdsShowComplete, unlock playback cleanly.
     */
    fun onHostResumed() {
        if (isUnityActivityShowing &&
            System.currentTimeMillis() - unityShowRequestedAtMs > 1_200L
        ) {
            android.util.Log.w(TAG, "Host resumed while Unity ad was marked showing; recovering playback state")
            cancelShowWatchdog()
            isUnityActivityShowing = false
            activeUnityShowCancelCallback = null
            _isAdShowing.value = false
        }
    }

    private fun scheduleShowWatchdog() {
        cancelShowWatchdog()
        val runnable = Runnable {
            showWatchdogRunnable = null
            if (isUnityActivityShowing) {
                android.util.Log.w(
                    TAG,
                    "Unity ad exceeded ${SHOW_TIMEOUT_MS}ms without completing (likely stalled progress bar); rescuing user back to player."
                )
                activeUnityShowCancelCallback?.invoke()
            }
        }
        showWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, SHOW_TIMEOUT_MS)
    }

    private fun cancelShowWatchdog() {
        showWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        showWatchdogRunnable = null
    }

    private fun bringHostActivityToFront() {
        runCatching {
            val intent = Intent(appContext, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            appContext.startActivity(intent)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val TAG = "KitsuneUnityAds"
        const val DEFAULT_UNITY_GAME_ID = "800458776"
        const val DEFAULT_UNITY_PLACEMENT_ID = "BP_Interstitial_Android"
        const val UNITY_TEST_MODE = false
        const val MAX_AUTO_RETRIES = 1
        const val INIT_WAIT_MAX_MS = 4_000L
        const val SHOW_TIMEOUT_MS = 28_000L
        private const val CODE_NO_NETWORK = -10
        private const val CODE_SHOW_TIMEOUT = -11
    }
}

val LocalInterstitialAdManager = staticCompositionLocalOf<InterstitialAdManager?> { null }
