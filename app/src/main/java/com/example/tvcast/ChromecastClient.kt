package com.example.tvcast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class ChromecastDevice(
    val id: String,
    val friendlyName: String,
    val modelName: String,
    val host: String,
    val port: Int = 8009
)

data class ChromecastStatusSnapshot(
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val isMuted: Boolean
)

/**
 * Pure Kotlin Chromecast (Google Cast / CastV2) discovery & independent remote media client.
 * - Discovers Chromecast, Google TV, Android TV, and Nest displays on LAN via NsdManager (`_googlecast._tcp.`).
 * - Connects directly over CastV2 TLS (port 8009) using Default Media Receiver (`CC1AD845`).
 * - Streams video directly from LocalCastServer without mirroring the phone screen.
 */
class ChromecastClient(
    context: Context
) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val requestIdCounter = AtomicInteger(1)
    private val connected = AtomicBoolean(false)
    private var socket: SSLSocket? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null
    private val writeLock = Any()

    private var readerThread: Thread? = null
    private var heartbeatThread: Thread? = null

    @Volatile
    private var activeDevice: ChromecastDevice? = null

    @Volatile
    private var appTransportId: String? = null

    @Volatile
    private var appSessionId: String? = null

    @Volatile
    private var mediaSessionId: Long? = null

    private val latestStatus = AtomicReference<ChromecastStatusSnapshot?>(null)

    suspend fun discoverDevices(timeoutMs: Long = 3_000L): List<ChromecastDevice> =
        withContext(Dispatchers.IO) {
            val manager = nsdManager ?: return@withContext emptyList()
            val found = ConcurrentHashMap<String, ChromecastDevice>()
            val multicastLock = runCatching {
                wifiManager?.createMulticastLock("KitsuneCastMdnsLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            val resolveExecutor = Executors.newCachedThreadPool()
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "mDNS startDiscovery failed: $errorCode")
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (!serviceInfo.serviceType.contains("googlecast", ignoreCase = true)) return
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        runCatching {
                            manager.registerServiceInfoCallback(
                                serviceInfo,
                                resolveExecutor,
                                object : NsdManager.ServiceInfoCallback {
                                    override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit
                                    override fun onServiceLost() = Unit
                                    override fun onServiceInfoCallbackUnregistered() = Unit
                                    override fun onServiceUpdated(info: NsdServiceInfo) {
                                        extractDevice(info)?.let { dev -> found[dev.id] = dev }
                                        runCatching { manager.unregisterServiceInfoCallback(this) }
                                    }
                                }
                            )
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        runCatching {
                            manager.resolveService(
                                serviceInfo,
                                object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) = Unit
                                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                                        extractDevice(resolved)?.let { dev -> found[dev.id] = dev }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            try {
                manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
                delay(timeoutMs)
            } catch (e: Throwable) {
                Log.w(TAG, "Chromecast discovery error: ${e.message}")
            } finally {
                runCatching { manager.stopServiceDiscovery(listener) }
                runCatching { resolveExecutor.shutdownNow() }
                runCatching {
                    if (multicastLock?.isHeld == true) multicastLock.release()
                }
            }

            found.values.sortedBy { it.friendlyName.lowercase() }
        }

    private fun extractDevice(info: NsdServiceInfo): ChromecastDevice? {
        val hostAddr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                ?: info.hostAddresses.firstOrNull()?.hostAddress
        } else {
            @Suppress("DEPRECATION")
            info.host?.hostAddress
        } ?: return null

        val port = info.port.takeIf { it > 0 } ?: 8009
        val attrs = info.attributes
        val friendly = attrs["fn"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
        val model = attrs["md"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
        val id = attrs["id"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
            .ifBlank { "$hostAddr:$port" }

        return ChromecastDevice(
            id = id,
            friendlyName = friendly.ifBlank { info.serviceName.ifBlank { "Chromecast" } },
            modelName = model.ifBlank { "Chromecast" },
            host = hostAddr,
            port = port
        )
    }

    suspend fun connect(device: ChromecastDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (connected.get() && activeDevice?.id == device.id && socket?.isClosed == false) {
                return@runCatching
            }
            disconnectInternal()

            val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            })
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, trustAll, SecureRandom())
            val sslSocket = sslContext.socketFactory.createSocket() as SSLSocket
            sslSocket.connect(InetSocketAddress(device.host, device.port), 6_000)
            sslSocket.soTimeout = 0
            sslSocket.startHandshake()

            socket = sslSocket
            input = DataInputStream(sslSocket.inputStream)
            output = DataOutputStream(sslSocket.outputStream)
            activeDevice = device
            connected.set(true)

            startReaderLoop()
            startHeartbeatLoop()

            sendJson(RECEIVER_ID, NS_CONNECTION, JSONObject().put("type", "CONNECT"))
            sendJson(
                RECEIVER_ID,
                NS_RECEIVER,
                JSONObject()
                    .put("type", "GET_STATUS")
                    .put("requestId", nextReqId())
            )
            Unit
        }
    }

    suspend fun loadAndPlay(
        device: ChromecastDevice,
        streamUrl: String,
        title: String,
        subtitle: String,
        coverUrl: String,
        isHls: Boolean,
        startPositionMs: Long = 0L,
        isClipOnly: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            connect(device).getOrThrow()

            // Launch Default Media Receiver if not already active
            val transport = ensureMediaAppLaunched()
                ?: throw IllegalStateException("No se pudo iniciar el receptor multimedia en Chromecast.")

            sendJson(transport, NS_CONNECTION, JSONObject().put("type", "CONNECT"))

            val metadata = JSONObject().put("metadataType", 0)
            if (!isClipOnly) {
                metadata.put("title", title)
                if (subtitle.isNotBlank()) metadata.put("subtitle", subtitle)
                if (coverUrl.isNotBlank()) {
                    metadata.put(
                        "images",
                        JSONArray().put(JSONObject().put("url", coverUrl))
                    )
                }
            }

            val contentType = if (isHls) "application/x-mpegurl" else "video/mp4"
            val mediaObj = JSONObject()
                .put("contentId", streamUrl)
                .put("streamType", "BUFFERED")
                .put("contentType", contentType)
                .put("metadata", metadata)

            if (isHls) {
                mediaObj.put("hlsSegmentFormat", "ts")
            }

            val loadPayload = JSONObject()
                .put("type", "LOAD")
                .put("requestId", nextReqId())
                .put("autoplay", true)
                .put("currentTime", (startPositionMs.coerceAtLeast(0L) / 1000.0))
                .put("media", mediaObj)

            mediaSessionId = null
            sendJson(transport, NS_MEDIA, loadPayload)

            // Wait briefly for MEDIA_STATUS so mediaSessionId is populated
            val deadline = System.currentTimeMillis() + 4_500L
            while (mediaSessionId == null && connected.get() && System.currentTimeMillis() < deadline) {
                delay(150L)
            }
            Unit
        }
    }

    suspend fun play(): Result<Unit> = withContext(Dispatchers.IO) {
        sendMediaCommand("PLAY")
    }

    suspend fun pause(): Result<Unit> = withContext(Dispatchers.IO) {
        sendMediaCommand("PAUSE")
    }

    suspend fun stop(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val transport = appTransportId
            val msid = mediaSessionId
            if (transport != null && msid != null && connected.get()) {
                sendJson(
                    transport,
                    NS_MEDIA,
                    JSONObject()
                        .put("type", "STOP")
                        .put("requestId", nextReqId())
                        .put("mediaSessionId", msid)
                )
            }
            mediaSessionId = null
            Unit
        }
    }

    suspend fun seek(positionMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val transport = appTransportId ?: return@runCatching
            val msid = mediaSessionId ?: return@runCatching
            sendJson(
                transport,
                NS_MEDIA,
                JSONObject()
                    .put("type", "SEEK")
                    .put("requestId", nextReqId())
                    .put("mediaSessionId", msid)
                    .put("currentTime", (positionMs.coerceAtLeast(0L) / 1000.0))
            )
            Unit
        }
    }

    suspend fun setMute(muted: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!connected.get()) return@runCatching
            sendJson(
                RECEIVER_ID,
                NS_RECEIVER,
                JSONObject()
                    .put("type", "SET_VOLUME")
                    .put("requestId", nextReqId())
                    .put("volume", JSONObject().put("muted", muted))
            )
            Unit
        }
    }

    suspend fun pollStatus(): ChromecastStatusSnapshot? = withContext(Dispatchers.IO) {
        if (!connected.get()) return@withContext null
        val transport = appTransportId
        if (transport != null) {
            runCatching {
                sendJson(
                    transport,
                    NS_MEDIA,
                    JSONObject()
                        .put("type", "GET_STATUS")
                        .put("requestId", nextReqId())
                )
            }
            delay(180L)
        }
        latestStatus.get()
    }

    fun isConnected(): Boolean = connected.get() && socket?.isClosed == false

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching {
            val sessionId = appSessionId
            if (connected.get() && !sessionId.isNullOrBlank()) {
                sendJson(
                    RECEIVER_ID,
                    NS_RECEIVER,
                    JSONObject()
                        .put("type", "STOP")
                        .put("requestId", nextReqId())
                        .put("sessionId", sessionId)
                )
            }
        }
        disconnectInternal()
    }

    private fun disconnectInternal() {
        connected.set(false)
        appTransportId = null
        appSessionId = null
        mediaSessionId = null
        activeDevice = null
        latestStatus.set(null)
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
        readerThread?.interrupt()
        readerThread = null
        heartbeatThread?.interrupt()
        heartbeatThread = null
    }

    private suspend fun ensureMediaAppLaunched(): String? {
        appTransportId?.let { return it }
        sendJson(
            RECEIVER_ID,
            NS_RECEIVER,
            JSONObject()
                .put("type", "LAUNCH")
                .put("requestId", nextReqId())
                .put("appId", DEFAULT_MEDIA_RECEIVER_APP_ID)
        )
        val deadline = System.currentTimeMillis() + 6_500L
        while (appTransportId == null && connected.get() && System.currentTimeMillis() < deadline) {
            delay(150L)
        }
        return appTransportId
    }

    private fun sendMediaCommand(type: String): Result<Unit> = runCatching {
        val transport = appTransportId
            ?: throw IllegalStateException("Chromecast sin sesión activa")
        val msid = mediaSessionId
            ?: throw IllegalStateException("Chromecast sin mediaSessionId")
        sendJson(
            transport,
            NS_MEDIA,
            JSONObject()
                .put("type", type)
                .put("requestId", nextReqId())
                .put("mediaSessionId", msid)
        )
    }

    private fun startHeartbeatLoop() {
        heartbeatThread = Thread({
            while (connected.get()) {
                try {
                    Thread.sleep(5_000L)
                    if (!connected.get()) break
                    sendJson(RECEIVER_ID, NS_HEARTBEAT, JSONObject().put("type", "PING"))
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    connected.set(false)
                    break
                }
            }
        }, "KitsuneCastHeartbeat").apply {
            isDaemon = true
            start()
        }
    }

    private fun startReaderLoop() {
        readerThread = Thread({
            val inp = input ?: return@Thread
            while (connected.get()) {
                try {
                    val length = inp.readInt()
                    if (length <= 0 || length > 1024 * 512) break
                    val payload = ByteArray(length)
                    inp.readFully(payload)
                    val msg = decodeCastMessage(payload) ?: continue
                    handleIncomingMessage(msg.first, msg.second)
                } catch (_: EOFException) {
                    break
                } catch (_: Throwable) {
                    break
                }
            }
            connected.set(false)
        }, "KitsuneCastReader").apply {
            isDaemon = true
            start()
        }
    }

    private fun handleIncomingMessage(namespace: String, jsonText: String) {
        if (jsonText.isBlank()) return
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return
        val type = obj.optString("type")
        when {
            namespace == NS_HEARTBEAT && type == "PING" -> {
                runCatching {
                    sendJson(RECEIVER_ID, NS_HEARTBEAT, JSONObject().put("type", "PONG"))
                }
            }
            namespace == NS_RECEIVER && type == "RECEIVER_STATUS" -> {
                val status = obj.optJSONObject("status") ?: return
                val volume = status.optJSONObject("volume")
                val muted = volume?.optBoolean("muted", false) ?: (latestStatus.get()?.isMuted == true)
                val apps = status.optJSONArray("applications")
                if (apps != null) {
                    for (i in 0 until apps.length()) {
                        val app = apps.optJSONObject(i) ?: continue
                        if (app.optString("appId") == DEFAULT_MEDIA_RECEIVER_APP_ID) {
                            appTransportId = app.optString("transportId").takeIf { it.isNotBlank() }
                            appSessionId = app.optString("sessionId").takeIf { it.isNotBlank() }
                        }
                    }
                }
                val prev = latestStatus.get()
                if (prev != null) {
                    latestStatus.set(prev.copy(isMuted = muted))
                }
            }
            namespace == NS_MEDIA && type == "MEDIA_STATUS" -> {
                val statuses = obj.optJSONArray("status") ?: return
                if (statuses.length() == 0) return
                val st = statuses.optJSONObject(0) ?: return
                if (st.has("mediaSessionId")) {
                    mediaSessionId = st.optLong("mediaSessionId")
                }
                val playerState = st.optString("playerState")
                val isPlaying = playerState == "PLAYING" || playerState == "BUFFERING"
                val posSec = st.optDouble("currentTime", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
                val durSec = st.optJSONObject("media")
                    ?.optDouble("duration", 0.0)
                    ?.takeIf { !it.isNaN() && it > 0.0 }
                    ?: ((latestStatus.get()?.durationMs ?: 0L) / 1000.0)
                val muted = st.optJSONObject("volume")?.optBoolean("muted")
                    ?: (latestStatus.get()?.isMuted == true)

                latestStatus.set(
                    ChromecastStatusSnapshot(
                        positionMs = (posSec * 1000.0).toLong(),
                        durationMs = (durSec * 1000.0).toLong(),
                        isPlaying = isPlaying,
                        isMuted = muted
                    )
                )
            }
        }
    }

    private fun sendJson(destinationId: String, namespace: String, payload: JSONObject) {
        val out = output ?: throw IllegalStateException("Chromecast socket closed")
        val body = encodeCastMessage(
            sourceId = SENDER_ID,
            destinationId = destinationId,
            namespace = namespace,
            payloadUtf8 = payload.toString()
        )
        synchronized(writeLock) {
            out.writeInt(body.size)
            out.write(body)
            out.flush()
        }
    }

    private fun nextReqId(): Int = requestIdCounter.getAndIncrement()

    // Compact protobuf encoder for extensions.api.cast_channel.CastMessage
    private fun encodeCastMessage(
        sourceId: String,
        destinationId: String,
        namespace: String,
        payloadUtf8: String
    ): ByteArray {
        val bos = ByteArrayOutputStream(payloadUtf8.length + 96)
        writeVarintField(bos, 1, 0L) // protocol_version = CASTV2_1_0
        writeStringField(bos, 2, sourceId)
        writeStringField(bos, 3, destinationId)
        writeStringField(bos, 4, namespace)
        writeVarintField(bos, 5, 0L) // payload_type = STRING
        writeStringField(bos, 6, payloadUtf8)
        return bos.toByteArray()
    }

    private fun writeVarintField(bos: ByteArrayOutputStream, fieldNumber: Int, value: Long) {
        writeRawVarint(bos, (fieldNumber shl 3).toLong()) // wire type 0
        writeRawVarint(bos, value)
    }

    private fun writeStringField(bos: ByteArrayOutputStream, fieldNumber: Int, text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        writeRawVarint(bos, ((fieldNumber shl 3) or 2).toLong()) // wire type 2
        writeRawVarint(bos, bytes.size.toLong())
        bos.write(bytes)
    }

    private fun writeRawVarint(bos: ByteArrayOutputStream, initial: Long) {
        var v = initial
        while (true) {
            if ((v and 0x7FL.inv()) == 0L) {
                bos.write(v.toInt())
                return
            }
            bos.write(((v.toInt() and 0x7F) or 0x80))
            v = v ushr 7
        }
    }

    // Returns (namespace, payloadUtf8)
    private fun decodeCastMessage(data: ByteArray): Pair<String, String>? {
        var idx = 0
        var namespace = ""
        var payloadUtf8 = ""
        while (idx < data.size) {
            val (tag, nextIdx) = readVarint(data, idx) ?: break
            idx = nextIdx
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (wireType) {
                0 -> {
                    val (_, afterVarint) = readVarint(data, idx) ?: break
                    idx = afterVarint
                }
                2 -> {
                    val (lenLong, afterLen) = readVarint(data, idx) ?: break
                    val len = lenLong.toInt()
                    idx = afterLen
                    if (len < 0 || idx + len > data.size) break
                    if (fieldNum == 4) {
                        namespace = String(data, idx, len, StandardCharsets.UTF_8)
                    } else if (fieldNum == 6) {
                        payloadUtf8 = String(data, idx, len, StandardCharsets.UTF_8)
                    }
                    idx += len
                }
                1 -> idx += 8
                5 -> idx += 4
                else -> break
            }
        }
        return if (namespace.isNotEmpty()) namespace to payloadUtf8 else null
    }

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var idx = start
        while (idx < data.size && shift < 64) {
            val b = data[idx++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to idx
            shift += 7
        }
        return null
    }

    companion object {
        private const val TAG = "ChromecastClient"
        private const val SERVICE_TYPE = "_googlecast._tcp."
        private const val DEFAULT_MEDIA_RECEIVER_APP_ID = "CC1AD845"
        private const val SENDER_ID = "sender-0"
        private const val RECEIVER_ID = "receiver-0"
        private const val NS_CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
        private const val NS_HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
        private const val NS_RECEIVER = "urn:x-cast:com.google.cast.receiver"
        private const val NS_MEDIA = "urn:x-cast:com.google.cast.media"
    }
}
