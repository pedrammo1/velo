package dev.velo.downloader.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.db.SegmentEntity
import dev.velo.downloader.engine.ConnectionLaneSnapshot
import dev.velo.downloader.engine.LaneState
import dev.velo.downloader.ui.common.Formatters

/**
 * Lightweight no-op compatibility helper (native Material 3 ripple & tonal surfaces
 * keep LazyColumn/HorizontalPager scrolling at 120fps without pointer contention).
 */
fun Modifier.m3PressScale(
    @Suppress("UNUSED_PARAMETER") interactionSource: MutableInteractionSource? = null,
    @Suppress("UNUSED_PARAMETER") pressedScale: Float = 0.98f
): Modifier = this

@Composable
fun CategoryAvatar(
    category: FileCategory,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val cs = MaterialTheme.colorScheme
    val (container, content, icon) = when (category) {
        FileCategory.VIDEO -> Triple(cs.tertiaryContainer, cs.onTertiaryContainer, Icons.Rounded.Movie)
        FileCategory.AUDIO -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, Icons.Rounded.AudioFile)
        FileCategory.DOCUMENT -> Triple(cs.primaryContainer, cs.onPrimaryContainer, Icons.Rounded.Description)
        FileCategory.ARCHIVE -> Triple(cs.errorContainer, cs.onErrorContainer, Icons.Rounded.Archive)
        FileCategory.APP -> Triple(cs.primaryContainer, cs.primary, Icons.Rounded.Apps)
        FileCategory.IMAGE -> Triple(cs.secondaryContainer, cs.secondary, Icons.Rounded.Image)
        FileCategory.OTHER -> Triple(cs.surfaceContainerHighest, cs.onSurfaceVariant, Icons.AutoMirrored.Rounded.InsertDriveFile)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = category.label,
            tint = content,
            modifier = Modifier.size(size * 0.50f)
        )
    }
}

@Composable
fun M3Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else {
            null
        }
    )
}

@Composable
fun M3SectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 12.dp, bottom = 8.dp)
    )
}

@Composable
fun M3SettingsCard(
    title: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            M3SectionHeader(title = title)
        }
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 12.dp)
            )
        }
    }
}

@Composable
fun M3SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp, end = 16.dp),
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}

@Composable
fun M3SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(iconContainerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        trailing()
    }
}

@Composable
fun SpeedSparklineChart(
    samples: List<Float>,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val lineColor = cs.primary
    val fillTop = cs.primary.copy(alpha = 0.25f)
    val fillBottom = Color.Transparent

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cs.surfaceContainerHighest.copy(alpha = 0.55f))
    ) {
        if (samples.size < 2) return@Canvas
        val maxVal = (samples.maxOrNull() ?: 1f).coerceAtLeast(1024f)
        val w = size.width
        val h = size.height
        val padY = 8.dp.toPx()
        val usableH = (h - padY * 2f).coerceAtLeast(4f)
        val stepX = w / (samples.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        samples.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = h - padY - ((value / maxVal).coerceIn(0f, 1f) * usableH)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevY = h - padY - ((samples[idx - 1] / maxVal).coerceIn(0f, 1f) * usableH)
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(fillTop, fillBottom))
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun SegmentProgressStrip(
    segments: List<SegmentEntity>,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    if (segments.isEmpty()) return

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        segments.sortedBy { it.segmentIndex }.forEach { seg ->
            val targetFraction = seg.progressFraction.coerceIn(0.03f, 1f)
            val animFraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "seg_progress"
            )
            val barColor = if (seg.isCompleted) cs.tertiary else cs.primary
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(cs.surfaceContainerHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animFraction)
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
fun ServerLatencyBadge(
    latencyMs: Long,
    modifier: Modifier = Modifier
) {
    if (latencyMs <= 0L) return
    val cs = MaterialTheme.colorScheme
    val (bg, fg, tag) = when {
        latencyMs < 60L -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, "Near")
        latencyMs <= 150L -> Triple(cs.tertiaryContainer, cs.onTertiaryContainer, "Medium")
        else -> Triple(cs.errorContainer, cs.onErrorContainer, "Far")
    }
    Surface(
        shape = CircleShape,
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = "~${latencyMs} ms • $tag",
            color = fg,
            style = MaterialTheme.typography.labelSmall.merge(
                TextStyle(fontFeatureSettings = "tnum")
            ),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ConnectionLanesPanel(
    lanes: List<ConnectionLaneSnapshot>,
    totalBytes: Long,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    if (lanes.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Multi-lane File Map (MDM / Ketch unified visual range map)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(cs.surfaceContainerHighest),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            lanes.forEach { lane ->
                val rangeLen = if (lane.endByte >= lane.startByte) {
                    (lane.endByte - lane.startByte + 1L).coerceAtLeast(1L)
                } else {
                    totalBytes.coerceAtLeast(1L)
                }
                val frac = (lane.downloadedBytes.toFloat() / rangeLen.toFloat()).coerceIn(0.03f, 1f)
                val barColor = when (lane.state) {
                    LaneState.DONE -> cs.tertiary
                    LaneState.STOLEN_TAIL -> cs.secondary
                    LaneState.RETRYING -> cs.error
                    else -> cs.primary
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
            }
        }

        // Compact Live Lane Rows
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lanes.forEach { lane ->
                val stateLabel = when (lane.state) {
                    LaneState.RECEIVING -> "Receiving"
                    LaneState.STOLEN_TAIL -> "Helping tail"
                    LaneState.RETRYING -> "Retrying"
                    LaneState.CONNECTING -> "Connecting"
                    LaneState.DONE -> "Done"
                    LaneState.IDLE -> "Idle"
                }
                val dotColor = when (lane.state) {
                    LaneState.RECEIVING -> cs.primary
                    LaneState.STOLEN_TAIL -> cs.secondary
                    LaneState.RETRYING -> cs.error
                    LaneState.DONE -> cs.tertiary
                    else -> cs.onSurfaceVariant
                }
                val rightLabel = when {
                    lane.state == LaneState.RECEIVING && lane.speedBytesPerSec > 0L ->
                        "${Formatters.formatBytes(lane.downloadedBytes)} • ${Formatters.formatSpeed(lane.speedBytesPerSec)}"
                    lane.downloadedBytes > 0L -> Formatters.formatBytes(lane.downloadedBytes)
                    else -> stateLabel
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = "Lane ${lane.laneIndex + 1} • $stateLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Text(
                        text = rightLabel,
                        style = MaterialTheme.typography.labelSmall.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = if (lane.state == LaneState.RETRYING) cs.error else cs.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
