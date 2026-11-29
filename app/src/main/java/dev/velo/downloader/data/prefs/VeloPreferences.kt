package dev.velo.downloader.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "velo_settings")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class SearchEngine(
    val id: String,
    val label: String,
    val searchUrlTemplate: String
) {
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("ddg", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BRAVE("brave", "Brave", "https://search.brave.com/search?q=%s"),
    STARTPAGE("startpage", "Startpage", "https://www.startpage.com/do/search?q=%s"),
    BING("bing", "Bing", "https://www.bing.com/search?q=%s");

    companion object {
        fun fromIdOrName(value: String?): SearchEngine {
            if (value.isNullOrBlank()) return DUCKDUCKGO
            return entries.firstOrNull {
                it.id.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true)
            } ?: DUCKDUCKGO
        }
    }
}

enum class ProxyType(val label: String) {
    HTTP("HTTP"),
    SOCKS("SOCKS5")
}

enum class AccentPalette(
    val id: String,
    val label: String,
    val primaryLight: Long,
    val primaryDark: Long,
    val secondaryLight: Long,
    val secondaryDark: Long
) {
    COBALT("cobalt", "Cobalt", 0xFF2855C5, 0xFFB4C5FF, 0xFF006A6A, 0xFF80D5D4),
    EMERALD("emerald", "Emerald", 0xFF0B6E4F, 0xFF7ADBA8, 0xFF2E6374, 0xFF9ACCE0),
    VIOLET("violet", "Violet", 0xFF6B4EA3, 0xFFD7BAFF, 0xFF5D5C71, 0xFFC6C4DD),
    ROSE("rose", "Rose", 0xFFB3266B, 0xFFFFB0CE, 0xFF745660, 0xFFE2BDC8),
    AMBER("amber", "Amber", 0xFF8A5000, 0xFFFFB963, 0xFF6F5B40, 0xFFDDC2A1),
    TEAL("teal", "Teal", 0xFF006A6A, 0xFF6CD6D5, 0xFF4A6363, 0xFFB0CCCC),
    CRIMSON("crimson", "Crimson", 0xFFB3261E, 0xFFFFB4AB, 0xFF775652, 0xFFE7BDB8);

    companion object {
        fun fromIdOrName(value: String?): AccentPalette {
            if (value.isNullOrBlank()) return COBALT
            return entries.firstOrNull {
                it.id.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true)
            } ?: COBALT
        }
    }
}

enum class DnsProvider(
    val id: String,
    val label: String,
    val dohUrl: String?
) {
    SYSTEM("system", "System DNS", null),
    CLOUDFLARE("cloudflare", "Cloudflare (1.1.1.1)", "https://cloudflare-dns.com/dns-query"),
    ADGUARD("adguard", "AdGuard DNS", "https://dns.adguard-dns.com/dns-query"),
    GOOGLE("google", "Google (8.8.8.8)", "https://dns.google/dns-query"),
    QUAD9("quad9", "Quad9", "https://dns.quad9.net/dns-query");

    companion object {
        fun fromIdOrName(value: String?): DnsProvider {
            if (value.isNullOrBlank()) return SYSTEM
            return entries.firstOrNull {
                it.id.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true)
            } ?: SYSTEM
        }
    }
}

val DEFAULT_ADBLOCK_LIST_IDS: Set<String> = setOf(
    "adguard_dns",
    "adguard_mobile",
    "adguard_tracking",
    "peter_lowe"
)

data class VeloSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val amoledBlack: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.COBALT,
    val defaultSegmentCount: Int = 8,
    val maxConcurrentDownloads: Int = 3,
    val wifiOnly: Boolean = false,
    val speedLimitKbps: Int = 0,
    val slowLaneEnabled: Boolean = false,
    val slowLaneKbps: Int = 512,
    val keepCpuAwake: Boolean = true,
    val clipboardMonitorEnabled: Boolean = true,
    val autoCategorize: Boolean = true,
    val defaultDownloadFolder: String = "Velo",
    val customDownloadTreeUri: String? = null,
    val customDownloadFolderLabel: String? = null,
    val sdCardTreeUri: String? = null,
    val sdCardFolderLabel: String? = null,
    val preferSdCard: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val browserForceDark: Boolean = true,
    val enabledAdBlockLists: Set<String> = DEFAULT_ADBLOCK_LIST_IDS,
    val adBlockWhitelistedHosts: Set<String> = emptySet(),
    val proxyEnabled: Boolean = false,
    val proxyType: ProxyType = ProxyType.HTTP,
    val proxyHost: String = "",
    val proxyPort: Int = 1080,
    val dnsProvider: DnsProvider = DnsProvider.SYSTEM,
    val strictDoh: Boolean = false
)

fun VeloSettings.buildProxyUriOrNull(): String? {
    if (!proxyEnabled) return null
    val host = proxyHost.trim()
    if (host.isEmpty() || proxyPort !in 1..65535) return null
    val scheme = if (proxyType == ProxyType.SOCKS) "socks5" else "http"
    return "$scheme://$host:$proxyPort"
}

class VeloPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val DEFAULT_SEGMENTS = intPreferencesKey("default_segments")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val SPEED_LIMIT_KBPS = intPreferencesKey("speed_limit_kbps")
        val SLOW_LANE_ENABLED = booleanPreferencesKey("slow_lane_enabled")
        val SLOW_LANE_KBPS = intPreferencesKey("slow_lane_kbps")
        val KEEP_CPU_AWAKE = booleanPreferencesKey("keep_cpu_awake")
        val CLIPBOARD_MONITOR = booleanPreferencesKey("clipboard_monitor")
        val AUTO_CATEGORIZE = booleanPreferencesKey("auto_categorize")
        val DOWNLOAD_FOLDER = stringPreferencesKey("download_folder")
        val CUSTOM_TREE_URI = stringPreferencesKey("custom_tree_uri")
        val CUSTOM_FOLDER_LABEL = stringPreferencesKey("custom_folder_label")
        val SD_CARD_TREE_URI = stringPreferencesKey("sd_card_tree_uri")
        val SD_CARD_FOLDER_LABEL = stringPreferencesKey("sd_card_folder_label")
        val PREFER_SD_CARD = booleanPreferencesKey("prefer_sd_card")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val BROWSER_FORCE_DARK = booleanPreferencesKey("browser_force_dark")
        val ENABLED_ADBLOCK_LISTS = stringSetPreferencesKey("enabled_adblock_lists")
        val ADBLOCK_WHITELIST = stringSetPreferencesKey("adblock_whitelist")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_TYPE = stringPreferencesKey("proxy_type")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val DNS_PROVIDER = stringPreferencesKey("dns_provider")
        val STRICT_DOH = booleanPreferencesKey("strict_doh")
    }

    val settingsFlow: Flow<VeloSettings> = context.dataStore.data.map { prefs ->
        VeloSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            accentPalette = AccentPalette.fromIdOrName(prefs[Keys.ACCENT_PALETTE]),
            defaultSegmentCount = (prefs[Keys.DEFAULT_SEGMENTS] ?: 8).coerceIn(1, 16),
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 6),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            slowLaneEnabled = prefs[Keys.SLOW_LANE_ENABLED] ?: false,
            slowLaneKbps = (prefs[Keys.SLOW_LANE_KBPS] ?: 512).coerceIn(64, 10240),
            keepCpuAwake = prefs[Keys.KEEP_CPU_AWAKE] ?: true,
            clipboardMonitorEnabled = prefs[Keys.CLIPBOARD_MONITOR] ?: true,
            autoCategorize = prefs[Keys.AUTO_CATEGORIZE] ?: true,
            defaultDownloadFolder = prefs[Keys.DOWNLOAD_FOLDER]?.ifBlank { "Velo" } ?: "Velo",
            customDownloadTreeUri = prefs[Keys.CUSTOM_TREE_URI]?.takeIf { it.isNotBlank() },
            customDownloadFolderLabel = prefs[Keys.CUSTOM_FOLDER_LABEL]?.takeIf { it.isNotBlank() },
            sdCardTreeUri = prefs[Keys.SD_CARD_TREE_URI]?.takeIf { it.isNotBlank() },
            sdCardFolderLabel = prefs[Keys.SD_CARD_FOLDER_LABEL]?.takeIf { it.isNotBlank() },
            preferSdCard = prefs[Keys.PREFER_SD_CARD] ?: false,
            searchEngine = SearchEngine.fromIdOrName(prefs[Keys.SEARCH_ENGINE]),
            browserForceDark = prefs[Keys.BROWSER_FORCE_DARK] ?: true,
            enabledAdBlockLists = prefs[Keys.ENABLED_ADBLOCK_LISTS] ?: DEFAULT_ADBLOCK_LIST_IDS,
            adBlockWhitelistedHosts = prefs[Keys.ADBLOCK_WHITELIST] ?: emptySet(),
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
            proxyType = prefs[Keys.PROXY_TYPE]?.let {
                runCatching { ProxyType.valueOf(it) }.getOrNull()
            } ?: ProxyType.HTTP,
            proxyHost = prefs[Keys.PROXY_HOST].orEmpty(),
            proxyPort = (prefs[Keys.PROXY_PORT] ?: 1080).coerceIn(1, 65535),
            dnsProvider = DnsProvider.fromIdOrName(prefs[Keys.DNS_PROVIDER]),
            strictDoh = prefs[Keys.STRICT_DOH] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.id }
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

    suspend fun setSlowLaneEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SLOW_LANE_ENABLED] = enabled }
    }

    suspend fun setSlowLaneKbps(kbps: Int) {
        context.dataStore.edit { it[Keys.SLOW_LANE_KBPS] = kbps.coerceIn(64, 10240) }
    }

    suspend fun setKeepCpuAwake(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_CPU_AWAKE] = enabled }
    }

    suspend fun resetDownloadEngineDefaults() {
        context.dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SEGMENTS] = 8
            prefs[Keys.MAX_CONCURRENT] = 3
            prefs[Keys.WIFI_ONLY] = false
            prefs[Keys.SPEED_LIMIT_KBPS] = 0
            prefs[Keys.SLOW_LANE_ENABLED] = false
            prefs[Keys.SLOW_LANE_KBPS] = 512
            prefs[Keys.KEEP_CPU_AWAKE] = true
        }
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

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.dataStore.edit { it[Keys.SEARCH_ENGINE] = engine.id }
    }

    suspend fun setBrowserForceDark(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BROWSER_FORCE_DARK] = enabled }
    }

    suspend fun setEnabledAdBlockLists(ids: Set<String>) {
        context.dataStore.edit { it[Keys.ENABLED_ADBLOCK_LISTS] = ids }
    }

    suspend fun setAdBlockWhitelistedHosts(hosts: Set<String>) {
        context.dataStore.edit { it[Keys.ADBLOCK_WHITELIST] = hosts }
    }

    suspend fun setProxyConfig(enabled: Boolean, type: ProxyType, host: String, port: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PROXY_ENABLED] = enabled
            prefs[Keys.PROXY_TYPE] = type.name
            prefs[Keys.PROXY_HOST] = host.trim()
            prefs[Keys.PROXY_PORT] = port.coerceIn(1, 65535)
        }
    }

    suspend fun setDnsProvider(provider: DnsProvider) {
        context.dataStore.edit { it[Keys.DNS_PROVIDER] = provider.id }
    }

    suspend fun setStrictDoh(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STRICT_DOH] = enabled }
    }
}
