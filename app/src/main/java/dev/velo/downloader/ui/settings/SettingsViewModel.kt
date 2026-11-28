package dev.velo.downloader.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.velo.downloader.VeloApp
import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.SearchEngine
import dev.velo.downloader.data.prefs.ThemeMode
import dev.velo.downloader.data.prefs.VeloSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as VeloApp).repository

    val settings: StateFlow<VeloSettings> = repo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VeloSettings()
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { repo.setDynamicColor(enabled) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { repo.setAmoledBlack(enabled) }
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
}
