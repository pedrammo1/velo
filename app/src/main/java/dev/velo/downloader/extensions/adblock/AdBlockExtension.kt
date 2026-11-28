package dev.velo.downloader.extensions.adblock

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

class AdBlockExtension(
    private val engine: AdBlockEngine = AdBlockEngine()
) {
    private val _blockedSessionCount = MutableStateFlow(0L)
    val blockedSessionCount: StateFlow<Long> = _blockedSessionCount.asStateFlow()

    private val _recentBlockedHosts = MutableStateFlow<List<String>>(emptyList())
    val recentBlockedHosts: StateFlow<List<String>> = _recentBlockedHosts.asStateFlow()

    companion object {
        private val FILTER_LIST_URLS = listOf(
            "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext",
            "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"
        )
        private const val CACHE_FILE = "adblock/hosts.txt"
    }

    val currentRuleCount: Int
        get() = engine.ruleCount

    suspend fun loadCachedLists(context: Context): Int = withContext(Dispatchers.IO) {
        val cache = File(context.filesDir, CACHE_FILE)
        if (cache.exists()) {
            val hosts = runCatching {
                cache.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            }.getOrDefault(emptySet())
            engine.replaceHosts(hosts)
        }
        engine.ruleCount
    }

    suspend fun updateFilterLists(
        context: Context,
        client: OkHttpClient
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val mergedHosts = HashSet<String>(32768)
            for (url in FILTER_LIST_URLS) {
                runCatching {
                    val req = Request.Builder().url(url).get().build()
                    client.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            val text = res.body?.string().orEmpty()
                            mergedHosts.addAll(AdBlockEngine.parseHostsOrAdGuardList(text))
                        }
                    }
                }
            }
            if (mergedHosts.isEmpty()) {
                throw IllegalStateException("Unable to fetch filter lists")
            }
            val cache = File(context.filesDir, CACHE_FILE)
            cache.parentFile?.mkdirs()
            cache.writeText(mergedHosts.joinToString("\n"))
            engine.replaceHosts(mergedHosts)
            engine.ruleCount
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
}
