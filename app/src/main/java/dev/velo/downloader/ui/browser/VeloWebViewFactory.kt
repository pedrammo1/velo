package dev.velo.downloader.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.velo.downloader.engine.FileCategoryResolver
import java.io.ByteArrayInputStream
import java.util.Locale

const val PRIVATE_WEBVIEW_PROFILE = "velo_private"
const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

private val BLOCKED_EXTERNAL_SCHEMES = setOf("file", "content", "javascript", "data", "blob")
private val ALLOWED_EXTERNAL_SCHEMES = setOf("mailto", "tel", "sms", "geo", "market", "tg", "whatsapp")

data class BrowserContextMenuTarget(
    val linkUrl: String? = null,
    val imageUrl: String? = null
)

fun applyWebViewDarkMode(webView: WebView, enabled: Boolean) {
    runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, enabled)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun createConfiguredWebView(
    context: Context,
    tab: BrowserTab,
    viewModel: BrowserViewModel,
    darkMode: Boolean,
    defaultUserAgents: MutableMap<String, String>,
    onShowFullscreenVideo: (view: View, callback: WebChromeClient.CustomViewCallback?) -> Unit,
    onHideFullscreenVideo: () -> Unit,
    onOpenNewTab: (url: String, isPrivate: Boolean) -> Unit,
    onLongPressTarget: (BrowserContextMenuTarget) -> Unit,
    onSendToDownloader: (url: String, fileName: String, referer: String, userAgent: String, cookie: String) -> Unit
): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        defaultUserAgents[tab.id] = settings.userAgentString
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
            if (tab.isPrivate) {
                cacheMode = WebSettings.LOAD_NO_CACHE
            }
        }
        if (tab.isPrivate && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching {
                WebViewCompat.setProfile(this, PRIVATE_WEBVIEW_PROFILE)
            }
        }
        applyWebViewDarkMode(this, darkMode)
        runCatching {
            val cm = if (tab.isPrivate && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getProfile(PRIVATE_WEBVIEW_PROFILE)?.cookieManager
            } else {
                CookieManager.getInstance()
            }
            cm?.setAcceptThirdPartyCookies(this, !tab.isPrivate)
        }

        isLongClickable = true
        setOnLongClickListener { view ->
            val wv = view as? WebView ?: return@setOnLongClickListener false
            val hit = wv.hitTestResult
            when (hit.type) {
                WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                    val url = hit.extra?.takeIf { it.startsWith("http", ignoreCase = true) }
                    if (url != null) {
                        onLongPressTarget(BrowserContextMenuTarget(linkUrl = url))
                        return@setOnLongClickListener true
                    }
                }
                WebView.HitTestResult.IMAGE_TYPE -> {
                    val img = hit.extra?.takeIf { it.startsWith("http", ignoreCase = true) }
                    if (img != null) {
                        onLongPressTarget(BrowserContextMenuTarget(imageUrl = img))
                        return@setOnLongClickListener true
                    }
                }
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    val imgUrl = hit.extra?.takeIf { it.startsWith("http", ignoreCase = true) }
                    val handler = Handler(Looper.getMainLooper()) { msg ->
                        val href = msg.data.getString("url")?.takeIf { it.startsWith("http", ignoreCase = true) }
                        if (href != null || imgUrl != null) {
                            onLongPressTarget(BrowserContextMenuTarget(linkUrl = href, imageUrl = imgUrl))
                        }
                        true
                    }
                    val message = handler.obtainMessage()
                    wv.requestFocusNodeHref(message)
                    return@setOnLongClickListener true
                }
            }
            false
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                viewModel.onProgressChanged(tab.id, newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                viewModel.onTitleChanged(tab.id, title)
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null) {
                    onShowFullscreenVideo(view, callback)
                }
            }

            override fun onHideCustomView() {
                onHideFullscreenVideo()
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (!isUserGesture) return false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val tempWebView = WebView(context).apply {
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            v: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val targetUrl = request?.url?.toString().orEmpty()
                            val currentUrl = viewModel.uiState.value.tabs
                                .firstOrNull { it.id == tab.id }?.url
                            if (targetUrl.startsWith("http", ignoreCase = true) &&
                                !viewModel.shouldBlockRequest(targetUrl, currentUrl)
                            ) {
                                onOpenNewTab(targetUrl, tab.isPrivate)
                            }
                            destroy()
                            return true
                        }
                    }
                }
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }
        }

        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!url.isNullOrBlank()) {
                    viewModel.onPageStarted(tab.id, url)
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                viewModel.getCosmeticScriptForUrl(url)?.let { script ->
                    view?.evaluateJavascript(script, null)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    viewModel.getCosmeticScriptForUrl(url)?.let { script ->
                        view?.evaluateJavascript(script, null)
                    }
                    viewModel.onPageFinished(
                        tabId = tab.id,
                        url = url,
                        title = view?.title,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true
                    )
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val targetUrl = request?.url?.toString() ?: return false
                val pageUrl = viewModel.uiState.value.tabs
                    .firstOrNull { it.id == tab.id }?.url

                if (targetUrl.startsWith("http://", ignoreCase = true) ||
                    targetUrl.startsWith("https://", ignoreCase = true)
                ) {
                    // Block pop-under / ad redirect navigation
                    if (viewModel.shouldBlockRequest(targetUrl, pageUrl)) {
                        return true
                    }
                    return false
                }

                // Require explicit user gesture and sanitize external app intents
                if (request.hasGesture() == false) {
                    return true
                }
                val scheme = request.url?.scheme?.lowercase(Locale.US).orEmpty()
                if (scheme in BLOCKED_EXTERNAL_SCHEMES) {
                    return true
                }

                runCatching {
                    if (scheme == "intent") {
                        val parsed = Intent.parseUri(targetUrl, Intent.URI_INTENT_SCHEME).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                            component = null
                            selector = null
                        }
                        val dataScheme = parsed.data?.scheme?.lowercase(Locale.US)
                        if (dataScheme != null && dataScheme in BLOCKED_EXTERNAL_SCHEMES) {
                            return true
                        }
                        val launched = runCatching {
                            parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(parsed)
                            true
                        }.getOrDefault(false)

                        if (!launched) {
                            val fallbackUrl = parsed.getStringExtra("browser_fallback_url")
                            if (!fallbackUrl.isNullOrBlank() &&
                                (fallbackUrl.startsWith("http://", ignoreCase = true) ||
                                    fallbackUrl.startsWith("https://", ignoreCase = true)) &&
                                !viewModel.shouldBlockRequest(fallbackUrl, pageUrl)
                            ) {
                                view?.loadUrl(fallbackUrl)
                            }
                        }
                    } else if (scheme in ALLOWED_EXTERNAL_SCHEMES) {
                        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(targetUrl)).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                }
                return true
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString() ?: return null
                val pageUrl = viewModel.uiState.value.tabs
                    .firstOrNull { it.id == tab.id }?.url
                if (viewModel.shouldBlockRequest(reqUrl, pageUrl)) {
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        204,
                        "No Content",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                val ua = request.requestHeaders["User-Agent"] ?: defaultUserAgents[tab.id]
                val ref = request.requestHeaders["Referer"] ?: pageUrl
                viewModel.inspectSniffedRequest(reqUrl, ref, ua)
                return super.shouldInterceptRequest(view, request)
            }
        }

        setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            val fileName = FileCategoryResolver.resolveFileName(url, contentDisposition, mimeType)
            val cookies = viewModel.getCookiesForUrl(url, isPrivate = tab.isPrivate)
            val pageUrl = viewModel.uiState.value.tabs
                .firstOrNull { it.id == tab.id }?.url.orEmpty()
            onSendToDownloader(url, fileName, pageUrl, userAgent ?: "", cookies)
        }

        if (!tab.isStartPage && tab.url.isNotBlank()) {
            loadUrl(tab.url)
        }
    }
}
