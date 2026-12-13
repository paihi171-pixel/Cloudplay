package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CloudPlayColorScheme = darkColorScheme(
    primary = PulseEmerald,
    onPrimary = OnEmerald,
    primaryContainer = PulseEmeraldDim.copy(alpha = 0.25f),
    onPrimaryContainer = PulseEmerald,
    secondary = ElectricCyan,
    onSecondary = OnCyan,
    secondaryContainer = ElectricCyan.copy(alpha = 0.18f),
    onSecondaryContainer = ElectricCyan,
    tertiary = UltraAmber,
    onTertiary = OnEmerald,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianOutline,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline.copy(alpha = 0.55f),
    error = SignalRed,
    onError = OnSignalRed
)

val CloudPlayShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CloudPlayTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CloudPlayColorScheme,
        typography = Typography,
        shapes = CloudPlayShapes,
        content = content
    )
}
