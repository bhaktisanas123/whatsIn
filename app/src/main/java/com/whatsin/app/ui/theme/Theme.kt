package com.whatsin.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = MintLight,
    onPrimary = DeepPine,
    primaryContainer = ForestGreenDark,
    onPrimaryContainer = MintContainer,
    secondary = WarmAmber,
    background = DarkSurface,
    surface = DarkCard,
    onBackground = Color(0xFFECF3EE),
    onSurface = Color(0xFFECF3EE)
)

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = DeepPine,
    secondary = WarmAmber,
    onSecondary = Color.White,
    background = SoftCreamBackground,
    surface = CardWhite,
    surfaceVariant = Color(0xFFEBF3EE),
    onBackground = DeepPine,
    onSurface = DeepPine,
    onSurfaceVariant = MutedSlate,
    outline = SoftBorder
)

@Composable
fun WhatsInTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
