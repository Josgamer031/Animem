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
import com.example.data.JkAnimeHttpClient
import com.example.model.AnimeProvider
import com.example.model.DownloadStatus
import com.example.model.EpisodeItem
import com.example.model.OfflineEpisodeDownload
import com.example.model.OfflineStorageStats
import com.example.model.ResolvedVideo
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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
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
        episodeUrl: String,
        excludedServerKeys: Set<String>
    ) -> Result<ResolvedVideo>
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeResolveJobs = ConcurrentHashMap<String, Job>()
    private val suppressedRemovalIds = ConcurrentHashMap.newKeySet<String>()
    private val failedServersByDownloadId = ConcurrentHashMap<String, MutableSet<String>>()
    private val lastServerKeyByDownloadId = ConcurrentHashMap<String, String>()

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
            } else if (entry.status == DownloadStatus.COMPLETED) {
                store.updateProgress(
                    id = entry.id,
                    status = DownloadStatus.FAILED,
                    progressPercent = 0,
                    downloadedBytes = 0L,
                    errorMessage = "El archivo offline no está en caché. Toca Reintentar."
                )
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

            val attemptedKeys = failedServersByDownloadId[id]?.toMutableSet() ?: mutableSetOf()
            var prepared: PreparedStream? = null
            var lastError: String? = null

            // Try up to 4 distinct servers, pre-flight validating that each returns real playable video/HLS
            for (attempt in 0 until 4) {
                val resolvedRes = streamResolver(animeSlug, episodeNumber, provider, episodeUrl, attemptedKeys)
                val resolved = resolvedRes.getOrNull()
                if (resolved == null || !resolved.isDirectStream || resolved.streamUrl.isNullOrBlank()) {
                    lastError = resolvedRes.exceptionOrNull()?.localizedMessage
                        ?.takeIf { it.isNotBlank() }
                        ?: lastError
                        ?: "No se encontró un enlace directo descargable para este episodio."
                    // If we excluded previous failed servers and ran out, reset once and retry from scratch
                    if (attempt == 0 && attemptedKeys.isNotEmpty()) {
                        attemptedKeys.clear()
                        failedServersByDownloadId.remove(id)
                        continue
                    }
                    break
                }

                val serverKey = buildServerKey(resolved)
                attemptedKeys.add(serverKey)

                val candidateUrl = resolved.streamUrl.trim()
                val safeHeaders = OfflineMediaEngine.sanitizeMediaHeaders(resolved.headers)
                val initialIsHls = resolved.isHls ||
                    candidateUrl.contains(".m3u8", ignoreCase = true) ||
                    candidateUrl.contains("master.txt", ignoreCase = true)

                val validated = validateAndPrepareStream(
                    rawUrl = candidateUrl,
                    hintIsHls = initialIsHls,
                    headers = safeHeaders
                )
                if (validated != null) {
                    prepared = validated.copy(serverKey = serverKey)
                    break
                } else {
                    lastError = "El servidor ${resolved.serverName} no devolvió un video descargable válido."
                    failedServersByDownloadId.computeIfAbsent(id) { ConcurrentHashMap.newKeySet() }
                        .add(serverKey)
                }
            }

            if (prepared == null) {
                store.updateProgress(
                    id = id,
                    status = DownloadStatus.FAILED,
                    errorMessage = lastError ?: "Ningún servidor ofreció un video descargable válido."
                )
                return@launch
            }

            lastServerKeyByDownloadId[id] = prepared.serverKey
            OfflineMediaEngine.registerHeaders(prepared.streamUrl, prepared.headers)

            store.upsert(
                resolvingEntry.copy(
                    streamUrl = prepared.streamUrl,
                    isHls = prepared.isHls,
                    headers = prepared.headers,
                    status = DownloadStatus.QUEUED,
                    progressPercent = 0,
                    downloadedBytes = 0L,
                    totalBytes = prepared.expectedBytes,
                    errorMessage = null
                )
            )

            val downloadRequest = runCatching {
                buildDownloadRequest(
                    downloadId = id,
                    streamUrl = prepared.streamUrl,
                    isHls = prepared.isHls,
                    headers = prepared.headers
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
                // Remove any stale bogus entry with the same ID before re-enqueueing
                if (runCatching { manager.downloadIndex.getDownload(id) }.getOrNull() != null) {
                    suppressedRemovalIds.add(id)
                    runCatching { manager.removeDownload(id) }
                }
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
        failedServersByDownloadId.remove(id)
        lastServerKeyByDownloadId.remove(id)
        suppressedRemovalIds.remove(id)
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
        failedServersByDownloadId.clear()
        lastServerKeyByDownloadId.clear()
        suppressedRemovalIds.clear()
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
        if (!cached) {
            store.updateProgress(
                id = id,
                status = DownloadStatus.FAILED,
                progressPercent = 0,
                downloadedBytes = 0L,
                errorMessage = "La descarga offline está incompleta. Toca Reintentar."
            )
            return null
        }
        if (entry.headers.isNotEmpty()) {
            OfflineMediaEngine.registerHeaders(entry.streamUrl, entry.headers)
        }
        return entry
    }

    private data class PreparedStream(
        val streamUrl: String,
        val isHls: Boolean,
        val headers: Map<String, String>,
        val expectedBytes: Long = 0L,
        val serverKey: String = ""
    )

    private fun buildServerKey(resolved: ResolvedVideo): String {
        val embed = resolved.embedUrl.trim().lowercase()
        val host = OfflineMediaEngine.extractHost(resolved.streamUrl.orEmpty()).orEmpty()
        return "${resolved.serverName.trim().lowercase()}|$embed|$host"
    }

    /**
     * Pre-flight validates a resolved video URL over HTTP before handing it to Media3 DownloadManager:
     * - Rejects non-2xx responses and HTML error/Cloudflare pages (which cause fake "completed" downloads).
     * - Registers headers for redirected URLs and sibling HLS variant/segment CDN hosts (common on LatAnime).
     * - For HLS master playlists, selects a concrete media playlist URL and verifies it contains `#EXTINF:` segments.
     * - For progressive streams, rejects complete responses smaller than [OfflineMediaEngine.MIN_VALID_VIDEO_BYTES].
     */
    private suspend fun validateAndPrepareStream(
        rawUrl: String,
        hintIsHls: Boolean,
        headers: Map<String, String>
    ): PreparedStream? = withContext(Dispatchers.IO) {
        val safeHeaders = buildMap {
            put("User-Agent", headers["User-Agent"] ?: JkAnimeHttpClient.USER_AGENT)
            headers.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) }
        }
        OfflineMediaEngine.registerHeaders(rawUrl, safeHeaders)

        val requestBuilder = Request.Builder().url(rawUrl).get()
        safeHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }
        if (!hintIsHls) {
            requestBuilder.header("Range", "bytes=0-65535")
        }

        val response = runCatching {
            withTimeoutOrNull(12_000L) {
                okHttpClient.newCall(requestBuilder.build()).execute()
            }
        }.getOrNull() ?: return@withContext null

        response.use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                return@withContext null
            }
            val finalUrl = resp.request.url.toString()
            OfflineMediaEngine.registerHeaders(finalUrl, safeHeaders)

            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                return@withContext null
            }

            val body = resp.body ?: return@withContext null
            val source = body.source()
            val peekLimit = if (hintIsHls || contentType.contains("mpegurl") || contentType.contains("text/")) {
                512 * 1024L
            } else {
                16 * 1024L
            }
            runCatching { source.request(peekLimit) }
            val sampleBytes = source.buffer.clone().readByteArray(
                minOf(source.buffer.size, peekLimit)
            )
            if (sampleBytes.isEmpty()) return@withContext null

            val sampleText = sampleBytes.toString(Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            val lowerPrefix = sampleText.take(256).lowercase()
            if (lowerPrefix.startsWith("<!doctype") || lowerPrefix.startsWith("<html") || lowerPrefix.startsWith("<head")) {
                return@withContext null
            }

            val detectedHls = sampleText.startsWith("#EXTM3U") ||
                contentType.contains("mpegurl") ||
                contentType.contains("x-mpegurl")

            if (detectedHls) {
                val fullManifest = if (sampleText.length >= 512 * 1024) {
                    sampleText
                } else {
                    runCatching { sampleBytes.toString(Charsets.UTF_8) }.getOrDefault(sampleText)
                }
                return@withContext resolveAndValidateHlsPlaylist(
                    playlistUrl = finalUrl,
                    manifestText = fullManifest,
                    headers = safeHeaders
                )
            }

            if (hintIsHls) {
                // Caller thought it was HLS, but body didn't start with #EXTM3U (e.g. JSON/error text)
                if (contentType.startsWith("text/") || contentType.contains("json") || contentType.contains("xml")) {
                    return@withContext null
                }
            }

            // Progressive video: verify total size when known
            val totalLength = parseTotalSizeFromHeaders(resp.header("Content-Range"), resp.header("Content-Length"))
            if (totalLength in 1L until OfflineMediaEngine.MIN_VALID_VIDEO_BYTES) {
                return@withContext null
            }
            if (resp.code == 200 && totalLength <= 0L && sampleBytes.size < 4096) {
                return@withContext null
            }

            PreparedStream(
                streamUrl = finalUrl,
                isHls = false,
                headers = safeHeaders,
                expectedBytes = totalLength.coerceAtLeast(0L)
            )
        }
    }

    private fun parseTotalSizeFromHeaders(contentRange: String?, contentLength: String?): Long {
        if (!contentRange.isNullOrBlank()) {
            val slashIdx = contentRange.lastIndexOf('/')
            if (slashIdx >= 0) {
                val totalStr = contentRange.substring(slashIdx + 1).trim()
                totalStr.toLongOrNull()?.let { if (it > 0L) return it }
            }
        }
        return contentLength?.trim()?.toLongOrNull() ?: -1L
    }

    private suspend fun resolveAndValidateHlsPlaylist(
        playlistUrl: String,
        manifestText: String,
        headers: Map<String, String>
    ): PreparedStream? {
        val baseHttpUrl = playlistUrl.toHttpUrlOrNull() ?: return null
        val lines = manifestText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

        // If this is a master playlist, pick a valid variant and fetch its media playlist
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            data class Variant(val url: String, val bandwidth: Long, val height: Int)
            val variants = mutableListOf<Variant>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val resHeight = Regex("RESOLUTION=\\d+x(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    val nextUrlLine = lines.drop(i + 1).firstOrNull { !it.startsWith("#") }
                    if (!nextUrlLine.isNullOrBlank()) {
                        val resolvedVariantUrl = baseHttpUrl.resolve(nextUrlLine)?.toString()
                        if (!resolvedVariantUrl.isNullOrBlank()) {
                            OfflineMediaEngine.registerHostHeaders(resolvedVariantUrl, headers)
                            variants.add(Variant(resolvedVariantUrl, bw, resHeight))
                        }
                    }
                }
                i++
            }
            if (variants.isEmpty()) return null

            // Prefer highest quality <= 1080p for offline storage balance; otherwise lowest available
            val preferred = variants
                .filter { it.height == 0 || it.height <= 1080 }
                .maxByOrNull { it.bandwidth.takeIf { b -> b > 0 } ?: it.height.toLong() }
                ?: variants.minByOrNull { it.bandwidth }
                ?: variants.first()

            val variantReq = Request.Builder().url(preferred.url).get().apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            val variantResp = runCatching {
                withTimeoutOrNull(10_000L) { okHttpClient.newCall(variantReq).execute() }
            }.getOrNull() ?: return null

            variantResp.use { resp ->
                if (!resp.isSuccessful) return null
                val finalVariantUrl = resp.request.url.toString()
                OfflineMediaEngine.registerHeaders(finalVariantUrl, headers)
                val variantBody = runCatching { resp.body?.string() }.getOrNull().orEmpty()
                if (!variantBody.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("#EXTM3U")) {
                    return null
                }
                val hasSegments = registerHlsSegmentHostsAndCheck(finalVariantUrl, variantBody, headers)
                if (!hasSegments) return null
                return PreparedStream(
                    streamUrl = finalVariantUrl,
                    isHls = true,
                    headers = headers
                )
            }
        }

        // Direct media playlist
        val hasSegments = registerHlsSegmentHostsAndCheck(playlistUrl, manifestText, headers)
        if (!hasSegments) return null
        return PreparedStream(
            streamUrl = playlistUrl,
            isHls = true,
            headers = headers
        )
    }

    private fun registerHlsSegmentHostsAndCheck(
        mediaPlaylistUrl: String,
        manifestText: String,
        headers: Map<String, String>
    ): Boolean {
        val baseUrl = mediaPlaylistUrl.toHttpUrlOrNull() ?: return false
        var segmentCount = 0
        var registeredSamples = 0
        manifestText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXT-X-KEY") || line.startsWith("#EXT-X-MAP")) {
                val uriMatch = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                if (!uriMatch.isNullOrBlank()) {
                    baseUrl.resolve(uriMatch)?.toString()?.let { keyUrl ->
                        OfflineMediaEngine.registerHostHeaders(keyUrl, headers)
                    }
                }
            } else if (!line.startsWith("#")) {
                segmentCount++
                if (registeredSamples < 8) {
                    baseUrl.resolve(line)?.toString()?.let { segUrl ->
                        OfflineMediaEngine.registerHostHeaders(segUrl, headers)
                        registeredSamples++
                    }
                }
            }
        }
        return segmentCount > 0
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
                val id = download.request.id
                if (suppressedRemovalIds.remove(id)) {
                    return
                }
                scope.launch {
                    store.remove(id)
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
        val bytes = OfflineMediaEngine.getVerifiedDownloadedBytes(appContext, download)

        // Reject fake / empty / tiny-HTML "completed" downloads so they are never shown as offline-ready
        if (download.state == Download.STATE_COMPLETED && bytes < OfflineMediaEngine.MIN_VALID_VIDEO_BYTES) {
            lastServerKeyByDownloadId[existing.id]?.let { key ->
                failedServersByDownloadId.computeIfAbsent(existing.id) { ConcurrentHashMap.newKeySet() }
                    .add(key)
            }
            suppressedRemovalIds.add(existing.id)
            withContext(Dispatchers.Main.immediate) {
                runCatching {
                    OfflineMediaEngine.getDownloadManager(appContext, okHttpClient)
                        .removeDownload(existing.id)
                }
            }
            val kb = bytes / 1024L
            store.updateProgress(
                id = existing.id,
                status = DownloadStatus.FAILED,
                progressPercent = 0,
                downloadedBytes = 0L,
                totalBytes = 0L,
                errorMessage = "Descarga vacía (${kb} KB). El servidor bloqueó el video; toca Reintentar para probar otro."
            )
            return
        }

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
        val total = if (download.contentLength > 0L) download.contentLength else existing.totalBytes
        if (status == DownloadStatus.FAILED) {
            lastServerKeyByDownloadId[existing.id]?.let { key ->
                failedServersByDownloadId.computeIfAbsent(existing.id) { ConcurrentHashMap.newKeySet() }
                    .add(key)
            }
        } else if (status == DownloadStatus.COMPLETED) {
            failedServersByDownloadId.remove(existing.id)
        }
        val err = if (status == DownloadStatus.FAILED) {
            finalException?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Falló la descarga (código ${download.failureReason}). Toca Reintentar para probar otro servidor."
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
