package com.example.data.weather

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class RadarPalettePreset(
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
    val isColorblindSafe: Boolean
) {
    CLASSIC_NWS(
        displayName = "Standard NWS",
        shortLabel = "Standard",
        subtitle = "Classic Doppler green → yellow → red → magenta ramp",
        isColorblindSafe = false
    ),
    DEUTERANOPIA_SAFE(
        displayName = "Deuteranopia / Protanopia",
        shortLabel = "Red-Green Safe",
        subtitle = "Eliminates red-green confusion: sky blue → cyan → gold → magenta",
        isColorblindSafe = true
    ),
    TRITANOPIA_SAFE(
        displayName = "Tritanopia Safe",
        shortLabel = "Blue-Yellow Safe",
        subtitle = "Eliminates blue-yellow confusion: teal → emerald → coral → crimson",
        isColorblindSafe = true
    ),
    OKABE_ITO(
        displayName = "Okabe-Ito Universal",
        shortLabel = "Okabe-Ito",
        subtitle = "Scientific high-contrast palette safe across red-green & blue-yellow vision",
        isColorblindSafe = true
    ),
    HIGH_CONTRAST_MONO(
        displayName = "Monochrome Luminance",
        shortLabel = "Monochrome",
        subtitle = "Stepwise brightness ramp with distinct shapes for total colorblindness",
        isColorblindSafe = true
    ),
    CUSTOM(
        displayName = "Custom Palette",
        shortLabel = "Custom",
        subtitle = "Personalized colors for radar intensity & storm tracking tracks",
        isColorblindSafe = true
    )
}

enum class RadarTileRemapMode {
    NONE,
    REFLECTIVITY,
    VELOCITY
}

enum class PaletteColorSlot(
    val label: String,
    val section: String
) {
    RADAR_LIGHT("Light Precip (5–20 dBZ)", "Radar Layers"),
    RADAR_MODERATE("Moderate (25–35 dBZ)", "Radar Layers"),
    RADAR_HEAVY("Heavy Rain (40–50 dBZ)", "Radar Layers"),
    RADAR_EXTREME("Extreme / Hail (55+ dBZ)", "Radar Layers"),
    VELOCITY_INBOUND("Velocity Inbound (-kt)", "Radar Layers"),
    VELOCITY_OUTBOUND("Velocity Outbound (+kt)", "Radar Layers"),
    STORM_TORNADO("Tornado Track & Cone", "Storm Tracking"),
    STORM_SEVERE("Severe Cell Track", "Storm Tracking"),
    STORM_CONVECTIVE("Heavy Convective Cell", "Storm Tracking"),
    STORM_PRECIP_CELL("Rain Cell Track", "Storm Tracking")
}

data class AccessibleColorSwatch(
    val name: String,
    val argb: Long
)

val CURATED_ACCESSIBLE_SWATCHES: List<AccessibleColorSwatch> = listOf(
    AccessibleColorSwatch("Ice Cyan", 0xFF56B4E9),
    AccessibleColorSwatch("Deep Blue", 0xFF0072B2),
    AccessibleColorSwatch("Teal", 0xFF009E73),
    AccessibleColorSwatch("Mint", 0xFF34D399),
    AccessibleColorSwatch("Sun Yellow", 0xFFF0E442),
    AccessibleColorSwatch("Warm Gold", 0xFFE69F00),
    AccessibleColorSwatch("Vermilion", 0xFFD55E00),
    AccessibleColorSwatch("Coral Red", 0xFFFF3B5C),
    AccessibleColorSwatch("Magenta", 0xFFCC79A7),
    AccessibleColorSwatch("Vivid Violet", 0xFFD946EF),
    AccessibleColorSwatch("Slate Gray", 0xFF94A3B8),
    AccessibleColorSwatch("Pure White", 0xFFF8FAFC)
)

data class RadarColorPaletteConfig(
    val preset: RadarPalettePreset = RadarPalettePreset.CLASSIC_NWS,
    val radarLightArgb: Long = 0xFF22C55E,
    val radarModerateArgb: Long = 0xFFFACC15,
    val radarHeavyArgb: Long = 0xFFEF4444,
    val radarExtremeArgb: Long = 0xFFD946EF,
    val velocityInboundArgb: Long = 0xFF22C55E,
    val velocityOutboundArgb: Long = 0xFFEF4444,
    val stormTornadoArgb: Long = 0xFFFF3B5C,
    val stormSevereArgb: Long = 0xFFFF8A3D,
    val stormConvectiveArgb: Long = 0xFFFACC15,
    val stormPrecipCellArgb: Long = 0xFF38BDF8,
    val distinctSeverityPatterns: Boolean = true,
    val highContrastOutlines: Boolean = true
) {
    val requiresTileRemapping: Boolean
        get() = preset != RadarPalettePreset.CLASSIC_NWS

    val radarStopsArgb: List<Long>
        get() = listOf(radarLightArgb, radarModerateArgb, radarHeavyArgb, radarExtremeArgb)

    fun stormArgbFor(severity: StormCellSeverity): Long = when (severity) {
        StormCellSeverity.TORNADO -> stormTornadoArgb
        StormCellSeverity.SEVERE -> stormSevereArgb
        StormCellSeverity.HEAVY_CONVECTIVE -> stormConvectiveArgb
        StormCellSeverity.PRECIP_CELL -> stormPrecipCellArgb
    }

    fun alertArgbFor(severity: AlertSeverity): Long = when (severity) {
        AlertSeverity.EXTREME -> stormTornadoArgb
        AlertSeverity.SEVERE -> stormSevereArgb
        AlertSeverity.MODERATE -> stormConvectiveArgb
        AlertSeverity.MINOR -> stormPrecipCellArgb
    }

    fun valueForSlot(slot: PaletteColorSlot): Long = when (slot) {
        PaletteColorSlot.RADAR_LIGHT -> radarLightArgb
        PaletteColorSlot.RADAR_MODERATE -> radarModerateArgb
        PaletteColorSlot.RADAR_HEAVY -> radarHeavyArgb
        PaletteColorSlot.RADAR_EXTREME -> radarExtremeArgb
        PaletteColorSlot.VELOCITY_INBOUND -> velocityInboundArgb
        PaletteColorSlot.VELOCITY_OUTBOUND -> velocityOutboundArgb
        PaletteColorSlot.STORM_TORNADO -> stormTornadoArgb
        PaletteColorSlot.STORM_SEVERE -> stormSevereArgb
        PaletteColorSlot.STORM_CONVECTIVE -> stormConvectiveArgb
        PaletteColorSlot.STORM_PRECIP_CELL -> stormPrecipCellArgb
    }

    fun withCustomSlot(slot: PaletteColorSlot, argb: Long): RadarColorPaletteConfig {
        val opaque = sanitizeOpaqueArgb(argb)
        return when (slot) {
            PaletteColorSlot.RADAR_LIGHT -> copy(preset = RadarPalettePreset.CUSTOM, radarLightArgb = opaque)
            PaletteColorSlot.RADAR_MODERATE -> copy(preset = RadarPalettePreset.CUSTOM, radarModerateArgb = opaque)
            PaletteColorSlot.RADAR_HEAVY -> copy(preset = RadarPalettePreset.CUSTOM, radarHeavyArgb = opaque)
            PaletteColorSlot.RADAR_EXTREME -> copy(preset = RadarPalettePreset.CUSTOM, radarExtremeArgb = opaque)
            PaletteColorSlot.VELOCITY_INBOUND -> copy(preset = RadarPalettePreset.CUSTOM, velocityInboundArgb = opaque)
            PaletteColorSlot.VELOCITY_OUTBOUND -> copy(preset = RadarPalettePreset.CUSTOM, velocityOutboundArgb = opaque)
            PaletteColorSlot.STORM_TORNADO -> copy(preset = RadarPalettePreset.CUSTOM, stormTornadoArgb = opaque)
            PaletteColorSlot.STORM_SEVERE -> copy(preset = RadarPalettePreset.CUSTOM, stormSevereArgb = opaque)
            PaletteColorSlot.STORM_CONVECTIVE -> copy(preset = RadarPalettePreset.CUSTOM, stormConvectiveArgb = opaque)
            PaletteColorSlot.STORM_PRECIP_CELL -> copy(preset = RadarPalettePreset.CUSTOM, stormPrecipCellArgb = opaque)
        }
    }

    fun paletteSignature(): String =
        "${preset.name}:${radarLightArgb}:${radarModerateArgb}:${radarHeavyArgb}:${radarExtremeArgb}:${velocityInboundArgb}:${velocityOutboundArgb}"

    fun statusBadge(): String = if (preset == RadarPalettePreset.CLASSIC_NWS) {
        "Standard NWS"
    } else {
        preset.shortLabel
    }

    companion object {
        fun sanitizeOpaqueArgb(raw: Long): Long = (raw and 0x00FFFFFFL) or 0xFF000000L

        fun forPreset(
            preset: RadarPalettePreset,
            distinctSeverityPatterns: Boolean = true,
            highContrastOutlines: Boolean = true
        ): RadarColorPaletteConfig = when (preset) {
            RadarPalettePreset.CLASSIC_NWS -> RadarColorPaletteConfig(
                preset = preset,
                radarLightArgb = 0xFF22C55E,
                radarModerateArgb = 0xFFFACC15,
                radarHeavyArgb = 0xFFEF4444,
                radarExtremeArgb = 0xFFD946EF,
                velocityInboundArgb = 0xFF22C55E,
                velocityOutboundArgb = 0xFFEF4444,
                stormTornadoArgb = 0xFFFF3B5C,
                stormSevereArgb = 0xFFFF8A3D,
                stormConvectiveArgb = 0xFFFACC15,
                stormPrecipCellArgb = 0xFF38BDF8,
                distinctSeverityPatterns = distinctSeverityPatterns,
                highContrastOutlines = highContrastOutlines
            )

            // Red-green safe: Blue -> Bright Cyan -> Warm Gold -> Vivid Magenta (zero green/red ambiguity)
            RadarPalettePreset.DEUTERANOPIA_SAFE -> RadarColorPaletteConfig(
                preset = preset,
                radarLightArgb = 0xFF0072B2,
                radarModerateArgb = 0xFF56B4E9,
                radarHeavyArgb = 0xFFE69F00,
                radarExtremeArgb = 0xFFF0E442,
                velocityInboundArgb = 0xFF56B4E9,
                velocityOutboundArgb = 0xFFE69F00,
                stormTornadoArgb = 0xFFE879F9,
                stormSevereArgb = 0xFFE69F00,
                stormConvectiveArgb = 0xFFF0E442,
                stormPrecipCellArgb = 0xFF56B4E9,
                distinctSeverityPatterns = distinctSeverityPatterns,
                highContrastOutlines = highContrastOutlines
            )

            // Blue-yellow safe: Deep Teal -> Bright Mint -> Coral Orange -> Vivid Crimson
            RadarPalettePreset.TRITANOPIA_SAFE -> RadarColorPaletteConfig(
                preset = preset,
                radarLightArgb = 0xFF0D9488,
                radarModerateArgb = 0xFF5EEAD4,
                radarHeavyArgb = 0xFFFB7185,
                radarExtremeArgb = 0xFFDC2626,
                velocityInboundArgb = 0xFF2DD4BF,
                velocityOutboundArgb = 0xFFF43F5E,
                stormTornadoArgb = 0xFFFF1F5A,
                stormSevereArgb = 0xFFFB7185,
                stormConvectiveArgb = 0xFFFCA5A5,
                stormPrecipCellArgb = 0xFF2DD4BF,
                distinctSeverityPatterns = distinctSeverityPatterns,
                highContrastOutlines = highContrastOutlines
            )

            // Okabe-Ito universal high-contrast palette
            RadarPalettePreset.OKABE_ITO -> RadarColorPaletteConfig(
                preset = preset,
                radarLightArgb = 0xFF56B4E9,
                radarModerateArgb = 0xFF009E73,
                radarHeavyArgb = 0xFFE69F00,
                radarExtremeArgb = 0xFFCC79A7,
                velocityInboundArgb = 0xFF0072B2,
                velocityOutboundArgb = 0xFFD55E00,
                stormTornadoArgb = 0xFFCC79A7,
                stormSevereArgb = 0xFFD55E00,
                stormConvectiveArgb = 0xFFF0E442,
                stormPrecipCellArgb = 0xFF56B4E9,
                distinctSeverityPatterns = distinctSeverityPatterns,
                highContrastOutlines = highContrastOutlines
            )

            // Stepwise luminance ramp for achromatopsia / monochrome vision
            RadarPalettePreset.HIGH_CONTRAST_MONO -> RadarColorPaletteConfig(
                preset = preset,
                radarLightArgb = 0xFF475569,
                radarModerateArgb = 0xFF94A3B8,
                radarHeavyArgb = 0xFFCBD5E1,
                radarExtremeArgb = 0xFFFFFFFF,
                velocityInboundArgb = 0xFF64748B,
                velocityOutboundArgb = 0xFFF8FAFC,
                stormTornadoArgb = 0xFFFFFFFF,
                stormSevereArgb = 0xFFE2E8F0,
                stormConvectiveArgb = 0xFFCBD5E1,
                stormPrecipCellArgb = 0xFF94A3B8,
                distinctSeverityPatterns = true,
                highContrastOutlines = true
            )

            RadarPalettePreset.CUSTOM -> forPreset(
                RadarPalettePreset.OKABE_ITO,
                distinctSeverityPatterns = distinctSeverityPatterns,
                highContrastOutlines = highContrastOutlines
            ).copy(preset = RadarPalettePreset.CUSTOM)
        }
    }
}

/**
 * Pure Kotlin pixel remapper that converts standard NEXRAD / RainViewer Doppler radar pixels
 * (reflectivity green-yellow-red-magenta and velocity green-vs-red) onto any colorblind-friendly
 * or user-customized palette while preserving original alpha and fine storm-core detail.
 */
object RadarTileColorRemapper {

    /**
     * Estimates normalized meteorological reflectivity intensity [0f..1f] from an RGB pixel
     * originating from NEXRAD N0Q/N0B or RainViewer NEXRAD Level-III radar tiles.
     */
    fun estimateReflectivityIntensity(r: Int, g: Int, b: Int): Float {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC
        val sat = if (maxC <= 0.001f) 0f else delta / maxC

        // Very bright desaturated white/gray pixels in NEXRAD indicate extreme 70+ dBZ hail cores
        if (sat < 0.18f) {
            return if (maxC > 0.78f) 0.96f else (maxC * 0.25f).coerceIn(0f, 0.25f)
        }

        val hue = when {
            delta <= 0.0001f -> 0f
            maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
            maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        return when {
            // Cyan / Teal / Light Blue (5-20 dBZ light echoes)
            hue in 165f..255f -> {
                val frac = ((245f - hue) / 80f).coerceIn(0f, 1f)
                (0.04f + frac * 0.14f)
            }
            // Greens (20-35 dBZ light to moderate rain)
            hue in 85f..165f -> {
                val frac = ((165f - hue) / 80f).coerceIn(0f, 1f)
                // Darker green in NEXRAD is slightly heavier than pale mint green
                val depthBoost = (1f - maxC).coerceIn(0f, 0.45f) * 0.22f
                (0.18f + frac * 0.24f + depthBoost).coerceIn(0.16f, 0.48f)
            }
            // Yellow -> Orange (35-48 dBZ moderate to heavy rain)
            hue in 22f..85f -> {
                val frac = ((85f - hue) / 63f).coerceIn(0f, 1f)
                (0.46f + frac * 0.26f)
            }
            // Red (48-58 dBZ heavy convective core)
            hue < 22f || hue >= 342f -> {
                val redProgress = if (hue >= 342f) {
                    (360f - hue) / 18f
                } else {
                    (22f - hue) / 22f * 0.5f
                }
                (0.72f + redProgress * 0.13f).coerceIn(0.72f, 0.86f)
            }
            // Magenta / Purple / Violet (58-75 dBZ extreme storm & hail core)
            else -> {
                val frac = ((342f - hue) / 87f).coerceIn(0f, 1f)
                (0.86f + frac * 0.14f).coerceIn(0.86f, 1f)
            }
        }
    }

    fun interpolateFourStop(t: Float, c0: Int, c1: Int, c2: Int, c3: Int): Int {
        val clamped = t.coerceIn(0f, 1f)
        val scaled = clamped * 3f
        val (from, to, localT) = when {
            scaled <= 1f -> Triple(c0, c1, scaled)
            scaled <= 2f -> Triple(c1, c2, scaled - 1f)
            else -> Triple(c2, c3, scaled - 2f)
        }
        return lerpRgb(from, to, localT)
    }

    fun lerpRgb(c0: Int, c1: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r0 = (c0 shr 16) and 0xFF
        val g0 = (c0 shr 8) and 0xFF
        val b0 = c0 and 0xFF
        val r1 = (c1 shr 16) and 0xFF
        val g1 = (c1 shr 8) and 0xFF
        val b1 = c1 and 0xFF
        val r = (r0 + (r1 - r0) * f).roundToInt().coerceIn(0, 255)
        val g = (g0 + (g1 - g0) * f).roundToInt().coerceIn(0, 255)
        val b = (b0 + (b1 - b0) * f).roundToInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or b
    }

    fun remapReflectivityPixel(argb: Int, config: RadarColorPaletteConfig): Int {
        val alpha = (argb ushr 24) and 0xFF
        if (alpha < 8) return 0
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF

        val intensity = estimateReflectivityIntensity(r, g, b)
        val rgb = interpolateFourStop(
            t = intensity,
            c0 = config.radarLightArgb.toInt(),
            c1 = config.radarModerateArgb.toInt(),
            c2 = config.radarHeavyArgb.toInt(),
            c3 = config.radarExtremeArgb.toInt()
        )
        return (alpha shl 24) or (rgb and 0x00FFFFFF)
    }

    /**
     * Remaps NEXRAD Doppler Velocity pixels (green = inbound toward radar, red = outbound away)
     * onto the palette's colorblind-safe inbound/outbound colors while keeping neutral 0-kt gray.
     */
    fun remapVelocityPixel(argb: Int, config: RadarColorPaletteConfig): Int {
        val alpha = (argb ushr 24) and 0xFF
        if (alpha < 8) return 0
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF

        val neutralGray = 0x64748B
        val dominance = (g - r) / 255f
        val magnitude = (abs(g - r) / 210f).coerceIn(0f, 1f)

        val rgb = when {
            dominance > 0.06f -> {
                // Inbound (traditionally green/cyan) -> palette inbound color
                lerpRgb(neutralGray, config.velocityInboundArgb.toInt(), (0.35f + magnitude * 0.65f).coerceAtMost(1f))
            }
            dominance < -0.06f -> {
                // Outbound (traditionally red/pink) -> palette outbound color
                lerpRgb(neutralGray, config.velocityOutboundArgb.toInt(), (0.35f + magnitude * 0.65f).coerceAtMost(1f))
            }
            b > r + 25 && b > g + 25 -> {
                // Range-folded purple/blue -> keep distinct slate violet
                0x818CF8
            }
            else -> neutralGray
        }
        return (alpha shl 24) or (rgb and 0x00FFFFFF)
    }

    fun remapArgbBuffer(
        pixels: IntArray,
        mode: RadarTileRemapMode,
        config: RadarColorPaletteConfig
    ) {
        if (mode == RadarTileRemapMode.NONE || !config.requiresTileRemapping) return
        when (mode) {
            RadarTileRemapMode.REFLECTIVITY -> {
                for (i in pixels.indices) {
                    val p = pixels[i]
                    if ((p ushr 24) >= 8) {
                        pixels[i] = remapReflectivityPixel(p, config)
                    }
                }
            }
            RadarTileRemapMode.VELOCITY -> {
                for (i in pixels.indices) {
                    val p = pixels[i]
                    if ((p ushr 24) >= 8) {
                        pixels[i] = remapVelocityPixel(p, config)
                    }
                }
            }
            RadarTileRemapMode.NONE -> Unit
        }
    }
}
