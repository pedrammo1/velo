package dev.velo.downloader.engine

import dev.velo.downloader.data.prefs.DnsProvider
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.ProxySelector
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * DNS-over-HTTPS (DoH) resolver with A + AAAA resolution, TTL caching,
 * proxy-aware bootstrap requests, and optional strict no-fallback mode.
 */
class DohDnsResolver(
    private val providerSelector: () -> DnsProvider,
    private val strictDohSelector: () -> Boolean = { false },
    private val proxySelector: ProxySelector? = null
) : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMillis: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    // Isolated client using system DNS strictly for resolving the DoH endpoint itself
    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .apply {
                if (proxySelector != null) {
                    proxySelector(proxySelector)
                }
            }
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val provider = providerSelector()
        val dohUrl = provider.dohUrl
        if (provider == DnsProvider.SYSTEM || dohUrl.isNullOrBlank()) {
            return Dns.SYSTEM.lookup(hostname)
        }

        // Never recurse on the DoH server's own hostname or plain IP literals
        if (isIpLiteral(hostname) || dohUrl.contains(hostname, ignoreCase = true)) {
            return Dns.SYSTEM.lookup(hostname)
        }

        val cacheKey = "${provider.id}:$hostname"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.let { hit ->
            if (hit.expiresAtMillis > now && hit.addresses.isNotEmpty()) {
                return hit.addresses
            }
        }

        val (v4Addresses, v4TtlMs) = queryDohRecord(dohUrl, hostname, "A", 1)
        val (v6Addresses, v6TtlMs) = queryDohRecord(dohUrl, hostname, "AAAA", 28)
        val combined = (v4Addresses + v6Addresses).distinctBy { it.hostAddress }

        if (combined.isNotEmpty()) {
            val ttlMs = minOf(v4TtlMs, v6TtlMs).coerceIn(MIN_CACHE_TTL_MS, MAX_CACHE_TTL_MS)
            cache[cacheKey] = CacheEntry(combined, now + ttlMs)
            return combined
        }

        if (strictDohSelector()) {
            throw UnknownHostException("Strict DoH failed to resolve $hostname via ${provider.label}")
        }

        return Dns.SYSTEM.lookup(hostname)
    }

    private fun queryDohRecord(
        baseUrl: String,
        hostname: String,
        recordType: String,
        expectedTypeCode: Int
    ): Pair<List<InetAddress>, Long> {
        return runCatching {
            val encoded = URLEncoder.encode(hostname, StandardCharsets.UTF_8.name())
            val req = Request.Builder()
                .url("$baseUrl?name=$encoded&type=$recordType")
                .header("Accept", "application/dns-json")
                .get()
                .build()

            bootstrapClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList<InetAddress>() to DEFAULT_CACHE_TTL_MS
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                val answers = json.optJSONArray("Answer")
                    ?: return emptyList<InetAddress>() to DEFAULT_CACHE_TTL_MS
                val out = mutableListOf<InetAddress>()
                var minTtlMs = DEFAULT_CACHE_TTL_MS
                for (i in 0 until answers.length()) {
                    val obj = answers.optJSONObject(i) ?: continue
                    if (obj.optInt("type") == expectedTypeCode) {
                        val ip = obj.optString("data").trim()
                        val ttlSec = obj.optLong("TTL", 0L)
                        if (ttlSec > 0L) {
                            minTtlMs = minOf(minTtlMs, ttlSec * 1000L)
                        }
                        if (ip.isNotEmpty()) {
                            runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { out.add(it) }
                        }
                    }
                }
                out to minTtlMs
            }
        }.getOrDefault(emptyList<InetAddress>() to DEFAULT_CACHE_TTL_MS)
    }

    private fun isIpLiteral(host: String): Boolean {
        return host.all { it.isDigit() || it == '.' } || host.contains(':')
    }

    companion object {
        private const val MIN_CACHE_TTL_MS = 30_000L
        private const val DEFAULT_CACHE_TTL_MS = 60_000L
        private const val MAX_CACHE_TTL_MS = 3_600_000L
    }
}
