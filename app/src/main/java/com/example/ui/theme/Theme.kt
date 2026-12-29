package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KoreksiDarkColorScheme = darkColorScheme(
    primary = SignalOrange,
    onPrimary = OnSignalOrange,
    primaryContainer = SignalOrangeContainer,
    onPrimaryContainer = SignalOrangeLight,
    secondary = SkyEnrich,
    onSecondary = SkyEnrichContainer,
    secondaryContainer = SkyEnrichContainer,
    onSecondaryContainer = OnSkyEnrichContainer,
    tertiary = AmberGlow,
    onTertiary = AmberContainer,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = ObsidianBg,
    onBackground = ChalkText,
    surface = SlateSurface,
    onSurface = ChalkText,
    surfaceVariant = SlateContainerHigh,
    onSurfaceVariant = ChalkTextMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateContainerLow,
    surfaceContainer = SlateContainer,
    surfaceContainerHigh = SlateContainerHigh,
    surfaceContainerHighest = SlateContainerHighest,
    outline = SlateOutline,
    outlineVariant = SlateOutlineVariant,
    error = CrimsonFail,
    onError = ChalkText,
    errorContainer = CrimsonFailContainer,
    onErrorContainer = OnCrimsonFailContainer
)

val KoreksiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KoreksiCerdasTheme(
    content: @Composable () -> Unit
) {
    // Always uses the curated high-contrast dark classroom theme requested by the user.
    MaterialTheme(
        colorScheme = KoreksiDarkColorScheme,
        typography = Typography,
        shapes = KoreksiShapes,
        content = content
    )
}
