package com.example.data

import com.example.model.KitsuneJson
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * DNS-over-HTTPS (Cloudflare 1.1.1.1 + Google 8.8.8.8) resolver prioritizing IPv4 (A records)
 * with bootstrap IP resolution and automatic fallback to system DNS sorted IPv4-first.
 */
class SecureIpv4DohDns(
    private val systemDns: Dns = Dns.SYSTEM,
    private val enableNetworkDoh: Boolean = true
) : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val bootstrapDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return when (hostname.lowercase()) {
                "cloudflare-dns.com" -> listOf(
                    InetAddress.getByAddress("cloudflare-dns.com", byteArrayOf(1, 1, 1, 1)),
                    InetAddress.getByAddress("cloudflare-dns.com", byteArrayOf(1, 0, 0, 1))
                )
                "dns.google" -> listOf(
                    InetAddress.getByAddress("dns.google", byteArrayOf(8, 8, 8, 8)),
                    InetAddress.getByAddress("dns.google", byteArrayOf(8, 8, 4, 4))
                )
                else -> sortIpv4First(systemDns.lookup(hostname))
            }
        }
    }

    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(bootstrapDns)
            .connectTimeout(2_500, TimeUnit.MILLISECONDS)
            .readTimeout(3_000, TimeUnit.MILLISECONDS)
            .writeTimeout(2_500, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim().lowercase()
        if (cleanHost.isEmpty()) throw UnknownHostException("Empty hostname")

        if (isLiteralIpOrLocalHost(cleanHost)) {
            return sortIpv4First(systemDns.lookup(hostname))
        }

        val now = System.currentTimeMillis()
        cache[cleanHost]?.let { entry ->
            if (now < entry.expiresAtMs && entry.addresses.isNotEmpty()) {
                return entry.addresses
            }
        }

        if (enableNetworkDoh) {
            val dohResolved = resolveViaDoh(cleanHost)
            if (dohResolved != null && dohResolved.first.isNotEmpty()) {
                val ttlMs = dohResolved.second.coerceIn(MIN_TTL_SEC, MAX_TTL_SEC) * 1_000L
                putCache(cleanHost, dohResolved.first, now + ttlMs)
                return dohResolved.first
            }
        }

        val systemAddresses = sortIpv4First(systemDns.lookup(hostname))
        if (systemAddresses.isNotEmpty()) {
            putCache(cleanHost, systemAddresses, now + FALLBACK_TTL_MS)
        }
        return systemAddresses
    }

    private fun resolveViaDoh(hostname: String): Pair<List<InetAddress>, Long>? {
        val endpoints = listOf(
            "https://cloudflare-dns.com/dns-query",
            "https://dns.google/resolve"
        )
        for (base in endpoints) {
            val result = runCatching {
                val url = base.toHttpUrl().newBuilder()
                    .addQueryParameter("name", hostname)
                    .addQueryParameter("type", "A")
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .get()
                    .build()
                dohClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@use null
                    parseDohIpv4Json(body)
                }
            }.getOrNull()
            if (result != null && result.first.isNotEmpty()) {
                return result
            }
        }
        return null
    }

    private fun putCache(hostname: String, addresses: List<InetAddress>, expiresAtMs: Long) {
        if (cache.size > MAX_CACHE_ENTRIES) {
            val now = System.currentTimeMillis()
            cache.entries.removeIf { it.value.expiresAtMs <= now }
            if (cache.size > MAX_CACHE_ENTRIES) {
                cache.clear()
            }
        }
        cache[hostname] = CacheEntry(addresses = addresses, expiresAtMs = expiresAtMs)
    }

    companion object {
        private const val MIN_TTL_SEC = 60L
        private const val MAX_TTL_SEC = 600L
        private const val FALLBACK_TTL_MS = 30_000L
        private const val MAX_CACHE_ENTRIES = 256
        private val IPV4_LITERAL_REGEX = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")

        internal fun isLiteralIpOrLocalHost(hostname: String): Boolean {
            return hostname == "localhost" ||
                hostname.endsWith(".local") ||
                hostname.contains(":") || // IPv6 literal
                IPV4_LITERAL_REGEX.matches(hostname)
        }

        internal fun sortIpv4First(addresses: List<InetAddress>): List<InetAddress> {
            if (addresses.size <= 1) return addresses
            val ipv4 = addresses.filterIsInstance<Inet4Address>()
            val others = addresses.filter { it !is Inet4Address }
            return ipv4 + others
        }

        internal fun parseDohIpv4Json(jsonText: String): Pair<List<InetAddress>, Long> {
            val root = runCatching { KitsuneJson.parseToJsonElement(jsonText).jsonObject }.getOrNull()
                ?: return emptyList<InetAddress>() to MIN_TTL_SEC
            val status = root["Status"]?.jsonPrimitive?.intOrNull ?: -1
            if (status != 0) return emptyList<InetAddress>() to MIN_TTL_SEC

            val answers = root["Answer"]?.jsonArray ?: return emptyList<InetAddress>() to MIN_TTL_SEC
            val ips = mutableListOf<InetAddress>()
            var minTtl = MAX_TTL_SEC

            for (element in answers) {
                val obj = runCatching { element.jsonObject }.getOrNull() ?: continue
                val type = obj["type"]?.jsonPrimitive?.intOrNull ?: continue
                if (type != 1) continue // Type 1 = IPv4 A record
                val ipLiteral = obj["data"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (!IPV4_LITERAL_REGEX.matches(ipLiteral)) continue
                val addr = runCatching { InetAddress.getByName(ipLiteral) }.getOrNull()
                if (addr is Inet4Address) {
                    ips += addr
                    val ttl = obj["TTL"]?.jsonPrimitive?.intOrNull?.toLong() ?: MIN_TTL_SEC
                    if (ttl in 1..minTtl) {
                        minTtl = ttl
                    }
                }
            }
            return ips to minTtl.coerceIn(MIN_TTL_SEC, MAX_TTL_SEC)
        }
    }
}
