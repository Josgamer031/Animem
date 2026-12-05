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
    val statusError: String? = null,
    val isSendingMedia: Boolean = false
) {
    /** True when either a DLNA Smart TV or a Smart TV Web Receiver browser is actively connected. */
    val isPresentationShowing: Boolean
        get() = connectedDlnaDevice != null || (isWebReceiverEnabled && webReceiverClientConnected)

    val connectedTargetName: String
        get() = when {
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
}

val LocalTvCastController = staticCompositionLocalOf<TvScreenCastController?> { null }

/**
 * Fully independent Wi-Fi Smart TV casting controller.
 * Does NOT use Android screen mirroring / Display Presentation.
 * Streams video directly via embedded LocalCastServer (header-injecting HLS/MP4 proxy)
 * to either:
 *  1. Auto-discovered UPnP / DLNA Smart TVs (Samsung, LG, Android TV, Roku, Xbox, Kodi).
 *  2. The built-in KitsuneStream Smart TV Web Receiver (`http://<lan-ip>:<port>`).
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

    private val dlnaClient = DlnaCastClient(appContext, okHttpClient)
    private val localServer = LocalCastServer(
        okHttpClient = okHttpClient,
        onWebClientStatus = { status -> handleWebClientHeartbeat(status) }
    )

    private val _uiState = MutableStateFlow(TvCastUiState())
    val uiState: StateFlow<TvCastUiState> = _uiState.asStateFlow()

    private var currentMediaSource: CastMediaSource? = null
    private var lastLoadedMediaKeyOnDlna: String = ""
    private var lastKnownStartPositionMs: Long = 0L
    private var lastWebClientSeenMs: Long = 0L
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

    /**
     * Intentionally does NOT stop casting when the Activity goes to background so the user
     * can switch apps or lock the phone screen while the TV keeps playing independently.
     */
    fun onHostStopped() {
        // Independent cast stays alive in background via TvCastForegroundService.
    }

    fun release() {
        TvCastForegroundService.onStopRequested = null
        pollJob?.cancel()
        scanJob?.cancel()
        localServer.stop()
        TvCastForegroundService.stop(appContext)
        scope.cancel()
    }

    fun updateTheme(
        @Suppress("UNUSED_PARAMETER") colorTheme: AppColorTheme,
        @Suppress("UNUSED_PARAMETER") amoledBlack: Boolean
    ) {
        // No local Presentation window needed for independent casting.
    }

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

    fun scanForDlnaDevices() {
        refreshNetworkStatus()
        if (scanJob?.isActive == true) return
        scanJob = scope.launch {
            _uiState.update { it.copy(isScanningDlna = true, statusError = null) }
            val found = runCatching { dlnaClient.discoverRenderers() }.getOrDefault(emptyList())
            _uiState.update { state ->
                val connected = state.connectedDlnaDevice?.let { prev ->
                    found.firstOrNull { it.id == prev.id } ?: prev
                }
                val merged = if (connected != null && found.none { it.id == connected.id }) {
                    listOf(connected) + found
                } else {
                    found
                }
                state.copy(
                    discoveredDlnaDevices = merged,
                    connectedDlnaDevice = connected,
                    isScanningDlna = false,
                    hasScannedDlnaOnce = true
                )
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
            lastLoadedMediaKeyOnDlna = ""
            _uiState.update {
                it.copy(
                    mode = IndependentCastMode.DLNA,
                    connectedDlnaDevice = device,
                    isSharingEnabled = true,
                    isVideoRoutedToTv = true,
                    statusError = null
                )
            }
            updateForegroundService()
            val media = currentMediaSource
            if (media != null) {
                sendCurrentMediaToDlna(device, media, lastKnownStartPositionMs)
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
                    it.copy(
                        isWebReceiverEnabled = true,
                        webReceiverUrl = url,
                        hasWifiIp = true,
                        isSharingEnabled = true,
                        isVideoRoutedToTv = true,
                        mode = if (it.connectedDlnaDevice != null) IndependentCastMode.DLNA else IndependentCastMode.WEB_RECEIVER,
                        statusError = null
                    )
                }
                val media = currentMediaSource
                if (media != null && _uiState.value.isVideoRoutedToTv) {
                    localServer.setMedia(media, startPositionMs = lastKnownStartPositionMs, autoPlay = true)
                }
                updateForegroundService()
            } else {
                lastWebClientSeenMs = 0L
                val stillDlna = _uiState.value.connectedDlnaDevice != null
                if (!stillDlna) {
                    localServer.setMedia(null)
                    localServer.stop()
                }
                _uiState.update {
                    it.copy(
                        isWebReceiverEnabled = false,
                        webReceiverUrl = if (stillDlna) it.webReceiverUrl else null,
                        webReceiverClientConnected = false,
                        webReceiverClientName = "",
                        mode = if (stillDlna) IndependentCastMode.DLNA else IndependentCastMode.NONE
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
                    localServer.setMedia(media, startPositionMs = lastKnownStartPositionMs, autoPlay = true)
                    state.connectedDlnaDevice?.let { dev ->
                        lastLoadedMediaKeyOnDlna = ""
                        sendCurrentMediaToDlna(dev, media, lastKnownStartPositionMs)
                    }
                }
            } else if (!routedToTv) {
                localServer.setMedia(null)
                state.connectedDlnaDevice?.let { dev ->
                    runCatching { dlnaClient.stop(dev) }
                }
                lastLoadedMediaKeyOnDlna = ""
                _uiState.update { it.copy(isRemotePlaying = false) }
            }
            updateForegroundService()
        }
    }

    /**
     * Registers the currently opened episode stream so independent TV casting
     * can stream it immediately (or when the user connects a TV).
     */
    fun updateActiveMediaSource(
        streamUrl: String,
        isHls: Boolean,
        headers: Map<String, String>,
        animeTitle: String,
        episodeNumber: Int,
        coverUrl: String,
        startPositionMs: Long
    ) {
        if (streamUrl.isBlank()) return
        val mediaId = "${animeTitle.hashCode()}_${episodeNumber}_${streamUrl.hashCode()}"
        val source = CastMediaSource(
            mediaId = mediaId,
            streamUrl = streamUrl,
            isHls = isHls,
            headers = headers,
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            coverUrl = coverUrl
        )
        val isNewMedia = currentMediaSource?.mediaId != mediaId
        currentMediaSource = source
        if (isNewMedia) {
            lastKnownStartPositionMs = startPositionMs.coerceAtLeast(0L)
        }
        _uiState.update {
            it.copy(
                nowPlayingTitle = animeTitle,
                nowPlayingEpisode = episodeNumber
            )
        }

        val state = _uiState.value
        if (state.isSharingEnabled && state.isVideoRoutedToTv &&
            (state.connectedDlnaDevice != null || state.isWebReceiverEnabled)
        ) {
            if (ensureServerRunning()) {
                if (isNewMedia) {
                    localServer.setMedia(source, startPositionMs = lastKnownStartPositionMs, autoPlay = true)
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

    fun updateLocalPositionHint(positionMs: Long) {
        if (!_uiState.value.isPlayingVideoOnTv) {
            lastKnownStartPositionMs = positionMs.coerceAtLeast(0L)
        }
    }

    // Legacy no-op compatibility hooks for PlayerScreen lifecycle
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
        // Keep playing independently on TV even if user leaves PlayerScreen!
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
        scope.launch {
            _uiState.update { it.copy(isRemotePlaying = true) }
            localServer.updateRemotePlayback(isPlaying = true)
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.play(dev).onFailure { err ->
                    Log.w(TAG, "DLNA play failed: ${err.message}")
                }
            }
        }
    }

    fun pauseRemote() {
        scope.launch {
            _uiState.update { it.copy(isRemotePlaying = false) }
            localServer.updateRemotePlayback(isPlaying = false)
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.pause(dev).onFailure { err ->
                    Log.w(TAG, "DLNA pause failed: ${err.message}")
                }
            }
        }
    }

    fun seekRemoteTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        scope.launch {
            _uiState.update { it.copy(remotePositionMs = target) }
            lastKnownStartPositionMs = target
            localServer.updateRemotePlayback(seekTargetMs = target)
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.seek(dev, target).onFailure { err ->
                    Log.w(TAG, "DLNA seek failed: ${err.message}")
                }
            }
        }
    }

    fun seekRemoteBy(deltaMs: Long) {
        val cur = _uiState.value.remotePositionMs
        val dur = _uiState.value.remoteDurationMs
        val raw = (cur + deltaMs).coerceAtLeast(0L)
        val clamped = if (dur > 0L) raw.coerceAtMost(dur) else raw
        seekRemoteTo(clamped)
    }

    fun toggleRemoteMute() {
        val nextMuted = !_uiState.value.isRemoteMuted
        scope.launch {
            _uiState.update { it.copy(isRemoteMuted = nextMuted) }
            localServer.updateRemotePlayback(muted = nextMuted)
            _uiState.value.connectedDlnaDevice?.let { dev ->
                dlnaClient.setMute(dev, nextMuted)
            }
        }
    }

    fun disconnectAll() {
        scope.launch {
            val dlna = _uiState.value.connectedDlnaDevice
            if (dlna != null) {
                runCatching { dlnaClient.stop(dlna) }
            }
            lastLoadedMediaKeyOnDlna = ""
            lastWebClientSeenMs = 0L
            localServer.setMedia(null)
            localServer.stop()
            TvCastForegroundService.stop(appContext)
            _uiState.update {
                it.copy(
                    mode = IndependentCastMode.NONE,
                    connectedDlnaDevice = null,
                    isWebReceiverEnabled = false,
                    webReceiverUrl = null,
                    webReceiverClientConnected = false,
                    webReceiverClientName = "",
                    isRemotePlaying = false,
                    isRemoteMuted = false,
                    isSendingMedia = false,
                    statusError = null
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
        val displayTitle = if (media.episodeNumber > 0) {
            "${media.animeTitle} - Ep. ${media.episodeNumber}"
        } else {
            media.animeTitle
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
            _uiState.update {
                it.copy(
                    isSendingMedia = false,
                    isRemotePlaying = true,
                    remotePositionMs = startPositionMs,
                    statusError = null
                )
            }
            updateForegroundService()
        }.onFailure { err ->
            Log.w(TAG, "DLNA loadAndPlay failed: ${err.message}")
            _uiState.update {
                it.copy(
                    isSendingMedia = false,
                    statusError = "El TV no aceptó este formato por DLNA. Prueba el Receptor Web TV abajo."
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
        _uiState.update { state ->
            val updatedPos = if (status.durationMs > 0L || status.positionMs > 0L) {
                status.positionMs
            } else {
                state.remotePositionMs
            }
            val updatedDur = if (status.durationMs > 0L) status.durationMs else state.remoteDurationMs
            val updatedPlaying = if (status.durationMs > 0L || status.positionMs > 0L) {
                status.isPlaying
            } else {
                state.isRemotePlaying
            }
            if (updatedPos > 0L) lastKnownStartPositionMs = updatedPos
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
                localServer.setMedia(media, startPositionMs = lastKnownStartPositionMs, autoPlay = true)
            }
            updateForegroundService()
        }
    }

    private fun startStatusMonitor() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val state = _uiState.value
                // Expire Web Receiver badge if browser stopped polling for > 8s
                if (state.webReceiverClientConnected &&
                    lastWebClientSeenMs > 0L &&
                    System.currentTimeMillis() - lastWebClientSeenMs > 8_000L
                ) {
                    _uiState.update {
                        it.copy(
                            webReceiverClientConnected = false,
                            isRemotePlaying = if (it.connectedDlnaDevice == null) false else it.isRemotePlaying
                        )
                    }
                    updateForegroundService()
                }
                // Poll DLNA playback position/state
                val dlna = state.connectedDlnaDevice
                if (dlna != null && state.isVideoRoutedToTv && lastLoadedMediaKeyOnDlna.isNotEmpty()) {
                    val snap = dlnaClient.getPositionSnapshot(dlna)
                    if (snap != null) {
                        if (snap.positionMs > 0L) lastKnownStartPositionMs = snap.positionMs
                        _uiState.update {
                            it.copy(
                                remotePositionMs = snap.positionMs,
                                remoteDurationMs = if (snap.durationMs > 0L) snap.durationMs else it.remoteDurationMs,
                                isRemotePlaying = snap.isPlaying
                            )
                        }
                    }
                }
                delay(2_000L)
            }
        }
    }

    private fun updateForegroundService() {
        val state = _uiState.value
        val active = state.connectedDlnaDevice != null || state.isWebReceiverEnabled
        if (active) {
            val tvName = state.connectedTargetName.ifBlank { "Receptor Web TV" }
            val mediaLabel = if (state.nowPlayingTitle.isNotBlank() && state.isVideoRoutedToTv) {
                "${state.nowPlayingTitle} · Ep. ${state.nowPlayingEpisode}"
            } else {
                ""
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
