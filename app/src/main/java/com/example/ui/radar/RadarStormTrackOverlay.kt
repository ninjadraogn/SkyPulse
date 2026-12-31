package com.example.ui.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.HistoricalRadarEngine
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.StormCellSeverity
import com.example.data.weather.StormCellTrackerEngine
import com.example.data.weather.TrackedStormCell
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun stormSeverityColor(
    severity: StormCellSeverity,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig()
): Color = Color(palette.stormArgbFor(severity))

internal fun formatArrivalClock(observedAtMillis: Long, offsetMinutes: Int): String {
    return try {
        val targetMillis = observedAtMillis + offsetMinutes * 60_000L
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(targetMillis))
    } catch (_: Exception) {
        "+${offsetMinutes}m"
    }
}

internal fun formatStormDistance(km: Double, useImperial: Boolean): String {
    return if (useImperial) {
        val miles = (km * 0.621371).roundToInt().coerceAtLeast(1)
        "$miles mi"
    } else {
        "${km.roundToInt().coerceAtLeast(1)} km"
    }
}

internal fun formatStormArrivalSummary(cell: TrackedStormCell, useImperial: Boolean): String {
    val arrival = cell.arrival
    return when {
        arrival.isOverhead -> "Overhead now"
        arrival.willImpactTarget && arrival.etaMinutes != null -> {
            val clock = formatArrivalClock(cell.observedAtMillis, arrival.etaMinutes)
            "ETA ${arrival.etaMinutes}m • $clock"
        }
        else -> "Passes ~${formatStormDistance(arrival.closestApproachKm, useImperial)} away"
    }
}

/**
 * Draws meteorological vector storm-tracking overlays onto the Radar map Canvas:
 * - Expanding forecast uncertainty cones (+15m to +60m) with dashed flanks
 * - High-contrast vector centerlines with directional arrowheads per 15-min leg
 * - Animated motion pulse dot gliding along each storm's predicted track
 * - Waypoint node markers and dashed target intercept lines for cells heading toward the user
 */
internal fun DrawScope.drawStormTrackingOverlays(
    cells: List<TrackedStormCell>,
    selectedCellId: String?,
    trackPulsePhase: Float,
    targetLat: Double,
    targetLon: Double,
    zoomLevel: Int,
    exactCenterX: Double,
    exactCenterY: Double,
    tileSizePx: Float,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    activeFrameOffsetMinutes: Int = 0,
    historicalLookbackMinutes: Int = 50,
    latLonToTile: (Double, Double, Int) -> Pair<Double, Double>
) {
    if (cells.isEmpty()) return
    val cx = size.width / 2f
    val cy = size.height / 2f

    fun toScreenOffset(lat: Double, lon: Double): Offset {
        val (tx, ty) = latLonToTile(lat, lon, zoomLevel)
        return Offset(
            x = cx + ((tx - exactCenterX) * tileSizePx).toFloat(),
            y = cy + ((ty - exactCenterY) * tileSizePx).toFloat()
        )
    }

    val targetOffset = toScreenOffset(targetLat, targetLon)
    val interceptDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
    val historyTrailDash = PathEffect.dashPathEffect(floatArrayOf(5f, 8f), 0f)
    val severeDash = PathEffect.dashPathEffect(floatArrayOf(14f, 7f), 0f)
    val convectiveDash = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)
    val precipDotDash = PathEffect.dashPathEffect(floatArrayOf(4f, 7f), 0f)

    cells.forEach { cell ->
        val accent = stormSeverityColor(cell.severity, palette)
        val isSelected = cell.id == selectedCellId
        val originPt = toScreenOffset(cell.latitude, cell.longitude)
        val waypointPts = cell.waypoints.map { toScreenOffset(it.latitude, it.longitude) }
        val fullTrackPts = listOf(originPt) + waypointPts

        val replaySnapshot = HistoricalRadarEngine.computeHistoricalStormReplay(
            cell = cell,
            frameOffsetMinutes = activeFrameOffsetMinutes,
            lookbackMinutes = historicalLookbackMinutes,
            targetLat = targetLat,
            targetLon = targetLon
        )
        val pastTrailPts = replaySnapshot.breadcrumbs.map { toScreenOffset(it.latitude, it.longitude) } + originPt
        val replayPt = toScreenOffset(replaySnapshot.replayLatitude, replaySnapshot.replayLongitude)

        // Skip cells completely far outside viewport bounds (include past trail & replay point)
        val anyNearViewport = (fullTrackPts + pastTrailPts + replayPt).any { pt ->
            pt.x in -180f..(size.width + 180f) && pt.y in -180f..(size.height + 180f)
        }
        if (!anyNearViewport) return@forEach

        // 0) Historical Past Storm Breadcrumb Trail (oldest -> NOW) for replay analysis
        if (pastTrailPts.size >= 2) {
            val pastPath = Path().apply {
                moveTo(pastTrailPts.first().x, pastTrailPts.first().y)
                for (i in 1 until pastTrailPts.size) {
                    lineTo(pastTrailPts[i].x, pastTrailPts[i].y)
                }
            }
            val trailAlpha = if (activeFrameOffsetMinutes < 0) 0.90f else 0.45f
            if (palette.highContrastOutlines) {
                drawPath(
                    path = pastPath,
                    color = Color(0xFF06101E).copy(alpha = 0.72f * trailAlpha),
                    style = Stroke(width = 4.6f, pathEffect = historyTrailDash, cap = StrokeCap.Round)
                )
            }
            drawPath(
                path = pastPath,
                color = Color(0xFF7DD3FC).copy(alpha = trailAlpha),
                style = Stroke(width = if (activeFrameOffsetMinutes < 0) 2.8f else 2.0f, pathEffect = historyTrailDash, cap = StrokeCap.Round)
            )
            // Small historical breadcrumb markers along past path
            pastTrailPts.dropLast(1).forEach { bPt ->
                drawCircle(color = Color(0xFF06101E).copy(alpha = trailAlpha), radius = 4.4f, center = bPt)
                drawCircle(color = Color(0xFF7DD3FC).copy(alpha = trailAlpha), radius = 2.7f, center = bPt)
            }
        }

        val conePathEffect = if (palette.distinctSeverityPatterns) {
            when (cell.severity) {
                StormCellSeverity.TORNADO -> null // Solid crisp border for highest-urgency tornado cones
                StormCellSeverity.SEVERE -> severeDash
                StormCellSeverity.HEAVY_CONVECTIVE -> convectiveDash
                StormCellSeverity.PRECIP_CELL -> precipDotDash
            }
        } else {
            convectiveDash
        }

        // 1) Forecast Uncertainty Cone Polygon
        val coneGeo = StormCellTrackerEngine.buildForecastConePolygon(cell)
        if (coneGeo.size >= 3) {
            val conePath = Path().apply {
                val first = toScreenOffset(coneGeo.first().first, coneGeo.first().second)
                moveTo(first.x, first.y)
                for (i in 1 until coneGeo.size) {
                    val p = toScreenOffset(coneGeo[i].first, coneGeo[i].second)
                    lineTo(p.x, p.y)
                }
                close()
            }
            drawPath(
                path = conePath,
                color = accent.copy(alpha = if (isSelected) 0.28f else 0.17f)
            )
            if (palette.highContrastOutlines) {
                drawPath(
                    path = conePath,
                    color = Color(0xFF06101E).copy(alpha = 0.70f),
                    style = Stroke(
                        width = if (isSelected) 4.4f else 3.4f,
                        pathEffect = conePathEffect,
                        join = StrokeJoin.Round
                    )
                )
            }
            drawPath(
                path = conePath,
                color = accent.copy(alpha = if (isSelected) 0.96f else 0.78f),
                style = Stroke(
                    width = if (isSelected) 2.8f else 2.0f,
                    pathEffect = conePathEffect,
                    join = StrokeJoin.Round
                )
            )
        }

        // 2) Dashed Impact Intercept Line if storm track intersects user location
        if (cell.arrival.willImpactTarget && !cell.arrival.isOverhead && cell.arrival.etaMinutes != null) {
            val interceptDistKm = cell.speedKmh * (cell.arrival.etaMinutes / 60.0)
            val (iLat, iLon) = StormCellTrackerEngine.projectPoint(
                latDeg = cell.latitude,
                lonDeg = cell.longitude,
                bearingTowardDeg = cell.headingTowardDeg.toDouble(),
                distanceKm = interceptDistKm
            )
            val interceptPt = toScreenOffset(iLat, iLon)
            drawLine(
                color = accent.copy(alpha = 0.78f),
                start = interceptPt,
                end = targetOffset,
                strokeWidth = 2.0f,
                pathEffect = interceptDash,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = accent.copy(alpha = 0.30f),
                radius = 12f,
                center = interceptPt
            )
        }

        // 3) Glowing Centerline Vector + Segment Directional Arrowheads
        if (fullTrackPts.size >= 2) {
            val trackPath = Path().apply {
                moveTo(fullTrackPts.first().x, fullTrackPts.first().y)
                for (i in 1 until fullTrackPts.size) {
                    lineTo(fullTrackPts[i].x, fullTrackPts[i].y)
                }
            }
            // High-contrast dark backdrop casing for readability over bright radar echoes
            if (palette.highContrastOutlines) {
                drawPath(
                    path = trackPath,
                    color = Color(0xFF06101E).copy(alpha = 0.82f),
                    style = Stroke(width = if (isSelected) 8.5f else 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            // Outer halo
            drawPath(
                path = trackPath,
                color = accent.copy(alpha = if (isSelected) 0.45f else 0.28f),
                style = Stroke(width = if (isSelected) 7.5f else 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Crisp core line
            drawPath(
                path = trackPath,
                color = accent.copy(alpha = 0.98f),
                style = Stroke(width = if (isSelected) 3.4f else 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Directional chevrons at segment midpoints
            for (i in 0 until fullTrackPts.lastIndex) {
                val p0 = fullTrackPts[i]
                val p1 = fullTrackPts[i + 1]
                val segLen = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                if (segLen < 16f) continue
                val angle = atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())
                val mid = Offset((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
                val arrowSize = if (isSelected) 10.5f else 8.5f
                val leftWing = Offset(
                    x = mid.x - (cos(angle - 0.58) * arrowSize).toFloat(),
                    y = mid.y - (sin(angle - 0.58) * arrowSize).toFloat()
                )
                val rightWing = Offset(
                    x = mid.x - (cos(angle + 0.58) * arrowSize).toFloat(),
                    y = mid.y - (sin(angle + 0.58) * arrowSize).toFloat()
                )
                drawLine(color = Color.White.copy(alpha = 0.95f), start = leftWing, end = mid, strokeWidth = 2.2f, cap = StrokeCap.Round)
                drawLine(color = Color.White.copy(alpha = 0.95f), start = rightWing, end = mid, strokeWidth = 2.2f, cap = StrokeCap.Round)
            }

            // 4) Animated Traveling Motion Pulse Dot along the full 60-minute vector
            val totalSegs = fullTrackPts.lastIndex
            val scaled = (trackPulsePhase.coerceIn(0f, 0.999f)) * totalSegs
            val segIdx = scaled.toInt().coerceIn(0, totalSegs - 1)
            val localT = scaled - segIdx
            val a = fullTrackPts[segIdx]
            val b = fullTrackPts[segIdx + 1]
            val pulsePt = Offset(
                x = a.x + (b.x - a.x) * localT,
                y = a.y + (b.y - a.y) * localT
            )
            drawCircle(color = accent.copy(alpha = 0.42f), radius = 10f, center = pulsePt)
            drawCircle(color = Color.White, radius = 4.2f, center = pulsePt)
        }

        // 5) Waypoint Nodes (+15m, +30m, +45m, +60m) with optional severity-distinct shapes
        waypointPts.forEachIndexed { idx, pt ->
            val isTerminal = idx == waypointPts.lastIndex
            val r = if (isTerminal) 6.5f else 4.8f
            if (palette.distinctSeverityPatterns && cell.severity == StormCellSeverity.TORNADO) {
                // Diamond waypoint marker for Tornado tracks
                val diamondBg = Path().apply {
                    val d = r + 2.5f
                    moveTo(pt.x, pt.y - d)
                    lineTo(pt.x + d, pt.y)
                    lineTo(pt.x, pt.y + d)
                    lineTo(pt.x - d, pt.y)
                    close()
                }
                val diamondFg = Path().apply {
                    moveTo(pt.x, pt.y - r)
                    lineTo(pt.x + r, pt.y)
                    lineTo(pt.x, pt.y + r)
                    lineTo(pt.x - r, pt.y)
                    close()
                }
                drawPath(path = diamondBg, color = Color(0xFF06101E))
                drawPath(path = diamondFg, color = accent)
                drawCircle(color = Color.White, radius = 2.0f, center = pt)
            } else if (palette.distinctSeverityPatterns && cell.severity == StormCellSeverity.SEVERE) {
                // Square waypoint marker for Severe Thunderstorm tracks
                val sqBg = (r + 2f) * 2f
                val sqFg = r * 2f
                drawRect(
                    color = Color(0xFF06101E),
                    topLeft = Offset(pt.x - sqBg / 2f, pt.y - sqBg / 2f),
                    size = androidx.compose.ui.geometry.Size(sqBg, sqBg)
                )
                drawRect(
                    color = accent,
                    topLeft = Offset(pt.x - sqFg / 2f, pt.y - sqFg / 2f),
                    size = androidx.compose.ui.geometry.Size(sqFg, sqFg)
                )
                drawCircle(color = Color.White, radius = 1.8f, center = pt)
            } else {
                drawCircle(color = Color(0xFF06101E), radius = r + 2.0f, center = pt)
                drawCircle(color = accent, radius = r, center = pt)
                drawCircle(color = Color.White, radius = if (isTerminal) 2.2f else 1.6f, center = pt)
            }
        }

        // 6) Pulsing Storm Cell Core Ring (double ring for Tornado when distinct patterns enabled)
        val pulseRingRadius = 11f + (trackPulsePhase * 12f)
        val pulseRingAlpha = ((1f - trackPulsePhase) * 0.65f).coerceIn(0f, 0.65f)
        drawCircle(
            color = accent.copy(alpha = pulseRingAlpha),
            radius = pulseRingRadius,
            center = originPt,
            style = Stroke(width = 2.2f)
        )
        if (palette.distinctSeverityPatterns && cell.severity == StormCellSeverity.TORNADO) {
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = 11.2f,
                center = originPt,
                style = Stroke(width = 1.8f)
            )
        }
        drawCircle(color = Color(0xFF06101E), radius = 8.5f, center = originPt)
        drawCircle(color = accent, radius = 6.2f, center = originPt)
        drawCircle(color = Color.White, radius = 2.4f, center = originPt)

        // 7) Frame-Synchronized Historical Replay Position Marker when scrubbing past radar frames
        if (activeFrameOffsetMinutes < 0) {
            drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = 0.28f),
                radius = 15f,
                center = replayPt
            )
            drawCircle(
                color = Color(0xFF06101E),
                radius = 9.5f,
                center = replayPt
            )
            drawCircle(
                color = Color(0xFF38BDF8),
                radius = 7.2f,
                center = replayPt,
                style = Stroke(width = 2.6f)
            )
            drawCircle(
                color = Color.White,
                radius = 3.2f,
                center = replayPt
            )
        }
    }
}

@Composable
internal fun StormTrackingSummaryCard(
    trackedCells: List<TrackedStormCell>,
    consensusWindFromDeg: Int?,
    consensusWindSpeedKmh: Double?,
    preferences: UserPreferencesDoc,
    showStormTracks: Boolean,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    activeFrameOffsetMinutes: Int = 0,
    historicalLookbackMinutes: Int = 50,
    targetLat: Double = 0.0,
    targetLon: Double = 0.0,
    onToggleStormTracks: () -> Unit,
    onInspectCell: (TrackedStormCell) -> Unit
) {
    val useImperial = preferences.useMph || preferences.useFahrenheit
    val steeringHeadingDeg = consensusWindFromDeg?.let { (it + 180) % 360 }
    val steeringSpeedKmh = consensusWindSpeedKmh?.let { (it * 1.25).coerceAtLeast(8.0) }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        border = BorderStroke(
            width = 1.dp,
            color = if (trackedCells.any { it.arrival.willImpactTarget }) {
                stormSeverityColor(trackedCells.first().severity, palette).copy(alpha = 0.55f)
            } else {
                Color.White.copy(alpha = 0.08f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radar_storm_tracking_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        imageVector = Icons.Filled.Timeline,
                        contentDescription = null,
                        tint = if (trackedCells.isNotEmpty()) stormSeverityColor(trackedCells.first().severity, palette) else PixelWarmPeach,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Vector Storm Tracking",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        val steeringSummary = if (steeringHeadingDeg != null && steeringSpeedKmh != null) {
                            "Steering flow: toward ${WeatherFormatters.windCardinal(steeringHeadingDeg)} @ ${WeatherFormatters.formatWind(steeringSpeedKmh, preferences.useMph)}"
                        } else {
                            "Monitoring live NWS Doppler & convective tracks"
                        }
                        Text(
                            text = steeringSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggleStormTracks)
                        .testTag("radar_storm_tracking_card_toggle")
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (showStormTracks) PixelWarmPeach.copy(alpha = 0.18f) else PixelCardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (showStormTracks) PixelWarmPeach.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)
                        )
                    ) {
                        Text(
                            text = if (showStormTracks) "Tracks ON" else "Tracks OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showStormTracks) PixelWarmPeach else Color.White.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (activeFrameOffsetMinutes < 0) {
                val offsetLabel = HistoricalRadarEngine.formatRelativeOffset(activeFrameOffsetMinutes)
                val leadCell = trackedCells.firstOrNull()
                val replaySummaryText = if (leadCell != null) {
                    val replay = HistoricalRadarEngine.computeHistoricalStormReplay(
                        cell = leadCell,
                        frameOffsetMinutes = activeFrameOffsetMinutes,
                        lookbackMinutes = historicalLookbackMinutes,
                        targetLat = targetLat,
                        targetLon = targetLon
                    )
                    "Historical Replay ($offsetLabel) • ${leadCell.label} traveled ~${formatStormDistance(replay.distanceTraveledSinceFrameKm, useImperial)} toward ${WeatherFormatters.windCardinal(leadCell.headingTowardDeg)} since this frame (${formatStormDistance(replay.distanceToTargetAtFrameKm, useImperial)} away then)"
                } else {
                    "Historical Replay ($offsetLabel) • Scrubbing past ${HistoricalRadarEngine.formatRelativeOffset(-historicalLookbackMinutes)} radar archive for storm initiation & evolution"
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF38BDF8).copy(alpha = 0.13f),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("radar_historical_replay_summary_banner")
                ) {
                    Text(
                        text = replaySummaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFBAE6FD),
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            if (trackedCells.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PixelCardElevated.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                        )
                        Text(
                            text = "0 severe or convective storm cells detected within 320 km. Vector cones and arrival ETAs activate automatically when NWS Doppler storm vectors or regional convective cells form.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }
            } else {
                trackedCells.forEach { cell ->
                    val accent = stormSeverityColor(cell.severity, palette)
                    val headingCardinal = WeatherFormatters.windCardinal(cell.headingTowardDeg)
                    val speedStr = WeatherFormatters.formatWind(cell.speedKmh, preferences.useMph)
                    val etaText = formatStormArrivalSummary(cell, useImperial)

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PixelCardElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (cell.arrival.willImpactTarget) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { onInspectCell(cell) }
                            .testTag("radar_storm_summary_row_${cell.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accent.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.75f))
                            ) {
                                Text(
                                    text = cell.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = cell.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StormTrendBadge(trend = cell.trend)
                                }
                                Text(
                                    text = "Moving $headingCardinal @ $speedStr • ${formatStormDistance(cell.arrival.currentDistanceKm, useImperial)} away",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                                val hazardBits = buildList {
                                    cell.tornadoTag?.let { add("Tornado: $it") }
                                    cell.maxHailInches?.let { add("Hail ${String.format(Locale.US, "%.2f\"", it)}") }
                                    cell.maxWindGustKmh?.let { add("Gusts ${WeatherFormatters.formatWind(it, preferences.useMph)}") }
                                    cell.precipRateMmPerHour?.let {
                                        add(String.format(Locale.US, "%.1f mm/h", it))
                                    }
                                    add(cell.sourceLabel)
                                }
                                Text(
                                    text = hazardBits.take(2).joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PixelWarmPeach.copy(alpha = 0.9f),
                                    maxLines = 1
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (cell.arrival.willImpactTarget) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f)
                            ) {
                                Text(
                                    text = etaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cell.arrival.willImpactTarget) accent else Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StormCellDetailSheet(
    cell: TrackedStormCell,
    preferences: UserPreferencesDoc,
    palette: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    onCenterOnCell: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = stormSeverityColor(cell.severity, palette)
    val useImperial = preferences.useMph || preferences.useFahrenheit
    val headingCardinal = WeatherFormatters.windCardinal(cell.headingTowardDeg)
    val fromCardinal = WeatherFormatters.windCardinal(cell.movingFromDeg)
    val speedStr = WeatherFormatters.formatWind(cell.speedKmh, preferences.useMph)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PixelCardBlack,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.22f),
                    border = BorderStroke(1.2.dp, accent)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (cell.severity == StormCellSeverity.TORNADO) Icons.Filled.WarningAmber else Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = cell.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = cell.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StormTrendBadge(trend = cell.trend)
                    }
                    Text(
                        text = "${cell.severity.label} • ${cell.sourceLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                    if (cell.trendReason.isNotBlank()) {
                        Text(
                            text = cell.trendReason,
                            style = MaterialTheme.typography.labelSmall,
                            color = stormTrendColor(cell.trend).copy(alpha = 0.92f)
                        )
                    }
                }
            }

            // Arrival Prediction Banner
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (cell.arrival.willImpactTarget) accent.copy(alpha = 0.18f) else PixelCardElevated,
                border = BorderStroke(
                    1.dp,
                    if (cell.arrival.willImpactTarget) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = if (cell.arrival.willImpactTarget) accent else PixelWarmPeach,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = formatStormArrivalSummary(cell, useImperial),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (cell.arrival.willImpactTarget) accent else Color.White
                        )
                        Text(
                            text = if (cell.arrival.isOverhead) {
                                "Active storm core is currently over your location."
                            } else if (cell.arrival.willImpactTarget) {
                                "Projected track intersects your area within ~${formatStormDistance(cell.arrival.closestApproachKm, useImperial)}."
                            } else {
                                "Current vector keeps main core outside direct impact corridor."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.76f)
                        )
                    }
                }
            }

            // Vector Motion Telemetry Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StormMetricTile(
                    label = "CELL SPEED",
                    value = speedStr,
                    modifier = Modifier.weight(1f)
                )
                StormMetricTile(
                    label = "HEADING",
                    value = "$headingCardinal (${cell.headingTowardDeg}°)",
                    subLabel = "From $fromCardinal",
                    modifier = Modifier.weight(1f)
                )
                StormMetricTile(
                    label = "DISTANCE",
                    value = formatStormDistance(cell.arrival.currentDistanceKm, useImperial),
                    modifier = Modifier.weight(1f)
                )
            }

            // Hazard Badges if present
            val hazards = buildList {
                cell.tornadoTag?.let { add("Tornado: $it") }
                cell.maxHailInches?.let { add("Max Hail: ${String.format(Locale.US, "%.2f in", it)}") }
                cell.maxWindGustKmh?.let { add("Max Gusts: ${WeatherFormatters.formatWind(it, preferences.useMph)}") }
                cell.precipRateMmPerHour?.let { add("Rain Rate: ${String.format(Locale.US, "%.1f mm/h", it)}") }
            }
            if (hazards.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    hazards.forEach { badge ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            // Projected Path Schedule (+15m / +30m / +45m / +60m)
            Text(
                text = "Projected Path & Uncertainty Cone",
                style = MaterialTheme.typography.labelLarge,
                color = PixelWarmPeach,
                fontWeight = FontWeight.SemiBold
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cell.waypoints.forEach { wp ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PixelCardElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Navigation,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "+${wp.offsetMinutes} min • ${formatArrivalClock(cell.observedAtMillis, wp.offsetMinutes)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Cone ±${formatStormDistance(wp.coneRadiusKm, useImperial)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = {
                    onCenterOnCell()
                    onDismiss()
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = PixelWarmSand,
                    contentColor = Color(0xFF1A120A)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("storm_cell_sheet_center_button")
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Center Map on ${cell.label}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun StormMetricTile(
    label: String,
    value: String,
    subLabel: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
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
                color = Color.White.copy(alpha = 0.58f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = PixelWarmPeach.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
        }
    }
}
