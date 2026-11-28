package dev.velo.downloader.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.chrisbanes.haze.rememberHazeState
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
import dev.velo.downloader.ui.theme.FloatingGlassTabBar
import dev.velo.downloader.ui.theme.LocalRootHazeState
import dev.velo.downloader.ui.theme.VeloNavTab

private object VeloRoutes {
    const val DOWNLOADS = "downloads"
    const val FILES = "files"
    const val BROWSER = "browser"
    const val EXTENSIONS = "extensions"
    const val SETTINGS = "settings"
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
    val hazeState = rememberHazeState()

    var selectedRoute by remember { mutableStateOf(VeloRoutes.DOWNLOADS) }
    var showAddSheet by remember { mutableStateOf(false) }

    val downloadsState by downloadsViewModel.uiState.collectAsStateWithLifecycle()
    val addDraft by downloadsViewModel.addDraft.collectAsStateWithLifecycle()
    val browserState by browserViewModel.uiState.collectAsStateWithLifecycle()
    val extensionsState by extensionsViewModel.extensionsState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.settings.collectAsStateWithLifecycle()

    LaunchedEffect(sharedIncomingUrl) {
        if (!sharedIncomingUrl.isNullOrBlank()) {
            downloadsViewModel.prepareNewDraft(url = sharedIncomingUrl)
            selectedRoute = VeloRoutes.DOWNLOADS
            showAddSheet = true
            onConsumedIncomingUrl()
        }
    }

    val tabs = remember {
        listOf(
            VeloNavTab(VeloRoutes.DOWNLOADS, "Downloads", Icons.Rounded.ArrowCircleDown),
            VeloNavTab(VeloRoutes.FILES, "Files", Icons.Rounded.Folder),
            VeloNavTab(VeloRoutes.BROWSER, "Browser", Icons.Rounded.Public),
            VeloNavTab(VeloRoutes.EXTENSIONS, "Extensions", Icons.Rounded.Extension),
            VeloNavTab(VeloRoutes.SETTINGS, "Settings", Icons.Rounded.Tune)
        )
    }

    val isBrowserActive = selectedRoute == VeloRoutes.BROWSER
    val browserAlpha by animateFloatAsState(
        targetValue = if (isBrowserActive) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "browser_layer_alpha"
    )

    CompositionLocalProvider(LocalRootHazeState provides hazeState) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Kept-alive Browser layer so open tabs & WebViews preserve state across tab switches
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (isBrowserActive) 1f else 0f)
                    .graphicsLayer { alpha = browserAlpha }
            ) {
                BrowserScreen(
                    isActive = isBrowserActive,
                    uiState = browserState,
                    viewModel = browserViewModel,
                    hazeState = hazeState,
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
                        targetState = selectedRoute,
                        transitionSpec = {
                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                .togetherWith(fadeOut(tween(140)))
                        },
                        label = "root_tab_transition"
                    ) { route ->
                        when (route) {
                            VeloRoutes.DOWNLOADS -> DownloadsScreen(
                                uiState = downloadsState,
                                hazeState = hazeState,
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

                            VeloRoutes.FILES -> FilesScreen(
                                completedItems = downloadsState.completedItems,
                                hazeState = hazeState,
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

                            VeloRoutes.EXTENSIONS -> ExtensionsScreen(
                                extensions = extensionsState,
                                hazeState = hazeState,
                                onToggle = extensionsViewModel::toggle,
                                onChannelChange = extensionsViewModel::setChannel,
                                onAutoUpdateChange = extensionsViewModel::setAutoUpdate,
                                onUpdateNow = extensionsViewModel::updateNow
                            )

                            VeloRoutes.SETTINGS -> SettingsScreen(
                                settings = settingsState,
                                hazeState = hazeState,
                                onThemeModeChange = settingsViewModel::setThemeMode,
                                onDefaultSegmentsChange = settingsViewModel::setDefaultSegments,
                                onMaxConcurrentChange = settingsViewModel::setMaxConcurrent,
                                onWifiOnlyChange = settingsViewModel::setWifiOnly,
                                onSpeedLimitChange = settingsViewModel::setSpeedLimitKbps,
                                onClipboardMonitorChange = settingsViewModel::setClipboardMonitor,
                                onAutoCategorizeChange = settingsViewModel::setAutoCategorize,
                                onCustomFolderChange = settingsViewModel::setCustomDownloadFolder,
                                onSdCardFolderChange = settingsViewModel::setSdCardFolder,
                                onPreferSdCardChange = settingsViewModel::setPreferSdCard
                            )
                        }
                    }
                }
            }

            if (!(isBrowserActive && browserState.isTabGridOpen)) {
                FloatingGlassTabBar(
                    tabs = tabs,
                    selectedRoute = selectedRoute,
                    onSelectTab = { selectedRoute = it },
                    onAddClick = {
                        downloadsViewModel.prepareNewDraft()
                        showAddSheet = true
                    },
                    hazeState = hazeState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(5f)
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp)
                )
            }
        }

        if (showAddSheet) {
            AddDownloadSheet(
                draft = addDraft,
                isYtDlpEnabled = downloadsState.isYtDlpEnabled,
                hasSavedSdFolder = !downloadsState.settings.sdCardTreeUri.isNullOrBlank(),
                onDismiss = { showAddSheet = false },
                onUrlChange = downloadsViewModel::updateDraftUrl,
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
                        selectedRoute = VeloRoutes.DOWNLOADS
                    }
                }
            )
        }
    }
}
