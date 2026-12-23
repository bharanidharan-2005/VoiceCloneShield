package com.voxaegis.app.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

data class VoxAegisAccessibilityConfig(
    val largeTextEnabled: Boolean = false,
    val highContrastEnabled: Boolean = false
)

val LocalVoxAegisAccessibility = staticCompositionLocalOf { VoxAegisAccessibilityConfig() }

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

private val VoxAegisHighContrastColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color(0xFF000000),
    primaryContainer = PrimaryBlue,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFC4B5FD),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF030712),
    onBackground = Color.White,
    surface = Color(0xFF0B1120),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF111827),
    onSurfaceVariant = Color(0xFFE2E8F0),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFF64748B),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF000000)
)

@Composable
fun VoxAegisTheme(
    largeText: Boolean = false,
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val currentDensity = LocalDensity.current
    val scaledDensity = if (largeText) {
        Density(currentDensity.density, fontScale = currentDensity.fontScale * 1.22f)
    } else {
        currentDensity
    }
    val colors = if (highContrast) VoxAegisHighContrastColorScheme else VoxAegisDarkColorScheme

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalVoxAegisAccessibility provides VoxAegisAccessibilityConfig(largeText, highContrast)
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = VoxAegisTypography,
            shapes = VoxAegisShapes,
            content = content
        )
    }
}
