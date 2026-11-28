package dev.velo.downloader.ui.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.velo.downloader.data.db.BookmarkEntity
import dev.velo.downloader.data.db.HistoryEntity
import dev.velo.downloader.extensions.sniffer.SniffedMedia
import dev.velo.downloader.ui.theme.AnimatedAuroraBackground
import dev.velo.downloader.ui.theme.AppleGroupedSection
import dev.velo.downloader.ui.theme.AppleSectionDivider
import dev.velo.downloader.ui.theme.AppleSettingsRow
import dev.velo.downloader.ui.theme.AppleSwitch
import dev.velo.downloader.ui.theme.LiquidGlassSurface
import dev.velo.downloader.ui.theme.LocalVeloPalette
import dev.velo.downloader.ui.theme.applePressScale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserStartPage(
    blockedCount: Long,
    adBlockEnabled: Boolean,
    isPrivate: Boolean,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    onFocusSearch: () -> Unit,
    onSelectUrl: (String) -> Unit,
    onOpenPrivacyReport: () -> Unit,
    onAddBookmark: (title: String, url: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    val palette = LocalVeloPalette.current
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkToDelete by remember { mutableStateOf<BookmarkEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedAuroraBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(top = 74.dp, bottom = 156.dp, start = 18.dp, end = 18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isPrivate) "Private Browsing" else "Safari Start",
                        style = MaterialTheme.typography.displaySmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = if (isPrivate) {
                            "History & cookies are isolated in this tab"
                        } else {
                            "Protected by Velo AdBlock & Media Sniffer"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
                if (isPrivate) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(palette.purple.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Private",
                            tint = palette.purple
                        )
                    }
                }
            }

            // Glass search launcher pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .applePressScale()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.card.copy(alpha = 0.85f))
                    .border(0.7.dp, palette.divider, RoundedCornerShape(18.dp))
                    .clickable(onClick = onFocusSearch)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.blue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Search Google or enter website...",
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            // Interactive Privacy Report card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .applePressScale()
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.card.copy(alpha = 0.88f))
                    .border(0.7.dp, palette.divider, RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenPrivacyReport)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    if (adBlockEnabled) palette.green else palette.textTertiary,
                                    if (adBlockEnabled) palette.aqua else palette.textSecondary
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (adBlockEnabled) "Privacy Report" else "AdBlock Shield Paused",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "$blockedCount trackers & ads blocked • Tap for details",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            }

            // Favorites Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Favorites",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.blue.copy(alpha = 0.14f))
                            .clickable { showAddBookmarkDialog = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add Favorite",
                            tint = palette.blue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Add",
                            color = palette.blue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .applePressScale()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(palette.card.copy(alpha = 0.9f))
                                        .border(0.5.dp, palette.divider, RoundedCornerShape(18.dp))
                                        .combinedClickable(
                                            onClick = { onSelectUrl(bm.url) },
                                            onLongClick = { bookmarkToDelete = bm }
                                        )
                                        .padding(vertical = 15.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(badgeColor, badgeColor.copy(alpha = 0.72f))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = bm.title.take(1).uppercase(),
                                            color = Color.White,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = bm.title,
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Recent History Section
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
                            color = palette.textPrimary
                        )
                        TextButton(onClick = onClearHistory) {
                            Text("Clear", color = palette.red, fontSize = 13.sp)
                        }
                    }
                    AppleGroupedSection {
                        val recent = history.take(6)
                        recent.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectUrl(entry.url) }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = entry.url,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            if (idx < recent.lastIndex) {
                                AppleSectionDivider()
                            }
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
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true
                    )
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
                ) { Text("Remove", color = palette.red) }
            },
            dismissButton = {
                TextButton(onClick = { bookmarkToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SafariTabGridOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    hazeState: HazeState,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    val palette = LocalVeloPalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas.copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tabs.size} ${if (tabs.size == 1) "Tab" else "Tabs"}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                TextButton(onClick = onDone) {
                    Text("Done", color = palette.blue, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isSelected = tab.id == activeTabId
                    val borderColor = when {
                        isSelected && tab.isPrivate -> palette.purple
                        isSelected -> palette.blue
                        else -> palette.divider
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .applePressScale()
                            .clip(RoundedCornerShape(22.dp))
                            .background(palette.card)
                            .border(
                                width = if (isSelected) 2.dp else 0.7.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(22.dp)
                            )
                            .clickable { onSelectTab(tab.id) }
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
                                    tint = if (tab.isPrivate) palette.purple else palette.blue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = BrowserViewModel.extractDomainLabel(tab.url),
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(palette.segmentedTrack)
                                    .clickable { onCloseTab(tab.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close Tab",
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tab.title,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (tab.isStartPage) "Velo Safari Start" else tab.url,
                                color = palette.textTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 11.sp
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (tab.isPrivate) {
                                Text(
                                    text = "Private",
                                    color = palette.purple,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (tab.desktopMode) {
                                Text(
                                    text = "Desktop",
                                    color = palette.aqua,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Liquid Glass Tab Controls
        LiquidGlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .height(56.dp),
            hazeState = hazeState,
            shape = CircleShape,
            blurRadius = 24.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onNewTab(false) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Add, null, tint = palette.blue, modifier = Modifier.size(20.dp))
                    Text("New Tab", color = palette.blue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onNewTab(true) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.VisibilityOff, null, tint = palette.purple, modifier = Modifier.size(18.dp))
                    Text("Private", color = palette.purple, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyReportSheet(
    adBlockEnabled: Boolean,
    blockedCount: Long,
    recentBlockedHosts: List<String>,
    onToggleAdBlock: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVeloPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
                Column {
                    Text(
                        text = "Privacy Report",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "$blockedCount ads & trackers blocked this session",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.green
                    )
                }
                AppleSwitch(
                    checked = adBlockEnabled,
                    onCheckedChange = { onToggleAdBlock() }
                )
            }

            if (recentBlockedHosts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.cardElevated)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "No blocked ad/tracker requests recorded yet in this session.",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Text(
                    text = "Recently Blocked Domains",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                LazyColumn(
                    modifier = Modifier.height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(recentBlockedHosts) { host ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.cardElevated)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = palette.green,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = host,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMoreMenuSheet(
    tab: BrowserTab,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onToggleDesktop: () -> Unit,
    onFindInPage: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onReload: () -> Unit,
    onCopyUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVeloPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text(
                text = tab.title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            AppleGroupedSection {
                if (!tab.isStartPage) {
                    AppleSettingsRow(
                        icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        iconTint = palette.orange,
                        title = if (isBookmarked) "Remove from Favorites" else "Add to Favorites",
                        onClick = { onToggleBookmark(); onDismiss() },
                        trailing = {}
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.DesktopWindows,
                        iconTint = palette.indigo,
                        title = "Request Desktop Website",
                        trailing = {
                            AppleSwitch(
                                checked = tab.desktopMode,
                                onCheckedChange = { onToggleDesktop(); onDismiss() }
                            )
                        }
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.FindInPage,
                        iconTint = palette.blue,
                        title = "Find on Page",
                        onClick = { onFindInPage(); onDismiss() },
                        trailing = {}
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.Refresh,
                        iconTint = palette.green,
                        title = "Reload Page",
                        onClick = { onReload(); onDismiss() },
                        trailing = {}
                    )
                    AppleSectionDivider()
                }
                AppleSettingsRow(
                    icon = Icons.Rounded.VisibilityOff,
                    iconTint = palette.purple,
                    title = "New Private Tab",
                    onClick = { onNewPrivateTab(); onDismiss() },
                    trailing = {}
                )
            }

            AppleGroupedSection {
                if (!tab.isStartPage) {
                    AppleSettingsRow(
                        icon = Icons.Rounded.ContentCopy,
                        iconTint = palette.aqua,
                        title = "Copy Link",
                        onClick = { onCopyUrl(); onDismiss() },
                        trailing = {}
                    )
                    AppleSectionDivider()
                    AppleSettingsRow(
                        icon = Icons.Rounded.Share,
                        iconTint = palette.blue,
                        title = "Share Link",
                        onClick = { onShareUrl(); onDismiss() },
                        trailing = {}
                    )
                    AppleSectionDivider()
                }
                AppleSettingsRow(
                    icon = Icons.Rounded.DeleteSweep,
                    iconTint = palette.red,
                    title = "Clear Cache, Cookies & History",
                    onClick = { onClearBrowsingData(); onDismiss() },
                    trailing = {}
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
    val palette = LocalVeloPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
                Text(
                    text = "Detected Media (${sniffedMedia.size})",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                TextButton(onClick = onClear) {
                    Text("Clear", color = palette.red)
                }
            }

            LazyColumn(
                modifier = Modifier.height(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sniffedMedia, key = { it.url }) { media ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .applePressScale()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.cardElevated)
                            .clickable { onSelectMedia(media) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.blue.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = media.type.badge,
                                color = palette.blue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.fileName,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 14.sp
                            )
                            Text(
                                text = media.url,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 11.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download",
                            tint = palette.blue
                        )
                    }
                }
            }
        }
    }
}
