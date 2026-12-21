package com.voxaegis.app.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val VoxAegisDarkColorScheme = darkColorScheme(
    primary = PrimaryBlue,
    onPrimary = TextPrimary,
    primaryContainer = PrimaryBlueDark,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricBlue,
    onSecondary = NavyBackground,
    secondaryContainer = ElevatedSurface,
    onSecondaryContainer = ElectricBlue,
    tertiary = VioletAccent,
    onTertiary = TextPrimary,
    background = NavyBackground,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = TextSecondary,
    outline = SubtleBorder,
    outlineVariant = ElevatedSurface,
    error = SecurityRed,
    onError = TextPrimary
)

@Composable
fun VoxAegisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VoxAegisDarkColorScheme,
        typography = VoxAegisTypography,
        shapes = VoxAegisShapes,
        content = content
    )
}
