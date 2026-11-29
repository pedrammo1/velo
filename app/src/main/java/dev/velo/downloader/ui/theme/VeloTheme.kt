package dev.velo.downloader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.velo.downloader.data.prefs.AccentPalette
import dev.velo.downloader.data.prefs.ThemeMode

private fun buildLightScheme(palette: AccentPalette) = lightColorScheme(
    primary = Color(palette.primaryLight),
    onPrimary = Color.White,
    primaryContainer = lerp(Color(palette.primaryLight), Color.White, 0.80f),
    onPrimaryContainer = lerp(Color(palette.primaryLight), Color.Black, 0.55f),
    secondary = Color(palette.secondaryLight),
    onSecondary = Color.White,
    secondaryContainer = lerp(Color(palette.secondaryLight), Color.White, 0.80f),
    onSecondaryContainer = lerp(Color(palette.secondaryLight), Color.Black, 0.55f),
    tertiary = Color(0xFF6E4EA2),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDDCFF),
    onTertiaryContainer = Color(0xFF270058),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF171B22),
    surface = Color(0xFFF6F8FC),
    onSurface = Color(0xFF171B22),
    surfaceVariant = Color(0xFFE0E3EE),
    onSurfaceVariant = Color(0xFF454954),
    outline = Color(0xFF757985),
    outlineVariant = Color(0xFFC6C9D4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDF0F7),
    surfaceContainerHigh = Color(0xFFE5E9F2),
    surfaceContainerHighest = Color(0xFFDDE2EC)
)

private fun buildDarkScheme(palette: AccentPalette) = darkColorScheme(
    primary = Color(palette.primaryDark),
    onPrimary = lerp(Color(palette.primaryDark), Color.Black, 0.70f),
    primaryContainer = lerp(Color(palette.primaryLight), Color.Black, 0.35f),
    onPrimaryContainer = lerp(Color(palette.primaryDark), Color.White, 0.65f),
    secondary = Color(palette.secondaryDark),
    onSecondary = lerp(Color(palette.secondaryDark), Color.Black, 0.70f),
    secondaryContainer = lerp(Color(palette.secondaryLight), Color.Black, 0.35f),
    onSecondaryContainer = lerp(Color(palette.secondaryDark), Color.White, 0.65f),
    tertiary = Color(0xFFD7BAFF),
    onTertiary = Color(0xFF3E1D70),
    tertiaryContainer = Color(0xFF553688),
    onTertiaryContainer = Color(0xFFEDDCFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1218),
    onBackground = Color(0xFFE3E6EE),
    surface = Color(0xFF0F1218),
    onSurface = Color(0xFFE3E6EE),
    surfaceVariant = Color(0xFF434752),
    onSurfaceVariant = Color(0xFFC3C7D4),
    outline = Color(0xFF8D919E),
    outlineVariant = Color(0xFF3C404B),
    surfaceContainerLowest = Color(0xFF0A0D12),
    surfaceContainerLow = Color(0xFF181C24),
    surfaceContainer = Color(0xFF1E222B),
    surfaceContainerHigh = Color(0xFF272C37),
    surfaceContainerHighest = Color(0xFF323744)
)

private val VeloTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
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

private val VeloShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VeloTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    amoledBlack: Boolean = false,
    accentPalette: AccentPalette = AccentPalette.COBALT,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    var colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> buildDarkScheme(accentPalette)
        else -> buildLightScheme(accentPalette)
    }

    if (isDark && amoledBlack) {
        colorScheme = colorScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF101318),
            surfaceContainer = Color(0xFF171B22),
            surfaceContainerHigh = Color(0xFF202530),
            surfaceContainerHighest = Color(0xFF2B313F)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VeloTypography,
        shapes = VeloShapes,
        content = content
    )
}
