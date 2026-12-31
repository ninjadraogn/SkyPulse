package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SkyPulseDarkColorScheme = darkColorScheme(
    primary = RadarCyan,
    onPrimary = OnRadarCyan,
    primaryContainer = RadarCyanContainer,
    onPrimaryContainer = OnRadarCyanContainer,
    secondary = SolarAmber,
    onSecondary = OnSolarAmber,
    secondaryContainer = SolarAmberContainer,
    onSecondaryContainer = OnSolarAmberContainer,
    tertiary = TelemetryMint,
    onTertiary = OnTelemetryMint,
    tertiaryContainer = TelemetryMintContainer,
    onTertiaryContainer = OnTelemetryMintContainer,
    error = AlertCrimson,
    onError = OnAlertCrimson,
    errorContainer = AlertCrimsonContainer,
    onErrorContainer = OnAlertCrimsonContainer,
    background = DeepObsidian,
    onBackground = IceWhite,
    surface = MidnightSlate,
    onSurface = IceWhite,
    surfaceVariant = ElevatedNavy,
    onSurfaceVariant = MistGray,
    surfaceContainerLowest = DeepObsidian,
    surfaceContainerLow = MidnightSlate,
    surfaceContainer = ElevatedNavy,
    surfaceContainerHigh = HighNavy,
    surfaceContainerHighest = HighestNavy,
    outline = OutlineNavy,
    outlineVariant = OutlineSubtle
)

private val SkyPulseLightColorScheme = lightColorScheme(
    primary = SkyDayPrimary,
    onPrimary = Color.White,
    primaryContainer = SkyDayPrimaryContainer,
    onPrimaryContainer = SkyDayOnPrimaryContainer,
    secondary = SkyDaySecondary,
    onSecondary = Color.White,
    secondaryContainer = SkyDaySecondaryContainer,
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = SkyDayTertiary,
    onTertiary = Color.White,
    tertiaryContainer = SkyDayTertiaryContainer,
    onTertiaryContainer = Color(0xFF064E3B),
    error = SkyDayError,
    onError = Color.White,
    errorContainer = SkyDayErrorContainer,
    onErrorContainer = Color(0xFF7F1D1D),
    background = SkyDayBackground,
    onBackground = SkyDayText,
    surface = SkyDaySurface,
    onSurface = SkyDayText,
    surfaceVariant = SkyDayContainer,
    onSurfaceVariant = SkyDayTextMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = SkyDayBackground,
    surfaceContainer = SkyDayContainer,
    surfaceContainerHigh = SkyDayContainerHigh,
    outline = SkyDayOutline,
    outlineVariant = SkyDayContainerHigh
)

val SkyPulseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SkyPulseTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SkyPulseDarkColorScheme else SkyPulseLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = SkyPulseShapes,
        content = content
    )
}
