package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = VaultCrimson,
    onPrimary = Color.White,
    primaryContainer = VaultCrimsonSoft,
    onPrimaryContainer = VaultCrimsonDark,
    secondary = LightInk,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightInk,
    tertiary = VaultSuccess,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightInkSecondary,
    surfaceContainerLow = LightSurfaceContainer,
    outline = LightOutline,
    outlineVariant = Color(0xFFE7E8EC),
    error = VaultDanger,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = VaultCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A0A14),
    onPrimaryContainer = Color(0xFFFFD9DF),
    secondary = DarkInk,
    onSecondary = DarkBackground,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkInk,
    tertiary = Color(0xFF34D399),
    onTertiary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSecondary,
    surfaceContainerLow = DarkSurfaceContainer,
    outline = DarkOutline,
    outlineVariant = Color(0xFF2B2C32),
    error = Color(0xFFF97066),
    onError = DarkBackground
)

private val PinVaultShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PinVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = PinVaultTypography,
        shapes = PinVaultShapes,
        content = content
    )
}
