package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BesuraDarkColorScheme = darkColorScheme(
    primary = BesuraGreen,
    onPrimary = BesuraDeepBlack,
    primaryContainer = BesuraGreenDark,
    onPrimaryContainer = BesuraTextPrimary,
    secondary = BesuraAccentBlue,
    onSecondary = BesuraDeepBlack,
    secondaryContainer = BesuraElevatedSurface,
    onSecondaryContainer = BesuraTextPrimary,
    tertiary = BesuraAccentPurple,
    onTertiary = BesuraDeepBlack,
    background = BesuraBlack,
    onBackground = BesuraTextPrimary,
    surface = BesuraDarkSurface,
    onSurface = BesuraTextPrimary,
    surfaceVariant = BesuraElevatedSurface,
    onSurfaceVariant = BesuraTextSecondary,
    surfaceContainer = BesuraCardSurface,
    outline = BesuraSliderInactive,
    outlineVariant = BesuraDivider
)

@Composable
fun BesuraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BesuraDarkColorScheme,
        typography = Typography,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    BesuraTheme(content = content)
}

