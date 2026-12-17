package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ApexDarkColorScheme = darkColorScheme(
    primary = SolarOrange,
    onPrimary = TextPrimary,
    primaryContainer = SolarOrangeBright,
    onPrimaryContainer = ObsidianBg,
    secondary = ElectricCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = GunmetalVariant,
    onSecondaryContainer = ElectricCyan,
    tertiary = EmberGold,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = GunmetalSurface,
    onSurface = TextPrimary,
    surfaceVariant = GunmetalVariant,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
    error = CrimsonDanger,
    onError = TextPrimary
)

private val ApexShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun ApexDropTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = AppTypography,
        shapes = ApexShapes,
        content = content
    )
}
