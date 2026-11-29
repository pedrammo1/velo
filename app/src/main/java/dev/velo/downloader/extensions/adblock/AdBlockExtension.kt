package dev.velo.downloader.extensions.adblock

import android.content.Context
import dev.velo.downloader.data.prefs.DEFAULT_ADBLOCK_LIST_IDS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

data class AdBlockFilterSource(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
    val defaultEnabled: Boolean
)

class AdBlockExtension(
    private val engine: AdBlockEngine = AdBlockEngine()
) {
    private val _blockedSessionCount = MutableStateFlow(0L)
    val blockedSessionCount: StateFlow<Long> = _blockedSessionCount.asStateFlow()

    private val _recentBlockedHosts = MutableStateFlow<List<String>>(emptyList())
    val recentBlockedHosts: StateFlow<List<String>> = _recentBlockedHosts.asStateFlow()

    companion object {
        val FILTER_SOURCES: List<AdBlockFilterSource> = listOf(
            AdBlockFilterSource(
                id = "adguard_dns",
                name = "AdGuard DNS",
                description = "AdGuard core domain & tracker list",
                url = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt",
                defaultEnabled = true
            ),
            AdBlockFilterSource(
                id = "adguard_mobile",
                name = "AdGuard Mobile",
                description = "Mobile web ads & cosmetic hiding",
                url = "https://filters.adtidy.org/extension/ublock/filters/11_optimized.txt",
                defaultEnabled = true
            ),
            AdBlockFilterSource(
                id = "adguard_tracking",
                name = "AdGuard Privacy",
                description = "Analytics, telemetry & trackers",
                url = "https://filters.adtidy.org/extension/ublock/filters/3_optimized.txt",
                defaultEnabled = true
            ),
            AdBlockFilterSource(
                id = "adguard_annoyances",
                name = "AdGuard Annoyances",
                description = "Cookie pop-ups & floating overlays",
                url = "https://filters.adtidy.org/extension/ublock/filters/14_optimized.txt",
                defaultEnabled = false
            ),
            AdBlockFilterSource(
                id = "peter_lowe",
                name = "Peter Lowe's List",
                description = "Classic curated ad & tracking servers",
                url = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext",
                defaultEnabled = true
            )
        )

        private const val CACHE_DIR = "adblock"
    }

    val currentRuleCount: Int
        get() = engine.ruleCount

    fun setWhitelistedSites(hosts: Set<String>) {
        engine.setWhitelistedSites(hosts)
    }

    fun isSiteWhitelisted(host: String?): Boolean = engine.isSiteWhitelisted(host)

    fun hasCachedLists(context: Context, enabledIds: Set<String> = DEFAULT_ADBLOCK_LIST_IDS): Boolean {
        val dir = File(context.filesDir, CACHE_DIR)
        return FILTER_SOURCES.any { it.id in enabledIds && File(dir, "${it.id}.txt").exists() }
    }

    suspend fun loadCachedLists(
        context: Context,
        enabledIds: Set<String> = DEFAULT_ADBLOCK_LIST_IDS
    ): Int = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, CACHE_DIR)
        val mergedBlocked = HashSet<String>(32768)
        val mergedThirdPartyBlocked = HashSet<String>(8192)
        val mergedDomainScopedBlocked = HashMap<String, MutableSet<String>>()
        val mergedExceptions = HashSet<String>(512)
        val mergedGenericCss = LinkedHashSet<String>()
        val mergedDomainCss = HashMap<String, MutableSet<String>>()

        FILTER_SOURCES.filter { it.id in enabledIds }.forEach { source ->
            val file = File(dir, "${source.id}.txt")
            if (file.exists()) {
                runCatching {
                    val parsed = file.useLines { lines -> AdBlockEngine.parseFilterList(lines) }
                    mergedBlocked.addAll(parsed.blockedHosts)
                    mergedThirdPartyBlocked.addAll(parsed.thirdPartyBlockedHosts)
                    parsed.domainScopedBlockedHosts.forEach { (pageHost, targets) ->
                        mergedDomainScopedBlocked.getOrPut(pageHost) { HashSet() }.addAll(targets)
                    }
                    mergedExceptions.addAll(parsed.exceptionHosts)
                    mergedGenericCss.addAll(parsed.genericCosmeticSelectors)
                    parsed.domainCosmeticSelectors.forEach { (domain, rules) ->
                        mergedDomainCss.getOrPut(domain) { LinkedHashSet() }.addAll(rules)
                    }
                }
            }
        }

        engine.applyParsedRules(
            ParsedFilterList(
                blockedHosts = mergedBlocked,
                thirdPartyBlockedHosts = mergedThirdPartyBlocked,
                domainScopedBlockedHosts = mergedDomainScopedBlocked,
                exceptionHosts = mergedExceptions,
                genericCosmeticSelectors = mergedGenericCss,
                domainCosmeticSelectors = mergedDomainCss
            )
        )
        engine.ruleCount
    }

    suspend fun updateFilterLists(
        context: Context,
        client: OkHttpClient,
        enabledIds: Set<String> = DEFAULT_ADBLOCK_LIST_IDS
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val activeSources = FILTER_SOURCES.filter { it.id in enabledIds }
                .ifEmpty { FILTER_SOURCES.filter { it.defaultEnabled } }
            val dir = File(context.filesDir, CACHE_DIR).apply { mkdirs() }

            val downloadedCount = coroutineScope {
                activeSources.map { source ->
                    async {
                        runCatching {
                            val req = Request.Builder().url(source.url).get().build()
                            client.newCall(req).execute().use { res ->
                                if (!res.isSuccessful) return@use false
                                val text = res.body?.string().orEmpty()
                                if (text.isBlank()) return@use false
                                File(dir, "${source.id}.txt").writeText(text)
                                true
                            }
                        }.getOrDefault(false)
                    }
                }.awaitAll().count { it }
            }

            if (downloadedCount == 0 && !hasCachedLists(context, enabledIds)) {
                throw IllegalStateException("Unable to reach AdGuard filter servers")
            }

            loadCachedLists(context, enabledIds)
        }
    }

    fun shouldBlock(url: String, pageHost: String?, enabled: Boolean): Boolean {
        if (!enabled) return false
        val blocked = engine.shouldBlock(url, pageHost)
        if (blocked) {
            _blockedSessionCount.value = engine.blockedCount
            val host = AdBlockEngine.extractHost(url)
            if (!host.isNullOrBlank()) {
                val current = _recentBlockedHosts.value
                if (current.firstOrNull() != host) {
                    _recentBlockedHosts.value = (listOf(host) + current.filterNot { it == host }).take(30)
                }
            }
        }
        return blocked
    }

    fun buildCosmeticScript(pageHost: String?, enabled: Boolean): String? {
        if (!enabled) return null
        return engine.buildCosmeticInjectionScript(pageHost)
    }
}
