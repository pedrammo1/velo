package dev.velo.downloader.extensions

import android.content.Context
import dev.velo.downloader.data.db.ExtensionEntity
import dev.velo.downloader.data.repo.DownloadRepository
import dev.velo.downloader.extensions.adblock.AdBlockExtension
import dev.velo.downloader.extensions.sniffer.MediaSnifferExtension
import dev.velo.downloader.extensions.ytdlp.YtDlpExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class ExtensionRegistry(
    private val context: Context,
    private val repository: DownloadRepository,
    private val okHttpClient: OkHttpClient,
    val ytDlp: YtDlpExtension = YtDlpExtension(),
    val adBlock: AdBlockExtension = AdBlockExtension(),
    val mediaSniffer: MediaSnifferExtension = MediaSnifferExtension()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val busyMap = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val messageMap = MutableStateFlow<Map<String, String?>>(emptyMap())

    val descriptors: List<ExtensionDescriptor> = listOf(
        ExtensionDescriptor(
            id = ExtensionIds.YT_DLP,
            title = "yt-dlp Media Engine",
            subtitle = "Extract & merge video/audio from 1000+ sites with FFmpeg",
            badge = "Optional Module",
            defaultEnabled = false,
            supportsOnlineUpdate = true
        ),
        ExtensionDescriptor(
            id = ExtensionIds.ADBLOCK,
            title = "AdBlock Shield",
            subtitle = "Block ads, trackers & pop-ups in Velo Browser",
            badge = "Built-in",
            defaultEnabled = true,
            supportsOnlineUpdate = true
        ),
        ExtensionDescriptor(
            id = ExtensionIds.MEDIA_SNIFFER,
            title = "Web Media Sniffer",
            subtitle = "Detect MP4, M3U8, audio & archive links while browsing",
            badge = "Built-in",
            defaultEnabled = true,
            supportsOnlineUpdate = false
        )
    )

    val extensionsFlow: Flow<List<ExtensionUiState>> = combine(
        repository.extensionsFlow,
        busyMap,
        messageMap
    ) { entities, busy, messages ->
        val entityById = entities.associateBy { it.id }
        descriptors.map { desc ->
            val entity = entityById[desc.id] ?: ExtensionEntity(
                id = desc.id,
                enabled = desc.defaultEnabled,
                ruleCount = if (desc.id == ExtensionIds.ADBLOCK) adBlock.currentRuleCount else 0
            )
            ExtensionUiState(
                descriptor = desc,
                entity = entity,
                isBusy = busy[desc.id] == true,
                statusMessage = messages[desc.id]
            )
        }
    }

    init {
        scope.launch {
            val loadedRules = adBlock.loadCachedLists(context)
            val defaults = descriptors.map { desc ->
                ExtensionEntity(
                    id = desc.id,
                    enabled = desc.defaultEnabled,
                    ruleCount = if (desc.id == ExtensionIds.ADBLOCK) loadedRules else 0
                )
            }
            repository.seedDefaultExtensions(defaults)

            // Keep AdBlock rule count accurate in DB
            val currentAdBlock = repository.getExtension(ExtensionIds.ADBLOCK)
            if (currentAdBlock != null && currentAdBlock.ruleCount != loadedRules) {
                repository.upsertExtension(currentAdBlock.copy(ruleCount = loadedRules))
            }
        }
    }

    suspend fun isEnabled(id: String): Boolean {
        val fromDb = repository.getExtension(id)
        if (fromDb != null) return fromDb.enabled
        return descriptors.firstOrNull { it.id == id }?.defaultEnabled ?: false
    }

    suspend fun toggleExtension(id: String, enabled: Boolean) {
        val current = repository.getExtension(id) ?: ExtensionEntity(
            id = id,
            enabled = enabled
        )
        if (id == ExtensionIds.YT_DLP && enabled) {
            setBusy(id, true, "Initializing Python & FFmpeg runtime...")
            val result = ytDlp.ensureInitialized(context)
            result.onSuccess { version ->
                repository.upsertExtension(
                    current.copy(
                        enabled = true,
                        installedVersion = version
                    )
                )
                setBusy(id, false, "Ready ($version)")
            }.onFailure { err ->
                val detail = listOfNotNull(err.message, err.cause?.message)
                    .distinct()
                    .joinToString(" — ")
                    .ifBlank { err::class.java.simpleName }
                repository.upsertExtension(current.copy(enabled = false))
                setBusy(id, false, "Init failed: $detail")
            }
        } else {
            repository.upsertExtension(current.copy(enabled = enabled))
            setMessage(id, if (enabled) "Enabled" else "Disabled")
        }
    }

    suspend fun setChannel(id: String, channel: String) {
        val current = repository.getExtension(id) ?: return
        repository.upsertExtension(current.copy(channel = channel))
    }

    suspend fun setAutoUpdate(id: String, autoUpdate: Boolean) {
        val current = repository.getExtension(id) ?: return
        repository.upsertExtension(current.copy(autoUpdate = autoUpdate))
    }

    suspend fun updateExtensionOnline(id: String) {
        val current = repository.getExtension(id) ?: ExtensionEntity(id = id, enabled = true)
        when (id) {
            ExtensionIds.YT_DLP -> {
                setBusy(id, true, "Checking yt-dlp ${current.channel.lowercase()} releases...")
                ytDlp.update(context, current.channel)
                    .onSuccess { (label, version) ->
                        repository.upsertExtension(
                            current.copy(
                                enabled = true,
                                installedVersion = version ?: current.installedVersion,
                                lastUpdatedMillis = System.currentTimeMillis()
                            )
                        )
                        setBusy(id, false, label)
                    }
                    .onFailure { err ->
                        setBusy(id, false, "Update failed: ${err.message ?: "Network error"}")
                    }
            }
            ExtensionIds.ADBLOCK -> {
                setBusy(id, true, "Downloading AdGuard & EasyList filters...")
                adBlock.updateFilterLists(context, okHttpClient)
                    .onSuccess { count ->
                        repository.upsertExtension(
                            current.copy(
                                ruleCount = count,
                                lastUpdatedMillis = System.currentTimeMillis()
                            )
                        )
                        setBusy(id, false, "Active with $count rules")
                    }
                    .onFailure { err ->
                        setBusy(id, false, "Update failed: ${err.message ?: "Network error"}")
                    }
            }
        }
    }

    suspend fun runAutoUpdatesIfDue() {
        val all = repository.extensionsFlow.first()
        val now = System.currentTimeMillis()
        val oneDayMillis = 24L * 60L * 60L * 1000L
        all.filter { it.enabled && it.autoUpdate && (now - it.lastUpdatedMillis) > oneDayMillis }
            .forEach { ext ->
                if (ext.id == ExtensionIds.YT_DLP || ext.id == ExtensionIds.ADBLOCK) {
                    updateExtensionOnline(ext.id)
                }
            }
    }

    private fun setBusy(id: String, busy: Boolean, message: String?) {
        busyMap.value = busyMap.value + (id to busy)
        if (message != null) setMessage(id, message)
    }

    private fun setMessage(id: String, message: String?) {
        messageMap.value = messageMap.value + (id to message)
    }
}
