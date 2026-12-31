package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.TelemetryMonoFamily
import kotlin.math.roundToInt

enum class TrendMetric(val label: String, val accentColor: Color) {
    TEMP("Temp", PixelWarmPeach),
    RAIN("Rain %", Color(0xFF60A5FA)),
    WIND("Wind", Color(0xFF34D399)),
    UV("UV", Color(0xFFFBBF24))
}

/**
 * Interactive 24-hour multi-metric Canvas trend chart card with metric chips
 * and tap/drag inspection readout.
 */
@Composable
fun InteractiveTrendChartCard(
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    useMph: Boolean,
    showDetails: Boolean = true,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val points = remember(bundle.hourly) { bundle.hourly.take(24) }
    if (points.size < 2) return

    var selectedMetric by remember { mutableStateOf(TrendMetric.TEMP) }
    var selectedIndex by remember(points.size) { mutableIntStateOf(0) }

    val values = remember(points, selectedMetric, useFahrenheit, useMph) {
        points.map { item ->
            when (selectedMetric) {
                TrendMetric.TEMP -> if (useFahrenheit) {
                    WeatherFormatters.celsiusToFahrenheitExact(item.temperatureC)
                } else {
                    item.temperatureC
                }
                TrendMetric.RAIN -> item.precipProbability.toDouble()
                TrendMetric.WIND -> if (useMph) item.windSpeedKmh * 0.621371 else item.windSpeedKmh
                TrendMetric.UV -> item.uvIndex
            }
        }
    }

    val minVal = remember(values, selectedMetric) {
        when (selectedMetric) {
            TrendMetric.RAIN -> 0.0
            TrendMetric.UV -> 0.0
            else -> (values.minOrNull() ?: 0.0) - 1.0
        }
    }
    val maxVal = remember(values, selectedMetric) {
        when (selectedMetric) {
            TrendMetric.RAIN -> maxOf(100.0, values.maxOrNull() ?: 100.0)
            TrendMetric.UV -> maxOf(8.0, (values.maxOrNull() ?: 8.0) + 1.0)
            else -> (values.maxOrNull() ?: 1.0) + 1.0
        }
    }

    val clampedIdx = selectedIndex.coerceIn(0, points.lastIndex)
    val focusedPoint = points[clampedIdx]
    val focusedValueText = when (selectedMetric) {
        TrendMetric.TEMP -> WeatherFormatters.formatTempWithUnit(focusedPoint.temperatureC, useFahrenheit)
        TrendMetric.RAIN -> "${focusedPoint.precipProbability}%"
        TrendMetric.WIND -> WeatherFormatters.formatWind(focusedPoint.windSpeedKmh, useMph)
        TrendMetric.UV -> "UV ${focusedPoint.uvIndex.roundToInt()}"
    }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("interactive_trend_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = if (compact) 14.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = selectedMetric.accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "24-Hour Trends",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "${focusedPoint.hourLabel}: $focusedValueText",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = TelemetryMonoFamily,
                    color = selectedMetric.accentColor,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TrendMetric.entries.forEach { metric ->
                    val isSelected = metric == selectedMetric
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedMetric = metric },
                        label = {
                            Text(
                                text = metric.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = metric.accentColor.copy(alpha = 0.22f),
                            selectedLabelColor = metric.accentColor
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("trend_metric_${metric.name.lowercase()}")
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 110.dp else 132.dp)
                    .pointerInput(values.size) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            selectedIndex = (frac * (values.size - 1)).roundToInt()
                        }
                    }
                    .pointerInput(values.size) {
                        detectHorizontalDragGestures { change, _ ->
                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            selectedIndex = (frac * (values.size - 1)).roundToInt()
                        }
                    }
                    .testTag("trend_chart_canvas")
            ) {
                val padX = 12.dp.toPx()
                val padY = 12.dp.toPx()
                val drawW = (size.width - padX * 2).coerceAtLeast(1f)
                val drawH = (size.height - padY * 2).coerceAtLeast(1f)
                val range = (maxVal - minVal).coerceAtLeast(0.001)
                val accent = selectedMetric.accentColor

                val linePath = Path()
                val fillPath = Path()
                val coords = values.mapIndexed { idx, v ->
                    val x = padX + (idx.toFloat() / (values.size - 1)) * drawW
                    val norm = ((v - minVal) / range).toFloat().coerceIn(0f, 1f)
                    val y = padY + (1f - norm) * drawH
                    Offset(x, y)
                }

                // Subtle horizontal guide lines
                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                    val y = padY + frac * drawH
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(padX, y),
                        end = Offset(size.width - padX, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                coords.forEachIndexed { idx, pt ->
                    if (idx == 0) {
                        linePath.moveTo(pt.x, pt.y)
                        fillPath.moveTo(pt.x, size.height - padY)
                        fillPath.lineTo(pt.x, pt.y)
                    } else {
                        linePath.lineTo(pt.x, pt.y)
                        fillPath.lineTo(pt.x, pt.y)
                    }
                }
                val last = coords.last()
                fillPath.lineTo(last.x, size.height - padY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.02f))
                    )
                )
                drawPath(
                    path = linePath,
                    color = accent,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                val activePt = coords[clampedIdx]
                drawLine(
                    color = accent.copy(alpha = 0.45f),
                    start = Offset(activePt.x, padY),
                    end = Offset(activePt.x, size.height - padY),
                    strokeWidth = 1.dp.toPx()
                )
                drawCircle(color = PixelCardBlack, radius = 7.dp.toPx(), center = activePt)
                drawCircle(color = accent, radius = 5.dp.toPx(), center = activePt)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = points.first().hourLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.56f)
                )
                if (showDetails) {
                    Text(
                        text = "Tap or slide chart to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.52f)
                    )
                }
                Text(
                    text = points.last().hourLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.56f)
                )
            }
        }
    }
}
