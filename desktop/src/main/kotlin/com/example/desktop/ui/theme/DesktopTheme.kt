package com.example.desktop.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Three selectable desktop visual themes:
 * - [ATMOSPHERIC_GLASS]: Default Windows 11 Mica / Fluent twilight glass with icy cyan accents.
 * - [AERO_TELEMETRY]: Precision avionics & pro-meteorology console in carbon graphite, amber & cyan.
 * - [DAYLIGHT_NORDIC]: Calm editorial daylight porcelain with crisp white cards and cobalt accents.
 */
enum class DesktopVisualTheme(
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val isDark: Boolean
) {
    ATMOSPHERIC_GLASS(
        label = "Atmospheric Glass",
        shortLabel = "Glass",
        subtitle = "Frosted twilight slate & icy cyan",
        isDark = true
    ),
    AERO_TELEMETRY(
        label = "Aero Telemetry",
        shortLabel = "Aero",
        subtitle = "Carbon avionics, amber & monospace",
        isDark = true
    ),
    DAYLIGHT_NORDIC(
        label = "Daylight Nordic",
        shortLabel = "Nordic",
        subtitle = "Clean porcelain daylight & cobalt",
        isDark = false
    )
}

@Immutable
data class SkyPulseThemeTokens(
    val theme: DesktopVisualTheme,
    val canvasTop: Color,
    val canvasBottom: Color,
    val ambientGlowPrimary: Color,
    val ambientGlowSecondary: Color,
    val titleBarBg: Color,
    val railBg: Color,
    val cardBg: Color,
    val cardElevatedBg: Color,
    val cardSubtleBg: Color,
    val heroGradStart: Color,
    val heroGradEnd: Color,
    val cardBorder: Color,
    val cardTopHighlight: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val accentText: Color,
    val onAccentButton: Color,
    val good: Color,
    val goodSoft: Color,
    val goodBorder: Color,
    val info: Color,
    val infoSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val warnBorder: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerBorder: Color,
    val chartStroke: Color,
    val chartFillTop: Color,
    val chartGrid: Color,
    val tempRangeStart: Color,
    val tempRangeEnd: Color,
    val cardRadius: Dp,
    val subRadius: Dp,
    val pillRadius: Dp,
    val cardShadowElevation: Dp,
    val showAeroGrid: Boolean,
    val preferMonoNumbers: Boolean,
    val showLeftActiveRailBar: Boolean
)

// Legacy compatibility color tokens (referenced across platform & screens)
val DeepObsidian = Color(0xFF08101E)
val MidnightSlate = Color(0xFF0D1729)
val ElevatedNavy = Color(0xFF142238)
val HighNavy = Color(0xFF1C2D49)
val HighestNavy = Color(0xFF263A5C)
val OutlineNavy = Color(0xFF344A6E)
val OutlineSubtle = Color(0xFF21314B)

val PixelCardBlack = Color(0xFF060B12)
val PixelCardElevated = Color(0xFF101826)
val PixelPillBorder = Color(0xFF2A3B55)
val PixelWarmPeach = Color(0xFF7DD3FC)
val PixelWarmSand = Color(0xFFBAE6FD)
val PixelWarmTaupeFill = Color(0xFF153852)
val PixelWarmTaupeDeep = Color(0xFF102A40)
val PixelCoralAlert = Color(0xFFFB7185)
val PixelRainBlue = Color(0xFF38BDF8)
val PixelSunGold = Color(0xFFFBBF24)

// Station pin colors
val PinPersonalStation = Color(0xFF34D399)
val PinCommunityPws = Color(0xFF38BDF8)
val PinMetarModel = Color(0xFFFBBF24)

val RadarCyan = Color(0xFF38BDF8)
val RadarCyanBright = Color(0xFF7DD3FC)
val OnRadarCyan = Color(0xFF04182B)
val RadarCyanContainer = Color(0xFF13334D)
val OnRadarCyanContainer = Color(0xFFE0F2FE)

val SolarAmber = Color(0xFFF59E0B)
val OnSolarAmber = Color(0xFF1F1303)
val SolarAmberContainer = Color(0xFF3B280D)
val OnSolarAmberContainer = Color(0xFFFEF3C7)

val TelemetryMint = Color(0xFF34D399)
val OnTelemetryMint = Color(0xFF042619)
val TelemetryMintContainer = Color(0xFF0E3526)
val OnTelemetryMintContainer = Color(0xFFD1FAE5)

val AlertCrimson = Color(0xFFFB7185)
val AlertCrimsonDeep = Color(0xFFE11D48)
val OnAlertCrimson = Color(0xFF420612)
val AlertCrimsonContainer = Color(0xFF3F131F)
val OnAlertCrimsonContainer = Color(0xFFFFE4E6)

val IceWhite = Color(0xFFF1F6FC)
val MistGray = Color(0xFF9CB3CF)
val SlateMuted = Color(0xFF6C85A4)

// =========================================================================
// THEME 1: ATMOSPHERIC GLASS (Windows 11 Mica / Fluent Dark — Default)
// =========================================================================
val AtmosphericGlassTokens = SkyPulseThemeTokens(
    theme = DesktopVisualTheme.ATMOSPHERIC_GLASS,
    canvasTop = Color(0xFF08101E),
    canvasBottom = Color(0xFF070D19),
    ambientGlowPrimary = Color(0x3638BDF8),
    ambientGlowSecondary = Color(0x286366F1),
    titleBarBg = Color(0xE0091222),
    railBg = Color(0xCC0B1526),
    cardBg = Color(0xB8132036),
    cardElevatedBg = Color(0xCC1B2D4A),
    cardSubtleBg = Color(0x14FFFFFF),
    heroGradStart = Color(0xCC1C365C),
    heroGradEnd = Color(0xCC0E1C35),
    cardBorder = Color(0x2994C5FF),
    cardTopHighlight = Color(0x3AE0F2FE),
    divider = Color(0x2294C5FF),
    textPrimary = Color(0xFFF1F6FC),
    textSecondary = Color(0xFF9CB3CF),
    textMuted = Color(0xFF6F89A8),
    accent = Color(0xFF38BDF8),
    accentSoft = Color(0x2E38BDF8),
    accentBorder = Color(0x6B38BDF8),
    accentText = Color(0xFF7DD3FC),
    onAccentButton = Color(0xFF041424),
    good = Color(0xFF34D399),
    goodSoft = Color(0x2610B981),
    goodBorder = Color(0x4D34D399),
    info = Color(0xFF7DD3FC),
    infoSoft = Color(0x2638BDF8),
    warn = Color(0xFFFCD34D),
    warnSoft = Color(0x24FBBF24),
    warnBorder = Color(0x4DFBBF24),
    danger = Color(0xFFFB7185),
    dangerSoft = Color(0x28F43F5E),
    dangerBorder = Color(0x52FB7185),
    chartStroke = Color(0xFF38BDF8),
    chartFillTop = Color(0x5238BDF8),
    chartGrid = Color(0x1C94C5FF),
    tempRangeStart = Color(0xFF38BDF8),
    tempRangeEnd = Color(0xFF818CF8),
    cardRadius = 18.dp,
    subRadius = 12.dp,
    pillRadius = 999.dp,
    cardShadowElevation = 0.dp,
    showAeroGrid = false,
    preferMonoNumbers = false,
    showLeftActiveRailBar = false
)

// =========================================================================
// THEME 2: AERO TELEMETRY (Precision Avionics / Pro-Meteorology Dark)
// =========================================================================
val AeroTelemetryTokens = SkyPulseThemeTokens(
    theme = DesktopVisualTheme.AERO_TELEMETRY,
    canvasTop = Color(0xFF080A0D),
    canvasBottom = Color(0xFF0B0E13),
    ambientGlowPrimary = Color(0x12F59E0B),
    ambientGlowSecondary = Color(0x1022D3EE),
    titleBarBg = Color(0xFF07090C),
    railBg = Color(0xFF0A0D12),
    cardBg = Color(0xFF0F131A),
    cardElevatedBg = Color(0xFF151C26),
    cardSubtleBg = Color(0xFF121720),
    heroGradStart = Color(0xFF131922),
    heroGradEnd = Color(0xFF0E131A),
    cardBorder = Color(0xFF202834),
    cardTopHighlight = Color(0xFF2C3647),
    divider = Color(0xFF1E2633),
    textPrimary = Color(0xFFE6ECF4),
    textSecondary = Color(0xFF8C9BB0),
    textMuted = Color(0xFF5D6C82),
    accent = Color(0xFFF59E0B),
    accentSoft = Color(0x26F59E0B),
    accentBorder = Color(0x75F59E0B),
    accentText = Color(0xFFFBBF24),
    onAccentButton = Color(0xFF090B0E),
    good = Color(0xFF10B981),
    goodSoft = Color(0x2410B981),
    goodBorder = Color(0x5910B981),
    info = Color(0xFF22D3EE),
    infoSoft = Color(0x2222D3EE),
    warn = Color(0xFFF59E0B),
    warnSoft = Color(0x24F59E0B),
    warnBorder = Color(0x5CF59E0B),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0x26EF4444),
    dangerBorder = Color(0x59EF4444),
    chartStroke = Color(0xFFF59E0B),
    chartFillTop = Color(0x3DF59E0B),
    chartGrid = Color(0x1E94A3B8),
    tempRangeStart = Color(0xFF22D3EE),
    tempRangeEnd = Color(0xFFF59E0B),
    cardRadius = 10.dp,
    subRadius = 6.dp,
    pillRadius = 6.dp,
    cardShadowElevation = 0.dp,
    showAeroGrid = true,
    preferMonoNumbers = true,
    showLeftActiveRailBar = true
)

// =========================================================================
// THEME 3: DAYLIGHT NORDIC (Minimalist Editorial Light)
// =========================================================================
val DaylightNordicTokens = SkyPulseThemeTokens(
    theme = DesktopVisualTheme.DAYLIGHT_NORDIC,
    canvasTop = Color(0xFFF3F6FA),
    canvasBottom = Color(0xFFECF1F7),
    ambientGlowPrimary = Color(0x1F60A5FA),
    ambientGlowSecondary = Color(0x1438BDF8),
    titleBarBg = Color(0xFFFFFFFF),
    railBg = Color(0xFFFFFFFF),
    cardBg = Color(0xFFFFFFFF),
    cardElevatedBg = Color(0xFFF8FAFC),
    cardSubtleBg = Color(0xFFF1F5F9),
    heroGradStart = Color(0xFFEAF3FF),
    heroGradEnd = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE2E8F0),
    cardTopHighlight = Color(0xFFE2E8F0),
    divider = Color(0xFFE2E8F0),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF2563EB),
    accentSoft = Color(0xFFEFF6FF),
    accentBorder = Color(0xFFBFDBFE),
    accentText = Color(0xFF1D4ED8),
    onAccentButton = Color(0xFFFFFFFF),
    good = Color(0xFF047857),
    goodSoft = Color(0xFFECFDF5),
    goodBorder = Color(0xFFA7F3D0),
    info = Color(0xFF1D4ED8),
    infoSoft = Color(0xFFEFF6FF),
    warn = Color(0xFFB45309),
    warnSoft = Color(0xFFFFFBEB),
    warnBorder = Color(0xFFFDE68A),
    danger = Color(0xFFB91C1C),
    dangerSoft = Color(0xFFFEF2F2),
    dangerBorder = Color(0xFFFECACA),
    chartStroke = Color(0xFF2563EB),
    chartFillTop = Color(0x362563EB),
    chartGrid = Color(0x140F172A),
    tempRangeStart = Color(0xFF3B82F6),
    tempRangeEnd = Color(0xFFF59E0B),
    cardRadius = 20.dp,
    subRadius = 14.dp,
    pillRadius = 999.dp,
    cardShadowElevation = 2.dp,
    showAeroGrid = false,
    preferMonoNumbers = false,
    showLeftActiveRailBar = false
)

fun tokensForTheme(theme: DesktopVisualTheme): SkyPulseThemeTokens = when (theme) {
    DesktopVisualTheme.ATMOSPHERIC_GLASS -> AtmosphericGlassTokens
    DesktopVisualTheme.AERO_TELEMETRY -> AeroTelemetryTokens
    DesktopVisualTheme.DAYLIGHT_NORDIC -> DaylightNordicTokens
}

val LocalSkyPulseTokens = staticCompositionLocalOf { AtmosphericGlassTokens }

private fun colorSchemeFor(tokens: SkyPulseThemeTokens) = if (tokens.theme.isDark) {
    darkColorScheme(
        primary = tokens.accent,
        onPrimary = tokens.onAccentButton,
        primaryContainer = tokens.accentSoft,
        onPrimaryContainer = tokens.accentText,
        secondary = tokens.info,
        onSecondary = tokens.onAccentButton,
        secondaryContainer = tokens.infoSoft,
        onSecondaryContainer = tokens.info,
        tertiary = tokens.good,
        onTertiary = Color(0xFF042619),
        tertiaryContainer = tokens.goodSoft,
        onTertiaryContainer = tokens.good,
        error = tokens.danger,
        onError = Color.White,
        errorContainer = tokens.dangerSoft,
        onErrorContainer = tokens.danger,
        background = tokens.canvasTop,
        onBackground = tokens.textPrimary,
        surface = tokens.railBg,
        onSurface = tokens.textPrimary,
        surfaceVariant = tokens.cardSubtleBg,
        onSurfaceVariant = tokens.textSecondary,
        surfaceContainerLowest = tokens.canvasBottom,
        surfaceContainerLow = tokens.railBg,
        surfaceContainer = tokens.cardBg,
        surfaceContainerHigh = tokens.cardElevatedBg,
        surfaceContainerHighest = tokens.cardElevatedBg,
        outline = tokens.cardBorder,
        outlineVariant = tokens.divider
    )
} else {
    lightColorScheme(
        primary = tokens.accent,
        onPrimary = tokens.onAccentButton,
        primaryContainer = tokens.accentSoft,
        onPrimaryContainer = tokens.accentText,
        secondary = tokens.warn,
        onSecondary = Color.White,
        secondaryContainer = tokens.warnSoft,
        onSecondaryContainer = tokens.warn,
        tertiary = tokens.good,
        onTertiary = Color.White,
        tertiaryContainer = tokens.goodSoft,
        onTertiaryContainer = tokens.good,
        error = tokens.danger,
        onError = Color.White,
        errorContainer = tokens.dangerSoft,
        onErrorContainer = tokens.danger,
        background = tokens.canvasTop,
        onBackground = tokens.textPrimary,
        surface = tokens.cardBg,
        onSurface = tokens.textPrimary,
        surfaceVariant = tokens.cardSubtleBg,
        onSurfaceVariant = tokens.textSecondary,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = tokens.canvasTop,
        surfaceContainer = tokens.cardBg,
        surfaceContainerHigh = tokens.cardSubtleBg,
        surfaceContainerHighest = tokens.cardElevatedBg,
        outline = tokens.cardBorder,
        outlineVariant = tokens.divider
    )
}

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
    displayLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 54.sp, lineHeight = 60.sp, letterSpacing = (-1.5).sp),
    displayMedium = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-0.75).sp),
    displaySmall = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    headlineMedium = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    headlineSmall = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 17.sp),
    labelMedium = TextStyle(fontFamily = TelemetryMonoFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    labelSmall = TextStyle(fontFamily = TelemetryMonoFamily, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp)
)

private fun shapesFor(tokens: SkyPulseThemeTokens) = Shapes(
    extraSmall = RoundedCornerShape(tokens.subRadius.coerceAtMost(8.dp)),
    small = RoundedCornerShape(tokens.subRadius),
    medium = RoundedCornerShape(tokens.cardRadius),
    large = RoundedCornerShape(tokens.cardRadius),
    extraLarge = RoundedCornerShape(tokens.cardRadius + 4.dp)
)

@Composable
fun SkyPulseDesktopTheme(
    visualTheme: DesktopVisualTheme = DesktopVisualTheme.ATMOSPHERIC_GLASS,
    content: @Composable () -> Unit
) {
    val tokens = tokensForTheme(visualTheme)
    CompositionLocalProvider(LocalSkyPulseTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorSchemeFor(tokens),
            typography = DesktopTypography,
            shapes = shapesFor(tokens),
            content = content
        )
    }
}

@Composable
fun SkyPulseDesktopTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    SkyPulseDesktopTheme(
        visualTheme = if (darkTheme) DesktopVisualTheme.ATMOSPHERIC_GLASS else DesktopVisualTheme.DAYLIGHT_NORDIC,
        content = content
    )
}
