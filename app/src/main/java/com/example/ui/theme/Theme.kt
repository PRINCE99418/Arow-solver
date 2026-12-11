package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = EmeraldNeon,
    onPrimary = Color(0xFF042014),
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldNeon,
    secondary = ElectricCyan,
    onSecondary = Color(0xFF041F2E),
    secondaryContainer = CyanDarkContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = AmberGlow,
    onTertiary = Color(0xFF241600),
    background = ObsidianBg,
    onBackground = InkLight,
    surface = GraphiteSurface,
    onSurface = InkLight,
    surfaceVariant = GraphiteSurfaceHigh,
    onSurfaceVariant = InkMuted,
    outline = SlateBorder,
    outlineVariant = Color(0xFF1F2A3A),
    error = SoftCrimson,
    onError = Color.White,
    errorContainer = CrimsonDarkContainer,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val LightColors = lightColorScheme(
    primary = DeepEmerald,
    onPrimary = Color.White,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = OceanCyan,
    onSecondary = Color.White,
    secondaryContainer = CyanLightContainer,
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = InkDark,
    surface = PureCardSurface,
    onSurface = InkDark,
    surfaceVariant = MistSurfaceHigh,
    onSurfaceVariant = InkMutedLight,
    outline = MistBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = CrimsonLight,
    onError = Color.White,
    errorContainer = CrimsonLightContainer,
    onErrorContainer = Color(0xFF991B1B)
)

@Composable
fun ArrowGuideTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = Typography,
        content = content
    )
}
