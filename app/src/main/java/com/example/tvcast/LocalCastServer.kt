package com.example.tvcast

import android.util.Base64
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class CastMediaSource(
    val mediaId: String,
    val streamUrl: String,
    val isHls: Boolean,
    val headers: Map<String, String>,
    val animeTitle: String,
    val episodeNumber: Int,
    val coverUrl: String,
    val clipStartMs: Long = 0L,
    val clipEndMs: Long = 0L,
    val isClipOnly: Boolean = false
)

data class WebReceiverRemoteState(
    val isPlaying: Boolean = true,
    val commandSeq: Long = 0L,
    val seekTargetSec: Double = -1.0,
    val volume: Int = 100,
    val muted: Boolean = false
)

data class WebReceiverClientStatus(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val lastSeenMs: Long = 0L,
    val clientLabel: String = ""
)

/**
 * Lightweight embedded HTTP/1.1 local server providing:
 * 1. A header-injecting media proxy (/stream.m3u8, /stream.mp4, /proxy?u=...) so Smart TVs
 *    (DLNA/UPnP and browsers) can play protected anime HLS/MP4 streams with Range support.
 * 2. A standalone fullscreen KitsuneStream Smart TV Web Receiver (GET /) so ANY Smart TV,
 *    console, Fire TV, or PC browser can play episodes independently without phone mirroring.
 */
class LocalCastServer(
    private val okHttpClient: OkHttpClient,
    private val onWebClientStatus: (WebReceiverClientStatus) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerPool: ExecutorService? = null

    private val currentMedia = AtomicReference<CastMediaSource?>(null)
    private val remoteState = AtomicReference(WebReceiverRemoteState())
    private val commandCounter = AtomicLong(1L)

    @Volatile
    var boundPort: Int = 0
        private set

    fun isRunning(): Boolean = running.get() && boundPort > 0

    @Synchronized
    fun start(): Boolean {
        if (running.get() && boundPort > 0) return true
        val socket = openAvailableSocket() ?: return false
        serverSocket = socket
        boundPort = socket.localPort
        workerPool = Executors.newCachedThreadPool { r ->
            Thread(r, "KitsuneCastWorker").apply { isDaemon = true }
        }
        running.set(true)
        acceptThread = Thread({
            while (running.get()) {
                val client = try {
                    socket.accept()
                } catch (_: IOException) {
                    break
                }
                client.soTimeout = 30_000
                workerPool?.execute { handleClient(client) }
            }
        }, "KitsuneCastAccept").apply {
            isDaemon = true
            start()
        }
        return true
    }

    @Synchronized
    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = 0
        runCatching { workerPool?.shutdownNow() }
        workerPool = null
        acceptThread = null
    }

    fun getBaseUrl(): String? {
        if (!isRunning()) return null
        val ip = findLocalIpv4Address() ?: return null
        return "http://$ip:$boundPort"
    }

    fun getProxiedStreamUrl(media: CastMediaSource): String? {
        val base = getBaseUrl() ?: return null
        val ext = if (media.isHls) "m3u8" else "mp4"
        return "$base/stream.$ext?id=${encodeBase64Url(media.mediaId)}"
    }

    fun setMedia(media: CastMediaSource?, startPositionMs: Long = 0L, autoPlay: Boolean = true) {
        currentMedia.set(media)
        val seq = commandCounter.incrementAndGet()
        val prev = remoteState.get()
        remoteState.set(
            prev.copy(
                isPlaying = autoPlay && media != null,
                commandSeq = seq,
                seekTargetSec = if (startPositionMs > 1_500L) startPositionMs / 1000.0 else 0.0
            )
        )
    }

    fun updateRemotePlayback(isPlaying: Boolean? = null, seekTargetMs: Long? = null, volume: Int? = null, muted: Boolean? = null) {
        val seq = commandCounter.incrementAndGet()
        val prev = remoteState.get()
        remoteState.set(
            prev.copy(
                isPlaying = isPlaying ?: prev.isPlaying,
                commandSeq = seq,
                seekTargetSec = seekTargetMs?.let { (it.coerceAtLeast(0L)) / 1000.0 } ?: -1.0,
                volume = volume?.coerceIn(0, 100) ?: prev.volume,
                muted = muted ?: prev.muted
            )
        )
    }

    private fun openAvailableSocket(): ServerSocket? {
        val preferredPorts = listOf(8765, 8766, 8767, 8780, 0)
        for (port in preferredPorts) {
            try {
                return ServerSocket(port).apply { reuseAddress = true }
            } catch (_: IOException) {
            }
        }
        return null
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            try {
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()

                val requestLine = readLineCrLf(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawTarget = parts[1]

                val headers = LinkedHashMap<String, String>()
                while (true) {
                    val line = readLineCrLf(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] =
                            line.substring(idx + 1).trim()
                    }
                }

                if (method == "OPTIONS") {
                    writeSimpleResponse(output, 204, "No Content", "text/plain", ByteArray(0))
                    return
                }

                val path = rawTarget.substringBefore('?')
                val query = rawTarget.substringAfter('?', "")
                val hostHeader = headers["host"]?.takeIf { it.isNotBlank() }
                    ?: "${findLocalIpv4Address() ?: "127.0.0.1"}:$boundPort"
                val serverOrigin = "http://$hostHeader"

                when {
                    path == "/" || path == "/index.html" -> {
                        val html = buildReceiverHtml().toByteArray(StandardCharsets.UTF_8)
                        writeSimpleResponse(output, 200, "OK", "text/html; charset=utf-8", html)
                    }
                    path == "/api/state" && method == "GET" -> {
                        val ua = headers["user-agent"].orEmpty()
                        onWebClientStatus(
                            WebReceiverClientStatus(
                                lastSeenMs = System.currentTimeMillis(),
                                clientLabel = friendlyBrowserLabel(ua)
                            )
                        )
                        val json = buildStateJson(serverOrigin).toByteArray(StandardCharsets.UTF_8)
                        writeSimpleResponse(output, 200, "OK", "application/json; charset=utf-8", json)
                    }
                    path == "/api/status" && method == "POST" -> {
                        val contentLen = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 8192) ?: 0
                        val bodyBytes = ByteArray(contentLen)
                        var read = 0
                        while (read < contentLen) {
                            val r = input.read(bodyBytes, read, contentLen - read)
                            if (r <= 0) break
                            read += r
                        }
                        val ua = headers["user-agent"].orEmpty()
                        runCatching {
                            val obj = JSONObject(String(bodyBytes, 0, read, StandardCharsets.UTF_8))
                            onWebClientStatus(
                                WebReceiverClientStatus(
                                    positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                                    durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                                    isPlaying = obj.optBoolean("isPlaying", false),
                                    lastSeenMs = System.currentTimeMillis(),
                                    clientLabel = friendlyBrowserLabel(ua)
                                )
                            )
                        }
                        writeSimpleResponse(
                            output,
                            200,
                            "OK",
                            "application/json",
                            "{\"ok\":true}".toByteArray(StandardCharsets.UTF_8)
                        )
                    }
                    path == "/stream.m3u8" || path == "/stream.mp4" || path == "/stream" -> {
                        val media = currentMedia.get()
                        if (media == null) {
                            writeSimpleResponse(
                                output,
                                404,
                                "Not Found",
                                "text/plain; charset=utf-8",
                                "No active media".toByteArray(StandardCharsets.UTF_8)
                            )
                        } else {
                            proxyUpstream(
                                targetUrl = media.streamUrl,
                                upstreamHeaders = media.headers,
                                requestRange = headers["range"],
                                isHead = method == "HEAD",
                                forceHlsRewrite = media.isHls || path.endsWith(".m3u8"),
                                serverOrigin = serverOrigin,
                                output = output
                            )
                        }
                    }
                    path == "/proxy" -> {
                        val media = currentMedia.get()
                        val encoded = parseQueryParam(query, "u")
                        val decodedUrl = encoded?.let { decodeBase64Url(it) }
                        if (media == null || decodedUrl.isNullOrBlank() || !isSafeHttpUrl(decodedUrl)) {
                            writeSimpleResponse(
                                output,
                                400,
                                "Bad Request",
                                "text/plain",
                                "Invalid proxy URL".toByteArray(StandardCharsets.UTF_8)
                            )
                        } else {
                            proxyUpstream(
                                targetUrl = decodedUrl,
                                upstreamHeaders = media.headers,
                                requestRange = headers["range"],
                                isHead = method == "HEAD",
                                forceHlsRewrite = decodedUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true),
                                serverOrigin = serverOrigin,
                                output = output
                            )
                        }
                    }
                    else -> {
                        writeSimpleResponse(output, 404, "Not Found", "text/plain", ByteArray(0))
                    }
                }
            } catch (e: IOException) {
                // Normal when TV closes connection on seek or stop
            } catch (e: Throwable) {
                Log.w(TAG, "LocalCastServer client error: ${e.message}")
            }
        }
    }

    private fun proxyUpstream(
        targetUrl: String,
        upstreamHeaders: Map<String, String>,
        requestRange: String?,
        isHead: Boolean,
        forceHlsRewrite: Boolean,
        serverOrigin: String,
        output: OutputStream
    ) {
        val reqBuilder = Request.Builder().url(targetUrl)
        upstreamHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank() &&
                !k.equals("host", ignoreCase = true) &&
                !k.equals("range", ignoreCase = true) &&
                !k.equals("accept-encoding", ignoreCase = true)
            ) {
                reqBuilder.header(k, v)
            }
        }
        if (!requestRange.isNullOrBlank() && !forceHlsRewrite) {
            reqBuilder.header("Range", requestRange)
        }
        if (isHead && !forceHlsRewrite) {
            reqBuilder.head()
        } else {
            reqBuilder.get()
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val rawContentType = resp.header("Content-Type").orEmpty()
            val looksLikePlaylist = forceHlsRewrite ||
                rawContentType.contains("mpegurl", ignoreCase = true) ||
                targetUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)

            if (looksLikePlaylist && resp.isSuccessful) {
                val playlistText = resp.body?.string().orEmpty()
                val rewritten = rewriteHlsPlaylist(playlistText, targetUrl, serverOrigin)
                    .toByteArray(StandardCharsets.UTF_8)
                writeSimpleResponse(
                    output = output,
                    code = 200,
                    reason = "OK",
                    contentType = "application/vnd.apple.mpegurl; charset=utf-8",
                    body = if (isHead) ByteArray(0) else rewritten,
                    explicitContentLength = rewritten.size.toLong()
                )
                return
            }

            val code = resp.code
            val reason = resp.message.ifBlank { if (code == 206) "Partial Content" else "OK" }
            val contentType = rawContentType.ifBlank {
                if (targetUrl.substringBefore('?').endsWith(".ts", ignoreCase = true)) {
                    "video/mp2t"
                } else {
                    "video/mp4"
                }
            }
            val contentLength = resp.header("Content-Length")
            val contentRange = resp.header("Content-Range")

            val headerSb = StringBuilder()
                .append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
                .append("Content-Type: ").append(contentType).append("\r\n")
                .append("Accept-Ranges: bytes\r\n")
                .append("Access-Control-Allow-Origin: *\r\n")
                .append("Access-Control-Allow-Headers: Range, Content-Type\r\n")
                .append("Cache-Control: no-cache\r\n")
                .append("Connection: close\r\n")
            if (!contentLength.isNullOrBlank()) {
                headerSb.append("Content-Length: ").append(contentLength).append("\r\n")
            }
            if (!contentRange.isNullOrBlank()) {
                headerSb.append("Content-Range: ").append(contentRange).append("\r\n")
            }
            headerSb.append("transferMode.dlna.org: Streaming\r\n")
            headerSb.append("\r\n")

            output.write(headerSb.toString().toByteArray(StandardCharsets.US_ASCII))
            output.flush()

            if (!isHead) {
                resp.body?.byteStream()?.use { upstreamStream ->
                    val buffer = ByteArray(32 * 1024)
                    while (running.get()) {
                        val n = upstreamStream.read(buffer)
                        if (n <= 0) break
                        output.write(buffer, 0, n)
                    }
                    output.flush()
                }
            }
        }
    }

    private fun rewriteHlsPlaylist(content: String, baseUrl: String, serverOrigin: String): String {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return content
        val uriAttrRegex = Regex("""URI="([^"]+)"""")
        return content.lineSequence().joinToString("\n") { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> rawLine
                trimmed.startsWith("#") -> {
                    uriAttrRegex.replace(rawLine) { match ->
                        val ref = match.groupValues[1]
                        val resolved = resolveUri(baseUri, ref)
                        if (resolved != null && isSafeHttpUrl(resolved)) {
                            """URI="$serverOrigin/proxy?u=${encodeBase64Url(resolved)}""""
                        } else {
                            match.value
                        }
                    }
                }
                else -> {
                    val resolved = resolveUri(baseUri, trimmed)
                    if (resolved != null && isSafeHttpUrl(resolved)) {
                        "$serverOrigin/proxy?u=${encodeBase64Url(resolved)}"
                    } else {
                        rawLine
                    }
                }
            }
        }
    }

    private fun resolveUri(baseUri: URI, ref: String): String? =
        runCatching { baseUri.resolve(ref).toString() }.getOrNull()

    private fun buildStateJson(serverOrigin: String): String {
        val media = currentMedia.get()
        val remote = remoteState.get()
        val obj = JSONObject()
        obj.put("hasMedia", media != null)
        obj.put("isPlaying", remote.isPlaying)
        obj.put("commandSeq", remote.commandSeq)
        obj.put("seekTargetSec", remote.seekTargetSec)
        obj.put("volume", remote.volume)
        obj.put("muted", remote.muted)
        if (media != null) {
            val ext = if (media.isHls) "m3u8" else "mp4"
            obj.put("mediaId", media.mediaId)
            obj.put("title", media.animeTitle)
            obj.put("episode", media.episodeNumber)
            obj.put("coverUrl", media.coverUrl)
            obj.put("isHls", media.isHls)
            obj.put("streamUrl", "$serverOrigin/stream.$ext?id=${encodeBase64Url(media.mediaId)}")
            obj.put("isClipOnly", media.isClipOnly)
            obj.put("clipStartSec", media.clipStartMs.coerceAtLeast(0L) / 1000.0)
            obj.put("clipEndSec", media.clipEndMs.coerceAtLeast(0L) / 1000.0)
        }
        return obj.toString()
    }

    private fun writeSimpleResponse(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
        explicitContentLength: Long = body.size.toLong()
    ) {
        val header = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(explicitContentLength).append("\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, HEAD, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Range, Content-Type\r\n")
            append("Cache-Control: no-store, no-cache\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (body.isNotEmpty()) {
            output.write(body)
        }
        output.flush()
    }

    private fun readLineCrLf(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        var prev = -1
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (sawAny) buf.toString(StandardCharsets.ISO_8859_1.name()) else null
            }
            sawAny = true
            if (b == '\n'.code) {
                val bytes = buf.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.ISO_8859_1)
            }
            buf.write(b)
            prev = b
            if (buf.size() > 8192) return null
        }
    }

    private fun parseQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        return query.split('&')
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
    }

    private fun encodeBase64Url(value: String): String =
        Base64.encodeToString(
            value.toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

    private fun decodeBase64Url(value: String): String? =
        runCatching {
            String(
                Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                StandardCharsets.UTF_8
            )
        }.getOrNull()

    private fun isSafeHttpUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    private fun friendlyBrowserLabel(ua: String): String {
        val lower = ua.lowercase()
        return when {
            lower.contains("tizen") || lower.contains("samsung") -> "Samsung Smart TV"
            lower.contains("web0s") || lower.contains("webos") -> "LG Smart TV"
            lower.contains("aft") || lower.contains("silk") -> "Fire TV"
            lower.contains("android tv") || lower.contains("bravia") -> "Android TV"
            lower.contains("xbox") -> "Xbox"
            lower.contains("playstation") -> "PlayStation"
            lower.contains("roku") -> "Roku TV"
            lower.contains("smarttv") || lower.contains("tv") -> "Smart TV"
            else -> "Navegador TV"
        }
    }

    private fun buildReceiverHtml(): String = """
        <!DOCTYPE html>
        <html lang="es">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1.0" />
          <title>KitsuneStream · Receptor TV</title>
          <script src="https://cdn.jsdelivr.net/npm/hls.js@1/dist/hls.min.js"></script>
          <style>
            * { box-sizing: border-box; margin: 0; padding: 0; }
            html, body { width: 100%; height: 100%; background: #05070c; color: #fff; font-family: system-ui, -apple-system, sans-serif; overflow: hidden; }
            #standby { position: fixed; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 18px;
              background: radial-gradient(circle at center, rgba(229,57,53,0.22), #070a12 60%, #04060b 100%); text-align: center; padding: 32px; }
            .logo { width: 112px; height: 112px; border-radius: 50%; border: 3px solid #ff5252; display: flex; align-items: center; justify-content: center;
              font-size: 46px; font-weight: 900; background: linear-gradient(135deg, rgba(255,82,82,0.25), rgba(64,196,255,0.2)); box-shadow: 0 0 40px rgba(255,82,82,0.3); }
            h1 { font-size: 40px; letter-spacing: 0.6px; }
            .pill { padding: 8px 18px; border-radius: 999px; border: 1px solid rgba(64,196,255,0.55); background: rgba(64,196,255,0.14); color: #80d8ff; font-weight: 700; font-size: 14px; }
            p { color: rgba(255,255,255,0.75); font-size: 18px; max-width: 560px; }
            #playerWrap { position: fixed; inset: 0; background: #000; display: none; }
            video { width: 100%; height: 100%; object-fit: contain; background: #000; }
            #hud { position: fixed; left: 32px; bottom: 32px; background: rgba(9,12,20,0.84); border: 1px solid rgba(255,82,82,0.55);
              border-radius: 16px; padding: 14px 22px; transition: opacity 0.4s ease; opacity: 0; pointer-events: none; }
            #hud.show { opacity: 1; }
            #hudTitle { font-size: 22px; font-weight: 800; }
            #hudEp { font-size: 15px; color: #ff6e6e; font-weight: 700; margin-top: 2px; }
            #tapStart { position: fixed; inset: 0; display: none; align-items: center; justify-content: center; background: rgba(0,0,0,0.55); z-index: 20; }
            #tapStart button { font-size: 20px; font-weight: 800; padding: 16px 32px; border-radius: 999px; border: none; background: #ff5252; color: #fff; cursor: pointer; }
          </style>
        </head>
        <body>
          <div id="standby">
            <div class="logo">K</div>
            <h1>KitsuneStream</h1>
            <div class="pill">Receptor TV independiente conectado</div>
            <p>Elige cualquier episodio en tu teléfono para reproducirlo aquí sin duplicar la pantalla del celular.</p>
          </div>
          <div id="playerWrap">
            <video id="video" playsinline autoplay controls></video>
            <div id="hud">
              <div id="hudTitle"></div>
              <div id="hudEp"></div>
            </div>
            <div id="tapStart"><button id="startBtn">▶ Iniciar reproducción</button></div>
          </div>
          <script>
            const standby = document.getElementById('standby');
            const playerWrap = document.getElementById('playerWrap');
            const video = document.getElementById('video');
            const hud = document.getElementById('hud');
            const hudTitle = document.getElementById('hudTitle');
            const hudEp = document.getElementById('hudEp');
            const tapStart = document.getElementById('tapStart');
            const startBtn = document.getElementById('startBtn');
            let hls = null;
            let currentMediaId = '';
            let lastCommandSeq = 0;
            let hudTimer = null;

            function showHud(title, ep) {
              hudTitle.textContent = title || 'KitsuneStream';
              hudEp.textContent = ep > 0 ? ('Episodio ' + ep) : '';
              hud.classList.add('show');
              if (hudTimer) clearTimeout(hudTimer);
              hudTimer = setTimeout(() => hud.classList.remove('show'), 3600);
            }

            function safePlay() {
              const p = video.play();
              if (p && p.catch) {
                p.catch(() => { tapStart.style.display = 'flex'; });
              }
            }

            startBtn.addEventListener('click', () => {
              tapStart.style.display = 'none';
              video.muted = false;
              video.play().catch(() => {});
              if (document.documentElement.requestFullscreen) {
                document.documentElement.requestFullscreen().catch(() => {});
              }
            });

            let activeClipStart = 0;
            let activeClipEnd = 0;
            let activeClipOnly = false;

            video.addEventListener('timeupdate', () => {
              if (activeClipOnly && activeClipEnd > activeClipStart && video.currentTime >= activeClipEnd) {
                video.currentTime = activeClipStart;
                if (!video.paused) safePlay();
              }
            });

            function loadMedia(state) {
              currentMediaId = state.mediaId;
              activeClipOnly = !!state.isClipOnly;
              activeClipStart = typeof state.clipStartSec === 'number' ? Math.max(0, state.clipStartSec) : 0;
              activeClipEnd = typeof state.clipEndSec === 'number' ? Math.max(0, state.clipEndSec) : 0;
              standby.style.display = 'none';
              playerWrap.style.display = 'block';
              tapStart.style.display = 'none';
              if (activeClipOnly) {
                if (typeof hud !== 'undefined' && hud) hud.classList.remove('show');
              } else {
                showHud(state.title, state.episode);
              }
              const initialTime = activeClipOnly ? activeClipStart : (state.seekTargetSec > 0 ? state.seekTargetSec : 0);
              if (hls) { hls.destroy(); hls = null; }
              if (state.isHls && window.Hls && Hls.isSupported()) {
                hls = new Hls({ enableWorker: true });
                hls.loadSource(state.streamUrl);
                hls.attachMedia(video);
                hls.on(Hls.Events.MANIFEST_PARSED, () => {
                  if (initialTime > 0) video.currentTime = initialTime;
                  if (state.isPlaying) safePlay();
                });
              } else {
                video.src = state.streamUrl;
                video.onloadedmetadata = () => {
                  if (initialTime > 0) video.currentTime = initialTime;
                  if (state.isPlaying) safePlay();
                };
              }
            }

            async function pollState() {
              try {
                const res = await fetch('/api/state', { cache: 'no-store' });
                const state = await res.json();
                if (!state.hasMedia) {
                  if (currentMediaId) {
                    currentMediaId = '';
                    video.pause();
                    video.removeAttribute('src');
                    video.load();
                    if (hls) { hls.destroy(); hls = null; }
                  }
                  playerWrap.style.display = 'none';
                  standby.style.display = 'flex';
                  return;
                }
                if (state.mediaId !== currentMediaId) {
                  lastCommandSeq = state.commandSeq;
                  loadMedia(state);
                  return;
                }
                if (state.commandSeq !== lastCommandSeq) {
                  lastCommandSeq = state.commandSeq;
                  video.muted = !!state.muted;
                  if (typeof state.volume === 'number') {
                    video.volume = Math.max(0, Math.min(1, state.volume / 100));
                  }
                  if (state.seekTargetSec >= 0 && isFinite(state.seekTargetSec)) {
                    video.currentTime = state.seekTargetSec;
                  }
                  if (state.isPlaying && video.paused) safePlay();
                  if (!state.isPlaying && !video.paused) video.pause();
                }
              } catch (_) {}
            }

            async function reportStatus() {
              if (!currentMediaId) return;
              try {
                await fetch('/api/status', {
                  method: 'POST',
                  headers: { 'Content-Type': 'application/json' },
                  body: JSON.stringify({
                    positionMs: Math.floor((video.currentTime || 0) * 1000),
                    durationMs: Math.floor((isFinite(video.duration) ? video.duration : 0) * 1000),
                    isPlaying: !video.paused && !video.ended
                  })
                });
              } catch (_) {}
            }

            setInterval(pollState, 1000);
            setInterval(reportStatus, 1500);
            pollState();
          </script>
        </body>
        </html>
    """.trimIndent()

    companion object {
        private const val TAG = "LocalCastServer"

        fun findLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val name = iface.name.lowercase()
                    val priority = when {
                        name.startsWith("wlan") -> 0
                        name.startsWith("eth") -> 1
                        name.startsWith("ap") -> 2
                        else -> 3
                    }
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            val host = addr.hostAddress ?: continue
                            candidates.add(priority to host)
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            }.getOrNull()
        }
    }
}
