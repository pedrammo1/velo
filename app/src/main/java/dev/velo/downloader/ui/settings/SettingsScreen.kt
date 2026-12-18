package dev.velo.downloader.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.velo.downloader.BuildConfig
import dev.velo.downloader.data.prefs.AccentPalette
import dev.velo.downloader.data.prefs.DnsProvider
import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.SearchEngine
import dev.velo.downloader.data.prefs.ThemeMode
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.engine.StoragePathFormatter
import dev.velo.downloader.engine.StorageVolumeHelper
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.M3SettingsCard
import dev.velo.downloader.ui.theme.M3SettingsDivider
import dev.velo.downloader.ui.theme.M3SettingsItem
import dev.velo.downloader.ui.theme.M3Switch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: VeloSettings,
    updateState: AppUpdateUiState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
    onAccentPaletteChange: (AccentPalette) -> Unit,
    onDefaultSegmentsChange: (Int) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onSpeedLimitChange: (Int) -> Unit,
    onSlowLaneKbpsChange: (Int) -> Unit,
    onKeepCpuAwakeChange: (Boolean) -> Unit,
    onResetDownloadEngine: () -> Unit,
    onClipboardMonitorChange: (Boolean) -> Unit,
    onAutoCategorizeChange: (Boolean) -> Unit,
    onCustomFolderChange: (String?, String?) -> Unit,
    onSdCardFolderChange: (String?, String?) -> Unit,
    onPreferSdCardChange: (Boolean) -> Unit,
    onSearchEngineChange: (SearchEngine) -> Unit,
    onBrowserForceDarkChange: (Boolean) -> Unit,
    onProxyConfigChange: (Boolean, ProxyType, String, Int) -> Unit,
    onDnsProviderChange: (DnsProvider) -> Unit,
    onStrictDohChange: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallDownloadedUpdate: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current

    val volumes = remember { StorageVolumeHelper.getAvailableVolumes(context) }
    val internalVol = remember(volumes) { volumes.firstOrNull { it.isPrimary } }
    val sdVol = remember(volumes) { volumes.firstOrNull { !it.isPrimary } }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onCustomFolderChange(uri.toString(), StoragePathFormatter.formatTreeUri(uri))
        }
    }

    val sdCardPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
                onSdCardFolderChange(uri.toString(), StoragePathFormatter.formatTreeUri(uri))
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = cs.background,
                    scrolledContainerColor = cs.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Appearance
            item {
                M3SettingsCard(title = "Appearance") {
                    M3SettingsItem(
                        icon = Icons.Rounded.DarkMode,
                        title = "Theme",
                        iconContainerColor = cs.primaryContainer,
                        iconTint = cs.onPrimaryContainer
                    )
                    val themes = listOf("Auto", "Light", "Dark")
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                    ) {
                        themes.forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = ThemeMode.entries.indexOf(settings.themeMode) == idx,
                                onClick = { onThemeModeChange(ThemeMode.entries[idx]) },
                                shape = SegmentedButtonDefaults.itemShape(idx, themes.size),
                                label = { Text(label) }
                            )
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        M3SettingsDivider()
                        M3SettingsItem(
                            icon = Icons.Rounded.Palette,
                            title = "Dynamic Color (Material You)",
                            subtitle = "Match system wallpaper palette",
                            iconContainerColor = cs.tertiaryContainer,
                            iconTint = cs.onTertiaryContainer,
                            trailing = {
                                M3Switch(checked = settings.dynamicColor, onCheckedChange = onDynamicColorChange)
                            }
                        )
                    }

                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.Contrast,
                        title = "AMOLED Pure Black",
                        subtitle = "True black background in dark mode",
                        iconContainerColor = cs.secondaryContainer,
                        iconTint = cs.onSecondaryContainer,
                        trailing = {
                            M3Switch(checked = settings.amoledBlack, onCheckedChange = onAmoledBlackChange)
                        }
                    )

                    M3SettingsDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        M3SettingsItem(
                            icon = Icons.Rounded.Palette,
                            title = "Accent Color",
                            subtitle = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                "${settings.accentPalette.label} (turn off Dynamic Color to override)"
                            } else {
                                settings.accentPalette.label
                            }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AccentPalette.entries.forEach { palette ->
                                val selected = palette == settings.accentPalette
                                val swatchColor = Color(palette.primaryLight)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .then(
                                            if (selected) {
                                                Modifier.border(2.5.dp, cs.onSurface, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { onAccentPaletteChange(palette) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = palette.label,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Download Engine
            item {
                M3SettingsCard(
                    title = "Download Engine",
                    footer = "Multi-segment splitting uses HTTP Range requests to accelerate supported servers."
                ) {
                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                        M3SettingsItem(
                            icon = Icons.Rounded.Bolt,
                            title = "Default Connections",
                            subtitle = "${settings.defaultSegmentCount} parallel threads per file",
                            trailing = {
                                Text(
                                    text = "${settings.defaultSegmentCount}x",
                                    color = cs.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                        Slider(
                            value = settings.defaultSegmentCount.toFloat(),
                            onValueChange = { onDefaultSegmentsChange(it.roundToInt()) },
                            valueRange = 1f..16f,
                            steps = 14,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    M3SettingsDivider()

                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                        M3SettingsItem(
                            icon = Icons.Rounded.Layers,
                            title = "Simultaneous Downloads",
                            subtitle = "Active queue slots",
                            iconContainerColor = cs.tertiaryContainer,
                            iconTint = cs.onTertiaryContainer,
                            trailing = {
                                Text(
                                    text = "${settings.maxConcurrentDownloads}",
                                    color = cs.tertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                        Slider(
                            value = settings.maxConcurrentDownloads.toFloat(),
                            onValueChange = { onMaxConcurrentChange(it.roundToInt()) },
                            valueRange = 1f..6f,
                            steps = 4,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    M3SettingsDivider()

                    M3SettingsItem(
                        icon = Icons.Rounded.Wifi,
                        title = "Wi-Fi Only",
                        subtitle = "Pause queue on cellular data",
                        iconContainerColor = cs.secondaryContainer,
                        iconTint = cs.onSecondaryContainer,
                        trailing = {
                            M3Switch(checked = settings.wifiOnly, onCheckedChange = onWifiOnlyChange)
                        }
                    )

                    M3SettingsDivider()

                    Column(modifier = Modifier.padding(bottom = 14.dp)) {
                        M3SettingsItem(
                            icon = Icons.Rounded.Speed,
                            title = "Global Speed Limit",
                            subtitle = if (settings.speedLimitKbps == 0) "Unlimited" else "${settings.speedLimitKbps} KB/s"
                        )
                        val presets = listOf(
                            0 to "Unlimited",
                            512 to "512 KB/s",
                            1024 to "1 MB/s",
                            2048 to "2 MB/s",
                            5120 to "5 MB/s",
                            10240 to "10 MB/s"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { (kbps, label) ->
                                FilterChip(
                                    selected = settings.speedLimitKbps == kbps,
                                    onClick = { onSpeedLimitChange(kbps) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    M3SettingsDivider()

                    Column(modifier = Modifier.padding(bottom = 14.dp)) {
                        M3SettingsItem(
                            icon = Icons.Rounded.Speed,
                            title = "Slow Lane Speed Limit",
                            subtitle = "${settings.slowLaneKbps} KB/s when Slow Lane toggle is active",
                            iconContainerColor = cs.secondaryContainer,
                            iconTint = cs.onSecondaryContainer
                        )
                        val slowPresets = listOf(
                            256 to "256 KB/s",
                            512 to "512 KB/s",
                            1024 to "1 MB/s",
                            2048 to "2 MB/s"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            slowPresets.forEach { (kbps, label) ->
                                FilterChip(
                                    selected = settings.slowLaneKbps == kbps,
                                    onClick = { onSlowLaneKbpsChange(kbps) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    M3SettingsDivider()

                    M3SettingsItem(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = "Keep CPU Awake During Downloads",
                        subtitle = "Hold partial WakeLock so transfers never stall screen-off",
                        iconContainerColor = cs.tertiaryContainer,
                        iconTint = cs.onTertiaryContainer,
                        trailing = {
                            M3Switch(checked = settings.keepCpuAwake, onCheckedChange = onKeepCpuAwakeChange)
                        }
                    )

                    M3SettingsDivider()

                    M3SettingsItem(
                        icon = Icons.Rounded.RestartAlt,
                        title = "Reset to Defaults",
                        subtitle = "8 threads • 3 simultaneous • Wi-Fi Off • Unlimited",
                        iconContainerColor = cs.errorContainer,
                        iconTint = cs.onErrorContainer,
                        onClick = onResetDownloadEngine,
                        trailing = {
                            Text("Reset", color = cs.error, fontWeight = FontWeight.SemiBold)
                        }
                    )
                }
            }

            // Storage
            item {
                val activeInternalLabel = settings.customDownloadFolderLabel
                    ?: "Downloads/${settings.defaultDownloadFolder}"
                val activeSdLabel = settings.sdCardFolderLabel ?: "Not configured"
                val activeTargetLabel = if (settings.preferSdCard && !settings.sdCardTreeUri.isNullOrBlank()) {
                    activeSdLabel
                } else {
                    activeInternalLabel
                }

                M3SettingsCard(
                    title = "Storage",
                    footer = "Choose between Internal Storage and SD Card, or pick any custom folder."
                ) {
                    if (sdVol != null) {
                        M3SettingsItem(
                            icon = if (settings.preferSdCard) Icons.Rounded.SdCard else Icons.Rounded.PhoneAndroid,
                            title = "Default Storage",
                            subtitle = if (settings.preferSdCard) {
                                "SD Card (${Formatters.formatBytes(sdVol.freeBytes)} free)"
                            } else {
                                "Internal (${internalVol?.let { Formatters.formatBytes(it.freeBytes) } ?: "Ready"} free)"
                            }
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        ) {
                            SegmentedButton(
                                selected = !settings.preferSdCard,
                                onClick = { onPreferSdCardChange(false) },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                label = { Text("Internal") }
                            )
                            SegmentedButton(
                                selected = settings.preferSdCard,
                                onClick = {
                                    if (settings.sdCardTreeUri.isNullOrBlank()) {
                                        sdCardPicker.launch(
                                            StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol)
                                        )
                                    }
                                    onPreferSdCardChange(true)
                                },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                label = { Text("SD Card") }
                            )
                        }
                        M3SettingsDivider()
                    }

                    M3SettingsItem(
                        icon = Icons.Rounded.Folder,
                        title = "Internal Download Folder",
                        subtitle = activeInternalLabel,
                        onClick = { folderPicker.launch(null) },
                        trailing = {
                            Text("Change", color = cs.primary, fontWeight = FontWeight.SemiBold)
                        }
                    )

                    if (sdVol != null || !settings.sdCardTreeUri.isNullOrBlank()) {
                        M3SettingsDivider()
                        M3SettingsItem(
                            icon = Icons.Rounded.SdCard,
                            title = "SD Card Folder",
                            subtitle = activeSdLabel,
                            iconContainerColor = cs.secondaryContainer,
                            iconTint = cs.onSecondaryContainer,
                            onClick = {
                                sdCardPicker.launch(StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol))
                            },
                            trailing = {
                                Text(
                                    text = if (settings.sdCardTreeUri.isNullOrBlank()) "Select" else "Change",
                                    color = cs.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }

                    if (!settings.customDownloadTreeUri.isNullOrBlank()) {
                        M3SettingsDivider()
                        M3SettingsItem(
                            icon = Icons.Rounded.RestartAlt,
                            title = "Reset Internal Folder",
                            subtitle = "Downloads/${settings.defaultDownloadFolder}",
                            iconContainerColor = cs.errorContainer,
                            iconTint = cs.onErrorContainer,
                            onClick = { onCustomFolderChange(null, null) },
                            trailing = {
                                Text("Reset", color = cs.error, fontWeight = FontWeight.SemiBold)
                            }
                        )
                    }

                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.FolderCopy,
                        title = "Auto-Categorize Downloads",
                        subtitle = "Sort into $activeTargetLabel/<Type>",
                        iconContainerColor = cs.tertiaryContainer,
                        iconTint = cs.onTertiaryContainer,
                        trailing = {
                            M3Switch(checked = settings.autoCategorize, onCheckedChange = onAutoCategorizeChange)
                        }
                    )
                }
            }

            // Browser Preferences
            item {
                M3SettingsCard(
                    title = "Browser",
                    footer = "Search engine & dark-page rendering apply live in Velo Browser."
                ) {
                    M3SettingsItem(
                        icon = Icons.Rounded.Search,
                        title = "Search Engine",
                        subtitle = settings.searchEngine.label
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SearchEngine.entries.forEach { engine ->
                            val selected = engine == settings.searchEngine
                            FilterChip(
                                selected = selected,
                                onClick = { onSearchEngineChange(engine) },
                                label = { Text(engine.label) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, null) }
                                } else null
                            )
                        }
                    }

                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.Public,
                        title = "Force Dark Web Pages",
                        subtitle = "Match web page brightness with dark mode",
                        iconContainerColor = cs.secondaryContainer,
                        iconTint = cs.onSecondaryContainer,
                        trailing = {
                            M3Switch(checked = settings.browserForceDark, onCheckedChange = onBrowserForceDarkChange)
                        }
                    )
                }
            }

            // Network & Custom Proxy
            item {
                var proxyHostInput by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
                var proxyPortInput by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }
                var selectedProxyType by remember(settings.proxyType) { mutableStateOf(settings.proxyType) }

                M3SettingsCard(
                    title = "Network & Proxy",
                    footer = "Routes Multi-Segment downloads, OkHttp requests, and yt-dlp via HTTP or SOCKS5 proxy."
                ) {
                    M3SettingsItem(
                        icon = Icons.Rounded.VpnKey,
                        title = "Enable Custom Proxy",
                        subtitle = if (settings.proxyEnabled && settings.proxyHost.isNotBlank()) {
                            "${settings.proxyType.label} • ${settings.proxyHost}:${settings.proxyPort}"
                        } else {
                            "Direct connection"
                        },
                        iconContainerColor = cs.tertiaryContainer,
                        iconTint = cs.onTertiaryContainer,
                        trailing = {
                            M3Switch(
                                checked = settings.proxyEnabled,
                                onCheckedChange = { enabled ->
                                    val port = proxyPortInput.toIntOrNull()?.coerceIn(1, 65535) ?: 1080
                                    onProxyConfigChange(enabled, selectedProxyType, proxyHostInput, port)
                                }
                            )
                        }
                    )

                    M3SettingsDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ProxyType.entries.forEachIndexed { idx, type ->
                                SegmentedButton(
                                    selected = selectedProxyType == type,
                                    onClick = { selectedProxyType = type },
                                    shape = SegmentedButtonDefaults.itemShape(idx, ProxyType.entries.size),
                                    label = { Text(type.label) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = proxyHostInput,
                                onValueChange = { proxyHostInput = it },
                                label = { Text("Host / IP") },
                                placeholder = { Text("127.0.0.1") },
                                singleLine = true,
                                modifier = Modifier.weight(2f)
                            )
                            OutlinedTextField(
                                value = proxyPortInput,
                                onValueChange = { value ->
                                    proxyPortInput = value.filter { it.isDigit() }.take(5)
                                },
                                label = { Text("Port") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = {
                                val port = proxyPortInput.toIntOrNull()?.coerceIn(1, 65535) ?: 1080
                                onProxyConfigChange(settings.proxyEnabled, selectedProxyType, proxyHostInput, port)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Apply Proxy Settings")
                        }
                    }

                    M3SettingsDivider()

                    Column(modifier = Modifier.padding(bottom = 14.dp)) {
                        M3SettingsItem(
                            icon = Icons.Rounded.Dns,
                            title = "Encrypted DNS (DoH)",
                            subtitle = settings.dnsProvider.label,
                            iconContainerColor = cs.secondaryContainer,
                            iconTint = cs.onSecondaryContainer
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DnsProvider.entries.forEach { provider ->
                                val selected = provider == settings.dnsProvider
                                FilterChip(
                                    selected = selected,
                                    onClick = { onDnsProviderChange(provider) },
                                    label = { Text(provider.label) },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Rounded.Check, null) }
                                    } else null
                                )
                            }
                        }

                        if (settings.dnsProvider != DnsProvider.SYSTEM) {
                            M3SettingsItem(
                                icon = Icons.Rounded.VpnKey,
                                title = "Strict DoH (No System Fallback)",
                                subtitle = "Fail resolution instead of leaking queries to ISP DNS",
                                iconContainerColor = cs.errorContainer,
                                iconTint = cs.onErrorContainer,
                                trailing = {
                                    M3Switch(checked = settings.strictDoh, onCheckedChange = onStrictDohChange)
                                }
                            )
                        }
                    }
                }
            }

            // Smart Features
            item {
                M3SettingsCard(title = "Smart Features") {
                    M3SettingsItem(
                        icon = Icons.Rounded.ContentPaste,
                        title = "Clipboard Link Detector",
                        subtitle = "Offer quick download when copying URLs",
                        trailing = {
                            M3Switch(checked = settings.clipboardMonitorEnabled, onCheckedChange = onClipboardMonitorChange)
                        }
                    )
                }
            }

            // About & App Updater
            item {
                M3SettingsCard(title = "About Velo") {
                    val updateSubtitle = when (updateState) {
                        AppUpdateUiState.Idle -> "Installed v${BuildConfig.VERSION_NAME} • Check GitHub releases"
                        AppUpdateUiState.Checking -> "Checking GitHub releases..."
                        is AppUpdateUiState.UpToDate -> "You're on the latest version (v${updateState.currentVersion})"
                        is AppUpdateUiState.Downloading -> {
                            val progressPart = if (updateState.totalBytes > 0L) {
                                val pct = ((updateState.downloadedBytes * 100L) / updateState.totalBytes).toInt().coerceIn(0, 100)
                                "$pct% • ${Formatters.formatBytes(updateState.downloadedBytes)} / ${Formatters.formatBytes(updateState.totalBytes)}"
                            } else {
                                Formatters.formatBytes(updateState.downloadedBytes)
                            }
                            "Downloading ${updateState.versionTag} • $progressPart"
                        }
                        is AppUpdateUiState.ReadyToInstall -> "${updateState.versionTag} downloaded and ready to install"
                        is AppUpdateUiState.Error -> updateState.message
                    }

                    if (BuildConfig.ENABLE_SELF_UPDATER) {
                    M3SettingsItem(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "App Updates",
                        subtitle = updateSubtitle,
                        iconContainerColor = cs.primaryContainer,
                        iconTint = cs.onPrimaryContainer,
                        trailing = {
                            when (updateState) {
                                AppUpdateUiState.Checking -> {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                }
                                is AppUpdateUiState.Downloading -> {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                }
                                is AppUpdateUiState.ReadyToInstall -> {
                                    Button(onClick = onInstallDownloadedUpdate) {
                                        Icon(Icons.Rounded.InstallMobile, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Install")
                                    }
                                }
                                else -> {
                                    FilledTonalButton(onClick = onCheckForUpdates) {
                                        Text("Check")
                                    }
                                }
                            }
                        }
                    )

                    if (updateState is AppUpdateUiState.Downloading) {
                        val fraction = if (updateState.totalBytes > 0L) {
                            (updateState.downloadedBytes.toFloat() / updateState.totalBytes.toFloat()).coerceIn(0.02f, 1f)
                        } else {
                            null
                        }
                        if (fraction != null) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            )
                        }
                    }

                    M3SettingsDivider()
                    }

                    M3SettingsItem(
                        icon = Icons.Rounded.Info,
                        title = "Velo Download Manager",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} • Material 3 + Multi-Segment Engine",
                        iconContainerColor = cs.surfaceContainerHighest,
                        iconTint = cs.onSurfaceVariant,
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/pedrammo1/velo"))
                            runCatching { context.startActivity(intent) }
                        },
                        trailing = {
                            Text("GitHub", color = cs.primary, fontWeight = FontWeight.SemiBold)
                        }
                    )
                }
            }
        }
    }
}
