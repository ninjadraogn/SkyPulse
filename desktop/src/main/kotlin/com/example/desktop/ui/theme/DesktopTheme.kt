package com.example.desktop.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Expressive Atmospheric Obsidian & Pixel Weather Palette (Dark)
val DeepObsidian = Color(0xFF0A0C10)
val MidnightSlate = Color(0xFF101318)
val ElevatedNavy = Color(0xFF161B22)
val HighNavy = Color(0xFF1F2630)
val HighestNavy = Color(0xFF2B3442)
val OutlineNavy = Color(0xFF394456)
val OutlineSubtle = Color(0xFF232B37)

// Signature Pixel Weather Card & Expressive Accent Tokens
val PixelCardBlack = Color(0xFF050608)
val PixelCardElevated = Color(0xFF111317)
val PixelPillBorder = Color(0xFF2A2622)
val PixelWarmPeach = Color(0xFFF3C3A3)
val PixelWarmSand = Color(0xFFE5C9A6)
val PixelWarmTaupeFill = Color(0xFF544330)
val PixelWarmTaupeDeep = Color(0xFF3B2F22)
val PixelCoralAlert = Color(0xFFFF7A59)
val PixelRainBlue = Color(0xFF60A5FA)
val PixelSunGold = Color(0xFFFACC15)

// Station pin colors (exact parity with Android handoff spec)
val PinPersonalStation = Color(0xFF34D399)
val PinCommunityPws = Color(0xFF5EEAD4)
val PinMetarModel = PixelWarmPeach

val RadarCyan = Color(0xFF64B5F6)
val RadarCyanBright = Color(0xFF93C5FD)
val OnRadarCyan = Color(0xFF062036)
val RadarCyanContainer = Color(0xFF15344E)
val OnRadarCyanContainer = Color(0xFFD2E8FF)

val SolarAmber = Color(0xFFF3C3A3)
val OnSolarAmber = Color(0xFF3A2210)
val SolarAmberContainer = Color(0xFF4F3824)
val OnSolarAmberContainer = Color(0xFFFFE4CE)

val TelemetryMint = Color(0xFF4ADE80)
val OnTelemetryMint = Color(0xFF052E16)
val TelemetryMintContainer = Color(0xFF113C24)
val OnTelemetryMintContainer = Color(0xFFBBF7D0)

val AlertCrimson = Color(0xFFFF7A59)
val AlertCrimsonDeep = Color(0xFFEF4444)
val OnAlertCrimson = Color(0xFF450B06)
val AlertCrimsonContainer = Color(0xFF4D1A12)
val OnAlertCrimsonContainer = Color(0xFFFFDAD2)

val IceWhite = Color(0xFFF5F6F8)
val MistGray = Color(0xFFB3BCC8)
val SlateMuted = Color(0xFF7B8594)

// Daylight Atmospheric Palette (Light)
val SkyDayBackground = Color(0xFFF2F7FC)
val SkyDaySurface = Color(0xFFFFFFFF)
val SkyDayContainer = Color(0xFFE3EEF8)
val SkyDayContainerHigh = Color(0xFFD5E5F5)
val SkyDayPrimary = Color(0xFF0369A1)
val SkyDayPrimaryContainer = Color(0xFFCFEAFF)
val SkyDayOnPrimaryContainer = Color(0xFF062E47)
val SkyDaySecondary = Color(0xFFB45309)
val SkyDaySecondaryContainer = Color(0xFFFEF3C7)
val SkyDayTertiary = Color(0xFF047857)
val SkyDayTertiaryContainer = Color(0xFFD1FAE5)
val SkyDayError = Color(0xFFDC2626)
val SkyDayErrorContainer = Color(0xFFFEE2E2)
val SkyDayText = Color(0xFF0F172A)
val SkyDayTextMuted = Color(0xFF475569)
val SkyDayOutline = Color(0xFFCBD5E1)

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

val DisplayFontFamily: FontFamily = runCatching {
    FontFamily(
        Font("fonts/space_grotesk.ttf", FontWeight.Normal),
        Font("fonts/space_grotesk.ttf", FontWeight.Medium),
        Font("fonts/space_grotesk.ttf", FontWeight.SemiBold),
        Font("fonts/space_grotesk.ttf", FontWeight.Bold)
    )
}.getOrDefault(FontFamily.SansSerif)

val BodyFontFamily: FontFamily = runCatching {
    FontFamily(
        Font("fonts/plus_jakarta_sans.ttf", FontWeight.Normal),
        Font("fonts/plus_jakarta_sans.ttf", FontWeight.Medium),
        Font("fonts/plus_jakarta_sans.ttf", FontWeight.SemiBold),
        Font("fonts/plus_jakarta_sans.ttf", FontWeight.Bold)
    )
}.getOrDefault(FontFamily.SansSerif)

val TelemetryMonoFamily: FontFamily = runCatching {
    FontFamily(
        Font("fonts/jetbrains_mono.ttf", FontWeight.Normal),
        Font("fonts/jetbrains_mono.ttf", FontWeight.Medium),
        Font("fonts/jetbrains_mono.ttf", FontWeight.Bold)
    )
}.getOrDefault(FontFamily.Monospace)

val DesktopTypography = Typography(
    displayLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 62.sp, letterSpacing = (-1.5).sp),
    displayMedium = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 48.sp, letterSpacing = (-0.75).sp),
    displaySmall = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineMedium = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    headlineSmall = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = TelemetryMonoFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    labelSmall = TextStyle(fontFamily = TelemetryMonoFamily, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp)
)

val SkyPulseDesktopShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SkyPulseDesktopTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SkyPulseDarkColorScheme else SkyPulseLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = DesktopTypography,
        shapes = SkyPulseDesktopShapes,
        content = content
    )
}
