package dev.velo.downloader.ui.browser

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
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
import dev.velo.downloader.BuildConfig
import dev.velo.downloader.data.prefs.ThemeMode
import dev.velo.downloader.engine.FileCategoryResolver
import dev.velo.downloader.extensions.ytdlp.YtDlpSupport
import dev.velo.downloader.ui.common.Formatters

@Composable
fun BrowserScreen(
    isActive: Boolean,
    themeMode: ThemeMode,
    uiState: BrowserUiState,
    viewModel: BrowserViewModel,
    onImmersiveModeChange: (Boolean) -> Unit,
    onSendToDownloader: (url: String, fileName: String, referer: String, userAgent: String, cookie: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    val searchFocusRequester = remember { FocusRequester() }

    val activeTab = uiState.activeTab
    var addressInput by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var isFullscreenReading by remember { mutableStateOf(false) }
    var fullscreenVideoView by remember { mutableStateOf<View?>(null) }
    var fullscreenVideoCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var contextMenuTarget by remember { mutableStateOf<BrowserContextMenuTarget?>(null) }

    var showSnifferSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showMoreMenuSheet by remember { mutableStateOf(false) }

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val defaultUserAgents = remember { mutableStateMapOf<String, String>() }

    val systemDark = isSystemInDarkTheme()
    val effectiveWebDark = remember(themeMode, systemDark, uiState.forceDarkPages) {
        val appDark = when (themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemDark
        }
        appDark && uiState.forceDarkPages
    }

    LaunchedEffect(activeTab.id, activeTab.url) {
        if (!isSearchFocused) {
            addressInput = activeTab.url
        }
    }

    LaunchedEffect(effectiveWebDark, webViews.size) {
        webViews.values.forEach { wv ->
            applyWebViewDarkMode(wv, effectiveWebDark)
        }
    }

    LaunchedEffect(isFullscreenReading, fullscreenVideoView, uiState.isTabGridOpen) {
        onImmersiveModeChange(isFullscreenReading || fullscreenVideoView != null || uiState.isTabGridOpen)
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

    LaunchedEffect(isActive, activeTab.id, webViews.size) {
        webViews.forEach { (tabId, wv) ->
            if (isActive && tabId == activeTab.id) {
                wv.onResume()
                wv.resumeTimers()
            } else {
                wv.onPause()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fullscreenVideoCallback?.onCustomViewHidden()
            webViews.values.forEach { wv ->
                wv.stopLoading()
                wv.onPause()
                wv.destroy()
            }
            webViews.clear()
        }
    }

    fun exitFullscreenVideo() {
        fullscreenVideoView?.let { v ->
            (v.parent as? ViewGroup)?.removeView(v)
        }
        fullscreenVideoCallback?.onCustomViewHidden()
        fullscreenVideoCallback = null
        fullscreenVideoView = null
    }

    fun getOrCreateWebView(tab: BrowserTab): WebView {
        return webViews.getOrPut(tab.id) {
            createConfiguredWebView(
                context = context,
                tab = tab,
                viewModel = viewModel,
                darkMode = effectiveWebDark,
                defaultUserAgents = defaultUserAgents,
                onShowFullscreenVideo = { view, callback ->
                    fullscreenVideoView = view
                    fullscreenVideoCallback = callback
                },
                onHideFullscreenVideo = {
                    exitFullscreenVideo()
                },
                onOpenNewTab = { url, isPrivate ->
                    viewModel.newTab(isPrivate = isPrivate, initialUrl = url)
                },
                onLongPressTarget = { target ->
                    contextMenuTarget = target
                },
                onSendToDownloader = onSendToDownloader
            )
        }
    }

    val currentWebView = getOrCreateWebView(activeTab)

    fun navigateTo(raw: String) {
        val resolved = viewModel.resolveInputToUrl(raw)
        if (resolved.isNotBlank()) {
            focusManager.clearFocus()
            isSearchFocused = false
            viewModel.navigateActiveTab(resolved)
            currentWebView.loadUrl(resolved)
        }
    }

    BackHandler(
        enabled = isActive && (
            fullscreenVideoView != null ||
                isFullscreenReading ||
                uiState.isTabGridOpen ||
                uiState.isFindBarOpen ||
                isSearchFocused ||
                !activeTab.isStartPage
            )
    ) {
        when {
            fullscreenVideoView != null -> exitFullscreenVideo()
            isFullscreenReading -> isFullscreenReading = false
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

    val animatedProgress by animateFloatAsState(
        targetValue = (activeTab.progress / 100f).coerceIn(0.05f, 1f),
        animationSpec = tween(durationMillis = 200),
        label = "browser_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        // Non-overlapping vertical stack: Top Chrome + Weight(1f) Content Viewport
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = !isFullscreenReading && fullscreenVideoView == null,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                Surface(
                    color = cs.surfaceContainer,
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!activeTab.isStartPage) {
                                IconButton(
                                    onClick = {
                                        if (currentWebView.canGoBack()) {
                                            currentWebView.goBack()
                                        } else {
                                            viewModel.resetCurrentTabToStartPage()
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = cs.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    isSearchFocused = false
                                    viewModel.resetCurrentTabToStartPage()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Home,
                                    contentDescription = "Home",
                                    tint = if (activeTab.isStartPage) cs.primary else cs.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Unified Chrome-style Material 3 Omnibar Pill
                            Surface(
                                shape = CircleShape,
                                color = cs.surfaceContainerHighest,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            activeTab.isPrivate -> Icons.Rounded.VisibilityOff
                                            activeTab.url.startsWith("https://") -> Icons.Rounded.Lock
                                            !activeTab.isStartPage -> Icons.Rounded.Public
                                            else -> Icons.Rounded.Search
                                        },
                                        contentDescription = "Site Security",
                                        tint = when {
                                            activeTab.isPrivate -> cs.tertiary
                                            activeTab.url.startsWith("https://") -> cs.primary
                                            else -> cs.onSurfaceVariant
                                        },
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable(enabled = !activeTab.isStartPage) {
                                                showPrivacySheet = true
                                            }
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
                                            color = cs.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = if (!isSearchFocused && !activeTab.isStartPage) {
                                                FontWeight.Medium
                                            } else {
                                                FontWeight.Normal
                                            }
                                        ),
                                        cursorBrush = SolidColor(cs.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(onGo = { navigateTo(addressInput) }),
                                        decorationBox = { inner ->
                                            if (addressInput.isEmpty() && (isSearchFocused || activeTab.isStartPage)) {
                                                Text(
                                                    text = "Search ${uiState.searchEngine.label} or URL",
                                                    color = cs.onSurfaceVariant,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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

                                    if (isSearchFocused && addressInput.isNotEmpty()) {
                                        IconButton(
                                            onClick = { addressInput = "" },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Clear",
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    } else if (!activeTab.isStartPage) {
                                        IconButton(
                                            onClick = {
                                                if (activeTab.isLoading) currentWebView.stopLoading()
                                                else currentWebView.reload()
                                            },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (activeTab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                                contentDescription = "Reload",
                                                tint = cs.onSurfaceVariant,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // AdGuard Shield Button with blocked counter badge
                            IconButton(
                                onClick = { showPrivacySheet = true },
                                modifier = Modifier.size(40.dp)
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (uiState.blockedCount > 0L) {
                                            Badge(
                                                containerColor = if (uiState.adBlockEnabled && !uiState.isCurrentSiteWhitelisted) {
                                                    cs.primary
                                                } else {
                                                    cs.surfaceVariant
                                                }
                                            ) {
                                                val badgeText = if (uiState.blockedCount > 99L) "99+" else uiState.blockedCount.toString()
                                                Text(badgeText, fontSize = 9.sp)
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = "AdGuard Shield",
                                        tint = if (uiState.adBlockEnabled && !uiState.isCurrentSiteWhitelisted) {
                                            cs.primary
                                        } else {
                                            cs.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Chrome-style Tab Counter Square Button
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        focusManager.clearFocus()
                                        isSearchFocused = false
                                        viewModel.setTabGridOpen(true)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(21.dp)
                                        .border(1.8.dp, cs.onSurface, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = uiState.tabs.size.toString(),
                                        color = cs.onSurface,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Chrome-style Overflow Menu
                            IconButton(
                                onClick = { showMoreMenuSheet = true },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Menu",
                                    tint = cs.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (activeTab.isLoading) {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = cs.primary,
                                trackColor = cs.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState.isFindBarOpen && !activeTab.isStartPage,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                BasicTextField(
                                    value = uiState.findQuery,
                                    onValueChange = { q ->
                                        viewModel.updateFindQuery(q)
                                        currentWebView.findAllAsync(q)
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(color = cs.onSurface, fontSize = 14.sp),
                                    cursorBrush = SolidColor(cs.primary),
                                    decorationBox = { inner ->
                                        if (uiState.findQuery.isEmpty()) {
                                            Text("Find on page...", color = cs.onSurfaceVariant, fontSize = 14.sp)
                                        }
                                        inner()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { currentWebView.findNext(false) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, "Previous")
                                }
                                IconButton(onClick = { currentWebView.findNext(true) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, "Next")
                                }
                                IconButton(
                                    onClick = {
                                        currentWebView.clearMatches()
                                        viewModel.setFindBarOpen(false)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, "Close Find")
                                }
                            }
                        }
                    }
                }
            }

            // Dedicated Web Viewport (never overlaps Top Bar or App Bottom Navigation)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (activeTab.isStartPage) {
                    currentWebView.visibility = View.GONE
                    BrowserStartPage(
                        blockedCount = uiState.blockedCount,
                        ruleCount = uiState.adBlockRuleCount,
                        adBlockEnabled = uiState.adBlockEnabled,
                        isPrivate = activeTab.isPrivate,
                        searchEngine = uiState.searchEngine,
                        bookmarks = uiState.bookmarks,
                        history = uiState.history,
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
                            view.visibility = if (isActive && !uiState.isTabGridOpen && fullscreenVideoView == null) {
                                View.VISIBLE
                            } else {
                                View.GONE
                            }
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
                            applyWebViewDarkMode(view, effectiveWebDark)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Search & Suggestions Overlay
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSearchFocused && !uiState.isTabGridOpen,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(130))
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
                            .background(cs.background)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (query.isNotEmpty()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = cs.secondaryContainer),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { navigateTo(addressInput) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Search, null, tint = cs.onSecondaryContainer)
                                        Text(
                                            text = "Go / Search ${uiState.searchEngine.label}: \"$addressInput\"",
                                            color = cs.onSecondaryContainer,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        val clipUrl = Formatters.extractFirstHttpUrl(clipboard.getText()?.text)
                        if (!clipUrl.isNullOrBlank()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = cs.primaryContainer),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { navigateTo(clipUrl) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentPaste, null, tint = cs.onPrimaryContainer)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Paste & Go",
                                                color = cs.onPrimaryContainer,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                clipUrl,
                                                color = cs.onPrimaryContainer.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(matchingBookmarks, key = { "bm_${it.id}" }) { bm ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navigateTo(bm.url) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Bookmark, null, tint = Color(bm.colorHex), modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.title, color = cs.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(bm.url, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        items(matchingHistory, key = { "hist_${it.id}" }) { h ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navigateTo(h.url) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.History, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(h.title, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                        Text(h.url, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // Detected Media / yt-dlp FAB anchored cleanly at BottomEnd
                val isMediaPage = BuildConfig.ENABLE_YTDLP && !activeTab.isStartPage && YtDlpSupport.isLikelyMediaSiteUrl(activeTab.url)
                val hasSniffed = uiState.sniffedMedia.isNotEmpty()
                androidx.compose.animation.AnimatedVisibility(
                    visible = (hasSniffed || isMediaPage) && !isSearchFocused && !uiState.isTabGridOpen && fullscreenVideoView == null,
                    enter = fadeIn() + slideInVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    val pulseTransition = rememberInfiniteTransition(label = "m3_media_pulse")
                    val pulseScale by pulseTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.035f,
                        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
                        label = "m3_media_scale"
                    )
                    ExtendedFloatingActionButton(
                        onClick = {
                            if (hasSniffed) {
                                showSnifferSheet = true
                            } else {
                                onSendToDownloader(
                                    activeTab.url,
                                    activeTab.title,
                                    activeTab.url,
                                    currentWebView.settings.userAgentString,
                                    viewModel.getCookiesForUrl(activeTab.url, activeTab.isPrivate)
                                )
                            }
                        },
                        containerColor = if (isMediaPage && !hasSniffed) cs.tertiaryContainer else cs.primaryContainer,
                        contentColor = if (isMediaPage && !hasSniffed) cs.onTertiaryContainer else cs.onPrimaryContainer,
                        icon = {
                            Icon(
                                imageVector = if (isMediaPage && !hasSniffed) Icons.Rounded.AutoAwesome else Icons.Rounded.VideoLibrary,
                                contentDescription = null
                            )
                        },
                        text = {
                            Text(
                                text = if (hasSniffed) {
                                    "${uiState.sniffedMedia.size} Media"
                                } else {
                                    "yt-dlp Video"
                                }
                            )
                        },
                        modifier = Modifier.graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                    )
                }

                // Exit Fullscreen Pill
                androidx.compose.animation.AnimatedVisibility(
                    visible = isFullscreenReading && fullscreenVideoView == null,
                    enter = fadeIn() + scaleIn(initialScale = 0.85f),
                    exit = fadeOut() + scaleOut(targetScale = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                ) {
                    FilledTonalButton(onClick = { isFullscreenReading = false }) {
                        Icon(Icons.Rounded.FullscreenExit, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exit Fullscreen")
                    }
                }
            }
        }

        // Animated Material 3 Tab Switcher Grid
        AnimatedVisibility(
            visible = uiState.isTabGridOpen && fullscreenVideoView == null,
            enter = fadeIn(tween(200)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            ),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f)
        ) {
            BrowserTabGridOverlay(
                tabs = uiState.tabs,
                activeTabId = uiState.activeTabId,
                onSelectTab = viewModel::selectTab,
                onCloseTab = viewModel::closeTab,
                onNewTab = { isPriv -> viewModel.newTab(isPrivate = isPriv) },
                onDone = { viewModel.setTabGridOpen(false) }
            )
        }

        // Fullscreen HTML5 Video Player Overlay
        fullscreenVideoView?.let { customView ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = {
                        (customView.parent as? ViewGroup)?.removeView(customView)
                        customView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    contextMenuTarget?.let { target ->
        val actionUrl = target.linkUrl ?: target.imageUrl
        if (!actionUrl.isNullOrBlank()) {
            BrowserContextMenuSheet(
                target = target,
                onDownloadLink = { url ->
                    val name = FileCategoryResolver.resolveFileName(url, null, null)
                    onSendToDownloader(
                        url,
                        name,
                        activeTab.url,
                        currentWebView.settings.userAgentString,
                        viewModel.getCookiesForUrl(url, activeTab.isPrivate)
                    )
                },
                onOpenNewTab = { url, isPriv ->
                    viewModel.newTab(isPrivate = isPriv, initialUrl = url)
                },
                onCopyUrl = { url -> clipboard.setText(AnnotatedString(url)) },
                onShareUrl = { url ->
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, url)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "Share Link"))
                    }
                },
                onDismiss = { contextMenuTarget = null }
            )
        }
    }

    if (showPrivacySheet) {
        PrivacyReportSheet(
            adBlockEnabled = uiState.adBlockEnabled,
            isAdBlockBusy = uiState.isAdBlockBusy,
            currentDomain = uiState.currentDomain,
            isSiteWhitelisted = uiState.isCurrentSiteWhitelisted,
            ruleCount = uiState.adBlockRuleCount,
            blockedCount = uiState.blockedCount,
            recentBlockedHosts = uiState.recentBlockedHosts,
            onToggleAdBlock = viewModel::toggleAdBlock,
            onToggleSiteWhitelist = {
                viewModel.toggleSiteAdBlockWhitelist(activeTab.url)
                currentWebView.reload()
            },
            onUpdateFiltersNow = viewModel::triggerAdBlockUpdate,
            onDismiss = { showPrivacySheet = false }
        )
    }

    if (showMoreMenuSheet) {
        BrowserMoreMenuSheet(
            tab = activeTab,
            isBookmarked = uiState.isCurrentBookmarked,
            canGoForward = !activeTab.isStartPage && currentWebView.canGoForward(),
            forceDarkPages = uiState.forceDarkPages,
            isFullscreenReading = isFullscreenReading,
            searchEngine = uiState.searchEngine,
            onForward = {
                if (currentWebView.canGoForward()) currentWebView.goForward()
            },
            onToggleBookmark = viewModel::toggleBookmarkCurrentPage,
            onDownloadPageOrMedia = {
                val url = activeTab.url
                if (url.isNotBlank()) {
                    onSendToDownloader(
                        url,
                        activeTab.title,
                        url,
                        currentWebView.settings.userAgentString,
                        viewModel.getCookiesForUrl(url, activeTab.isPrivate)
                    )
                }
            },
            onToggleDesktop = {
                val enabled = viewModel.toggleDesktopMode()
                currentWebView.settings.userAgentString = if (enabled) {
                    DESKTOP_USER_AGENT
                } else {
                    defaultUserAgents[activeTab.id] ?: currentWebView.settings.userAgentString
                }
                currentWebView.reload()
            },
            onToggleForceDark = viewModel::toggleForceDark,
            onToggleFullscreen = { isFullscreenReading = !isFullscreenReading },
            onSelectSearchEngine = viewModel::setSearchEngine,
            onFindInPage = { viewModel.setFindBarOpen(true) },
            onNewTab = { viewModel.newTab(isPrivate = false) },
            onNewPrivateTab = { viewModel.newTab(isPrivate = true) },
            onReload = { currentWebView.reload() },
            onCopyUrl = { clipboard.setText(AnnotatedString(activeTab.url)) },
            onShareUrl = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, activeTab.url)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(shareIntent, "Share URL"))
                }
            },
            onClearBrowsingData = {
                currentWebView.clearCache(true)
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
                viewModel.clearPrivateProfileData()
                viewModel.clearHistory()
            },
            onDismiss = { showMoreMenuSheet = false }
        )
    }

    if (showSnifferSheet) {
        SniffedMediaSheet(
            sniffedMedia = uiState.sniffedMedia,
            onClear = {
                viewModel.clearSniffed()
                showSnifferSheet = false
            },
            onSelectMedia = { media ->
                showSnifferSheet = false
                onSendToDownloader(
                    media.url,
                    media.fileName,
                    media.referer ?: activeTab.url,
                    media.userAgent ?: currentWebView.settings.userAgentString,
                    viewModel.getCookiesForUrl(media.url, activeTab.isPrivate)
                )
            },
            onDismiss = { showSnifferSheet = false }
        )
    }
}
