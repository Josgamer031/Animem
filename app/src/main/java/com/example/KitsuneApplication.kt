package com.example

import android.app.Application
import android.content.Context
import android.os.Build
import android.webkit.WebView
import java.io.File

class KitsuneApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        WebViewCacheSanitizer.configureProcessSuffixIfNeeded(this)
        WebViewCacheSanitizer.prepare(this)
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
