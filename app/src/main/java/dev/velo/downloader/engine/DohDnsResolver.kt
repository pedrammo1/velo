package dev.velo.downloader.engine

import dev.velo.downloader.data.prefs.DnsProvider
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.ProxySelector
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Standards-compliant RFC 8484 DNS-over-HTTPS (DoH) resolver using OkHttp's DnsOverHttps
 * with hardcoded bootstrap IP addresses, IPv4+IPv6 resolution, proxy support,
 * and optional Strict No-Fallback enforcement.
 */
class DohDnsResolver(
    private val providerSelector: () -> DnsProvider,
    private val strictDohSelector: () -> Boolean = { false },
    private val proxySelector: ProxySelector? = null
) : Dns {

    private val resolvers = ConcurrentHashMap<DnsProvider, DnsOverHttps>()

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .apply {
                if (proxySelector != null) {
                    proxySelector(proxySelector)
                }
            }
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val provider = providerSelector()
        val dohUrlStr = provider.dohUrl
        val dohHttpUrl = dohUrlStr?.toHttpUrlOrNull()
        if (provider == DnsProvider.SYSTEM || dohHttpUrl == null) {
            return Dns.SYSTEM.lookup(hostname)
        }

        // Never recurse on the DoH endpoint's own hostname or raw IP literals
        if (isIpLiteral(hostname) || dohHttpUrl.host.equals(hostname, ignoreCase = true)) {
            return Dns.SYSTEM.lookup(hostname)
        }

        val resolver = resolvers.getOrPut(provider) {
            val bootstrapHosts = bootstrapIpsFor(provider).map { InetAddress.getByName(it) }
            DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url(dohHttpUrl)
                .bootstrapDnsHosts(bootstrapHosts)
                .includeIPv6(true)
                .build()
        }

        val resolved = runCatching { resolver.lookup(hostname) }.getOrNull().orEmpty()
        if (resolved.isNotEmpty()) {
            return resolved
        }

        if (strictDohSelector()) {
            throw UnknownHostException("Strict DoH failed to resolve $hostname via ${provider.label}")
        }

        return Dns.SYSTEM.lookup(hostname)
    }

    private fun bootstrapIpsFor(provider: DnsProvider): List<String> = when (provider) {
        DnsProvider.CLOUDFLARE -> listOf("1.1.1.1", "1.0.0.1")
        DnsProvider.ADGUARD -> listOf("94.140.14.14", "94.140.15.15")
        DnsProvider.GOOGLE -> listOf("8.8.8.8", "8.8.4.4")
        DnsProvider.QUAD9 -> listOf("9.9.9.9", "149.112.112.112")
        DnsProvider.SYSTEM -> emptyList()
    }

    private fun isIpLiteral(host: String): Boolean {
        return host.all { it.isDigit() || it == '.' } || host.contains(':')
    }
}
