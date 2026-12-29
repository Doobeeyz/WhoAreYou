package com.example.whoareyou.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Indigo80,
    onPrimary = IndigoDark,
    tertiary = Teal80,
    onTertiary = TealDark,
    secondaryContainer = Indigo80,
    onSecondaryContainer = IndigoDark,
    background = Night,
    onBackground = Snow,
    surface = Night,
    onSurface = Snow,
    onSurfaceVariant = SnowMuted,
    surfaceContainerHigh = NightHigh,
    surfaceContainerHighest = NightHighest
)

private val LightColorScheme = lightColorScheme(
    primary = Indigo40,
    onPrimary = Color.White,
    tertiary = Teal40,
    onTertiary = Color.White,
    secondaryContainer = Indigo40,
    onSecondaryContainer = Color.White,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    onSurfaceVariant = InkMuted,
    surfaceContainerHigh = PaperHigh,
    surfaceContainerHighest = PaperHighest
)

// Палитра своя, а не от обоев: иначе «включено» и «выключено» могут почти не отличаться
@Composable
fun WhoAreYouTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
