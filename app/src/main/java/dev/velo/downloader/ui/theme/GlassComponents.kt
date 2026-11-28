package dev.velo.downloader.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.db.SegmentEntity

/**
 * Tactile iOS spring press-scale feedback for interactive glass buttons and cards.
 */
fun Modifier.applePressScale(
    interactionSource: MutableInteractionSource? = null,
    pressedScale: Float = 0.95f
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "apple_press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Subtle Apple-inspired drifting ambient aurora mesh rendered behind Liquid Glass surfaces.
 */
@Composable
fun AnimatedAuroraBackground(
    modifier: Modifier = Modifier
) {
    val palette = LocalVeloPalette.current
    val transition = rememberInfiniteTransition(label = "aurora_mesh")
    val driftA by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_drift_a"
    )
    val driftB by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_drift_b"
    )

    val alphaBoost = if (palette.isDark) 0.20f else 0.14f
    val orbBlue = palette.blue.copy(alpha = alphaBoost)
    val orbAqua = palette.aqua.copy(alpha = alphaBoost * 0.85f)
    val orbPurple = palette.purple.copy(alpha = alphaBoost * 0.78f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        val center1 = Offset(w * (0.18f + 0.24f * driftA), h * (0.14f + 0.12f * driftB))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orbBlue, Color.Transparent),
                center = center1,
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = center1
        )

        val center2 = Offset(w * (0.85f - 0.25f * driftB), h * (0.28f + 0.18f * driftA))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orbAqua, Color.Transparent),
                center = center2,
                radius = w * 0.58f
            ),
            radius = w * 0.58f,
            center = center2
        )

        val center3 = Offset(w * (0.45f + 0.22f * driftB), h * (0.68f - 0.16f * driftA))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orbPurple, Color.Transparent),
                center = center3,
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = center3
        )
    }
}

/**
 * Apple iOS 26-inspired Liquid Glass container with translucent Haze blur
 * and a luminous top-left specular rim border.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalRootHazeState.current,
    shape: Shape = RoundedCornerShape(28.dp),
    blurRadius: Dp = 26.dp,
    tintAlpha: Float? = null,
    elevation: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalVeloPalette.current
    val resolvedTintAlpha = tintAlpha ?: if (palette.isDark) 0.56f else 0.72f
    val baseBg = if (palette.isDark) Color(0xFF141417) else Color(0xFFF9FAFC)

    val hazeModifier = if (hazeState != null) {
        Modifier.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = baseBg,
                blurRadius = blurRadius,
                tint = HazeTint(baseBg.copy(alpha = resolvedTintAlpha))
            )
        )
    } else {
        Modifier.background(baseBg.copy(alpha = resolvedTintAlpha.coerceAtLeast(0.85f)))
    }

    val specularBrush = Brush.linearGradient(
        colors = listOf(
            palette.glassBorderTop,
            palette.glassBorderBottom,
            palette.glassBorderTop.copy(alpha = if (palette.isDark) 0.16f else 0.45f)
        ),
        start = Offset(0f, 0f),
        end = Offset(600f, 600f)
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.55f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.55f else 0.14f)
            )
            .clip(shape)
            .then(hazeModifier)
            .border(width = 0.85.dp, brush = specularBrush, shape = shape),
        content = content
    )
}

data class VeloNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating iOS 26-style Liquid Glass capsule tab bar with sliding pill indicator
 * paired with a detached circular Liquid Glass '+' action button.
 */
@Composable
fun FloatingGlassTabBar(
    tabs: List<VeloNavTab>,
    selectedRoute: String,
    onSelectTab: (String) -> Unit,
    onAddClick: () -> Unit,
    hazeState: HazeState?,
    modifier: Modifier = Modifier
) {
    val palette = LocalVeloPalette.current
    val selectedIndex = tabs.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
            hazeState = hazeState,
            shape = CircleShape,
            blurRadius = 28.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            ) {
                val tabWidth = maxWidth / tabs.size.coerceAtLeast(1)
                val pillOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "tab_pill_offset"
                )

                val pillColor = if (palette.isDark) {
                    Color.White.copy(alpha = 0.14f)
                } else {
                    Color.Black.copy(alpha = 0.06f)
                }

                Box(
                    modifier = Modifier
                        .offset(x = pillOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(pillColor)
                        .border(
                            0.6.dp,
                            Color.White.copy(alpha = if (palette.isDark) 0.22f else 0.7f),
                            CircleShape
                        )
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { index, tab ->
                        val selected = index == selectedIndex
                        val tint by animateColorAsState(
                            targetValue = if (selected) palette.blue else palette.textSecondary,
                            label = "tab_tint"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectTab(tab.route) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                color = tint,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Detached circular Liquid Glass Add button
        LiquidGlassSurface(
            modifier = Modifier
                .size(64.dp)
                .clickable(onClick = onAddClick),
            hazeState = hazeState,
            shape = CircleShape,
            blurRadius = 28.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.blue.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New Download",
                    tint = palette.blue,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVeloPalette.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.segmentedTrack)
            .padding(2.dp)
    ) {
        val segWidth = maxWidth / options.size.coerceAtLeast(1)
        val thumbOffset by animateDpAsState(
            targetValue = segWidth * selectedIndex.coerceIn(0, options.lastIndex.coerceAtLeast(0)),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "segment_thumb"
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = if (palette.isDark) 0.dp else 2.dp,
                    shape = RoundedCornerShape(8.dp)
                )
                .clip(RoundedCornerShape(8.dp))
                .background(palette.segmentedThumb)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) palette.textPrimary else palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun AppleGroupedSection(
    title: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalVeloPalette.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title.uppercase(),
                color = palette.textSecondary,
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.card)
                .border(
                    0.5.dp,
                    palette.divider,
                    RoundedCornerShape(20.dp)
                ),
            content = content
        )
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                color = palette.textSecondary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp)
            )
        }
    }
}

@Composable
fun AppleSectionDivider() {
    val palette = LocalVeloPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        thickness = 0.5.dp,
        color = palette.divider
    )
}

@Composable
fun AppleSettingsRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit
) {
    val palette = LocalVeloPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        trailing()
    }
}

@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVeloPalette.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.green else palette.segmentedTrack,
        label = "apple_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "apple_switch_thumb"
    )

    Box(
        modifier = modifier
            .width(50.dp)
            .height(30.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(26.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun CategoryBadgeIcon(
    category: FileCategory,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val palette = LocalVeloPalette.current
    val (bg, icon) = when (category) {
        FileCategory.VIDEO -> palette.purple to Icons.Rounded.Movie
        FileCategory.AUDIO -> palette.pink to Icons.Rounded.AudioFile
        FileCategory.DOCUMENT -> palette.blue to Icons.Rounded.Description
        FileCategory.ARCHIVE -> palette.orange to Icons.Rounded.Archive
        FileCategory.APP -> palette.green to Icons.Rounded.Apps
        FileCategory.IMAGE -> palette.aqua to Icons.Rounded.Image
        FileCategory.OTHER -> palette.indigo to Icons.AutoMirrored.Rounded.InsertDriveFile
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(bg, bg.copy(alpha = 0.78f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = category.label,
            tint = Color.White,
            modifier = Modifier.size(size * 0.54f)
        )
    }
}

/**
 * Smooth Apple Health / Activity Monitor style speed sparkline graph.
 */
@Composable
fun SpeedSparklineCanvas(
    samples: List<Float>,
    modifier: Modifier = Modifier
) {
    val palette = LocalVeloPalette.current
    val lineColor = palette.aqua
    val fillTop = palette.blue.copy(alpha = 0.35f)
    val fillBottom = Color.Transparent

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.cardElevated.copy(alpha = 0.65f))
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
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * IDM-style row of parallel per-segment thread progress bars.
 */
@Composable
fun SegmentProgressStrip(
    segments: List<SegmentEntity>,
    modifier: Modifier = Modifier
) {
    val palette = LocalVeloPalette.current
    if (segments.isEmpty()) return

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        segments.sortedBy { it.segmentIndex }.forEach { seg ->
            val fraction = seg.progressFraction
            val barColor = if (seg.isCompleted) palette.green else palette.blue
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(palette.segmentedTrack)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction.coerceIn(0.03f, 1f))
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
    }
}
