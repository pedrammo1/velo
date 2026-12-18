package dev.velo.downloader.ui.downloads

import dev.velo.downloader.BuildConfig
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.velo.downloader.engine.StoragePathFormatter
import dev.velo.downloader.engine.StorageVolumeHelper
import dev.velo.downloader.extensions.ytdlp.YtDlpFormatPreset
import dev.velo.downloader.ui.common.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDownloadSheet(
    draft: AddSheetDraft,
    isYtDlpEnabled: Boolean,
    hasSavedSdFolder: Boolean,
    onDismiss: () -> Unit,
    onUrlChange: (String) -> Unit,
    onBatchModeChange: (Boolean) -> Unit,
    onBatchTextChange: (String) -> Unit,
    onFileNameChange: (String) -> Unit,
    onSegmentsChange: (Int) -> Unit,
    onHeadersChange: (String, String, String) -> Unit,
    onChecksumChange: (String) -> Unit,
    onScheduleDelayChange: (Int) -> Unit,
    onProbeUrl: () -> Unit,
    onFetchYtDlp: () -> Unit,
    onSelectPreset: (YtDlpFormatPreset) -> Unit,
    onFolderChange: (String?, String?) -> Unit,
    onSelectStorageTarget: (StorageTarget, String?, String?) -> Unit,
    onStartDownload: () -> Unit,
    onStartBatchDownload: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAdvancedHeaders by remember { mutableStateOf(false) }

    val volumes = remember { StorageVolumeHelper.getAvailableVolumes(context) }
    val internalVol = remember(volumes) { volumes.firstOrNull { it.isPrimary } }
    val sdVol = remember(volumes) { volumes.firstOrNull { !it.isPrimary } }
    val parsedBatchUrls = remember(draft.batchUrlsText) {
        Formatters.extractAllHttpUrls(draft.batchUrlsText)
    }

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
            onFolderChange(uri.toString(), StoragePathFormatter.formatTreeUri(uri))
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
                onSelectStorageTarget(StorageTarget.SD_CARD, uri.toString(), label)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "New Download",
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onSurface
                )
                TextButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text
                        if (draft.isBatchMode) {
                            if (!pasted.isNullOrBlank()) {
                                val combined = if (draft.batchUrlsText.isBlank()) {
                                    pasted
                                } else {
                                    "${draft.batchUrlsText.trimEnd()}\n$pasted"
                                }
                                onBatchTextChange(combined)
                            }
                        } else {
                            val url = Formatters.extractFirstHttpUrl(pasted) ?: pasted.orEmpty()
                            if (url.isNotBlank()) onUrlChange(url)
                        }
                    }
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (draft.isBatchMode) "Paste List" else "Paste")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !draft.isBatchMode,
                    onClick = { onBatchModeChange(false) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text("Single Link") }
                )
                SegmentedButton(
                    selected = draft.isBatchMode,
                    onClick = { onBatchModeChange(true) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    label = { Text("Batch List") }
                )
            }

            if (draft.isBatchMode) {
                OutlinedTextField(
                    value = draft.batchUrlsText,
                    onValueChange = onBatchTextChange,
                    label = { Text("Paste multiple URLs (one per line)") },
                    placeholder = { Text("https://example.com/file1.zip\nhttps://example.com/file2.mp4") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (parsedBatchUrls.isEmpty()) {
                        "Paste any text or list containing http:// or https:// links"
                    } else {
                        "${parsedBatchUrls.size} valid download links detected"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (parsedBatchUrls.isNotEmpty()) cs.primary else cs.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            } else {
                OutlinedTextField(
                    value = draft.url,
                    onValueChange = onUrlChange,
                    label = { Text("Download URL") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Inspect or yt-dlp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onProbeUrl,
                        enabled = draft.url.isNotBlank() && !draft.isProbing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (draft.isProbing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Search, null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Inspect File", maxLines = 1)
                    }

                    if (BuildConfig.ENABLE_YTDLP) {
                    Button(
                        onClick = onFetchYtDlp,
                        enabled = draft.url.isNotBlank() && !draft.isExtractingYtDlp,
                        shape = RoundedCornerShape(14.dp),
                        colors = if (draft.isLikelyMediaSite) {
                            ButtonDefaults.buttonColors(
                                containerColor = cs.tertiary,
                                contentColor = cs.onTertiary
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (draft.isExtractingYtDlp) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isYtDlpEnabled) "Video Qualities" else "yt-dlp + FFmpeg",
                            maxLines = 1
                        )
                    }
                    }
                }
            }

            if (BuildConfig.ENABLE_YTDLP && draft.isLikelyMediaSite && !isYtDlpEnabled && draft.ytDlpInfo == null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.tertiaryContainer)
                ) {
                    Text(
                        text = "Media site detected. Tap \"yt-dlp + FFmpeg\" to pick resolution, or Start Download to use the bundled yt-dlp + FFmpeg pack automatically.",
                        color = cs.onTertiaryContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            draft.probeError?.let { err ->
                Text(text = err, color = cs.error, style = MaterialTheme.typography.labelMedium)
            }
            draft.ytDlpError?.let { err ->
                Text(text = err, color = cs.error, style = MaterialTheme.typography.labelMedium)
            }

            draft.probeResult?.let { probe ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Size: ${Formatters.formatBytes(probe.totalBytes)}",
                                color = cs.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (probe.supportsRange) "Multi-segment Resume Supported" else "Single-stream link",
                                color = if (probe.supportsRange) cs.primary else cs.secondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = if (probe.supportsRange) cs.primary else cs.onSurfaceVariant
                        )
                    }
                }
            }

            draft.ytDlpInfo?.let { info ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!info.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = info.thumbnailUrl,
                                    contentDescription = info.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 88.dp, height = 54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.title,
                                    color = cs.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                val meta = listOfNotNull(
                                    info.uploader?.takeIf { it.isNotBlank() },
                                    Formatters.formatDuration(info.durationSec).takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        color = cs.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            info.presets.forEach { preset ->
                                val selected = draft.selectedPreset?.id == preset.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectPreset(preset) },
                                    label = { Text("${preset.label} • ${preset.extHint.uppercase()}") },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                    } else null
                                )
                            }
                        }
                    }
                }
            }

            if (!draft.isBatchMode) {
                OutlinedTextField(
                    value = draft.customFileName,
                    onValueChange = onFileNameChange,
                    label = { Text("File Name (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Material 3 Segmented Storage Volume Selector (Internal vs SD Card)
            val internalFree = internalVol?.freeBytes?.takeIf { it > 0L }
                ?.let { Formatters.formatBytes(it) } ?: "Ready"
            val sdAvailable = sdVol != null
            val sdLabel = when {
                sdVol != null && sdVol.freeBytes > 0L -> "SD (${Formatters.formatBytes(sdVol.freeBytes)})"
                sdAvailable -> "SD Card"
                else -> "SD (None)"
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = draft.storageTarget == StorageTarget.INTERNAL,
                    onClick = { onSelectStorageTarget(StorageTarget.INTERNAL, null, null) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Rounded.PhoneAndroid, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Internal ($internalFree)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                SegmentedButton(
                    selected = draft.storageTarget == StorageTarget.SD_CARD,
                    enabled = sdAvailable,
                    onClick = {
                        onSelectStorageTarget(StorageTarget.SD_CARD, null, null)
                        if (!hasSavedSdFolder) {
                            sdCardPicker.launch(StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol))
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Rounded.SdCard, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(sdLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }

            // Save Location Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (draft.storageTarget == StorageTarget.SD_CARD && sdVol != null) {
                            sdCardPicker.launch(StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol))
                        } else {
                            folderPicker.launch(null)
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = cs.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Save Location", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Text(
                            text = draft.customFolderLabel ?: "Downloads/Velo",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = cs.onSurface
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (draft.storageTarget == StorageTarget.SD_CARD && sdVol != null) {
                                sdCardPicker.launch(StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol))
                            } else {
                                folderPicker.launch(null)
                            }
                        }
                    ) {
                        Text("Change")
                    }
                }
            }

            if (draft.ytDlpInfo == null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Parallel Connections", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                            Text(
                                "${draft.segmentCount} threads",
                                color = cs.primary,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Slider(
                            value = draft.segmentCount.toFloat(),
                            onValueChange = { onSegmentsChange(it.roundToInt()) },
                            valueRange = 1f..16f,
                            steps = 14
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Start Time", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val schedules = listOf(0 to "Now", 15 to "+15m", 60 to "+1h", 180 to "+3h")
                    schedules.forEach { (mins, label) ->
                        val active = draft.scheduleDelayMinutes == mins
                        FilterChip(
                            selected = active,
                            onClick = { onScheduleDelayChange(mins) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showAdvancedHeaders = !showAdvancedHeaders }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Advanced Headers (Referer, Cookie, User-Agent)",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium
                )
                Icon(
                    imageVector = if (showAdvancedHeaders) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = showAdvancedHeaders) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.referer,
                        onValueChange = { onHeadersChange(it, draft.userAgent, draft.cookie) },
                        label = { Text("Referer") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.cookie,
                        onValueChange = { onHeadersChange(draft.referer, draft.userAgent, it) },
                        label = { Text("Cookie") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.userAgent,
                        onValueChange = { onHeadersChange(draft.referer, it, draft.cookie) },
                        label = { Text("User-Agent") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.expectedChecksum,
                        onValueChange = onChecksumChange,
                        label = { Text("Expected SHA-256 or MD5 (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    if (draft.isBatchMode) onStartBatchDownload() else onStartDownload()
                },
                enabled = if (draft.isBatchMode) {
                    parsedBatchUrls.isNotEmpty()
                } else {
                    draft.url.trim().startsWith("http", ignoreCase = true)
                },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                val buttonLabel = when {
                    draft.isBatchMode -> "Queue ${parsedBatchUrls.size} Downloads"
                    draft.scheduleDelayMinutes > 0 -> "Schedule Download"
                    BuildConfig.ENABLE_YTDLP && (draft.ytDlpInfo != null || (draft.isLikelyMediaSite && isYtDlpEnabled)) -> "Download Video (yt-dlp)"
                    else -> "Start Download"
                }
                Text(text = buttonLabel, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
