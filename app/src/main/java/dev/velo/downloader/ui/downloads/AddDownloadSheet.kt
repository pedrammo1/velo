package dev.velo.downloader.ui.downloads

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.velo.downloader.engine.StoragePathFormatter
import dev.velo.downloader.engine.StorageVolumeHelper
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.LocalVeloPalette
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDownloadSheet(
    draft: AddSheetDraft,
    isYtDlpEnabled: Boolean,
    hasSavedSdFolder: Boolean,
    onDismiss: () -> Unit,
    onUrlChange: (String) -> Unit,
    onFileNameChange: (String) -> Unit,
    onSegmentsChange: (Int) -> Unit,
    onHeadersChange: (String, String, String) -> Unit,
    onScheduleDelayChange: (Int) -> Unit,
    onProbeUrl: () -> Unit,
    onFetchYtDlp: () -> Unit,
    onSelectPreset: (dev.velo.downloader.extensions.ytdlp.YtDlpFormatPreset) -> Unit,
    onFolderChange: (String?, String?) -> Unit,
    onSelectStorageTarget: (StorageTarget, String?, String?) -> Unit,
    onStartDownload: () -> Unit
) {
    val palette = LocalVeloPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAdvancedHeaders by remember { mutableStateOf(false) }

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

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.blue,
        unfocusedBorderColor = palette.divider,
        focusedContainerColor = palette.cardElevated,
        unfocusedContainerColor = palette.cardElevated,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                    color = palette.textPrimary
                )
                TextButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text
                        val url = Formatters.extractFirstHttpUrl(pasted) ?: pasted.orEmpty()
                        if (url.isNotBlank()) onUrlChange(url)
                    }
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paste")
                }
            }

            OutlinedTextField(
                value = draft.url,
                onValueChange = onUrlChange,
                label = { Text("Download URL") },
                placeholder = { Text("https://...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            // Action row: Inspect direct link OR Fetch via yt-dlp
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

                Button(
                    onClick = onFetchYtDlp,
                    enabled = draft.url.isNotBlank() && !draft.isExtractingYtDlp,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (draft.isLikelyMediaSite) palette.purple else palette.cardElevated,
                        contentColor = if (draft.isLikelyMediaSite) Color.White else palette.textPrimary
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    if (draft.isExtractingYtDlp) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isYtDlpEnabled) "yt-dlp Formats" else "Enable yt-dlp",
                        maxLines = 1
                    )
                }
            }

            if (draft.isLikelyMediaSite && !isYtDlpEnabled && draft.ytDlpInfo == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.purple.copy(alpha = 0.12f))
                        .border(0.6.dp, palette.purple.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Media site detected. Tap \"Enable yt-dlp\" above to extract video/audio qualities with the optional yt-dlp extension.",
                        color = palette.textPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            draft.probeError?.let { err ->
                Text(text = err, color = palette.red, style = MaterialTheme.typography.labelMedium)
            }
            draft.ytDlpError?.let { err ->
                Text(text = err, color = palette.red, style = MaterialTheme.typography.labelMedium)
            }

            // Probe summary card
            draft.probeResult?.let { probe ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.cardElevated)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Size: ${Formatters.formatBytes(probe.totalBytes)}",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (probe.supportsRange) "Multi-segment Resume Supported" else "Single-stream link",
                            color = if (probe.supportsRange) palette.green else palette.orange,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = if (probe.supportsRange) palette.green else palette.textSecondary
                    )
                }
            }

            // yt-dlp extracted media preview & quality pills
            draft.ytDlpInfo?.let { info ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.cardElevated)
                        .padding(12.dp),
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
                                color = palette.textPrimary,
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
                                    color = palette.textSecondary,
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
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) palette.blue else palette.card
                                    )
                                    .clickable { onSelectPreset(preset) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    color = if (selected) Color.White else palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = preset.subtitle,
                                    color = if (selected) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = draft.customFileName,
                onValueChange = onFileNameChange,
                label = { Text("File Name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            // Storage Volume Selector (Internal Storage vs. SD Card)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val internalSelected = draft.storageTarget == StorageTarget.INTERNAL
                val internalFree = internalVol?.freeBytes?.takeIf { it > 0L }
                    ?.let { "${Formatters.formatBytes(it)} free" } ?: "Default"
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (internalSelected) palette.blue.copy(alpha = 0.16f) else palette.cardElevated
                        )
                        .border(
                            width = if (internalSelected) 1.2.dp else 0.5.dp,
                            color = if (internalSelected) palette.blue else palette.divider,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectStorageTarget(StorageTarget.INTERNAL, null, null) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        tint = if (internalSelected) palette.blue else palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Internal",
                            color = if (internalSelected) palette.blue else palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = internalFree,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                val sdSelected = draft.storageTarget == StorageTarget.SD_CARD
                val sdAvailable = sdVol != null
                val sdSub = when {
                    sdVol != null && sdVol.freeBytes > 0L -> "${Formatters.formatBytes(sdVol.freeBytes)} free"
                    sdAvailable -> "Tap to choose"
                    else -> "Not mounted"
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                sdSelected -> palette.green.copy(alpha = 0.16f)
                                else -> palette.cardElevated
                            }
                        )
                        .border(
                            width = if (sdSelected) 1.2.dp else 0.5.dp,
                            color = if (sdSelected) palette.green else palette.divider,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(enabled = sdAvailable) {
                            onSelectStorageTarget(StorageTarget.SD_CARD, null, null)
                            if (!hasSavedSdFolder) {
                                sdCardPicker.launch(StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SdCard,
                        contentDescription = null,
                        tint = when {
                            sdSelected -> palette.green
                            sdAvailable -> palette.textSecondary
                            else -> palette.textTertiary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "SD Card",
                            color = when {
                                sdSelected -> palette.green
                                sdAvailable -> palette.textPrimary
                                else -> palette.textTertiary
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = sdSub,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Save Location selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.cardElevated)
                    .clickable {
                        if (draft.storageTarget == StorageTarget.SD_CARD && sdVol != null) {
                            sdCardPicker.launch(StorageVolumeHelper.createFolderPickerIntentForVolume(sdVol))
                        } else {
                            folderPicker.launch(null)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = palette.blue,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Save Location",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = draft.customFolderLabel ?: "Downloads/Velo",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.blue.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Change",
                        color = palette.blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Connections slider (when using direct multi-segment engine)
            if (draft.ytDlpInfo == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.cardElevated)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Parallel Connections",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${draft.segmentCount} threads",
                            color = palette.blue,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Slider(
                        value = draft.segmentCount.toFloat(),
                        onValueChange = { onSegmentsChange(it.roundToInt()) },
                        valueRange = 1f..16f,
                        steps = 14,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.blue,
                            activeTrackColor = palette.blue
                        )
                    )
                }
            }

            // Quick Schedule Pills
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Start Time",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val schedules = listOf(0 to "Now", 15 to "+15m", 60 to "+1h", 180 to "+3h")
                    schedules.forEach { (mins, label) ->
                        val active = draft.scheduleDelayMinutes == mins
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) palette.blue else palette.cardElevated)
                                .clickable { onScheduleDelayChange(mins) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Advanced Headers toggle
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
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
                Icon(
                    imageVector = if (showAdvancedHeaders) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = palette.textSecondary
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
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.cookie,
                        onValueChange = { onHeadersChange(draft.referer, draft.userAgent, it) },
                        label = { Text("Cookie") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.userAgent,
                        onValueChange = { onHeadersChange(draft.referer, it, draft.cookie) },
                        label = { Text("User-Agent") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = onStartDownload,
                enabled = draft.url.trim().startsWith("http", ignoreCase = true),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.blue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                val buttonLabel = when {
                    draft.scheduleDelayMinutes > 0 -> "Schedule Download"
                    draft.ytDlpInfo != null || (draft.isLikelyMediaSite && isYtDlpEnabled) -> "Download Video (yt-dlp)"
                    else -> "Start Download"
                }
                Text(
                    text = buttonLabel,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}
