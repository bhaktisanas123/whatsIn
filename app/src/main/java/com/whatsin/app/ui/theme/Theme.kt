package com.whatsin.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Extra design tokens that Material's ColorScheme has no slot for. */
@Immutable
data class WhatsInExtras(
    val isDark: Boolean,
    val border: Color,
    val shadow: Color,
    val marker: Color,
    val glitter: List<Color>
)

private val LightExtras = WhatsInExtras(
    isDark = false,
    border = SandLine,
    shadow = Color.Transparent,
    marker = Mango,
    glitter = GlitterColors
)

private val DarkExtras = WhatsInExtras(
    isDark = true,
    border = Color(0xFF323A35),
    shadow = Color.Transparent,
    marker = Mango,
    glitter = GlitterColors
)

val LocalWhatsInExtras = staticCompositionLocalOf { LightExtras }

/** Lets any screen read or change the light/dark preference (used by Landing now, Profile later). */
class ThemeController(
    val mode: ThemeMode,
    val isDark: Boolean,
    val setMode: (ThemeMode) -> Unit
)

val LocalThemeController = staticCompositionLocalOf { ThemeController(ThemeMode.SYSTEM, false) {} }

private val LightColorScheme = lightColorScheme(
    primary = Blueberry,
    onPrimary = Color.White,
    primaryContainer = Lavender,
    onPrimaryContainer = Ink,
    secondary = Mango,
    onSecondary = Ink,
    secondaryContainer = MangoSoft,
    onSecondaryContainer = Ink,
    tertiary = Bubblegum,
    onTertiary = Ink,
    tertiaryContainer = BubblegumSoft,
    onTertiaryContainer = Ink,
    background = Oat,
    onBackground = Ink,
    surface = Cream,
    onSurface = Ink,
    surfaceVariant = SandVariant,
    onSurfaceVariant = InkSoft,
    surfaceContainer = Cream,
    surfaceContainerLow = Cream,
    surfaceContainerHigh = SandVariant,
    surfaceContainerHighest = SandVariant,
    outline = Color(0xFFC5CAC3),
    outlineVariant = SandLine,
    error = VerdictAvoid,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF5C0A06)
)

private val DarkColorScheme = darkColorScheme(
    primary = BlueberryLight,
    onPrimary = Plum,
    primaryContainer = Color(0xFF22432F),
    onPrimaryContainer = Color(0xFFD5EBDD),
    secondary = Mango,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF3D3320),
    onSecondaryContainer = MangoSoft,
    tertiary = Color(0xFF9DB8CF),
    onTertiary = Plum,
    tertiaryContainer = Color(0xFF26333E),
    onTertiaryContainer = BubblegumSoft,
    background = Plum,
    onBackground = Moon,
    surface = PlumCard,
    onSurface = Moon,
    surfaceVariant = PlumHigh,
    onSurfaceVariant = MoonSoft,
    surfaceContainer = PlumCard,
    surfaceContainerLow = PlumCard,
    surfaceContainerHigh = PlumHigh,
    surfaceContainerHighest = PlumHigh,
    outline = Color(0xFF4A544E),
    outlineVariant = Color(0xFF323A35),
    error = Color(0xFFFF8A80),
    onError = Plum,
    errorContainer = Color(0xFF5C1A17),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun WhatsInTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(
        LocalWhatsInExtras provides if (dark) DarkExtras else LightExtras,
        LocalThemeController provides ThemeController(themeMode, dark, onThemeModeChange)
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColorScheme else LightColorScheme,
            typography = WhatsInTypography,
            shapes = WhatsInShapes,
            content = content
        )
    }
}
