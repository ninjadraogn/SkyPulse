package com.example.ui.forecast

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.weather.AirQualityMetrics
import com.example.data.weather.BentoTileId
import com.example.data.weather.DailyPollenDay
import com.example.data.weather.DaylightTelemetry
import com.example.data.weather.MoonAstronomyCalculator
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeDeep
import com.example.ui.theme.PixelWarmTaupeFill
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Signature Material 3 Expressive 2-column Bento telemetry grid inspired by Google/Pixel Weather:
 * Wind Circle + Sunrise/Sunset Wave, UV Scalloped Cookie + Air Quality Spectrum,
 * Visibility Scalloped Disc + Humidity Liquid Wave, Pressure Circular Gauge + Pollen Pill.
 */
@Composable
fun PixelWeatherBentoGrid(
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    useMph: Boolean,
    visibleTiles: List<BentoTileId> = BentoTileId.entries.toList(),
    onMetricClick: (BentoMetricDetailType) -> Unit = {}
) {
    val c = bundle.consensus
    val useImperial = useMph || useFahrenheit
    val gridTiles = visibleTiles.filter { it != BentoTileId.POLLEN }
    val showPollen = BentoTileId.POLLEN in visibleTiles

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        gridTiles.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                pair.forEach { tileId ->
                    val tileMod = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                    when (tileId) {
                        BentoTileId.WIND -> PixelWindCircleTile(
                            windSpeedKmh = c.windSpeedKmh,
                            windDirectionDeg = c.windDirectionDeg,
                            useMph = useMph,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.WIND) }
                        )
                        BentoTileId.SUNRISE_SUNSET -> PixelSunriseSunsetTile(
                            daylight = bundle.daylight,
                            nowMillis = bundle.fetchedAtMillis,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.SUNRISE_SUNSET) }
                        )
                        BentoTileId.UV -> PixelUvCookieTile(
                            uvIndex = bundle.airQuality?.uvIndex ?: c.uvIndex,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.UV) }
                        )
                        BentoTileId.AIR_QUALITY -> PixelAirQualityTile(
                            airQuality = bundle.airQuality,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.AIR_QUALITY) }
                        )
                        BentoTileId.VISIBILITY -> PixelVisibilityCircleTile(
                            visibilityKm = c.visibilityKm,
                            useImperial = useImperial,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.VISIBILITY) }
                        )
                        BentoTileId.HUMIDITY -> PixelHumidityWaveTile(
                            humidityPercent = c.humidityPercent,
                            dewPointC = c.dewPointC,
                            useFahrenheit = useFahrenheit,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.HUMIDITY) }
                        )
                        BentoTileId.PRESSURE -> PixelPressureGaugeTile(
                            pressureHpa = c.pressureHpa,
                            useImperial = useImperial,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.PRESSURE) }
                        )
                        BentoTileId.CLOUD_GUSTS -> PixelCloudAndGustsTile(
                            cloudCoverPercent = c.cloudCoverPercent,
                            windGustKmh = c.windGustKmh,
                            useMph = useMph,
                            modifier = tileMod.clickable { onMetricClick(BentoMetricDetailType.CLOUD_GUSTS) }
                        )
                        BentoTileId.POLLEN -> Unit
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        if (showPollen) {
            PixelPollenPillCard(
                airQuality = bundle.airQuality,
                onClick = { onMetricClick(BentoMetricDetailType.POLLEN) }
            )
        }
    }
}

@Composable
fun PixelWindCircleTile(
    windSpeedKmh: Double,
    windDirectionDeg: Int,
    useMph: Boolean,
    modifier: Modifier = Modifier
) {
    val speedVal = if (useMph) (windSpeedKmh * 0.621371).roundToInt() else windSpeedKmh.roundToInt()
    val unit = if (useMph) "mph" else "km/h"
    val cardinal = WeatherFormatters.windCardinal(windDirectionDeg)

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(PixelCardBlack)
            .testTag("pixel_wind_tile"),
        contentAlignment = Alignment.Center
    ) {
        // Rotated rounded directional triangle blob inside black circle
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.42f

            rotate(degrees = (windDirectionDeg % 360).toFloat(), pivot = Offset(cx, cy)) {
                val tipY = cy - r * 0.96f
                val baseY = cy + r * 0.72f
                val halfBase = r * 0.84f

                val blob = Path().apply {
                    moveTo(cx, tipY)
                    cubicTo(
                        cx + halfBase * 0.42f, tipY + r * 0.05f,
                        cx + halfBase * 1.08f, baseY - r * 0.32f,
                        cx + halfBase * 0.86f, baseY
                    )
                    cubicTo(
                        cx + halfBase * 0.62f, baseY + r * 0.28f,
                        cx + halfBase * 0.18f, baseY + r * 0.02f,
                        cx, baseY + r * 0.02f
                    )
                    cubicTo(
                        cx - halfBase * 0.18f, baseY + r * 0.02f,
                        cx - halfBase * 0.62f, baseY + r * 0.28f,
                        cx - halfBase * 0.86f, baseY
                    )
                    cubicTo(
                        cx - halfBase * 1.08f, baseY - r * 0.32f,
                        cx - halfBase * 0.42f, tipY + r * 0.05f,
                        cx, tipY
                    )
                    close()
                }
                drawPath(path = blob, color = PixelWarmTaupeFill)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Air,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Wind",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = 36.sp, fontWeight = FontWeight.SemiBold)) {
                        append(speedVal.toString())
                    }
                    withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium)) {
                        append(" $unit")
                    }
                },
                color = Color.White
            )
            Text(
                text = "From $cardinal",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
    }
}

@Composable
fun PixelSunriseSunsetTile(
    daylight: DaylightTelemetry?,
    nowMillis: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier
) {
    val sunriseLabel = daylight?.sunriseLabel ?: "--:--"
    val sunsetLabel = daylight?.sunsetLabel ?: "--:--"
    val progress = daylight?.progressFraction ?: 0.5f
    val moon = androidx.compose.runtime.remember(nowMillis / 600_000L) {
        MoonAstronomyCalculator.compute(nowMillis)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(PixelCardBlack)
            .testTag("pixel_sunrise_sunset_tile")
    ) {
        // Wavy solar hill silhouette rising above a crisp horizon line
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.52f

            // Subtle lower ground fill
            drawRect(
                color = PixelWarmTaupeDeep.copy(alpha = 0.38f),
                topLeft = Offset(0f, horizonY),
                size = Size(w, h - horizonY)
            )

            // Smooth cosine solar hill wave across center
            val hillPath = Path().apply {
                moveTo(0f, horizonY + h * 0.14f)
                val steps = 40
                for (i in 0..steps) {
                    val x = (i.toFloat() / steps) * w
                    val norm = (i.toFloat() / steps) * 2f * PI.toFloat()
                    val waveY = horizonY - (cos(norm - PI.toFloat() * 1.05f) * h * 0.16f)
                    lineTo(x, waveY)
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(path = hillPath, color = PixelWarmTaupeFill.copy(alpha = 0.85f))

            // Dim below-horizon tint to emphasize above-horizon solar dome
            drawRect(
                color = Color.Black.copy(alpha = 0.45f),
                topLeft = Offset(0f, horizonY),
                size = Size(w, h - horizonY)
            )

            // Crisp horizon divider line
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(0f, horizonY),
                end = Offset(w, horizonY),
                strokeWidth = 2f
            )

            // Glowing sun dot along the solar hill when daytime
            if (daylight?.isDaytime == true) {
                val sunX = w * (0.22f + progress.coerceIn(0f, 1f) * 0.56f)
                val sunNorm = (sunX / w) * 2f * PI.toFloat()
                val sunY = horizonY - (cos(sunNorm - PI.toFloat() * 1.05f) * h * 0.16f)
                drawCircle(color = PixelWarmPeach.copy(alpha = 0.3f), radius = 14f, center = Offset(sunX, sunY))
                drawCircle(color = PixelWarmPeach, radius = 6f, center = Offset(sunX, sunY))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WbTwilight,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Sun & moon",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WbSunny,
                        contentDescription = "Sunrise",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = sunriseLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WbTwilight,
                        contentDescription = "Sunset",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = sunsetLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NightsStay,
                        contentDescription = "Moon illumination",
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${moon.illuminationPercent}% lit",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = PixelWarmPeach,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun PixelUvCookieTile(
    uvIndex: Double,
    modifier: Modifier = Modifier
) {
    val uvInt = uvIndex.roundToInt().coerceAtLeast(0)
    val uvCategory = when {
        uvIndex < 3.0 -> "Low"
        uvIndex < 6.0 -> "Moderate"
        uvIndex < 8.0 -> "High"
        uvIndex < 11.0 -> "Very high"
        else -> "Extreme"
    }
    val activeDotIdx = when {
        uvIndex < 2.5 -> 0
        uvIndex < 4.5 -> 1
        uvIndex < 6.5 -> 2
        uvIndex < 8.5 -> 3
        uvIndex < 10.5 -> 4
        else -> 5
    }
    val dotPalette = listOf(
        Color(0xFF4ADE80),
        Color(0xFFEAB308),
        Color(0xFFF97316),
        Color(0xFFEF4444),
        Color(0xFFEC4899),
        Color(0xFFA855F7)
    )

    Box(
        modifier = modifier
            .clip(scallopedCookieShape(lobes = 12, depthFraction = 0.068f))
            .background(PixelCardBlack)
            .testTag("pixel_uv_cookie_tile"),
        contentAlignment = Alignment.Center
    ) {
        // Curved arc of 6 colored UV index dots along bottom edge
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val arcR = size.minDimension * 0.365f
            val startAngleDeg = 148.0
            val endAngleDeg = 32.0

            dotPalette.forEachIndexed { idx, color ->
                val frac = idx / 5.0
                val deg = startAngleDeg + (endAngleDeg - startAngleDeg) * frac
                val rad = Math.toRadians(deg)
                val x = cx + (arcR * cos(rad)).toFloat()
                val y = cy + (arcR * sin(rad)).toFloat()
                val isActive = idx == activeDotIdx
                drawCircle(
                    color = if (isActive) color else color.copy(alpha = 0.26f),
                    radius = if (isActive) size.minDimension * 0.044f else size.minDimension * 0.032f,
                    center = Offset(x, y)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(bottom = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WbSunny,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "UV index",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
            Text(
                text = uvInt.toString(),
                fontSize = 44.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                lineHeight = 48.sp
            )
            Text(
                text = uvCategory,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
fun PixelAirQualityTile(
    airQuality: AirQualityMetrics?,
    modifier: Modifier = Modifier
) {
    val aqi = airQuality?.usAqi
    val statusText = when {
        aqi == null -> "Unavailable"
        aqi <= 50 -> "Good air quality"
        aqi <= 100 -> "Moderate air"
        aqi <= 150 -> "Sensitive groups"
        aqi <= 200 -> "Unhealthy air"
        else -> "Very unhealthy"
    }
    val markerFrac = ((aqi ?: 25).toFloat() / 300f).coerceIn(0.04f, 0.96f)
    val markerColor = when {
        aqi == null || aqi <= 50 -> Color(0xFF4ADE80)
        aqi <= 100 -> Color(0xFFFACC15)
        aqi <= 150 -> Color(0xFFF97316)
        aqi <= 200 -> Color(0xFFEF4444)
        else -> Color(0xFFA855F7)
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = modifier.testTag("pixel_aqi_tile")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Waves,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Air quality",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }

            Text(
                text = aqi?.toString() ?: "--",
                fontSize = 40.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                lineHeight = 44.sp
            )

            // 6-segment EPA AQI bar + glowing dot indicator
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
            ) {
                val barH = 6.dp.toPx()
                val cy = size.height / 2f
                val segments = listOf(
                    Color(0xFF4ADE80),
                    Color(0xFFFACC15),
                    Color(0xFFF97316),
                    Color(0xFFEF4444),
                    Color(0xFFA855F7),
                    Color(0xFF881337)
                )
                val segW = size.width / segments.size
                segments.forEachIndexed { idx, col ->
                    drawRoundRect(
                        color = col,
                        topLeft = Offset(idx * segW + 1f, cy - barH / 2f),
                        size = Size((segW - 2f).coerceAtLeast(2f), barH),
                        cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                    )
                }
                val markerX = size.width * markerFrac
                drawCircle(color = PixelCardBlack, radius = 8.dp.toPx(), center = Offset(markerX, cy))
                drawCircle(color = markerColor, radius = 5.5.dp.toPx(), center = Offset(markerX, cy))
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PixelVisibilityCircleTile(
    visibilityKm: Double,
    useImperial: Boolean,
    modifier: Modifier = Modifier
) {
    val (valLabel, unitLabel) = WeatherFormatters.formatVisibility(visibilityKm, useImperial)

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(PixelCardBlack)
            .testTag("pixel_visibility_tile"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = buildScallopedPath(
                cx = size.width / 2f,
                cy = size.height / 2f,
                outerRadius = size.minDimension * 0.43f,
                lobes = 16,
                depthFraction = 0.045f
            )
            drawPath(path = path, color = PixelWarmTaupeFill)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Visibility,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Visibility",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = 38.sp, fontWeight = FontWeight.Medium)) {
                        append(valLabel)
                    }
                    withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Normal)) {
                        append(" $unitLabel")
                    }
                },
                color = Color.White
            )
        }
    }
}

@Composable
fun PixelHumidityWaveTile(
    humidityPercent: Int,
    dewPointC: Double,
    useFahrenheit: Boolean,
    modifier: Modifier = Modifier
) {
    val fillFraction = (humidityPercent / 100f).coerceIn(0.18f, 0.86f)
    val dewLabel = WeatherFormatters.formatTemp(dewPointC, useFahrenheit)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(PixelCardBlack)
            .testTag("pixel_humidity_tile")
    ) {
        // Gentle sine-wave liquid fill up to humidity %
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseY = h * (1f - fillFraction * 0.82f)
            val amp = h * 0.028f

            val wavePath = Path().apply {
                moveTo(0f, baseY)
                val steps = 36
                for (i in 0..steps) {
                    val x = (i.toFloat() / steps) * w
                    val y = baseY + sin((i.toFloat() / steps) * 4.5 * PI).toFloat() * amp
                    lineTo(x, y)
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(path = wavePath, color = PixelWarmTaupeFill)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(
                    imageVector = Icons.Filled.WaterDrop,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Humidity",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }

            Text(
                text = "$humidityPercent%",
                fontSize = 40.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                lineHeight = 44.sp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PixelWarmPeach
                ) {
                    Box(
                        modifier = Modifier.size(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dewLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2B1A0D)
                        )
                    }
                }
                Text(
                    text = "Dew point",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun PixelPressureGaugeTile(
    pressureHpa: Double,
    useImperial: Boolean,
    modifier: Modifier = Modifier
) {
    val (valLabel, unitLabel) = WeatherFormatters.formatPressure(pressureHpa, useImperial)
    val gaugeFrac = ((pressureHpa - 975.0) / 70.0).toFloat().coerceIn(0.08f, 0.96f)

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(PixelCardBlack)
            .testTag("pixel_pressure_tile"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 9.dp.toPx()
            val inset = 12.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // 270-degree background gauge track
            drawArc(
                color = PixelWarmTaupeFill.copy(alpha = 0.55f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            // Active warm sand barometric gauge arc
            drawArc(
                color = PixelWarmSand,
                startAngle = 135f,
                sweepAngle = 270f * gaugeFrac,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Compress,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Pressure",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
            Text(
                text = valLabel,
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
fun PixelCloudAndGustsTile(
    cloudCoverPercent: Int,
    windGustKmh: Double,
    useMph: Boolean,
    modifier: Modifier = Modifier
) {
    val gaugeFrac = (cloudCoverPercent / 100f).coerceIn(0.05f, 1f)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(PixelCardBlack)
            .testTag("pixel_cloud_gusts_tile"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 9.dp.toPx()
            val inset = 12.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = PixelWarmTaupeFill.copy(alpha = 0.48f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            drawArc(
                color = PixelWarmPeach,
                startAngle = 135f,
                sweepAngle = 270f * gaugeFrac,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "Cloud cover",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White
            )
            Text(
                text = "$cloudCoverPercent%",
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
            Text(
                text = "Gusts ${WeatherFormatters.formatWind(windGustKmh, useMph)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1
            )
        }
    }
}

@Composable
fun PixelPollenPillCard(
    airQuality: AirQualityMetrics?,
    onClick: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(100.dp))
            .clickable(onClick = onClick)
            .testTag("pixel_pollen_pill_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Eco,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Pollen",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PollenRingItem(
                    label = "Grass",
                    value = airQuality?.grassPollen,
                    icon = Icons.Filled.Grass
                )
                PollenRingItem(
                    label = "Tree",
                    value = airQuality?.treePollen,
                    icon = Icons.Filled.Park
                )
                PollenRingItem(
                    label = "Weed",
                    value = airQuality?.weedPollen,
                    icon = Icons.Filled.Spa
                )
            }
        }
    }
}

@Composable
private fun PollenRingItem(
    label: String,
    value: Double?,
    icon: ImageVector
) {
    val level = DailyPollenDay.grainsToLevel(value)
    val progress = (level / 4f).coerceIn(0f, 1f)
    val levelText = if (value == null) "0/4 None" else "$level/4 ${DailyPollenDay.ratingLabel(level)}"
    val ringColor = when (level) {
        0 -> PixelWarmTaupeFill
        1 -> Color(0xFF4ADE80)
        2 -> Color(0xFFFACC15)
        3 -> Color(0xFFF97316)
        else -> Color(0xFFEF4444)
    }

    Box(
        modifier = Modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 7.dp.toPx()
            val inset = 5.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = PixelWarmTaupeFill.copy(alpha = 0.72f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            if (progress > 0.02f) {
                drawArc(
                    color = ringColor,
                    startAngle = 135f,
                    sweepAngle = 270f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = levelText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1
            )
        }
    }
}
