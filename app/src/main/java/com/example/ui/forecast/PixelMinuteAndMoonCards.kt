package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.weather.DaylightTelemetry
import com.example.data.weather.MoonAstronomyCalculator
import com.example.data.weather.MoonAstronomyTelemetry
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos

private data class MinuteBucket(
    val offsetMinutes: Int,
    val mmPerHour: Double
)

/**
 * Minute-by-minute next-hour precipitation timeline (12 crisp 5-minute intervals from Now to +60m)
 * interpolated directly from live Open-Meteo minutely_15 / hourly precipitation telemetry.
 */
@Composable
fun PixelMinutePrecipTimelineCard(
    bundle: WeatherBundle,
    useImperial: Boolean,
    onOpenPrecipDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val buckets = remember(bundle.precipNowcast, bundle.hourly, bundle.consensus.precipitationMm) {
        buildNextHourBuckets(bundle)
    }

    val maxRate = buckets.maxOfOrNull { it.mmPerHour } ?: 0.0
    val firstWet = buckets.firstOrNull { it.mmPerHour >= 0.12 }
    val firstDryAfterWet = if (firstWet != null && firstWet.offsetMinutes == 0) {
        buckets.drop(1).firstOrNull { it.mmPerHour < 0.12 }
    } else null

    val headline = when {
        firstWet == null -> "Dry for the next hour"
        firstWet.offsetMinutes == 0 && firstDryAfterWet != null ->
            "${intensityWord(firstWet.mmPerHour)} rain tapering in ~${firstDryAfterWet.offsetMinutes} min"
        firstWet.offsetMinutes == 0 ->
            "${intensityWord(maxRate)} precipitation continuing for the next hour"
        else ->
            "${intensityWord(firstWet.mmPerHour)} rain starting in ~${firstWet.offsetMinutes} min"
    }

    val peakProb = bundle.hourly.take(2).maxOfOrNull { it.precipProbability } ?: 0
    val subtitle = when {
        firstWet == null && peakProb >= 25 -> "No measurable rain in the next 60m · $peakProb% chance later"
        firstWet == null -> "Live 15-min nowcast shows clear radar overhead"
        else -> {
            val (peakAmt, unit) = WeatherFormatters.formatPrecipitationAmount(maxRate, useImperial)
            "Peak rate ~$peakAmt $unit/hr · Tap for full hourly precipitation"
        }
    }

    val accentColor = if (firstWet != null) PixelRainBlue else PixelWarmPeach

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        border = BorderStroke(
            1.dp,
            if (firstWet != null) PixelRainBlue.copy(alpha = 0.40f) else Color.White.copy(alpha = 0.08f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPrecipDetail)
            .testTag("pixel_minutecast_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (firstWet != null) Icons.Filled.Umbrella else Icons.Filled.WaterDrop,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Next-hour precipitation",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    FeatureHelpIconButton(
                        title = "Next-Hour Rain Timeline",
                        summary = "Shows minute-by-minute rainfall intensity for the next 60 minutes using live 15-minute nowcast data (or high-resolution hourly telemetry when 15-min data is unavailable). Bars scale against Light, Moderate, and Heavy thresholds.",
                        testTag = "help_minutecast_card"
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Open full precipitation view",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // 60-minute Canvas timeline chart
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .padding(top = 4.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val leftPad = 4.dp.toPx()
                    val rightPad = 48.dp.toPx()
                    val chartW = (size.width - leftPad - rightPad).coerceAtLeast(60f)
                    val topPad = 8.dp.toPx()
                    val bottomPad = 6.dp.toPx()
                    val chartH = (size.height - topPad - bottomPad).coerceAtLeast(24f)
                    val scaleCeiling = maxOf(6.0, maxRate * 1.2)

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    val guideLevels = listOf(1.5, 4.0) // Light / Moderate guides
                    guideLevels.forEach { lvl ->
                        val frac = (lvl / scaleCeiling).toFloat().coerceIn(0.15f, 0.92f)
                        val y = topPad + chartH * (1f - frac)
                        drawLine(
                            color = Color.White.copy(alpha = 0.12f),
                            start = Offset(leftPad, y),
                            end = Offset(leftPad + chartW, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    // Baseline
                    val baseY = topPad + chartH
                    drawLine(
                        color = Color.White.copy(alpha = 0.18f),
                        start = Offset(leftPad, baseY),
                        end = Offset(leftPad + chartW, baseY),
                        strokeWidth = 1.dp.toPx()
                    )

                    val count = buckets.size.coerceAtLeast(1)
                    val slotW = chartW / count
                    val barW = (slotW * 0.62f).coerceIn(6.dp.toPx(), 18.dp.toPx())

                    buckets.forEachIndexed { idx, b ->
                        val norm = (b.mmPerHour / scaleCeiling).toFloat().coerceIn(0f, 1f)
                        val barH = if (b.mmPerHour < 0.08) 4.dp.toPx() else (chartH * norm).coerceAtLeast(10.dp.toPx())
                        val x = leftPad + idx * slotW + (slotW - barW) / 2f
                        val barColor = when {
                            b.mmPerHour < 0.08 -> Color.White.copy(alpha = 0.16f)
                            b.mmPerHour < 1.5 -> Color(0xFF7DD3FC)
                            b.mmPerHour < 4.5 -> Color(0xFF38BDF8)
                            else -> Color(0xFF818CF8)
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(x, baseY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }

                // Right-side intensity labels
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Heavy",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Mod",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Light",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                }
            }

            // Time axis labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Now", "15m", "30m", "45m", "60m").forEach { lbl ->
                    Text(
                        text = lbl,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lbl == "Now") Color.White else Color.White.copy(alpha = 0.62f),
                        fontWeight = if (lbl == "Now") FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

private fun intensityWord(mmPerHour: Double): String = when {
    mmPerHour < 1.5 -> "Light"
    mmPerHour < 5.0 -> "Moderate"
    else -> "Heavy"
}

private fun buildNextHourBuckets(bundle: WeatherBundle): List<MinuteBucket> {
    val nowcast = bundle.precipNowcast.sortedBy { it.offsetMinutes }
    val finePoints = nowcast.filter { it.offsetMinutes in 0..75 }
    return (0 until 12).map { idx ->
        val minute = idx * 5
        val rate = if (finePoints.size >= 2) {
            interpolateRate(finePoints.map { it.offsetMinutes to it.precipitationMmPerHour }, minute)
        } else {
            val hr0 = bundle.hourly.getOrNull(0)?.precipitationMm ?: bundle.consensus.precipitationMm
            val hr1 = bundle.hourly.getOrNull(1)?.precipitationMm ?: hr0
            val t = minute / 60.0
            (hr0 * (1.0 - t) + hr1 * t).coerceAtLeast(0.0)
        }
        MinuteBucket(offsetMinutes = minute, mmPerHour = rate.coerceAtLeast(0.0))
    }
}

private fun interpolateRate(points: List<Pair<Int, Double>>, targetMinute: Int): Double {
    val exact = points.firstOrNull { it.first == targetMinute }
    if (exact != null) return exact.second
    val prev = points.lastOrNull { it.first < targetMinute } ?: points.first()
    val next = points.firstOrNull { it.first > targetMinute } ?: points.last()
    if (prev.first == next.first) return prev.second
    val frac = (targetMinute - prev.first).toDouble() / (next.first - prev.first).toDouble()
    return prev.second + (next.second - prev.second) * frac.coerceIn(0.0, 1.0)
}

/**
 * Modular Moon Phase & Astronomy Card displaying a real-time astronomically rendered lunar disc
 * (lit/shadowed terminator computed from synodic phase), illumination percentage, lunar age,
 * and countdowns to the next Full Moon & New Moon. Tapping opens the combined Sun & Moon detail view.
 */
@Composable
fun PixelMoonAstronomyCard(
    daylight: DaylightTelemetry?,
    nowMillis: Long = System.currentTimeMillis(),
    cloudCoverPercent: Int? = null,
    visibilityKm: Double? = null,
    compact: Boolean = false,
    showDetails: Boolean = true,
    onOpenSunAndMoon: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    MoonAstronomySection(
        daylight = daylight,
        nowMillis = nowMillis,
        cloudCoverPercent = cloudCoverPercent,
        visibilityKm = visibilityKm,
        compact = compact,
        showDetails = showDetails,
        showOpenHint = onOpenSunAndMoon != null,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onOpenSunAndMoon != null) {
                    Modifier.clickable(onClick = onOpenSunAndMoon)
                } else {
                    Modifier
                }
            )
            .testTag("pixel_moon_astronomy_card")
    )
}

/**
 * Shared Moon & Astronomy section embedded inside the Sunrise, Sunset & Moon drill-down screen
 * as well as the standalone Moon & Astronomy forecast card.
 */
@Composable
fun MoonAstronomySection(
    daylight: DaylightTelemetry?,
    nowMillis: Long = System.currentTimeMillis(),
    cloudCoverPercent: Int? = null,
    visibilityKm: Double? = null,
    compact: Boolean = false,
    showDetails: Boolean = true,
    showOpenHint: Boolean = false,
    modifier: Modifier = Modifier
) {
    val moon = remember(nowMillis / 600_000L) {
        MoonAstronomyCalculator.compute(nowMillis)
    }
    val stargazing = remember(cloudCoverPercent, visibilityKm, moon.illuminationPercent) {
        if (cloudCoverPercent != null) {
            StargazingEvaluator.evaluate(
                cloudCoverPercent = cloudCoverPercent,
                visibilityKm = visibilityKm ?: 16.0,
                moonIlluminationPercent = moon.illuminationPercent
            )
        } else {
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 16.dp else 20.dp,
                vertical = if (compact) 12.dp else 18.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NightsStay,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Moon & astronomy",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    FeatureHelpIconButton(
                        title = "Moon Phase & Astronomy",
                        summary = "Calculated directly from the astronomical 29.53-day lunar synodic cycle. Waxing phases grow brighter toward Full Moon; waning phases dim toward New Moon.",
                        testTag = "help_moon_astronomy_card"
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PixelWarmTaupeFill.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "${moon.illuminationPercent}% lit",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PixelWarmSand,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (showOpenHint) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open Sunrise, sunset & moon",
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LunarDiscCanvas(
                    moon = moon,
                    modifier = Modifier.size(if (compact) 58.dp else 84.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
                ) {
                    Text(
                        text = moon.phaseName,
                        style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "Day %.1f of 29.5 · %s",
                            moon.lunarAgeDays,
                            if (moon.isWaxing) "Waxing (growing)" else "Waning (fading)"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    if (daylight != null && showDetails) {
                        Text(
                            text = "Dawn ${daylight.resolvedDawnLabel} · Dusk ${daylight.resolvedDuskLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmPeach.copy(alpha = 0.90f)
                        )
                    }
                }
            }

            if (showDetails) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AstronomyStatChip(
                        label = "NEXT FULL MOON",
                        value = moon.nextFullMoonLabel,
                        subValue = if (moon.daysToFullMoon == 0) "Tonight" else "In ${moon.daysToFullMoon}d",
                        modifier = Modifier.weight(1f)
                    )
                    AstronomyStatChip(
                        label = "NEXT NEW MOON",
                        value = moon.nextNewMoonLabel,
                        subValue = if (moon.daysToNewMoon == 0) "Tonight" else "In ${moon.daysToNewMoon}d",
                        modifier = Modifier.weight(1f)
                    )
                    AstronomyStatChip(
                        label = "DAYLIGHT",
                        value = daylight?.daylightDurationLabel ?: "--",
                        subValue = daylight?.sunsetLabel?.let { "Set $it" } ?: "Solar cycle",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (stargazing != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PixelCardElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("astronomy_stargazing_chip")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "NIGHT SKY & STARGAZING",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = PixelWarmPeach
                                )
                                Text(
                                    text = stargazing.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = PixelWarmTaupeFill.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = stargazing.rating,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PixelWarmSand,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class StargazingAssessment(
    val rating: String,
    val score: Int,
    val summary: String
)

object StargazingEvaluator {
    fun evaluate(
        cloudCoverPercent: Int,
        visibilityKm: Double,
        moonIlluminationPercent: Int
    ): StargazingAssessment {
        val cloudClarity = (100 - cloudCoverPercent.coerceIn(0, 100)) * 0.65
        val visFactor = (visibilityKm.coerceIn(0.0, 20.0) / 20.0) * 20.0
        val darknessFactor = (100 - moonIlluminationPercent.coerceIn(0, 100)) * 0.15
        val score = (cloudClarity + visFactor + darknessFactor).toInt().coerceIn(0, 100)
        val rating = when {
            score >= 78 -> "Excellent"
            score >= 58 -> "Good"
            score >= 38 -> "Fair"
            else -> "Obscured"
        }
        val summary = when {
            cloudCoverPercent >= 75 -> "Heavy cloud deck ($cloudCoverPercent%) will limit visible stars tonight."
            moonIlluminationPercent >= 80 && cloudCoverPercent < 35 ->
                "Clear skies, though a bright moon ($moonIlluminationPercent% lit) softens faint stars."
            score >= 78 -> "Crisp sky clarity (${cloudCoverPercent}% clouds) — ideal for stargazing after dusk."
            score >= 58 -> "Good viewing windows between light clouds (${cloudCoverPercent}% cover)."
            else -> "Mixed clouds and haze may reduce faint star contrast tonight."
        }
        return StargazingAssessment(rating = rating, score = score, summary = summary)
    }
}

@Composable
private fun AstronomyStatChip(
    label: String,
    value: String,
    subValue: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PixelCardElevated,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = PixelWarmPeach,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LunarDiscCanvas(
    moon: MoonAstronomyTelemetry,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val radius = size.minDimension * 0.44f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val discRect = Rect(cx - radius, cy - radius, cx + radius, cy + radius)

        // Subtle atmospheric moon halo proportional to illumination
        val glowAlpha = 0.08f + (moon.illuminationPercent / 100f) * 0.16f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFDE6B8).copy(alpha = glowAlpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius * 1.45f
            ),
            radius = radius * 1.45f,
            center = Offset(cx, cy)
        )

        val circleClip = Path().apply { addOval(discRect) }
        clipPath(circleClip) {
            // Unlit dark lunar face
            drawCircle(
                color = Color(0xFF1D2230),
                radius = radius,
                center = Offset(cx, cy)
            )

            // Lit portion geometry:
            // phase 0.0 = New, 0.25 = First Quarter (right half lit), 0.5 = Full, 0.75 = Last Quarter (left half lit)
            val litBrush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF7E3), Color(0xFFEBD2A0), Color(0xFFCBB182)),
                center = Offset(cx - radius * 0.2f, cy - radius * 0.2f),
                radius = radius * 1.35f
            )

            val p = moon.phaseFraction
            val k = cos(2.0 * Math.PI * p).toFloat() // +1 at new, 0 at quarters, -1 at full
            val rx = abs(k) * radius

            if (p in 0.02..0.98) {
                if (p < 0.5) {
                    // Waxing: right semicircle is lit
                    drawArc(
                        brush = litBrush,
                        startAngle = -90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(cx - radius, cy - radius),
                        size = Size(radius * 2f, radius * 2f)
                    )
                    // Terminator ellipse: dark if crescent (p < 0.25), lit if gibbous (p >= 0.25)
                    val terminatorRect = Rect(cx - rx, cy - radius, cx + rx, cy + radius)
                    if (p < 0.25) {
                        drawOval(
                            color = Color(0xFF1D2230),
                            topLeft = terminatorRect.topLeft,
                            size = terminatorRect.size
                        )
                    } else {
                        drawOval(
                            brush = litBrush,
                            topLeft = terminatorRect.topLeft,
                            size = terminatorRect.size
                        )
                    }
                } else {
                    // Waning: left semicircle is lit
                    drawArc(
                        brush = litBrush,
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(cx - radius, cy - radius),
                        size = Size(radius * 2f, radius * 2f)
                    )
                    // Terminator ellipse: lit if gibbous (p < 0.75), dark if crescent (p >= 0.75)
                    val terminatorRect = Rect(cx - rx, cy - radius, cx + rx, cy + radius)
                    if (p < 0.75) {
                        drawOval(
                            brush = litBrush,
                            topLeft = terminatorRect.topLeft,
                            size = terminatorRect.size
                        )
                    } else {
                        drawOval(
                            color = Color(0xFF1D2230),
                            topLeft = terminatorRect.topLeft,
                            size = terminatorRect.size
                        )
                    }
                }
            }

            // Subtle lunar maria craters for tactile polish
            drawCircle(
                color = Color.Black.copy(alpha = 0.08f),
                radius = radius * 0.20f,
                center = Offset(cx + radius * 0.22f, cy - radius * 0.18f)
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.07f),
                radius = radius * 0.14f,
                center = Offset(cx - radius * 0.26f, cy + radius * 0.24f)
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.06f),
                radius = radius * 0.11f,
                center = Offset(cx + radius * 0.08f, cy + radius * 0.30f)
            )
        }

        // Crisp subtle rim
        drawCircle(
            color = Color.White.copy(alpha = 0.16f),
            radius = radius,
            center = Offset(cx, cy),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
        )
    }
}
