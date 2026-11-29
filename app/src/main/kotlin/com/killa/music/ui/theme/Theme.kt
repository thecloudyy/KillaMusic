package com.killa.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.killa.music.R
import com.killa.music.model.ThemeMode

@Immutable
class KillaColors(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val text: Color,
    val textMuted: Color,
    val outline: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val danger: Color,
    /** Mini-player card background (surface in light, surfaceAlt in dark). */
    val miniPlayer: Color,
    /** Mini-player thumbnail placeholder (surfaceAlt in light, surface in dark). */
    val miniThumb: Color,
    val isDark: Boolean,
)

private val Danger = Color(0xFFEF4444)

val LightKillaColors = KillaColors(
    bg = Color(0xFFF5F8FD),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEBF1FA),
    text = Color(0xFF0B172A),
    textMuted = Color(0xFF5B6D87),
    outline = Color(0xFFDCE5F3),
    accent = Color(0xFF2563EB),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFE8F0FE),
    danger = Danger,
    miniPlayer = Color(0xFFFFFFFF),
    miniThumb = Color(0xFFEBF1FA),
    isDark = false,
)

val DarkKillaColors = KillaColors(
    bg = Color(0xFF0C1526),
    surface = Color(0xFF111E33),
    surfaceAlt = Color(0xFF15243C),
    text = Color(0xFFEEF4FC),
    textMuted = Color(0xFF96A7C1),
    outline = Color(0xFF24334B),
    accent = Color(0xFF6197FF),
    onAccent = Color(0xFF051124),
    accentSoft = Color(0xFF162642),
    danger = Danger,
    miniPlayer = Color(0xFF172338),
    miniThumb = Color(0xFF101826),
    isDark = true,
)

val LocalKillaColors = staticCompositionLocalOf { LightKillaColors }

val OpenSans = FontFamily(
    Font(R.font.opensans_regular, FontWeight.Normal),
    Font(R.font.opensans_semibold, FontWeight.SemiBold),
)

@Composable
fun isDarkFor(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

@Composable
fun KillaTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = isDarkFor(mode)
    val colors = if (dark) DarkKillaColors else LightKillaColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.accent,
            secondaryContainer = colors.accentSoft,
            onSecondaryContainer = colors.accent,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.surfaceAlt,
            onSurfaceVariant = colors.textMuted,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.surface,
            surfaceContainerHighest = colors.surfaceAlt,
            outline = colors.outline,
            outlineVariant = colors.outline,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.accent,
            secondaryContainer = colors.accentSoft,
            onSecondaryContainer = colors.accent,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            surfaceVariant = colors.surfaceAlt,
            onSurfaceVariant = colors.textMuted,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.surface,
            surfaceContainerHighest = colors.surfaceAlt,
            outline = colors.outline,
            outlineVariant = colors.outline,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(LocalKillaColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
