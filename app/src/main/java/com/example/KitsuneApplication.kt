package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Build
import android.webkit.WebView
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.JkAnimeRepository
import java.io.File

class KitsuneApplication : Application() {

    @Volatile
    private var sharedRepository: JkAnimeRepository? = null

    @Volatile
    private var imageLoaderInitialized = false

    val repository: JkAnimeRepository
        get() = sharedRepository ?: synchronized(this) {
            sharedRepository ?: JkAnimeRepository(applicationContext).also {
                sharedRepository = it
            }
        }

    override fun onCreate() {
        super.onCreate()
        WebViewCacheSanitizer.configureProcessSuffixIfNeeded(this)
        WebViewCacheSanitizer.prepare(this)
        com.example.ads.UnityAdsNetworkConfigurator.installSecureDohDns(context = this)
    }

    fun ensureImageLoaderConfigured() {
        if (imageLoaderInitialized) return
        synchronized(this) {
            if (imageLoaderInitialized) return
            val repo = repository
            val imageClient = repo.httpClient.okHttpClient.newBuilder()
                .addInterceptor { chain ->
                    val reqUrl = chain.request().url.toString()
                    val referer = if (reqUrl.contains("latanime", ignoreCase = true)) {
                        "https://latanime.org/"
                    } else {
                        "${repo.httpClient.baseUrl}/"
                    }
                    val req = chain.request().newBuilder()
                        .header("User-Agent", repo.httpClient.activeUserAgent)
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
                            .maxSizePercent(0.12)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(applicationContext.cacheDir.resolve("image_cache"))
                            .maxSizeBytes(60L * 1024L * 1024L)
                            .build()
                    }
                    .respectCacheHeaders(false)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .crossfade(140)
                    .build()
            )
            imageLoaderInitialized = true
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
            sharedRepository?.trimMemoryCaches()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        sharedRepository?.trimMemoryCaches()
    }
}

object WebViewCacheSanitizer {
    private val lock = Any()

    @Volatile
    private var prepared = false

    fun configureProcessSuffixIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        runCatching {
            val processName = Application.getProcessName()
            if (!processName.isNullOrBlank() && processName != context.packageName) {
                val sanitized = processName
                    .replace(':', '_')
                    .replace('/', '_')
                    .replace(' ', '_')
                WebView.setDataDirectorySuffix(sanitized)
            }
        }
    }

    fun prepare(context: Context, forceRecheck: Boolean = false) {
        if (prepared && !forceRecheck) return
        synchronized(lock) {
            if (prepared && !forceRecheck) return
            runCatching {
                val appCtx = context.applicationContext ?: context
                val cacheRoot = appCtx.cacheDir ?: return
                if (!cacheRoot.exists()) {
                    cacheRoot.mkdirs()
                }
                val webViewDirName = resolveWebViewDirName(appCtx)
                val targetSubPaths = listOf(
                    "$webViewDirName/Default/HTTP Cache/Cache_Data",
                    "$webViewDirName/Default/HTTP Cache/Code Cache/js",
                    "$webViewDirName/Default/HTTP Cache/Code Cache/wasm"
                )
                val needsReset = targetSubPaths.any { rel ->
                    val dir = File(cacheRoot, rel)
                    hasInvalidSegment(cacheRoot, dir) || (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) || !dir.canWrite()
                }
                if (needsReset) {
                    File(cacheRoot, webViewDirName).deleteRecursively()
                    for (rel in targetSubPaths) {
                        File(cacheRoot, rel).mkdirs()
                    }
                }
            }
            prepared = true
        }
    }

    private fun resolveWebViewDirName(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val processName = runCatching { Application.getProcessName() }.getOrNull()
            if (!processName.isNullOrBlank() && processName != context.packageName) {
                val sanitized = processName
                    .replace(':', '_')
                    .replace('/', '_')
                    .replace(' ', '_')
                return "WebView_$sanitized"
            }
        }
        return "WebView"
    }

    private fun hasInvalidSegment(root: File, target: File): Boolean {
        val rootPath = root.canonicalPath
        var current: File? = target
        while (current != null && current.canonicalPath != rootPath) {
            if (current.exists() && !current.isDirectory) {
                return true
            }
            current = current.parentFile
        }
        return false
    }
}
