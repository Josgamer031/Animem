package com.example.tvcast

import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.model.AppColorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

enum class IndependentCastMode {
    NONE,
    CHROMECAST,
    DLNA,
    WEB_RECEIVER
}

data class TvExternalDisplayInfo(
    val displayId: Int,
    val name: String,
    val widthPx: Int = 1920,
    val heightPx: Int = 1080
)

data class TvCastUiState(
    val mode: IndependentCastMode = IndependentCastMode.NONE,
    val discoveredChromecasts: List<ChromecastDevice> = emptyList(),
    val connectedChromecast: ChromecastDevice? = null,
    val discoveredDlnaDevices: List<DlnaRendererDevice> = emptyList(),
    val connectedDlnaDevice: DlnaRendererDevice? = null,
    val isScanningDlna: Boolean = false,
    val hasScannedDlnaOnce: Boolean = false,
    val isWebReceiverEnabled: Boolean = false,
    val webReceiverUrl: String? = null,
    val webReceiverClientConnected: Boolean = false,
    val webReceiverClientName: String = "",
    val hasWifiIp: Boolean = true,
    val isSharingEnabled: Boolean = true,
    val isVideoRoutedToTv: Boolean = true,
    val isRemotePlaying: Boolean = false,
    val isRemoteMuted: Boolean = false,
    val remotePositionMs: Long = 0L,
    val remoteDurationMs: Long = 0L,
    val nowPlayingTitle: String = "",
    val nowPlayingEpisode: Int = 0,
    val nowPlayingCoverUrl: String = "",
    val isClipOnly: Boolean = false,
    val activeShortId: String? = null,
    val clipStartMs: Long = 0L,
    val clipEndMs: Long = 0L,
    val statusError: String? = null,
    val isSendingMedia: Boolean = false
) {
    /** True when Chromecast, DLNA Smart TV, or Smart TV Web Receiver browser is actively connected. */
    val isPresentationShowing: Boolean
        get() = connectedChromecast != null ||
            connectedDlnaDevice != null ||
            (isWebReceiverEnabled && webReceiverClientConnected)

    val connectedTargetName: String
        get() = when {
            connectedChromecast != null -> connectedChromecast.friendlyName
            connectedDlnaDevice != null -> connectedDlnaDevice.friendlyName
            isWebReceiverEnabled && webReceiverClientConnected ->
                webReceiverClientName.ifBlank { "Smart TV (Web)" }
            else -> ""
        }

    val activeDisplay: TvExternalDisplayInfo?
        get() = if (isPresentationShowing) {
            TvExternalDisplayInfo(
                displayId = connectedTargetName.hashCode(),
                name = connectedTargetName.ifBlank { "Smart TV" }
            )
        } else {
            null
        }

    val isPlayingVideoOnTv: Boolean
        get() = isPresentationShowing && isSharingEnabled && isVideoRoutedToTv && nowPlayingTitle.isNotBlank()

    val isCastingShortClip: Boolean
        get() = isPresentationShowing && isSharingEnabled && isVideoRoutedToTv && isClipOnly && !activeShortId.isNullOrBlank()
}

val LocalTvCastController = staticCompositionLocalOf<TvScreenCastController?> { null }

/**
 * Fully independent Wi-Fi Smart TV casting controller.
 * Supports:
 *  1. Chromecast / Google TV / Android TV (CastV2 mDNS `_googlecast._tcp.` + port 8009 TLS).
 *  2. UPnP / DLNA Smart TVs (Samsung, LG, Android TV, Roku, Xbox, Kodi).
 *  3. Built-in KitsuneStream Smart TV Web Receiver (`http://<lan-ip>:<port>`).
 * Keeps running in the background via [TvCastForegroundService] even when the user
 * minimizes the app or turns off the phone screen.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class TvScreenCastController(
    context: Context,
    okHttpClient: OkHttpClient = OkHttpClient()
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val chromecastClient = ChromecastClient(appContext)
    private val dlnaClient = DlnaCastClient(appContext, okHttpClient)
    private val localServer = LocalCastServer(
        okHttpClient = okHttpClient,
        onWebClientStatus = { status -> handleWebClientHeartbeat(status) }
    )

    private val _uiState = MutableStateFlow(TvCastUiState())
    val uiState: StateFlow<TvCastUiState> = _uiState.asStateFlow()

    private var currentMediaSource: CastMediaSource? = null
    private var lastLoadedMediaKeyOnDlna: String = ""
    private var lastLoadedMediaKeyOnCast: String = ""
    private var lastKnownStartPositionMs: Long = 0L
    private var lastKnownDurationMs: Long = 0L
    private var lastWebClientSeenMs: Long = 0L
    private var lastManualCommandAtMs: Long = 0L
    private var lastTvClockSyncAtMs: Long = 0L
    private var scanJob: Job? = null
    private var pollJob: Job? = null

    init {
        TvCastForegroundService.onStopRequested = {
            scope.launch { disconnectAll() }
        }
        startStatusMonitor()
    }

    fun onHostStarted(@Suppress("UNUSED_PARAMETER") activity: ComponentActivity) {
        refreshNetworkStatus()
    }

    fun onHostStopped() {
        // Independent cast stays alive in background via TvCastForegroundService.
    }

    fun release() {
        TvCastForegroundService.onStopRequested = null
        pollJob?.cancel()
        scanJob?.cancel()
        scope.launch { runCatching { chromecastClient.disconnect() } }
        localServer.stop()
        TvCastForegroundService.stop(appContext)
        scope.cancel()
    }

    fun updateTheme(
        @Suppress("UNUSED_PARAMETER") colorTheme: AppColorTheme,
        @Suppress("UNUSED_PARAMETER") amoledBlack: Boolean
    ) = Unit

    fun refreshNetworkStatus() {
        val ip = LocalCastServer.findLocalIpv4Address()
        val url = if (localServer.isRunning() && ip != null) {
            "http://$ip:${localServer.boundPort}"
        } else {
            null
        }
        _uiState.update {
            it.copy(
                hasWifiIp = ip != null,
                webReceiverUrl = url ?: it.webReceiverUrl
            )
        }
    }

    /** Discovers both Chromecast and DLNA Smart TVs concurrently on Wi-Fi. */
    fun scanForDevices() = scanForDlnaDevices()

    fun scanForDlnaDevices() {
        refreshNetworkStatus()
        if (scanJob?.isActive == true) return
        scanJob = scope.launch {
            _uiState.update { it.copy(isScanningDlna = true, statusError = null) }
            val castDeferred = async { runCatching { chromecastClient.discoverDevices(2_800L) }.getOrDefault(emptyList()) }
            val dlnaDeferred = async { runCatching { dlnaClient.discoverRenderers(2_800) }.getOrDefault(emptyList()) }
            val foundCast = castDeferred.await()
            val foundDlna = dlnaDeferred.await()

            _uiState.update { state ->
                val connectedCast = state.connectedChromecast?.let { prev ->
                    foundCast.firstOrNull { it.id == prev.id } ?: prev
                }
                val mergedCast = if (connectedCast != null && foundCast.none { it.id == connectedCast.id }) {
                    listOf(connectedCast) + foundCast
                } else {
                    foundCast
                }

                val connectedDlna = state.connectedDlnaDevice?.let { prev ->
                    foundDlna.firstOrNull { it.id == prev.id } ?: prev
                }
                val mergedDlna = if (connectedDlna != null && foundDlna.none { it.id == connectedDlna.id }) {
                    listOf(connectedDlna) + foundDlna
                } else {
                    foundDlna
                }

                state.copy(
                    discoveredChromecasts = mergedCast,
                    connectedChromecast = connectedCast,
                    discoveredDlnaDevices = mergedDlna,
                    connectedDlnaDevice = connectedDlna,
                    isScanningDlna = false,
                    hasScannedDlnaOnce = true
                )
            }
        }
    }

    fun connectChromecast(device: ChromecastDevice) {
        scope.launch {
            val started = ensureServerRunning()
            if (!started) {
                _uiState.update {
                    it.copy(statusError = "Conéctate a una red Wi-Fi para transmitir a ${device.friendlyName}.")
                }
                return@launch
            }
            // Stop previous DLNA session cleanly if switching
            _uiState.value.connectedDlnaDevice?.let { prevDlna ->
                runCatching { dlnaClient.stop(prevDlna) }
            }
            lastLoadedMediaKeyOnDlna = ""
            lastLoadedMediaKeyOnCast = ""
            _uiState.update {
                it.copy(
                    mode = IndependentCastMode.CHROMECAST,
                    connectedChromecast = device,
                    connectedDlnaDevice = null,
                    isSharingEnabled = true,
                    isVideoRoutedToTv = true,
                    isSendingMedia = true,
                    statusError = null
                )
            }
            val connRes = chromecastClient.connect(device)
            if (connRes.isFailure) {
                _uiState.update {
                    it.copy(
                        mode = if (it.isWebReceiverEnabled) IndependentCastMode.WEB_RECEIVER else IndependentCastMode.NONE,
                        connectedChromecast = null,
                        isSendingMedia = false,
                        statusError = "No se pudo conectar a ${device.friendlyName}. Verifica que estén en el mismo Wi-Fi."
                    )
                }
                return@launch
            }
            updateForegroundService()
            val media = currentMediaSource
            if (media != null) {
                sendCurrentMediaToChromecast(
                    device = device,
                    media = media,
                    startPositionMs = if (media.isClipOnly) media.clipStartMs else lastKnownStartPositionMs
                )
            } else {
                _uiState.update { it.copy(isSendingMedia = false) }
            }
        }
    }

    fun connectDlnaDevice(device: DlnaRendererDevice) {
        scope.launch {
            val started = ensureServerRunning()
            if (!started) {
                _uiState.update {
                    it.copy(statusError = "Conéctate a una red Wi-Fi para transmitir a ${device.friendlyName}.")
                }
                return@launch
            }
            // Stop previous Chromecast session cleanly if switching
            if (_uiState.value.connectedChromecast != null) {
                runCatching { chromecastClient.disconnect() }
            }
            lastLoadedMediaKeyOnCast = ""
            lastLoadedMediaKeyOnDlna = ""
            _uiState.update {
                it.copy(
                    mode = IndependentCastMode.DLNA,
                    connectedDlnaDevice = device,
                    connectedChromecast = null,
                    isSharingEnabled = true,
                    isVideoRoutedToTv = true,
                    statusError = null
                )
            }
            updateForegroundService()
            val media = currentMediaSource
            if (media != null) {
                sendCurrentMediaToDlna(
                    device = device,
                    media = media,
                    startPositionMs = if (media.isClipOnly) media.clipStartMs else lastKnownStartPositionMs
                )
            }
        }
    }

    fun setWebReceiverEnabled(enabled: Boolean) {
        scope.launch {
            if (enabled) {
                val started = ensureServerRunning()
                val url = localServer.getBaseUrl()
                if (!started || url == null) {
                    _uiState.update {
                        it.copy(
                            isWebReceiverEnabled = false,
                            hasWifiIp = false,
                            statusError = "Conéctate a una red Wi-Fi para activar el receptor TV."
                        )
                    }
                    return@launch
                }
                _uiState.update {
                    val activeMode = when {
                        it.connectedChromecast != null -> IndependentCastMode.CHROMECAST
                        it.connectedDlnaDevice != null -> IndependentCastMode.DLNA
                        else -> IndependentCastMode.WEB_RECEIVER
                    }
                    it.copy(
                        isWebReceiverEnabled = true,
                        webReceiverUrl = url,
                        hasWifiIp = true,
                        isSharingEnabled = true,
                        isVideoRoutedToTv = true,
                        mode = activeMode,
                        statusError = null
                    )
                }
                val media = currentMediaSource
                if (media != null && _uiState.value.isVideoRoutedToTv) {
                    val start = if (media.isClipOnly) media.clipStartMs else lastKnownStartPositionMs
                    localServer.setMedia(media, startPositionMs = start, autoPlay = true)
                }
                updateForegroundService()
            } else {
                lastWebClientSeenMs = 0L
                val stillCast = _uiState.value.connectedChromecast != null
                val stillDlna = _uiState.value.connectedDlnaDevice != null
                if (!stillCast && !stillDlna) {
                    localServer.setMedia(null)
                    localServer.stop()
                }
                _uiState.update {
                    val nextMode = when {
                        stillCast -> IndependentCastMode.CHROMECAST
                        stillDlna -> IndependentCastMode.DLNA
                        else -> IndependentCastMode.NONE
                    }
                    it.copy(
                        isWebReceiverEnabled = false,
                        webReceiverUrl = if (stillCast || stillDlna) it.webReceiverUrl else null,
                        webReceiverClientConnected = false,
                        webReceiverClientName = "",
                        mode = nextMode
                    )
                }
                updateForegroundService()
            }
        }
    }

    fun setSharingEnabled(enabled: Boolean) {
        if (!enabled) {
            setVideoRoutedToTv(false)
        }
        _uiState.update { it.copy(isSharingEnabled = enabled) }
    }

    fun setVideoRoutedToTv(routedToTv: Boolean) {
        scope.launch {
            _uiState.update { it.copy(isVideoRoutedToTv = routedToTv, statusError = null) }
            val state = _uiState.value
            val media = currentMediaSource
            if (routedToTv && media != null && state.isPresentationShowing && state.isSharingEnabled) {
                if (ensureServerRunning()) {
                    val start = if (media.isClipOnly) media.clipStartMs else lastKnownStartPositionMs
                    localServer.setMedia(media, startPositionMs = start, autoPlay = true)
                    state.connectedChromecast?.let { cc ->
                        lastLoadedMediaKeyOnCast = ""
                        sendCurrentMediaToChromecast(cc, media, start)
                    }
                    state.connectedDlnaDevice?.let { dev ->
                        lastLoadedMediaKeyOnDlna = ""
                        sendCurrentMediaToDlna(dev, media, start)
                    }
                }
            } else if (!routedToTv) {
                localServer.setMedia(null)
                state.connectedChromecast?.let {
                    runCatching { chromecastClient.stop() }
                }
                state.connectedDlnaDevice?.let { dev ->
                    runCatching { dlnaClient.stop(dev) }
                }
                lastLoadedMediaKeyOnCast = ""
                lastLoadedMediaKeyOnDlna = ""
                _uiState.update { it.copy(isRemotePlaying = false) }
            }
            updateForegroundService()
        }
    }

    /**
     * Registers the currently opened full episode stream so independent TV casting
     * can stream it immediately (or when the user connects a TV).
     */
    fun updateActiveMediaSource(
        streamUrl: String,
        isHls: Boolean,
        headers: Map<String, String>,
        animeTitle: String,
        episodeNumber: Int,
        coverUrl: String,
        startPositionMs: Long,
        durationHintMs: Long = 0L
    ) {
        if (streamUrl.isBlank()) return
        val mediaId = "ep_${animeTitle.hashCode()}_${episodeNumber}_${streamUrl.hashCode()}"
        val source = CastMediaSource(
            mediaId = mediaId,
            streamUrl = streamUrl,
            isHls = isHls,
            headers = headers,
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            coverUrl = coverUrl,
            isClipOnly = false
        )
        val isNewMedia = currentMediaSource?.mediaId != mediaId
        currentMediaSource = source
        if (isNewMedia) {
            lastKnownStartPositionMs = startPositionMs.coerceAtLeast(0L)
            lastKnownDurationMs = durationHintMs.coerceAtLeast(0L)
        } else if (durationHintMs > 0L) {
            lastKnownDurationMs = durationHintMs
        }
        _uiState.update {
            it.copy(
                nowPlayingTitle = animeTitle,
                nowPlayingEpisode = episodeNumber,
                nowPlayingCoverUrl = coverUrl,
                isClipOnly = false,
                activeShortId = null,
                clipStartMs = 0L,
                clipEndMs = 0L,
                remoteDurationMs = if (durationHintMs > 0L && (isNewMedia || it.remoteDurationMs <= 0L)) {
                    durationHintMs
                } else if (isNewMedia) {
                    0L
                } else {
                    it.remoteDurationMs
                },
                remotePositionMs = if (isNewMedia) startPositionMs.coerceAtLeast(0L) else it.remotePositionMs
            )
        }

        val state = _uiState.value
        if (state.isSharingEnabled && state.isVideoRoutedToTv &&
            (state.connectedChromecast != null || state.connectedDlnaDevice != null || state.isWebReceiverEnabled)
        ) {
            if (ensureServerRunning()) {
                if (isNewMedia) {
                    localServer.setMedia(source, startPositionMs = lastKnownStartPositionMs, autoPlay = true)
                }
                state.connectedChromecast?.let { cc ->
                    if (lastLoadedMediaKeyOnCast != mediaId) {
                        scope.launch {
                            sendCurrentMediaToChromecast(cc, source, lastKnownStartPositionMs)
                        }
                    }
                }
                state.connectedDlnaDevice?.let { dev ->
                    if (lastLoadedMediaKeyOnDlna != mediaId) {
                        scope.launch {
                            sendCurrentMediaToDlna(dev, source, lastKnownStartPositionMs)
                        }
                    }
                }
                updateForegroundService()
            }
        }
    }

    /**
     * Streams ONLY the Short video clip independently to the connected TV (hiding info overlay on TV),
     * while the phone acts as the companion card showing anime, info, episode, and clip controls.
     */
    fun castShortClip(
        shortId: String,
        streamUrl: String,
        isHls: Boolean,
        headers: Map<String, String>,
        animeTitle: String,
        episodeNumber: Int,
        coverUrl: String,
        clipStartMs: Long,
        clipEndMs: Long
    ) {
        if (streamUrl.isBlank()) return
        val safeStart = clipStartMs.coerceAtLeast(0L)
        val safeEnd = clipEndMs.coerceAtLeast(safeStart + 1_000L)
        val mediaId = "short_${shortId}_${safeStart}_${safeEnd}"
        val source = CastMediaSource(
            mediaId = mediaId,
            streamUrl = streamUrl,
            isHls = isHls,
            headers = headers,
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            coverUrl = coverUrl,
            clipStartMs = safeStart,
            clipEndMs = safeEnd,
            isClipOnly = true
        )
        val isNewMedia = currentMediaSource?.mediaId != mediaId
        currentMediaSource = source
        lastKnownStartPositionMs = safeStart
        lastKnownDurationMs = (safeEnd - safeStart).coerceAtLeast(1_000L)
        _uiState.update {
            it.copy(
                nowPlayingTitle = animeTitle,
                nowPlayingEpisode = episodeNumber,
                nowPlayingCoverUrl = coverUrl,
                isClipOnly = true,
                activeShortId = shortId,
                clipStartMs = safeStart,
                clipEndMs = safeEnd,
                remotePositionMs = if (isNewMedia) safeStart else it.remotePositionMs,
                remoteDurationMs = safeEnd,
                isSharingEnabled = true,
                isVideoRoutedToTv = true
            )
        }

        val state = _uiState.value
        if (state.connectedChromecast != null || state.connectedDlnaDevice != null || state.isWebReceiverEnabled) {
            if (ensureServerRunning()) {
                if (isNewMedia) {
                    localServer.setMedia(source, startPositionMs = safeStart, autoPlay = true)
                }
                state.connectedChromecast?.let { cc ->
                    if (lastLoadedMediaKeyOnCast != mediaId) {
                        scope.launch {
                            sendCurrentMediaToChromecast(cc, source, safeStart)
                        }
                    }
                }
                state.connectedDlnaDevice?.let { dev ->
                    if (lastLoadedMediaKeyOnDlna != mediaId) {
                        scope.launch {
                            sendCurrentMediaToDlna(dev, source, safeStart)
                        }
                    }
                }
                updateForegroundService()
            }
        }
    }

    fun updateLocalPositionHint(positionMs: Long, durationMs: Long = 0L) {
        if (!_uiState.value.isPlayingVideoOnTv) {
            lastKnownStartPositionMs = positionMs.coerceAtLeast(0L)
        }
        if (durationMs > 0L) {
            lastKnownDurationMs = durationMs
            _uiState.update { state ->
                if (!state.isClipOnly && state.remoteDurationMs <= 0L) {
                    state.copy(remoteDurationMs = durationMs)
                } else {
                    state
                }
            }
        }
    }

    // Legacy compatibility hooks for PlayerScreen lifecycle
    fun attachVideoPlayer(
        @Suppress("UNUSED_PARAMETER") player: ExoPlayer,
        animeTitle: String,
        episodeNumber: Int,
        @Suppress("UNUSED_PARAMETER") resizeMode: Int
    ) {
        _uiState.update {
            it.copy(
                nowPlayingTitle = animeTitle,
                nowPlayingEpisode = episodeNumber
            )
        }
    }

    fun updateVideoResizeMode(@Suppress("UNUSED_PARAMETER") resizeMode: Int) = Unit

    fun detachVideoPlayer(@Suppress("UNUSED_PARAMETER") player: ExoPlayer) {
        // Keep playing independently on TV even if user leaves PlayerScreen.
    }

    fun toggleRemotePlayPause() {
        val state = _uiState.value
        if (state.isRemotePlaying) {
            pauseRemote()
        } else {
            playRemote()
        }
    }

    fun playRemote() {
        lastManualCommandAtMs = System.currentTimeMillis()
        scope.launch {
            _uiState.update { it.copy(isRemotePlaying = true, statusError = null) }
            localServer.updateRemotePlayback(isPlaying = true)
            _uiState.value.connectedChromecast?.let {
                chromecastClient.play().onFailure { err ->
                    Log.w(TAG, "Chromecast play failed: ${err.message}")
                }
            }
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.play(dev).onFailure { err ->
                    Log.w(TAG, "DLNA play failed: ${err.message}")
                }
            }
        }
    }

    fun pauseRemote() {
        lastManualCommandAtMs = System.currentTimeMillis()
        scope.launch {
            _uiState.update { it.copy(isRemotePlaying = false, statusError = null) }
            localServer.updateRemotePlayback(isPlaying = false)
            _uiState.value.connectedChromecast?.let {
                chromecastClient.pause().onFailure { err ->
                    Log.w(TAG, "Chromecast pause failed: ${err.message}")
                }
            }
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.pause(dev).onFailure { err ->
                    Log.w(TAG, "DLNA pause failed: ${err.message}")
                }
            }
        }
    }

    fun seekRemoteTo(positionMs: Long) {
        val state = _uiState.value
        val target = if (state.isClipOnly && state.clipEndMs > state.clipStartMs) {
            positionMs.coerceIn(state.clipStartMs, state.clipEndMs)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        lastManualCommandAtMs = System.currentTimeMillis()
        scope.launch {
            _uiState.update { it.copy(remotePositionMs = target, statusError = null) }
            lastKnownStartPositionMs = target
            localServer.updateRemotePlayback(seekTargetMs = target)
            _uiState.value.connectedChromecast?.let {
                chromecastClient.seek(target).onFailure { err ->
                    Log.w(TAG, "Chromecast seek failed: ${err.message}")
                }
            }
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.seek(dev, target).onFailure { err ->
                    Log.w(TAG, "DLNA seek failed: ${err.message}")
                }
            }
        }
    }

    fun seekRemoteBy(deltaMs: Long) {
        val state = _uiState.value
        val cur = state.remotePositionMs
        val dur = state.remoteDurationMs.takeIf { it > 0L } ?: lastKnownDurationMs
        val raw = (cur + deltaMs).coerceAtLeast(if (state.isClipOnly) state.clipStartMs else 0L)
        val maxBound = if (state.isClipOnly && state.clipEndMs > state.clipStartMs) state.clipEndMs else dur
        val clamped = if (maxBound > 0L) raw.coerceAtMost(maxBound) else raw
        seekRemoteTo(clamped)
    }

    fun restartRemoteClip() {
        val state = _uiState.value
        if (state.isClipOnly) {
            seekRemoteTo(state.clipStartMs)
            if (!state.isRemotePlaying) playRemote()
        }
    }

    fun toggleRemoteMute() {
        val nextMuted = !_uiState.value.isRemoteMuted
        lastManualCommandAtMs = System.currentTimeMillis()
        scope.launch {
            _uiState.update { it.copy(isRemoteMuted = nextMuted) }
            localServer.updateRemotePlayback(muted = nextMuted)
            _uiState.value.connectedChromecast?.let {
                chromecastClient.setMute(nextMuted)
            }
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.setMute(dev, nextMuted)
            }
        }
    }

    fun disconnectAll() {
        scope.launch {
            if (_uiState.value.connectedChromecast != null) {
                runCatching { chromecastClient.disconnect() }
            }
            val dlna = _uiState.value.connectedDlnaDevice
            if (dlna != null) {
                runCatching { dlnaClient.stop(dlna) }
            }
            lastLoadedMediaKeyOnCast = ""
            lastLoadedMediaKeyOnDlna = ""
            lastWebClientSeenMs = 0L
            localServer.setMedia(null)
            localServer.stop()
            TvCastForegroundService.stop(appContext)
            _uiState.update {
                it.copy(
                    mode = IndependentCastMode.NONE,
                    connectedChromecast = null,
                    connectedDlnaDevice = null,
                    isWebReceiverEnabled = false,
                    webReceiverUrl = null,
                    webReceiverClientConnected = false,
                    webReceiverClientName = "",
                    isRemotePlaying = false,
                    isRemoteMuted = false,
                    isSendingMedia = false,
                    isClipOnly = false,
                    activeShortId = null,
                    clipStartMs = 0L,
                    clipEndMs = 0L,
                    statusError = null
                )
            }
        }
    }

    private suspend fun sendCurrentMediaToChromecast(
        device: ChromecastDevice,
        media: CastMediaSource,
        startPositionMs: Long
    ) {
        localServer.setMedia(media, startPositionMs = startPositionMs, autoPlay = true)
        val proxiedUrl = localServer.getProxiedStreamUrl(media)
        if (proxiedUrl == null) {
            _uiState.update {
                it.copy(isSendingMedia = false, statusError = "No se encontró IP Wi-Fi local para enviar el video.")
            }
            return
        }
        _uiState.update { it.copy(isSendingMedia = true, statusError = null) }
        val subtitle = if (media.episodeNumber > 0) "Episodio ${media.episodeNumber}" else ""
        val result = chromecastClient.loadAndPlay(
            device = device,
            streamUrl = proxiedUrl,
            title = media.animeTitle,
            subtitle = subtitle,
            coverUrl = media.coverUrl,
            isHls = media.isHls,
            startPositionMs = startPositionMs,
            isClipOnly = media.isClipOnly
        )
        result.onSuccess {
            lastLoadedMediaKeyOnCast = media.mediaId
            lastManualCommandAtMs = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    isSendingMedia = false,
                    isRemotePlaying = true,
                    remotePositionMs = startPositionMs,
                    remoteDurationMs = if (media.isClipOnly) {
                        media.clipEndMs
                    } else {
                        it.remoteDurationMs.takeIf { d -> d > 0L } ?: lastKnownDurationMs
                    },
                    statusError = null
                )
            }
            updateForegroundService()
        }.onFailure { err ->
            Log.w(TAG, "Chromecast loadAndPlay failed: ${err.message}")
            _uiState.update {
                it.copy(
                    isSendingMedia = false,
                    statusError = "Chromecast no pudo cargar este stream. Prueba otro servidor o el Receptor Web TV."
                )
            }
        }
    }

    private suspend fun sendCurrentMediaToDlna(
        device: DlnaRendererDevice,
        media: CastMediaSource,
        startPositionMs: Long
    ) {
        localServer.setMedia(media, startPositionMs = startPositionMs, autoPlay = true)
        val proxiedUrl = localServer.getProxiedStreamUrl(media)
        if (proxiedUrl == null) {
            _uiState.update {
                it.copy(statusError = "No se encontró IP Wi-Fi local para enviar el video.")
            }
            return
        }
        _uiState.update { it.copy(isSendingMedia = true, statusError = null) }
        val displayTitle = when {
            media.isClipOnly -> "Clip"
            media.episodeNumber > 0 -> "${media.animeTitle} - Ep. ${media.episodeNumber}"
            else -> media.animeTitle
        }
        val result = dlnaClient.loadAndPlay(
            device = device,
            streamUrl = proxiedUrl,
            title = displayTitle,
            isHls = media.isHls,
            startPositionMs = startPositionMs
        )
        result.onSuccess {
            lastLoadedMediaKeyOnDlna = media.mediaId
            lastManualCommandAtMs = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    isSendingMedia = false,
                    isRemotePlaying = true,
                    remotePositionMs = startPositionMs,
                    remoteDurationMs = if (media.isClipOnly) {
                        media.clipEndMs
                    } else {
                        it.remoteDurationMs.takeIf { d -> d > 0L } ?: lastKnownDurationMs
                    },
                    statusError = null
                )
            }
            updateForegroundService()
        }.onFailure { err ->
            Log.w(TAG, "DLNA loadAndPlay failed: ${err.message}")
            _uiState.update {
                it.copy(
                    isSendingMedia = false,
                    statusError = "El TV no aceptó este formato por DLNA. Prueba Chromecast o el Receptor Web TV."
                )
            }
        }
    }

    private fun ensureServerRunning(): Boolean {
        val ip = LocalCastServer.findLocalIpv4Address()
        if (ip == null) {
            _uiState.update { it.copy(hasWifiIp = false) }
            return false
        }
        val ok = localServer.start()
        if (ok) {
            _uiState.update {
                it.copy(
                    hasWifiIp = true,
                    webReceiverUrl = "http://$ip:${localServer.boundPort}"
                )
            }
        }
        return ok
    }

    private fun handleWebClientHeartbeat(status: WebReceiverClientStatus) {
        lastWebClientSeenMs = status.lastSeenMs
        val wasConnected = _uiState.value.webReceiverClientConnected
        val withinGrace = System.currentTimeMillis() - lastManualCommandAtMs < 3_000L
        _uiState.update { state ->
            val updatedPos = if (!withinGrace && (status.durationMs > 0L || status.positionMs > 0L)) {
                lastTvClockSyncAtMs = System.currentTimeMillis()
                status.positionMs
            } else {
                state.remotePositionMs
            }
            val updatedDur = when {
                state.isClipOnly && state.clipEndMs > 0L -> state.clipEndMs
                status.durationMs > 0L -> status.durationMs
                state.remoteDurationMs > 0L -> state.remoteDurationMs
                else -> lastKnownDurationMs
            }
            val updatedPlaying = if (!withinGrace && (status.durationMs > 0L || status.positionMs > 0L)) {
                status.isPlaying
            } else {
                state.isRemotePlaying
            }
            if (updatedPos > 0L && !state.isClipOnly) lastKnownStartPositionMs = updatedPos
            state.copy(
                webReceiverClientConnected = true,
                webReceiverClientName = status.clientLabel.ifBlank { state.webReceiverClientName.ifBlank { "Smart TV (Web)" } },
                remotePositionMs = updatedPos,
                remoteDurationMs = updatedDur,
                isRemotePlaying = updatedPlaying
            )
        }
        if (!wasConnected) {
            val media = currentMediaSource
            if (media != null && _uiState.value.isSharingEnabled && _uiState.value.isVideoRoutedToTv) {
                val start = if (media.isClipOnly) media.clipStartMs else lastKnownStartPositionMs
                localServer.setMedia(media, startPositionMs = start, autoPlay = true)
            }
            updateForegroundService()
        }
    }

    private fun startStatusMonitor() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var tick = 0
            while (isActive) {
                tick++
                val now = System.currentTimeMillis()
                val state = _uiState.value
                val withinManualGrace = now - lastManualCommandAtMs < 3_500L

                // Expire Web Receiver badge if browser stopped polling for > 8s
                if (state.webReceiverClientConnected &&
                    lastWebClientSeenMs > 0L &&
                    now - lastWebClientSeenMs > 8_000L
                ) {
                    _uiState.update {
                        it.copy(
                            webReceiverClientConnected = false,
                            isRemotePlaying = if (it.connectedDlnaDevice == null && it.connectedChromecast == null) {
                                false
                            } else {
                                it.isRemotePlaying
                            }
                        )
                    }
                    updateForegroundService()
                }

                // Poll external devices every 2 seconds
                if (tick % 2 == 0) {
                    val cc = state.connectedChromecast
                    if (cc != null && state.isVideoRoutedToTv && lastLoadedMediaKeyOnCast.isNotEmpty()) {
                        val snap = chromecastClient.pollStatus()
                        if (snap != null && !withinManualGrace) {
                            lastTvClockSyncAtMs = System.currentTimeMillis()
                            if (snap.positionMs > 0L && !state.isClipOnly) {
                                lastKnownStartPositionMs = snap.positionMs
                            }
                            _uiState.update { cur ->
                                val nextDur = when {
                                    cur.isClipOnly && cur.clipEndMs > 0L -> cur.clipEndMs
                                    snap.durationMs > 0L -> snap.durationMs
                                    cur.remoteDurationMs > 0L -> cur.remoteDurationMs
                                    else -> lastKnownDurationMs
                                }
                                cur.copy(
                                    remotePositionMs = if (snap.positionMs > 0L || !snap.isPlaying) {
                                        snap.positionMs
                                    } else {
                                        cur.remotePositionMs
                                    },
                                    remoteDurationMs = nextDur,
                                    isRemotePlaying = snap.isPlaying,
                                    isRemoteMuted = snap.isMuted
                                )
                            }
                        }
                    }

                    val dlna = state.connectedDlnaDevice
                    if (dlna != null && state.isVideoRoutedToTv && lastLoadedMediaKeyOnDlna.isNotEmpty()) {
                        val snap = dlnaClient.getPositionSnapshot(dlna)
                        if (snap != null && !withinManualGrace) {
                            val hasRealPos = snap.positionMs > 0L
                            if (hasRealPos) {
                                lastTvClockSyncAtMs = System.currentTimeMillis()
                                if (!state.isClipOnly) lastKnownStartPositionMs = snap.positionMs
                            }
                            _uiState.update { cur ->
                                val nextDur = when {
                                    cur.isClipOnly && cur.clipEndMs > 0L -> cur.clipEndMs
                                    snap.durationMs > 0L -> snap.durationMs
                                    cur.remoteDurationMs > 0L -> cur.remoteDurationMs
                                    else -> lastKnownDurationMs
                                }
                                val nextPos = when {
                                    hasRealPos -> snap.positionMs
                                    snap.hasValidTransportState && !snap.isPlaying && cur.remotePositionMs == 0L -> 0L
                                    else -> cur.remotePositionMs
                                }
                                val nextPlaying = if (snap.hasValidTransportState) snap.isPlaying else cur.isRemotePlaying
                                cur.copy(
                                    remotePositionMs = nextPos,
                                    remoteDurationMs = nextDur,
                                    isRemotePlaying = nextPlaying
                                )
                            }
                        }
                    }
                }

                // Smooth 1-second progress ticker when TV is playing (covers DLNA TVs that report 00:00:00)
                val latest = _uiState.value
                if (latest.isPlayingVideoOnTv && latest.isRemotePlaying && !latest.isSendingMedia) {
                    val staleTvClock = System.currentTimeMillis() - lastTvClockSyncAtMs > 900L
                    if (staleTvClock) {
                        val nextPos = latest.remotePositionMs + 1_000L
                        val bound = if (latest.isClipOnly && latest.clipEndMs > latest.clipStartMs) {
                            latest.clipEndMs
                        } else {
                            latest.remoteDurationMs.takeIf { it > 0L } ?: lastKnownDurationMs
                        }
                        if (latest.isClipOnly && latest.clipEndMs > latest.clipStartMs && nextPos >= latest.clipEndMs) {
                            // Auto-loop Short clip on Chromecast/DLNA
                            if (latest.connectedChromecast != null || latest.connectedDlnaDevice != null) {
                                seekRemoteTo(latest.clipStartMs)
                            } else {
                                _uiState.update { it.copy(remotePositionMs = latest.clipStartMs) }
                            }
                        } else {
                            val clamped = if (bound > 0L) nextPos.coerceAtMost(bound) else nextPos
                            if (!latest.isClipOnly) lastKnownStartPositionMs = clamped
                            _uiState.update {
                                it.copy(
                                    remotePositionMs = clamped,
                                    remoteDurationMs = if (it.remoteDurationMs <= 0L && bound > 0L) bound else it.remoteDurationMs
                                )
                            }
                        }
                    } else if (latest.isClipOnly &&
                        latest.clipEndMs > latest.clipStartMs &&
                        latest.remotePositionMs >= latest.clipEndMs &&
                        (latest.connectedChromecast != null || latest.connectedDlnaDevice != null)
                    ) {
                        seekRemoteTo(latest.clipStartMs)
                    }
                }

                delay(1_000L)
            }
        }
    }

    private fun updateForegroundService() {
        val state = _uiState.value
        val active = state.connectedChromecast != null ||
            state.connectedDlnaDevice != null ||
            state.isWebReceiverEnabled
        if (active) {
            val tvName = state.connectedTargetName.ifBlank { "Receptor Web TV" }
            val mediaLabel = when {
                state.isCastingShortClip -> "Clip · ${state.nowPlayingTitle}"
                state.nowPlayingTitle.isNotBlank() && state.isVideoRoutedToTv ->
                    "${state.nowPlayingTitle} · Ep. ${state.nowPlayingEpisode}"
                else -> ""
            }
            TvCastForegroundService.startOrUpdate(appContext, tvName, mediaLabel)
        } else {
            TvCastForegroundService.stop(appContext)
        }
    }

    companion object {
        private const val TAG = "TvScreenCastController"
    }
}
