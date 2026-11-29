package dev.velo.downloader.ui.downloads

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.velo.downloader.data.db.DownloadStatus
import dev.velo.downloader.data.db.DownloadWithSegments
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.engine.ConnectionLaneSnapshot
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.CategoryAvatar
import dev.velo.downloader.ui.theme.ConnectionLanesPanel
import dev.velo.downloader.ui.theme.SegmentProgressStrip
import dev.velo.downloader.ui.theme.ServerLatencyBadge
import dev.velo.downloader.ui.theme.SpeedSparklineChart
import dev.velo.downloader.ui.theme.m3PressScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    uiState: DownloadsUiState,
    onSelectTab: (DownloadTabFilter) -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSlowLane: () -> Unit,
    onBoostPriority: (Long) -> Unit,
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
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val fabExpanded by remember {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 80 }
    }

    var expandedId by remember { mutableStateOf<Long?>(null) }
    var refreshTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var deleteTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var showSearch by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Velo",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = {
                            if (showSearch && uiState.searchQuery.isNotBlank()) {
                                onSearchQueryChange("")
                            }
                            showSearch = !showSearch
                        }
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search downloads"
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    FilledTonalIconButton(onClick = onPauseAll) {
                        Icon(Icons.Rounded.Pause, contentDescription = "Pause All")
                    }
                    Spacer(Modifier.width(4.dp))
                    FilledTonalIconButton(onClick = onResumeAll) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume All")
                    }
                    Spacer(Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = cs.background,
                    scrolledContainerColor = cs.surfaceContainer
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onOpenQuickAdd,
                expanded = fabExpanded,
                icon = { Icon(Icons.Rounded.Add, contentDescription = "New Download") },
                text = { Text("Download") },
                containerColor = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showSearch || uiState.searchQuery.isNotBlank()) {
                item(key = "search_bar") {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Filter downloads by name or domain...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Expressive M3 Hero Status Strip
            item(key = "hero_status") {
                val slowLane = uiState.settings.slowLaneEnabled
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (uiState.activeCount > 0) cs.primaryContainer else cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(44.dp)
                            ) {
                                if (uiState.activeCount > 0) {
                                    CircularProgressIndicator(
                                        progress = { uiState.overallActiveProgress.coerceIn(0.03f, 1f) },
                                        strokeWidth = 3.5.dp,
                                        trackColor = cs.onPrimaryContainer.copy(alpha = 0.16f),
                                        color = cs.primary,
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.activeCount > 0) cs.primary else cs.surfaceContainerHighest,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Speed,
                                            contentDescription = null,
                                            tint = if (uiState.activeCount > 0) cs.onPrimary else cs.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Column {
                                Text(
                                    text = if (uiState.activeCount > 0) {
                                        "↓ ${Formatters.formatSpeed(uiState.totalActiveSpeed)}"
                                    } else {
                                        "Ready to download"
                                    },
                                    style = MaterialTheme.typography.titleMedium.merge(
                                        TextStyle(fontFeatureSettings = "tnum")
                                    ),
                                    color = if (uiState.activeCount > 0) cs.onPrimaryContainer else cs.onSurface
                                )
                                Text(
                                    text = "${uiState.activeCount} active • ${uiState.completedItems.size} completed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (uiState.activeCount > 0) {
                                        cs.onPrimaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        cs.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        FilterChip(
                            selected = slowLane,
                            onClick = onToggleSlowLane,
                            label = {
                                Text(
                                    text = if (slowLane) {
                                        "🐢 ${uiState.settings.slowLaneKbps}K"
                                    } else {
                                        "⚡ Full"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
            // Clipboard Detection Card
            item(key = "clipboard_banner") {
                AnimatedVisibility(
                    visible = !uiState.clipboardUrl.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy)),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val clipUrl = uiState.clipboardUrl.orEmpty()
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = cs.primaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = cs.onPrimaryContainer
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Link detected in clipboard",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onPrimaryContainer
                                )
                                Text(
                                    text = clipUrl,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { onOpenClipboardUrl(clipUrl) }) {
                                Text("Download", fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = onDismissClipboard,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Material 3 Segmented Filter
            item(key = "segmented_filter") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DownloadTabFilter.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = uiState.selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = DownloadTabFilter.entries.size
                            ),
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Category Filter Chips
            item(key = "category_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allSelected = uiState.selectedCategory == null
                    FilterChip(
                        selected = allSelected,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All Types") },
                        leadingIcon = if (allSelected) {
                            { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                    FileCategory.entries.forEach { cat ->
                        val selected = uiState.selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(cat.label) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }
            }

            if (uiState.items.isEmpty()) {
                item(key = "empty_state") {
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
                        lanes = uiState.liveLanes[dl.id].orEmpty(),
                        expanded = expandedId == dl.id,
                        onToggleExpand = {
                            expandedId = if (expandedId == dl.id) null else dl.id
                        },
                        onPause = { onPause(dl.id) },
                        onResume = { onResume(dl.id) },
                        onBoostPriority = { onBoostPriority(dl.id) },
                        onOpen = { onOpenFile(item) },
                        onShare = { onShareFile(item) },
                        onRequestRefreshLink = { refreshTarget = item },
                        onRequestDelete = { deleteTarget = item },
                        modifier = Modifier.animateItem(
                            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            placementSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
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
private fun DownloadCard(
    item: DownloadWithSegments,
    speedSamples: List<Float>,
    lanes: List<ConnectionLaneSnapshot>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onBoostPriority: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRequestRefreshLink: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val dl = item.download

    val targetStatusColor = when (dl.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING -> cs.primary
        DownloadStatus.MERGING -> cs.secondary
        DownloadStatus.COMPLETED -> cs.tertiary
        DownloadStatus.PAUSED, DownloadStatus.QUEUED, DownloadStatus.SCHEDULED -> cs.secondary
        DownloadStatus.FAILED, DownloadStatus.CANCELED -> cs.error
    }
    val statusColor by animateColorAsState(targetValue = targetStatusColor, label = "status_color")
    val animProgress by animateFloatAsState(
        targetValue = dl.progressFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dl_progress"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "chevron_rot"
    )

    val isCompleted = dl.status == DownloadStatus.COMPLETED

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .clickable {
                if (isCompleted) onOpen() else onToggleExpand()
            }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    CategoryAvatar(category = dl.category, size = 46.dp)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dl.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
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
                            color = cs.onSurfaceVariant,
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

                if (isCompleted) {
                    IconButton(onClick = onToggleExpand) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More Options",
                            tint = cs.onSurfaceVariant
                        )
                    }
                } else {
                    FilledTonalIconButton(
                        onClick = {
                            if (dl.isActive) onPause() else onResume()
                        }
                    ) {
                        Icon(
                            imageVector = if (dl.isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = statusColor
                        )
                    }
                }
            }

            if (dl.status != DownloadStatus.COMPLETED) {
                val pct = (dl.progressFraction * 100f).toInt().coerceIn(0, 100)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { animProgress.coerceIn(0.02f, 1f) },
                        color = statusColor,
                        trackColor = cs.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${dl.segmentCount} threads • ${if (dl.supportsRange) "Resumable" else "Single"}",
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (dl.totalBytes > 0L) {
                                Text(
                                    text = "$pct%",
                                    color = cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall.merge(
                                        TextStyle(fontFeatureSettings = "tnum")
                                    )
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(chevronRotation)
                            )
                        }
                    }
                }
            }

            if (expanded) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (dl.serverLatencyMs > 0L || dl.priority > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ServerLatencyBadge(latencyMs = dl.serverLatencyMs)
                            if (dl.priority > 1) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = cs.tertiaryContainer
                                ) {
                                    Text(
                                        text = "⚡ Urgent",
                                        color = cs.onTertiaryContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (lanes.isNotEmpty()) {
                        ConnectionLanesPanel(
                            lanes = lanes,
                            totalBytes = dl.totalBytes
                        )
                    } else if (item.segments.size > 1) {
                        Text(
                            text = "Segment Threads (${item.segments.size})",
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium
                        )
                        SegmentProgressStrip(segments = item.segments)
                    }

                    if (speedSamples.size >= 2) {
                        SpeedSparklineChart(samples = speedSamples)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (dl.status == DownloadStatus.COMPLETED) {
                            FilledTonalButton(
                                onClick = onShare,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Share", maxLines = 1)
                            }
                        } else if (dl.status == DownloadStatus.QUEUED && dl.priority < 2) {
                            FilledTonalButton(
                                onClick = onBoostPriority,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Boost", maxLines = 1)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onRequestRefreshLink,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Refresh", maxLines = 1)
                            }
                        }

                        FilledTonalButton(
                            onClick = { clipboard.setText(AnnotatedString(dl.url)) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy", maxLines = 1)
                        }

                        FilledTonalIconButton(onClick = onRequestDelete) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete",
                                tint = cs.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDownloadsState(onAddClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = cs.primaryContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = null,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Text(
            text = "No Downloads Yet",
            style = MaterialTheme.typography.headlineMedium,
            color = cs.onBackground
        )
        Text(
            text = "Tap Download, paste any URL, or browse the web with Velo's built-in AdBlock browser.",
            color = cs.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Button(onClick = onAddClick) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Download")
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
            ) { Text("Resume") }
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
                        Text("Also delete file from device storage")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(deleteFile) }) {
                Text("Remove", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
