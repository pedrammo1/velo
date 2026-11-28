package dev.velo.downloader.ui.browser

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.velo.downloader.engine.FileCategoryResolver
import dev.velo.downloader.extensions.ytdlp.YtDlpExtension
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.LiquidGlassSurface
import dev.velo.downloader.ui.theme.LocalVeloPalette
import dev.velo.downloader.ui.theme.applePressScale
import java.io.ByteArrayInputStream

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    isActive: Boolean,
    uiState: BrowserUiState,
    viewModel: BrowserViewModel,
    hazeState: HazeState,
    onSendToDownloader: (url: String, fileName: String, referer: String, userAgent: String, cookie: String) -> Unit
) {
    val palette = LocalVeloPalette.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    val searchFocusRequester = remember { FocusRequester() }

    val activeTab = uiState.activeTab
    var addressInput by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var chromeCollapsed by remember { mutableStateOf(false) }
    var showSnifferSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showMoreMenuSheet by remember { mutableStateOf(false) }

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val defaultUserAgents = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(activeTab.id, activeTab.url) {
        if (!isSearchFocused) {
            addressInput = activeTab.url
        }
        chromeCollapsed = false
    }

    LaunchedEffect(uiState.closedTabIds) {
        if (uiState.closedTabIds.isNotEmpty()) {
            uiState.closedTabIds.forEach { closedId ->
                webViews.remove(closedId)?.let { wv ->
                    wv.stopLoading()
                    wv.destroy()
                }
                defaultUserAgents.remove(closedId)
            }
            viewModel.markTabsDisposed(uiState.closedTabIds)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { wv ->
                wv.stopLoading()
                wv.destroy()
            }
            webViews.clear()
        }
    }

    fun getOrCreateWebView(tab: BrowserTab): WebView {
        return webViews.getOrPut(tab.id) {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                defaultUserAgents[tab.id] = settings.userAgentString
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    mediaPlaybackRequiresUserGesture = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                }
                setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                    val dy = scrollY - oldScrollY
                    if (scrollY > 140 && dy > 16) {
                        chromeCollapsed = true
                    } else if (dy < -12 || scrollY < 48) {
                        chromeCollapsed = false
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        viewModel.onProgressChanged(tab.id, newProgress)
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        viewModel.onTitleChanged(tab.id, title)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        if (!url.isNullOrBlank()) {
                            chromeCollapsed = false
                            viewModel.onPageStarted(tab.id, url)
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!url.isNullOrBlank()) {
                            viewModel.onPageFinished(
                                tabId = tab.id,
                                url = url,
                                title = view?.title,
                                canGoBack = view?.canGoBack() == true,
                                canGoForward = view?.canGoForward() == true
                            )
                        }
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
                    val cookies = viewModel.getCookiesForUrl(url)
                    val pageUrl = viewModel.uiState.value.tabs
                        .firstOrNull { it.id == tab.id }?.url.orEmpty()
                    onSendToDownloader(url, fileName, pageUrl, userAgent ?: "", cookies)
                }
                if (!tab.isStartPage && tab.url.isNotBlank()) {
                    loadUrl(tab.url)
                }
            }
        }
    }

    val currentWebView = getOrCreateWebView(activeTab)

    fun navigateTo(raw: String) {
        val resolved = viewModel.resolveInputToUrl(raw)
        if (resolved.isNotBlank()) {
            focusManager.clearFocus()
            isSearchFocused = false
            chromeCollapsed = false
            viewModel.navigateActiveTab(resolved)
            currentWebView.loadUrl(resolved)
        }
    }

    BackHandler(
        enabled = isActive && (
            uiState.isTabGridOpen ||
                uiState.isFindBarOpen ||
                isSearchFocused ||
                !activeTab.isStartPage
            )
    ) {
        when {
            uiState.isTabGridOpen -> viewModel.setTabGridOpen(false)
            uiState.isFindBarOpen -> {
                currentWebView.clearMatches()
                viewModel.setFindBarOpen(false)
            }
            isSearchFocused -> {
                focusManager.clearFocus()
                isSearchFocused = false
            }
            currentWebView.canGoBack() -> currentWebView.goBack()
            else -> viewModel.resetCurrentTabToStartPage()
        }
    }

    val omnibarHeight by animateDpAsState(
        targetValue = if (chromeCollapsed && !isSearchFocused && !activeTab.isStartPage) 40.dp else 54.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "omnibar_height"
    )
    val omnibarHorizontalPad by animateDpAsState(
        targetValue = if (chromeCollapsed && !isSearchFocused && !activeTab.isStartPage) 48.dp else 12.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "omnibar_pad"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = (activeTab.progress / 100f).coerceIn(0.05f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "page_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        // Content Layer (Start Page or Live WebView)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
        ) {
            if (activeTab.isStartPage) {
                currentWebView.visibility = View.GONE
                BrowserStartPage(
                    blockedCount = uiState.blockedCount,
                    adBlockEnabled = uiState.adBlockEnabled,
                    isPrivate = activeTab.isPrivate,
                    bookmarks = uiState.bookmarks,
                    history = uiState.history,
                    onFocusSearch = {
                        isSearchFocused = true
                        runCatching { searchFocusRequester.requestFocus() }
                    },
                    onSelectUrl = { navigateTo(it) },
                    onOpenPrivacyReport = { showPrivacySheet = true },
                    onAddBookmark = viewModel::addBookmark,
                    onDeleteBookmark = viewModel::removeBookmark,
                    onClearHistory = viewModel::clearHistory
                )
            } else {
                AndroidView(
                    factory = { currentWebView },
                    update = { view ->
                        view.visibility = if (isActive && !uiState.isTabGridOpen) View.VISIBLE else View.GONE
                        val desiredUa = if (activeTab.desktopMode) {
                            DESKTOP_USER_AGENT
                        } else {
                            defaultUserAgents[activeTab.id] ?: view.settings.userAgentString
                        }
                        if (view.settings.userAgentString != desiredUa) {
                            view.settings.userAgentString = desiredUa
                            view.settings.useWideViewPort = true
                            view.settings.loadWithOverviewMode = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 60.dp)
                )
            }
        }

        // Top Morphing Liquid Glass Omnibar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = omnibarHorizontalPad, vertical = 6.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(omnibarHeight),
                hazeState = hazeState,
                shape = CircleShape,
                blurRadius = 26.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (chromeCollapsed && !isSearchFocused && !activeTab.isStartPage) {
                        // Compact reading pill
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { chromeCollapsed = false }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (activeTab.url.startsWith("https://")) Icons.Rounded.Lock else Icons.Rounded.Public,
                                contentDescription = null,
                                tint = if (activeTab.url.startsWith("https://")) palette.green else palette.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = BrowserViewModel.extractDomainLabel(activeTab.url),
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    activeTab.isPrivate -> Icons.Rounded.VisibilityOff
                                    activeTab.url.startsWith("https://") -> Icons.Rounded.Lock
                                    else -> Icons.Rounded.Search
                                },
                                contentDescription = null,
                                tint = when {
                                    activeTab.isPrivate -> palette.purple
                                    activeTab.url.startsWith("https://") -> palette.green
                                    else -> palette.textSecondary
                                },
                                modifier = Modifier.size(16.dp)
                            )

                            BasicTextField(
                                value = if (isSearchFocused || activeTab.isStartPage) {
                                    addressInput
                                } else {
                                    BrowserViewModel.extractDomainLabel(activeTab.url)
                                },
                                onValueChange = { addressInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = if (!isSearchFocused && !activeTab.isStartPage) {
                                        FontWeight.Medium
                                    } else {
                                        FontWeight.Normal
                                    }
                                ),
                                cursorBrush = SolidColor(palette.blue),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { navigateTo(addressInput) }),
                                decorationBox = { inner ->
                                    if (addressInput.isEmpty() && (isSearchFocused || activeTab.isStartPage)) {
                                        Text(
                                            text = "Search or enter website",
                                            color = palette.textSecondary,
                                            fontSize = 15.sp
                                        )
                                    }
                                    inner()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocusRequester)
                                    .onFocusChanged { focusState ->
                                        isSearchFocused = focusState.isFocused
                                        if (focusState.isFocused) {
                                            addressInput = activeTab.url
                                        }
                                    }
                            )

                            if (isSearchFocused) {
                                if (addressInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = { addressInput = "" },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        isSearchFocused = false
                                    },
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("Cancel", color = palette.blue, fontSize = 13.sp)
                                }
                            } else if (!activeTab.isStartPage) {
                                IconButton(
                                    onClick = {
                                        if (activeTab.isLoading) currentWebView.stopLoading()
                                        else currentWebView.reload()
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (activeTab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                        contentDescription = "Reload",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Shimmering progress line along bottom edge of glass omnibar
                    if (activeTab.isLoading) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(animatedProgress)
                                .height(2.5.dp)
                                .background(
                                    Brush.horizontalGradient(listOf(palette.blue, palette.aqua))
                                )
                        )
                    }
                }
            }

            // Find-in-page compact bar
            AnimatedVisibility(
                visible = uiState.isFindBarOpen && !activeTab.isStartPage,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 }
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    hazeState = hazeState,
                    shape = RoundedCornerShape(18.dp),
                    blurRadius = 22.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                        BasicTextField(
                            value = uiState.findQuery,
                            onValueChange = { q ->
                                viewModel.updateFindQuery(q)
                                currentWebView.findAllAsync(q)
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(palette.blue),
                            decorationBox = { inner ->
                                if (uiState.findQuery.isEmpty()) {
                                    Text("Find on page...", color = palette.textSecondary, fontSize = 14.sp)
                                }
                                inner()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { currentWebView.findNext(false) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Previous", tint = palette.textPrimary)
                        }
                        IconButton(
                            onClick = { currentWebView.findNext(true) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Next", tint = palette.textPrimary)
                        }
                        IconButton(
                            onClick = {
                                currentWebView.clearMatches()
                                viewModel.setFindBarOpen(false)
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Close, "Close Find", tint = palette.textSecondary)
                        }
                    }
                }
            }
        }

        // Search Suggestions Overlay when Omnibar is focused
        AnimatedVisibility(
            visible = isSearchFocused && !uiState.isTabGridOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 96.dp)
        ) {
            val query = addressInput.trim().lowercase()
            val matchingBookmarks = uiState.bookmarks.filter {
                query.isEmpty() || it.title.lowercase().contains(query) || it.url.lowercase().contains(query)
            }.take(5)
            val matchingHistory = uiState.history.filter {
                query.isEmpty() || it.title.lowercase().contains(query) || it.url.lowercase().contains(query)
            }.take(6)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvas.copy(alpha = 0.96f))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val clipUrl = Formatters.extractFirstHttpUrl(clipboard.getText()?.text)
                if (!clipUrl.isNullOrBlank()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.blue.copy(alpha = 0.14f))
                                .clickable { navigateTo(clipUrl) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, null, tint = palette.blue, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Paste & Go", color = palette.blue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(clipUrl, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                        }
                    }
                }

                items(matchingBookmarks, key = { "bm_${it.id}" }) { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.card)
                            .clickable { navigateTo(bm.url) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Bookmark, null, tint = Color(bm.colorHex), modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.title, color = palette.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(bm.url, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                        }
                    }
                }

                items(matchingHistory, key = { "hist_${it.id}" }) { h ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.card)
                            .clickable { navigateTo(h.url) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.History, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(h.title, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            Text(h.url, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Bottom Floating Safari Controls + Media Sniffer / yt-dlp Pill
        val isMediaPage = !activeTab.isStartPage && YtDlpExtension.isLikelyMediaSiteUrl(activeTab.url)
        val hasSniffed = uiState.sniffedMedia.isNotEmpty()

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Pulsing Liquid Glass Download Media Pill
            AnimatedVisibility(
                visible = (hasSniffed || isMediaPage) && !isSearchFocused && !uiState.isTabGridOpen,
                enter = fadeIn() + slideInVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                ) { it },
                exit = fadeOut() + slideOutVertically { it }
            ) {
                val pulseTransition = rememberInfiniteTransition(label = "media_pill_pulse")
                val glowAlpha by pulseTransition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 0.65f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1400),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "media_glow"
                )
                val pillColor = if (isMediaPage && !hasSniffed) palette.purple else palette.blue

                LiquidGlassSurface(
                    modifier = Modifier
                        .applePressScale()
                        .clickable {
                            if (hasSniffed) {
                                showSnifferSheet = true
                            } else {
                                onSendToDownloader(
                                    activeTab.url,
                                    activeTab.title,
                                    activeTab.url,
                                    currentWebView.settings.userAgentString,
                                    viewModel.getCookiesForUrl(activeTab.url)
                                )
                            }
                        },
                    hazeState = hazeState,
                    shape = CircleShape,
                    blurRadius = 22.dp
                ) {
                    Row(
                        modifier = Modifier
                            .background(pillColor.copy(alpha = glowAlpha * 0.38f))
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = if (isMediaPage && !hasSniffed) Icons.Rounded.AutoAwesome else Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = pillColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (hasSniffed) {
                                "${uiState.sniffedMedia.size} Media Found • Tap to Download"
                            } else {
                                "Download Video (yt-dlp)"
                            },
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Floating Safari Action Dock (auto-hides smoothly on scroll down)
            AnimatedVisibility(
                visible = !chromeCollapsed && !isSearchFocused && !uiState.isTabGridOpen,
                enter = fadeIn() + slideInVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                ) { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    hazeState = hazeState,
                    shape = CircleShape,
                    blurRadius = 26.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                if (!activeTab.isStartPage && currentWebView.canGoBack()) {
                                    currentWebView.goBack()
                                } else if (!activeTab.isStartPage) {
                                    viewModel.resetCurrentTabToStartPage()
                                }
                            },
                            enabled = !activeTab.isStartPage,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = if (!activeTab.isStartPage) palette.textPrimary else palette.textTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                if (!activeTab.isStartPage && currentWebView.canGoForward()) {
                                    currentWebView.goForward()
                                }
                            },
                            enabled = !activeTab.isStartPage && activeTab.canGoForward,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Forward",
                                tint = if (!activeTab.isStartPage && activeTab.canGoForward) palette.textPrimary else palette.textTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // AdBlock Shield Pill
                        Row(
                            modifier = Modifier
                                .applePressScale()
                                .clip(CircleShape)
                                .background(
                                    if (uiState.adBlockEnabled) palette.green.copy(alpha = 0.16f)
                                    else palette.segmentedTrack
                                )
                                .clickable { showPrivacySheet = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Privacy Report",
                                tint = if (uiState.adBlockEnabled) palette.green else palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = uiState.blockedCount.toString(),
                                color = if (uiState.adBlockEnabled) palette.green else palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Safari Tab Counter Button
                        Box(
                            modifier = Modifier
                                .applePressScale()
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.6.dp, palette.textPrimary, RoundedCornerShape(8.dp))
                                .clickable { viewModel.setTabGridOpen(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiState.tabs.size.toString(),
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // More Options Button
                        IconButton(
                            onClick = { showMoreMenuSheet = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "Page Options",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        // Animated Safari Tab Grid Overlay
        AnimatedVisibility(
            visible = uiState.isTabGridOpen,
            enter = fadeIn(tween(200)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
            ),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.92f)
        ) {
            SafariTabGridOverlay(
                tabs = uiState.tabs,
                activeTabId = uiState.activeTabId,
                hazeState = hazeState,
                onSelectTab = viewModel::selectTab,
                onCloseTab = viewModel::closeTab,
                onNewTab = { isPrivate -> viewModel.newTab(isPrivate = isPrivate) },
                onDone = { viewModel.setTabGridOpen(false) }
            )
        }
    }

    if (showPrivacySheet) {
        PrivacyReportSheet(
            adBlockEnabled = uiState.adBlockEnabled,
            blockedCount = uiState.blockedCount,
            recentBlockedHosts = uiState.recentBlockedHosts,
            onToggleAdBlock = viewModel::toggleAdBlock,
            onDismiss = { showPrivacySheet = false }
        )
    }

    if (showMoreMenuSheet) {
        BrowserMoreMenuSheet(
            tab = activeTab,
            isBookmarked = uiState.isCurrentBookmarked,
            onToggleBookmark = viewModel::toggleBookmarkCurrentPage,
            onToggleDesktop = {
                viewModel.toggleDesktopMode()
                currentWebView.reload()
            },
            onFindInPage = { viewModel.setFindBarOpen(true) },
            onNewPrivateTab = { viewModel.newTab(isPrivate = true) },
            onReload = { currentWebView.reload() },
            onCopyUrl = { clipboard.setText(AnnotatedString(activeTab.url)) },
            onShareUrl = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, activeTab.url)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "Share link")) }
            },
            onClearBrowsingData = {
                currentWebView.clearCache(true)
                CookieManager.getInstance().removeAllCookies(null)
                viewModel.clearHistory()
            },
            onDismiss = { showMoreMenuSheet = false }
        )
    }

    if (showSnifferSheet) {
        SniffedMediaSheet(
            sniffedMedia = uiState.sniffedMedia,
            onClear = viewModel::clearSniffed,
            onSelectMedia = { media ->
                showSnifferSheet = false
                onSendToDownloader(
                    media.url,
                    media.fileName,
                    media.referer ?: activeTab.url,
                    media.userAgent ?: "",
                    viewModel.getCookiesForUrl(media.url)
                )
            },
            onDismiss = { showSnifferSheet = false }
        )
    }
}
