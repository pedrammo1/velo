package dev.velo.downloader.extensions

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.velo.downloader.BuildConfig
import dev.velo.downloader.data.db.ExtensionEntity
import dev.velo.downloader.data.prefs.DEFAULT_ADBLOCK_LIST_IDS
import dev.velo.downloader.data.repo.DownloadRepository
import dev.velo.downloader.extensions.adblock.AdBlockExtension
import dev.velo.downloader.extensions.sniffer.MediaSnifferExtension
import dev.velo.downloader.extensions.ytdlp.YtDlpEngine
import dev.velo.downloader.extensions.ytdlp.YtDlpFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient

class ExtensionRegistry(
    private val context: Context,
    private val repository: DownloadRepository,
    private val okHttpClient: OkHttpClient,
    val ytDlp: YtDlpEngine = YtDlpFeature.create(),
    val adBlock: AdBlockExtension = AdBlockExtension()
) {
    @Volatile
    private var adBlockEnabled = true

    val mediaSniffer: MediaSnifferExtension = MediaSnifferExtension(
        okHttpClient = okHttpClient,
        adBlockCheck = { url, pageHost -> adBlock.shouldBlock(url, pageHost, enabled = adBlockEnabled) }
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val toggleMutex = Mutex()
    private val busyMap = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val messageMap = MutableStateFlow<Map<String, String?>>(emptyMap())

    val descriptors: List<ExtensionDescriptor> = listOf(
        ExtensionDescriptor(
            id = ExtensionIds.YT_DLP,
            title = "yt-dlp + FFmpeg Pack",
            subtitle = "All-in-one video & audio engine (FFmpeg bundled together)",
            badge = "Bundled Pack",
            defaultEnabled = false,
            supportsOnlineUpdate = true
        ),
        ExtensionDescriptor(
            id = ExtensionIds.ADBLOCK,
            title = "AdBlock Shield",
            subtitle = "AdGuard DNS, Mobile Ads, Tracking Protection & cosmetic hiding",
            badge = "AdGuard",
            defaultEnabled = true,
            supportsOnlineUpdate = true
        ),
        ExtensionDescriptor(
            id = ExtensionIds.MEDIA_SNIFFER,
            title = "Web Media Sniffer",
            subtitle = "Detect MP4, M3U8, MPD, audio & archive links while browsing",
            badge = "Built-in",
            defaultEnabled = true,
            supportsOnlineUpdate = false
        )
    ).filter { it.id != ExtensionIds.YT_DLP || BuildConfig.ENABLE_YTDLP }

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
            val initialSettings = repository.settingsFlow.first()
            adBlock.setWhitelistedSites(initialSettings.adBlockWhitelistedHosts)
            val loadedRules = adBlock.loadCachedLists(context, initialSettings.enabledAdBlockLists)

            val defaults = descriptors.map { desc ->
                ExtensionEntity(
                    id = desc.id,
                    enabled = desc.defaultEnabled,
                    ruleCount = if (desc.id == ExtensionIds.ADBLOCK) loadedRules else 0
                )
            }
            repository.seedDefaultExtensions(defaults)

            val currentAdBlock = repository.getExtension(ExtensionIds.ADBLOCK)
            if (currentAdBlock != null && currentAdBlock.ruleCount != loadedRules) {
                repository.upsertExtension(currentAdBlock.copy(ruleCount = loadedRules))
            }

            // Populate AdGuard filter lists automatically on fresh install if enabled & autoUpdate
            if (currentAdBlock != null &&
                currentAdBlock.enabled &&
                currentAdBlock.autoUpdate &&
                currentAdBlock.lastUpdatedMillis == 0L &&
                !adBlock.hasCachedLists(context, initialSettings.enabledAdBlockLists)
            ) {
                updateExtensionOnline(ExtensionIds.ADBLOCK)
            }
        }

        // Sync AdGuard per-site whitelist whenever settings update
        scope.launch {
            repository.settingsFlow
                .map { it.adBlockWhitelistedHosts }
                .distinctUntilChanged()
                .collect { whitelist ->
                    adBlock.setWhitelistedSites(whitelist)
                }
        }

        // Rebuild AdGuard rules immediately whenever selected filter lists change
        scope.launch {
            repository.settingsFlow
                .map { it.enabledAdBlockLists }
                .distinctUntilChanged()
                .collect { enabledIds ->
                    val count = adBlock.loadCachedLists(context, enabledIds)
                    val current = repository.getExtension(ExtensionIds.ADBLOCK)
                    if (current != null && current.ruleCount != count) {
                        repository.upsertExtension(current.copy(ruleCount = count))
                    }
                }
        }

        scope.launch {
            repository.extensionsFlow.collect { entities ->
                adBlockEnabled = entities.firstOrNull { it.id == ExtensionIds.ADBLOCK }?.enabled ?: true
            }
        }
    }

    suspend fun isEnabled(id: String): Boolean {
        if (id == ExtensionIds.YT_DLP && !BuildConfig.ENABLE_YTDLP) return false
        val fromDb = repository.getExtension(id)
        if (fromDb != null) return fromDb.enabled
        return descriptors.firstOrNull { it.id == id }?.defaultEnabled ?: false
    }

    suspend fun toggleExtension(id: String, enabled: Boolean) = toggleMutex.withLock {
        val current = repository.getExtension(id) ?: ExtensionEntity(
            id = id,
            enabled = enabled
        )
        if (id == ExtensionIds.YT_DLP && !BuildConfig.ENABLE_YTDLP) {
            repository.upsertExtension(current.copy(enabled = false))
            setMessage(id, "yt-dlp is not included in this build")
            return@withLock
        }
        if (id == ExtensionIds.YT_DLP && enabled) {
            if (busyMap.value[id] == true) return@withLock
            setBusy(id, true, "Preparing yt-dlp & FFmpeg bundle (first-time setup)...")
            val result = ytDlp.ensureInitialized(context)
            result.onSuccess { version ->
                repository.upsertExtension(
                    current.copy(
                        enabled = true,
                        installedVersion = version
                    )
                )
                setBusy(id, false, "Active • yt-dlp $version + FFmpeg ready")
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

    suspend fun toggleAdBlockList(listId: String) {
        val settings = repository.settingsFlow.first()
        val current = settings.enabledAdBlockLists.toMutableSet()
        if (listId in current) {
            if (current.size > 1) current.remove(listId)
        } else {
            current.add(listId)
        }
        repository.setEnabledAdBlockLists(current)
    }

    suspend fun updateExtensionOnline(id: String) {
        if (id == ExtensionIds.YT_DLP && !BuildConfig.ENABLE_YTDLP) {
            setBusy(id, false, "yt-dlp is not included in this build")
            return
        }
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
                val enabledLists = runCatching {
                    repository.settingsFlow.first().enabledAdBlockLists
                }.getOrDefault(DEFAULT_ADBLOCK_LIST_IDS)
                setBusy(id, true, "Syncing AdGuard filter lists...")
                adBlock.updateFilterLists(context, okHttpClient, enabledLists)
                    .onSuccess { count ->
                        repository.upsertExtension(
                            current.copy(
                                ruleCount = count,
                                lastUpdatedMillis = System.currentTimeMillis()
                            )
                        )
                        setBusy(id, false, "Synced $count rules (AdGuard active)")
                    }
                    .onFailure { err ->
                        setBusy(id, false, "Update failed: ${err.message ?: "Network error"}")
                    }
            }
        }
    }

    suspend fun runAutoUpdatesIfDue() {
        val all = repository.extensionsFlow.first()
        val settings = repository.settingsFlow.first()
        val now = System.currentTimeMillis()
        val oneDayMillis = 24L * 60L * 60L * 1000L
        all.filter { it.enabled && it.autoUpdate && (now - it.lastUpdatedMillis) > oneDayMillis && (it.id != ExtensionIds.YT_DLP || BuildConfig.ENABLE_YTDLP) }
            .forEach { ext ->
                when (ext.id) {
                    ExtensionIds.ADBLOCK -> updateExtensionOnline(ext.id)
                    ExtensionIds.YT_DLP -> if (!settings.wifiOnly || isOnWifi()) updateExtensionOnline(ext.id)
                }
            }
    }

    private fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun setBusy(id: String, busy: Boolean, message: String?) {
        busyMap.value = busyMap.value + (id to busy)
        if (message != null) setMessage(id, message)
    }

    private fun setMessage(id: String, message: String?) {
        messageMap.value = messageMap.value + (id to message)
    }
}
