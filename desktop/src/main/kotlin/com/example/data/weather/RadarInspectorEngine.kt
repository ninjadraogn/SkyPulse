package com.example.data.weather

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Snapshot computed when the user taps any coordinate on the radar map to inspect
 * active NWS warning polygons, approaching storm cell ETA to the tapped point,
 * and nearby live surface weather telemetry.
 */
data class RadarPinInspection(
    val latitude: Double,
    val longitude: Double,
    val distanceFromUserKm: Double,
    val bearingFromUserDeg: Int,
    val bearingCardinal: String,
    val containingAlerts: List<SevereAlert>,
    val nearestStormCell: TrackedStormCell?,
    val nearestStormDistanceKm: Double?,
    val etaToPinMinutes: Int?,
    val nearestSpatialPoint: SpatialFieldPoint?,
    val spatialPointDistanceKm: Double?
)

/**
 * Pure Kotlin geospatial radar point-inspection engine:
 * - Accurate ray-casting point-in-polygon matching against official NWS warning polygons.
 * - Initial great-circle bearing & distance from the active user location to the tapped pin.
 * - Local ETA projection from the nearest tracked storm cell to the tapped pin.
 * - Nearest regional surface telemetry sampling (temperature, wind, rainfall rate).
 */
object RadarInspectorEngine {

    /**
     * Standard even-odd ray-casting point-in-polygon test on geographic (lat, lon) rings.
     */
    fun isPointInPolygon(lat: Double, lon: Double, ring: List<GeoPoint>): Boolean {
        if (ring.size < 3) return false

        // Fast bounding-box reject
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        for (pt in ring) {
            if (pt.latitude < minLat) minLat = pt.latitude
            if (pt.latitude > maxLat) maxLat = pt.latitude
            if (pt.longitude < minLon) minLon = pt.longitude
            if (pt.longitude > maxLon) maxLon = pt.longitude
        }
        if (lat < minLat || lat > maxLat || lon < minLon || lon > maxLon) return false

        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val yi = ring[i].latitude
            val xi = ring[i].longitude
            val yj = ring[j].latitude
            val xj = ring[j].longitude

            val straddlesLat = (yi > lat) != (yj > lat)
            if (straddlesLat) {
                val intersectLon = (xj - xi) * (lat - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi
                if (lon < intersectLon) {
                    inside = !inside
                }
            }
            j = i
        }
        return inside
    }

    /**
     * Computes initial forward compass bearing (0..359 degrees clockwise from true north)
     * from `(fromLat, fromLon)` to `(toLat, toLon)`.
     */
    fun initialBearingDeg(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double
    ): Int {
        val lat1 = Math.toRadians(fromLat)
        val lat2 = Math.toRadians(toLat)
        val dLon = Math.toRadians(toLon - fromLon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (((deg.roundToInt() % 360) + 360) % 360)
    }

    /**
     * Evaluates everything occurring at a tapped map coordinate `(pinLat, pinLon)`.
     */
    fun inspectLocation(
        pinLat: Double,
        pinLon: Double,
        userLat: Double,
        userLon: Double,
        alerts: List<SevereAlert>,
        stormCells: List<TrackedStormCell>,
        spatialField: List<SpatialFieldPoint>
    ): RadarPinInspection {
        val clampedLat = pinLat.coerceIn(-85.0, 85.0)
        val normalizedLon = ((pinLon + 540.0) % 360.0) - 180.0

        val distFromUser = RadarStationLayerEngine.haversineKm(userLat, userLon, clampedLat, normalizedLon)
        val bearingDeg = initialBearingDeg(userLat, userLon, clampedLat, normalizedLon)
        val bearingCard = WeatherFormatters.windCardinal(bearingDeg)

        val containingAlerts = alerts
            .filter { alert -> alert.polygons.any { ring -> isPointInPolygon(clampedLat, normalizedLon, ring) } }
            .sortedByDescending { it.severity.rank }

        val nearestCellPair = stormCells
            .map { cell ->
                cell to RadarStationLayerEngine.haversineKm(cell.latitude, cell.longitude, clampedLat, normalizedLon)
            }
            .minByOrNull { it.second }

        val nearestCell = nearestCellPair?.first
        val nearestCellDist = nearestCellPair?.second
        val etaToPin = nearestCell?.let { cell ->
            val arrivalAtPin = StormCellTrackerEngine.computeArrivalPrediction(
                cellLat = cell.latitude,
                cellLon = cell.longitude,
                headingTowardDeg = cell.headingTowardDeg,
                speedKmh = cell.speedKmh,
                targetLat = clampedLat,
                targetLon = normalizedLon
            )
            if (arrivalAtPin.isOverhead) 0 else if (arrivalAtPin.willImpactTarget) arrivalAtPin.etaMinutes else null
        }

        val nearestSpatialPair = spatialField
            .map { pt ->
                pt to RadarStationLayerEngine.haversineKm(pt.latitude, pt.longitude, clampedLat, normalizedLon)
            }
            .minByOrNull { it.second }

        return RadarPinInspection(
            latitude = clampedLat,
            longitude = normalizedLon,
            distanceFromUserKm = distFromUser,
            bearingFromUserDeg = bearingDeg,
            bearingCardinal = bearingCard,
            containingAlerts = containingAlerts,
            nearestStormCell = nearestCell,
            nearestStormDistanceKm = nearestCellDist,
            etaToPinMinutes = etaToPin,
            nearestSpatialPoint = nearestSpatialPair?.first,
            spatialPointDistanceKm = nearestSpatialPair?.second
        )
    }
}
