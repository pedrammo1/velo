package dev.velo.downloader.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "velo_settings")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class VeloSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultSegmentCount: Int = 8,
    val maxConcurrentDownloads: Int = 3,
    val wifiOnly: Boolean = false,
    val speedLimitKbps: Int = 0,
    val clipboardMonitorEnabled: Boolean = true,
    val autoCategorize: Boolean = true,
    val defaultDownloadFolder: String = "Velo",
    val customDownloadTreeUri: String? = null,
    val customDownloadFolderLabel: String? = null,
    val sdCardTreeUri: String? = null,
    val sdCardFolderLabel: String? = null,
    val preferSdCard: Boolean = false
)

class VeloPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SEGMENTS = intPreferencesKey("default_segments")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val SPEED_LIMIT_KBPS = intPreferencesKey("speed_limit_kbps")
        val CLIPBOARD_MONITOR = booleanPreferencesKey("clipboard_monitor")
        val AUTO_CATEGORIZE = booleanPreferencesKey("auto_categorize")
        val DOWNLOAD_FOLDER = stringPreferencesKey("download_folder")
        val CUSTOM_TREE_URI = stringPreferencesKey("custom_tree_uri")
        val CUSTOM_FOLDER_LABEL = stringPreferencesKey("custom_folder_label")
        val SD_CARD_TREE_URI = stringPreferencesKey("sd_card_tree_uri")
        val SD_CARD_FOLDER_LABEL = stringPreferencesKey("sd_card_folder_label")
        val PREFER_SD_CARD = booleanPreferencesKey("prefer_sd_card")
    }

    val settingsFlow: Flow<VeloSettings> = context.dataStore.data.map { prefs ->
        VeloSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            defaultSegmentCount = (prefs[Keys.DEFAULT_SEGMENTS] ?: 8).coerceIn(1, 16),
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 6),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            clipboardMonitorEnabled = prefs[Keys.CLIPBOARD_MONITOR] ?: true,
            autoCategorize = prefs[Keys.AUTO_CATEGORIZE] ?: true,
            defaultDownloadFolder = prefs[Keys.DOWNLOAD_FOLDER]?.ifBlank { "Velo" } ?: "Velo",
            customDownloadTreeUri = prefs[Keys.CUSTOM_TREE_URI]?.takeIf { it.isNotBlank() },
            customDownloadFolderLabel = prefs[Keys.CUSTOM_FOLDER_LABEL]?.takeIf { it.isNotBlank() },
            sdCardTreeUri = prefs[Keys.SD_CARD_TREE_URI]?.takeIf { it.isNotBlank() },
            sdCardFolderLabel = prefs[Keys.SD_CARD_FOLDER_LABEL]?.takeIf { it.isNotBlank() },
            preferSdCard = prefs[Keys.PREFER_SD_CARD] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultSegmentCount(count: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_SEGMENTS] = count.coerceIn(1, 16) }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT] = count.coerceIn(1, 6) }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setSpeedLimitKbps(kbps: Int) {
        context.dataStore.edit { it[Keys.SPEED_LIMIT_KBPS] = kbps.coerceAtLeast(0) }
    }

    suspend fun setClipboardMonitorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CLIPBOARD_MONITOR] = enabled }
    }

    suspend fun setAutoCategorize(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CATEGORIZE] = enabled }
    }

    suspend fun setCustomDownloadFolder(treeUri: String?, label: String?) {
        context.dataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_TREE_URI)
                prefs.remove(Keys.CUSTOM_FOLDER_LABEL)
            } else {
                prefs[Keys.CUSTOM_TREE_URI] = treeUri
                if (!label.isNullOrBlank()) {
                    prefs[Keys.CUSTOM_FOLDER_LABEL] = label
                } else {
                    prefs.remove(Keys.CUSTOM_FOLDER_LABEL)
                }
            }
        }
    }

    suspend fun setSdCardFolder(treeUri: String?, label: String?) {
        context.dataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.SD_CARD_TREE_URI)
                prefs.remove(Keys.SD_CARD_FOLDER_LABEL)
            } else {
                prefs[Keys.SD_CARD_TREE_URI] = treeUri
                if (!label.isNullOrBlank()) {
                    prefs[Keys.SD_CARD_FOLDER_LABEL] = label
                } else {
                    prefs.remove(Keys.SD_CARD_FOLDER_LABEL)
                }
            }
        }
    }

    suspend fun setPreferSdCard(prefer: Boolean) {
        context.dataStore.edit { it[Keys.PREFER_SD_CARD] = prefer }
    }
}
