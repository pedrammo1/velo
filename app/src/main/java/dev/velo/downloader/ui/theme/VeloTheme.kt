package dev.velo.downloader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.velo.downloader.data.prefs.ThemeMode

@Immutable
data class VeloPalette(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val cardElevated: Color,
    val glassFill: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val divider: Color,
    val blue: Color,
    val aqua: Color,
    val green: Color,
    val orange: Color,
    val red: Color,
    val purple: Color,
    val indigo: Color,
    val pink: Color,
    val segmentedTrack: Color,
    val segmentedThumb: Color
)

private val AppleLightPalette = VeloPalette(
    isDark = false,
    canvas = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFF9F9FB),
    glassFill = Color(0xCCFFFFFF),
    glassBorderTop = Color(0xFFFFFFFF),
    glassBorderBottom = Color(0x33000000),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF6C6C70),
    textTertiary = Color(0xFFAEAEB2),
    divider = Color(0x1F000000),
    blue = Color(0xFF007AFF),
    aqua = Color(0xFF32ADE6),
    green = Color(0xFF34C759),
    orange = Color(0xFFFF9500),
    red = Color(0xFFFF3B30),
    purple = Color(0xFFAF52DE),
    indigo = Color(0xFF5856D6),
    pink = Color(0xFFFF2D55),
    segmentedTrack = Color(0x1F767680),
    segmentedThumb = Color(0xFFFFFFFF)
)

private val AppleDarkPalette = VeloPalette(
    isDark = true,
    canvas = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    cardElevated = Color(0xFF2C2C2E),
    glassFill = Color(0xB81C1C1E),
    glassBorderTop = Color(0x52FFFFFF),
    glassBorderBottom = Color(0x14FFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF98989F),
    textTertiary = Color(0xFF636366),
    divider = Color(0x24FFFFFF),
    blue = Color(0xFF0A84FF),
    aqua = Color(0xFF64D2FF),
    green = Color(0xFF30D158),
    orange = Color(0xFFFF9F0A),
    red = Color(0xFFFF453A),
    purple = Color(0xFFBF5AF2),
    indigo = Color(0xFF5E5CE6),
    pink = Color(0xFFFF375F),
    segmentedTrack = Color(0x3D767680),
    segmentedThumb = Color(0xFF636366)
)

val LocalVeloPalette = staticCompositionLocalOf { AppleDarkPalette }
val LocalRootHazeState = staticCompositionLocalOf<HazeState?> { null }

private val VeloTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold
    )
)

@Composable
fun VeloTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (isDark) AppleDarkPalette else AppleLightPalette

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.blue,
            secondary = palette.aqua,
            background = palette.canvas,
            surface = palette.card,
            surfaceVariant = palette.cardElevated,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.red
        )
    } else {
        lightColorScheme(
            primary = palette.blue,
            secondary = palette.aqua,
            background = palette.canvas,
            surface = palette.card,
            surfaceVariant = palette.cardElevated,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.red
        )
    }

    CompositionLocalProvider(LocalVeloPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VeloTypography,
            content = content
        )
    }
}
