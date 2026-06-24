package com.apps.unmute.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = NudiPrimary,
    onPrimary = NudiBackground,
    secondary = NudiPrimarySoft,
    tertiary = NudiPrimary,
    background = NudiBackground,
    onBackground = NudiText,
    surface = NudiSurface,
    surfaceVariant = NudiSurfaceRaised,
    onSurface = NudiText,
    onSurfaceVariant = NudiMuted,
    outline = NudiBorder,
)

private val LightColorScheme = lightColorScheme(
    primary = NudiPrimary,
    onPrimary = NudiBackground,
    secondary = NudiPrimarySoft,
    tertiary = NudiPrimary,
    background = NudiBackground,
    onBackground = NudiText,
    surface = NudiSurface,
    surfaceVariant = NudiSurfaceRaised,
    onSurface = NudiText,
    onSurfaceVariant = NudiMuted,
    outline = NudiBorder,
)

@Composable
fun UnMuteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor -> if (darkTheme) DarkColorScheme else LightColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
