package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ChatXDarkColorScheme = darkColorScheme(
    primary = NeonViolet,
    onPrimary = PureWhite,
    primaryContainer = ElevatedPurpleCard,
    onPrimaryContainer = SoftLavender,
    secondary = ElectricCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = DeepPurpleSurface,
    onSecondaryContainer = ElectricCyan,
    tertiary = NeonMagenta,
    onTertiary = PureWhite,
    background = ObsidianBlack,
    onBackground = PureWhite,
    surface = CosmicVoid,
    onSurface = PureWhite,
    surfaceVariant = DeepPurpleSurface,
    onSurfaceVariant = MutedSlate,
    outline = PurpleBorder,
    outlineVariant = ElevatedPurpleCard,
    error = AlertRed,
    onError = PureWhite
)

private val ChatXLightColorScheme = lightColorScheme(
    primary = NeonViolet,
    onPrimary = PureWhite,
    primaryContainer = LightCard,
    onPrimaryContainer = LightInk,
    secondary = NeonBlue,
    onSecondary = PureWhite,
    secondaryContainer = LightCard,
    onSecondaryContainer = LightInk,
    tertiary = NeonMagenta,
    onTertiary = PureWhite,
    background = LightCanvas,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightMuted,
    outline = LightBorder,
    outlineVariant = LightCard,
    error = AlertRed,
    onError = PureWhite
)

val ChatXShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ChatXTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ChatXDarkColorScheme else ChatXLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ChatXTypography,
        shapes = ChatXShapes,
        content = content
    )
}
