package dev.velo.downloader.ui.browser

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.velo.downloader.VeloApp
import dev.velo.downloader.extensions.ExtensionIds
import dev.velo.downloader.extensions.sniffer.SniffedMedia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class BrowserUiState(
    val currentUrl: String = "",
    val pageTitle: String = "Start Page",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val snifferEnabled: Boolean = true,
    val blockedCount: Long = 0L,
    val sniffedMedia: List<SniffedMedia> = emptyList()
)

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VeloApp
    private val extensions = app.extensions

    private val currentUrl = MutableStateFlow("")
    private val pageTitle = MutableStateFlow("Start Page")
    private val isLoading = MutableStateFlow(false)
    private val progress = MutableStateFlow(0)
    private val navState = MutableStateFlow(false to false)

    val uiState: StateFlow<BrowserUiState> = combine(
        combine(currentUrl, pageTitle, isLoading, progress) { url, title, loading, prog ->
            BrowserMeta(url, title, loading, prog)
        },
        combine(
            navState,
            extensions.extensionsFlow,
            extensions.adBlock.blockedSessionCount,
            extensions.mediaSniffer.captured
        ) { nav, extList, blocked, sniffed ->
            BrowserExtMeta(nav, extList, blocked, sniffed)
        }
    ) { meta, ext ->
        val adBlockOn = ext.extList.firstOrNull { it.descriptor.id == ExtensionIds.ADBLOCK }
            ?.entity?.enabled ?: true
        val snifferOn = ext.extList.firstOrNull { it.descriptor.id == ExtensionIds.MEDIA_SNIFFER }
            ?.entity?.enabled ?: true

        BrowserUiState(
            currentUrl = meta.url,
            pageTitle = meta.title,
            isLoading = meta.loading,
            progress = meta.progress,
            canGoBack = ext.nav.first,
            canGoForward = ext.nav.second,
            adBlockEnabled = adBlockOn,
            snifferEnabled = snifferOn,
            blockedCount = ext.blocked,
            sniffedMedia = ext.sniffed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BrowserUiState()
    )

    private data class BrowserMeta(
        val url: String,
        val title: String,
        val loading: Boolean,
        val progress: Int
    )

    private data class BrowserExtMeta(
        val nav: Pair<Boolean, Boolean>,
        val extList: List<dev.velo.downloader.extensions.ExtensionUiState>,
        val blocked: Long,
        val sniffed: List<SniffedMedia>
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
                "https://www.google.com/search?q=$q"
            }
        }
    }

    fun onPageStarted(url: String) {
        currentUrl.value = url
        isLoading.value = true
    }

    fun onPageFinished(url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) {
        currentUrl.value = url
        if (!title.isNullOrBlank()) pageTitle.value = title
        isLoading.value = false
        navState.value = canGoBack to canGoForward
    }

    fun onProgressChanged(newProgress: Int) {
        progress.value = newProgress
        isLoading.value = newProgress in 1..99
    }

    fun onTitleChanged(title: String?) {
        if (!title.isNullOrBlank()) pageTitle.value = title
    }

    fun shouldBlockRequest(requestUrl: String, pageUrl: String?): Boolean {
        val pageHost = pageUrl?.let { dev.velo.downloader.extensions.adblock.AdBlockEngine.extractHost(it) }
        return extensions.adBlock.shouldBlock(
            url = requestUrl,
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

    fun getCookiesForUrl(url: String): String {
        return runCatching { CookieManager.getInstance().getCookie(url).orEmpty() }.getOrDefault("")
    }

    fun clearSniffed() {
        extensions.mediaSniffer.clear()
    }
}
