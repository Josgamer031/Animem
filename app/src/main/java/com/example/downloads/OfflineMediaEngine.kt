package com.example.downloads

import android.content.Context
import androidx.annotation.OptIn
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
import com.example.data.JkAnimeHttpClient
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
object OfflineMediaEngine {

    const val DOWNLOAD_NOTIFICATION_CHANNEL_ID = "kitsune_offline_downloads"
    const val DOWNLOAD_NOTIFICATION_ID = 4208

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

    fun registerHeaders(streamUrl: String, headers: Map<String, String>) {
        if (streamUrl.isBlank() || headers.isEmpty()) return
        val safeHeaders = sanitizeMediaHeaders(headers)
        if (safeHeaders.isEmpty()) return
        urlHeadersRegistry[streamUrl] = safeHeaders
        extractHost(streamUrl)?.let { host ->
            hostHeadersRegistry[host] = safeHeaders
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
        val byHost = extractHost(url)?.let { hostHeadersRegistry[it] }
        return buildMap {
            byHost?.let(::putAll)
            exact?.let(::putAll)
            putAll(sanitizeMediaHeaders(extra))
        }
    }

    private fun extractHost(url: String): String? =
        runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull()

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
            Executors.newFixedThreadPool(3)
        ).apply {
            maxParallelDownloads = 2
        }
        downloadManager = manager
        return manager
    }

    fun isDownloadCompletedInCache(context: Context, downloadId: String): Boolean = runCatching {
        val manager = getDownloadManager(context)
        val dl = manager.downloadIndex.getDownload(downloadId)
        dl?.state == Download.STATE_COMPLETED
    }.getOrDefault(false)

    private class DynamicHeaderHttpDataSource(
        private val delegate: OkHttpDataSource,
        private val fallbackHeaders: Map<String, String>
    ) : DataSource {

        override fun addTransferListener(transferListener: TransferListener) {
            delegate.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val url = dataSpec.uri.toString()
            val resolved = resolveHeadersForUrl(url, fallbackHeaders)
            delegate.clearAllRequestProperties()
            resolved.forEach { (k, v) ->
                if (v.isNotBlank()) {
                    delegate.setRequestProperty(k, v)
                }
            }
            return delegate.open(dataSpec)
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
