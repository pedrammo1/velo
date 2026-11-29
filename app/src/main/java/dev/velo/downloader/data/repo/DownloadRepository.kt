package dev.velo.downloader.data.repo

import dev.velo.downloader.data.db.DownloadDao
import dev.velo.downloader.data.db.DownloadEntity
import dev.velo.downloader.data.db.DownloadStatus
import dev.velo.downloader.data.db.DownloadWithSegments
import dev.velo.downloader.data.db.ExtensionEntity
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.db.SegmentEntity
import dev.velo.downloader.data.prefs.AccentPalette
import dev.velo.downloader.data.prefs.DnsProvider
import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.SearchEngine
import dev.velo.downloader.data.prefs.ThemeMode
import dev.velo.downloader.data.prefs.VeloPreferences
import dev.velo.downloader.data.prefs.VeloSettings
import kotlinx.coroutines.flow.Flow

class DownloadRepository(
    private val dao: DownloadDao,
    private val preferences: VeloPreferences
) {
    val downloadsFlow: Flow<List<DownloadWithSegments>> = dao.observeAllWithSegments()
    val extensionsFlow: Flow<List<ExtensionEntity>> = dao.observeExtensions()
    val settingsFlow: Flow<VeloSettings> = preferences.settingsFlow

    suspend fun getDownload(id: Long): DownloadEntity? = dao.getById(id)

    suspend fun getDownloadWithSegments(id: Long): DownloadWithSegments? = dao.getWithSegments(id)

    suspend fun getByStatuses(statuses: List<DownloadStatus>): List<DownloadEntity> =
        dao.getByStatuses(statuses)

    suspend fun insertDownload(entity: DownloadEntity): Long = dao.insertDownload(entity)

    suspend fun updateDownload(entity: DownloadEntity) = dao.updateDownload(entity)

    suspend fun updateProgress(
        id: Long,
        status: DownloadStatus,
        downloadedBytes: Long,
        speed: Long,
        eta: Long,
        error: String? = null
    ) = dao.updateProgress(id, status, downloadedBytes, speed, eta, error)

    suspend fun updateProbeMetadata(
        id: Long,
        fileName: String,
        mimeType: String?,
        category: FileCategory,
        totalBytes: Long,
        supportsRange: Boolean,
        segmentCount: Int,
        partFilePath: String
    ) = dao.updateProbeMetadata(
        id = id,
        fileName = fileName,
        mimeType = mimeType,
        category = category,
        totalBytes = totalBytes,
        supportsRange = supportsRange,
        segmentCount = segmentCount,
        partFilePath = partFilePath
    )

    suspend fun markCompleted(
        id: Long,
        outputUri: String?,
        downloadedBytes: Long
    ) = dao.markCompleted(
        id = id,
        outputUri = outputUri,
        downloadedBytes = downloadedBytes
    )

    suspend fun updateLinkAndStatus(
        id: Long,
        newUrl: String,
        referer: String?,
        cookie: String?,
        status: DownloadStatus = DownloadStatus.QUEUED
    ) = dao.updateLinkAndStatus(id, newUrl, referer, cookie, status)

    suspend fun updateStatus(id: Long, status: DownloadStatus) = dao.updateStatus(id, status)

    suspend fun updateTotalBytes(id: Long, totalBytes: Long) = dao.updateTotalBytes(id, totalBytes)

    suspend fun updateFileName(id: Long, fileName: String) = dao.updateFileName(id, fileName)

    suspend fun updateServerValidationMetadata(id: Long, etag: String?, lastModified: String?, latencyMs: Long) =
        dao.updateServerValidationMetadata(id, etag, lastModified, latencyMs)

    suspend fun updatePriority(id: Long, priority: Int) = dao.updatePriority(id, priority)

    suspend fun deleteDownload(id: Long) = dao.deleteDownload(id)

    suspend fun getSegments(downloadId: Long): List<SegmentEntity> = dao.getSegments(downloadId)

    suspend fun replaceSegments(downloadId: Long, segments: List<SegmentEntity>) {
        dao.deleteSegmentsForDownload(downloadId)
        dao.insertSegments(segments)
    }

    suspend fun updateSegmentProgress(
        downloadId: Long,
        segmentIndex: Int,
        downloadedBytes: Long,
        isCompleted: Boolean
    ) = dao.updateSegmentProgress(downloadId, segmentIndex, downloadedBytes, isCompleted)

    suspend fun seedDefaultExtensions(defaults: List<ExtensionEntity>) =
        dao.insertExtensionsIgnore(defaults)

    suspend fun getExtension(id: String): ExtensionEntity? = dao.getExtension(id)

    suspend fun upsertExtension(entity: ExtensionEntity) = dao.upsertExtension(entity)

    suspend fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)
    suspend fun setDynamicColor(enabled: Boolean) = preferences.setDynamicColor(enabled)
    suspend fun setAmoledBlack(enabled: Boolean) = preferences.setAmoledBlack(enabled)
    suspend fun setDefaultSegmentCount(count: Int) = preferences.setDefaultSegmentCount(count)
    suspend fun setMaxConcurrentDownloads(count: Int) = preferences.setMaxConcurrentDownloads(count)
    suspend fun setWifiOnly(enabled: Boolean) = preferences.setWifiOnly(enabled)
    suspend fun setSpeedLimitKbps(kbps: Int) = preferences.setSpeedLimitKbps(kbps)
    suspend fun resetDownloadEngineDefaults() = preferences.resetDownloadEngineDefaults()
    suspend fun setClipboardMonitorEnabled(enabled: Boolean) =
        preferences.setClipboardMonitorEnabled(enabled)
    suspend fun setAutoCategorize(enabled: Boolean) = preferences.setAutoCategorize(enabled)

    suspend fun setCustomDownloadFolder(treeUri: String?, label: String?) =
        preferences.setCustomDownloadFolder(treeUri, label)

    suspend fun setSdCardFolder(treeUri: String?, label: String?) =
        preferences.setSdCardFolder(treeUri, label)

    suspend fun setPreferSdCard(prefer: Boolean) = preferences.setPreferSdCard(prefer)

    suspend fun setSearchEngine(engine: SearchEngine) = preferences.setSearchEngine(engine)

    suspend fun setBrowserForceDark(enabled: Boolean) = preferences.setBrowserForceDark(enabled)

    suspend fun setEnabledAdBlockLists(ids: Set<String>) =
        preferences.setEnabledAdBlockLists(ids)

    suspend fun setAdBlockWhitelistedHosts(hosts: Set<String>) =
        preferences.setAdBlockWhitelistedHosts(hosts)

    suspend fun setProxyConfig(enabled: Boolean, type: ProxyType, host: String, port: Int) =
        preferences.setProxyConfig(enabled, type, host, port)

    suspend fun setAccentPalette(palette: AccentPalette) = preferences.setAccentPalette(palette)

    suspend fun setSlowLaneEnabled(enabled: Boolean) = preferences.setSlowLaneEnabled(enabled)

    suspend fun setSlowLaneKbps(kbps: Int) = preferences.setSlowLaneKbps(kbps)

    suspend fun setKeepCpuAwake(enabled: Boolean) = preferences.setKeepCpuAwake(enabled)

    suspend fun setDnsProvider(provider: DnsProvider) = preferences.setDnsProvider(provider)

    suspend fun setStrictDoh(enabled: Boolean) = preferences.setStrictDoh(enabled)
}
