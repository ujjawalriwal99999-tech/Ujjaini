package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MiniPlanetDarkColorScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = SpaceAbyss,
    primaryContainer = SpaceElevated,
    onPrimaryContainer = CyanPulse,
    secondary = TealAtmosphere,
    onSecondary = SpaceAbyss,
    secondaryContainer = SpaceSlate,
    onSecondaryContainer = TealAtmosphere,
    tertiary = SolarAmber,
    onTertiary = SpaceAbyss,
    tertiaryContainer = SpaceElevated,
    onTertiaryContainer = SolarGold,
    background = SpaceAbyss,
    onBackground = TextPrimary,
    surface = SpaceObsidian,
    onSurface = TextPrimary,
    surfaceVariant = SpaceSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SpaceAbyss,
    surfaceContainerLow = SpaceObsidian,
    surfaceContainer = SpaceSlate,
    surfaceContainerHigh = SpaceElevated,
    outline = SpaceBorder,
    outlineVariant = GlassPanelBorder,
    error = CoralAlert,
    onError = SpaceAbyss
)

val MiniPlanetShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MiniPlanetTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MiniPlanetDarkColorScheme,
        typography = MiniPlanetTypography,
        shapes = MiniPlanetShapes,
        content = content
    )
}
