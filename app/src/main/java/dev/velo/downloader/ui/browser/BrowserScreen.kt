package dev.velo.downloader.ui.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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
import dev.velo.downloader.extensions.sniffer.SniffedMedia
import dev.velo.downloader.ui.theme.LiquidGlassSurface
import dev.velo.downloader.ui.theme.LocalVeloPalette
import java.io.ByteArrayInputStream

private data class QuickBookmark(
    val title: String,
    val url: String,
    val color: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    uiState: BrowserUiState,
    viewModel: BrowserViewModel,
    hazeState: HazeState,
    onSendToDownloader: (url: String, fileName: String, referer: String, userAgent: String, cookie: String) -> Unit
) {
    val palette = LocalVeloPalette.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var addressInput by remember { mutableStateOf("") }
    var showStartPage by remember { mutableStateOf(true) }
    var showSnifferSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.currentUrl) {
        if (uiState.currentUrl.isNotBlank()) {
            addressInput = uiState.currentUrl
        }
    }

    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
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
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    viewModel.onProgressChanged(newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    viewModel.onTitleChanged(title)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (!url.isNullOrBlank()) {
                        showStartPage = false
                        viewModel.onPageStarted(url)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) {
                        viewModel.onPageFinished(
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
                    val pageUrl = viewModel.uiState.value.currentUrl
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
                    val ua = request.requestHeaders["User-Agent"] ?: view?.settings?.userAgentString
                    val ref = request.requestHeaders["Referer"] ?: pageUrl
                    viewModel.inspectSniffedRequest(reqUrl, ref, ua)
                    return super.shouldInterceptRequest(view, request)
                }
            }
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                val fileName = FileCategoryResolver.resolveFileName(url, contentDisposition, mimeType)
                val cookies = viewModel.getCookiesForUrl(url)
                onSendToDownloader(
                    url,
                    fileName,
                    viewModel.uiState.value.currentUrl,
                    userAgent ?: "",
                    cookies
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    fun navigateTo(raw: String) {
        val resolved = viewModel.resolveInputToUrl(raw)
        if (resolved.isNotBlank()) {
            focusManager.clearFocus()
            showStartPage = false
            webView.loadUrl(resolved)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        // Main WebView or Safari Start Page
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .padding(top = 74.dp, bottom = 92.dp)
        ) {
            if (showStartPage) {
                BrowserStartPage(
                    blockedCount = uiState.blockedCount,
                    adBlockEnabled = uiState.adBlockEnabled,
                    onSelectBookmark = { navigateTo(it) }
                )
            } else {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Top Floating Safari-style Liquid Glass Address Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                hazeState = hazeState,
                shape = CircleShape,
                blurRadius = 24.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (!showStartPage && webView.canGoBack()) {
                                webView.goBack()
                            } else {
                                showStartPage = true
                                addressInput = ""
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (showStartPage) Icons.Rounded.Home else Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (!showStartPage && uiState.canGoForward) {
                        IconButton(
                            onClick = { webView.goForward() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Forward",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Address pill input
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(palette.cardElevated.copy(alpha = 0.72f))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (uiState.currentUrl.startsWith("https://")) {
                                Icons.Rounded.Lock
                            } else {
                                Icons.Rounded.Public
                            },
                            contentDescription = null,
                            tint = if (uiState.currentUrl.startsWith("https://")) palette.green else palette.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        BasicTextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 14.sp
                            ),
                            cursorBrush = SolidColor(palette.blue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { navigateTo(addressInput) }),
                            decorationBox = { inner ->
                                if (addressInput.isEmpty()) {
                                    Text(
                                        text = "Search or enter website",
                                        color = palette.textSecondary,
                                        fontSize = 14.sp
                                    )
                                }
                                inner()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (addressInput.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = palette.textSecondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { addressInput = "" }
                            )
                        }
                    }

                    // AdBlock Shield badge
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (uiState.adBlockEnabled) palette.green.copy(alpha = 0.16f)
                                else palette.segmentedTrack
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "AdBlock",
                            tint = if (uiState.adBlockEnabled) palette.green else palette.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = uiState.blockedCount.toString(),
                            color = if (uiState.adBlockEnabled) palette.green else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Media Sniffer counter pill
                    if (uiState.sniffedMedia.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.blue)
                                .clickable { showSnifferSheet = true }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = "Detected Media",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = uiState.sniffedMedia.size.toString(),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else if (!showStartPage) {
                        IconButton(
                            onClick = { webView.reload() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reload",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.isLoading) {
                LinearProgressIndicator(
                    progress = { (uiState.progress / 100f).coerceIn(0.05f, 1f) },
                    color = palette.blue,
                    trackColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .height(2.5.dp)
                        .clip(CircleShape)
                )
            }
        }
    }

    if (showSnifferSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSnifferSheet = false },
            containerColor = palette.card,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Detected Media (${uiState.sniffedMedia.size})",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    TextButton(onClick = { viewModel.clearSniffed() }) {
                        Text("Clear", color = palette.red)
                    }
                }

                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.sniffedMedia, key = { it.url }) { media ->
                        SniffedMediaRow(
                            media = media,
                            onDownload = {
                                showSnifferSheet = false
                                onSendToDownloader(
                                    media.url,
                                    media.fileName,
                                    media.referer ?: uiState.currentUrl,
                                    media.userAgent ?: "",
                                    viewModel.getCookiesForUrl(media.url)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SniffedMediaRow(
    media: SniffedMedia,
    onDownload: () -> Unit
) {
    val palette = LocalVeloPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardElevated)
            .clickable(onClick = onDownload)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.blue.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = media.type.badge,
                color = palette.blue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = media.fileName,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 14.sp
            )
            Text(
                text = media.url,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp
            )
        }
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = "Download",
            tint = palette.blue
        )
    }
}

@Composable
private fun BrowserStartPage(
    blockedCount: Long,
    adBlockEnabled: Boolean,
    onSelectBookmark: (String) -> Unit
) {
    val palette = LocalVeloPalette.current
    val bookmarks = listOf(
        QuickBookmark("Google", "https://www.google.com", palette.blue),
        QuickBookmark("GitHub", "https://github.com", palette.indigo),
        QuickBookmark("YouTube", "https://m.youtube.com", palette.red),
        QuickBookmark("Internet Archive", "https://archive.org", palette.orange),
        QuickBookmark("SourceForge", "https://sourceforge.net", palette.green),
        QuickBookmark("Wikipedia", "https://en.m.wikipedia.org", palette.aqua)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            text = "Velo Browser",
            style = MaterialTheme.typography.displaySmall,
            color = palette.textPrimary
        )

        // Privacy / AdBlock card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.card)
                .border(0.6.dp, palette.divider, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.green.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = palette.green,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (adBlockEnabled) "AdBlock Shield Active" else "AdBlock Shield Paused",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = "$blockedCount ads & trackers blocked this session • Media Sniffer ready",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        }

        Text(
            text = "Favorites",
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            bookmarks.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { bm ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(palette.card)
                                .border(0.5.dp, palette.divider, RoundedCornerShape(18.dp))
                                .clickable { onSelectBookmark(bm.url) }
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bm.color.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = bm.title.take(1),
                                    color = bm.color,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = bm.title,
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
