package dev.velo.downloader.ui.files

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.velo.downloader.data.db.DownloadWithSegments
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.engine.FileActionHelper
import dev.velo.downloader.engine.FileChecksums
import dev.velo.downloader.ui.common.Formatters
import kotlinx.coroutines.launch
import dev.velo.downloader.ui.theme.CategoryAvatar
import dev.velo.downloader.ui.theme.M3SettingsCard
import dev.velo.downloader.ui.theme.M3SettingsDivider
import dev.velo.downloader.ui.theme.M3SettingsItem
import dev.velo.downloader.ui.theme.m3PressScale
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
    onOpenFile: (DownloadWithSegments) -> Unit,
    onOpenWithFile: (DownloadWithSegments) -> Unit,
    onShareFile: (DownloadWithSegments) -> Unit,
    onShareMultiple: (List<DownloadWithSegments>) -> Unit,
    onRenameFile: (DownloadWithSegments, String) -> Unit,
    onDeleteFile: (Long, Boolean) -> Unit,
    onDeleteMultiple: (List<Long>, Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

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

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text("Files")
                        Text(
                            text = "${completedItems.size} files • ${Formatters.formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.labelMedium.merge(
                                TextStyle(fontFeatureSettings = "tnum")
                            ),
                            color = cs.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = {
                            isMultiSelect = !isMultiSelect
                            if (!isMultiSelect) selectedIds = emptySet()
                        },
                        colors = if (isMultiSelect) {
                            IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary
                            )
                        } else {
                            IconButtonDefaults.filledTonalIconButtonColors()
                        }
                    ) {
                        Icon(Icons.Rounded.Checklist, contentDescription = "Select")
                    }
                    Spacer(Modifier.width(4.dp))
                    FilledTonalIconButton(onClick = { isGridView = !isGridView }) {
                        Icon(
                            imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "Toggle View"
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Box {
                        FilledTonalIconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                        }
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
                                            color = if (order == sortOrder) cs.primary else cs.onSurface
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
                    Spacer(Modifier.width(8.dp))
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = cs.background,
                    scrolledContainerColor = cs.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search downloaded files...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = cs.surfaceContainerLow,
                            unfocusedContainerColor = cs.surfaceContainerLow,
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = cs.primary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val allSelected = selectedCategory == null
                        FilterChip(
                            selected = allSelected,
                            onClick = { selectedCategory = null },
                            label = { Text("All (${completedItems.size})") },
                            leadingIcon = if (allSelected) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                        FileCategory.entries.forEach { cat ->
                            val count = completedItems.count { it.download.category == cat }
                            if (count > 0) {
                                val selected = selectedCategory == cat
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedCategory = if (selected) null else cat },
                                    label = { Text("${cat.label} ($count)") },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                    } else null
                                )
                            }
                        }
                    }
                }

                if (filteredFiles.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 32.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = cs.primaryContainer,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (completedItems.isEmpty()) "No Downloaded Files" else "No Matching Files",
                                style = MaterialTheme.typography.headlineMedium,
                                color = cs.onBackground
                            )
                            Text(
                                text = if (completedItems.isEmpty()) {
                                    "Finished downloads appear here with Open, Open With, Share, Rename, and Delete controls."
                                } else {
                                    "Try clearing your search or category filter."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    AnimatedContent(
                        targetState = isGridView,
                        transitionSpec = {
                            (fadeIn() + scaleIn(initialScale = 0.96f)).togetherWith(fadeOut())
                        },
                        label = "files_view_mode",
                        modifier = Modifier.weight(1f)
                    ) { grid ->
                        if (grid) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = if (isMultiSelect) 92.dp else 24.dp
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
                                        onMoreClick = { actionTarget = item },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = if (isMultiSelect) 92.dp else 24.dp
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
                                        onMoreClick = { actionTarget = item },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Multi-Select Floating M3 Bar
            AnimatedVisibility(
                visible = isMultiSelect && selectedIds.isNotEmpty(),
                enter = fadeIn() + slideInVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy)) { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainerHighest,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${selectedIds.size} selected",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    val chosen = completedItems.filter { it.download.id in selectedIds }
                                    onShareMultiple(chosen)
                                }
                            ) {
                                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Share")
                            }
                            FilledTonalButton(
                                onClick = { showBatchDeleteDialog = true }
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = cs.error, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Delete", color = cs.error)
                            }
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            containerColor = cs.surfaceContainerLow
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
                    CategoryAvatar(category = target.download.category, size = 42.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.download.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sizeBytes = maxOf(target.download.totalBytes, target.download.downloadedBytes)
                        Text(
                            text = "${Formatters.formatBytes(sizeBytes)} • ${target.download.category.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                M3SettingsCard {
                    M3SettingsItem(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        title = "Open",
                        onClick = { actionTarget = null; onOpenFile(target) }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.OpenWith,
                        title = "Open With...",
                        iconContainerColor = cs.secondaryContainer,
                        iconTint = cs.onSecondaryContainer,
                        onClick = { actionTarget = null; onOpenWithFile(target) }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.Share,
                        title = "Share File",
                        iconContainerColor = cs.tertiaryContainer,
                        iconTint = cs.onTertiaryContainer,
                        onClick = { actionTarget = null; onShareFile(target) }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.DriveFileRenameOutline,
                        title = "Rename",
                        onClick = { actionTarget = null; renameTarget = target }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.Info,
                        title = "File Info",
                        iconContainerColor = cs.surfaceContainerHighest,
                        iconTint = cs.onSurfaceVariant,
                        onClick = { actionTarget = null; infoTarget = target }
                    )
                }

                M3SettingsCard {
                    M3SettingsItem(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Delete",
                        iconContainerColor = cs.errorContainer,
                        iconTint = cs.onErrorContainer,
                        onClick = { actionTarget = null; singleDeleteTarget = target }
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
        var checksums by remember(dl.id) { mutableStateOf<FileChecksums?>(null) }
        var isHashing by remember(dl.id) { mutableStateOf(false) }
        var hashError by remember(dl.id) { mutableStateOf(false) }
        var expectedHash by remember(dl.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text("File Info & Integrity") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InfoLine("Name", dl.fileName)
                    InfoLine("Size", Formatters.formatBytes(sizeBytes))
                    InfoLine("Category", dl.category.label)
                    InfoLine("Completed", formattedDate)
                    InfoLine("Location", dl.outputUri ?: "Unknown")
                    InfoLine("Source URL", dl.url)

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = "Verify Checksum (SHA-256 / MD5)",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.primary
                    )

                    if (checksums == null && !isHashing) {
                        OutlinedButton(
                            onClick = {
                                isHashing = true
                                hashError = false
                                coroutineScope.launch {
                                    val computed = FileActionHelper.computeChecksums(context, dl.outputUri)
                                    checksums = computed
                                    hashError = computed == null
                                    isHashing = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Calculate SHA-256 & MD5")
                        }
                    }

                    if (isHashing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Computing file hashes...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    if (hashError) {
                        Text(
                            text = "Could not read file stream to compute checksums.",
                            color = cs.error,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    checksums?.let { hashes ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("SHA-256", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                    IconButton(
                                        onClick = { clipboard.setText(AnnotatedString(hashes.sha256)) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, "Copy SHA-256", modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text(hashes.sha256, style = MaterialTheme.typography.labelSmall, color = cs.onSurface)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("MD5", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                    IconButton(
                                        onClick = { clipboard.setText(AnnotatedString(hashes.md5)) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, "Copy MD5", modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text(hashes.md5, style = MaterialTheme.typography.labelSmall, color = cs.onSurface)
                            }
                        }

                        OutlinedTextField(
                            value = expectedHash,
                            onValueChange = { expectedHash = it.trim().lowercase() },
                            label = { Text("Compare expected SHA-256 or MD5") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (expectedHash.isNotEmpty()) {
                            val matched = expectedHash.equals(hashes.sha256, ignoreCase = true) ||
                                expectedHash.equals(hashes.md5, ignoreCase = true)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (matched) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (matched) cs.primary else cs.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (matched) "Checksum matches!" else "Checksum mismatch",
                                    color = if (matched) cs.primary else cs.error,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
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
                }) { Text("Delete", color = cs.error) }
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
                }) { Text("Delete All", color = cs.error) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FileListCard(
    item: DownloadWithSegments,
    isMultiSelect: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val dl = item.download
    val sizeBytes = maxOf(dl.totalBytes, dl.downloadedBytes)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) cs.primaryContainer.copy(alpha = 0.45f) else cs.surfaceContainerLow
        ),
        border = if (selected) BorderStroke(1.5.dp, cs.primary) else null,
        modifier = modifier
            .fillMaxWidth()
            .m3PressScale()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isMultiSelect) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) cs.primary else cs.onSurfaceVariant
                )
            }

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
                    color = cs.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatBytes(sizeBytes)} • ${dl.category.label}",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    )
                )
            }

            if (!isMultiSelect) {
                IconButton(onClick = onMoreClick) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "File Actions", tint = cs.onSurfaceVariant)
                }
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
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val dl = item.download
    val sizeBytes = maxOf(dl.totalBytes, dl.downloadedBytes)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) cs.primaryContainer.copy(alpha = 0.45f) else cs.surfaceContainerLow
        ),
        border = if (selected) BorderStroke(1.5.dp, cs.primary) else null,
        modifier = modifier
            .fillMaxWidth()
            .m3PressScale()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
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
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    CategoryAvatar(category = dl.category, size = 48.dp)
                }

                if (isMultiSelect) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (selected) cs.primary else cs.onSurfaceVariant
                    )
                } else {
                    IconButton(onClick = onMoreClick, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Actions", tint = cs.onSurfaceVariant)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = dl.fileName,
                    color = cs.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Formatters.formatBytes(sizeBytes),
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.merge(
                        TextStyle(fontFeatureSettings = "tnum")
                    )
                )
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Column {
        Text(text = label, color = cs.primary, style = MaterialTheme.typography.labelSmall)
        Text(text = value, color = cs.onSurface, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
