package com.example.tvcast

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.charset.StandardCharsets

data class DlnaRendererDevice(
    val id: String,
    val friendlyName: String,
    val manufacturer: String,
    val modelName: String,
    val locationUrl: String,
    val avTransportControlUrl: String,
    val renderingControlUrl: String?,
    val avTransportServiceType: String = "urn:schemas-upnp-org:service:AVTransport:1",
    val renderingControlServiceType: String = "urn:schemas-upnp-org:service:RenderingControl:1"
)

data class DlnaPositionSnapshot(
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val hasValidTransportState: Boolean = true
)

/**
 * Pure Kotlin UPnP / DLNA MediaRenderer discovery (SSDP multicast M-SEARCH) and
 * SOAP AVTransport:1 / RenderingControl:1 remote playback client.
 * Streams video independently to Smart TVs (Samsung, LG, Android TV, Roku, Xbox, Kodi)
 * without mirroring the phone screen.
 */
class DlnaCastClient(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val wifiManager = context.applicationContext
        .getSystemService(Context.WIFI_SERVICE) as? WifiManager

    suspend fun discoverRenderers(timeoutMs: Int = 2_800): List<DlnaRendererDevice> =
        withContext(Dispatchers.IO) {
            val locations = LinkedHashSet<String>()
            val multicastLock = runCatching {
                wifiManager?.createMulticastLock("KitsuneDlnaLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            try {
                val searchTargets = listOf(
                    "urn:schemas-upnp-org:device:MediaRenderer:1",
                    "urn:schemas-upnp-org:service:AVTransport:1"
                )
                DatagramSocket().use { socket ->
                    socket.soTimeout = 450
                    socket.broadcast = true
                    val multicastAddr = InetAddress.getByName(SSDP_HOST)
                    for (st in searchTargets) {
                        val payload = buildString {
                            append("M-SEARCH * HTTP/1.1\r\n")
                            append("HOST: $SSDP_HOST:$SSDP_PORT\r\n")
                            append("MAN: \"ssdp:discover\"\r\n")
                            append("MX: 2\r\n")
                            append("ST: $st\r\n\r\n")
                        }.toByteArray(StandardCharsets.US_ASCII)
                        runCatching {
                            socket.send(DatagramPacket(payload, payload.size, multicastAddr, SSDP_PORT))
                        }
                    }

                    val deadline = System.currentTimeMillis() + timeoutMs
                    val buffer = ByteArray(4096)
                    while (System.currentTimeMillis() < deadline) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        try {
                            socket.receive(packet)
                            val response = String(packet.data, 0, packet.length, StandardCharsets.ISO_8859_1)
                            parseLocationHeader(response)?.let { loc -> locations.add(loc) }
                        } catch (_: SocketTimeoutException) {
                            // keep polling until deadline
                        }
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "SSDP discovery error: ${e.message}")
            } finally {
                runCatching {
                    if (multicastLock?.isHeld == true) multicastLock.release()
                }
            }

            val devices = LinkedHashMap<String, DlnaRendererDevice>()
            for (loc in locations) {
                fetchDeviceDescription(loc)?.let { dev ->
                    devices[dev.id] = dev
                }
            }
            devices.values.sortedBy { it.friendlyName.lowercase() }
        }

    suspend fun loadAndPlay(
        device: DlnaRendererDevice,
        streamUrl: String,
        title: String,
        isHls: Boolean,
        startPositionMs: Long = 0L
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val avNs = device.avTransportServiceType.ifBlank { AV_TRANSPORT_NS }
            // Some TVs reject SetAVTransportURI unless stopped first
            runCatching {
                sendSoapAction(
                    device.avTransportControlUrl,
                    avNs,
                    "Stop",
                    "<u:Stop xmlns:u=\"$avNs\"><InstanceID>0</InstanceID></u:Stop>"
                )
            }
            val mime = if (isHls) "application/vnd.apple.mpegurl" else "video/mp4"
            val didl = buildDidlLiteMetadata(streamUrl, title, mime)
            val setUriBody = """
                <u:SetAVTransportURI xmlns:u="$avNs">
                  <InstanceID>0</InstanceID>
                  <CurrentURI>${escapeXml(streamUrl)}</CurrentURI>
                  <CurrentURIMetaData>${escapeXml(didl)}</CurrentURIMetaData>
                </u:SetAVTransportURI>
            """.trimIndent()
            sendSoapAction(device.avTransportControlUrl, avNs, "SetAVTransportURI", setUriBody)

            val playBody = """
                <u:Play xmlns:u="$avNs">
                  <InstanceID>0</InstanceID>
                  <Speed>1</Speed>
                </u:Play>
            """.trimIndent()
            sendSoapAction(device.avTransportControlUrl, avNs, "Play", playBody)

            if (startPositionMs > 2_000L) {
                runCatching {
                    kotlinx.coroutines.delay(900L)
                    seek(device, startPositionMs)
                }
            }
            Unit
        }
    }

    suspend fun play(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val avNs = device.avTransportServiceType.ifBlank { AV_TRANSPORT_NS }
            val body = """
                <u:Play xmlns:u="$avNs">
                  <InstanceID>0</InstanceID>
                  <Speed>1</Speed>
                </u:Play>
            """.trimIndent()
            sendSoapAction(device.avTransportControlUrl, avNs, "Play", body)
            Unit
        }
    }

    suspend fun pause(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val avNs = device.avTransportServiceType.ifBlank { AV_TRANSPORT_NS }
            val body = """
                <u:Pause xmlns:u="$avNs">
                  <InstanceID>0</InstanceID>
                </u:Pause>
            """.trimIndent()
            sendSoapAction(device.avTransportControlUrl, avNs, "Pause", body)
            Unit
        }
    }

    suspend fun stop(device: DlnaRendererDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val avNs = device.avTransportServiceType.ifBlank { AV_TRANSPORT_NS }
            val body = """
                <u:Stop xmlns:u="$avNs">
                  <InstanceID>0</InstanceID>
                </u:Stop>
            """.trimIndent()
            sendSoapAction(device.avTransportControlUrl, avNs, "Stop", body)
            Unit
        }
    }

    suspend fun seek(device: DlnaRendererDevice, positionMs: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val avNs = device.avTransportServiceType.ifBlank { AV_TRANSPORT_NS }
                val target = formatUpnpTime(positionMs.coerceAtLeast(0L))
                val relBody = """
                    <u:Seek xmlns:u="$avNs">
                      <InstanceID>0</InstanceID>
                      <Unit>REL_TIME</Unit>
                      <Target>$target</Target>
                    </u:Seek>
                """.trimIndent()
                val relResult = runCatching {
                    sendSoapAction(device.avTransportControlUrl, avNs, "Seek", relBody)
                }
                if (relResult.isFailure) {
                    val absBody = """
                        <u:Seek xmlns:u="$avNs">
                          <InstanceID>0</InstanceID>
                          <Unit>ABS_TIME</Unit>
                          <Target>$target</Target>
                        </u:Seek>
                    """.trimIndent()
                    sendSoapAction(device.avTransportControlUrl, avNs, "Seek", absBody)
                }
                Unit
            }
        }

    suspend fun setMute(device: DlnaRendererDevice, muted: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val url = device.renderingControlUrl ?: return@withContext Result.success(Unit)
            val rcNs = device.renderingControlServiceType.ifBlank { RENDERING_CONTROL_NS }
            runCatching {
                val body = """
                    <u:SetMute xmlns:u="$rcNs">
                      <InstanceID>0</InstanceID>
                      <Channel>Master</Channel>
                      <DesiredMute>${if (muted) "1" else "0"}</DesiredMute>
                    </u:SetMute>
                """.trimIndent()
                sendSoapAction(url, rcNs, "SetMute", body)
                Unit
            }
        }

    suspend fun getPositionSnapshot(device: DlnaRendererDevice): DlnaPositionSnapshot? =
        withContext(Dispatchers.IO) {
            runCatching {
                val avNs = device.avTransportServiceType.ifBlank { AV_TRANSPORT_NS }
                val posXml = sendSoapAction(
                    device.avTransportControlUrl,
                    avNs,
                    "GetPositionInfo",
                    "<u:GetPositionInfo xmlns:u=\"$avNs\"><InstanceID>0</InstanceID></u:GetPositionInfo>"
                )
                val infoXml = runCatching {
                    sendSoapAction(
                        device.avTransportControlUrl,
                        avNs,
                        "GetTransportInfo",
                        "<u:GetTransportInfo xmlns:u=\"$avNs\"><InstanceID>0</InstanceID></u:GetTransportInfo>"
                    )
                }.getOrDefault("")
                val relTime = extractXmlTag(posXml, "RelTime").orEmpty()
                val absTime = extractXmlTag(posXml, "AbsTime").orEmpty()
                val trackDur = extractXmlTag(posXml, "TrackDuration").orEmpty()
                val transportState = extractXmlTag(infoXml, "CurrentTransportState").orEmpty()
                val posMs = parseUpnpTime(relTime).takeIf { it > 0L } ?: parseUpnpTime(absTime)
                val durMs = parseUpnpTime(trackDur)
                val hasState = transportState.isNotBlank()
                DlnaPositionSnapshot(
                    positionMs = posMs,
                    durationMs = durMs,
                    isPlaying = transportState.equals("PLAYING", ignoreCase = true) ||
                        transportState.equals("TRANSITIONING", ignoreCase = true),
                    hasValidTransportState = hasState
                )
            }.getOrNull()
        }

    private fun fetchDeviceDescription(locationUrl: String): DlnaRendererDevice? {
        return runCatching {
            val req = Request.Builder().url(locationUrl).get().build()
            val xml = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            if (xml.isBlank()) return null

            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }

            var friendlyName = ""
            var manufacturer = ""
            var modelName = ""
            var udn = ""
            var inService = false
            var currentServiceType = ""
            var currentControlUrl = ""
            var avTransportUrl: String? = null
            var avTransportType: String = AV_TRANSPORT_NS
            var renderingUrl: String? = null
            var renderingType: String = RENDERING_CONTROL_NS
            var currentTag = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.substringAfter(':').lowercase()
                        if (currentTag == "service") {
                            inService = true
                            currentServiceType = ""
                            currentControlUrl = ""
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            if (inService) {
                                when (currentTag) {
                                    "servicetype" -> currentServiceType = text
                                    "controlurl" -> currentControlUrl = text
                                }
                            } else {
                                when (currentTag) {
                                    "friendlyname" -> if (friendlyName.isEmpty()) friendlyName = text
                                    "manufacturer" -> if (manufacturer.isEmpty()) manufacturer = text
                                    "modelname" -> if (modelName.isEmpty()) modelName = text
                                    "udn" -> if (udn.isEmpty()) udn = text
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val endTag = parser.name.substringAfter(':').lowercase()
                        if (endTag == "service" && inService) {
                            if (currentServiceType.contains("AVTransport", ignoreCase = true) &&
                                currentControlUrl.isNotBlank()
                            ) {
                                avTransportUrl = resolveUrl(locationUrl, currentControlUrl)
                                avTransportType = currentServiceType
                            } else if (currentServiceType.contains("RenderingControl", ignoreCase = true) &&
                                currentControlUrl.isNotBlank()
                            ) {
                                renderingUrl = resolveUrl(locationUrl, currentControlUrl)
                                renderingType = currentServiceType
                            }
                            inService = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }

            val control = avTransportUrl ?: return null
            DlnaRendererDevice(
                id = udn.ifBlank { locationUrl },
                friendlyName = friendlyName.ifBlank { modelName.ifBlank { "Smart TV" } },
                manufacturer = manufacturer,
                modelName = modelName,
                locationUrl = locationUrl,
                avTransportControlUrl = control,
                renderingControlUrl = renderingUrl,
                avTransportServiceType = avTransportType,
                renderingControlServiceType = renderingType
            )
        }.getOrNull()
    }

    private fun sendSoapAction(
        controlUrl: String,
        serviceNs: String,
        action: String,
        innerBody: String
    ): String {
        val envelope = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                $innerBody
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        val req = Request.Builder()
            .url(controlUrl)
            .header("Content-Type", "text/xml; charset=\"utf-8\"")
            .header("SOAPACTION", "\"$serviceNs#$action\"")
            .post(envelope.toRequestBody(SOAP_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("TV SOAP $action error HTTP ${resp.code}")
            }
            return text
        }
    }

    private fun parseLocationHeader(ssdpResponse: String): String? {
        return ssdpResponse.lineSequence()
            .firstOrNull { it.trimStart().startsWith("LOCATION:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
    }

    private fun resolveUrl(baseUrl: String, relative: String): String? =
        runCatching { URI(baseUrl).resolve(relative).toString() }.getOrNull()

    private fun buildDidlLiteMetadata(streamUrl: String, title: String, mime: String): String =
        """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>${escapeXml(title)}</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:$mime:DLNA.ORG_OP=01;DLNA.ORG_FLAGS=01700000000000000000000000000000">${escapeXml(streamUrl)}</res></item></DIDL-Lite>"""

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun extractXmlTag(xml: String, tagName: String): String? {
        val regex = Regex("""<(?:[\w-]+:)?$tagName[^>]*>([^<]*)</(?:[\w-]+:)?$tagName>""", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun formatUpnpTime(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return String.format("%02d:%02d:%02d", hours, minutes, seconds)
    }

    private fun parseUpnpTime(raw: String): Long {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.equals("NOT_IMPLEMENTED", ignoreCase = true)) return 0L
        val parts = clean.substringBefore('.').split(':')
        if (parts.size != 3) return 0L
        val h = parts[0].toLongOrNull() ?: return 0L
        val m = parts[1].toLongOrNull() ?: return 0L
        val s = parts[2].toLongOrNull() ?: return 0L
        return ((h * 3600L + m * 60L + s) * 1000L).coerceAtLeast(0L)
    }

    companion object {
        private const val TAG = "DlnaCastClient"
        private const val SSDP_HOST = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val AV_TRANSPORT_NS = "urn:schemas-upnp-org:service:AVTransport:1"
        private const val RENDERING_CONTROL_NS = "urn:schemas-upnp-org:service:RenderingControl:1"
        private val SOAP_MEDIA_TYPE = "text/xml; charset=utf-8".toMediaType()
    }
}
