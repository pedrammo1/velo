package dev.velo.downloader.ui.extensions

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.velo.downloader.VeloApp
import dev.velo.downloader.data.prefs.DEFAULT_ADBLOCK_LIST_IDS
import dev.velo.downloader.extensions.ExtensionUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExtensionsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VeloApp
    private val registry = app.extensions

    val extensionsState: StateFlow<List<ExtensionUiState>> = registry.extensionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val enabledAdBlockLists: StateFlow<Set<String>> = app.repository.settingsFlow
        .map { it.enabledAdBlockLists }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DEFAULT_ADBLOCK_LIST_IDS
        )

    fun toggle(id: String, enabled: Boolean) {
        viewModelScope.launch {
            registry.toggleExtension(id, enabled)
        }
    }

    fun setChannel(id: String, channel: String) {
        viewModelScope.launch {
            registry.setChannel(id, channel)
        }
    }

    fun setAutoUpdate(id: String, autoUpdate: Boolean) {
        viewModelScope.launch {
            registry.setAutoUpdate(id, autoUpdate)
        }
    }

    fun updateNow(id: String) {
        viewModelScope.launch {
            registry.updateExtensionOnline(id)
        }
    }

    fun toggleAdBlockList(listId: String) {
        viewModelScope.launch {
            registry.toggleAdBlockList(listId)
        }
    }
}
