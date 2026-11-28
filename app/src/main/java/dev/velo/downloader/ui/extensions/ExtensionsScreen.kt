package dev.velo.downloader.ui.extensions

import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.velo.downloader.extensions.ExtensionIds
import dev.velo.downloader.extensions.ExtensionUiState
import dev.velo.downloader.extensions.adblock.AdBlockExtension
import dev.velo.downloader.ui.theme.M3Switch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    extensions: List<ExtensionUiState>,
    enabledAdBlockLists: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onChannelChange: (String, String) -> Unit,
    onAutoUpdateChange: (String, Boolean) -> Unit,
    onUpdateNow: (String) -> Unit,
    onToggleAdBlockList: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val enabledCount = extensions.count { it.entity.enabled }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Modules",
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "modules_subtitle") {
                Text(
                    text = "$enabledCount of ${extensions.size} modular engines active • yt-dlp & FFmpeg bundled in one pack",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            items(extensions, key = { it.descriptor.id }) { state ->
                ExtensionCard(
                    state = state,
                    enabledAdBlockLists = enabledAdBlockLists,
                    onToggle = { enabled -> onToggle(state.descriptor.id, enabled) },
                    onChannelChange = { ch -> onChannelChange(state.descriptor.id, ch) },
                    onAutoUpdateChange = { auto -> onAutoUpdateChange(state.descriptor.id, auto) },
                    onUpdateNow = { onUpdateNow(state.descriptor.id) },
                    onToggleAdBlockList = onToggleAdBlockList,
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionCard(
    state: ExtensionUiState,
    enabledAdBlockLists: Set<String>,
    onToggle: (Boolean) -> Unit,
    onChannelChange: (String) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onUpdateNow: () -> Unit,
    onToggleAdBlockList: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val desc = state.descriptor
    val entity = state.entity

    val (icon, containerColor, contentColor) = when (desc.id) {
        ExtensionIds.YT_DLP -> Triple(Icons.Rounded.AutoAwesome, cs.tertiaryContainer, cs.onTertiaryContainer)
        ExtensionIds.ADBLOCK -> Triple(Icons.Rounded.Shield, cs.secondaryContainer, cs.onSecondaryContainer)
        else -> Triple(Icons.Rounded.Radar, cs.primaryContainer, cs.onPrimaryContainer)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(containerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = desc.title, tint = contentColor, modifier = Modifier.size(26.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = desc.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Badge(containerColor = containerColor, contentColor = contentColor) {
                            Text(desc.badge)
                        }
                    }
                    Text(
                        text = desc.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }

                M3Switch(
                    checked = entity.enabled || state.isBusy,
                    onCheckedChange = { next ->
                        if (!state.isBusy) onToggle(next)
                    }
                )
            }

            if (state.isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            val updatedSuffix = if (entity.lastUpdatedMillis > 0L) {
                val rel = DateUtils.getRelativeTimeSpanString(
                    entity.lastUpdatedMillis,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS
                )
                " • Updated $rel"
            } else {
                ""
            }

            val metaText = when (desc.id) {
                ExtensionIds.YT_DLP ->
                    "Version: ${entity.installedVersion ?: "Not initialized yet"} • FFmpeg included$updatedSuffix"
                ExtensionIds.ADBLOCK ->
                    "${entity.ruleCount} active AdGuard & cosmetic rules$updatedSuffix"
                else -> "Formats: MP4, M3U8, MPD, MP3, PDF, ZIP, APK"
            }
            Text(
                text = metaText,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )

            state.statusMessage?.let { msg ->
                val isError = msg.contains("failed", ignoreCase = true)
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isError) cs.error else cs.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            if (desc.id == ExtensionIds.YT_DLP && entity.enabled) {
                val channels = listOf("STABLE", "NIGHTLY")
                val channelLabels = listOf("Stable", "Nightly")
                val selectedIdx = channels.indexOf(entity.channel.uppercase()).coerceAtLeast(0)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    channelLabels.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = idx == selectedIdx,
                            onClick = { onChannelChange(channels[idx]) },
                            shape = SegmentedButtonDefaults.itemShape(idx, channelLabels.size),
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (desc.id == ExtensionIds.ADBLOCK && entity.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Active AdGuard & Filter Lists",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdBlockExtension.FILTER_SOURCES.forEach { source ->
                            val selected = source.id in enabledAdBlockLists
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleAdBlockList(source.id) },
                                label = { Text(source.name) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }
                }
            }

            if (desc.supportsOnlineUpdate && entity.enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        M3Switch(checked = entity.autoUpdate, onCheckedChange = onAutoUpdateChange)
                        Text(
                            text = "Auto-update",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface
                        )
                    }

                    Button(
                        onClick = onUpdateNow,
                        enabled = !state.isBusy
                    ) {
                        Icon(Icons.Rounded.CloudSync, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Update Now")
                    }
                }
            }
        }
    }
}
