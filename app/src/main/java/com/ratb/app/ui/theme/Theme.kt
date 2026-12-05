@file:Suppress("MagicNumber")

package com.ratb.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** True when the app is rendering its dark palette, regardless of the system setting. */
val LocalRatbDarkTheme = staticCompositionLocalOf { false }

private val LightColors =
    lightColorScheme(
        primary = DeepGreen,
        onPrimary = Color.White,
        primaryContainer = SandContainer,
        onPrimaryContainer = DeepGreen,
        secondary = Gold,
        onSecondary = GoldInk,
        secondaryContainer = Gold,
        onSecondaryContainer = GoldInk,
        tertiary = DeepGreen,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFECE4D1),
        onTertiaryContainer = DeepGreen,
        background = Sand,
        onBackground = Ink,
        surface = Sand,
        onSurface = Ink,
        surfaceVariant = SandContainer,
        onSurfaceVariant = MutedInk,
        outline = OutlineLight,
        outlineVariant = OutlineLight,
        error = ErrorRed,
        onError = Color.White
    )

private val DarkColors =
    darkColorScheme(
        primary = NightGold,
        onPrimary = Night,
        primaryContainer = NightGoldContainer,
        onPrimaryContainer = NightGold,
        secondary = NightGold,
        onSecondary = Night,
        secondaryContainer = NightGoldContainer,
        onSecondaryContainer = NightGold,
        tertiary = NightGold,
        onTertiary = Night,
        tertiaryContainer = NightGreen,
        onTertiaryContainer = Color.White,
        background = Night,
        onBackground = NightText,
        surface = NightSurface,
        onSurface = NightText,
        surfaceVariant = NightSurfaceVariant,
        onSurfaceVariant = NightMuted,
        outline = OutlineDark,
        outlineVariant = OutlineDark,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005)
    )

@Composable
fun RatbTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val typography = remember(fontScale) { scaledTypography(fontScale) }
    CompositionLocalProvider(LocalRatbDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = typography,
            content = content
        )
    }
}
