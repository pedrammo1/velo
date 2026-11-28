package dev.velo.downloader.ui.files

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.velo.downloader.data.db.DownloadWithSegments
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.AppleGroupedSection
import dev.velo.downloader.ui.theme.AppleSectionDivider
import dev.velo.downloader.ui.theme.AppleSettingsRow
import dev.velo.downloader.ui.theme.CategoryBadgeIcon
import dev.velo.downloader.ui.theme.LiquidGlassSurface
import dev.velo.downloader.ui.theme.LocalVeloPalette
import dev.velo.downloader.ui.theme.applePressScale
import java.text.DateFormat
import java.util.Date

private enum class FileSortOrder(val label: String) {
    NEWEST("Newest First"),
    LARGEST("Largest First"),
    NAME("Name (A–Z)")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    completedItems: List<DownloadWithSegments>,
    hazeState: HazeState,
    onOpenFile: (DownloadWithSegments) -> Unit,
    onOpenWithFile: (DownloadWithSegments) -> Unit,
    onShareFile: (DownloadWithSegments) -> Unit,
    onShareMultiple: (List<DownloadWithSegments>) -> Unit,
    onRenameFile: (DownloadWithSegments, String) -> Unit,
    onDeleteFile: (Long, Boolean) -> Unit,
    onDeleteMultiple: (List<Long>, Boolean) -> Unit
) {
    val palette = LocalVeloPalette.current
    val clipboard = LocalClipboardManager.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<FileCategory?>(null) }
    var sortOrder by remember { mutableStateOf(FileSortOrder.NEWEST) }
    var isGridView by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    var isMultiSelect by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    var actionTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var renameTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var infoTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var singleDeleteTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }

    val filteredFiles = remember(completedItems, searchQuery, selectedCategory, sortOrder) {
        val query = searchQuery.trim().lowercase()
        val matched = completedItems.filter { item ->
            val dl = item.download
            val catOk = selectedCategory == null || dl.category == selectedCategory
            val qOk = query.isEmpty() || dl.fileName.lowercase().contains(query)
            catOk && qOk
        }
        when (sortOrder) {
            FileSortOrder.NEWEST -> matched.sortedByDescending { it.download.completedAtMillis ?: it.download.createdAtMillis }
            FileSortOrder.LARGEST -> matched.sortedByDescending { maxOf(it.download.totalBytes, it.download.downloadedBytes) }
            FileSortOrder.NAME -> matched.sortedBy { it.download.fileName.lowercase() }
        }
    }

    val totalBytes = remember(completedItems) {
        completedItems.sumOf { maxOf(it.download.totalBytes, it.download.downloadedBytes).coerceAtLeast(0L) }
    }

    fun toggleSelection(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
        ) {
            // Top Header
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Files",
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "${completedItems.size} files • ${Formatters.formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.bodyMedium.merge(
                                TextStyle(fontFeatureSettings = "tnum")
                            ),
                            color = palette.textSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilesHeaderButton(
                            icon = Icons.Rounded.Checklist,
                            tint = if (isMultiSelect) Color.White else palette.blue,
                            bgColor = if (isMultiSelect) palette.blue else palette.card,
                            contentDescription = "Select",
                            onClick = {
                                isMultiSelect = !isMultiSelect
                                if (!isMultiSelect) selectedIds = emptySet()
                            }
                        )
                        FilesHeaderButton(
                            icon = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            tint = palette.blue,
                            bgColor = palette.card,
                            contentDescription = "Toggle View",
                            onClick = { isGridView = !isGridView }
                        )
                        Box {
                            FilesHeaderButton(
                                icon = Icons.AutoMirrored.Rounded.Sort,
                                tint = palette.blue,
                                bgColor = palette.card,
                                contentDescription = "Sort",
                                onClick = { showSortMenu = true }
                            )
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                FileSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.label,
                                                fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal,
                                                color = if (order == sortOrder) palette.blue else palette.textPrimary
                                            )
                                        },
                                        onClick = {
                                            sortOrder = order
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Search Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(palette.card)
                        .border(0.6.dp, palette.divider, CircleShape)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(palette.blue),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search downloaded files...",
                                    color = palette.textSecondary,
                                    fontSize = 14.sp
                                )
                            }
                            inner()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = palette.textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }

                // Category Chips with counts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FileCategoryChip(
                        label = "All (${completedItems.size})",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null }
                    )
                    FileCategory.entries.forEach { cat ->
                        val count = completedItems.count { it.download.category == cat }
                        if (count > 0) {
                            FileCategoryChip(
                                label = "${cat.label} ($count)",
                                selected = selectedCategory == cat,
                                onClick = {
                                    selectedCategory = if (selectedCategory == cat) null else cat
                                }
                            )
                        }
                    }
                }
            }

            // Content: Empty, List, or Grid
            if (filteredFiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(palette.blue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = palette.blue,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            text = if (completedItems.isEmpty()) "No Downloaded Files" else "No Matching Files",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (completedItems.isEmpty()) {
                                "Finished downloads will appear here with quick Open, Share, Rename, and Delete controls."
                            } else {
                                "Try clearing your search or category filter."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (isMultiSelect) 168.dp else 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredFiles, key = { it.download.id }) { item ->
                        val selected = item.download.id in selectedIds
                        FileGridCard(
                            item = item,
                            isMultiSelect = isMultiSelect,
                            selected = selected,
                            onClick = {
                                if (isMultiSelect) toggleSelection(item.download.id)
                                else onOpenFile(item)
                            },
                            onMoreClick = { actionTarget = item }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (isMultiSelect) 168.dp else 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredFiles, key = { it.download.id }) { item ->
                        val selected = item.download.id in selectedIds
                        FileListCard(
                            item = item,
                            isMultiSelect = isMultiSelect,
                            selected = selected,
                            onClick = {
                                if (isMultiSelect) toggleSelection(item.download.id)
                                else onOpenFile(item)
                            },
                            onMoreClick = { actionTarget = item }
                        )
                    }
                }
            }
        }

        // Multi-Select Floating Liquid Glass Bar
        AnimatedVisibility(
            visible = isMultiSelect && selectedIds.isNotEmpty(),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 20.dp, end = 20.dp)
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                hazeState = hazeState,
                shape = CircleShape,
                blurRadius = 24.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${selectedIds.size} selected",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.blue.copy(alpha = 0.16f))
                                .clickable {
                                    val chosen = completedItems.filter { it.download.id in selectedIds }
                                    onShareMultiple(chosen)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Share, null, tint = palette.blue, modifier = Modifier.size(16.dp))
                            Text("Share", color = palette.blue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.red.copy(alpha = 0.16f))
                                .clickable { showBatchDeleteDialog = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, null, tint = palette.red, modifier = Modifier.size(16.dp))
                            Text("Delete", color = palette.red, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    // File Actions Sheet
    actionTarget?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            containerColor = palette.card,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    CategoryBadgeIcon(category = target.download.category, size = 42.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.download.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sizeBytes = maxOf(target.download.totalBytes, target.download.downloadedBytes)
                        Text(
                            text = "${Formatters.formatBytes(sizeBytes)} • ${target.download.category.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                    }
                }

                AppleGroupedSection {
                    AppleSettingsRow(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        iconTint = palette.blue,
                        title = "Open",
                        onClick = {
                            actionTarget = null
                            onOpenFile(target)
                        },
                        trailing = {}
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.OpenWith,
                        iconTint = palette.indigo,
                        title = "Open With...",
                        onClick = {
                            actionTarget = null
                            onOpenWithFile(target)
                        },
                        trailing = {}
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.Share,
                        iconTint = palette.green,
                        title = "Share File",
                        onClick = {
                            actionTarget = null
                            onShareFile(target)
                        },
                        trailing = {}
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.DriveFileRenameOutline,
                        iconTint = palette.orange,
                        title = "Rename",
                        onClick = {
                            actionTarget = null
                            renameTarget = target
                        },
                        trailing = {}
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.Info,
                        iconTint = palette.aqua,
                        title = "File Info",
                        onClick = {
                            actionTarget = null
                            infoTarget = target
                        },
                        trailing = {}
                    )
                }

                AppleGroupedSection {
                    AppleSettingsRow(
                        icon = Icons.Rounded.DeleteOutline,
                        iconTint = palette.red,
                        title = "Delete",
                        onClick = {
                            actionTarget = null
                            singleDeleteTarget = target
                        },
                        trailing = {}
                    )
                }
            }
        }
    }

    renameTarget?.let { target ->
        var newName by remember(target.download.id) { mutableStateOf(target.download.fileName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename File") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("File Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onRenameFile(target, newName.trim())
                            renameTarget = null
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    infoTarget?.let { target ->
        val dl = target.download
        val sizeBytes = maxOf(dl.totalBytes, dl.downloadedBytes)
        val formattedDate = remember(dl.completedAtMillis, dl.createdAtMillis) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(dl.completedAtMillis ?: dl.createdAtMillis))
        }
        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text("File Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoLine("Name", dl.fileName)
                    InfoLine("Size", Formatters.formatBytes(sizeBytes))
                    InfoLine("Category", dl.category.label)
                    InfoLine("Completed", formattedDate)
                    InfoLine("Location", dl.outputUri ?: "Unknown")
                    InfoLine("Source URL", dl.url)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(dl.url))
                    infoTarget = null
                }) { Text("Copy URL") }
            },
            dismissButton = {
                TextButton(onClick = { infoTarget = null }) { Text("Close") }
            }
        )
    }

    singleDeleteTarget?.let { target ->
        var deleteFromDevice by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { singleDeleteTarget = null },
            title = { Text("Delete File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Delete \"${target.download.fileName}\"?")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { deleteFromDevice = !deleteFromDevice }
                    ) {
                        Checkbox(checked = deleteFromDevice, onCheckedChange = { deleteFromDevice = it })
                        Text("Also delete file from device storage")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFile(target.download.id, deleteFromDevice)
                    singleDeleteTarget = null
                }) { Text("Delete", color = palette.red) }
            },
            dismissButton = {
                TextButton(onClick = { singleDeleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showBatchDeleteDialog) {
        var deleteFromDevice by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text("Delete ${selectedIds.size} Files") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Remove ${selectedIds.size} selected files?")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { deleteFromDevice = !deleteFromDevice }
                    ) {
                        Checkbox(checked = deleteFromDevice, onCheckedChange = { deleteFromDevice = it })
                        Text("Also delete files from device storage")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteMultiple(selectedIds.toList(), deleteFromDevice)
                    selectedIds = emptySet()
                    isMultiSelect = false
                    showBatchDeleteDialog = false
                }) { Text("Delete All", color = palette.red) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FilesHeaderButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bgColor: Color,
    contentDescription: String,
    onClick: () -> Unit
) {
    val palette = LocalVeloPalette.current
    Box(
        modifier = Modifier
            .size(38.dp)
            .applePressScale()
            .clip(CircleShape)
            .background(bgColor)
            .border(0.5.dp, palette.divider, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun FileCategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalVeloPalette.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) palette.blue else palette.card)
            .border(0.5.dp, if (selected) palette.blue else palette.divider, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun FileListCard(
    item: DownloadWithSegments,
    isMultiSelect: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val palette = LocalVeloPalette.current
    val dl = item.download
    val sizeBytes = maxOf(dl.totalBytes, dl.downloadedBytes)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .applePressScale()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .border(
                width = if (selected) 1.6.dp else 0.6.dp,
                color = if (selected) palette.blue else palette.divider,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isMultiSelect) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) palette.blue else palette.textTertiary,
                modifier = Modifier.size(22.dp)
            )
        }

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
            Text(
                text = "${Formatters.formatBytes(sizeBytes)} • ${dl.category.label}",
                color = palette.textSecondary,
                style = MaterialTheme.typography.labelMedium.merge(
                    TextStyle(fontFeatureSettings = "tnum")
                )
            )
        }

        if (!isMultiSelect) {
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "File Actions",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun FileGridCard(
    item: DownloadWithSegments,
    isMultiSelect: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val palette = LocalVeloPalette.current
    val dl = item.download
    val sizeBytes = maxOf(dl.totalBytes, dl.downloadedBytes)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .applePressScale()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .border(
                width = if (selected) 1.6.dp else 0.6.dp,
                color = if (selected) palette.blue else palette.divider,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            if (!dl.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = dl.thumbnailUrl,
                    contentDescription = dl.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                CategoryBadgeIcon(category = dl.category, size = 48.dp)
            }

            if (isMultiSelect) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) palette.blue else palette.textTertiary,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Actions",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = dl.fileName,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatBytes(sizeBytes),
                color = palette.textSecondary,
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val palette = LocalVeloPalette.current
    Column {
        Text(text = label, color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(text = value, color = palette.textPrimary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
