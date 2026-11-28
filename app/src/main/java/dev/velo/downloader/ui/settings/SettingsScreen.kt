package dev.velo.downloader.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.velo.downloader.BuildConfig
import dev.velo.downloader.data.prefs.ThemeMode
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.engine.StoragePathFormatter
import dev.velo.downloader.engine.StorageVolumeHelper
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.AppleGroupedSection
import dev.velo.downloader.ui.theme.AppleSectionDivider
import dev.velo.downloader.ui.theme.AppleSegmentedControl
import dev.velo.downloader.ui.theme.AppleSettingsRow
import dev.velo.downloader.ui.theme.AppleSwitch
import dev.velo.downloader.ui.theme.LocalVeloPalette
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: VeloSettings,
    hazeState: HazeState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDefaultSegmentsChange: (Int) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onSpeedLimitChange: (Int) -> Unit,
    onClipboardMonitorChange: (Boolean) -> Unit,
    onAutoCategorizeChange: (Boolean) -> Unit,
    onCustomFolderChange: (String?, String?) -> Unit,
    onSdCardFolderChange: (String?, String?) -> Unit,
    onPreferSdCardChange: (Boolean) -> Unit
) {
    val palette = LocalVeloPalette.current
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
            val label = StoragePathFormatter.formatTreeUri(uri)
            onCustomFolderChange(uri.toString(), label)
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
                val label = StoragePathFormatter.formatTreeUri(uri)
                onSdCardFolderChange(uri.toString(), label)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.displaySmall,
                        color = palette.textPrimary
                    )
                }
            }

            // Appearance
            item {
                AppleGroupedSection(title = "Appearance") {
                    AppleSettingsRow(
                        icon = Icons.Rounded.DarkMode,
                        iconTint = palette.indigo,
                        title = "Theme",
                        trailing = {}
                    )
                    Box(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                        AppleSegmentedControl(
                            options = listOf("Auto", "Light", "Dark"),
                            selectedIndex = ThemeMode.entries.indexOf(settings.themeMode),
                            onSelect = { idx -> onThemeModeChange(ThemeMode.entries[idx]) }
                        )
                    }
                }
            }

            // Download Engine
            item {
                AppleGroupedSection(
                    title = "Download Engine",
                    footer = "Multi-segment splitting uses HTTP Range requests to accelerate supported servers."
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        AppleSettingsRow(
                            icon = Icons.Rounded.Bolt,
                            iconTint = palette.blue,
                            title = "Default Connections",
                            subtitle = "${settings.defaultSegmentCount} parallel threads per file",
                            trailing = {
                                Text(
                                    text = "${settings.defaultSegmentCount}x",
                                    color = palette.blue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                        Slider(
                            value = settings.defaultSegmentCount.toFloat(),
                            onValueChange = { onDefaultSegmentsChange(it.roundToInt()) },
                            valueRange = 1f..16f,
                            steps = 14,
                            colors = SliderDefaults.colors(thumbColor = palette.blue, activeTrackColor = palette.blue)
                        )
                    }

                    AppleSectionDivider()

                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        AppleSettingsRow(
                            icon = Icons.Rounded.Layers,
                            iconTint = palette.purple,
                            title = "Simultaneous Downloads",
                            subtitle = "Active queue slots",
                            trailing = {
                                Text(
                                    text = "${settings.maxConcurrentDownloads}",
                                    color = palette.purple,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                        Slider(
                            value = settings.maxConcurrentDownloads.toFloat(),
                            onValueChange = { onMaxConcurrentChange(it.roundToInt()) },
                            valueRange = 1f..6f,
                            steps = 4,
                            colors = SliderDefaults.colors(thumbColor = palette.purple, activeTrackColor = palette.purple)
                        )
                    }

                    AppleSectionDivider()

                    AppleSettingsRow(
                        icon = Icons.Rounded.Wifi,
                        iconTint = palette.green,
                        title = "Wi-Fi Only",
                        subtitle = "Pause queue on cellular data",
                        trailing = {
                            AppleSwitch(
                                checked = settings.wifiOnly,
                                onCheckedChange = onWifiOnlyChange
                            )
                        }
                    )

                    AppleSectionDivider()

                    Column(modifier = Modifier.padding(bottom = 12.dp)) {
                        AppleSettingsRow(
                            icon = Icons.Rounded.Speed,
                            iconTint = palette.orange,
                            title = "Global Speed Limit",
                            subtitle = if (settings.speedLimitKbps == 0) "Unlimited" else "${settings.speedLimitKbps} KB/s",
                            trailing = {}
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
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { (kbps, label) ->
                                val active = settings.speedLimitKbps == kbps
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) palette.orange else palette.cardElevated)
                                        .clickable { onSpeedLimitChange(kbps) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (active) Color.White else palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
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

                AppleGroupedSection(
                    title = "Storage",
                    footer = "Choose between Internal Storage and SD Card, or pick any custom folder."
                ) {
                    if (sdVol != null) {
                        AppleSettingsRow(
                            icon = if (settings.preferSdCard) Icons.Rounded.SdCard else Icons.Rounded.PhoneAndroid,
                            iconTint = if (settings.preferSdCard) palette.green else palette.blue,
                            title = "Default Storage",
                            subtitle = if (settings.preferSdCard) {
                                "SD Card (${Formatters.formatBytes(sdVol.freeBytes)} free)"
                            } else {
                                "Internal (${internalVol?.let { Formatters.formatBytes(it.freeBytes) } ?: "Ready"} free)"
                            },
                            trailing = {}
                        )
                        Box(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                            AppleSegmentedControl(
                                options = listOf("Internal", "SD Card"),
                                selectedIndex = if (settings.preferSdCard) 1 else 0,
                                onSelect = { idx ->
                                    val wantSd = idx == 1
                                    if (wantSd && settings.sdCardTreeUri.isNullOrBlank()) {
                                        sdCardPicker.launch(
                                            StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol)
                                        )
                                    }
                                    onPreferSdCardChange(wantSd)
                                }
                            )
                        }
                        AppleSectionDivider()
                    }

                    AppleSettingsRow(
                        icon = Icons.Rounded.Folder,
                        iconTint = palette.blue,
                        title = "Internal Download Folder",
                        subtitle = activeInternalLabel,
                        onClick = { folderPicker.launch(null) },
                        trailing = {
                            Text(
                                text = "Change",
                                color = palette.blue,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    )

                    if (sdVol != null || !settings.sdCardTreeUri.isNullOrBlank()) {
                        AppleSectionDivider()
                        AppleSettingsRow(
                            icon = Icons.Rounded.SdCard,
                            iconTint = palette.green,
                            title = "SD Card Folder",
                            subtitle = activeSdLabel,
                            onClick = {
                                sdCardPicker.launch(
                                    StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol)
                                )
                            },
                            trailing = {
                                Text(
                                    text = if (settings.sdCardTreeUri.isNullOrBlank()) "Select" else "Change",
                                    color = palette.green,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        )
                    }

                    if (!settings.customDownloadTreeUri.isNullOrBlank()) {
                        AppleSectionDivider()
                        AppleSettingsRow(
                            icon = Icons.Rounded.RestartAlt,
                            iconTint = palette.orange,
                            title = "Reset Internal Folder",
                            subtitle = "Downloads/${settings.defaultDownloadFolder}",
                            onClick = { onCustomFolderChange(null, null) },
                            trailing = {
                                Text(
                                    text = "Reset",
                                    color = palette.orange,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        )
                    }
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.FolderCopy,
                        iconTint = palette.pink,
                        title = "Auto-Categorize Downloads",
                        subtitle = "Sort into $activeTargetLabel/<Type>",
                        trailing = {
                            AppleSwitch(
                                checked = settings.autoCategorize,
                                onCheckedChange = onAutoCategorizeChange
                            )
                        }
                    )
                }
            }

            // Smart Features
            item {
                AppleGroupedSection(title = "Smart Features") {
                    AppleSettingsRow(
                        icon = Icons.Rounded.ContentPaste,
                        iconTint = palette.aqua,
                        title = "Clipboard Link Detector",
                        subtitle = "Offer quick download when copying URLs",
                        trailing = {
                            AppleSwitch(
                                checked = settings.clipboardMonitorEnabled,
                                onCheckedChange = onClipboardMonitorChange
                            )
                        }
                    )
                }
            }

            // About
            item {
                AppleGroupedSection(title = "About Velo") {
                    AppleSettingsRow(
                        icon = Icons.Rounded.Info,
                        iconTint = palette.textSecondary,
                        title = "Velo Download Manager",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} • Kotlin Multi-Segment Engine",
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/pedrammo1/velo")
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        trailing = {
                            Text(
                                text = "GitHub",
                                color = palette.blue,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    )
                }
            }
        }
    }
}
