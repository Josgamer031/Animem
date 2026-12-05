package com.example.downloads

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.StreamKey
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.scheduler.Requirements
import com.example.data.JkAnimeHttpClient
import com.example.model.OfflineStorageStats
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
object OfflineMediaEngine {

    const val DOWNLOAD_NOTIFICATION_CHANNEL_ID = "kitsune_offline_downloads"
    const val DOWNLOAD_NOTIFICATION_ID = 4208

    /** Minimum cached payload size (512 KB) to treat an episode download as a real video instead of an empty/HTML error response. */
    const val MIN_VALID_VIDEO_BYTES = 512L * 1024L

    @Volatile
    private var databaseProvider: DatabaseProvider? = null

    @Volatile
    private var downloadCache: Cache? = null

    @Volatile
    private var downloadManager: DownloadManager? = null

    @Volatile
    var sharedOkHttpClient: OkHttpClient? = null

    private val urlHeadersRegistry = ConcurrentHashMap<String, Map<String, String>>()
    private val hostHeadersRegistry = ConcurrentHashMap<String, Map<String, String>>()
    private val rootDomainHeadersRegistry = ConcurrentHashMap<String, Map<String, String>>()

    fun registerHeaders(streamUrl: String, headers: Map<String, String>) {
        if (streamUrl.isBlank() || headers.isEmpty()) return
        val safeHeaders = sanitizeMediaHeaders(headers)
        if (safeHeaders.isEmpty()) return
        urlHeadersRegistry[streamUrl] = safeHeaders
        extractHost(streamUrl)?.let { host ->
            hostHeadersRegistry[host] = safeHeaders
            extractRootDomain(host)?.let { root ->
                rootDomainHeadersRegistry[root] = safeHeaders
            }
        }
    }

    fun registerHostHeaders(url: String, headers: Map<String, String>) {
        if (url.isBlank() || headers.isEmpty()) return
        val safeHeaders = sanitizeMediaHeaders(headers)
        if (safeHeaders.isEmpty()) return
        extractHost(url)?.let { host ->
            hostHeadersRegistry.putIfAbsent(host, safeHeaders)
            extractRootDomain(host)?.let { root ->
                rootDomainHeadersRegistry.putIfAbsent(root, safeHeaders)
            }
        }
    }

    fun sanitizeMediaHeaders(headers: Map<String, String>): Map<String, String> =
        headers.filterKeys { k ->
            k.equals("User-Agent", true) ||
                k.equals("Referer", true) ||
                k.equals("Origin", true) ||
                k.equals("Cookie", true)
        }

    fun resolveHeadersForUrl(url: String, extra: Map<String, String> = emptyMap()): Map<String, String> {
        val exact = urlHeadersRegistry[url]
        val host = extractHost(url)
        val byHost = host?.let { hostHeadersRegistry[it] }
        val byRoot = host?.let(::extractRootDomain)?.let { rootDomainHeadersRegistry[it] }
        return buildMap {
            byRoot?.let(::putAll)
            byHost?.let(::putAll)
            exact?.let(::putAll)
            putAll(sanitizeMediaHeaders(extra))
        }
    }

    fun extractHost(url: String): String? =
        runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()

    private fun extractRootDomain(host: String): String? {
        val parts = host.split('.').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        return "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
    }

    @Synchronized
    fun getDatabaseProvider(context: Context): DatabaseProvider {
        databaseProvider?.let { return it }
        return StandaloneDatabaseProvider(context.applicationContext).also {
            databaseProvider = it
        }
    }

    @Synchronized
    fun getDownloadCache(context: Context): Cache {
        downloadCache?.let { return it }
        val cacheDir = File(context.applicationContext.filesDir, "kitsune_offline_media").apply {
            if (!exists()) mkdirs()
        }
        return SimpleCache(cacheDir, NoOpCacheEvictor(), getDatabaseProvider(context)).also {
            downloadCache = it
        }
    }

    fun buildDynamicUpstreamDataSourceFactory(
        okHttpClient: OkHttpClient,
        explicitHeaders: Map<String, String> = emptyMap()
    ): DataSource.Factory {
        val safeExplicit = sanitizeMediaHeaders(explicitHeaders)
        return DataSource.Factory {
            val baseFactory = OkHttpDataSource.Factory(okHttpClient)
                .setUserAgent(safeExplicit["User-Agent"] ?: JkAnimeHttpClient.USER_AGENT)
            val delegate = baseFactory.createDataSource()
            DynamicHeaderHttpDataSource(delegate, safeExplicit)
        }
    }

    fun buildCacheReadOnlyDataSourceFactory(
        context: Context,
        okHttpClient: OkHttpClient,
        explicitHeaders: Map<String, String> = emptyMap()
    ): CacheDataSource.Factory {
        sharedOkHttpClient = okHttpClient
        return CacheDataSource.Factory()
            .setCache(getDownloadCache(context))
            .setUpstreamDataSourceFactory(buildDynamicUpstreamDataSourceFactory(okHttpClient, explicitHeaders))
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    @Synchronized
    fun getDownloadManager(context: Context, okHttpClient: OkHttpClient? = null): DownloadManager {
        okHttpClient?.let { sharedOkHttpClient = it }
        downloadManager?.let { return it }
        val appContext = context.applicationContext
        val client = sharedOkHttpClient ?: JkAnimeHttpClient().okHttpClient.also {
            sharedOkHttpClient = it
        }
        val manager = DownloadManager(
            appContext,
            getDatabaseProvider(appContext),
            getDownloadCache(appContext),
            buildDynamicUpstreamDataSourceFactory(client),
            ThreadPoolExecutor(2, 2, 30L, TimeUnit.SECONDS, LinkedBlockingQueue()).apply {
                allowCoreThreadTimeOut(true)
            }
        ).apply {
            maxParallelDownloads = 2
        }
        downloadManager = manager
        return manager
    }

    fun applyNetworkRequirements(context: Context, okHttpClient: OkHttpClient? = null, wifiOnly: Boolean) {
        runCatching {
            val manager = getDownloadManager(context, okHttpClient)
            manager.requirements = if (wifiOnly) {
                Requirements(Requirements.NETWORK_UNMETERED)
            } else {
                Requirements(Requirements.NETWORK)
            }
        }
    }

    fun isUnmeteredNetworkAvailable(context: Context): Boolean = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(true)

    fun computeStorageStats(context: Context): OfflineStorageStats {
        val cacheDir = File(context.applicationContext.filesDir, "kitsune_offline_media")
        val cachedBytes = runCatching {
            if (!cacheDir.exists()) 0L
            else cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
        val freeBytes = runCatching {
            StatFs(context.applicationContext.filesDir.absolutePath).availableBytes
        }.getOrDefault(0L)
        return OfflineStorageStats(cachedBytes = cachedBytes, freeDeviceBytes = freeBytes)
    }

    fun getVerifiedDownloadedBytes(context: Context, download: Download): Long {
        val reported = download.bytesDownloaded.coerceAtLeast(0L)
        if (reported >= MIN_VALID_VIDEO_BYTES) return reported
        val customKey = download.request.customCacheKey
        if (!customKey.isNullOrBlank()) {
            val cached = runCatching {
                getDownloadCache(context).getCachedBytes(customKey, 0L, Long.MAX_VALUE)
            }.getOrDefault(0L)
            return maxOf(reported, cached)
        }
        return reported
    }

    fun isDownloadCompletedInCache(context: Context, downloadId: String): Boolean = runCatching {
        val manager = getDownloadManager(context)
        val dl = manager.downloadIndex.getDownload(downloadId) ?: return@runCatching false
        if (dl.state != Download.STATE_COMPLETED) return@runCatching false
        getVerifiedDownloadedBytes(context, dl) >= MIN_VALID_VIDEO_BYTES
    }.getOrDefault(false)

    fun getDownloadStreamKeys(context: Context, downloadId: String): List<StreamKey> = runCatching {
        val manager = getDownloadManager(context)
        manager.downloadIndex.getDownload(downloadId)?.request?.streamKeys.orEmpty()
    }.getOrDefault(emptyList())

    private class DynamicHeaderHttpDataSource(
        private val delegate: OkHttpDataSource,
        private val fallbackHeaders: Map<String, String>
    ) : DataSource {

        @Volatile
        private var lastMatchedHeaders: Map<String, String> = fallbackHeaders

        override fun addTransferListener(transferListener: TransferListener) {
            delegate.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val url = dataSpec.uri.toString()
            val direct = resolveHeadersForUrl(url, fallbackHeaders)
            val resolved = if (direct.isNotEmpty()) {
                lastMatchedHeaders = direct
                direct
            } else {
                lastMatchedHeaders
            }
            delegate.clearAllRequestProperties()
            resolved.forEach { (k, v) ->
                if (v.isNotBlank()) {
                    delegate.setRequestProperty(k, v)
                }
            }
            val result = delegate.open(dataSpec)
            // If redirected to a different CDN host, cache the headers for sibling segment requests
            delegate.uri?.toString()?.let { finalUrl ->
                if (finalUrl != url && resolved.isNotEmpty()) {
                    registerHostHeaders(finalUrl, resolved)
                }
            }
            return result
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            delegate.read(buffer, offset, length)

        override fun getUri() = delegate.uri

        override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

        override fun close() {
            delegate.close()
        }
    }
}
