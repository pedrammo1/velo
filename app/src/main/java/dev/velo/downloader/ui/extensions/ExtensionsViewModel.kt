package dev.velo.downloader.ui.extensions

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.velo.downloader.VeloApp
import dev.velo.downloader.extensions.ExtensionUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExtensionsViewModel(application: Application) : AndroidViewModel(application) {
    private val registry = (application as VeloApp).extensions

    val extensionsState: StateFlow<List<ExtensionUiState>> = registry.extensionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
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
}
