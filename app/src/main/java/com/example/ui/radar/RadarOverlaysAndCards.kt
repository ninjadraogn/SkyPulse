package com.example.ui.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.AlertSeverity
import com.example.data.weather.PrecipNowcastPoint
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.RadarStationInfo
import com.example.data.weather.RadarStationProduct
import com.example.data.weather.RadarTileColorRemapper
import com.example.data.weather.SevereAlert
import com.example.data.weather.SpatialFieldPoint
import com.example.data.weather.StationReading
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.TelemetryMonoFamily
import java.util.Locale
import kotlin.math.roundToInt

enum class MapFieldOverlay(val label: String) {
    NONE("Standard"),
    TEMPERATURE("Temp Field"),
    WIND_SPEED("Wind Field"),
    ACCUMULATION("24h Rain")
}

fun DrawScope.drawAlertPolygonsOverlay(
    alerts: List<SevereAlert>,
    zoomLevel: Int,
    exactCenterX: Double,
    exactCenterY: Double,
    tileSizePx: Float,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    selectedAlertIds: Set<String> = emptySet(),
    latLonToTile: (Double, Double, Int) -> Pair<Double, Double>
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val severeDash = PathEffect.dashPathEffect(floatArrayOf(12f, 7f), 0f)
    val moderateDash = PathEffect.dashPathEffect(floatArrayOf(7f, 7f), 0f)

    alerts.forEach { alert ->
        if (alert.polygons.isEmpty()) return@forEach
        val isInspected = alert.id in selectedAlertIds
        val strokeColor = Color(palette.alertArgbFor(alert.severity))
        val fillColor = strokeColor.copy(alpha = if (isInspected) 0.34f else 0.20f)
        val dash = if (palette.distinctSeverityPatterns && !isInspected) {
            when (alert.severity) {
                AlertSeverity.EXTREME -> null
                AlertSeverity.SEVERE -> severeDash
                AlertSeverity.MODERATE, AlertSeverity.MINOR -> moderateDash
            }
        } else null

        alert.polygons.forEach { ring ->
            if (ring.size < 3) return@forEach
            val path = Path()
            ring.forEachIndexed { idx, pt ->
                val (tx, ty) = latLonToTile(pt.latitude, pt.longitude, zoomLevel)
                val px = cx + ((tx - exactCenterX) * tileSizePx).toFloat()
                val py = cy + ((ty - exactCenterY) * tileSizePx).toFloat()
                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path = path, color = fillColor)
            if (palette.highContrastOutlines || isInspected) {
                drawPath(
                    path = path,
                    color = if (isInspected) Color.White.copy(alpha = 0.85f) else Color(0xFF06101E).copy(alpha = 0.65f),
                    style = Stroke(width = if (isInspected) 6.5f else 5.0f, pathEffect = dash)
                )
            }
            drawPath(
                path = path,
                color = strokeColor.copy(alpha = if (isInspected) 1.0f else 0.94f),
                style = Stroke(width = if (isInspected) 3.8f else 3.2f, pathEffect = dash)
            )
        }
    }
}

/**
 * Draws a tactical crosshair reticle at the tapped inspection pin plus a subtle dashed
 * distance tether back to the user's active location.
 */
fun DrawScope.drawRadarInspectorPin(
    pinLat: Double,
    pinLon: Double,
    userLat: Double,
    userLon: Double,
    hasActiveAlert: Boolean,
    pulsePhase: Float,
    zoomLevel: Int,
    exactCenterX: Double,
    exactCenterY: Double,
    tileSizePx: Float,
    latLonToTile: (Double, Double, Int) -> Pair<Double, Double>
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val (pTx, pTy) = latLonToTile(pinLat, pinLon, zoomLevel)
    val pinPt = Offset(
        x = cx + ((pTx - exactCenterX) * tileSizePx).toFloat(),
        y = cy + ((pTy - exactCenterY) * tileSizePx).toFloat()
    )
    val (uTx, uTy) = latLonToTile(userLat, userLon, zoomLevel)
    val userPt = Offset(
        x = cx + ((uTx - exactCenterX) * tileSizePx).toFloat(),
        y = cy + ((uTy - exactCenterY) * tileSizePx).toFloat()
    )

    val pinAccent = if (hasActiveAlert) Color(0xFFFF5C7A) else Color(0xFFF6C6A6)
    val tetherDash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
    drawLine(
        color = pinAccent.copy(alpha = 0.55f),
        start = userPt,
        end = pinPt,
        strokeWidth = 2.0f,
        pathEffect = tetherDash
    )

    val ringRadius = 14f + (pulsePhase * 10f)
    val ringAlpha = ((1f - pulsePhase) * 0.65f).coerceIn(0f, 0.65f)
    drawCircle(
        color = pinAccent.copy(alpha = ringAlpha),
        radius = ringRadius,
        center = pinPt,
        style = Stroke(width = 2.2f)
    )

    // Crosshair arms
    val armInner = 7f
    val armOuter = 17f
    drawLine(color = Color(0xFF06101E), start = Offset(pinPt.x - armOuter, pinPt.y), end = Offset(pinPt.x - armInner, pinPt.y), strokeWidth = 4.2f)
    drawLine(color = Color(0xFF06101E), start = Offset(pinPt.x + armInner, pinPt.y), end = Offset(pinPt.x + armOuter, pinPt.y), strokeWidth = 4.2f)
    drawLine(color = Color(0xFF06101E), start = Offset(pinPt.x, pinPt.y - armOuter), end = Offset(pinPt.x, pinPt.y - armInner), strokeWidth = 4.2f)
    drawLine(color = Color(0xFF06101E), start = Offset(pinPt.x, pinPt.y + armInner), end = Offset(pinPt.x, pinPt.y + armOuter), strokeWidth = 4.2f)

    drawLine(color = pinAccent, start = Offset(pinPt.x - armOuter, pinPt.y), end = Offset(pinPt.x - armInner, pinPt.y), strokeWidth = 2.2f)
    drawLine(color = pinAccent, start = Offset(pinPt.x + armInner, pinPt.y), end = Offset(pinPt.x + armOuter, pinPt.y), strokeWidth = 2.2f)
    drawLine(color = pinAccent, start = Offset(pinPt.x, pinPt.y - armOuter), end = Offset(pinPt.x, pinPt.y - armInner), strokeWidth = 2.2f)
    drawLine(color = pinAccent, start = Offset(pinPt.x, pinPt.y + armInner), end = Offset(pinPt.x, pinPt.y + armOuter), strokeWidth = 2.2f)

    drawCircle(color = Color(0xFF06101E), radius = 6.5f, center = pinPt)
    drawCircle(color = pinAccent, radius = 4.4f, center = pinPt)
    drawCircle(color = Color.White, radius = 2.0f, center = pinPt)
}

/**
 * Draws 125 nm (~230 km) dashed WSR-88D Doppler scan coverage rings around each selected radar station
 * so overlapping multi-station coverage is immediately visible on the map.
 */
fun DrawScope.drawRadarStationCoverageRings(
    stations: List<RadarStationInfo>,
    selectedStationIds: List<String>,
    zoomLevel: Int,
    exactCenterX: Double,
    exactCenterY: Double,
    tileSizePx: Float,
    latLonToTile: (Double, Double, Int) -> Pair<Double, Double>
) {
    if (stations.isEmpty() || selectedStationIds.isEmpty()) return
    val cx = size.width / 2f
    val cy = size.height / 2f
    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)

    selectedStationIds.forEachIndexed { idx, stationId ->
        val station = stations.firstOrNull { it.id.equals(stationId, ignoreCase = true) } ?: return@forEachIndexed
        val accent = MULTI_STATION_ACCENTS[idx % MULTI_STATION_ACCENTS.size]
        val (sTx, sTy) = latLonToTile(station.latitude, station.longitude, zoomLevel)
        val px = cx + ((sTx - exactCenterX) * tileSizePx).toFloat()
        val py = cy + ((sTy - exactCenterY) * tileSizePx).toFloat()

        // 230 km (~125 nm) high-res NEXRAD range ring scaled accurately to Web Mercator latitude
        val kmPerTile = (40075.016686 * kotlin.math.cos(Math.toRadians(station.latitude)) / (1 shl zoomLevel)).coerceAtLeast(1.0)
        val radiusPx = ((230.0 / kmPerTile) * tileSizePx).toFloat().coerceIn(28f, size.maxDimension * 1.4f)

        drawCircle(
            color = accent.copy(alpha = 0.07f),
            radius = radiusPx,
            center = Offset(px, py)
        )
        drawCircle(
            color = accent.copy(alpha = 0.72f),
            radius = radiusPx,
            center = Offset(px, py),
            style = Stroke(width = 2.2f, pathEffect = dashEffect)
        )
        drawCircle(
            color = accent.copy(alpha = 0.28f),
            radius = 15f,
            center = Offset(px, py)
        )
    }
}

fun DrawScope.drawSpatialFieldOverlay(
    mode: MapFieldOverlay,
    fieldPoints: List<SpatialFieldPoint>,
    zoomLevel: Int,
    exactCenterX: Double,
    exactCenterY: Double,
    tileSizePx: Float,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    latLonToTile: (Double, Double, Int) -> Pair<Double, Double>
) {
    if (mode == MapFieldOverlay.NONE || fieldPoints.isEmpty()) return
    val cx = size.width / 2f
    val cy = size.height / 2f
    val blobRadius = (size.minDimension * 0.44f).coerceIn(130f, 360f)

    fieldPoints.forEach { pt ->
        val (tx, ty) = latLonToTile(pt.latitude, pt.longitude, zoomLevel)
        val px = cx + ((tx - exactCenterX) * tileSizePx).toFloat()
        val py = cy + ((ty - exactCenterY) * tileSizePx).toFloat()
        val baseColor = when (mode) {
            MapFieldOverlay.TEMPERATURE -> temperatureColorForCelsius(pt.temperatureC, palette)
            MapFieldOverlay.WIND_SPEED -> windColorForKmh(pt.windSpeedKmh, palette)
            MapFieldOverlay.ACCUMULATION -> accumulationColorForMm(pt.dailyPrecipSumMm, palette)
            MapFieldOverlay.NONE -> Color.Transparent
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    baseColor.copy(alpha = 0.42f),
                    baseColor.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = Offset(px, py),
                radius = blobRadius
            ),
            radius = blobRadius,
            center = Offset(px, py)
        )
    }
}

private fun paletteRampColor(fraction: Float, palette: RadarColorPaletteConfig): Color {
    val rgb = RadarTileColorRemapper.interpolateFourStop(
        t = fraction.coerceIn(0f, 1f),
        c0 = palette.radarLightArgb.toInt(),
        c1 = palette.radarModerateArgb.toInt(),
        c2 = palette.radarHeavyArgb.toInt(),
        c3 = palette.radarExtremeArgb.toInt()
    )
    return Color((0xFF000000L) or (rgb.toLong() and 0x00FFFFFFL))
}

fun temperatureColorForCelsius(
    tempC: Double,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig()
): Color {
    if (palette.requiresTileRemapping) {
        val t = ((tempC + 5.0) / 42.0).toFloat().coerceIn(0f, 1f)
        return paletteRampColor(t, palette)
    }
    return when {
        tempC <= 0.0 -> Color(0xFF3B82F6)
        tempC <= 10.0 -> Color(0xFF38BDF8)
        tempC <= 18.0 -> Color(0xFF34D399)
        tempC <= 26.0 -> Color(0xFFFBBF24)
        tempC <= 33.0 -> Color(0xFFF97316)
        else -> Color(0xFFEF4444)
    }
}

fun windColorForKmh(
    kmh: Double,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig()
): Color {
    if (palette.requiresTileRemapping) {
        val t = (kmh / 75.0).toFloat().coerceIn(0f, 1f)
        return paletteRampColor(t, palette)
    }
    return when {
        kmh < 12.0 -> Color(0xFF38BDF8)
        kmh < 25.0 -> Color(0xFF34D399)
        kmh < 45.0 -> Color(0xFFFBBF24)
        kmh < 65.0 -> Color(0xFFF97316)
        else -> Color(0xFFEF4444)
    }
}

fun accumulationColorForMm(
    mm: Double,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig()
): Color {
    if (palette.requiresTileRemapping) {
        if (mm < 0.2) return Color(0xFF64748B)
        val t = (mm / 50.0).toFloat().coerceIn(0.05f, 1f)
        return paletteRampColor(t, palette)
    }
    return when {
        mm < 0.2 -> Color(0xFF64748B)
        mm < 2.5 -> Color(0xFF38BDF8)
        mm < 10.0 -> Color(0xFF22C55E)
        mm < 25.0 -> Color(0xFFFACC15)
        mm < 50.0 -> Color(0xFFF97316)
        else -> Color(0xFFD946EF)
    }
}

@Composable
fun RainArrivalTimelineCard(
    nowcast: List<PrecipNowcastPoint>
) {
    if (nowcast.isEmpty()) return

    var selectedIdx by remember(nowcast) { mutableIntStateOf(0) }
    val firstWet = remember(nowcast) { nowcast.firstOrNull { it.precipitationMmPerHour >= 0.1 } }
    val peakPoint = remember(nowcast) { nowcast.maxByOrNull { it.precipitationMmPerHour } }
    val maxScale = remember(nowcast) {
        (nowcast.maxOfOrNull { it.precipitationMmPerHour } ?: 0.0).coerceAtLeast(4.0)
    }

    val headline = when {
        firstWet == null -> "Dry conditions for the next ${nowcast.last().offsetMinutes.coerceAtLeast(60)} min"
        firstWet.offsetMinutes == 0 -> {
            val endDry = nowcast.drop(1).firstOrNull { it.precipitationMmPerHour < 0.1 }
            if (endDry != null) {
                "Precipitation active now • Tapering in ~${endDry.offsetMinutes} min"
            } else {
                "Precipitation active now • ${firstWet.intensityLabel} (${String.format(Locale.US, "%.1f", firstWet.precipitationMmPerHour)} mm/h)"
            }
        }
        else -> "Rain arriving in ~${firstWet.offsetMinutes} min • ${firstWet.intensityLabel}"
    }

    val selected = nowcast.getOrNull(selectedIdx) ?: nowcast.first()

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rain_arrival_countdown_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PixelWarmPeach.copy(alpha = 0.18f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Umbrella,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "PRECIPITATION NOWCAST",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmPeach
                        )
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (peakPoint != null && peakPoint.precipitationMmPerHour >= 0.1) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PixelCardElevated
                    ) {
                        Text(
                            text = String.format(Locale.US, "Peak %.1f mm/h", peakPoint.precipitationMmPerHour),
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmPeach,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Interactive bar timeline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                nowcast.forEachIndexed { idx, pt ->
                    val frac = (pt.precipitationMmPerHour / maxScale).toFloat().coerceIn(0f, 1f)
                    val barColor = when {
                        pt.precipitationMmPerHour < 0.1 -> MaterialTheme.colorScheme.surfaceContainerHighest
                        pt.precipitationMmPerHour < 1.5 -> Color(0xFF38BDF8)
                        pt.precipitationMmPerHour < 5.0 -> Color(0xFF22C55E)
                        else -> Color(0xFFF97316)
                    }
                    val isSelected = idx == selectedIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .clickable { selectedIdx = idx },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            val barH = (size.height * frac).coerceAtLeast(6f)
                            drawRoundRect(
                                color = if (isSelected) barColor else barColor.copy(alpha = 0.72f),
                                topLeft = Offset(0f, size.height - barH),
                                size = Size(size.width, barH),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                            if (isSelected) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.85f),
                                    topLeft = Offset(0f, size.height - barH),
                                    size = Size(size.width, barH),
                                    cornerRadius = CornerRadius(6f, 6f),
                                    style = Stroke(width = 2f)
                                )
                            }
                        }
                    }
                }
            }

            // Time axis + selected bar readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selected.label}: ${selected.intensityLabel} (${String.format(Locale.US, "%.1f", selected.precipitationMmPerHour)} mm/h)",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = TelemetryMonoFamily,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap bars to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun RadarFieldLegendBar(
    mode: MapFieldOverlay,
    useFahrenheit: Boolean,
    useMph: Boolean,
    activeStationProduct: RadarStationProduct? = null,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig()
) {
    val rampColors = remember(palette) { palette.radarStopsArgb.map { Color(it) } }
    val velInColor = Color(palette.velocityInboundArgb)
    val velOutColor = Color(palette.velocityOutboundArgb)

    when {
        mode == MapFieldOverlay.NONE &&
            (activeStationProduct == RadarStationProduct.BASE_VELOCITY ||
                activeStationProduct == RadarStationProduct.STORM_REL_VELOCITY) -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("-64 kt Inbound", style = MaterialTheme.typography.labelSmall, color = velInColor)
                    Text("0 kt Neutral", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                    Text("+64 kt Outbound", style = MaterialTheme.typography.labelSmall, color = velOutColor)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    velInColor,
                                    velInColor.copy(alpha = 0.55f),
                                    Color(0xFF475569),
                                    velOutColor.copy(alpha = 0.55f),
                                    velOutColor
                                )
                            )
                        )
                )
            }
        }
        mode == MapFieldOverlay.NONE && activeStationProduct == RadarStationProduct.CORRELATION_COEFF -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("0.40 Debris/Hail", style = MaterialTheme.typography.labelSmall, color = rampColors.first())
                    Text("0.88 Mixed Precip", style = MaterialTheme.typography.labelSmall, color = rampColors[1])
                    Text("0.98+ Uniform Rain", style = MaterialTheme.typography.labelSmall, color = rampColors.last())
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(rampColors))
                )
            }
        }
        mode == MapFieldOverlay.NONE -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("5 dBZ Light", style = MaterialTheme.typography.labelSmall, color = rampColors[0])
                    Text("30 dBZ Mod", style = MaterialTheme.typography.labelSmall, color = rampColors[1])
                    Text("45 dBZ Heavy", style = MaterialTheme.typography.labelSmall, color = rampColors[2])
                    Text("60+ Hail", style = MaterialTheme.typography.labelSmall, color = rampColors[3])
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                if (palette.requiresTileRemapping) {
                                    rampColors
                                } else {
                                    listOf(
                                        Color(0xFF38BDF8),
                                        Color(0xFF22C55E),
                                        Color(0xFF15803D),
                                        Color(0xFFFACC15),
                                        Color(0xFFF97316),
                                        Color(0xFFEF4444),
                                        Color(0xFFD946EF)
                                    )
                                }
                            )
                        )
                )
            }
        }
        mode == MapFieldOverlay.TEMPERATURE -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (useFahrenheit) "32°F Cold" else "0°C Cold", style = MaterialTheme.typography.labelSmall, color = Color(0xFF3B82F6))
                    Text(if (useFahrenheit) "59°F Mild" else "15°C Mild", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                    Text(if (useFahrenheit) "79°F Warm" else "26°C Warm", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBBF24))
                    Text(if (useFahrenheit) "95°F+ Hot" else "35°C+ Hot", style = MaterialTheme.typography.labelSmall, color = Color(0xFFEF4444))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF3B82F6),
                                    Color(0xFF38BDF8),
                                    Color(0xFF34D399),
                                    Color(0xFFFBBF24),
                                    Color(0xFFF97316),
                                    Color(0xFFEF4444)
                                )
                            )
                        )
                )
            }
        }
        mode == MapFieldOverlay.WIND_SPEED -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (useMph) "0-8 mph Calm" else "0-12 km/h Calm", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                    Text(if (useMph) "15 mph Breeze" else "25 km/h Breeze", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                    Text(if (useMph) "28 mph Strong" else "45 km/h Strong", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFBBF24))
                    Text(if (useMph) "40+ mph Gale" else "65+ km/h Gale", style = MaterialTheme.typography.labelSmall, color = Color(0xFFEF4444))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF38BDF8),
                                    Color(0xFF34D399),
                                    Color(0xFFFBBF24),
                                    Color(0xFFF97316),
                                    Color(0xFFEF4444)
                                )
                            )
                        )
                )
            }
        }
        mode == MapFieldOverlay.ACCUMULATION -> {
            val useImperial = useMph || useFahrenheit
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (useImperial) "0 in Dry" else "0 mm Dry", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                    Text(if (useImperial) "0.1 in Light" else "2.5 mm Light", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                    Text(if (useImperial) "0.5 in Mod" else "12 mm Mod", style = MaterialTheme.typography.labelSmall, color = Color(0xFF22C55E))
                    Text(if (useImperial) "2+ in Flood" else "50+ mm Flood", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD946EF))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF64748B),
                                    Color(0xFF38BDF8),
                                    Color(0xFF22C55E),
                                    Color(0xFFFACC15),
                                    Color(0xFFF97316),
                                    Color(0xFFD946EF)
                                )
                            )
                        )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetarStationDetailSheet(
    station: StationReading,
    preferences: UserPreferencesDoc,
    onCenterOnStation: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PixelWarmPeach.copy(alpha = 0.18f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sensors,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "${station.stationId} • ${station.observedAtLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = TelemetryMonoFamily,
                            color = PixelWarmPeach
                        )
                        Text(
                            text = station.stationName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = WeatherFormatters.formatTempWithUnit(station.temperatureC, preferences.useFahrenheit),
                    style = MaterialTheme.typography.headlineMedium,
                    color = PixelWarmSand,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = buildString {
                    append(station.conditionLabel)
                    station.distanceKm?.let {
                        append(String.format(Locale.US, " • %.1f km from active pin", it))
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StationMetricPill(
                    icon = Icons.Filled.WaterDrop,
                    label = "HUMIDITY",
                    value = station.humidityPercent?.let { "$it%" } ?: "N/A",
                    modifier = Modifier.weight(1f)
                )
                StationMetricPill(
                    icon = Icons.Filled.Air,
                    label = "WIND",
                    value = station.windSpeedKmh?.let { speed ->
                        val dir = station.windDirectionDeg?.let { "${WeatherFormatters.windCardinal(it)} " }.orEmpty()
                        "$dir${WeatherFormatters.formatWind(speed, preferences.useMph)}"
                    } ?: "Calm / N/A",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StationMetricPill(
                    icon = Icons.Filled.Compress,
                    label = "PRESSURE",
                    value = station.pressureHpa?.let { "${it.roundToInt()} hPa" } ?: "N/A",
                    modifier = Modifier.weight(1f)
                )
                StationMetricPill(
                    icon = Icons.Filled.Thermostat,
                    label = "COORDINATES",
                    value = if (station.latitude != null && station.longitude != null) {
                        String.format(Locale.US, "%.2f°, %.2f°", station.latitude, station.longitude)
                    } else "Regional",
                    modifier = Modifier.weight(1f)
                )
            }

            if (station.latitude != null && station.longitude != null) {
                Button(
                    onClick = {
                        onCenterOnStation()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmSand,
                        contentColor = Color(0xFF1A120A)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("metar_center_radar_button")
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Center Radar on ${station.stationId}", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
internal fun StationMetricPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PixelCardBlack,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = PixelWarmPeach, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = TelemetryMonoFamily,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ActivePolygonAlertBanner(
    alertsWithPolygons: List<SevereAlert>,
    onOpenAlerts: () -> Unit
) {
    if (alertsWithPolygons.isEmpty()) return
    val top = alertsWithPolygons.first()
    val accent = when (top.severity) {
        AlertSeverity.EXTREME, AlertSeverity.SEVERE -> PixelCoralAlert
        AlertSeverity.MODERATE -> PixelWarmPeach
        AlertSeverity.MINOR -> PixelWarmSand
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenAlerts)
            .testTag("radar_alert_polygon_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "Active NWS alert polygon",
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${top.event} Polygon Active (${alertsWithPolygons.size} zone${if (alertsWithPolygons.size > 1) "s" else ""})",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${top.areaDesc} • Tap to view safety instructions",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Dark Sky-style immediate precipitation summary banner placed right at the TOP of Radar.
 */
@Composable
fun TopRadarNowcastBanner(
    nowcast: List<PrecipNowcastPoint>
) {
    val firstWet = remember(nowcast) { nowcast.firstOrNull { it.precipitationMmPerHour >= 0.1 } }
    val peakPoint = remember(nowcast) { nowcast.maxByOrNull { it.precipitationMmPerHour } }
    val maxScale = remember(nowcast) {
        (nowcast.maxOfOrNull { it.precipitationMmPerHour } ?: 0.0).coerceAtLeast(3.5)
    }

    val horizonMins = nowcast.lastOrNull()?.offsetMinutes?.coerceAtLeast(60) ?: 90
    val headline = when {
        nowcast.isEmpty() -> "Monitoring live Doppler reflectivity & precipitation arrival"
        firstWet == null -> "No precipitation expected for the next $horizonMins min"
        firstWet.offsetMinutes == 0 -> {
            val endDry = nowcast.drop(1).firstOrNull { it.precipitationMmPerHour < 0.1 }
            if (endDry != null) {
                "${firstWet.intensityLabel} rain active • Tapering in ~${endDry.offsetMinutes} min"
            } else {
                "${firstWet.intensityLabel} rain continuing (${String.format(Locale.US, "%.1f", firstWet.precipitationMmPerHour)} mm/h)"
            }
        }
        else -> "${firstWet.intensityLabel} rain starting in ~${firstWet.offsetMinutes} min"
    }

    val accent = if (firstWet != null) Color(0xFF38BDF8) else PixelWarmPeach

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radar_top_nowcast_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (firstWet != null) Icons.Filled.Umbrella else Icons.Filled.WbSunny,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
                if (peakPoint != null && peakPoint.precipitationMmPerHour >= 0.1) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f mm/h", peakPoint.precipitationMmPerHour),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = TelemetryMonoFamily,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (nowcast.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    nowcast.forEach { pt ->
                        val frac = (pt.precipitationMmPerHour / maxScale).toFloat().coerceIn(0f, 1f)
                        val barColor = when {
                            pt.precipitationMmPerHour < 0.1 -> Color.White.copy(alpha = 0.14f)
                            pt.precipitationMmPerHour < 1.5 -> Color(0xFF38BDF8)
                            pt.precipitationMmPerHour < 5.0 -> Color(0xFF22C55E)
                            else -> Color(0xFFF97316)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((16f * frac).coerceAtLeast(3f).dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(barColor)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Now", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
                    Text("+${horizonMins / 2}m", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
                    Text("+${horizonMins}m", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
                }
            }
        }
    }
}

fun radarConditionIcon(label: String): androidx.compose.ui.graphics.vector.ImageVector {
    val lower = label.lowercase(Locale.US)
    return when {
        "lightning" in lower || "storm" in lower -> Icons.Filled.Bolt
        "snow" in lower -> Icons.Filled.AcUnit
        "rain" in lower -> Icons.Filled.WaterDrop
        "wind" in lower -> Icons.Filled.Air
        "fog" in lower || "cloud" in lower || "overcast" in lower -> Icons.Filled.Cloud
        else -> Icons.Filled.WbSunny
    }
}

/**
 * Waze-style quick 1-tap Radar condition reporter that pins the user's observation onto the map.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickRadarReportSheet(
    locationName: String,
    existingReport: com.example.data.weather.GroundTruthReport?,
    encryptedMeshEnabled: Boolean = false,
    meshSharingConfig: com.example.data.mesh.MeshSharingConfig = com.example.data.mesh.MeshSharingConfig(),
    isSignedIn: Boolean = false,
    onOpenEncryptedSharingSettings: () -> Unit = {},
    onSelectCondition: (String) -> Unit,
    onClearReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val quickOptions = listOf(
        "Clear" to Icons.Filled.WbSunny,
        "Rain" to Icons.Filled.WaterDrop,
        "Snow" to Icons.Filled.AcUnit,
        "Fog" to Icons.Filled.Cloud,
        "Wind" to Icons.Filled.Air,
        "Lightning" to Icons.Filled.Bolt
    )
    val activeMediums = meshSharingConfig.activeMediumBadges(isSignedIn)
    val isLiveE2ee = encryptedMeshEnabled && activeMediums.isNotEmpty()
    val zoneShort = meshSharingConfig.zonePrecision.shortLabel

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 760.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Report Conditions",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Pin what you see outside right now in $locationName",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                if (existingReport != null) {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            onClearReport()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("radar_clear_report_button")
                    ) {
                        Text("Remove Pin", color = PixelCoralAlert)
                    }
                }
            }

            // 2 rows x 3 big tactile tiles (each > 64dp touch target)
            quickOptions.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { (label, icon) ->
                        val isSelected = existingReport?.conditionLabel.equals(label, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) PixelWarmPeach else PixelCardBlack,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(82.dp)
                                .clickable {
                                    onSelectCondition(label)
                                    onDismiss()
                                }
                                .testTag("radar_quick_report_$label")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (isSelected) Color(0xFF28180C) else PixelWarmPeach,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) Color(0xFF28180C) else Color.White
                                )
                            }
                        }
                    }
                }
            }

            val bannerAccent = if (isLiveE2ee) Color(0xFF34D399) else PixelWarmPeach
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.32f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onOpenEncryptedSharingSettings()
                    }
                    .testTag("radar_quick_report_e2ee_banner")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (isLiveE2ee) {
                            "E2EE Active ($zoneShort) • ${activeMediums.joinToString(" + ")} • Tap to customize"
                        } else {
                            "Private on-device only • Tap for Opt-In Multi-Medium E2EE Sharing"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = bannerAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isLiveE2ee) {
                            "Encrypts with AES-256-GCM to your $zoneShort zone using a blind HMAC tag. Zero exact GPS or identity stored."
                        } else {
                            "Places a personal \"You\" pin on your Radar map only. Enable Open Relay, Reticulum, or Meshtastic LoRa anytime."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

