package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val CardroomDarkColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = GoldOnPrimary,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldOnContainer,
    secondary = EmeraldSecondary,
    onSecondary = EmeraldOnSecondary,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldOnContainer,
    tertiary = BrassHighlight,
    onTertiary = GoldOnPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CardroomSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardroomSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = CardroomSurface,
    surfaceContainer = CardroomSurfaceHigh,
    surfaceContainerHigh = CardroomSurfaceHighest,
    error = CrimsonError,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonOnContainer,
    outline = OutlineSubtle,
)

private val CardroomShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SafethPokerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CardroomDarkColorScheme,
        typography = AppTypography,
        shapes = CardroomShapes,
        content = content,
    )
}
