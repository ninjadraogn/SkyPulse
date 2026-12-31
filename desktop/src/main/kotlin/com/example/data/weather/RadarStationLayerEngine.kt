package com.example.data.weather

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Physical WSR-88D / NEXRAD Doppler radar station discovered from NOAA NWS.
 */
data class RadarStationInfo(
    val id: String,
    val name: String,
    val stationType: String = "WSR-88D",
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double = 0.0,
    val isPrimary: Boolean = false
) {
    val iemSiteCode: String
        get() = RadarStationLayerEngine.toIemRidgeSiteCode(id) ?: id
}

/**
 * Official NEXRAD Level-III single-station radar products served via IEM RIDGE HTTPS TMS.
 */
enum class RadarStationProduct(
    val code: String,
    val shortLabel: String,
    val subtitle: String,
    val unitLabel: String
) {
    SUPER_RES_REFLECTIVITY(
        code = "N0B",
        shortLabel = "Super-Res Refl",
        subtitle = "0.25 km high-res base reflectivity",
        unitLabel = "dBZ"
    ),
    BASE_REFLECTIVITY(
        code = "N0Q",
        shortLabel = "Base Refl",
        subtitle = "1 km standard base reflectivity",
        unitLabel = "dBZ"
    ),
    BASE_VELOCITY(
        code = "N0G",
        shortLabel = "Base Velocity",
        subtitle = "Inbound & outbound wind velocity",
        unitLabel = "kt"
    ),
    STORM_REL_VELOCITY(
        code = "N0S",
        shortLabel = "Storm-Rel Vel",
        subtitle = "Rotation & mesocyclone detection",
        unitLabel = "kt"
    ),
    CORRELATION_COEFF(
        code = "N0C",
        shortLabel = "Dual-Pol CC",
        subtitle = "Hail, rain/snow line & debris",
        unitLabel = "CC"
    )
}

/**
 * Pure, security-hardened engine for multi-station NEXRAD Doppler radar selection
 * and HTTPS RIDGE tile URL construction.
 */
object RadarStationLayerEngine {
    const val MAX_SELECTED_RADAR_STATIONS = 4
    private const val IEM_RIDGE_TILE_BASE = "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0"
    private val VALID_SITE_REGEX = Regex("^[A-Z0-9]{3,4}$")

    /**
     * Converts a 3- or 4-character NWS radar ID into the IEM RIDGE site identifier.
     * CONUS WSR-88D stations beginning with 'K' use their 3-letter suffix (e.g. KMUX -> MUX),
     * while non-CONUS stations (e.g. TJUA, PHMO, PAHG) keep their full 4-character ID.
     * Returns null if the input fails strict alphanumeric allowlist validation.
     */
    fun toIemRidgeSiteCode(stationId: String): String? {
        val clean = stationId.trim().uppercase(Locale.US)
        if (!VALID_SITE_REGEX.matches(clean)) return null
        return if (clean.length == 4 && clean.startsWith("K")) {
            clean.substring(1)
        } else {
            clean
        }
    }

    /**
     * Builds a validated HTTPS single-station radar tile URL for the given station, product, and XYZ tile.
     * Returns null if the station ID or tile coordinates are invalid.
     */
    fun buildSingleStationTileUrl(
        stationId: String,
        product: RadarStationProduct,
        z: Int,
        x: Int,
        y: Int
    ): String? {
        val siteCode = toIemRidgeSiteCode(stationId) ?: return null
        if (z !in 0..14) return null
        val maxTiles = 1 shl z
        if (x !in 0 until maxTiles || y !in 0 until maxTiles) return null
        return "$IEM_RIDGE_TILE_BASE/ridge::$siteCode-${product.code}-0/$z/$x/$y.png"
    }

    /**
     * Filters and sorts nearby WSR-88D radar stations around the target coordinates,
     * placing the official NWS primary station first followed by nearest neighbors.
     */
    fun selectNearbyRadarStations(
        targetLat: Double,
        targetLon: Double,
        allStations: List<RadarStationInfo>,
        primaryStationId: String?,
        maxRadiusKm: Double = 450.0,
        limit: Int = 8
    ): List<RadarStationInfo> {
        val normalizedPrimary = primaryStationId?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
        return allStations
            .asSequence()
            .filter { toIemRidgeSiteCode(it.id) != null }
            .map { st ->
                val dist = haversineKm(targetLat, targetLon, st.latitude, st.longitude)
                val isPrimary = normalizedPrimary != null && st.id.equals(normalizedPrimary, ignoreCase = true)
                st.copy(distanceKm = dist, isPrimary = isPrimary)
            }
            .filter { it.isPrimary || it.distanceKm <= maxRadiusKm }
            .sortedWith(
                compareByDescending<RadarStationInfo> { it.isPrimary }
                    .thenBy { it.distanceKm }
            )
            .distinctBy { it.id.uppercase(Locale.US) }
            .take(limit)
            .toList()
    }

    /**
     * Toggles a radar station ID in the active multi-station overlay list, enforcing a smooth
     * cap (default 4 concurrent stations) to keep tile decoding fast and crisp on mobile.
     */
    fun toggleStationSelection(
        currentSelectedIds: List<String>,
        stationId: String,
        maxSelected: Int = MAX_SELECTED_RADAR_STATIONS
    ): List<String> {
        val normalized = stationId.trim().uppercase(Locale.US)
        if (toIemRidgeSiteCode(normalized) == null) return currentSelectedIds
        val existingIndex = currentSelectedIds.indexOfFirst { it.equals(normalized, ignoreCase = true) }
        return if (existingIndex >= 0) {
            currentSelectedIds.filterIndexed { idx, _ -> idx != existingIndex }
        } else {
            val capped = if (currentSelectedIds.size >= maxSelected) {
                currentSelectedIds.drop(currentSelectedIds.size - maxSelected + 1)
            } else {
                currentSelectedIds
            }
            capped + normalized
        }
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return r * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }
}
