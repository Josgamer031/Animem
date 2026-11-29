package com.example.downloads

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.example.model.AnimeProvider
import com.example.model.DownloadStatus
import com.example.model.EpisodeItem
import com.example.model.OfflineEpisodeDownload
import com.example.model.OfflineStorageStats
import com.example.model.ResolvedVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

@OptIn(UnstableApi::class)
class OfflineDownloadManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val store: EpisodeDownloadStore,
    private val streamResolver: suspend (
        slug: String,
        episodeNumber: Int,
        provider: AnimeProvider,
        episodeUrl: String
    ) -> Result<ResolvedVideo>
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeResolveJobs = ConcurrentHashMap<String, Job>()

    @Volatile
    private var listenerAttached = false

    @Volatile
    private var progressTickerJob: Job? = null

    @Volatile
    private var wifiOnlyEnabled: Boolean = false

    val downloadsFlow: Flow<List<OfflineEpisodeDownload>>
        get() = store.downloadsFlow

    fun setWifiOnly(enabled: Boolean) {
        wifiOnlyEnabled = enabled
        scope.launch {
            withContext(Dispatchers.Main.immediate) {
                OfflineMediaEngine.applyNetworkRequirements(appContext, okHttpClient, enabled)
            }
        }
    }

    suspend fun getStorageStats(): OfflineStorageStats = withContext(Dispatchers.IO) {
        OfflineMediaEngine.computeStorageStats(appContext)
    }

    init {
        OfflineMediaEngine.sharedOkHttpClient = okHttpClient
        scope.launch {
            restoreHeadersAndReconcile()
        }
    }

    private suspend fun restoreHeadersAndReconcile() {
        val saved = store.getAllSnapshot()
        if (saved.isEmpty()) return
        saved.forEach { entry ->
            if (entry.streamUrl.isNotBlank() && entry.headers.isNotEmpty()) {
                OfflineMediaEngine.registerHeaders(entry.streamUrl, entry.headers)
            }
        }
        val manager = runCatching {
            withContext(Dispatchers.Main.immediate) {
                OfflineMediaEngine.getDownloadManager(appContext, okHttpClient).also {
                    ensureManagerListenerLocked(it)
                }
            }
        }.getOrNull() ?: return

        var hasOngoing = false
        saved.forEach { entry ->
            val mediaDl = runCatching { manager.downloadIndex.getDownload(entry.id) }.getOrNull()
            if (mediaDl != null) {
                syncSingleDownloadRecord(mediaDl, entry)
                if (mediaDl.state == Download.STATE_DOWNLOADING ||
                    mediaDl.state == Download.STATE_QUEUED ||
                    mediaDl.state == Download.STATE_RESTARTING
                ) {
                    hasOngoing = true
                }
            } else if (entry.status == DownloadStatus.RESOLVING ||
                entry.status == DownloadStatus.DOWNLOADING ||
                entry.status == DownloadStatus.QUEUED
            ) {
                store.updateProgress(
                    id = entry.id,
                    status = DownloadStatus.FAILED,
                    errorMessage = "La descarga se interrumpió. Toca Reintentar."
                )
            }
        }
        if (hasOngoing) {
            startProgressTicker(manager)
        }
    }

    fun enqueueDownload(
        animeSlug: String,
        animeTitle: String,
        coverUrl: String,
        episodeNumber: Int,
        episodeUrl: String,
        provider: AnimeProvider
    ) {
        val id = OfflineEpisodeDownload.buildId(provider.id, animeSlug, episodeNumber)
        if (activeResolveJobs[id]?.isActive == true) return

        val job = scope.launch {
            val existing = store.getById(id)
            if (existing?.status == DownloadStatus.COMPLETED &&
                OfflineMediaEngine.isDownloadCompletedInCache(appContext, id)
            ) {
                return@launch
            }

            val resolvingEntry = OfflineEpisodeDownload(
                id = id,
                animeSlug = animeSlug,
                animeTitle = animeTitle.ifBlank { animeSlug },
                coverUrl = coverUrl,
                episodeNumber = episodeNumber,
                episodeUrl = episodeUrl,
                providerId = provider.id,
                status = DownloadStatus.RESOLVING,
                progressPercent = 0,
                downloadedBytes = 0L,
                totalBytes = 0L,
                errorMessage = null
            )

            if (wifiOnlyEnabled && !OfflineMediaEngine.isUnmeteredNetworkAvailable(appContext)) {
                store.upsert(
                    resolvingEntry.copy(
                        status = DownloadStatus.PAUSED,
                        errorMessage = "Solo Wi-Fi activo: conéctate a Wi-Fi y toca Reintentar."
                    )
                )
                return@launch
            }

            store.upsert(resolvingEntry)

            val resolvedRes = streamResolver(animeSlug, episodeNumber, provider, episodeUrl)
            val resolved = resolvedRes.getOrNull()
            val streamUrl = resolved?.streamUrl?.trim().orEmpty()
            if (resolved == null || !resolved.isDirectStream || streamUrl.isBlank()) {
                val errMsg = resolvedRes.exceptionOrNull()?.localizedMessage
                    ?.takeIf { it.isNotBlank() }
                    ?: "No se encontró un enlace directo descargable para este episodio."
                store.updateProgress(
                    id = id,
                    status = DownloadStatus.FAILED,
                    errorMessage = errMsg
                )
                return@launch
            }

            val safeHeaders = OfflineMediaEngine.sanitizeMediaHeaders(resolved.headers)
            OfflineMediaEngine.registerHeaders(streamUrl, safeHeaders)
            val isHls = resolved.isHls ||
                streamUrl.contains(".m3u8", ignoreCase = true) ||
                streamUrl.contains("master.txt", ignoreCase = true)

            store.upsert(
                resolvingEntry.copy(
                    streamUrl = streamUrl,
                    isHls = isHls,
                    headers = safeHeaders,
                    status = DownloadStatus.QUEUED,
                    progressPercent = 0,
                    errorMessage = null
                )
            )

            val downloadRequest = runCatching {
                buildDownloadRequest(
                    downloadId = id,
                    streamUrl = streamUrl,
                    isHls = isHls,
                    headers = safeHeaders
                )
            }.getOrElse { err ->
                store.updateProgress(
                    id = id,
                    status = DownloadStatus.FAILED,
                    errorMessage = err.localizedMessage ?: "No se pudo preparar la descarga."
                )
                return@launch
            }

            withContext(Dispatchers.Main.immediate) {
                val manager = OfflineMediaEngine.getDownloadManager(appContext, okHttpClient)
                ensureManagerListenerLocked(manager)
                KitsuneDownloadService.ensureNotificationChannel(appContext)
                try {
                    DownloadService.sendAddDownload(
                        appContext,
                        KitsuneDownloadService::class.java,
                        downloadRequest,
                        /* foreground = */ false
                    )
                } catch (_: Throwable) {
                    manager.addDownload(downloadRequest)
                    manager.resumeDownloads()
                }
                startProgressTicker(manager)
            }
        }

        activeResolveJobs[id] = job
        job.invokeOnCompletion {
            activeResolveJobs.remove(id)
        }
    }

    fun retryDownload(id: String) {
        scope.launch {
            val entry = store.getById(id) ?: return@launch
            enqueueDownload(
                animeSlug = entry.animeSlug,
                animeTitle = entry.animeTitle,
                coverUrl = entry.coverUrl,
                episodeNumber = entry.episodeNumber,
                episodeUrl = entry.episodeUrl,
                provider = AnimeProvider.fromId(entry.providerId)
            )
        }
    }

    fun removeDownload(id: String) {
        activeResolveJobs.remove(id)?.cancel()
        scope.launch {
            store.remove(id)
            withContext(Dispatchers.Main.immediate) {
                val manager = runCatching {
                    OfflineMediaEngine.getDownloadManager(appContext, okHttpClient)
                }.getOrNull() ?: return@withContext
                runCatching {
                    DownloadService.sendRemoveDownload(
                        appContext,
                        KitsuneDownloadService::class.java,
                        id,
                        false
                    )
                }.onFailure {
                    runCatching { manager.removeDownload(id) }
                }
            }
        }
    }

    fun enqueueBatchDownloads(
        animeSlug: String,
        animeTitle: String,
        coverUrl: String,
        episodes: List<EpisodeItem>,
        provider: AnimeProvider
    ) {
        if (episodes.isEmpty()) return
        scope.launch {
            episodes.forEachIndexed { idx, ep ->
                enqueueDownload(
                    animeSlug = animeSlug,
                    animeTitle = animeTitle,
                    coverUrl = coverUrl,
                    episodeNumber = ep.number,
                    episodeUrl = ep.url,
                    provider = provider
                )
                if (idx < episodes.lastIndex) {
                    delay(280L)
                }
            }
        }
    }

    fun clearFailedDownloads() {
        scope.launch {
            val failed = store.getAllSnapshot().filter {
                it.status == DownloadStatus.FAILED || it.status == DownloadStatus.PAUSED
            }
            failed.forEach { removeDownload(it.id) }
        }
    }

    fun clearAllDownloads() {
        activeResolveJobs.values.forEach { it.cancel() }
        activeResolveJobs.clear()
        scope.launch {
            store.clearAll()
            withContext(Dispatchers.Main.immediate) {
                val manager = runCatching {
                    OfflineMediaEngine.getDownloadManager(appContext, okHttpClient)
                }.getOrNull() ?: return@withContext
                runCatching {
                    DownloadService.sendRemoveAllDownloads(
                        appContext,
                        KitsuneDownloadService::class.java,
                        false
                    )
                }.onFailure {
                    runCatching { manager.removeAllDownloads() }
                }
            }
        }
    }

    suspend fun getPlayableOfflineDownload(
        slug: String,
        episodeNumber: Int,
        providerId: String
    ): OfflineEpisodeDownload? {
        val id = OfflineEpisodeDownload.buildId(providerId, slug, episodeNumber)
        val entry = store.getById(id) ?: return null
        if (entry.status != DownloadStatus.COMPLETED || entry.streamUrl.isBlank()) {
            return null
        }
        val cached = withContext(Dispatchers.Main.immediate) {
            OfflineMediaEngine.isDownloadCompletedInCache(appContext, id)
        }
        if (!cached) return null
        if (entry.headers.isNotEmpty()) {
            OfflineMediaEngine.registerHeaders(entry.streamUrl, entry.headers)
        }
        return entry
    }

    private suspend fun buildDownloadRequest(
        downloadId: String,
        streamUrl: String,
        isHls: Boolean,
        headers: Map<String, String>
    ): DownloadRequest {
        if (!isHls) {
            return DownloadRequest.Builder(downloadId, Uri.parse(streamUrl))
                .setCustomCacheKey(downloadId)
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(streamUrl)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()

        val upstreamFactory = OfflineMediaEngine.buildDynamicUpstreamDataSourceFactory(
            okHttpClient = okHttpClient,
            explicitHeaders = headers
        )

        val helperRequest = withTimeoutOrNull(20_000L) {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine<DownloadRequest?> { cont ->
                    val helper = DownloadHelper.forMediaItem(
                        appContext,
                        mediaItem,
                        DefaultRenderersFactory(appContext),
                        upstreamFactory
                    )
                    cont.invokeOnCancellation {
                        Handler(Looper.getMainLooper()).post {
                            runCatching { helper.release() }
                        }
                    }
                    helper.prepare(object : DownloadHelper.Callback {
                        override fun onPrepared(helper: DownloadHelper) {
                            val req = runCatching { helper.getDownloadRequest(downloadId, null) }.getOrNull()
                            runCatching { helper.release() }
                            if (cont.isActive) cont.resume(req)
                        }

                        override fun onPrepareError(helper: DownloadHelper, e: IOException) {
                            runCatching { helper.release() }
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                }
            }
        }

        return helperRequest ?: DownloadRequest.Builder(downloadId, Uri.parse(streamUrl))
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
    }

    private fun ensureManagerListenerLocked(manager: DownloadManager) {
        if (listenerAttached) return
        listenerAttached = true
        manager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?
            ) {
                scope.launch {
                    val existing = store.getById(download.request.id)
                    syncSingleDownloadRecord(download, existing, finalException)
                    if (download.state == Download.STATE_DOWNLOADING ||
                        download.state == Download.STATE_QUEUED
                    ) {
                        startProgressTicker(downloadManager)
                    }
                }
            }

            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                scope.launch {
                    store.remove(download.request.id)
                }
            }

            override fun onIdle(downloadManager: DownloadManager) {
                progressTickerJob?.cancel()
            }
        })
    }

    private fun startProgressTicker(manager: DownloadManager) {
        if (progressTickerJob?.isActive == true) return
        progressTickerJob = scope.launch {
            while (isActive) {
                val activeDownloads = withContext(Dispatchers.Main.immediate) {
                    manager.currentDownloads.toList()
                }
                if (activeDownloads.isEmpty()) break
                activeDownloads.forEach { dl ->
                    val existing = store.getById(dl.request.id)
                    syncSingleDownloadRecord(dl, existing)
                }
                delay(450L)
            }
        }
    }

    private suspend fun syncSingleDownloadRecord(
        download: Download,
        existing: OfflineEpisodeDownload?,
        finalException: Exception? = null
    ) {
        if (existing == null) return
        val status = when (download.state) {
            Download.STATE_COMPLETED -> DownloadStatus.COMPLETED
            Download.STATE_FAILED -> DownloadStatus.FAILED
            Download.STATE_DOWNLOADING -> DownloadStatus.DOWNLOADING
            Download.STATE_STOPPED -> DownloadStatus.PAUSED
            Download.STATE_QUEUED,
            Download.STATE_RESTARTING -> DownloadStatus.QUEUED
            Download.STATE_REMOVING -> return
            else -> DownloadStatus.QUEUED
        }
        val rawPercent = download.percentDownloaded
        val pct = when {
            status == DownloadStatus.COMPLETED -> 100
            rawPercent == C.PERCENTAGE_UNSET.toFloat() || rawPercent < 0f -> existing.progressPercent
            else -> rawPercent.toInt().coerceIn(0, 99)
        }
        val bytes = download.bytesDownloaded.coerceAtLeast(0L)
        val total = if (download.contentLength > 0L) download.contentLength else 0L
        val err = if (status == DownloadStatus.FAILED) {
            finalException?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Falló la descarga (código ${download.failureReason})."
        } else null

        if (existing.status != status ||
            existing.progressPercent != pct ||
            existing.downloadedBytes != bytes ||
            existing.totalBytes != total ||
            existing.errorMessage != err
        ) {
            store.updateProgress(
                id = existing.id,
                status = status,
                progressPercent = pct,
                downloadedBytes = bytes,
                totalBytes = total,
                errorMessage = err
            )
        }
    }
}
