package com.alladmin.hub.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// Luxury Obsidian & Champagne Gold Palette
val ObsidianBg = Color(0xFF0A0C10)
val ObsidianSurface = Color(0xFF12151E)
val ObsidianCard = Color(0xFF181C28)
val ObsidianCardElevated = Color(0xFF202535)
val ObsidianBorder = Color(0xFF282F42)

val GoldPrimary = Color(0xFFE0BC5A)
val GoldDeep = Color(0xFFC59D3B)
val GoldContainer = Color(0xFF2B2413)
val OnGold = Color(0xFF181304)

val TextPrimaryDark = Color(0xFFF4F6FA)
val TextSecondaryDark = Color(0xFF9AA3B5)

val EmeraldSuccess = Color(0xFF34C78F)
val CrimsonError = Color(0xFFE55D6A)

// Refined Warm Ivory Light Palette
val IvoryBg = Color(0xFFF6F5F1)
val IvorySurface = Color(0xFFFFFFFF)
val IvoryCard = Color(0xFFFFFFFF)
val IvoryBorder = Color(0xFFE4E1D7)
val TextPrimaryLight = Color(0xFF141720)
val TextSecondaryLight = Color(0xFF5D6577)

private val DarkColors = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = OnGold,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldPrimary,
    secondary = GoldDeep,
    onSecondary = OnGold,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = ObsidianCardElevated,
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1F2433),
    error = CrimsonError,
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = GoldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF5EED6),
    onPrimaryContainer = Color(0xFF3D2E05),
    secondary = GoldPrimary,
    onSecondary = OnGold,
    background = IvoryBg,
    onBackground = TextPrimaryLight,
    surface = IvorySurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = Color(0xFFEFEDE6),
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerHigh = IvoryCard,
    outline = IvoryBorder,
    outlineVariant = Color(0xFFECE9E0),
    error = CrimsonError,
    onError = Color.White
)

private val AdminHubTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun AdminHubTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AdminHubTypography,
        content = content
    )
}
