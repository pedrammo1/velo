package dev.velo.downloader.ui.browser

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import dev.velo.downloader.VeloApp
import dev.velo.downloader.data.db.BookmarkEntity
import dev.velo.downloader.data.db.HistoryEntity
import dev.velo.downloader.data.prefs.SearchEngine
import dev.velo.downloader.extensions.ExtensionIds
import dev.velo.downloader.extensions.adblock.AdBlockEngine
import dev.velo.downloader.extensions.sniffer.SniffedMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "",
    val title: String = "Start Page",
    val isStartPage: Boolean = true,
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val desktopMode: Boolean = false
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = "",
    val closedTabIds: List<String> = emptyList(),
    val isTabGridOpen: Boolean = false,
    val isFindBarOpen: Boolean = false,
    val findQuery: String = "",
    val adBlockEnabled: Boolean = true,
    val isAdBlockBusy: Boolean = false,
    val snifferEnabled: Boolean = true,
    val ytDlpEnabled: Boolean = false,
    val blockedCount: Long = 0L,
    val adBlockRuleCount: Int = 0,
    val whitelistedHosts: Set<String> = emptySet(),
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val forceDarkPages: Boolean = true,
    val recentBlockedHosts: List<String> = emptyList(),
    val sniffedMedia: List<SniffedMedia> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val history: List<HistoryEntity> = emptyList()
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    val isCurrentBookmarked: Boolean
        get() {
            val u = activeTab.url
            return u.isNotBlank() && bookmarks.any { it.url == u }
        }

    val currentDomain: String
        get() = AdBlockEngine.normalizeHost(AdBlockEngine.extractHost(activeTab.url))

    val isCurrentSiteWhitelisted: Boolean
        get() {
            val domain = currentDomain
            if (domain.isEmpty()) return false
            return domain in whitelistedHosts
        }
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VeloApp
    private val extensions = app.extensions
    private val repository = app.repository
    private val browserDao = app.browserDao

    private val initialTab = BrowserTab()
    private val tabsFlow = MutableStateFlow(listOf(initialTab))
    private val activeTabIdFlow = MutableStateFlow(initialTab.id)
    private val closedTabIdsFlow = MutableStateFlow<List<String>>(emptyList())
    private val tabGridOpenFlow = MutableStateFlow(false)
    private val findBarOpenFlow = MutableStateFlow(false)
    private val findQueryFlow = MutableStateFlow("")

    private var lastRecordedHistoryUrl: String? = null

    init {
        viewModelScope.launch {
            if (browserDao.countBookmarks() == 0) {
                browserDao.insertBookmarksIgnore(
                    listOf(
                        BookmarkEntity(url = "https://www.google.com", title = "Google", colorHex = 0xFF0A84FFL),
                        BookmarkEntity(url = "https://github.com", title = "GitHub", colorHex = 0xFF5E5CE6L),
                        BookmarkEntity(url = "https://m.youtube.com", title = "YouTube", colorHex = 0xFFFF453AL),
                        BookmarkEntity(url = "https://archive.org", title = "Archive", colorHex = 0xFFFF9F0AL),
                        BookmarkEntity(url = "https://sourceforge.net", title = "SourceForge", colorHex = 0xFF30D158L),
                        BookmarkEntity(url = "https://en.m.wikipedia.org", title = "Wikipedia", colorHex = 0xFF64D2FFL)
                    )
                )
            }
        }
    }

    private data class TabSlice(
        val tabs: List<BrowserTab>,
        val activeTabId: String,
        val closedTabIds: List<String>,
        val isTabGridOpen: Boolean,
        val isFindBarOpen: Boolean
    )

    private data class ExtensionSlice(
        val adBlockEnabled: Boolean,
        val isAdBlockBusy: Boolean,
        val adBlockRuleCount: Int,
        val snifferEnabled: Boolean,
        val ytDlpEnabled: Boolean,
        val blockedCount: Long,
        val recentBlockedHosts: List<String>,
        val sniffedMedia: List<SniffedMedia>
    )

    private data class SettingsSlice(
        val searchEngine: SearchEngine,
        val forceDarkPages: Boolean,
        val whitelistedHosts: Set<String>
    )

    val uiState: StateFlow<BrowserUiState> = combine(
        combine(
            tabsFlow,
            activeTabIdFlow,
            closedTabIdsFlow,
            tabGridOpenFlow,
            findBarOpenFlow
        ) { tabs, activeId, closedIds, gridOpen, findOpen ->
            TabSlice(tabs, activeId, closedIds, gridOpen, findOpen)
        },
        combine(
            findQueryFlow,
            repository.settingsFlow
        ) { query, settings ->
            query to SettingsSlice(
                searchEngine = settings.searchEngine,
                forceDarkPages = settings.browserForceDark,
                whitelistedHosts = settings.adBlockWhitelistedHosts
            )
        },
        combine(
            extensions.extensionsFlow,
            extensions.adBlock.blockedSessionCount,
            extensions.adBlock.recentBlockedHosts,
            extensions.mediaSniffer.captured
        ) { extList, blocked, recentHosts, sniffed ->
            val adBlockState = extList.firstOrNull { it.descriptor.id == ExtensionIds.ADBLOCK }
            ExtensionSlice(
                adBlockEnabled = adBlockState?.entity?.enabled ?: true,
                isAdBlockBusy = adBlockState?.isBusy ?: false,
                adBlockRuleCount = adBlockState?.entity?.ruleCount ?: extensions.adBlock.currentRuleCount,
                snifferEnabled = extList.firstOrNull { it.descriptor.id == ExtensionIds.MEDIA_SNIFFER }
                    ?.entity?.enabled ?: true,
                ytDlpEnabled = extList.firstOrNull { it.descriptor.id == ExtensionIds.YT_DLP }
                    ?.entity?.enabled ?: false,
                blockedCount = blocked,
                recentBlockedHosts = recentHosts,
                sniffedMedia = sniffed
            )
        },
        browserDao.observeBookmarks(),
        browserDao.observeHistory()
    ) { tabSlice, (findQuery, settingsSlice), extSlice, bookmarks, history ->
        BrowserUiState(
            tabs = tabSlice.tabs,
            activeTabId = tabSlice.activeTabId,
            closedTabIds = tabSlice.closedTabIds,
            isTabGridOpen = tabSlice.isTabGridOpen,
            isFindBarOpen = tabSlice.isFindBarOpen,
            findQuery = findQuery,
            adBlockEnabled = extSlice.adBlockEnabled,
            isAdBlockBusy = extSlice.isAdBlockBusy,
            adBlockRuleCount = extSlice.adBlockRuleCount,
            whitelistedHosts = settingsSlice.whitelistedHosts,
            searchEngine = settingsSlice.searchEngine,
            forceDarkPages = settingsSlice.forceDarkPages,
            snifferEnabled = extSlice.snifferEnabled,
            ytDlpEnabled = extSlice.ytDlpEnabled,
            blockedCount = extSlice.blockedCount,
            recentBlockedHosts = extSlice.recentBlockedHosts,
            sniffedMedia = extSlice.sniffedMedia,
            bookmarks = bookmarks,
            history = history
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BrowserUiState(tabs = listOf(initialTab), activeTabId = initialTab.id)
    )

    fun resolveInputToUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            !trimmed.contains(' ') && trimmed.contains('.') -> "https://$trimmed"
            else -> {
                val q = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
                uiState.value.searchEngine.searchUrlTemplate.replace("%s", q)
            }
        }
    }

    fun newTab(isPrivate: Boolean = false, initialUrl: String? = null) {
        val cleanUrl = initialUrl?.trim().orEmpty()
        val hasUrl = cleanUrl.isNotEmpty()
        val tab = BrowserTab(
            url = cleanUrl,
            title = when {
                hasUrl -> extractDomainLabel(cleanUrl)
                isPrivate -> "Private Tab"
                else -> "Start Page"
            },
            isStartPage = !hasUrl,
            isPrivate = isPrivate,
            isLoading = hasUrl,
            progress = if (hasUrl) 8 else 0
        )
        tabsFlow.value = tabsFlow.value + tab
        activeTabIdFlow.value = tab.id
        tabGridOpenFlow.value = false
        findBarOpenFlow.value = false
    }

    fun selectTab(tabId: String) {
        if (tabsFlow.value.any { it.id == tabId }) {
            activeTabIdFlow.value = tabId
            tabGridOpenFlow.value = false
            findBarOpenFlow.value = false
        }
    }

    fun closeTab(tabId: String) {
        val current = tabsFlow.value
        val closingTab = current.firstOrNull { it.id == tabId }
        closedTabIdsFlow.value = closedTabIdsFlow.value + tabId
        val remaining = if (current.size <= 1) {
            val fresh = BrowserTab()
            tabsFlow.value = listOf(fresh)
            activeTabIdFlow.value = fresh.id
            tabGridOpenFlow.value = false
            listOf(fresh)
        } else {
            val index = current.indexOfFirst { it.id == tabId }
            val nextRemaining = current.filterNot { it.id == tabId }
            tabsFlow.value = nextRemaining
            if (activeTabIdFlow.value == tabId) {
                val nextIdx = (index - 1).coerceIn(0, nextRemaining.lastIndex)
                activeTabIdFlow.value = nextRemaining[nextIdx].id
            }
            nextRemaining
        }

        if (closingTab?.isPrivate == true && remaining.none { it.isPrivate }) {
            clearPrivateProfileData()
        }
    }

    fun markTabsDisposed(ids: List<String>) {
        if (ids.isNotEmpty()) {
            closedTabIdsFlow.value = closedTabIdsFlow.value.filterNot { it in ids }
        }
    }

    fun setTabGridOpen(open: Boolean) {
        tabGridOpenFlow.value = open
    }

    fun setFindBarOpen(open: Boolean) {
        findBarOpenFlow.value = open
        if (!open) findQueryFlow.value = ""
    }

    fun updateFindQuery(query: String) {
        findQueryFlow.value = query
    }

    fun navigateActiveTab(url: String) {
        updateTab(activeTabIdFlow.value) {
            it.copy(
                url = url,
                isStartPage = false,
                isLoading = true,
                progress = 8
            )
        }
    }

    fun resetCurrentTabToStartPage() {
        val tabId = activeTabIdFlow.value
        updateTab(tabId) {
            it.copy(
                url = "",
                title = if (it.isPrivate) "Private Tab" else "Start Page",
                isStartPage = true,
                isLoading = false,
                progress = 0,
                canGoBack = false,
                canGoForward = false
            )
        }
    }

    fun toggleDesktopMode(): Boolean {
        val tab = uiState.value.activeTab
        val next = !tab.desktopMode
        updateTab(tab.id) { it.copy(desktopMode = next) }
        return next
    }

    fun setSearchEngine(engine: SearchEngine) {
        viewModelScope.launch { repository.setSearchEngine(engine) }
    }

    fun toggleForceDark() {
        val next = !uiState.value.forceDarkPages
        viewModelScope.launch { repository.setBrowserForceDark(next) }
    }

    fun toggleSiteAdBlockWhitelist(url: String) {
        val host = AdBlockEngine.normalizeHost(AdBlockEngine.extractHost(url))
        if (host.isEmpty()) return
        val current = uiState.value.whitelistedHosts.toMutableSet()
        if (host in current) current.remove(host) else current.add(host)
        viewModelScope.launch { repository.setAdBlockWhitelistedHosts(current) }
    }

    fun triggerAdBlockUpdate() {
        viewModelScope.launch { extensions.updateExtensionOnline(ExtensionIds.ADBLOCK) }
    }

    fun onPageStarted(tabId: String, url: String) {
        updateTab(tabId) {
            it.copy(
                url = url,
                isStartPage = false,
                isLoading = true
            )
        }
    }

    fun onPageFinished(
        tabId: String,
        url: String,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: extractDomainLabel(url)
        val tab = tabsFlow.value.firstOrNull { it.id == tabId }
        updateTab(tabId) {
            it.copy(
                url = url,
                title = cleanTitle,
                isStartPage = false,
                isLoading = false,
                progress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
        if (tab != null && !tab.isPrivate && url.startsWith("http") && url != lastRecordedHistoryUrl) {
            lastRecordedHistoryUrl = url
            viewModelScope.launch {
                browserDao.insertHistory(HistoryEntity(url = url, title = cleanTitle))
            }
        }
    }

    fun onProgressChanged(tabId: String, newProgress: Int) {
        updateTab(tabId) {
            it.copy(
                progress = newProgress,
                isLoading = newProgress in 1..99
            )
        }
    }

    fun onTitleChanged(tabId: String, title: String?) {
        val clean = title?.trim()?.takeIf { it.isNotEmpty() } ?: return
        updateTab(tabId) { it.copy(title = clean) }
    }

    fun toggleBookmarkCurrentPage() {
        val tab = uiState.value.activeTab
        if (tab.url.isBlank() || tab.isStartPage) return
        viewModelScope.launch {
            if (uiState.value.isCurrentBookmarked) {
                browserDao.deleteBookmarkByUrl(tab.url)
            } else {
                val colors = listOf(0xFF0A84FFL, 0xFF30D158L, 0xFFFF9F0AL, 0xFFBF5AF2L, 0xFF64D2FFL, 0xFFFF375FL)
                val color = colors[(tab.url.hashCode() and 0x7FFFFFFF) % colors.size]
                browserDao.insertBookmark(
                    BookmarkEntity(
                        url = tab.url,
                        title = tab.title.ifBlank { extractDomainLabel(tab.url) }.take(24),
                        colorHex = color
                    )
                )
            }
        }
    }

    fun addBookmark(title: String, url: String) {
        val resolved = resolveInputToUrl(url)
        if (resolved.isBlank()) return
        viewModelScope.launch {
            val colors = listOf(0xFF0A84FFL, 0xFF30D158L, 0xFFFF9F0AL, 0xFFBF5AF2L, 0xFF64D2FFL)
            val color = colors[(resolved.hashCode() and 0x7FFFFFFF) % colors.size]
            browserDao.insertBookmark(
                BookmarkEntity(
                    url = resolved,
                    title = title.trim().ifBlank { extractDomainLabel(resolved) }.take(24),
                    colorHex = color
                )
            )
        }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch { browserDao.deleteBookmarkById(id) }
    }

    fun clearHistory() {
        lastRecordedHistoryUrl = null
        viewModelScope.launch { browserDao.clearHistory() }
    }

    fun toggleAdBlock() {
        viewModelScope.launch {
            extensions.toggleExtension(ExtensionIds.ADBLOCK, !uiState.value.adBlockEnabled)
        }
    }

    fun shouldBlockRequest(requestUrl: String, pageUrl: String?): Boolean {
        val pageHost = pageUrl?.let { AdBlockEngine.extractHost(it) }
        return extensions.adBlock.shouldBlock(
            url = requestUrl,
            pageHost = pageHost,
            enabled = uiState.value.adBlockEnabled
        )
    }

    fun getCosmeticScriptForUrl(pageUrl: String?): String? {
        val pageHost = pageUrl?.let { AdBlockEngine.extractHost(it) }
        return extensions.adBlock.buildCosmeticScript(
            pageHost = pageHost,
            enabled = uiState.value.adBlockEnabled
        )
    }

    fun inspectSniffedRequest(requestUrl: String, referer: String?, userAgent: String?) {
        extensions.mediaSniffer.inspectRequest(
            url = requestUrl,
            referer = referer,
            userAgent = userAgent,
            enabled = uiState.value.snifferEnabled
        )
    }

    fun getCookiesForUrl(url: String, isPrivate: Boolean = false): String {
        return runCatching {
            val cm = if (isPrivate && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getProfile(PRIVATE_WEBVIEW_PROFILE)?.cookieManager
            } else {
                CookieManager.getInstance()
            }
            cm?.getCookie(url).orEmpty()
        }.getOrDefault("")
    }

    fun clearPrivateProfileData() {
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val store = ProfileStore.getInstance()
                store.getProfile(PRIVATE_WEBVIEW_PROFILE)?.cookieManager?.removeAllCookies(null)
                store.deleteProfile(PRIVATE_WEBVIEW_PROFILE)
            }
        }
    }

    fun clearSniffed() {
        extensions.mediaSniffer.clear()
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        tabsFlow.value = tabsFlow.value.map { tab ->
            if (tab.id == tabId) transform(tab) else tab
        }
    }

    companion object {
        fun extractDomainLabel(url: String): String {
            if (url.isBlank()) return "Start Page"
            val host = runCatching { URI(url).host }.getOrNull().orEmpty()
            return host.removePrefix("www.").removePrefix("m.").ifBlank { url }
        }
    }
}
