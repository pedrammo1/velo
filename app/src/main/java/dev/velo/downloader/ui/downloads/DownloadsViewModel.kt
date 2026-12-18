package dev.velo.downloader.ui.downloads

import dev.velo.downloader.BuildConfig
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.velo.downloader.VeloApp
import dev.velo.downloader.data.db.DownloadStatus
import dev.velo.downloader.data.db.DownloadWithSegments
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.data.prefs.buildProxyUriOrNull
import dev.velo.downloader.engine.ConnectionLaneSnapshot
import dev.velo.downloader.engine.FileActionHelper
import dev.velo.downloader.engine.FileCategoryResolver
import dev.velo.downloader.engine.ProbeResult
import dev.velo.downloader.extensions.ExtensionIds
import dev.velo.downloader.extensions.ytdlp.ExtractedMediaInfo
import dev.velo.downloader.extensions.ytdlp.YtDlpSupport
import dev.velo.downloader.extensions.ytdlp.YtDlpFormatPreset
import dev.velo.downloader.ui.common.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DownloadTabFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    DONE("Done"),
    QUEUED("Queued")
}

enum class StorageTarget {
    INTERNAL,
    SD_CARD
}

data class AddSheetDraft(
    val url: String = "",
    val isBatchMode: Boolean = false,
    val batchUrlsText: String = "",
    val customFileName: String = "",
    val segmentCount: Int = 8,
    val referer: String = "",
    val userAgent: String = "",
    val cookie: String = "",
    val expectedChecksum: String = "",
    val scheduleDelayMinutes: Int = 0,
    val isProbing: Boolean = false,
    val probeResult: ProbeResult? = null,
    val probeError: String? = null,
    val isLikelyMediaSite: Boolean = false,
    val isExtractingYtDlp: Boolean = false,
    val ytDlpInfo: ExtractedMediaInfo? = null,
    val selectedPreset: YtDlpFormatPreset? = null,
    val ytDlpError: String? = null,
    val storageTarget: StorageTarget = StorageTarget.INTERNAL,
    val customTreeUri: String? = null,
    val customFolderLabel: String? = null
)

data class DownloadsUiState(
    val items: List<DownloadWithSegments> = emptyList(),
    val completedItems: List<DownloadWithSegments> = emptyList(),
    val speedHistory: Map<Long, List<Float>> = emptyMap(),
    val liveLanes: Map<Long, List<ConnectionLaneSnapshot>> = emptyMap(),
    val selectedTab: DownloadTabFilter = DownloadTabFilter.ALL,
    val selectedCategory: FileCategory? = null,
    val searchQuery: String = "",
    val totalActiveSpeed: Long = 0L,
    val overallActiveProgress: Float = 0f,
    val activeCount: Int = 0,
    val clipboardUrl: String? = null,
    val isYtDlpEnabled: Boolean = false,
    val settings: VeloSettings = VeloSettings()
)

class DownloadsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VeloApp
    private val repo = app.repository
    private val coordinator = app.coordinator
    private val extensions = app.extensions

    private val selectedTab = MutableStateFlow(DownloadTabFilter.ALL)
    private val selectedCategory = MutableStateFlow<FileCategory?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val clipboardUrl = MutableStateFlow<String?>(null)
    private val dismissedClipboardUrls = mutableSetOf<String>()

    private val _addDraft = MutableStateFlow(AddSheetDraft())
    val addDraft: StateFlow<AddSheetDraft> = _addDraft.asStateFlow()

    val uiState: StateFlow<DownloadsUiState> = combine(
        combine(
            repo.downloadsFlow,
            coordinator.speedHistory,
            coordinator.liveLanes,
            selectedTab,
            selectedCategory
        ) { allDownloads, speeds, lanes, tab, cat ->
            Quint(allDownloads, speeds, lanes, tab, cat)
        },
        combine(
            searchQueryFlow,
            clipboardUrl,
            extensions.extensionsFlow,
            repo.settingsFlow
        ) { query, clip, extStates, settings ->
            Quad(query, clip, extStates, settings)
        }
    ) { left, right ->
        val (allDownloads, speeds, lanes, tab, cat) = left
        val (query, clip, extStates, settings) = right

        val ytDlpEnabled = extStates.firstOrNull { it.descriptor.id == ExtensionIds.YT_DLP }
            ?.entity?.enabled ?: false

        val cleanQuery = query.trim().lowercase()
        val filtered = allDownloads.filter { item ->
            val dl = item.download
            val tabMatch = when (tab) {
                DownloadTabFilter.ALL -> true
                DownloadTabFilter.ACTIVE -> dl.isActive || dl.status == DownloadStatus.PAUSED
                DownloadTabFilter.DONE -> dl.status == DownloadStatus.COMPLETED
                DownloadTabFilter.QUEUED -> dl.status == DownloadStatus.QUEUED ||
                    dl.status == DownloadStatus.SCHEDULED ||
                    dl.status == DownloadStatus.FAILED
            }
            val catMatch = cat == null || dl.category == cat
            val qMatch = cleanQuery.isEmpty() || dl.fileName.lowercase().contains(cleanQuery)
            tabMatch && catMatch && qMatch
        }

        val activeList = allDownloads.map { it.download }.filter { it.isActive }
        val knownTotals = activeList.filter { it.totalBytes > 0L }
        val overallProgress = if (knownTotals.isNotEmpty()) {
            val totalSum = knownTotals.sumOf { it.totalBytes }.coerceAtLeast(1L)
            val doneSum = knownTotals.sumOf { it.downloadedBytes }
            (doneSum.toFloat() / totalSum.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val completedList = allDownloads.filter { it.download.status == DownloadStatus.COMPLETED }
        DownloadsUiState(
            items = filtered,
            completedItems = completedList,
            speedHistory = speeds,
            liveLanes = lanes,
            selectedTab = tab,
            selectedCategory = cat,
            searchQuery = query,
            totalActiveSpeed = activeList.sumOf { it.speedBytesPerSec },
            overallActiveProgress = overallProgress,
            activeCount = activeList.size,
            clipboardUrl = if (settings.clipboardMonitorEnabled) clip else null,
            isYtDlpEnabled = ytDlpEnabled,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DownloadsUiState()
    )

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
    private data class Quint<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

    fun selectTab(tab: DownloadTabFilter) {
        selectedTab.value = tab
    }

    fun selectCategory(category: FileCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleSlowLane() = coordinator.toggleSlowLane()

    fun setPriority(id: Long, priority: Int) = coordinator.setPriority(id, priority)

    fun onClipboardUrlDetected(url: String) {
        if (url !in dismissedClipboardUrls) {
            clipboardUrl.value = url
        }
    }

    fun dismissClipboardBanner() {
        clipboardUrl.value?.let { dismissedClipboardUrls.add(it) }
        clipboardUrl.value = null
    }

    fun prepareNewDraft(
        url: String = "",
        fileName: String = "",
        referer: String = "",
        userAgent: String = "",
        cookie: String = ""
    ) {
        val trimmed = url.trim()
        val currentSettings = uiState.value.settings
        val useSd = currentSettings.preferSdCard && !currentSettings.sdCardTreeUri.isNullOrBlank()
        _addDraft.value = AddSheetDraft(
            url = trimmed,
            customFileName = fileName,
            segmentCount = currentSettings.defaultSegmentCount,
            referer = referer,
            userAgent = userAgent,
            cookie = cookie,
            isLikelyMediaSite = YtDlpSupport.isLikelyMediaSiteUrl(trimmed),
            storageTarget = if (useSd) StorageTarget.SD_CARD else StorageTarget.INTERNAL,
            customTreeUri = if (useSd) currentSettings.sdCardTreeUri else currentSettings.customDownloadTreeUri,
            customFolderLabel = if (useSd) currentSettings.sdCardFolderLabel else currentSettings.customDownloadFolderLabel
        )
        if (trimmed.startsWith("http", ignoreCase = true) && !YtDlpSupport.isLikelyMediaSiteUrl(trimmed)) {
            probeDraftUrl()
        }
    }

    fun updateDraftUrl(url: String) {
        val trimmed = url.trim()
        _addDraft.value = _addDraft.value.copy(
            url = url,
            probeResult = null,
            probeError = null,
            ytDlpInfo = null,
            selectedPreset = null,
            ytDlpError = null,
            isLikelyMediaSite = YtDlpSupport.isLikelyMediaSiteUrl(trimmed)
        )
    }

    fun setBatchMode(enabled: Boolean) {
        _addDraft.value = _addDraft.value.copy(isBatchMode = enabled)
    }

    fun updateBatchUrlsText(text: String) {
        _addDraft.value = _addDraft.value.copy(batchUrlsText = text)
    }

    fun updateDraftFileName(name: String) {
        _addDraft.value = _addDraft.value.copy(customFileName = name)
    }

    fun updateDraftSegments(count: Int) {
        _addDraft.value = _addDraft.value.copy(segmentCount = count.coerceIn(1, 16))
    }

    fun updateDraftHeaders(referer: String, userAgent: String, cookie: String) {
        _addDraft.value = _addDraft.value.copy(
            referer = referer,
            userAgent = userAgent,
            cookie = cookie
        )
    }

    fun updateDraftChecksum(checksum: String) {
        _addDraft.value = _addDraft.value.copy(expectedChecksum = checksum)
    }

    fun updateDraftScheduleDelay(minutes: Int) {
        _addDraft.value = _addDraft.value.copy(scheduleDelayMinutes = minutes)
    }

    fun updateDraftFolder(treeUri: String?, label: String?) {
        _addDraft.value = _addDraft.value.copy(
            customTreeUri = treeUri,
            customFolderLabel = label
        )
    }

    fun selectStorageTarget(target: StorageTarget, sdUri: String? = null, sdLabel: String? = null) {
        val currentSettings = uiState.value.settings
        if (target == StorageTarget.INTERNAL) {
            _addDraft.value = _addDraft.value.copy(
                storageTarget = StorageTarget.INTERNAL,
                customTreeUri = currentSettings.customDownloadTreeUri,
                customFolderLabel = currentSettings.customDownloadFolderLabel
            )
        } else {
            val resolvedUri = sdUri ?: currentSettings.sdCardTreeUri
            val resolvedLabel = sdLabel ?: currentSettings.sdCardFolderLabel
            if (!sdUri.isNullOrBlank()) {
                viewModelScope.launch { repo.setSdCardFolder(sdUri, resolvedLabel) }
            }
            _addDraft.value = _addDraft.value.copy(
                storageTarget = StorageTarget.SD_CARD,
                customTreeUri = resolvedUri,
                customFolderLabel = resolvedLabel ?: "Select SD Card folder"
            )
        }
    }

    fun selectYtDlpPreset(preset: YtDlpFormatPreset) {
        _addDraft.value = _addDraft.value.copy(selectedPreset = preset)
    }

    fun probeDraftUrl() {
        val draft = _addDraft.value
        val cleanUrl = draft.url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            _addDraft.value = draft.copy(probeError = "Enter a valid http:// or https:// URL")
            return
        }
        viewModelScope.launch {
            _addDraft.value = _addDraft.value.copy(isProbing = true, probeError = null)
            coordinator.probeUrl(
                url = cleanUrl,
                referer = draft.referer.ifBlank { null },
                userAgent = draft.userAgent.ifBlank { null },
                cookie = draft.cookie.ifBlank { null }
            ).onSuccess { result ->
                _addDraft.value = _addDraft.value.copy(
                    isProbing = false,
                    probeResult = result,
                    customFileName = _addDraft.value.customFileName.ifBlank { result.fileName }
                )
            }.onFailure { err ->
                _addDraft.value = _addDraft.value.copy(
                    isProbing = false,
                    probeError = err.message ?: "Could not inspect link"
                )
            }
        }
    }

    fun enableAndFetchYtDlp() {
        val current = _addDraft.value
        if (!BuildConfig.ENABLE_YTDLP) {
            _addDraft.value = _addDraft.value.copy(ytDlpError = "yt-dlp is not included in this build")
            return
        }
        if (current.isExtractingYtDlp) return
        val cleanUrl = current.url.trim()
        if (!cleanUrl.startsWith("http")) return
        viewModelScope.launch {
            _addDraft.value = _addDraft.value.copy(
                isExtractingYtDlp = true,
                ytDlpError = null
            )
            if (!extensions.isEnabled(ExtensionIds.YT_DLP)) {
                extensions.toggleExtension(ExtensionIds.YT_DLP, true)
            }
            val proxyUrl = uiState.value.settings.buildProxyUriOrNull()
            extensions.ytDlp.extractMediaInfo(
                context = app,
                url = cleanUrl,
                proxyUrl = proxyUrl,
                referer = current.referer.ifBlank { null },
                userAgent = current.userAgent.ifBlank { null },
                cookie = current.cookie.ifBlank { null }
            )
                .onSuccess { info ->
                    _addDraft.value = _addDraft.value.copy(
                        isExtractingYtDlp = false,
                        ytDlpInfo = info,
                        selectedPreset = info.presets.firstOrNull(),
                        customFileName = info.title
                    )
                }
                .onFailure { err ->
                    _addDraft.value = _addDraft.value.copy(
                        isExtractingYtDlp = false,
                        ytDlpError = err.message ?: "Failed to extract video info"
                    )
                }
        }
    }

    fun submitDraft(onDone: () -> Unit) {
        val draft = _addDraft.value
        val cleanUrl = draft.url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) return

        val scheduledAt = if (draft.scheduleDelayMinutes > 0) {
            System.currentTimeMillis() + draft.scheduleDelayMinutes * 60_000L
        } else {
            null
        }

        viewModelScope.launch {
            val ytInfo = draft.ytDlpInfo
            val preset = draft.selectedPreset
            if (ytInfo != null && preset != null) {
                if (!extensions.isEnabled(ExtensionIds.YT_DLP)) {
                    extensions.toggleExtension(ExtensionIds.YT_DLP, true)
                }
                coordinator.enqueueYtDlpDownload(
                    url = cleanUrl,
                    title = draft.customFileName.ifBlank { ytInfo.title },
                    formatSelector = preset.formatSelector,
                    audioOnly = preset.audioOnly,
                    extHint = preset.extHint,
                    thumbnailUrl = ytInfo.thumbnailUrl,
                    referer = draft.referer,
                    userAgent = draft.userAgent,
                    cookie = draft.cookie,
                    scheduledAtMillis = scheduledAt,
                    targetTreeUri = draft.customTreeUri
                )
            } else if (draft.isLikelyMediaSite && BuildConfig.ENABLE_YTDLP) {
                // Auto-enable unified yt-dlp + FFmpeg pack smoothly for media sites
                if (!extensions.isEnabled(ExtensionIds.YT_DLP)) {
                    extensions.toggleExtension(ExtensionIds.YT_DLP, true)
                }
                val defaultPreset = YtDlpSupport.DEFAULT_PRESETS.first()
                coordinator.enqueueYtDlpDownload(
                    url = cleanUrl,
                    title = draft.customFileName.ifBlank { "Velo Media" },
                    formatSelector = defaultPreset.formatSelector,
                    audioOnly = defaultPreset.audioOnly,
                    extHint = defaultPreset.extHint,
                    thumbnailUrl = null,
                    referer = draft.referer,
                    userAgent = draft.userAgent,
                    cookie = draft.cookie,
                    scheduledAtMillis = scheduledAt,
                    targetTreeUri = draft.customTreeUri
                )
            } else {
                coordinator.enqueueDirectDownload(
                    url = cleanUrl,
                    customFileName = draft.customFileName.ifBlank { draft.probeResult?.fileName },
                    segmentCount = draft.segmentCount,
                    referer = draft.referer,
                    userAgent = draft.userAgent,
                    cookie = draft.cookie,
                    expectedChecksum = draft.expectedChecksum,
                    scheduledAtMillis = scheduledAt,
                    targetTreeUri = draft.customTreeUri
                )
            }
            dismissClipboardBanner()
            onDone()
        }
    }

    fun submitBatchDraft(onDone: () -> Unit) {
        val draft = _addDraft.value
        val urls = Formatters.extractAllHttpUrls(draft.batchUrlsText)
        if (urls.isEmpty()) return

        val scheduledAt = if (draft.scheduleDelayMinutes > 0) {
            System.currentTimeMillis() + draft.scheduleDelayMinutes * 60_000L
        } else {
            null
        }

        viewModelScope.launch {
            val ytDlpActive = extensions.isEnabled(ExtensionIds.YT_DLP)
            val defaultPreset = YtDlpSupport.DEFAULT_PRESETS.first()
            urls.forEach { url ->
                if (ytDlpActive && YtDlpSupport.isLikelyMediaSiteUrl(url)) {
                    coordinator.enqueueYtDlpDownload(
                        url = url,
                        title = "Velo Media",
                        formatSelector = defaultPreset.formatSelector,
                        audioOnly = defaultPreset.audioOnly,
                        extHint = defaultPreset.extHint,
                        thumbnailUrl = null,
                        scheduledAtMillis = scheduledAt,
                        targetTreeUri = draft.customTreeUri
                    )
                } else {
                    coordinator.enqueueDirectDownload(
                        url = url,
                        customFileName = null,
                        segmentCount = draft.segmentCount,
                        referer = draft.referer,
                        userAgent = draft.userAgent,
                        cookie = draft.cookie,
                        scheduledAtMillis = scheduledAt,
                        targetTreeUri = draft.customTreeUri
                    )
                }
            }
            dismissClipboardBanner()
            onDone()
        }
    }

    fun pause(id: Long) = coordinator.pause(id)
    fun resume(id: Long) = coordinator.resume(id)
    fun cancel(id: Long) = coordinator.cancel(id)
    fun delete(id: Long, deleteOutputFile: Boolean) = coordinator.delete(id, deleteOutputFile)
    fun pauseAll() = coordinator.pauseAll()
    fun resumeAll() = coordinator.resumeAll()

    fun refreshLink(id: Long, newUrl: String, referer: String? = null, cookie: String? = null) {
        coordinator.refreshLink(id, newUrl, referer, cookie)
    }

    fun openCompletedFile(context: Context, item: DownloadWithSegments) {
        FileActionHelper.openFile(
            context = context,
            uriString = item.download.outputUri,
            fileName = item.download.fileName,
            storedMime = item.download.mimeType,
            forceChooser = false
        )
    }

    fun openCompletedFileById(context: Context, downloadId: Long) {
        viewModelScope.launch {
            val dl = repo.getDownload(downloadId) ?: return@launch
            FileActionHelper.openFile(
                context = context,
                uriString = dl.outputUri,
                fileName = dl.fileName,
                storedMime = dl.mimeType,
                forceChooser = false
            )
        }
    }

    fun openFileWithChooser(context: Context, item: DownloadWithSegments) {
        FileActionHelper.openFile(
            context = context,
            uriString = item.download.outputUri,
            fileName = item.download.fileName,
            storedMime = item.download.mimeType,
            forceChooser = true
        )
    }

    fun shareCompletedFile(context: Context, item: DownloadWithSegments) {
        FileActionHelper.shareFiles(context, listOf(item.download))
    }

    fun shareMultipleFiles(context: Context, items: List<DownloadWithSegments>) {
        FileActionHelper.shareFiles(context, items.map { it.download })
    }

    fun deleteMultiple(ids: List<Long>, deleteOutputFiles: Boolean) {
        ids.forEach { coordinator.delete(it, deleteOutputFiles) }
    }

    fun renameCompletedFile(context: Context, item: DownloadWithSegments, newName: String) {
        val sanitized = FileCategoryResolver.sanitizeFileName(newName)
        if (sanitized.isBlank()) return
        viewModelScope.launch {
            val renamed = FileActionHelper.renameFile(context, item.download.outputUri, sanitized)
            if (renamed) {
                repo.updateFileName(item.download.id, sanitized)
            }
        }
    }
}
