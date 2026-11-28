package dev.velo.downloader.ui.downloads

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.velo.downloader.data.db.DownloadStatus
import dev.velo.downloader.data.db.DownloadWithSegments
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.AppleSegmentedControl
import dev.velo.downloader.ui.theme.CategoryBadgeIcon
import dev.velo.downloader.ui.theme.LiquidGlassSurface
import dev.velo.downloader.ui.theme.LocalVeloPalette
import dev.velo.downloader.ui.theme.SegmentProgressStrip
import dev.velo.downloader.ui.theme.SpeedSparklineCanvas

@Composable
fun DownloadsScreen(
    uiState: DownloadsUiState,
    hazeState: HazeState,
    onSelectTab: (DownloadTabFilter) -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onDelete: (Long, Boolean) -> Unit,
    onRefreshLink: (Long, String, String?, String?) -> Unit,
    onOpenClipboardUrl: (String) -> Unit,
    onDismissClipboard: () -> Unit,
    onOpenFile: (DownloadWithSegments) -> Unit,
    onShareFile: (DownloadWithSegments) -> Unit,
    onOpenQuickAdd: () -> Unit
) {
    val palette = LocalVeloPalette.current
    var expandedId by remember { mutableStateOf<Long?>(null) }
    var refreshTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var deleteTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Apple Large Title Header
            item {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Velo",
                                style = MaterialTheme.typography.displaySmall,
                                color = palette.textPrimary
                            )
                            val speedLabel = if (uiState.activeCount > 0) {
                                "↓ ${Formatters.formatSpeed(uiState.totalActiveSpeed)} • ${uiState.activeCount} active"
                            } else {
                                "${uiState.items.size} items in library"
                            }
                            Text(
                                text = speedLabel,
                                color = if (uiState.activeCount > 0) palette.aqua else palette.textSecondary,
                                style = MaterialTheme.typography.bodyMedium.merge(
                                    TextStyle(fontFeatureSettings = "tnum")
                                )
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeaderCircleButton(
                                icon = Icons.Rounded.Pause,
                                contentDescription = "Pause All",
                                onClick = onPauseAll
                            )
                            HeaderCircleButton(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume All",
                                onClick = onResumeAll
                            )
                        }
                    }
                }
            }

            // Smart Clipboard Banner
            item {
                AnimatedVisibility(
                    visible = !uiState.clipboardUrl.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val clipUrl = uiState.clipboardUrl.orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        palette.blue.copy(alpha = 0.18f),
                                        palette.aqua.copy(alpha = 0.14f)
                                    )
                                )
                            )
                            .border(0.8.dp, palette.blue.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = palette.blue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Link detected in clipboard",
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = clipUrl,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 12.sp
                            )
                        }
                        TextButton(onClick = { onOpenClipboardUrl(clipUrl) }) {
                            Text("Download", color = palette.blue, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDismissClipboard,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Apple Segmented Filter
            item {
                AppleSegmentedControl(
                    options = DownloadTabFilter.entries.map { it.label },
                    selectedIndex = DownloadTabFilter.entries.indexOf(uiState.selectedTab),
                    onSelect = { idx -> onSelectTab(DownloadTabFilter.entries[idx]) }
                )
            }

            // Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryFilterChip(
                        label = "All Types",
                        selected = uiState.selectedCategory == null,
                        onClick = { onSelectCategory(null) }
                    )
                    FileCategory.entries.forEach { cat ->
                        CategoryFilterChip(
                            label = cat.label,
                            selected = uiState.selectedCategory == cat,
                            onClick = { onSelectCategory(cat) }
                        )
                    }
                }
            }

            if (uiState.items.isEmpty()) {
                item {
                    EmptyDownloadsState(onAddClick = onOpenQuickAdd)
                }
            } else {
                items(
                    items = uiState.items,
                    key = { it.download.id }
                ) { item ->
                    val dl = item.download
                    DownloadCard(
                        item = item,
                        speedSamples = uiState.speedHistory[dl.id].orEmpty(),
                        expanded = expandedId == dl.id,
                        onToggleExpand = {
                            expandedId = if (expandedId == dl.id) null else dl.id
                        },
                        onPause = { onPause(dl.id) },
                        onResume = { onResume(dl.id) },
                        onOpen = { onOpenFile(item) },
                        onShare = { onShareFile(item) },
                        onRequestRefreshLink = { refreshTarget = item },
                        onRequestDelete = { deleteTarget = item }
                    )
                }
            }
        }
    }

    refreshTarget?.let { target ->
        RefreshLinkDialog(
            initialUrl = target.download.url,
            onDismiss = { refreshTarget = null },
            onConfirm = { newUrl, referer, cookie ->
                onRefreshLink(target.download.id, newUrl, referer, cookie)
                refreshTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        DeleteDownloadDialog(
            fileName = target.download.fileName,
            hasOutputFile = !target.download.outputUri.isNullOrBlank(),
            onDismiss = { deleteTarget = null },
            onConfirm = { deleteFile ->
                onDelete(target.download.id, deleteFile)
                deleteTarget = null
            }
        )
    }
}

@Composable
private fun HeaderCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val palette = LocalVeloPalette.current
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(palette.card)
            .border(0.5.dp, palette.divider, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.blue,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalVeloPalette.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) palette.blue else palette.card)
            .border(
                width = 0.5.dp,
                color = if (selected) palette.blue else palette.divider,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else palette.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DownloadCard(
    item: DownloadWithSegments,
    speedSamples: List<Float>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRequestRefreshLink: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val palette = LocalVeloPalette.current
    val clipboard = LocalClipboardManager.current
    val dl = item.download

    val statusColor = when (dl.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING -> palette.blue
        DownloadStatus.MERGING -> palette.aqua
        DownloadStatus.COMPLETED -> palette.green
        DownloadStatus.PAUSED, DownloadStatus.QUEUED, DownloadStatus.SCHEDULED -> palette.orange
        DownloadStatus.FAILED, DownloadStatus.CANCELED -> palette.red
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(palette.card)
            .border(0.6.dp, palette.divider, RoundedCornerShape(22.dp))
            .clickable(onClick = onToggleExpand)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!dl.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = dl.thumbnailUrl,
                    contentDescription = dl.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                CategoryBadgeIcon(category = dl.category, size = 46.dp)
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dl.fileName,
                    color = palette.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val sizeText = when {
                    dl.status == DownloadStatus.COMPLETED && dl.totalBytes > 0L ->
                        Formatters.formatBytes(dl.totalBytes)
                    dl.totalBytes > 0L ->
                        "${Formatters.formatBytes(dl.downloadedBytes)} / ${Formatters.formatBytes(dl.totalBytes)}"
                    dl.downloadedBytes > 0L ->
                        Formatters.formatBytes(dl.downloadedBytes)
                    else -> dl.status.name.lowercase().replaceFirstChar { it.uppercase() }
                }

                val rightMetric = when {
                    dl.status == DownloadStatus.DOWNLOADING && dl.speedBytesPerSec > 0L ->
                        "${Formatters.formatSpeed(dl.speedBytesPerSec)} • ${Formatters.formatEta(dl.etaSeconds)}"
                    dl.status == DownloadStatus.COMPLETED -> "Completed"
                    dl.status == DownloadStatus.FAILED -> dl.errorMessage ?: "Failed"
                    else -> dl.status.name.lowercase().replaceFirstChar { it.uppercase() }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = sizeText,
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.labelMedium.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        )
                    )
                    Text(
                        text = rightMetric,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        )
                    )
                }
            }

            // Primary action button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.14f))
                    .clickable {
                        when {
                            dl.isActive -> onPause()
                            dl.status == DownloadStatus.COMPLETED -> onOpen()
                            else -> onResume()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        dl.isActive -> Icons.Rounded.Pause
                        dl.status == DownloadStatus.COMPLETED -> Icons.AutoMirrored.Rounded.OpenInNew
                        else -> Icons.Rounded.PlayArrow
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Progress bar for active/paused/failed items
        if (dl.status != DownloadStatus.COMPLETED) {
            val pct = (dl.progressFraction * 100f).toInt().coerceIn(0, 100)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(palette.segmentedTrack)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(dl.progressFraction.coerceIn(0.02f, 1f))
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${dl.segmentCount} threads • ${if (dl.supportsRange) "Resumable" else "Single"}",
                        color = palette.textTertiary,
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (dl.totalBytes > 0L) {
                        Text(
                            text = "$pct%",
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.labelSmall.merge(
                                TextStyle(fontFeatureSettings = "tnum")
                            )
                        )
                    }
                }
            }
        }

        // Expanded IDM-style details (segments + live speed chart + quick actions)
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (item.segments.size > 1) {
                    Text(
                        text = "Segment Threads (${item.segments.size})",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                    SegmentProgressStrip(segments = item.segments)
                }

                if (speedSamples.size >= 2) {
                    SpeedSparklineCanvas(samples = speedSamples)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (dl.status == DownloadStatus.COMPLETED) {
                        CardQuickAction(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            tint = palette.blue,
                            onClick = onShare
                        )
                    } else {
                        CardQuickAction(
                            icon = Icons.Rounded.Refresh,
                            label = "Refresh Link",
                            tint = palette.orange,
                            onClick = onRequestRefreshLink
                        )
                    }

                    CardQuickAction(
                        icon = Icons.Rounded.ContentCopy,
                        label = "Copy URL",
                        tint = palette.textSecondary,
                        onClick = { clipboard.setText(AnnotatedString(dl.url)) }
                    )

                    CardQuickAction(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Delete",
                        tint = palette.red,
                        onClick = onRequestDelete
                    )
                }
            }
        }
    }
}

@Composable
private fun CardQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val palette = LocalVeloPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.cardElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(text = label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EmptyDownloadsState(onAddClick: () -> Unit) {
    val palette = LocalVeloPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(palette.blue.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = null,
                tint = palette.blue,
                modifier = Modifier.size(34.dp)
            )
        }
        Text(
            text = "No Downloads Yet",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary
        )
        Text(
            text = "Paste a link, use Velo Browser, or share any URL into Velo for multi-threaded speed.",
            color = palette.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Button(
            onClick = onAddClick,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
        ) {
            Text("Add Download", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RefreshLinkDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String?, String?) -> Unit
) {
    var url by remember { mutableStateOf(initialUrl) }
    var referer by remember { mutableStateOf("") }
    var cookie by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Refresh Expired Link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste a fresh download URL to resume existing segments without losing progress.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("New URL") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = referer,
                    onValueChange = { referer = it },
                    label = { Text("Referer (optional)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = cookie,
                    onValueChange = { cookie = it },
                    label = { Text("Cookie (optional)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (url.trim().startsWith("http")) {
                        onConfirm(url.trim(), referer.ifBlank { null }, cookie.ifBlank { null })
                    }
                }
            ) {
                Text("Resume")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DeleteDownloadDialog(
    fileName: String,
    hasOutputFile: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Boolean) -> Unit
) {
    var deleteFile by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove Download") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Remove \"$fileName\" from Velo?")
                if (hasOutputFile) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { deleteFile = !deleteFile }
                    ) {
                        Checkbox(checked = deleteFile, onCheckedChange = { deleteFile = it })
                        Text("Also delete file from Downloads")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(deleteFile) }) {
                Text("Remove", color = LocalVeloPalette.current.red)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
