package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NightLiteColorScheme = darkColorScheme(
    primary = AmberGlow,
    onPrimary = OnAmber,
    primaryContainer = AmberContainer,
    onPrimaryContainer = OnAmberContainer,
    secondary = EmberSoft,
    onSecondary = OnAmber,
    secondaryContainer = EmberContainer,
    onSecondaryContainer = OnEmberContainer,
    tertiary = SageGlow,
    onTertiary = NightVoid,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = NightVoid,
    onBackground = CreamText,
    surface = NightSurface,
    onSurface = CreamText,
    surfaceVariant = NightSurfaceContainer,
    onSurfaceVariant = WarmMuted,
    surfaceContainerLowest = NightVoid,
    surfaceContainerLow = NightSurfaceContainerLow,
    surfaceContainer = NightSurfaceContainer,
    surfaceContainerHigh = NightSurfaceContainerHigh,
    surfaceContainerHighest = NightSurfaceContainerHighest,
    outline = OutlineWarm,
    outlineVariant = OutlineSubtle,
    error = AlertWarm,
    onError = NightVoid,
    errorContainer = AlertContainer,
    onErrorContainer = CreamText
)

val NightLiteShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NightLiteTheme(
    content: @Composable () -> Unit
) {
    // Always render in low-glare nocturnal palette so opening the app in bed never causes eye strain.
    MaterialTheme(
        colorScheme = NightLiteColorScheme,
        typography = NightLiteTypography,
        shapes = NightLiteShapes,
        content = content
    )
}
