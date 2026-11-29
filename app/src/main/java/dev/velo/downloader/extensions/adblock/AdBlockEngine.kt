package dev.velo.downloader.extensions.adblock

import java.net.URI
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class ParsedFilterList(
    val blockedHosts: Set<String> = emptySet(),
    val thirdPartyBlockedHosts: Set<String> = emptySet(),
    val domainScopedBlockedHosts: Map<String, Set<String>> = emptyMap(),
    val exceptionHosts: Set<String> = emptySet(),
    val genericCosmeticSelectors: Set<String> = emptySet(),
    val domainCosmeticSelectors: Map<String, Set<String>> = emptyMap()
)

/**
 * Fast AdGuard + Hosts + URL-pattern + Cosmetic CSS ad & tracker blocker.
 */
class AdBlockEngine {
    private val blockedHostsRef = AtomicReference(DEFAULT_BLOCKED_HOSTS)
    private val thirdPartyBlockedHostsRef = AtomicReference(emptySet<String>())
    private val domainScopedBlockedHostsRef = AtomicReference(emptyMap<String, Set<String>>())
    private val exceptionHostsRef = AtomicReference(emptySet<String>())
    private val genericCosmeticRef = AtomicReference<Set<String>>(DEFAULT_GENERIC_COSMETIC_SELECTORS)
    private val domainCosmeticRef = AtomicReference(emptyMap<String, Set<String>>())
    private val whitelistedSitesRef = AtomicReference(emptySet<String>())
    private val blockedCounter = AtomicLong(0L)

    val blockedCount: Long
        get() = blockedCounter.get()

    val ruleCount: Int
        get() = blockedHostsRef.get().size +
            thirdPartyBlockedHostsRef.get().size +
            domainScopedBlockedHostsRef.get().values.sumOf { it.size } +
            URL_PATTERN_TOKENS.size +
            genericCosmeticRef.get().size +
            domainCosmeticRef.get().values.sumOf { it.size }

    fun replaceHosts(hosts: Set<String>) {
        if (hosts.isNotEmpty()) {
            blockedHostsRef.set(DEFAULT_BLOCKED_HOSTS + hosts)
        } else {
            blockedHostsRef.set(DEFAULT_BLOCKED_HOSTS)
        }
    }

    fun applyParsedRules(parsed: ParsedFilterList) {
        blockedHostsRef.set(
            if (parsed.blockedHosts.isNotEmpty()) {
                DEFAULT_BLOCKED_HOSTS + parsed.blockedHosts
            } else {
                DEFAULT_BLOCKED_HOSTS
            }
        )
        thirdPartyBlockedHostsRef.set(parsed.thirdPartyBlockedHosts)
        domainScopedBlockedHostsRef.set(parsed.domainScopedBlockedHosts)
        exceptionHostsRef.set(parsed.exceptionHosts)
        genericCosmeticRef.set(
            (DEFAULT_GENERIC_COSMETIC_SELECTORS + parsed.genericCosmeticSelectors)
                .take(MAX_GENERIC_COSMETIC_SELECTORS)
                .toSet()
        )
        domainCosmeticRef.set(parsed.domainCosmeticSelectors)
    }

    fun setWhitelistedSites(hosts: Set<String>) {
        whitelistedSitesRef.set(hosts.map { normalizeHost(it) }.filter { it.isNotEmpty() }.toSet())
    }

    fun isSiteWhitelisted(host: String?): Boolean {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return false
        return matchesHostOrParent(normalized, whitelistedSitesRef.get())
    }

    fun shouldBlock(url: String, pageHost: String? = null): Boolean {
        val lowerUrl = url.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false

        val normalizedPageHost = normalizeHost(pageHost)
        if (normalizedPageHost.isNotEmpty() && matchesHostOrParent(normalizedPageHost, whitelistedSitesRef.get())) {
            return false
        }

        val requestHost = extractHost(lowerUrl) ?: return false
        if (matchesHostOrParent(requestHost, exceptionHostsRef.get())) {
            return false
        }

        if (matchesHostOrParent(requestHost, blockedHostsRef.get())) {
            blockedCounter.incrementAndGet()
            return true
        }

        val pageRoot = registrableDomain(normalizedPageHost)
        val reqRoot = registrableDomain(normalizeHost(requestHost))
        val isThirdParty = pageRoot.isNotEmpty() && reqRoot != pageRoot

        if (isThirdParty && matchesHostOrParent(requestHost, thirdPartyBlockedHostsRef.get())) {
            blockedCounter.incrementAndGet()
            return true
        }

        if (normalizedPageHost.isNotEmpty()) {
            val scopedMap = domainScopedBlockedHostsRef.get()
            if (scopedMap.isNotEmpty()) {
                var cursor = normalizedPageHost
                while (cursor.isNotEmpty()) {
                    val scopedTargets = scopedMap[cursor]
                    if (scopedTargets != null && matchesHostOrParent(requestHost, scopedTargets)) {
                        blockedCounter.incrementAndGet()
                        return true
                    }
                    val dot = cursor.indexOf('.')
                    if (dot <= 0 || dot >= cursor.length - 1) break
                    cursor = cursor.substring(dot + 1)
                }
            }
        }

        if (isThirdParty && URL_PATTERN_TOKENS.any { lowerUrl.contains(it) }) {
            blockedCounter.incrementAndGet()
            return true
        }

        return false
    }

    fun buildCosmeticInjectionScript(pageHost: String?): String? {
        val normalizedPageHost = normalizeHost(pageHost)
        if (normalizedPageHost.isNotEmpty() && matchesHostOrParent(normalizedPageHost, whitelistedSitesRef.get())) {
            return null
        }

        val selectors = LinkedHashSet<String>(genericCosmeticRef.get())
        if (normalizedPageHost.isNotEmpty()) {
            val domainMap = domainCosmeticRef.get()
            var cursor = normalizedPageHost
            while (cursor.isNotEmpty()) {
                domainMap[cursor]?.let { selectors.addAll(it) }
                val dot = cursor.indexOf('.')
                if (dot <= 0 || dot >= cursor.length - 1) break
                cursor = cursor.substring(dot + 1)
            }
        }

        if (selectors.isEmpty()) return null
        val encodedArray = selectors.joinToString(",") { sel ->
            val escaped = sel
                .replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\n", "")
                .replace("\r", "")
            "'$escaped'"
        }

        return """
            (function(){
              try{
                var id='velo-adguard-cosmetic';
                var el=document.getElementById(id);
                if(!el){
                  el=document.createElement('style');
                  el.id=id;
                  (document.head||document.documentElement).appendChild(el);
                }
                var sheet=el.sheet;
                if(!sheet) return;
                if(el.getAttribute('data-velo-applied')==='1') return;
                var selectors=[$encodedArray];
                for(var i=0;i<selectors.length;i++){
                  try{
                    sheet.insertRule(selectors[i]+'{display:none!important;height:0!important;min-height:0!important;overflow:hidden!important;}',sheet.cssRules.length);
                  }catch(_){}
                }
                el.setAttribute('data-velo-applied','1');
              }catch(e){}
            })();
        """.trimIndent()
    }

    private fun matchesHostOrParent(host: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        var current = normalizeHost(host)
        while (current.isNotEmpty()) {
            if (current in set) return true
            val dot = current.indexOf('.')
            if (dot <= 0 || dot >= current.length - 1) break
            current = current.substring(dot + 1)
        }
        return false
    }

    companion object {
        private const val MAX_GENERIC_COSMETIC_SELECTORS = 600
        private const val MAX_DOMAIN_COSMETIC_DOMAINS = 2000

        private val TWO_LABEL_SUFFIXES = setOf(
            "co.uk", "org.uk", "ac.uk", "gov.uk",
            "com.au", "net.au", "org.au",
            "co.jp", "ne.jp", "or.jp",
            "co.ir", "ac.ir", "org.ir", "net.ir", "gov.ir",
            "com.br", "com.tr", "co.in", "com.cn"
        )

        fun normalizeHost(host: String?): String =
            host?.trim()?.lowercase(Locale.US)?.removePrefix("www.").orEmpty()

        fun registrableDomain(normalizedHost: String): String {
            if (normalizedHost.isEmpty()) return ""
            val parts = normalizedHost.split('.').filter { it.isNotEmpty() }
            if (parts.size <= 2) return normalizedHost
            val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
            return if (lastTwo in TWO_LABEL_SUFFIXES && parts.size >= 3) {
                "${parts[parts.size - 3]}.$lastTwo"
            } else {
                lastTwo
            }
        }

        fun extractHost(url: String): String? =
            runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull()

        fun parseHostsOrAdGuardList(rawText: String): Set<String> =
            parseFilterList(rawText).blockedHosts

        fun parseFilterList(rawText: String): ParsedFilterList =
            parseFilterList(rawText.lineSequence())

        fun parseFilterList(lines: Sequence<String>): ParsedFilterList {
            val blocked = HashSet<String>(16384)
            val thirdPartyBlocked = HashSet<String>(4096)
            val domainScopedBlocked = HashMap<String, MutableSet<String>>()
            val exceptions = HashSet<String>(512)
            val genericCosmetic = LinkedHashSet<String>()
            val domainCosmetic = HashMap<String, MutableSet<String>>()

            lines.forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) {
                    return@forEach
                }
                if (line.startsWith("#") &&
                    !line.startsWith("##") &&
                    !line.startsWith("#@#") &&
                    !line.startsWith("#?#") &&
                    !line.startsWith("#%#")
                ) {
                    return@forEach
                }

                // Exception rule: @@||allowed.example^
                if (line.startsWith("@@||") && line.contains("^")) {
                    val domain = line.substring(4).substringBefore("^").substringBefore("$")
                    if (isValidDomain(domain)) {
                        exceptions.add(normalizeHost(domain))
                    }
                    return@forEach
                }

                // Ignore extended / scriptlet / negation cosmetic syntax (#?#, #@#, #%#, ##+js)
                if (line.contains("#?#") || line.contains("#@#") || line.contains("#%#") || line.contains("##+js")) {
                    return@forEach
                }

                // Element hiding cosmetic rule: ##selector or domain.com,other.com##selector
                val cosmeticIdx = line.indexOf("##")
                if (cosmeticIdx >= 0) {
                    val selector = line.substring(cosmeticIdx + 2).trim()
                    if (!isSupportedCssSelector(selector)) return@forEach
                    if (cosmeticIdx == 0) {
                        if (genericCosmetic.size < MAX_GENERIC_COSMETIC_SELECTORS) {
                            genericCosmetic.add(selector)
                        }
                    } else {
                        val domainsPart = line.substring(0, cosmeticIdx)
                        if (domainsPart.contains('~')) return@forEach
                        domainsPart.split(',').forEach { rawDomain ->
                            val cleanDomain = normalizeHost(rawDomain)
                            if (isValidDomain(cleanDomain) &&
                                (domainCosmetic.containsKey(cleanDomain) || domainCosmetic.size < MAX_DOMAIN_COSMETIC_DOMAINS)
                            ) {
                                domainCosmetic.getOrPut(cleanDomain) { LinkedHashSet() }.add(selector)
                            }
                        }
                    }
                    return@forEach
                }

                // AdGuard / Adblock network domain syntax: ||example.com^ or ||example.com^$third-party,domain=...
                if (line.startsWith("||") && line.contains("^")) {
                    val body = line.substring(2)
                    val patternPart = body.substringBefore("$")
                    // Ignore path-specific rules rather than blocking entire origin
                    val afterCaret = patternPart.substringAfter("^", "")
                    if (afterCaret.contains('/') && afterCaret.length > 1) {
                        return@forEach
                    }
                    val domain = patternPart.substringBefore("^")
                    if (!isValidDomain(domain)) return@forEach
                    val normalizedTarget = normalizeHost(domain)

                    val modifiersRaw = if (body.contains("$")) body.substringAfter("$") else ""
                    if (modifiersRaw.isEmpty()) {
                        blocked.add(normalizedTarget)
                        return@forEach
                    }

                    var hasThirdParty = false
                    var unsupported = false
                    val scopedPages = mutableListOf<String>()

                    modifiersRaw.split(',').forEach { mod ->
                        val lowerMod = mod.trim().lowercase(Locale.US)
                        when {
                            lowerMod.isEmpty() || lowerMod == "important" || lowerMod == "all" -> Unit
                            lowerMod == "third-party" || lowerMod == "3p" -> hasThirdParty = true
                            lowerMod.startsWith("domain=") -> {
                                val list = lowerMod.removePrefix("domain=")
                                if (list.contains('~')) {
                                    unsupported = true
                                } else {
                                    list.split('|').forEach { d ->
                                        val norm = normalizeHost(d)
                                        if (isValidDomain(norm)) scopedPages.add(norm)
                                    }
                                }
                            }
                            lowerMod.startsWith("~") ||
                                lowerMod.startsWith("csp=") ||
                                lowerMod.startsWith("redirect") ||
                                lowerMod.startsWith("removeparam") ||
                                lowerMod.startsWith("rewrite") ||
                                lowerMod == "badfilter" ||
                                lowerMod == "popup" -> {
                                unsupported = true
                            }
                            else -> {
                                // Resource-type modifier like $script/$image/$xhr: keep safe scoping if paired with domain/3p, else skip
                                if (scopedPages.isEmpty() && !hasThirdParty) {
                                    unsupported = true
                                }
                            }
                        }
                    }

                    if (unsupported) return@forEach

                    if (scopedPages.isNotEmpty()) {
                        scopedPages.forEach { pageHost ->
                            if (domainScopedBlocked.containsKey(pageHost) || domainScopedBlocked.size < MAX_DOMAIN_COSMETIC_DOMAINS) {
                                domainScopedBlocked.getOrPut(pageHost) { HashSet() }.add(normalizedTarget)
                            }
                        }
                    } else if (hasThirdParty) {
                        thirdPartyBlocked.add(normalizedTarget)
                    } else {
                        blocked.add(normalizedTarget)
                    }
                    return@forEach
                }

                // Standard hosts file: 0.0.0.0 ad.example.com or 127.0.0.1 ad.example.com
                if (line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ")) {
                    val domain = line.substringAfter(' ').trim().substringBefore('#').trim()
                    if (isValidDomain(domain) && domain != "localhost") {
                        blocked.add(normalizeHost(domain))
                    }
                    return@forEach
                }
            }

            return ParsedFilterList(
                blockedHosts = blocked,
                thirdPartyBlockedHosts = thirdPartyBlocked,
                domainScopedBlockedHosts = domainScopedBlocked,
                exceptionHosts = exceptions,
                genericCosmeticSelectors = genericCosmetic,
                domainCosmeticSelectors = domainCosmetic
            )
        }

        private fun isSupportedCssSelector(selector: String): Boolean {
            if (selector.length !in 2..160) return false
            if (selector.contains(":has(") ||
                selector.contains(":-abp-") ||
                selector.contains(":contains(") ||
                selector.contains(":matches-") ||
                selector.contains(":xpath(") ||
                selector.contains(":upward(") ||
                selector.contains('{') ||
                selector.contains('}')
            ) {
                return false
            }
            return true
        }

        private fun isValidDomain(candidate: String): Boolean {
            if (candidate.length !in 4..120) return false
            if (!candidate.contains('.')) return false
            if (candidate.contains('/') || candidate.contains('*') || candidate.contains(' ') || candidate.contains(':')) {
                return false
            }
            return true
        }

        private val DEFAULT_GENERIC_COSMETIC_SELECTORS = linkedSetOf(
            ".adsbygoogle",
            "ins.adsbygoogle",
            "[id^=\"google_ads_\"]",
            "[id^=\"div-gpt-ad\"]",
            "[data-ad-slot]",
            ".ad-banner",
            ".ad-container",
            ".adsbox",
            ".taboola-widget",
            ".OUTBRAIN",
            ".trc_rbox_outer",
            ".yektanet-widget",
            "[id^=\"yn-\"]"
        )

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
