package dev.velo.downloader.extensions.adblock

import java.net.URI
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Fast host + URL-pattern ad and tracker blocker.
 * Ships with curated built-in rules and supports merging online filter lists.
 */
class AdBlockEngine {
    private val blockedHostsRef = AtomicReference(DEFAULT_BLOCKED_HOSTS)
    private val blockedCounter = AtomicLong(0L)

    val blockedCount: Long
        get() = blockedCounter.get()

    val ruleCount: Int
        get() = blockedHostsRef.get().size + URL_PATTERN_TOKENS.size

    fun replaceHosts(hosts: Set<String>) {
        if (hosts.isNotEmpty()) {
            blockedHostsRef.set(DEFAULT_BLOCKED_HOSTS + hosts)
        }
    }

    fun shouldBlock(url: String, pageHost: String? = null): Boolean {
        val lowerUrl = url.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false

        val requestHost = extractHost(lowerUrl) ?: return false
        val normalizedPageHost = pageHost?.lowercase(Locale.US)?.removePrefix("www.")

        // Never block exact first-party main host unless it's explicitly a known ad host
        val hosts = blockedHostsRef.get()
        if (isHostBlocked(requestHost, hosts)) {
            blockedCounter.incrementAndGet()
            return true
        }

        val isThirdParty = normalizedPageHost != null &&
            requestHost != normalizedPageHost &&
            !requestHost.endsWith(".$normalizedPageHost")

        if (isThirdParty && URL_PATTERN_TOKENS.any { lowerUrl.contains(it) }) {
            blockedCounter.incrementAndGet()
            return true
        }

        return false
    }

    private fun isHostBlocked(host: String, blockSet: Set<String>): Boolean {
        var current = host.removePrefix("www.")
        while (true) {
            if (current in blockSet) return true
            val dot = current.indexOf('.')
            if (dot <= 0 || dot >= current.length - 1) break
            current = current.substring(dot + 1)
        }
        return false
    }

    companion object {
        fun extractHost(url: String): String? =
            runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull()

        fun parseHostsOrAdGuardList(rawText: String): Set<String> {
            val result = HashSet<String>(16384)
            rawText.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) return@forEach

                // AdGuard / Adblock domain syntax: ||example.com^
                if (line.startsWith("||") && line.contains("^")) {
                    val domain = line.substring(2).substringBefore("^").substringBefore("$")
                    if (isValidDomain(domain)) {
                        result.add(domain.lowercase(Locale.US))
                    }
                    return@forEach
                }

                // Standard hosts file: 0.0.0.0 ad.example.com or 127.0.0.1 ad.example.com
                if (line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ")) {
                    val domain = line.substringAfter(' ').trim().substringBefore('#').trim()
                    if (isValidDomain(domain) && domain != "localhost") {
                        result.add(domain.lowercase(Locale.US))
                    }
                    return@forEach
                }
            }
            return result
        }

        private fun isValidDomain(candidate: String): Boolean {
            if (candidate.length !in 4..120) return false
            if (!candidate.contains('.')) return false
            if (candidate.contains('/') || candidate.contains('*') || candidate.contains(' ')) return false
            return true
        }

        private val URL_PATTERN_TOKENS = listOf(
            "/pagead/",
            "/ads/js",
            "/adserver",
            "/adservice",
            "/doubleclick",
            "/popunder",
            "/popads",
            "googlesyndication",
            "googleadservices",
            "adnxs.com",
            "taboola.com",
            "outbrain.com",
            "/gtag/js?id=g-",
            "/analytics.js"
        )

        val DEFAULT_BLOCKED_HOSTS: Set<String> = setOf(
            "doubleclick.net",
            "ad.doubleclick.net",
            "stats.g.doubleclick.net",
            "googleadservices.com",
            "googlesyndication.com",
            "pagead2.googlesyndication.com",
            "tpc.googlesyndication.com",
            "adservice.google.com",
            "google-analytics.com",
            "www.google-analytics.com",
            "googletagmanager.com",
            "ads.youtube.com",
            "ads.yahoo.com",
            "adsystem.com",
            "amazon-adsystem.com",
            "aax.amazon-adsystem.com",
            "adnxs.com",
            "ib.adnxs.com",
            "adsrvr.org",
            "adroll.com",
            "criteo.com",
            "criteo.net",
            "outbrain.com",
            "widgets.outbrain.com",
            "taboola.com",
            "cdn.taboola.com",
            "trc.taboola.com",
            "pubmatic.com",
            "ads.pubmatic.com",
            "rubiconproject.com",
            "fastlane.rubiconproject.com",
            "openx.net",
            "casalemedia.com",
            "sharethrough.com",
            "smartadserver.com",
            "bidswitch.net",
            "popads.net",
            "popcash.net",
            "propellerads.com",
            "adsterra.com",
            "adcash.com",
            "mgid.com",
            "revcontent.com",
            "zedo.com",
            "quantserve.com",
            "scorecardresearch.com",
            "moatads.com",
            "hotjar.com",
            "mixpanel.com",
            "segment.io",
            "segment.com",
            "amplitude.com",
            "appsflyer.com",
            "branch.io",
            "adjust.com",
            "chartbeat.com",
            "omtrdc.net",
            "demdex.net",
            "krxd.net",
            "bluekai.com",
            "rlcdn.com",
            "tapad.com",
            "mediavine.com",
            "adthrive.com",
            "ezoic.net",
            "yieldmo.com",
            "3lift.com",
            "spotxchange.com",
            "teads.tv",
            "inmobi.com",
            "unityads.unity3d.com",
            "applovin.com",
            "vungle.com",
            "fyber.com",
            "ironbeast.io",
            "sentry-cdn.com",
            "bugsnag.com",
            "yektanet.com",
            "sanjagh.com",
            "tapsell.ir",
            "sabavision.com",
            "anetwork.ir",
            "adnegah.net",
            "clickyab.com",
            "mediaad.org"
        )
    }
}
