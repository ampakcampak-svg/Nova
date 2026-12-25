package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NovaCrystalColorScheme = darkColorScheme(
    primary = CrystalPearl,
    onPrimary = OnCrystalPearl,
    primaryContainer = TintMint,
    onPrimaryContainer = IridescentMint,
    secondary = IridescentLavender,
    onSecondary = OnCrystalPearl,
    secondaryContainer = TintLavender,
    onSecondaryContainer = VioletGlow,
    tertiary = IridescentCyan,
    onTertiary = OnCrystalPearl,
    background = MidnightBase,
    onBackground = TextPrimary,
    surface = MidnightDeep,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = TextSecondary,
    outline = CrystalBorder,
    outlineVariant = CrystalBorderSoft,
    error = IridescentPink,
    onError = OnCrystalPearl,
    errorContainer = TintPink,
    onErrorContainer = IridescentPink,
    surfaceContainerLowest = MidnightBase,
    surfaceContainerLow = MidnightDeep,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalElevated,
    surfaceContainerHighest = CrystalFillStrong
)

val NovaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun NovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NovaCrystalColorScheme,
        typography = Typography,
        shapes = NovaShapes,
        content = content
    )
}
