package dev.velo.downloader.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.velo.downloader.ui.browser.BrowserScreen
import dev.velo.downloader.ui.browser.BrowserViewModel
import dev.velo.downloader.ui.downloads.AddDownloadSheet
import dev.velo.downloader.ui.downloads.DownloadsScreen
import dev.velo.downloader.ui.downloads.DownloadsViewModel
import dev.velo.downloader.ui.extensions.ExtensionsScreen
import dev.velo.downloader.ui.extensions.ExtensionsViewModel
import dev.velo.downloader.ui.files.FilesScreen
import dev.velo.downloader.ui.settings.SettingsScreen
import dev.velo.downloader.ui.settings.SettingsViewModel

private enum class VeloTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DOWNLOADS("Queue", Icons.Rounded.DownloadForOffline, Icons.Outlined.DownloadForOffline),
    FILES("Files", Icons.Rounded.Folder, Icons.Outlined.Folder),
    BROWSER("Browser", Icons.Rounded.Public, Icons.Outlined.Public),
    EXTENSIONS("Modules", Icons.Rounded.Extension, Icons.Outlined.Extension),
    SETTINGS("Settings", Icons.Rounded.Tune, Icons.Outlined.Tune)
}

@Composable
fun VeloRootScreen(
    sharedIncomingUrl: String?,
    onConsumedIncomingUrl: () -> Unit,
    downloadsViewModel: DownloadsViewModel = viewModel(),
    browserViewModel: BrowserViewModel = viewModel(),
    extensionsViewModel: ExtensionsViewModel = viewModel(),
    settingsViewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(VeloTab.DOWNLOADS) }
    var showAddSheet by remember { mutableStateOf(false) }
    var isBrowserImmersive by remember { mutableStateOf(false) }

    val downloadsState by downloadsViewModel.uiState.collectAsStateWithLifecycle()
    val addDraft by downloadsViewModel.addDraft.collectAsStateWithLifecycle()
    val browserState by browserViewModel.uiState.collectAsStateWithLifecycle()
    val extensionsState by extensionsViewModel.extensionsState.collectAsStateWithLifecycle()
    val enabledAdBlockLists by extensionsViewModel.enabledAdBlockLists.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.settings.collectAsStateWithLifecycle()

    LaunchedEffect(sharedIncomingUrl) {
        if (!sharedIncomingUrl.isNullOrBlank()) {
            downloadsViewModel.prepareNewDraft(url = sharedIncomingUrl)
            selectedTab = VeloTab.DOWNLOADS
            showAddSheet = true
            onConsumedIncomingUrl()
        }
    }

    val isBrowserActive = selectedTab == VeloTab.BROWSER
    val browserAlpha by animateFloatAsState(
        targetValue = if (isBrowserActive) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "browser_layer_alpha"
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = !(isBrowserActive && isBrowserImmersive),
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                NavigationBar {
                    VeloTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            icon = {
                                val iconVector = if (selected) tab.selectedIcon else tab.unselectedIcon
                                if (tab == VeloTab.DOWNLOADS && downloadsState.activeCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge { Text(downloadsState.activeCount.toString()) }
                                        }
                                    ) {
                                        Icon(iconVector, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(iconVector, contentDescription = tab.label)
                                }
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Kept-alive Browser layer so open tabs & WebViews preserve state across tab switches
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (isBrowserActive) 1f else 0f)
                    .graphicsLayer { alpha = browserAlpha }
            ) {
                BrowserScreen(
                    isActive = isBrowserActive,
                    themeMode = settingsState.themeMode,
                    uiState = browserState,
                    viewModel = browserViewModel,
                    onImmersiveModeChange = { immersive -> isBrowserImmersive = immersive },
                    onSendToDownloader = { url, fileName, referer, userAgent, cookie ->
                        downloadsViewModel.prepareNewDraft(
                            url = url,
                            fileName = fileName,
                            referer = referer,
                            userAgent = userAgent,
                            cookie = cookie
                        )
                        showAddSheet = true
                    }
                )
            }

            if (!isBrowserActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            val forward = targetState.ordinal > initialState.ordinal
                            val slideOffset: (Int) -> Int = { width ->
                                if (forward) width / 8 else -width / 8
                            }
                            (slideInHorizontally(
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                initialOffsetX = slideOffset
                            ) + fadeIn(tween(220))) togetherWith (
                                slideOutHorizontally(
                                    animationSpec = tween(160),
                                    targetOffsetX = { width -> if (forward) -width / 10 else width / 10 }
                                ) + fadeOut(tween(150))
                                )
                        },
                        label = "m3_shared_axis_tabs"
                    ) { tab ->
                        when (tab) {
                            VeloTab.DOWNLOADS -> DownloadsScreen(
                                uiState = downloadsState,
                                onSelectTab = downloadsViewModel::selectTab,
                                onSelectCategory = downloadsViewModel::selectCategory,
                                onPause = downloadsViewModel::pause,
                                onResume = downloadsViewModel::resume,
                                onPauseAll = downloadsViewModel::pauseAll,
                                onResumeAll = downloadsViewModel::resumeAll,
                                onDelete = downloadsViewModel::delete,
                                onRefreshLink = downloadsViewModel::refreshLink,
                                onOpenClipboardUrl = { url ->
                                    downloadsViewModel.prepareNewDraft(url = url)
                                    showAddSheet = true
                                },
                                onDismissClipboard = downloadsViewModel::dismissClipboardBanner,
                                onOpenFile = { item -> downloadsViewModel.openCompletedFile(context, item) },
                                onShareFile = { item -> downloadsViewModel.shareCompletedFile(context, item) },
                                onOpenQuickAdd = {
                                    downloadsViewModel.prepareNewDraft()
                                    showAddSheet = true
                                }
                            )

                            VeloTab.FILES -> FilesScreen(
                                completedItems = downloadsState.completedItems,
                                onOpenFile = { item -> downloadsViewModel.openCompletedFile(context, item) },
                                onOpenWithFile = { item -> downloadsViewModel.openFileWithChooser(context, item) },
                                onShareFile = { item -> downloadsViewModel.shareCompletedFile(context, item) },
                                onShareMultiple = { list -> downloadsViewModel.shareMultipleFiles(context, list) },
                                onRenameFile = { item, newName ->
                                    downloadsViewModel.renameCompletedFile(context, item, newName)
                                },
                                onDeleteFile = downloadsViewModel::delete,
                                onDeleteMultiple = downloadsViewModel::deleteMultiple
                            )

                            VeloTab.EXTENSIONS -> ExtensionsScreen(
                                extensions = extensionsState,
                                enabledAdBlockLists = enabledAdBlockLists,
                                onToggle = extensionsViewModel::toggle,
                                onChannelChange = extensionsViewModel::setChannel,
                                onAutoUpdateChange = extensionsViewModel::setAutoUpdate,
                                onUpdateNow = extensionsViewModel::updateNow,
                                onToggleAdBlockList = extensionsViewModel::toggleAdBlockList
                            )

                            VeloTab.SETTINGS -> SettingsScreen(
                                settings = settingsState,
                                onThemeModeChange = settingsViewModel::setThemeMode,
                                onDynamicColorChange = settingsViewModel::setDynamicColor,
                                onAmoledBlackChange = settingsViewModel::setAmoledBlack,
                                onDefaultSegmentsChange = settingsViewModel::setDefaultSegments,
                                onMaxConcurrentChange = settingsViewModel::setMaxConcurrent,
                                onWifiOnlyChange = settingsViewModel::setWifiOnly,
                                onSpeedLimitChange = settingsViewModel::setSpeedLimitKbps,
                                onClipboardMonitorChange = settingsViewModel::setClipboardMonitor,
                                onAutoCategorizeChange = settingsViewModel::setAutoCategorize,
                                onCustomFolderChange = settingsViewModel::setCustomDownloadFolder,
                                onSdCardFolderChange = settingsViewModel::setSdCardFolder,
                                onPreferSdCardChange = settingsViewModel::setPreferSdCard,
                                onSearchEngineChange = settingsViewModel::setSearchEngine,
                                onBrowserForceDarkChange = settingsViewModel::setBrowserForceDark,
                                onProxyConfigChange = settingsViewModel::setProxyConfig
                            )

                            VeloTab.BROWSER -> Unit
                        }
                    }
                }
            }
        }

        if (showAddSheet) {
            AddDownloadSheet(
                draft = addDraft,
                isYtDlpEnabled = downloadsState.isYtDlpEnabled,
                hasSavedSdFolder = !downloadsState.settings.sdCardTreeUri.isNullOrBlank(),
                onDismiss = { showAddSheet = false },
                onUrlChange = downloadsViewModel::updateDraftUrl,
                onBatchModeChange = downloadsViewModel::setBatchMode,
                onBatchTextChange = downloadsViewModel::updateBatchUrlsText,
                onFileNameChange = downloadsViewModel::updateDraftFileName,
                onSegmentsChange = downloadsViewModel::updateDraftSegments,
                onHeadersChange = downloadsViewModel::updateDraftHeaders,
                onScheduleDelayChange = downloadsViewModel::updateDraftScheduleDelay,
                onProbeUrl = downloadsViewModel::probeDraftUrl,
                onFetchYtDlp = downloadsViewModel::enableAndFetchYtDlp,
                onSelectPreset = downloadsViewModel::selectYtDlpPreset,
                onFolderChange = downloadsViewModel::updateDraftFolder,
                onSelectStorageTarget = downloadsViewModel::selectStorageTarget,
                onStartDownload = {
                    downloadsViewModel.submitDraft {
                        showAddSheet = false
                        selectedTab = VeloTab.DOWNLOADS
                    }
                },
                onStartBatchDownload = {
                    downloadsViewModel.submitBatchDraft {
                        showAddSheet = false
                        selectedTab = VeloTab.DOWNLOADS
                    }
                }
            )
        }
    }
}
