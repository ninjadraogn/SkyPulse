package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.weather.AirQualityMetrics
import com.example.data.weather.DaylightTelemetry
import com.example.data.weather.HourlyForecastItem
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.TelemetryMonoFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun InteractiveHourlyChartCard(
    hourly: List<HourlyForecastItem>,
    useFahrenheit: Boolean,
    useMph: Boolean,
    modelProjections: List<com.example.data.weather.ModelHourlyProjection> = emptyList(),
    showModelSpread: Boolean = true,
    activeSourceLabel: String = "Consensus"
) {
    if (hourly.size < 2) return

    var selectedIdx by remember(hourly) { mutableIntStateOf(0) }
    val selected = hourly.getOrElse(selectedIdx) { hourly.first() }
    val activeSpreadModels = remember(modelProjections, showModelSpread) {
        if (showModelSpread) modelProjections.filter { it.hourlyTempsC.size >= 2 } else emptyList()
    }

    val minTemp = remember(hourly, activeSpreadModels) {
        val baseMin = hourly.minOf { it.temperatureC }
        val modelMin = activeSpreadModels.flatMap { it.hourlyTempsC.take(hourly.size) }.minOrNull() ?: baseMin
        minOf(baseMin, modelMin)
    }
    val maxTemp = remember(hourly, activeSpreadModels) {
        val baseMax = hourly.maxOf { it.temperatureC }
        val modelMax = activeSpreadModels.flatMap { it.hourlyTempsC.take(hourly.size) }.maxOrNull() ?: baseMax
        maxOf(baseMax, modelMax)
    }
    val tempSpan = (maxTemp - minTemp).coerceAtLeast(2.0)

    val selectedSpreadRange = remember(selectedIdx, activeSpreadModels) {
        val vals = activeSpreadModels.mapNotNull { it.hourlyTempsC.getOrNull(selectedIdx) }
        if (vals.size >= 2) vals.min() to vals.max() else null
    }

    val primary = com.example.ui.theme.PixelWarmPeach
    val secondary = com.example.ui.theme.PixelWarmSand
    val rainBlue = com.example.ui.theme.PixelRainBlue
    val outline = Color.White.copy(alpha = 0.25f)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = com.example.ui.theme.PixelCardElevated,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("interactive_hourly_chart_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (activeSpreadModels.size >= 2) "24h Possible Futures" else "24-Hour Temp & Rain",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
                Text(
                    text = if (activeSpreadModels.size >= 2) "$activeSourceLabel + ${activeSpreadModels.size} models" else "Drag to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            // Live Scrub Readout Bar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = com.example.ui.theme.PixelCardBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selected.hourLabel} • ${WeatherFormatters.wmoConditionTitle(selected.weatherCode)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = primary
                        )
                        Text(
                            text = "Wind ${WeatherFormatters.formatWind(selected.windSpeedKmh, useMph)} • Rain ${String.format(Locale.US, "%.1f", selected.precipitationMm)} mm",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        if (selectedSpreadRange != null) {
                            Text(
                                text = "Possible futures: ${WeatherFormatters.formatTemp(selectedSpreadRange.first, useFahrenheit)}–${WeatherFormatters.formatTemp(selectedSpreadRange.second, useFahrenheit)} (${activeSpreadModels.joinToString("/") { it.displayName }})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.56f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = WeatherFormatters.formatTempWithUnit(selected.temperatureC, useFahrenheit),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${selected.precipProbability}% rain",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = TelemetryMonoFamily,
                            color = rainBlue
                        )
                    }
                }
            }

            // Dual-Axis Interactive Chart Canvas with Possible Futures Ensemble Spread
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(158.dp)
                    .pointerInput(hourly) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            selectedIdx = (frac * (hourly.size - 1)).roundToInt().coerceIn(0, hourly.lastIndex)
                        }
                    }
                    .pointerInput(hourly) {
                        detectHorizontalDragGestures { change, _ ->
                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            selectedIdx = (frac * (hourly.size - 1)).roundToInt().coerceIn(0, hourly.lastIndex)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val padX = 12f
                    val topPad = 18f
                    val bottomPad = 14f
                    val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                    val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val stepX = usableW / (hourly.size - 1).coerceAtLeast(1)

                    fun tempToY(tempC: Double): Float {
                        val normY = ((tempC - minTemp) / tempSpan).toFloat().coerceIn(0f, 1f)
                        return topPad + (1f - normY) * (usableH * 0.80f)
                    }

                    // Subtle horizontal guide lines
                    listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                        val y = topPad + usableH * frac
                        drawLine(
                            color = outline.copy(alpha = 0.20f),
                            start = Offset(padX, y),
                            end = Offset(size.width - padX, y),
                            strokeWidth = 1f
                        )
                    }

                    // Precipitation probability bars along bottom 42%
                    val barMaxH = usableH * 0.42f
                    val barW = (stepX * 0.52f).coerceIn(4f, 16f)
                    hourly.forEachIndexed { idx, item ->
                        if (item.precipProbability > 0) {
                            val x = padX + idx * stepX
                            val barH = (item.precipProbability / 100f) * barMaxH
                            drawRoundRect(
                                color = if (idx == selectedIdx) rainBlue.copy(alpha = 0.82f) else rainBlue.copy(alpha = 0.26f),
                                topLeft = Offset(x - barW / 2f, size.height - bottomPad - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                    }

                    // Uncertainty / Possible Futures Shaded Band + Alternate Model Spread Curves
                    if (activeSpreadModels.size >= 2) {
                        val bandCount = hourly.size
                        val upperPts = mutableListOf<Offset>()
                        val lowerPts = mutableListOf<Offset>()
                        for (i in 0 until bandCount) {
                            val vals = activeSpreadModels.mapNotNull { it.hourlyTempsC.getOrNull(i) }
                            if (vals.isNotEmpty()) {
                                val x = padX + i * stepX
                                upperPts.add(Offset(x, tempToY(vals.max())))
                                lowerPts.add(Offset(x, tempToY(vals.min())))
                            }
                        }
                        if (upperPts.size >= 2 && lowerPts.size == upperPts.size) {
                            val bandPath = Path().apply {
                                moveTo(upperPts.first().x, upperPts.first().y)
                                for (i in 1 until upperPts.size) {
                                    lineTo(upperPts[i].x, upperPts[i].y)
                                }
                                for (i in lowerPts.lastIndex downTo 0) {
                                    lineTo(lowerPts[i].x, lowerPts[i].y)
                                }
                                close()
                            }
                            drawPath(path = bandPath, color = Color.White.copy(alpha = 0.08f))
                        }

                        // Individual lighter gray alternate model curves
                        activeSpreadModels.forEach { proj ->
                            val count = minOf(hourly.size, proj.hourlyTempsC.size)
                            if (count >= 2) {
                                val mPts = (0 until count).map { idx ->
                                    Offset(padX + idx * stepX, tempToY(proj.hourlyTempsC[idx]))
                                }
                                val mPath = Path().apply {
                                    moveTo(mPts.first().x, mPts.first().y)
                                    for (i in 1 until mPts.size) {
                                        val prev = mPts[i - 1]
                                        val cur = mPts[i]
                                        val midX = (prev.x + cur.x) / 2f
                                        cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                                    }
                                }
                                drawPath(
                                    path = mPath,
                                    color = Color(0xFFB8C0CC).copy(alpha = 0.36f),
                                    style = Stroke(
                                        width = 2.1f,
                                        cap = StrokeCap.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                                    )
                                )
                            }
                        }
                    }

                    // Primary Consensus Temperature Spline + Area Fill
                    val points = hourly.mapIndexed { idx, item ->
                        Offset(padX + idx * stepX, tempToY(item.temperatureC))
                    }

                    val curvePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1]
                            val cur = points[i]
                            val midX = (prev.x + cur.x) / 2f
                            cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(points.last().x, size.height - bottomPad)
                        lineTo(points.first().x, size.height - bottomPad)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.24f),
                                secondary.copy(alpha = 0.04f),
                                Color.Transparent
                            ),
                            startY = topPad,
                            endY = size.height - bottomPad
                        )
                    )

                    drawPath(
                        path = curvePath,
                        brush = Brush.horizontalGradient(listOf(primary, secondary)),
                        style = Stroke(width = 4.6f, cap = StrokeCap.Round)
                    )

                    // Active Scrub Line & Node
                    val activePt = points[selectedIdx.coerceIn(0, points.lastIndex)]
                    drawLine(
                        color = Color.White.copy(alpha = 0.5f),
                        start = Offset(activePt.x, topPad * 0.5f),
                        end = Offset(activePt.x, size.height - bottomPad),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                    )
                    drawCircle(color = primary.copy(alpha = 0.30f), radius = 14f, center = activePt)
                    drawCircle(color = Color.White, radius = 6.5f, center = activePt)
                    drawCircle(color = primary, radius = 4.2f, center = activePt)
                }
            }

            // Legend + Time axis landmarks
            if (activeSpreadModels.size >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(width = 14.dp, height = 3.dp)
                                .clip(CircleShape)
                                .background(primary)
                        )
                        Text(activeSourceLabel, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(width = 14.dp, height = 2.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFB8C0CC).copy(alpha = 0.55f))
                        )
                        Text("Model spread", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.62f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(width = 8.dp, height = 8.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(rainBlue.copy(alpha = 0.65f))
                        )
                        Text("Rain %", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.62f))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val landmarks = listOf(0, hourly.size / 3, (hourly.size * 2) / 3, hourly.lastIndex).distinct()
                landmarks.forEach { idx ->
                    Text(
                        text = hourly[idx].hourLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = TelemetryMonoFamily,
                        color = if (idx == selectedIdx) primary else Color.White.copy(alpha = 0.62f)
                    )
                }
            }
        }
    }
}

@Composable
fun AirQualityPollenUvCard(
    airQuality: AirQualityMetrics?,
    fallbackUvIndex: Double
) {
    val uv = airQuality?.uvIndex ?: fallbackUvIndex
    val aqi = airQuality?.usAqi
    val aqiAccent = when {
        aqi == null -> MaterialTheme.colorScheme.primary
        aqi <= 50 -> Color(0xFF34D399)
        aqi <= 100 -> Color(0xFFFBBF24)
        aqi <= 150 -> Color(0xFFF97316)
        else -> Color(0xFFEF4444)
    }
    val uvLabel = when {
        uv < 3.0 -> "Low"
        uv < 6.0 -> "Moderate"
        uv < 8.0 -> "High"
        uv < 11.0 -> "Very High"
        else -> "Extreme"
    }
    val uvColor = when {
        uv < 3.0 -> Color(0xFF34D399)
        uv < 6.0 -> Color(0xFFFBBF24)
        uv < 8.0 -> Color(0xFFF97316)
        else -> Color(0xFFEF4444)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("aqi_pollen_uv_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Eco,
                        contentDescription = null,
                        tint = aqiAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Air Quality, UV & Pollen",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (aqi != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = aqiAccent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, aqiAccent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "AQI $aqi • ${airQuality.categoryLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = aqiAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (airQuality != null) {
                // US AQI Spectrum Bar with active indicator
                val aqiFrac = (airQuality.usAqi / 300f).coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                ) {
                    val trackY = size.height / 2f
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFF34D399),
                                Color(0xFFFBBF24),
                                Color(0xFFF97316),
                                Color(0xFFEF4444),
                                Color(0xFFA855F7)
                            )
                        ),
                        start = Offset(6f, trackY),
                        end = Offset(size.width - 6f, trackY),
                        strokeWidth = 10f,
                        cap = StrokeCap.Round
                    )
                    val markerX = 6f + (size.width - 12f) * aqiFrac
                    drawCircle(color = Color.White, radius = 7f, center = Offset(markerX, trackY))
                    drawCircle(color = aqiAccent, radius = 4.5f, center = Offset(markerX, trackY))
                }

                // Particulate & Gas Breakdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AqiMetricTile("PM2.5", airQuality.pm25?.let { String.format(Locale.US, "%.1f", it) } ?: "--", "µg/m³", Modifier.weight(1f))
                    AqiMetricTile("PM10", airQuality.pm10?.let { String.format(Locale.US, "%.1f", it) } ?: "--", "µg/m³", Modifier.weight(1f))
                    AqiMetricTile("OZONE", airQuality.ozone?.let { "${it.roundToInt()}" } ?: "--", "µg/m³", Modifier.weight(1f))
                    AqiMetricTile("NO₂", airQuality.nitrogenDioxide?.let { "${it.roundToInt()}" } ?: "--", "µg/m³", Modifier.weight(1f))
                }
            } else {
                Text(
                    text = "Air quality sensor feed unavailable for this coordinate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // UV Index & Pollen Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.WbSunny, contentDescription = null, tint = uvColor, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("UV INDEX", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = "${String.format(Locale.US, "%.1f", uv)} • $uvLabel",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = uvColor
                        )
                        Text(
                            text = when {
                                uv < 3.0 -> "Minimal sun risk"
                                uv < 6.0 -> "SPF 30+ midday"
                                else -> "Seek shade & SPF 50"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Air, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("POLLEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (airQuality != null && airQuality.hasPollenData) {
                            val summary = buildList {
                                airQuality.treePollen?.let { add("Tree ${it.roundToInt()}") }
                                airQuality.grassPollen?.let { add("Grass ${it.roundToInt()}") }
                                airQuality.weedPollen?.let { add("Weed ${it.roundToInt()}") }
                            }.joinToString(" • ")
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = TelemetryMonoFamily,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "grains/m³ live",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Regional N/A",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Not reported in zone",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AqiMetricTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = TelemetryMonoFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DaylightSolarArcCard(
    daylight: DaylightTelemetry
) {
    val amber = MaterialTheme.colorScheme.secondary
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daylight_solar_arc_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (daylight.isDaytime) Icons.Filled.WbTwilight else Icons.Filled.NightsStay,
                        contentDescription = null,
                        tint = if (daylight.isDaytime) amber else primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Solar Path & Daylight",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "${daylight.daylightDurationLabel} daylight",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = TelemetryMonoFamily,
                        color = amber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Celestial Semicircle Solar Progress Arc
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
            ) {
                val horizonY = size.height - 16f
                val arcRadius = (size.width * 0.38f).coerceAtMost(size.height - 26f)
                val centerX = size.width / 2f
                val topLeft = Offset(centerX - arcRadius, horizonY - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

                // Horizon baseline
                drawLine(
                    color = outline.copy(alpha = 0.45f),
                    start = Offset(16f, horizonY),
                    end = Offset(size.width - 16f, horizonY),
                    strokeWidth = 2f
                )

                // Full solar path track (dashed)
                drawArc(
                    color = outline.copy(alpha = 0.45f),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(
                        width = 4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                )

                // Elapsed sunlit arc
                val prog = daylight.progressFraction.coerceIn(0f, 1f)
                if (prog > 0.01f) {
                    drawArc(
                        brush = Brush.horizontalGradient(listOf(amber.copy(alpha = 0.7f), amber, Color(0xFFF97316))),
                        startAngle = 180f,
                        sweepAngle = 180f * prog,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 5.5f, cap = StrokeCap.Round)
                    )
                }

                // Sun / Twilight Orb
                val angleRad = PI * (1.0 - prog.toDouble())
                val orbX = centerX + (cos(angleRad) * arcRadius).toFloat()
                val orbY = horizonY - (sin(angleRad) * arcRadius).toFloat()
                val orbColor = if (daylight.isDaytime) amber else primary
                drawCircle(color = orbColor.copy(alpha = 0.25f), radius = 16f, center = Offset(orbX, orbY))
                drawCircle(color = Color.White, radius = 7.5f, center = Offset(orbX, orbY))
                drawCircle(color = orbColor, radius = 5.5f, center = Offset(orbX, orbY))

                // Sunrise & Sunset Horizon Nodes
                drawCircle(color = amber, radius = 4.5f, center = Offset(centerX - arcRadius, horizonY))
                drawCircle(color = Color(0xFFF97316), radius = 4.5f, center = Offset(centerX + arcRadius, horizonY))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("SUNRISE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = daylight.sunriseLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = TelemetryMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (daylight.isDaytime) "${(daylight.progressFraction * 100).roundToInt()}% elapsed" else "Below horizon",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text("SUNSET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = daylight.sunsetLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = TelemetryMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun StationWeightsTuningPanel(
    weights: StationWeightConfig,
    onUpdateWeights: (StationWeightConfig) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = com.example.ui.theme.PixelCardElevated,
        border = BorderStroke(1.dp, com.example.ui.theme.PixelWarmPeach.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("station_weights_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Consensus Station Weights",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!weights.isDefault) {
                    TextButton(
                        onClick = { onUpdateWeights(StationWeightConfig()) },
                        modifier = Modifier.testTag("reset_station_weights_button")
                    ) {
                        Text("Reset")
                    }
                }
            }

            // Quick Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = weights.isDefault,
                    onClick = { onUpdateWeights(StationWeightConfig()) },
                    label = { Text("Balanced", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("weight_preset_balanced")
                )
                FilterChip(
                    selected = weights.metarWeight >= 2.4 && weights.ecmwfWeight <= 0.9,
                    onClick = {
                        onUpdateWeights(
                            StationWeightConfig(
                                metarWeight = 2.6,
                                ecmwfWeight = 0.8,
                                gfsWeight = 0.8,
                                iconWeight = 0.8,
                                communityWeight = 1.4
                            )
                        )
                    },
                    label = { Text("Ground First", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("weight_preset_ground")
                )
                FilterChip(
                    selected = weights.ecmwfWeight >= 1.4 && weights.metarWeight <= 1.1,
                    onClick = {
                        onUpdateWeights(
                            StationWeightConfig(
                                metarWeight = 1.0,
                                ecmwfWeight = 1.6,
                                gfsWeight = 1.2,
                                iconWeight = 1.2,
                                communityWeight = 0.5
                            )
                        )
                    },
                    label = { Text("Models", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("weight_preset_models")
                )
            }

            WeightSliderRow(
                label = "Ground METAR",
                value = weights.metarWeight.toFloat(),
                onChange = { onUpdateWeights(weights.copy(metarWeight = it.toDouble())) }
            )
            WeightSliderRow(
                label = "Community PWS",
                value = weights.communityWeight.toFloat(),
                onChange = { onUpdateWeights(weights.copy(communityWeight = it.toDouble())) },
                testTag = "weight_slider_community"
            )
            WeightSliderRow(
                label = "ECMWF IFS",
                value = weights.ecmwfWeight.toFloat(),
                onChange = { onUpdateWeights(weights.copy(ecmwfWeight = it.toDouble())) }
            )
            WeightSliderRow(
                label = "NOAA GFS",
                value = weights.gfsWeight.toFloat(),
                onChange = { onUpdateWeights(weights.copy(gfsWeight = it.toDouble())) }
            )
            WeightSliderRow(
                label = "DWD ICON",
                value = weights.iconWeight.toFloat(),
                onChange = { onUpdateWeights(weights.copy(iconWeight = it.toDouble())) }
            )
        }
    }
}

@Composable
private fun WeightSliderRow(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..3f,
            modifier = Modifier
                .weight(1f)
                .let { base -> if (testTag != null) base.testTag(testTag) else base }
        )
        Text(
            text = String.format(Locale.US, "%.1fx", value),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = TelemetryMonoFamily,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(40.dp)
        )
    }
}
