package com.joinvid.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppThemeOption(val id: String, val isDark: Boolean) {
    DARK("dark", true),
    LIGHT("light", false);

    fun toggled(): AppThemeOption = if (this == DARK) LIGHT else DARK

    companion object {
        fun fromId(id: String?): AppThemeOption = when (id?.lowercase()) {
            "light" -> LIGHT
            else -> DARK
        }
    }
}

data class JoinPalette(
    val option: AppThemeOption,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceHighlight: Color,
    val border: Color,
    val accent: Color,
    val accentDim: Color,
    val onAccent: Color,
    val secondaryAccent: Color,
    val amber: Color,
    val amberDim: Color,
    val success: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

/** Exact dark theme palette from SeeTone (`dark.jpg`). */
private val SeeToneDarkPalette = JoinPalette(
    option = AppThemeOption.DARK,
    background = Color(0xFF000000),
    surface = Color(0xFF141C25),
    surfaceVariant = Color(0xFF1E2936),
    surfaceHighlight = Color(0xFF253242),
    border = Color(0xFF3E6A8D),
    accent = Color(0xFF3E6A8D),
    accentDim = Color(0xFF1C2E3F),
    onAccent = Color(0xFFE6EDF5),
    secondaryAccent = Color(0xFFB0CBDE),
    amber = Color(0xFFD9D5CC),
    amberDim = Color(0xFF2E2D29),
    success = Color(0xFF7CB8A8),
    danger = Color(0xFFE07A7A),
    textPrimary = Color(0xFFE6EDF5),
    textSecondary = Color(0xFFB6C4D1),
    textMuted = Color(0xFF8397AA)
)

/** Exact light theme palette from SeeTone (`light.png`). */
private val SeeToneLightPalette = JoinPalette(
    option = AppThemeOption.LIGHT,
    background = Color(0xFFE2DBC8),
    surface = Color(0xFFE5E4E4),
    surfaceVariant = Color(0xFFD9D1BC),
    surfaceHighlight = Color(0xFFD6C9BF),
    border = Color(0xFF9E7870),
    accent = Color(0xFF560505),
    accentDim = Color(0xFFDFCBC4),
    onAccent = Color(0xFFE5E4E4),
    secondaryAccent = Color(0xFF7D534B),
    amber = Color(0xFF560505),
    amberDim = Color(0xFFDFCBC4),
    success = Color(0xFF3B634E),
    danger = Color(0xFF560505),
    textPrimary = Color(0xFF400C0C),
    textSecondary = Color(0xFF560505),
    textMuted = Color(0xFF9E7870)
)

fun paletteFor(option: AppThemeOption): JoinPalette = when (option) {
    AppThemeOption.DARK -> SeeToneDarkPalette
    AppThemeOption.LIGHT -> SeeToneLightPalette
}

val LocalJoinPalette = staticCompositionLocalOf { SeeToneDarkPalette }

// Dynamic theme-backed top-level tokens matching existing joinVID UI references
val AppBg: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.background
val SurfaceCard: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.surface
val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.surfaceVariant
val SurfaceStroke: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.border
val AccentRed: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.accent
val AccentCyan: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.secondaryAccent
val AccentAmber: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.amber
val AccentGreen: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.success
val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.onAccent
val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.textPrimary
val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.textSecondary
val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalJoinPalette.current.textMuted

@Composable
fun JoinVIDTheme(
    themeOption: AppThemeOption = AppThemeOption.DARK,
    content: @Composable () -> Unit
) {
    val palette = paletteFor(themeOption)
    val colorScheme = if (themeOption.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentDim,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.secondaryAccent,
            onSecondary = palette.background,
            secondaryContainer = palette.surfaceHighlight,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.amber,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger,
            onError = palette.onAccent
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentDim,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.secondaryAccent,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.surfaceHighlight,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.amber,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger,
            onError = palette.onAccent
        )
    }

    val typography = Typography(
        titleLarge = TextStyle(
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = palette.textPrimary
        ),
        titleMedium = TextStyle(
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
        ),
        bodyMedium = TextStyle(
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            color = palette.textSecondary
        ),
        labelMedium = TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary
        ),
        labelSmall = TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            color = palette.textSecondary
        )
    )

    CompositionLocalProvider(LocalJoinPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
