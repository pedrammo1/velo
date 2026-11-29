package dev.velo.downloader.engine

import dev.velo.downloader.data.prefs.DnsProvider
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * DNS-over-HTTPS (DoH) resolver inspired by MDM.
 * Uses an isolated bootstrap OkHttpClient with system DNS to avoid lookup recursion,
 * and falls back seamlessly to Dns.SYSTEM when configured or on network error.
 */
class DohDnsResolver(
    private val providerSelector: () -> DnsProvider
) : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMillis: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    // Isolated client using system DNS strictly for DoH endpoint resolution
    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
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

        val resolved = queryDoh(dohUrl, hostname)
        if (resolved.isNotEmpty()) {
            cache[cacheKey] = CacheEntry(resolved, now + CACHE_TTL_MS)
            return resolved
        }

        return Dns.SYSTEM.lookup(hostname)
    }

    private fun queryDoh(baseUrl: String, hostname: String): List<InetAddress> {
        return runCatching {
            val encoded = URLEncoder.encode(hostname, StandardCharsets.UTF_8.name())
            val req = Request.Builder()
                .url("$baseUrl?name=$encoded&type=A")
                .header("Accept", "application/dns-json")
                .get()
                .build()

            bootstrapClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val raw = res.body?.string().orEmpty()
                val json = JSONObject(raw)
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                val out = mutableListOf<InetAddress>()
                for (i in 0 until answers.length()) {
                    val obj = answers.optJSONObject(i) ?: continue
                    if (obj.optInt("type") == 1) { // DNS A record
                        val ip = obj.optString("data").trim()
                        if (ip.isNotEmpty()) {
                            runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { out.add(it) }
                        }
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private fun isIpLiteral(host: String): Boolean {
        return host.all { it.isDigit() || it == '.' } || host.contains(':')
    }

    companion object {
        private const val CACHE_TTL_MS = 60_000L
    }
}
