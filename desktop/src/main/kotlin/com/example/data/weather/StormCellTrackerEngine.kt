package com.example.data.weather

import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class StormCellSeverity(val label: String, val rank: Int) {
    TORNADO("Tornado Cell", 4),
    SEVERE("Severe Storm", 3),
    HEAVY_CONVECTIVE("Heavy Storm", 2),
    PRECIP_CELL("Rain Cell", 1)
}

enum class StormCellTrend(val label: String, val compactBadge: String) {
    INTENSIFYING("Intensifying", "▲ Intensifying"),
    STEADY("Steady", "● Steady"),
    WEAKENING("Weakening", "▼ Weakening")
}

data class StormTrackWaypoint(
    val offsetMinutes: Int,
    val latitude: Double,
    val longitude: Double,
    val coneRadiusKm: Double
)

data class StormArrivalPrediction(
    val isOverhead: Boolean,
    val willImpactTarget: Boolean,
    val etaMinutes: Int?,
    val closestApproachKm: Double,
    val currentDistanceKm: Double
)

data class TrackedStormCell(
    val id: String,
    val label: String,
    val title: String,
    val severity: StormCellSeverity,
    val latitude: Double,
    val longitude: Double,
    /** Direction the storm cell is moving TOWARD in degrees clockwise from true north (0..359). */
    val headingTowardDeg: Int,
    /** Direction the storm cell is coming FROM in degrees (meteorological convention, 0..359). */
    val movingFromDeg: Int,
    /** Translation speed in km/h. */
    val speedKmh: Double,
    val sourceLabel: String,
    val maxHailInches: Double? = null,
    val maxWindGustKmh: Double? = null,
    val tornadoTag: String? = null,
    val precipRateMmPerHour: Double? = null,
    val trend: StormCellTrend = StormCellTrend.STEADY,
    val trendReason: String = "Maintaining current motion & core structure",
    val waypoints: List<StormTrackWaypoint>,
    val arrival: StormArrivalPrediction,
    val observedAtMillis: Long = System.currentTimeMillis()
)

data class ParsedNwsStormMotion(
    val movingFromDeg: Int,
    val headingTowardDeg: Int,
    val speedKmh: Double,
    val latitude: Double,
    val longitude: Double
)

/**
 * Pure meteorological vector storm-tracking engine.
 * - Parses official NOAA NWS `eventMotionDescription` Doppler vectors.
 * - Projects great-circle +15m / +30m / +45m / +60m future positions & expanding cone radii.
 * - Calculates vector closest-approach ETA and impact likelihood for the user's location.
 */
object StormCellTrackerEngine {
    private const val EARTH_RADIUS_KM = 6371.0
    private const val KNOTS_TO_KMH = 1.852
    val FORECAST_OFFSETS_MINUTES = listOf(15, 30, 45, 60)

    // Matches NWS CAP format: "...209DEG...35KT...31.6,-92.19" (supports multiple lat,lon pairs)
    private val NWS_MOTION_REGEX = Regex(
        pattern = """(\d{1,3})\s*DEG\.\.\.(\d{1,3})\s*KT\.\.\.(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)""",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Parses an official NWS `eventMotionDescription` string into validated storm motion parameters.
     * Note: NWS reports the bearing FROM which the storm is moving; headingTowardDeg adds 180 deg.
     */
    fun parseNwsEventMotion(raw: String?): ParsedNwsStormMotion? {
        if (raw.isNullOrBlank()) return null
        val match = NWS_MOTION_REGEX.find(raw) ?: return null
        val fromDeg = match.groupValues[1].toIntOrNull()?.let { ((it % 360) + 360) % 360 } ?: return null
        val speedKt = match.groupValues[2].toDoubleOrNull() ?: return null
        val lat = match.groupValues[3].toDoubleOrNull() ?: return null
        val lon = match.groupValues[4].toDoubleOrNull() ?: return null

        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        if (speedKt < 0.0 || speedKt > 180.0) return null

        val headingDeg = (fromDeg + 180) % 360
        return ParsedNwsStormMotion(
            movingFromDeg = fromDeg,
            headingTowardDeg = headingDeg,
            speedKmh = speedKt * KNOTS_TO_KMH,
            latitude = lat,
            longitude = lon
        )
    }

    /**
     * Spherical Earth geodesic forward projection: moves [distanceKm] from (latDeg, lonDeg)
     * along [bearingTowardDeg] (0 = North, 90 = East, 180 = South, 270 = West).
     */
    fun projectPoint(
        latDeg: Double,
        lonDeg: Double,
        bearingTowardDeg: Double,
        distanceKm: Double
    ): Pair<Double, Double> {
        if (distanceKm <= 0.001) return latDeg to lonDeg
        val angularDist = distanceKm / EARTH_RADIUS_KM
        val bearingRad = Math.toRadians(bearingTowardDeg)
        val lat1 = Math.toRadians(latDeg)
        val lon1 = Math.toRadians(lonDeg)

        val sinLat2 = sin(lat1) * cos(angularDist) + cos(lat1) * sin(angularDist) * cos(bearingRad)
        val lat2 = asin(sinLat2.coerceIn(-1.0, 1.0))
        val y = sin(bearingRad) * sin(angularDist) * cos(lat1)
        val x = cos(angularDist) - sin(lat1) * sin(lat2)
        val lon2 = lon1 + atan2(y, x)

        val normLonDeg = ((Math.toDegrees(lon2) + 540.0) % 360.0) - 180.0
        return Math.toDegrees(lat2).coerceIn(-85.0, 85.0) to normLonDeg
    }

    /**
     * Builds +15m, +30m, +45m, +60m predicted storm waypoints with an expanding uncertainty cone.
     */
    fun projectTrackWaypoints(
        originLat: Double,
        originLon: Double,
        headingTowardDeg: Int,
        speedKmh: Double,
        baseRadiusKm: Double = 5.0
    ): List<StormTrackWaypoint> {
        val clampedSpeed = speedKmh.coerceIn(0.0, 180.0)
        return FORECAST_OFFSETS_MINUTES.map { mins ->
            val distKm = clampedSpeed * (mins / 60.0)
            val (pLat, pLon) = projectPoint(originLat, originLon, headingTowardDeg.toDouble(), distKm)
            // Cone widens realistically with forecast horizon and storm speed uncertainty (~12 deg half-angle)
            val coneRadiusKm = (baseRadiusKm + (mins * 0.24) + (distKm * 0.14)).coerceIn(5.0, 48.0)
            StormTrackWaypoint(
                offsetMinutes = mins,
                latitude = pLat,
                longitude = pLon,
                coneRadiusKm = coneRadiusKm
            )
        }
    }

    /**
     * Computes closest-approach distance and predicted arrival time (ETA) to the user's location
     * using local tangent-plane vector projection.
     */
    fun computeArrivalPrediction(
        cellLat: Double,
        cellLon: Double,
        headingTowardDeg: Int,
        speedKmh: Double,
        targetLat: Double,
        targetLon: Double,
        baseRadiusKm: Double = 6.0
    ): StormArrivalPrediction {
        val currentDistKm = RadarStationLayerEngine.haversineKm(cellLat, cellLon, targetLat, targetLon)
        if (currentDistKm <= 8.0) {
            return StormArrivalPrediction(
                isOverhead = true,
                willImpactTarget = true,
                etaMinutes = 0,
                closestApproachKm = currentDistKm,
                currentDistanceKm = currentDistKm
            )
        }

        if (speedKmh < 3.0) {
            return StormArrivalPrediction(
                isOverhead = false,
                willImpactTarget = false,
                etaMinutes = null,
                closestApproachKm = currentDistKm,
                currentDistanceKm = currentDistKm
            )
        }

        // Local tangent-plane coordinates in km (East = +X, North = +Y)
        val midLatRad = Math.toRadians((cellLat + targetLat) / 2.0)
        val relX = (targetLon - cellLon) * 111.320 * cos(midLatRad)
        val relY = (targetLat - cellLat) * 110.574

        val headingRad = Math.toRadians(headingTowardDeg.toDouble())
        val velX = speedKmh * sin(headingRad) // km/h East
        val velY = speedKmh * cos(headingRad) // km/h North
        val speedSq = velX * velX + velY * velY

        val tHoursRaw = (relX * velX + relY * velY) / speedSq
        if (tHoursRaw <= 0.0) {
            // Cell is moving away from target
            return StormArrivalPrediction(
                isOverhead = false,
                willImpactTarget = false,
                etaMinutes = null,
                closestApproachKm = currentDistKm,
                currentDistanceKm = currentDistKm
            )
        }

        val tHoursClamped = tHoursRaw.coerceIn(0.0, 2.0)
        val closestX = relX - velX * tHoursClamped
        val closestY = relY - velY * tHoursClamped
        val missDistKm = hypot(closestX, closestY)

        val etaMinutes = (tHoursRaw * 60.0).roundToInt().coerceAtLeast(1)
        val travelDistKm = speedKmh * (etaMinutes / 60.0)
        val interceptRadiusKm = (baseRadiusKm + (etaMinutes * 0.24) + (travelDistKm * 0.14)).coerceIn(8.0, 38.0)

        val willImpact = etaMinutes in 1..90 && missDistKm <= interceptRadiusKm
        return StormArrivalPrediction(
            isOverhead = false,
            willImpactTarget = willImpact,
            etaMinutes = if (willImpact) etaMinutes else null,
            closestApproachKm = missDistKm,
            currentDistanceKm = currentDistKm
        )
    }

    /**
     * Synthesizes a deduplicated, severity-ranked list of tracked storm cells from:
     * 1. Official NWS alerts carrying Doppler `eventMotionDescription` or severe storm polygons.
     * 2. Active convective/rain cells observed in the regional spatial telemetry field.
     */
    fun buildTrackedStormCells(
        targetLocation: GeoLocation,
        alerts: List<SevereAlert>,
        spatialField: List<SpatialFieldPoint>,
        consensusWindFromDeg: Int,
        consensusWindSpeedKmh: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): List<TrackedStormCell> {
        val cells = mutableListOf<TrackedStormCell>()
        val fallbackFromDeg = ((consensusWindFromDeg % 360) + 360) % 360
        val fallbackHeadingDeg = (fallbackFromDeg + 180) % 360
        val fallbackSteeringKmh = (consensusWindSpeedKmh * 1.25).coerceIn(16.0, 95.0)

        // 1. Official NWS severe alerts (with official Doppler motion vectors or polygon centroids)
        var severeIdx = 1
        alerts.forEach { alert ->
            val motion = alert.stormMotion
            val lowerEvent = alert.event.lowercase(Locale.US)
            val isStormAlert = lowerEvent.contains("tornado") ||
                lowerEvent.contains("thunderstorm") ||
                lowerEvent.contains("squall") ||
                lowerEvent.contains("marine") ||
                lowerEvent.contains("hail") ||
                lowerEvent.contains("flash flood") ||
                motion != null

            if (!isStormAlert) return@forEach

            val origin = when {
                motion != null -> motion.latitude to motion.longitude
                alert.polygons.isNotEmpty() -> polygonCentroid(alert.polygons.first())
                else -> null
            } ?: return@forEach

            val distKm = RadarStationLayerEngine.haversineKm(
                targetLocation.latitude,
                targetLocation.longitude,
                origin.first,
                origin.second
            )
            if (distKm > 320.0) return@forEach

            val severity = when {
                lowerEvent.contains("tornado") -> StormCellSeverity.TORNADO
                alert.severity == AlertSeverity.EXTREME || lowerEvent.contains("severe thunderstorm") -> StormCellSeverity.SEVERE
                else -> StormCellSeverity.HEAVY_CONVECTIVE
            }

            val fromDeg = motion?.movingFromDeg ?: fallbackFromDeg
            val headingDeg = motion?.headingTowardDeg ?: fallbackHeadingDeg
            val speedKmh = motion?.speedKmh ?: fallbackSteeringKmh
            val labelPrefix = if (severity == StormCellSeverity.TORNADO) "TOR" else "S"
            val cellLabel = "$labelPrefix$severeIdx"
            severeIdx++

            val waypoints = projectTrackWaypoints(
                originLat = origin.first,
                originLon = origin.second,
                headingTowardDeg = headingDeg,
                speedKmh = speedKmh,
                baseRadiusKm = if (severity == StormCellSeverity.TORNADO) 4.5 else 6.5
            )
            val arrival = computeArrivalPrediction(
                cellLat = origin.first,
                cellLon = origin.second,
                headingTowardDeg = headingDeg,
                speedKmh = speedKmh,
                targetLat = targetLocation.latitude,
                targetLon = targetLocation.longitude,
                baseRadiusKm = if (severity == StormCellSeverity.TORNADO) 5.5 else 7.5
            )

            val (trend, trendReason) = classifyCellTrend(
                severity = severity,
                alert = alert,
                precipRateMmPerHour = null,
                windGustKmh = alert.maxWindGustKmh
            )

            cells.add(
                TrackedStormCell(
                    id = "nws_cell_${alert.id.hashCode()}",
                    label = cellLabel,
                    title = alert.event,
                    severity = severity,
                    latitude = origin.first,
                    longitude = origin.second,
                    headingTowardDeg = headingDeg,
                    movingFromDeg = fromDeg,
                    speedKmh = speedKmh,
                    sourceLabel = if (motion != null) "NWS Doppler Motion" else "NWS Warning Polygon",
                    maxHailInches = alert.maxHailInches,
                    maxWindGustKmh = alert.maxWindGustKmh,
                    tornadoTag = alert.tornadoTag,
                    trend = trend,
                    trendReason = trendReason,
                    waypoints = waypoints,
                    arrival = arrival,
                    observedAtMillis = nowMillis
                )
            )
        }

        // 2. Live regional convective / precipitation cells from real-time Open-Meteo spatial field
        var rainIdx = 1
        spatialField.forEach { pt ->
            val isThunder = pt.weatherCode in setOf(95, 96, 99)
            val isHeavyRain = pt.precipRateMmPerHour >= 2.5 || pt.weatherCode in setOf(65, 81, 82)
            val isActiveShower = pt.precipRateMmPerHour >= 0.4 || pt.weatherCode in setOf(55, 61, 63, 80)
            if (!isThunder && !isHeavyRain && !isActiveShower) return@forEach

            // Skip if an NWS Doppler cell is already tracked within 28 km of this point
            val duplicatesNws = cells.any {
                RadarStationLayerEngine.haversineKm(it.latitude, it.longitude, pt.latitude, pt.longitude) < 28.0
            }
            if (duplicatesNws) return@forEach

            val severity = when {
                isThunder -> StormCellSeverity.SEVERE
                isHeavyRain -> StormCellSeverity.HEAVY_CONVECTIVE
                else -> StormCellSeverity.PRECIP_CELL
            }
            val fromDeg = ((pt.windDirectionDeg % 360) + 360) % 360
            val headingDeg = (fromDeg + 180) % 360
            val steeringSpeedKmh = (pt.windSpeedKmh * 1.25).coerceIn(14.0, 110.0)
            val label = if (isThunder) "C$rainIdx" else "R$rainIdx"
            rainIdx++

            val waypoints = projectTrackWaypoints(
                originLat = pt.latitude,
                originLon = pt.longitude,
                headingTowardDeg = headingDeg,
                speedKmh = steeringSpeedKmh,
                baseRadiusKm = 6.0
            )
            val arrival = computeArrivalPrediction(
                cellLat = pt.latitude,
                cellLon = pt.longitude,
                headingTowardDeg = headingDeg,
                speedKmh = steeringSpeedKmh,
                targetLat = targetLocation.latitude,
                targetLon = targetLocation.longitude,
                baseRadiusKm = 7.0
            )

            val (fieldTrend, fieldTrendReason) = classifyCellTrend(
                severity = severity,
                alert = null,
                precipRateMmPerHour = pt.precipRateMmPerHour,
                windGustKmh = pt.windGustKmh.takeIf { it >= 35.0 }
            )

            cells.add(
                TrackedStormCell(
                    id = "field_cell_${pt.label}",
                    label = label,
                    title = when {
                        isThunder -> "Convective Thunderstorm Cell (${pt.label})"
                        isHeavyRain -> "Heavy Rain Core (${pt.label})"
                        else -> "Moving Rain Cell (${pt.label})"
                    },
                    severity = severity,
                    latitude = pt.latitude,
                    longitude = pt.longitude,
                    headingTowardDeg = headingDeg,
                    movingFromDeg = fromDeg,
                    speedKmh = steeringSpeedKmh,
                    sourceLabel = "Live Steering Flow",
                    maxWindGustKmh = pt.windGustKmh.takeIf { it >= 35.0 },
                    precipRateMmPerHour = pt.precipRateMmPerHour.takeIf { it > 0.0 },
                    trend = fieldTrend,
                    trendReason = fieldTrendReason,
                    waypoints = waypoints,
                    arrival = arrival,
                    observedAtMillis = nowMillis
                )
            )
        }

        return cells
            .sortedWith(
                compareByDescending<TrackedStormCell> { it.severity.rank }
                    .thenByDescending { it.arrival.willImpactTarget }
                    .thenBy { it.arrival.etaMinutes ?: Int.MAX_VALUE }
                    .thenBy { it.arrival.currentDistanceKm }
            )
            .take(6)
    }

    private fun polygonCentroid(ring: List<GeoPoint>): Pair<Double, Double>? {
        if (ring.isEmpty()) return null
        val avgLat = ring.map { it.latitude }.average()
        val avgLon = ring.map { it.longitude }.average()
        if (avgLat.isNaN() || avgLon.isNaN()) return null
        return avgLat to avgLon
    }

    /**
     * Generates a closed cone polygon (list of lat/lon pairs) sweeping smoothly from the cell origin
     * along both flanks of the predicted waypoints to draw a meteorological storm track cone.
     */
    fun buildForecastConePolygon(cell: TrackedStormCell): List<Pair<Double, Double>> {
        if (cell.waypoints.isEmpty()) return emptyList()
        val leftBearing = (cell.headingTowardDeg - 90 + 360) % 360
        val rightBearing = (cell.headingTowardDeg + 90) % 360
        val originHalfWidthKm = 3.5

        val leftEdge = mutableListOf<Pair<Double, Double>>()
        val rightEdge = mutableListOf<Pair<Double, Double>>()

        leftEdge.add(projectPoint(cell.latitude, cell.longitude, leftBearing.toDouble(), originHalfWidthKm))
        rightEdge.add(projectPoint(cell.latitude, cell.longitude, rightBearing.toDouble(), originHalfWidthKm))

        cell.waypoints.forEach { wp ->
            leftEdge.add(projectPoint(wp.latitude, wp.longitude, leftBearing.toDouble(), wp.coneRadiusKm))
            rightEdge.add(projectPoint(wp.latitude, wp.longitude, rightBearing.toDouble(), wp.coneRadiusKm))
        }

        // Round the leading tip of the cone slightly past the final waypoint
        val lastWp = cell.waypoints.last()
        val tip = projectPoint(
            lastWp.latitude,
            lastWp.longitude,
            cell.headingTowardDeg.toDouble(),
            lastWp.coneRadiusKm * 0.45
        )
        return leftEdge + listOf(tip) + rightEdge.reversed()
    }

    /**
     * Classifies storm cell intensification trend (`Intensifying`, `Steady`, `Weakening`)
     * from official NWS alert bulletin text/parameters and live convective core telemetry.
     */
    fun classifyCellTrend(
        severity: StormCellSeverity,
        alert: SevereAlert? = null,
        precipRateMmPerHour: Double? = null,
        windGustKmh: Double? = null
    ): Pair<StormCellTrend, String> {
        val text = buildString {
            alert?.headline?.let { append(it).append(' ') }
            alert?.description?.let { append(it).append(' ') }
            alert?.tornadoTag?.let { append(it).append(' ') }
        }.lowercase(Locale.US)

        val weakeningKeywords = listOf("weakening", "dissipating", "diminishing", "decreasing", "subsiding")
        val intensifyingKeywords = listOf(
            "intensifying", "strengthening", "rapidly developing", "confirmed",
            "observed", "considerable", "catastrophic", "destructive", "life threatening"
        )

        if (weakeningKeywords.any { text.contains(it) }) {
            return StormCellTrend.WEAKENING to "NWS bulletin indicates storm core is weakening"
        }

        val tornadoTagLower = alert?.tornadoTag?.lowercase(Locale.US).orEmpty()
        if (severity == StormCellSeverity.TORNADO ||
            tornadoTagLower.contains("observed") ||
            tornadoTagLower.contains("considerable")
        ) {
            return StormCellTrend.INTENSIFYING to "Active rotation / tornado threat intensifying"
        }

        if (intensifyingKeywords.any { text.contains(it) }) {
            return StormCellTrend.INTENSIFYING to "NWS reports strengthening storm structure"
        }

        val hail = alert?.maxHailInches ?: 0.0
        val gust = maxOf(alert?.maxWindGustKmh ?: 0.0, windGustKmh ?: 0.0)
        val precip = precipRateMmPerHour ?: 0.0

        return when {
            hail >= 1.25 || gust >= 96.0 ->
                StormCellTrend.INTENSIFYING to "High-energy severe hail/wind core"
            precip >= 7.5 ->
                StormCellTrend.INTENSIFYING to "Heavy convective rainfall core (${String.format(Locale.US, "%.1f", precip)} mm/h)"
            severity == StormCellSeverity.PRECIP_CELL && precip in 0.01..1.0 && gust < 35.0 ->
                StormCellTrend.WEAKENING to "Light trailing shower echo"
            else ->
                StormCellTrend.STEADY to "Maintaining steady track & intensity"
        }
    }
}
