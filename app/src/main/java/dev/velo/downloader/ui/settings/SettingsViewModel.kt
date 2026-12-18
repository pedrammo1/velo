package dev.velo.downloader.ui.settings

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.velo.downloader.BuildConfig
import dev.velo.downloader.VeloApp
import dev.velo.downloader.data.prefs.AccentPalette
import dev.velo.downloader.data.prefs.DnsProvider
import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.SearchEngine
import dev.velo.downloader.data.prefs.ThemeMode
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.engine.AppUpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val currentVersion: String) : AppUpdateUiState
    data class Downloading(
        val versionTag: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateUiState
    data class ReadyToInstall(val versionTag: String, val apkFile: File) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VeloApp
    private val repo = app.repository

    val settings: StateFlow<VeloSettings> = repo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VeloSettings()
    )

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { repo.setDynamicColor(enabled) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { repo.setAmoledBlack(enabled) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { repo.setAccentPalette(palette) }
    }

    fun setDefaultSegments(count: Int) {
        viewModelScope.launch { repo.setDefaultSegmentCount(count) }
    }

    fun setMaxConcurrent(count: Int) {
        viewModelScope.launch { repo.setMaxConcurrentDownloads(count) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { repo.setWifiOnly(enabled) }
    }

    fun setSpeedLimitKbps(kbps: Int) {
        viewModelScope.launch { repo.setSpeedLimitKbps(kbps) }
    }

    fun setSlowLaneKbps(kbps: Int) {
        viewModelScope.launch { repo.setSlowLaneKbps(kbps) }
    }

    fun setKeepCpuAwake(enabled: Boolean) {
        viewModelScope.launch { repo.setKeepCpuAwake(enabled) }
    }

    fun setDnsProvider(provider: DnsProvider) {
        viewModelScope.launch { repo.setDnsProvider(provider) }
    }

    fun setStrictDoh(enabled: Boolean) {
        viewModelScope.launch { repo.setStrictDoh(enabled) }
    }

    fun resetDownloadEngineDefaults() {
        viewModelScope.launch { repo.resetDownloadEngineDefaults() }
    }

    fun setClipboardMonitor(enabled: Boolean) {
        viewModelScope.launch { repo.setClipboardMonitorEnabled(enabled) }
    }

    fun setAutoCategorize(enabled: Boolean) {
        viewModelScope.launch { repo.setAutoCategorize(enabled) }
    }

    fun setCustomDownloadFolder(treeUri: String?, label: String?) {
        viewModelScope.launch { repo.setCustomDownloadFolder(treeUri, label) }
    }

    fun setSdCardFolder(treeUri: String?, label: String?) {
        viewModelScope.launch { repo.setSdCardFolder(treeUri, label) }
    }

    fun setPreferSdCard(prefer: Boolean) {
        viewModelScope.launch { repo.setPreferSdCard(prefer) }
    }

    fun setSearchEngine(engine: SearchEngine) {
        viewModelScope.launch { repo.setSearchEngine(engine) }
    }

    fun setBrowserForceDark(enabled: Boolean) {
        viewModelScope.launch { repo.setBrowserForceDark(enabled) }
    }

    fun setProxyConfig(enabled: Boolean, type: ProxyType, host: String, port: Int) {
        viewModelScope.launch { repo.setProxyConfig(enabled, type, host, port) }
    }

    fun checkAndInstallUpdate(context: Context) {
        if (!BuildConfig.ENABLE_SELF_UPDATER) return
        val current = _updateState.value
        if (current is AppUpdateUiState.Checking || current is AppUpdateUiState.Downloading) return

        viewModelScope.launch {
            _updateState.value = AppUpdateUiState.Checking
            val releaseResult = AppUpdateManager.fetchLatestRelease(app.okHttpClient)
            releaseResult.onFailure { err ->
                _updateState.value = AppUpdateUiState.Error(err.message ?: "Failed to check updates")
            }.onSuccess { release ->
                if (!AppUpdateManager.isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
                    _updateState.value = AppUpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                    return@onSuccess
                }

                _updateState.value = AppUpdateUiState.Downloading(
                    versionTag = release.tagName,
                    downloadedBytes = 0L,
                    totalBytes = release.apkAsset.sizeBytes
                )
                val downloadResult = AppUpdateManager.downloadUpdateApk(
                    context = app.applicationContext,
                    client = app.okHttpClient,
                    release = release
                ) { downloaded, total ->
                    _updateState.value = AppUpdateUiState.Downloading(
                        versionTag = release.tagName,
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                }

                downloadResult.onFailure { err ->
                    _updateState.value = AppUpdateUiState.Error(err.message ?: "Failed to download update")
                }.onSuccess { apkFile ->
                    _updateState.value = AppUpdateUiState.ReadyToInstall(release.tagName, apkFile)
                    withContext(Dispatchers.Main) {
                        AppUpdateManager.installApk(context, apkFile)
                    }
                }
            }
        }
    }

    fun triggerPendingInstall(context: Context) {
        val state = _updateState.value as? AppUpdateUiState.ReadyToInstall ?: return
        AppUpdateManager.installApk(context, state.apkFile)
    }
}
