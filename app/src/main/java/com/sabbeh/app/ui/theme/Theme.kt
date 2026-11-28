@file:Suppress("MagicNumber")

package com.sabbeh.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

private val LightColors =
    lightColorScheme(
        primary = DeepGreen,
        onPrimary = Color.White,
        primaryContainer = SandContainer,
        onPrimaryContainer = DeepGreenDark,
        secondary = Gold,
        onSecondary = Ink,
        secondaryContainer = GoldLight,
        onSecondaryContainer = Ink,
        background = Sand,
        onBackground = Ink,
        surface = Sand,
        onSurface = Ink,
        surfaceVariant = SandContainer,
        onSurfaceVariant = MutedInk,
        outline = Color(0xFF7A7D72),
        error = ErrorRed,
        onError = Color.White
    )

private val DarkColors =
    darkColorScheme(
        primary = GoldLight,
        onPrimary = DeepGreenDark,
        primaryContainer = DeepGreen,
        onPrimaryContainer = Color.White,
        secondary = Gold,
        onSecondary = Ink,
        secondaryContainer = Color(0xFF4A3D18),
        onSecondaryContainer = GoldLight,
        background = Night,
        onBackground = NightText,
        surface = NightSurface,
        onSurface = NightText,
        surfaceVariant = Color(0xFF2A261F),
        onSurfaceVariant = Color(0xFFCFC7B8),
        outline = Color(0xFF958F82),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005)
    )

@Composable
fun SabbehTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val typography = remember(fontScale) { scaledTypography(fontScale) }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = typography,
        content = content
    )
}
