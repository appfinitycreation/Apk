package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimaryDark,
    primaryContainer = DeepNavyElevated,
    onPrimaryContainer = TextPrimaryDark,
    secondary = EmeraldLive,
    onSecondary = TextPrimaryDark,
    secondaryContainer = DeepNavyCard,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = VioletHistory,
    onTertiary = TextPrimaryDark,
    background = DeepNavyBg,
    onBackground = TextPrimaryDark,
    surface = DeepNavySurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = DeepNavyCard,
    onSurfaceVariant = TextSecondaryDark,
    outline = DeepNavyBorder,
    error = LiveRed,
    onError = TextPrimaryDark
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = LightSurface,
    primaryContainer = LightCard,
    onPrimaryContainer = TextPrimaryLight,
    secondary = EmeraldDark,
    onSecondary = LightSurface,
    secondaryContainer = LightCard,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = VioletHistory,
    onTertiary = LightSurface,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightCard,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightBorder,
    error = LiveRed,
    onError = LightSurface
)

@Composable
fun SmartWhiteboardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
