package dev.velo.downloader.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import dev.velo.downloader.data.db.DownloadEngineType
import dev.velo.downloader.data.db.DownloadEntity
import dev.velo.downloader.data.db.DownloadStatus
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.data.prefs.buildProxyUriOrNull
import dev.velo.downloader.data.repo.DownloadRepository
import dev.velo.downloader.extensions.ExtensionRegistry
import dev.velo.downloader.extensions.ytdlp.YtDlpExtension
import dev.velo.downloader.extensions.ytdlp.YtDlpProgressParser
import dev.velo.downloader.service.DownloadForegroundService
import dev.velo.downloader.service.ScheduledDownloadWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class DownloadEngineCoordinator(
    private val context: Context,
    private val repository: DownloadRepository,
    private val extensions: ExtensionRegistry,
    val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dispatchMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    val speedLimiter = SpeedLimiter(0L)
    val multiSegmentEngine = MultiSegmentDownloadEngine(okHttpClient, speedLimiter)

    private val _speedHistory = MutableStateFlow<Map<Long, List<Float>>>(emptyMap())
    val speedHistory: StateFlow<Map<Long, List<Float>>> = _speedHistory.asStateFlow()

    @Volatile
    private var currentSettings = VeloSettings()

    init {
        scope.launch {
            repository.settingsFlow.collect { settings ->
                currentSettings = settings
                speedLimiter.limitBytesPerSec = if (settings.speedLimitKbps > 0) {
                    settings.speedLimitKbps * 1024L
                } else {
                    0L
                }
            }
        }
        scope.launch {
            // Reset any dangling active downloads from an abrupt process kill to PAUSED
            val dangling = repository.getByStatuses(
                listOf(DownloadStatus.CONNECTING, DownloadStatus.DOWNLOADING, DownloadStatus.MERGING)
            )
            dangling.forEach { item ->
                repository.updateStatus(item.id, DownloadStatus.PAUSED)
            }
            dispatchQueue()
        }
    }

    suspend fun probeUrl(
        url: String,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null
    ): Result<ProbeResult> = runCatching {
        multiSegmentEngine.probe(url, referer, userAgent, cookie)
    }

    suspend fun enqueueDirectDownload(
        url: String,
        customFileName: String? = null,
        segmentCount: Int? = null,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        scheduledAtMillis: Long? = null,
        targetTreeUri: String? = null
    ): Long {
        val settings = repository.settingsFlow.first()
        val cleanName = customFileName?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { FileCategoryResolver.sanitizeFileName(it) }
            ?: FileCategoryResolver.resolveFileName(url, null, null)
        val category = FileCategoryResolver.categorize(cleanName, null)
        val segments = (segmentCount ?: settings.defaultSegmentCount).coerceIn(1, 16)
        val isScheduled = scheduledAtMillis != null && scheduledAtMillis > System.currentTimeMillis()

        val tempDir = File(context.filesDir, "velo_parts").apply { mkdirs() }
        val partFile = File(tempDir, "dl_${System.currentTimeMillis()}_${cleanName.take(40)}.part")

        val entity = DownloadEntity(
            url = url.trim(),
            fileName = cleanName,
            category = category,
            engineType = DownloadEngineType.MULTI_SEGMENT,
            segmentCount = segments,
            status = if (isScheduled) DownloadStatus.SCHEDULED else DownloadStatus.QUEUED,
            referer = referer?.takeIf { it.isNotBlank() },
            userAgent = userAgent?.takeIf { it.isNotBlank() },
            cookie = cookie?.takeIf { it.isNotBlank() },
            partFilePath = partFile.absolutePath,
            targetTreeUri = targetTreeUri?.takeIf { it.isNotBlank() },
            scheduledAtMillis = scheduledAtMillis
        )
        val id = repository.insertDownload(entity)

        if (isScheduled && scheduledAtMillis != null) {
            ScheduledDownloadWorker.scheduleDownload(
                context = context,
                downloadId = id,
                triggerAtMillis = scheduledAtMillis,
                wifiOnly = settings.wifiOnly
            )
        } else {
            dispatchQueue()
        }
        return id
    }

    suspend fun enqueueYtDlpDownload(
        url: String,
        title: String,
        formatSelector: String,
        audioOnly: Boolean,
        extHint: String,
        thumbnailUrl: String?,
        scheduledAtMillis: Long? = null,
        targetTreeUri: String? = null
    ): Long {
        val settings = repository.settingsFlow.first()
        val safeBase = FileCategoryResolver.sanitizeFileName(title)
        val fileName = if (safeBase.endsWith(".$extHint", ignoreCase = true)) {
            safeBase
        } else {
            "$safeBase.$extHint"
        }
        val category = if (audioOnly) FileCategory.AUDIO else FileCategory.VIDEO
        val isScheduled = scheduledAtMillis != null && scheduledAtMillis > System.currentTimeMillis()
        val tempDir = File(context.filesDir, "ytdlp_tmp_${System.currentTimeMillis()}")

        val entity = DownloadEntity(
            url = url.trim(),
            fileName = fileName,
            mimeType = if (audioOnly) "audio/mpeg" else "video/mp4",
            category = category,
            engineType = DownloadEngineType.YT_DLP,
            ytDlpFormat = "$audioOnly|$formatSelector",
            totalBytes = 10_000L,
            segmentCount = 1,
            supportsRange = false,
            status = if (isScheduled) DownloadStatus.SCHEDULED else DownloadStatus.QUEUED,
            partFilePath = tempDir.absolutePath,
            targetTreeUri = targetTreeUri?.takeIf { it.isNotBlank() },
            thumbnailUrl = thumbnailUrl,
            scheduledAtMillis = scheduledAtMillis
        )
        val id = repository.insertDownload(entity)

        if (isScheduled && scheduledAtMillis != null) {
            ScheduledDownloadWorker.scheduleDownload(
                context = context,
                downloadId = id,
                triggerAtMillis = scheduledAtMillis,
                wifiOnly = settings.wifiOnly
            )
        } else {
            dispatchQueue()
        }
        return id
    }

    fun pause(id: Long) {
        scope.launch {
            activeJobs.remove(id)?.cancel()
            val entity = repository.getDownload(id) ?: return@launch
            if (entity.engineType == DownloadEngineType.YT_DLP) {
                extensions.ytDlp.cancel(ytDlpProcessId(id))
            }
            if (entity.status != DownloadStatus.COMPLETED) {
                repository.updateStatus(id, DownloadStatus.PAUSED)
            }
            clearSpeedHistory(id)
            dispatchQueue()
        }
    }

    fun resume(id: Long) {
        scope.launch {
            val entity = repository.getDownload(id) ?: return@launch
            if (entity.status != DownloadStatus.COMPLETED) {
                repository.updateProgress(
                    id = id,
                    status = DownloadStatus.QUEUED,
                    downloadedBytes = entity.downloadedBytes,
                    speed = 0L,
                    eta = -1L,
                    error = null
                )
                dispatchQueue()
            }
        }
    }

    fun cancel(id: Long) {
        scope.launch {
            activeJobs.remove(id)?.cancel()
            val entity = repository.getDownload(id)
            if (entity?.engineType == DownloadEngineType.YT_DLP) {
                extensions.ytDlp.cancel(ytDlpProcessId(id))
            }
            repository.updateStatus(id, DownloadStatus.CANCELED)
            clearSpeedHistory(id)
            dispatchQueue()
        }
    }

    fun delete(id: Long, deleteOutputFile: Boolean) {
        scope.launch {
            activeJobs.remove(id)?.cancel()
            val entity = repository.getDownload(id)
            if (entity != null) {
                if (entity.engineType == DownloadEngineType.YT_DLP) {
                    extensions.ytDlp.cancel(ytDlpProcessId(id))
                }
                val part = File(entity.partFilePath)
                if (part.exists()) {
                    if (part.isDirectory) part.deleteRecursively() else part.delete()
                }
                if (deleteOutputFile && !entity.outputUri.isNullOrBlank()) {
                    runCatching {
                        context.contentResolver.delete(Uri.parse(entity.outputUri), null, null)
                    }
                }
            }
            repository.deleteDownload(id)
            clearSpeedHistory(id)
            dispatchQueue()
        }
    }

    fun refreshLink(id: Long, newUrl: String, referer: String? = null, cookie: String? = null) {
        scope.launch {
            activeJobs.remove(id)?.cancel()
            repository.updateLinkAndStatus(
                id = id,
                newUrl = newUrl.trim(),
                referer = referer?.takeIf { it.isNotBlank() },
                cookie = cookie?.takeIf { it.isNotBlank() },
                status = DownloadStatus.QUEUED
            )
            dispatchQueue()
        }
    }

    fun pauseAll() {
        scope.launch {
            val ids = activeJobs.keys.toList()
            ids.forEach { id ->
                activeJobs.remove(id)?.cancel()
                val entity = repository.getDownload(id)
                if (entity?.engineType == DownloadEngineType.YT_DLP) {
                    extensions.ytDlp.cancel(ytDlpProcessId(id))
                }
                repository.updateStatus(id, DownloadStatus.PAUSED)
                clearSpeedHistory(id)
            }
            val queued = repository.getByStatuses(listOf(DownloadStatus.QUEUED))
            queued.forEach { repository.updateStatus(it.id, DownloadStatus.PAUSED) }
            syncForegroundService()
        }
    }

    fun resumeAll() {
        scope.launch {
            val paused = repository.getByStatuses(listOf(DownloadStatus.PAUSED, DownloadStatus.FAILED))
            paused.forEach {
                repository.updateProgress(
                    id = it.id,
                    status = DownloadStatus.QUEUED,
                    downloadedBytes = it.downloadedBytes,
                    speed = 0L,
                    eta = -1L,
                    error = null
                )
            }
            dispatchQueue()
        }
    }

    suspend fun triggerScheduledDownload(downloadId: Long) {
        val entity = repository.getDownload(downloadId) ?: return
        if (entity.status == DownloadStatus.SCHEDULED) {
            repository.updateStatus(downloadId, DownloadStatus.QUEUED)
            dispatchQueue()
        }
    }

    suspend fun dispatchQueue() {
        dispatchMutex.withLock {
            val settings = repository.settingsFlow.first()
            currentSettings = settings

            if (settings.wifiOnly && !isOnUnmeteredWifi()) {
                syncForegroundService()
                return
            }

            val availableSlots = (settings.maxConcurrentDownloads - activeJobs.size).coerceAtLeast(0)
            if (availableSlots > 0) {
                val queued = repository.getByStatuses(listOf(DownloadStatus.QUEUED))
                queued.take(availableSlots).forEach { entity ->
                    if (!activeJobs.containsKey(entity.id)) {
                        val job = scope.launch { runDownload(entity.id) }
                        activeJobs[entity.id] = job
                    }
                }
            }
            syncForegroundService()
        }
    }

    private suspend fun runDownload(downloadId: Long) {
        try {
            val entity = repository.getDownload(downloadId) ?: return
            when (entity.engineType) {
                DownloadEngineType.MULTI_SEGMENT -> runMultiSegment(entity)
                DownloadEngineType.YT_DLP -> runYtDlp(entity)
            }
        } catch (_: CancellationException) {
            // Pause/Cancel handled explicitly by caller
        } catch (e: Exception) {
            val current = repository.getDownload(downloadId)
            if (current != null &&
                current.status != DownloadStatus.PAUSED &&
                current.status != DownloadStatus.CANCELED
            ) {
                repository.updateProgress(
                    id = downloadId,
                    status = DownloadStatus.FAILED,
                    downloadedBytes = current.downloadedBytes,
                    speed = 0L,
                    eta = -1L,
                    error = e.message ?: "Download failed"
                )
            }
        } finally {
            activeJobs.remove(downloadId)
            clearSpeedHistory(downloadId)
            dispatchQueue()
        }
    }

    private suspend fun runMultiSegment(initial: DownloadEntity) {
        repository.updateProgress(
            id = initial.id,
            status = DownloadStatus.CONNECTING,
            downloadedBytes = initial.downloadedBytes,
            speed = 0L,
            eta = -1L
        )
        syncForegroundService()

        var entity = initial
        var segments = repository.getSegments(entity.id)

        if (segments.isEmpty()) {
            val probe = multiSegmentEngine.probe(
                url = entity.url,
                referer = entity.referer,
                userAgent = entity.userAgent,
                cookie = entity.cookie
            )
            val resolvedName = if (entity.fileName.startsWith("velo_download") ||
                !entity.fileName.contains('.')
            ) {
                probe.fileName
            } else {
                entity.fileName
            }
            val resolvedCategory = FileCategoryResolver.categorize(resolvedName, probe.mimeType)
            segments = multiSegmentEngine.calculateSegments(
                downloadId = entity.id,
                totalBytes = probe.totalBytes,
                requestedSegments = entity.segmentCount,
                supportsRange = probe.supportsRange
            )
            repository.updateProbeMetadata(
                id = entity.id,
                fileName = resolvedName,
                mimeType = probe.mimeType,
                category = resolvedCategory,
                totalBytes = probe.totalBytes,
                supportsRange = probe.supportsRange,
                segmentCount = segments.size,
                partFilePath = entity.partFilePath
            )
            repository.replaceSegments(entity.id, segments)
            entity = repository.getDownload(entity.id) ?: entity
        }

        val partFile = File(entity.partFilePath)
        var lastSegmentPersistTime = 0L

        multiSegmentEngine.download(
            url = entity.url,
            partFile = partFile,
            totalBytes = entity.totalBytes,
            segments = segments,
            referer = entity.referer,
            userAgent = entity.userAgent,
            cookie = entity.cookie
        ) { progress ->
            appendSpeedSample(entity.id, progress.speedBytesPerSec.toFloat())
            repository.updateProgress(
                id = entity.id,
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = progress.downloadedBytes,
                speed = progress.speedBytesPerSec,
                eta = progress.etaSeconds
            )
            val now = System.currentTimeMillis()
            if (now - lastSegmentPersistTime > 900L || progress.segments.all { it.isCompleted }) {
                lastSegmentPersistTime = now
                progress.segments.forEach { snap ->
                    repository.updateSegmentProgress(
                        downloadId = entity.id,
                        segmentIndex = snap.segmentIndex,
                        downloadedBytes = snap.downloadedBytes,
                        isCompleted = snap.isCompleted
                    )
                }
            }
        }

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.MERGING,
            downloadedBytes = partFile.length(),
            speed = 0L,
            eta = 0L
        )

        val settings = currentSettings
        val uriString = MediaStoreExporter.exportToDownloads(
            context = context,
            sourceFile = partFile,
            fileName = entity.fileName,
            mimeType = entity.mimeType,
            category = entity.category,
            autoCategorize = settings.autoCategorize,
            baseFolder = settings.defaultDownloadFolder,
            customTreeUri = entity.targetTreeUri ?: settings.customDownloadTreeUri
        )
        val completedBytes = if (entity.totalBytes > 0L) entity.totalBytes else partFile.length()
        repository.markCompleted(
            id = entity.id,
            outputUri = uriString,
            downloadedBytes = completedBytes
        )
        DownloadForegroundService.notifyCompleted(context, entity.id, entity.fileName, completedBytes)
    }

    private suspend fun runYtDlp(entity: DownloadEntity) {
        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.CONNECTING,
            downloadedBytes = 0L,
            speed = 0L,
            eta = -1L
        )
        syncForegroundService()

        val parts = entity.ytDlpFormat?.split("|", limit = 2)
        val audioOnly = parts?.getOrNull(0)?.toBooleanStrictOrNull() ?: false
        val formatSelector = parts?.getOrNull(1) ?: YtDlpExtension.DEFAULT_PRESETS.first().formatSelector
        val tempDir = File(entity.partFilePath)
        val baseName = entity.fileName.substringBeforeLast('.')

        var lastProgressEmit = 0L
        var knownParsedTotal = -1L
        val proxyUrl = currentSettings.buildProxyUriOrNull()
        val result = extensions.ytDlp.download(
            context = context,
            url = entity.url,
            formatSelector = formatSelector,
            audioOnly = audioOnly,
            outputDir = tempDir,
            outputBaseName = baseName,
            processId = ytDlpProcessId(entity.id),
            proxyUrl = proxyUrl
        ) { progressPercent, etaSeconds, line ->
            val now = System.currentTimeMillis()
            if (now - lastProgressEmit > 400L) {
                lastProgressEmit = now
                val stats = YtDlpProgressParser.parse(progressPercent, etaSeconds, line)
                if (stats.speedBytesPerSec > 0L) {
                    appendSpeedSample(entity.id, stats.speedBytesPerSec.toFloat())
                }
                scope.launch {
                    if (stats.totalBytes > 0L && stats.totalBytes != knownParsedTotal) {
                        knownParsedTotal = stats.totalBytes
                        repository.updateTotalBytes(entity.id, stats.totalBytes)
                    }
                    repository.updateProgress(
                        id = entity.id,
                        status = DownloadStatus.DOWNLOADING,
                        downloadedBytes = stats.downloadedBytes,
                        speed = stats.speedBytesPerSec,
                        eta = stats.etaSeconds
                    )
                }
            }
        }

        val producedFile = result.getOrThrow()
        val finalSize = producedFile.length()
        val finalName = producedFile.name
        val category = FileCategoryResolver.categorize(finalName, entity.mimeType)

        repository.updateProbeMetadata(
            id = entity.id,
            fileName = finalName,
            mimeType = entity.mimeType,
            category = category,
            totalBytes = finalSize,
            supportsRange = false,
            segmentCount = 1,
            partFilePath = entity.partFilePath
        )

        repository.updateProgress(
            id = entity.id,
            status = DownloadStatus.MERGING,
            downloadedBytes = finalSize,
            speed = 0L,
            eta = 0L
        )

        val settings = currentSettings
        val outputUri = MediaStoreExporter.exportToDownloads(
            context = context,
            sourceFile = producedFile,
            fileName = finalName,
            mimeType = entity.mimeType,
            category = category,
            autoCategorize = settings.autoCategorize,
            baseFolder = settings.defaultDownloadFolder,
            customTreeUri = entity.targetTreeUri ?: settings.customDownloadTreeUri
        )
        tempDir.deleteRecursively()

        repository.markCompleted(
            id = entity.id,
            outputUri = outputUri,
            downloadedBytes = finalSize
        )
        DownloadForegroundService.notifyCompleted(context, entity.id, finalName, finalSize)
    }

    private fun ytDlpProcessId(downloadId: Long): String = "velo_ytdlp_$downloadId"

    private fun appendSpeedSample(downloadId: Long, speedBytesPerSec: Float) {
        val current = _speedHistory.value[downloadId].orEmpty()
        val updated = (current + speedBytesPerSec).takeLast(30)
        _speedHistory.value = _speedHistory.value + (downloadId to updated)
    }

    private fun clearSpeedHistory(downloadId: Long) {
        _speedHistory.value = _speedHistory.value - downloadId
    }

    private fun isOnUnmeteredWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun syncForegroundService() {
        if (activeJobs.isNotEmpty()) {
            DownloadForegroundService.start(context)
        }
    }
}
