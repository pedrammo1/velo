package dev.velo.downloader.ui.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.velo.downloader.data.db.BookmarkEntity
import dev.velo.downloader.data.db.HistoryEntity
import dev.velo.downloader.data.prefs.SearchEngine
import dev.velo.downloader.extensions.sniffer.SniffedMedia
import dev.velo.downloader.extensions.sniffer.SniffedMediaType
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.theme.M3SettingsCard
import dev.velo.downloader.ui.theme.M3SettingsDivider
import dev.velo.downloader.ui.theme.M3SettingsItem
import dev.velo.downloader.ui.theme.M3Switch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserStartPage(
    blockedCount: Long,
    ruleCount: Int,
    adBlockEnabled: Boolean,
    isPrivate: Boolean,
    searchEngine: SearchEngine,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    onSelectUrl: (String) -> Unit,
    onOpenPrivacyReport: () -> Unit,
    onAddBookmark: (title: String, url: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkToDelete by remember { mutableStateOf<BookmarkEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (isPrivate) "Private Tab" else "Velo Browser",
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onBackground
                )
                Text(
                    text = if (isPrivate) {
                        "History & third-party cookies are isolated"
                    } else {
                        "Search via ${searchEngine.label} • AdGuard Shield active"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
            if (isPrivate) {
                Surface(
                    shape = CircleShape,
                    color = cs.tertiaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Private",
                            tint = cs.onTertiaryContainer
                        )
                    }
                }
            }
        }

        // AdGuard Privacy Report Card (single clean card — no duplicate search bar!)
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (adBlockEnabled) cs.secondaryContainer else cs.surfaceContainerLow
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenPrivacyReport)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (adBlockEnabled) cs.secondary else cs.surfaceContainerHighest,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (adBlockEnabled) cs.onSecondary else cs.onSurfaceVariant
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (adBlockEnabled) "AdGuard Shield Active" else "AdGuard Shield Paused",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (adBlockEnabled) cs.onSecondaryContainer else cs.onSurface
                    )
                    Text(
                        text = "$blockedCount blocked this session • $ruleCount active rules",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (adBlockEnabled) cs.onSecondaryContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant
                    )
                }
            }
        }

        // Favorites Grid
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Favorites",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onBackground
                )
                FilledTonalButton(
                    onClick = { showAddBookmarkDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                bookmarks.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { bm ->
                            val badgeColor = Color(bm.colorHex)
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cs.surfaceContainerLow,
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(22.dp))
                                    .combinedClickable(
                                        onClick = { onSelectUrl(bm.url) },
                                        onLongClick = { bookmarkToDelete = bm }
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 15.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(badgeColor.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = bm.title.take(1).uppercase(),
                                            color = badgeColor,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = bm.title,
                                        color = cs.onSurface,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Recent History
        if (history.isNotEmpty() && !isPrivate) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent History",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onBackground
                    )
                    TextButton(onClick = onClearHistory) {
                        Text("Clear", color = cs.error)
                    }
                }
                M3SettingsCard {
                    val recent = history.take(6)
                    recent.forEachIndexed { idx, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectUrl(entry.url) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.History, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    color = cs.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.url,
                                    color = cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (idx < recent.lastIndex) {
                            M3SettingsDivider()
                        }
                    }
                }
            }
        }
    }

    if (showAddBookmarkDialog) {
        var title by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBookmarkDialog = false },
            title = { Text("Add Favorite") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Website URL") },
                        placeholder = { Text("https://...") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (url.isNotBlank()) {
                            onAddBookmark(title, url)
                            showAddBookmarkDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddBookmarkDialog = false }) { Text("Cancel") }
            }
        )
    }

    bookmarkToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { bookmarkToDelete = null },
            title = { Text("Remove Favorite") },
            text = { Text("Remove \"${target.title}\" from Favorites?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBookmark(target.id)
                        bookmarkToDelete = null
                    }
                ) { Text("Remove", color = cs.error) }
            },
            dismissButton = {
                TextButton(onClick = { bookmarkToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTabGridOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Surface(
        color = cs.background,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${tabs.size} ${if (tabs.size == 1) "Tab" else "Tabs"}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = cs.onBackground
                        )
                        Text(
                            text = "Swipe left or right on any tab to close",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = onDone) {
                        Text("Done")
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(tabs, key = { it.id }) { tab ->
                        val dismissState = rememberSwipeToDismissBoxState()
                        LaunchedEffect(dismissState.currentValue) {
                            if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                                onCloseTab(tab.id)
                            }
                        }

                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = true,
                            enableDismissFromEndToStart = true,
                            modifier = Modifier.animateItem(),
                            backgroundContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(cs.errorContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Close Tab",
                                        tint = cs.onErrorContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        ) {
                            val isSelected = tab.id == activeTabId
                            val border = when {
                                isSelected && tab.isPrivate -> BorderStroke(2.dp, cs.tertiary)
                                isSelected -> BorderStroke(2.dp, cs.primary)
                                else -> null
                            }
                            Card(
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
                                border = border,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(168.dp)
                                    .clickable { onSelectTab(tab.id) }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (tab.isPrivate) Icons.Rounded.VisibilityOff else Icons.Rounded.Public,
                                                contentDescription = null,
                                                tint = if (tab.isPrivate) cs.tertiary else cs.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = BrowserViewModel.extractDomainLabel(tab.url),
                                                color = cs.onSurfaceVariant,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onCloseTab(tab.id) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Close Tab",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = tab.title,
                                            color = cs.onSurface,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (tab.isStartPage) "Velo Start Page" else tab.url,
                                            color = cs.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (tab.isPrivate) {
                                            Badge(containerColor = cs.tertiaryContainer, contentColor = cs.onTertiaryContainer) {
                                                Text("Private")
                                            }
                                        }
                                        if (tab.desktopMode) {
                                            Badge(containerColor = cs.secondaryContainer, contentColor = cs.onSecondaryContainer) {
                                                Text("Desktop")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = cs.surfaceContainerHighest,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(onClick = { onNewTab(false) }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("New Tab")
                    }
                    FilledTonalButton(onClick = { onNewTab(true) }) {
                        Icon(Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Private")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyReportSheet(
    adBlockEnabled: Boolean,
    isAdBlockBusy: Boolean,
    currentDomain: String,
    isSiteWhitelisted: Boolean,
    ruleCount: Int,
    blockedCount: Long,
    recentBlockedHosts: List<String>,
    onToggleAdBlock: () -> Unit,
    onToggleSiteWhitelist: () -> Unit,
    onUpdateFiltersNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AdGuard Shield",
                        style = MaterialTheme.typography.headlineMedium,
                        color = cs.onSurface
                    )
                    Text(
                        text = "$blockedCount blocked • $ruleCount rules",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.primary
                    )
                }
                M3Switch(checked = adBlockEnabled, onCheckedChange = { onToggleAdBlock() })
            }

            if (currentDomain.isNotEmpty()) {
                M3SettingsCard {
                    M3SettingsItem(
                        icon = Icons.Rounded.Shield,
                        title = "Block ads on $currentDomain",
                        subtitle = if (isSiteWhitelisted) "Disabled for this site" else "Network + cosmetic hiding active",
                        trailing = {
                            M3Switch(
                                checked = adBlockEnabled && !isSiteWhitelisted,
                                onCheckedChange = { onToggleSiteWhitelist() }
                            )
                        }
                    )
                }
            }

            Button(
                onClick = onUpdateFiltersNow,
                enabled = !isAdBlockBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isAdBlockBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.CloudSync, null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isAdBlockBusy) "Updating AdGuard Filters..." else "Update AdGuard Filters Now")
            }

            if (recentBlockedHosts.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
                ) {
                    Text(
                        text = "No blocked ad/tracker requests recorded yet in this session.",
                        color = cs.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Text(
                    text = "Recently Blocked Domains",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
                LazyColumn(
                    modifier = Modifier.height(180.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(recentBlockedHosts) { host ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Shield, null, tint = cs.primary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = host,
                                    color = cs.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMoreMenuSheet(
    tab: BrowserTab,
    isBookmarked: Boolean,
    canGoForward: Boolean,
    forceDarkPages: Boolean,
    isFullscreenReading: Boolean,
    searchEngine: SearchEngine,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPageOrMedia: () -> Unit,
    onToggleDesktop: () -> Unit,
    onToggleForceDark: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onFindInPage: () -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onReload: () -> Unit,
    onCopyUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = tab.title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            if (!tab.isStartPage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickBrowserAction(
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        label = "Forward",
                        enabled = canGoForward,
                        onClick = { onForward(); onDismiss() }
                    )
                    QuickBrowserAction(
                        icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        label = if (isBookmarked) "Saved" else "Bookmark",
                        onClick = { onToggleBookmark(); onDismiss() }
                    )
                    QuickBrowserAction(
                        icon = Icons.Rounded.Download,
                        label = "Download",
                        onClick = { onDownloadPageOrMedia(); onDismiss() }
                    )
                    QuickBrowserAction(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = { onShareUrl(); onDismiss() }
                    )
                    QuickBrowserAction(
                        icon = Icons.Rounded.Refresh,
                        label = "Reload",
                        onClick = { onReload(); onDismiss() }
                    )
                }
            }

            M3SettingsCard {
                M3SettingsItem(
                    icon = Icons.Rounded.Add,
                    title = "New Tab",
                    onClick = { onNewTab(); onDismiss() }
                )
                M3SettingsDivider()
                M3SettingsItem(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "New Private Tab",
                    iconContainerColor = cs.tertiaryContainer,
                    iconTint = cs.onTertiaryContainer,
                    onClick = { onNewPrivateTab(); onDismiss() }
                )
                if (!tab.isStartPage) {
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.DesktopWindows,
                        title = "Desktop Site",
                        iconContainerColor = cs.secondaryContainer,
                        iconTint = cs.onSecondaryContainer,
                        trailing = {
                            M3Switch(checked = tab.desktopMode, onCheckedChange = { onToggleDesktop(); onDismiss() })
                        }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.Fullscreen,
                        title = "Fullscreen Reading",
                        trailing = {
                            M3Switch(checked = isFullscreenReading, onCheckedChange = { onToggleFullscreen(); onDismiss() })
                        }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.FindInPage,
                        title = "Find on Page",
                        onClick = { onFindInPage(); onDismiss() }
                    )
                }
                M3SettingsDivider()
                M3SettingsItem(
                    icon = Icons.Rounded.DarkMode,
                    title = "Force Dark Web Pages",
                    subtitle = "Matches app dark mode automatically",
                    trailing = {
                        M3Switch(checked = forceDarkPages, onCheckedChange = { onToggleForceDark() })
                    }
                )
            }

            M3SettingsCard(title = "Search Engine") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchEngine.entries.forEach { engine ->
                        val selected = engine == searchEngine
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSearchEngine(engine) },
                            label = { Text(engine.label) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }
            }

            M3SettingsCard {
                if (!tab.isStartPage) {
                    M3SettingsItem(
                        icon = Icons.Rounded.ContentCopy,
                        title = "Copy Link",
                        onClick = { onCopyUrl(); onDismiss() }
                    )
                    M3SettingsDivider()
                }
                M3SettingsItem(
                    icon = Icons.Rounded.DeleteSweep,
                    title = "Clear Cache, Cookies & History",
                    iconContainerColor = cs.errorContainer,
                    iconTint = cs.onErrorContainer,
                    onClick = { onClearBrowsingData(); onDismiss() }
                )
            }
        }
    }
}

@Composable
private fun QuickBrowserAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilledTonalIconButton(onClick = onClick, enabled = enabled) {
            Icon(icon, contentDescription = label)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserContextMenuSheet(
    target: BrowserContextMenuTarget,
    onDownloadLink: (String) -> Unit,
    onOpenNewTab: (url: String, isPrivate: Boolean) -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val primaryUrl = target.linkUrl ?: target.imageUrl ?: return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = primaryUrl,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            M3SettingsCard {
                target.linkUrl?.let { link ->
                    M3SettingsItem(
                        icon = Icons.Rounded.Download,
                        title = "Download Link with Velo",
                        onClick = { onDownloadLink(link); onDismiss() }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        title = "Open in New Tab",
                        onClick = { onOpenNewTab(link, false); onDismiss() }
                    )
                    M3SettingsDivider()
                    M3SettingsItem(
                        icon = Icons.Rounded.VisibilityOff,
                        title = "Open in Private Tab",
                        iconContainerColor = cs.tertiaryContainer,
                        iconTint = cs.onTertiaryContainer,
                        onClick = { onOpenNewTab(link, true); onDismiss() }
                    )
                    M3SettingsDivider()
                }
                target.imageUrl?.let { img ->
                    M3SettingsItem(
                        icon = Icons.Rounded.Image,
                        title = "Download Image",
                        iconContainerColor = cs.secondaryContainer,
                        iconTint = cs.onSecondaryContainer,
                        onClick = { onDownloadLink(img); onDismiss() }
                    )
                    M3SettingsDivider()
                }
                M3SettingsItem(
                    icon = Icons.Rounded.ContentCopy,
                    title = "Copy URL",
                    onClick = { onCopyUrl(primaryUrl); onDismiss() }
                )
                M3SettingsDivider()
                M3SettingsItem(
                    icon = Icons.Rounded.Share,
                    title = "Share URL",
                    onClick = { onShareUrl(primaryUrl); onDismiss() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SniffedMediaSheet(
    sniffedMedia: List<SniffedMedia>,
    onClear: () -> Unit,
    onSelectMedia: (SniffedMedia) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Detected Downloads (${sniffedMedia.size})",
                        style = MaterialTheme.typography.headlineMedium,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Ad links & tiny clips are automatically filtered",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                TextButton(onClick = onClear) {
                    Text("Clear", color = cs.error)
                }
            }

            LazyColumn(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(sniffedMedia, key = { it.url }) { media ->
                    val primaryPill = media.qualityLabel ?: media.type.badge
                    val pillContainer = when (media.type) {
                        SniffedMediaType.VIDEO -> cs.primaryContainer
                        SniffedMediaType.STREAM -> cs.tertiaryContainer
                        SniffedMediaType.AUDIO -> cs.secondaryContainer
                        else -> cs.surfaceContainerHighest
                    }
                    val pillContent = when (media.type) {
                        SniffedMediaType.VIDEO -> cs.onPrimaryContainer
                        SniffedMediaType.STREAM -> cs.onTertiaryContainer
                        SniffedMediaType.AUDIO -> cs.onSecondaryContainer
                        else -> cs.onSurface
                    }

                    val sizeLabel = when {
                        media.sizeBytes > 0L -> Formatters.formatBytes(media.sizeBytes)
                        media.isProbingSize -> "Checking size..."
                        media.type == SniffedMediaType.STREAM -> "Adaptive stream"
                        else -> "Size unknown"
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectMedia(media) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = pillContainer
                            ) {
                                Text(
                                    text = primaryPill,
                                    color = pillContent,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = media.displayTitle,
                                    color = cs.onSurface,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${media.formatLabel} • $sizeLabel",
                                    color = cs.primary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                if (media.host.isNotBlank()) {
                                    Text(
                                        text = media.host,
                                        color = cs.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            FilledTonalIconButton(onClick = { onSelectMedia(media) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Download")
                            }
                        }
                    }
                }
            }
        }
    }
}
