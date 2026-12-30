package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ObsidianStudioColorScheme = darkColorScheme(
    primary = SubAmber,
    onPrimary = OnSubAmber,
    primaryContainer = SubAmberContainer,
    onPrimaryContainer = SubAmberBright,
    secondary = OscilloscopeCyan,
    onSecondary = OnOscilloscopeCyan,
    secondaryContainer = OscilloscopeCyanContainer,
    onSecondaryContainer = OscilloscopeCyan,
    tertiary = SignalEmerald,
    onTertiary = OnOscilloscopeCyan,
    tertiaryContainer = SignalEmeraldContainer,
    onTertiaryContainer = SignalEmerald,
    error = ClipCrimson,
    onError = TextPrimary,
    errorContainer = ClipCrimsonContainer,
    onErrorContainer = ClipCrimson,
    background = ObsidianCanvas,
    onBackground = TextPrimary,
    surface = RackSurface,
    onSurface = TextPrimary,
    surfaceVariant = RackSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = RackSurface,
    surfaceContainer = RackSurfaceElevated,
    surfaceContainerHigh = RackSurfaceHighest,
    surfaceContainerHighest = RackSurfaceHighest,
    outline = RackHairline,
    outlineVariant = RackHairline.copy(alpha = 0.55f)
)

val SubForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SubForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ObsidianStudioColorScheme,
        typography = SubForgeTypography,
        shapes = SubForgeShapes,
        content = content
    )
}
