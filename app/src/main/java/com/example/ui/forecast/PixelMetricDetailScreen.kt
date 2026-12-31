package com.example.ui.forecast

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.weather.AirQualityMetrics
import com.example.data.weather.DailyPollenDay
import com.example.data.weather.DaylightTelemetry
import com.example.data.weather.HourlyForecastItem
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeDeep
import com.example.ui.theme.PixelWarmTaupeFill
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

private val DetailScreenBackground = Color(0xFF070605)
private val DetailCapsuleTrack = Color(0xFFD5C8B8).copy(alpha = 0.72f)

/**
 * Full-screen interactive meteorological detail views matching the Pixel Weather drill-down
 * experience for Precipitation, Wind, Sunrise & sunset, UV index, Humidity, Pollen,
 * Air quality, Visibility, Pressure, and Cloud cover.
 */
@Composable
fun PixelMetricDetailScreen(
    metricType: BentoMetricDetailType,
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    useMph: Boolean,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val useImperial = useMph || useFahrenheit
    val updatedClock = remember(bundle.fetchedAtMillis) {
        WeatherFormatters.formatUpdatedClock(bundle.fetchedAtMillis)
    }

    Surface(
        color = DetailScreenBackground,
        modifier = Modifier
            .fillMaxSize()
            .testTag("metric_detail_screen_${metricType.name.lowercase(Locale.US)}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
        // Clean Pixel Weather Top Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("metric_detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to forecast",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = metricType.screenHeader,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                if (metricType != BentoMetricDetailType.SUNRISE_SUNSET && metricType != BentoMetricDetailType.POLLEN) {
                    Text(
                        text = updatedClock,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            when (metricType) {
                BentoMetricDetailType.PRECIPITATION -> PrecipitationDetailContent(bundle, useImperial)
                BentoMetricDetailType.WIND -> WindDetailContent(bundle, useMph)
                BentoMetricDetailType.SUNRISE_SUNSET -> SunriseSunsetDetailContent(
                    daylight = bundle.daylight,
                    fetchedAtMillis = bundle.fetchedAtMillis,
                    cloudCoverPercent = bundle.consensus.cloudCoverPercent,
                    visibilityKm = bundle.consensus.visibilityKm
                )
                BentoMetricDetailType.UV -> UvIndexDetailContent(bundle)
                BentoMetricDetailType.HUMIDITY -> HumidityDetailContent(bundle, useFahrenheit)
                BentoMetricDetailType.POLLEN -> PollenDetailContent(bundle)
                BentoMetricDetailType.AIR_QUALITY -> AirQualityDetailContent(bundle)
                BentoMetricDetailType.VISIBILITY -> VisibilityDetailContent(bundle, useImperial)
                BentoMetricDetailType.PRESSURE -> PressureDetailContent(bundle)
                BentoMetricDetailType.CLOUD_GUSTS -> CloudGustsDetailContent(bundle, useMph)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
        }
    }
}

@Composable
private fun PrecipitationDetailContent(
    bundle: WeatherBundle,
    useImperial: Boolean
) {
    val todayMm = bundle.daily.firstOrNull()?.precipitationSumMm ?: bundle.consensus.precipitationMm
    val (amountVal, amountUnit) = WeatherFormatters.formatPrecipitationAmount(todayMm, useImperial)
    val displayTotal = if (useImperial && todayMm < 1.27) "<0.05" else amountVal
    val maxHourlyMm = (bundle.hourly.maxOfOrNull { it.precipitationMm } ?: 0.0).coerceAtLeast(1.0)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("precip_detail_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "Today's total",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 42.sp, fontWeight = FontWeight.Medium)) {
                            append(displayTotal)
                        }
                        withStyle(SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.Normal)) {
                            append(" $amountUnit")
                        }
                    },
                    color = Color.White
                )
            }

            if (bundle.hourly.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(bundle.hourly, key = { idx, h -> "${h.timeIso}_$idx" }) { idx, item ->
                        val (hrVal, _) = WeatherFormatters.formatPrecipitationAmount(item.precipitationMm, useImperial)
                        val hrDisplay = if (useImperial && item.precipitationMm < 1.27) "<0.05" else hrVal
                        val barFraction = (item.precipitationMm / maxHourlyMm).toFloat().coerceIn(0.04f, 1f)
                        Column(
                            modifier = Modifier.width(56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveWeatherGlyph(
                                weatherCode = item.weatherCode,
                                isDay = isDaylightHourLabel(item.hourLabel, bundle.consensus.isDay),
                                size = 24.dp
                            )
                            Box(
                                modifier = Modifier
                                    .width(12.dp)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(if (item.precipitationMm > 0.02) barFraction else 0.08f)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (item.precipitationMm > 0.02 || item.precipProbability >= 40) {
                                                PixelRainBlue
                                            } else {
                                                PixelWarmTaupeFill
                                            }
                                        )
                                )
                            }
                            Text(
                                text = hrDisplay,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1
                            )
                            Text(
                                text = "${item.precipProbability}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.precipProbability >= 40) PixelRainBlue else Color.White.copy(alpha = 0.68f),
                                maxLines = 1
                            )
                            Text(
                                text = formatDetailHourLabel(item.hourLabel, idx == 0),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        text = "Precipitation is any liquid or frozen water that forms in the atmosphere and falls back to the earth as rain, sleet, hail, snow, etc.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
    Text(
        text = "This chart measures the amount of precipitation forecasted throughout the day.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
}

@Composable
private fun WindDetailContent(
    bundle: WeatherBundle,
    useMph: Boolean
) {
    val peakWindKmh = maxOf(
        bundle.consensus.windSpeedKmh,
        bundle.hourly.take(12).maxOfOrNull { it.windSpeedKmh } ?: 0.0
    )
    val peakVal = if (useMph) (peakWindKmh * 0.621371).roundToInt() else peakWindKmh.roundToInt()
    val unitLabel = if (useMph) "mph" else "km/h"
    val maxChartKmh = (bundle.hourly.maxOfOrNull { it.windSpeedKmh } ?: 15.0).coerceAtLeast(10.0)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wind_detail_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "High for the rest of the day",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 42.sp, fontWeight = FontWeight.Medium)) {
                            append(peakVal.toString())
                        }
                        withStyle(SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.Normal)) {
                            append(" $unitLabel")
                        }
                    },
                    color = Color.White
                )
            }

            if (bundle.hourly.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(bundle.hourly, key = { idx, h -> "${h.timeIso}_$idx" }) { idx, item ->
                        val speedNum = if (useMph) (item.windSpeedKmh * 0.621371).roundToInt() else item.windSpeedKmh.roundToInt()
                        val cardinal = WeatherFormatters.windCardinal(item.windDirectionDeg)
                        val liftFrac = (item.windSpeedKmh / maxChartKmh).toFloat().coerceIn(0.15f, 1f)
                        Column(
                            modifier = Modifier.width(54.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Subtle vertical height positioning for directional wind badge
                            Box(
                                modifier = Modifier
                                    .height(64.dp)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(bottom = (liftFrac * 28f).dp)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(PixelWarmTaupeFill),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Navigation,
                                        contentDescription = "Wind from $cardinal",
                                        tint = PixelWarmPeach,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .rotate(((item.windDirectionDeg + 180) % 360).toFloat())
                                    )
                                }
                            }
                            Text(
                                text = cardinal,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = speedNum.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = formatDetailHourLabel(item.hourLabel, idx == 0),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        text = "Wind speed is measured by averaging wind speeds over a period of time. Gusts are sudden bursts of wind typically lasting under twenty seconds.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )

    val stationWinds = bundle.stations.filter { it.windSpeedKmh != null }
    if (stationWinds.isNotEmpty()) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = PixelCardBlack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Local Station Anemometers",
                    style = MaterialTheme.typography.titleSmall,
                    color = PixelWarmPeach
                )
                stationWinds.take(5).forEach { st ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = st.stationName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = WeatherFormatters.formatWind(st.windSpeedKmh ?: 0.0, useMph),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SunriseSunsetDetailContent(
    daylight: DaylightTelemetry?,
    fetchedAtMillis: Long,
    cloudCoverPercent: Int,
    visibilityKm: Double
) {
    val dawn = daylight?.resolvedDawnLabel ?: "--:--"
    val sunrise = daylight?.sunriseLabel ?: "--:--"
    val sunset = daylight?.sunsetLabel ?: "--:--"
    val dusk = daylight?.resolvedDuskLabel ?: "--:--"
    val progress = daylight?.progressFraction ?: 0.5f

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sunrise_sunset_detail_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val horizonY = h * 0.54f

                    // Smooth cosine solar elevation bell curve
                    val curvePath = Path().apply {
                        moveTo(0f, horizonY + h * 0.24f)
                        val steps = 64
                        for (i in 0..steps) {
                            val x = (i.toFloat() / steps) * w
                            val phase = (i.toFloat() / steps) * 2f * PI.toFloat()
                            val y = horizonY - (cos(phase - PI.toFloat()) * h * 0.34f)
                            lineTo(x, y)
                        }
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(path = curvePath, color = PixelWarmTaupeFill.copy(alpha = 0.85f))

                    // Twilight darkening below the horizon
                    drawRect(
                        color = Color.Black.copy(alpha = 0.52f),
                        topLeft = Offset(0f, horizonY),
                        size = Size(w, h - horizonY)
                    )

                    // Crisp horizon divider line
                    drawLine(
                        color = Color.White.copy(alpha = 0.38f),
                        start = Offset(0f, horizonY),
                        end = Offset(w, horizonY),
                        strokeWidth = 2.5f
                    )

                    // Glowing sun marker along the daytime arc
                    val sunX = w * (0.25f + progress.coerceIn(0f, 1f) * 0.50f)
                    val sunPhase = (sunX / w) * 2f * PI.toFloat()
                    val sunY = horizonY - (cos(sunPhase - PI.toFloat()) * h * 0.34f)
                    if (daylight?.isDaytime == true) {
                        drawCircle(color = PixelWarmPeach.copy(alpha = 0.32f), radius = 18f, center = Offset(sunX, sunY))
                        drawCircle(color = PixelWarmPeach, radius = 8f, center = Offset(sunX, sunY))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SolarTimeColumn("Dawn", dawn, Modifier.weight(1f))
                SolarTimeColumn("Sunrise", sunrise, Modifier.weight(1f))
                SolarTimeColumn("Sunset", sunset, Modifier.weight(1f))
                SolarTimeColumn("Dusk", dusk, Modifier.weight(1f))
            }
        }
    }

    MoonAstronomySection(
        daylight = daylight,
        nowMillis = fetchedAtMillis,
        cloudCoverPercent = cloudCoverPercent,
        visibilityKm = visibilityKm,
        compact = false,
        showDetails = true,
        showOpenHint = false,
        modifier = Modifier.testTag("sunrise_detail_moon_astronomy_section")
    )

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SolarGlossaryItem("Dawn:", "The first appearance of light in the sky just before sunrise.")
        SolarGlossaryItem("Sunrise:", "When the sun first appears above the horizon.")
        SolarGlossaryItem("Sunset:", "When the sun disappears below the horizon.")
        SolarGlossaryItem("Dusk:", "The last appearance of light in the sky just before nightfall.")
        SolarGlossaryItem("Lunar phase:", "Tracks the Moon's 29.5-day synodic cycle and illumination percentage.")
    }
}

@Composable
private fun SolarTimeColumn(label: String, time: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.72f)
        )
        Text(
            text = time,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun SolarGlossaryItem(term: String, definition: String) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) {
                append("$term ")
            }
            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.88f))) {
                append(definition)
            }
        },
        style = MaterialTheme.typography.bodyLarge,
        lineHeight = 23.sp
    )
}

@Composable
private fun UvIndexDetailContent(bundle: WeatherBundle) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("uv_detail_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bundle.hourly.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(bundle.hourly, key = { idx, h -> "${h.timeIso}_$idx" }) { idx, item ->
                        val uvInt = item.uvIndex.roundToInt().coerceAtLeast(0)
                        val dotColor = uvColorFor(item.uvIndex)
                        val liftFrac = (item.uvIndex / 11.0).toFloat().coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier.width(48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = uvInt.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Box(
                                modifier = Modifier
                                    .height(54.dp)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(bottom = (liftFrac * 36f).dp)
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                            }
                            Text(
                                text = formatDetailHourLabel(item.hourLabel, idx == 0),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        text = "The UV index measures the strength of the sun's ultraviolet (UV) radiation. It is on a scale of 0 to 11+, with the higher values indicating stronger UV radiation.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
    Text(
        text = "UV radiation can cause sunburn, skin cancer, and eye damage. The higher the UV index, the greater the risk of these problems.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
    SolarGlossaryItem(
        "0-2: Low.",
        "No protection needed. You can safely stay outside using minimal sun protection."
    )
    SolarGlossaryItem(
        "3-7: Moderate to High.",
        "Protection needed. Seek shade during late morning through mid-afternoon. When outside, generously apply broad-spectrum SPF-15 or higher sunscreen on exposed skin, and wear protective clothing, a wide-brimmed hat, and sunglasses."
    )
    SolarGlossaryItem(
        "8+: Very high to Extreme.",
        "Extra protection needed. Be careful outside, especially during late morning through mid-afternoon. If your shadow is shorter than you, seek shade and wear protective clothing, a wide-brimmed hat, and sunglasses, and generously apply a minimum of SPF-15, broad-spectrum sunscreen on exposed skin."
    )
}

@Composable
private fun HumidityDetailContent(
    bundle: WeatherBundle,
    useFahrenheit: Boolean
) {
    val avgHumidity = if (bundle.hourly.isNotEmpty()) {
        bundle.hourly.map { it.humidityPercent }.average().roundToInt()
    } else {
        bundle.consensus.humidityPercent
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("humidity_detail_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Today's average",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$avgHumidity%",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
                Text(
                    text = "Dew point ${WeatherFormatters.formatTemp(bundle.consensus.dewPointC, useFahrenheit)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = PixelWarmPeach
                )
            }

            if (bundle.hourly.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(bundle.hourly, key = { idx, h -> "${h.timeIso}_$idx" }) { idx, item ->
                        val frac = (item.humidityPercent / 100f).coerceIn(0.14f, 1f)
                        Column(
                            modifier = Modifier.width(42.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Signature Pixel Weather vertical warm-sand pill capsule with top fill dot
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(116.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(PixelWarmTaupeDeep.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(frac)
                                        .clip(RoundedCornerShape(50))
                                        .background(PixelWarmSand),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF4A3623))
                                    )
                                }
                            }
                            Text(
                                text = "${item.humidityPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1
                            )
                            Text(
                                text = formatDetailHourLabel(item.hourLabel, idx == 0),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        text = "Relative humidity is the percentage of water vapor present in the air compared to the maximum amount the air can hold at a given temperature.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
    Text(
        text = "Dew point is what the temperature would need to be cooled to in order to achieve a relative humidity of 100%.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
}

@Composable
private fun PollenDetailContent(bundle: WeatherBundle) {
    var selectedCategory by remember { mutableIntStateOf(0) } // 0=Grass, 1=Tree, 2=Weed
    val categories = listOf(
        Triple(0, "Grass", Icons.Filled.Grass),
        Triple(1, "Tree", Icons.Filled.Park),
        Triple(2, "Weed", Icons.Filled.Spa)
    )

    val pollenDays: List<DailyPollenDay> = remember(bundle.airQuality, bundle.daily) {
        val fromApi = bundle.airQuality?.dailyPollenForecast.orEmpty()
        if (fromApi.isNotEmpty()) {
            fromApi.take(5)
        } else {
            val gLvl = DailyPollenDay.grainsToLevel(bundle.airQuality?.grassPollen)
            val tLvl = DailyPollenDay.grainsToLevel(bundle.airQuality?.treePollen)
            val wLvl = DailyPollenDay.grainsToLevel(bundle.airQuality?.weedPollen)
            val baseDays = bundle.daily.take(5)
            if (baseDays.isNotEmpty()) {
                baseDays.mapIndexed { idx, d ->
                    DailyPollenDay(
                        dateIso = d.dateIso,
                        dayLabel = if (idx == 0) "Today" else d.dayLabel,
                        grassLevel = gLvl,
                        treeLevel = tLvl,
                        weedLevel = wLvl
                    )
                }
            } else {
                listOf(DailyPollenDay("", "Today", gLvl, tLvl, wLvl))
            }
        }
    }

    // 3-tab Grass | Tree | Weed segmented pill selector matching the video
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        categories.forEach { (idx, label, icon) ->
            val selected = selectedCategory == idx
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = if (selected) PixelWarmPeach else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .clickable { selectedCategory = idx }
                    .testTag("pollen_tab_${label.lowercase(Locale.US)}")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color(0xFF28180C) else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color(0xFF28180C) else Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }

    // 5-day vertical pill-capsule forecast with outlined Today highlight
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        pollenDays.forEachIndexed { idx, day ->
            val level = day.levelFor(selectedCategory)
            val isToday = idx == 0
            val levelColor = pollenLevelColor(level)
            val fillFrac = when (level) {
                0 -> 0f
                1 -> 0.28f
                2 -> 0.52f
                3 -> 0.76f
                else -> 1f
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 3.dp)
                    .then(
                        if (isToday) {
                            Modifier
                                .clip(RoundedCornerShape(28.dp))
                                .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(28.dp))
                                .padding(vertical = 12.dp, horizontal = 4.dp)
                        } else {
                            Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$level/4",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = DailyPollenDay.ratingLabel(level),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(136.dp)
                        .clip(RoundedCornerShape(50))
                        .background(DetailCapsuleTrack),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (fillFrac > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fillFrac)
                                .clip(RoundedCornerShape(50))
                                .background(levelColor)
                        )
                    }
                }

                Text(
                    text = day.dayLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }

    val todayLevel = pollenDays.firstOrNull()?.levelFor(selectedCategory) ?: 0
    val catName = categories[selectedCategory].second.lowercase(Locale.US)
    val summaryText = when (todayLevel) {
        0 -> "No significant pollen forecasted today."
        1 -> "Low $catName pollen expected today — comfortable for most people."
        2 -> "Moderate $catName pollen levels today — sensitive individuals may notice mild symptoms."
        3 -> "High $catName pollen forecasted today — consider keeping windows closed during midday breezes."
        else -> "Very high $catName pollen levels today — take allergy precautions before extended outdoor time."
    }

    Text(
        text = summaryText,
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.9f),
        lineHeight = 23.sp
    )
}

@Composable
private fun AirQualityDetailContent(bundle: WeatherBundle) {
    AirQualityPollenUvCard(
        airQuality = bundle.airQuality,
        fallbackUvIndex = bundle.consensus.uvIndex
    )
}

@Composable
private fun VisibilityDetailContent(bundle: WeatherBundle, useImperial: Boolean) {
    val c = bundle.consensus
    val (vVal, vUnit) = WeatherFormatters.formatVisibility(c.visibilityKm, useImperial)
    Surface(shape = RoundedCornerShape(28.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Horizontal visibility", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
            Text("$vVal $vUnit", fontSize = 42.sp, fontWeight = FontWeight.Medium, color = Color.White)
        }
    }
    Text(
        text = when {
            c.visibilityKm >= 12.0 -> "Crystal clear atmospheric visibility across local observation corridors."
            c.visibilityKm >= 5.0 -> "Good general visibility with light haze or distant cloud mist."
            else -> "Reduced visibility due to fog, mist, smoke, or active precipitation — drive cautiously."
        },
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
}

@Composable
private fun PressureDetailContent(bundle: WeatherBundle) {
    val c = bundle.consensus
    val (inHg, _) = WeatherFormatters.formatPressure(c.pressureHpa, useImperial = true)
    Surface(shape = RoundedCornerShape(28.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Barometric pressure", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
            Text("$inHg inHg", fontSize = 40.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Text("${c.pressureHpa.roundToInt()} hPa", style = MaterialTheme.typography.titleSmall, color = PixelWarmPeach)
        }
    }
    Text(
        text = when {
            c.pressureHpa < 1005.0 -> "Low barometric pressure system — typically associated with storm fronts, clouds, and precipitation."
            c.pressureHpa > 1020.0 -> "High-pressure ridge — generally brings calmer winds, drier air, and clearer skies."
            else -> "Near standard sea-level pressure (1013 hPa / 29.92 inHg) indicating transitional or steady conditions."
        },
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
}

@Composable
private fun CloudGustsDetailContent(bundle: WeatherBundle, useMph: Boolean) {
    val c = bundle.consensus
    Surface(shape = RoundedCornerShape(28.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sky cloud cover", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
            Text("${c.cloudCoverPercent}%", fontSize = 42.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Text("Peak gusts ${WeatherFormatters.formatWind(c.windGustKmh, useMph)}", style = MaterialTheme.typography.titleSmall, color = PixelWarmPeach)
        }
    }
    Text(
        text = "Cloud opacity is currently ${c.cloudCoverPercent}% (${c.conditionTitle}). Sustained winds are ${WeatherFormatters.formatWind(c.windSpeedKmh, useMph)} with gusts reaching ${WeatherFormatters.formatWind(c.windGustKmh, useMph)}.",
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.88f),
        lineHeight = 23.sp
    )
}

private fun uvColorFor(uv: Double): Color = when {
    uv < 3.0 -> Color(0xFF4ADE80)
    uv < 6.0 -> Color(0xFFFACC15)
    uv < 8.0 -> Color(0xFFF97316)
    uv < 11.0 -> Color(0xFFEF4444)
    else -> Color(0xFFA855F7)
}

private fun pollenLevelColor(level: Int): Color = when (level) {
    1 -> Color(0xFF4ADE80)
    2 -> Color(0xFFFACC15)
    3 -> Color(0xFFF97316)
    4 -> Color(0xFFEF4444)
    else -> Color.Transparent
}

private fun formatDetailHourLabel(raw: String, isFirst: Boolean): String {
    if (isFirst || raw.equals("Now", ignoreCase = true)) return "Now"
    val clean = raw.trim().uppercase(Locale.US)
    return when {
        clean.endsWith("AM") || clean.endsWith("PM") -> clean
        clean.endsWith("A") -> "${clean.dropLast(1)} AM"
        clean.endsWith("P") -> "${clean.dropLast(1)} PM"
        else -> clean
    }
}

private fun isDaylightHourLabel(raw: String, defaultIsDay: Boolean): Boolean {
    if (raw.equals("Now", ignoreCase = true)) return defaultIsDay
    val upper = raw.uppercase(Locale.US)
    val num = upper.filter { it.isDigit() }.toIntOrNull() ?: return defaultIsDay
    val hour24 = when {
        upper.contains("A") -> if (num == 12) 0 else num
        upper.contains("P") -> if (num == 12) 12 else num + 12
        else -> num
    }
    return hour24 in 6..18
}
