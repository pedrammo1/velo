package dev.velo.downloader.ui.extensions

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.velo.downloader.extensions.ExtensionIds
import dev.velo.downloader.extensions.ExtensionUiState
import dev.velo.downloader.ui.theme.AppleSegmentedControl
import dev.velo.downloader.ui.theme.AppleSwitch
import dev.velo.downloader.ui.theme.LocalVeloPalette

@Composable
fun ExtensionsScreen(
    extensions: List<ExtensionUiState>,
    hazeState: HazeState,
    onToggle: (String, Boolean) -> Unit,
    onChannelChange: (String, String) -> Unit,
    onAutoUpdateChange: (String, Boolean) -> Unit,
    onUpdateNow: (String) -> Unit
) {
    val palette = LocalVeloPalette.current
    val enabledCount = extensions.count { it.entity.enabled }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Text(
                        text = "Extensions",
                        style = MaterialTheme.typography.displaySmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "$enabledCount of ${extensions.size} modular engines active",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            }

            items(extensions, key = { it.descriptor.id }) { state ->
                ExtensionCard(
                    state = state,
                    onToggle = { enabled -> onToggle(state.descriptor.id, enabled) },
                    onChannelChange = { ch -> onChannelChange(state.descriptor.id, ch) },
                    onAutoUpdateChange = { auto -> onAutoUpdateChange(state.descriptor.id, auto) },
                    onUpdateNow = { onUpdateNow(state.descriptor.id) }
                )
            }
        }
    }
}

@Composable
private fun ExtensionCard(
    state: ExtensionUiState,
    onToggle: (Boolean) -> Unit,
    onChannelChange: (String) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onUpdateNow: () -> Unit
) {
    val palette = LocalVeloPalette.current
    val desc = state.descriptor
    val entity = state.entity

    val (icon, accentColor) = when (desc.id) {
        ExtensionIds.YT_DLP -> Icons.Rounded.AutoAwesome to palette.purple
        ExtensionIds.ADBLOCK -> Icons.Rounded.Shield to palette.green
        else -> Icons.Rounded.Radar to palette.aqua
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .clip(RoundedCornerShape(24.dp))
            .background(palette.card)
            .border(0.6.dp, palette.divider, RoundedCornerShape(24.dp))
            .padding(16.dp),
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
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(listOf(accentColor, accentColor.copy(alpha = 0.72f)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = desc.title, tint = Color.White, modifier = Modifier.size(26.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = desc.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = desc.badge,
                            color = accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = desc.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }

            if (state.isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.5.dp,
                    color = accentColor
                )
            } else {
                AppleSwitch(
                    checked = entity.enabled,
                    onCheckedChange = onToggle
                )
            }
        }

        // Metadata / Version strip
        val metaText = when (desc.id) {
            ExtensionIds.YT_DLP -> "Version: ${entity.installedVersion ?: "Not initialized yet"} • Includes FFmpeg"
            ExtensionIds.ADBLOCK -> "${entity.ruleCount} active domain & pattern rules"
            else -> "Formats: MP4, M3U8, MPD, MP3, PDF, ZIP, APK"
        }
        Text(
            text = metaText,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary
        )

        state.statusMessage?.let { msg ->
            val isError = msg.contains("failed", ignoreCase = true)
            Text(
                text = msg,
                style = MaterialTheme.typography.labelMedium,
                color = if (isError) palette.red else accentColor,
                fontWeight = FontWeight.Medium
            )
        }

        if (desc.id == ExtensionIds.YT_DLP && entity.enabled) {
            val channels = listOf("STABLE", "NIGHTLY")
            AppleSegmentedControl(
                options = listOf("Stable", "Nightly"),
                selectedIndex = channels.indexOf(entity.channel.uppercase()).coerceAtLeast(0),
                onSelect = { idx -> onChannelChange(channels[idx]) }
            )
        }

        if (desc.supportsOnlineUpdate && entity.enabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppleSwitch(
                        checked = entity.autoUpdate,
                        onCheckedChange = onAutoUpdateChange
                    )
                    Text(
                        text = "Auto-update",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                }

                Button(
                    onClick = onUpdateNow,
                    enabled = !state.isBusy,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(Icons.Rounded.CloudSync, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Update Now", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
