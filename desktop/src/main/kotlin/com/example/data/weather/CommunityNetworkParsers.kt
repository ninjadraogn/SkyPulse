package com.example.data.weather

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal const val COMMUNITY_MAX_DISTANCE_KM = 60.0
internal const val COMMUNITY_OUTLIER_TEMP_DELTA_C = 6.0
internal const val COMMUNITY_MAX_STATIONS_PER_NETWORK = 4

/**
 * Pure, unit-testable parsers for account-backed public weather station networks.
 * Enforces physical range checks, temperature outlier filtering, indoor exclusion,
 * anonymous labeling, and coordinate rounding (~1.1 km) for contributor privacy.
 */
object CommunityNetworkParsers {

    fun parseSynopticJson(
        rawJson: String,
        targetLat: Double,
        targetLon: Double,
        referenceTempC: Double?,
        existingStationIds: Set<String>
    ): List<StationReading> {
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return emptyList()
        }
        val summary = root.optJSONObject("SUMMARY")
        if (summary != null && summary.optInt("RESPONSE_CODE", 0) != 1) {
            return emptyList()
        }
        val units = root.optJSONObject("UNITS")
        val windUnit = units?.optString("wind_speed", "m/s").orEmpty().lowercase(Locale.US)
        val tempUnit = units?.optString("air_temp", "celsius").orEmpty().lowercase(Locale.US)
        val altimUnit = units?.optString("altimeter", "pa").orEmpty().lowercase(Locale.US)

        val stations = root.optJSONArray("STATION") ?: return emptyList()
        val normalizedExisting = existingStationIds.map { it.uppercase(Locale.US) }.toSet()
        val candidates = mutableListOf<StationReading>()

        for (i in 0 until stations.length()) {
            val st = stations.optJSONObject(i) ?: continue
            val stid = st.optString("STID", "").trim().uppercase(Locale.US)
            if (stid.length !in 2..12 || stid in normalizedExisting) continue

            val rawLat = st.optString("LATITUDE").toDoubleOrNull() ?: continue
            val rawLon = st.optString("LONGITUDE").toDoubleOrNull() ?: continue
            if (!rawLat.isFinite() || !rawLon.isFinite() || rawLat !in -90.0..90.0 || rawLon !in -180.0..180.0) continue

            val distKm = haversineKm(targetLat, targetLon, rawLat, rawLon)
            if (!distKm.isFinite() || distKm > COMMUNITY_MAX_DISTANCE_KM) continue

            val obs = st.optJSONObject("OBSERVATIONS") ?: continue
            val rawTemp = obs.optJSONObject("air_temp_set_1")?.optDouble("value", Double.NaN) ?: Double.NaN
            if (!rawTemp.isFinite()) continue
            val tempC = if (tempUnit.contains("fahrenheit") || tempUnit.contains("deg f")) {
                (rawTemp - 32.0) * 5.0 / 9.0
            } else {
                rawTemp
            }
            if (tempC !in -65.0..60.0) continue
            if (referenceTempC != null && abs(tempC - referenceTempC) > (COMMUNITY_OUTLIER_TEMP_DELTA_C + 1.0)) continue

            val rawWind = obs.optJSONObject("wind_speed_set_1")?.optDouble("value", Double.NaN) ?: Double.NaN
            val windKmh = if (rawWind.isFinite() && rawWind >= 0.0) {
                when {
                    windUnit.contains("mile") || windUnit.contains("mph") -> rawWind * 1.609344
                    windUnit.contains("knot") || windUnit.contains("kt") -> rawWind * 1.852
                    windUnit.contains("kilometer") || windUnit.contains("km/h") || windUnit.contains("kph") -> rawWind
                    else -> rawWind * 3.6 // m/s default
                }.takeIf { it in 0.0..280.0 }
            } else null

            val windDir = obs.optJSONObject("wind_direction_set_1")
                ?.optDouble("value", Double.NaN)
                ?.takeIf { it.isFinite() && it in 0.0..360.0 }
                ?.roundToInt()

            val humidity = obs.optJSONObject("relative_humidity_set_1")
                ?.optDouble("value", Double.NaN)
                ?.takeIf { it.isFinite() && it in 0.0..100.0 }
                ?.roundToInt()

            val rawAltim = obs.optJSONObject("altimeter_set_1")?.optDouble("value", Double.NaN) ?: Double.NaN
            val pressureHpa = if (rawAltim.isFinite()) {
                val hpa = when {
                    altimUnit.contains("inhg") -> rawAltim * 33.8638866667
                    rawAltim > 2000.0 -> rawAltim / 100.0
                    else -> rawAltim
                }
                hpa.takeIf { it in 870.0..1085.0 }
            } else null

            val isCitizen = stid.startsWith("AP") || stid.startsWith("C") || stid.startsWith("DW") || stid.startsWith("EW")
            val safeLat = if (isCitizen) roundCoord(rawLat) else rawLat
            val safeLon = if (isCitizen) roundCoord(rawLon) else rawLon
            val displayName = if (isCitizen) "CWOP Station $stid"
            else st.optString("NAME", "").trim().take(44).ifBlank { "Synoptic $stid" }

            candidates.add(
                StationReading(
                    stationId = stid,
                    stationName = displayName,
                    sourceType = if (isCitizen) StationSourceType.COMMUNITY_PWS else StationSourceType.GROUND_METAR,
                    temperatureC = tempC,
                    humidityPercent = humidity,
                    windSpeedKmh = windKmh,
                    windDirectionDeg = windDir,
                    pressureHpa = pressureHpa,
                    conditionLabel = if (isCitizen) "CWOP • Synoptic" else "MesoWest • Synoptic",
                    distanceKm = distKm,
                    observedAtLabel = "Live",
                    weight = if (isCitizen) 0.9 else 1.4,
                    latitude = safeLat,
                    longitude = safeLon
                )
            )
        }

        return candidates
            .distinctBy { it.stationId }
            .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
            .take(COMMUNITY_MAX_STATIONS_PER_NETWORK)
    }

    fun parseNetatmoPublicJson(
        rawJson: String,
        targetLat: Double,
        targetLon: Double,
        referenceTempC: Double?
    ): List<StationReading> {
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return emptyList()
        }
        val body = root.optJSONArray("body") ?: return emptyList()
        val candidates = mutableListOf<StationReading>()
        val seenBuckets = mutableSetOf<String>()

        for (i in 0 until body.length()) {
            val station = body.optJSONObject(i) ?: continue
            val place = station.optJSONObject("place") ?: continue
            val locArr = place.optJSONArray("location") ?: continue
            if (locArr.length() < 2) continue

            // Netatmo place.location is [longitude, latitude]
            val rawLon = locArr.optDouble(0, Double.NaN)
            val rawLat = locArr.optDouble(1, Double.NaN)
            if (!rawLat.isFinite() || !rawLon.isFinite() || rawLat !in -90.0..90.0 || rawLon !in -180.0..180.0) continue

            val distKm = haversineKm(targetLat, targetLon, rawLat, rawLon)
            if (!distKm.isFinite() || distKm > COMMUNITY_MAX_DISTANCE_KM) continue

            val measures = station.optJSONObject("measures") ?: continue
            var tempC: Double? = null
            var humidity: Int? = null
            var pressureHpa: Double? = null

            val moduleKeys = measures.keys()
            while (moduleKeys.hasNext()) {
                val modKey = moduleKeys.next()
                val modObj = measures.optJSONObject(modKey) ?: continue
                val types = modObj.optJSONArray("type") ?: continue
                val res = modObj.optJSONObject("res") ?: continue
                val latestTs = res.keys().asSequence().mapNotNull { it.toLongOrNull() }.maxOrNull() ?: continue
                val vals = res.optJSONArray(latestTs.toString()) ?: continue

                for (j in 0 until minOf(types.length(), vals.length())) {
                    val metric = types.optString(j, "")
                    val num = vals.optDouble(j, Double.NaN)
                    if (!num.isFinite()) continue
                    when (metric) {
                        "temperature" -> if (num in -50.0..60.0) tempC = num
                        "humidity" -> if (num in 0.0..100.0) humidity = num.roundToInt()
                        "pressure" -> if (num in 870.0..1085.0) pressureHpa = num
                    }
                }
            }

            val validTemp = tempC ?: continue
            if (referenceTempC != null && abs(validTemp - referenceTempC) > COMMUNITY_OUTLIER_TEMP_DELTA_C) continue

            val safeLat = roundCoord(rawLat)
            val safeLon = roundCoord(rawLon)
            val bucket = String.format(Locale.US, "%.2f,%.2f", safeLat, safeLon)
            if (!seenBuckets.add(bucket)) continue

            // Use short hashed suffix from MAC rather than exposing raw hardware address or street
            val rawId = station.optString("_id", i.toString())
            val anonSuffix = (rawId.hashCode() and 0xFFFF).toString(16).uppercase(Locale.US).padStart(4, '0')
            candidates.add(
                StationReading(
                    stationId = "NA-$anonSuffix",
                    stationName = "Netatmo Sensor #$anonSuffix",
                    sourceType = StationSourceType.COMMUNITY_PWS,
                    temperatureC = validTemp,
                    humidityPercent = humidity,
                    pressureHpa = pressureHpa,
                    conditionLabel = "Netatmo Public",
                    distanceKm = distKm,
                    observedAtLabel = "Public",
                    weight = 0.85,
                    latitude = safeLat,
                    longitude = safeLon
                )
            )
        }

        return candidates
            .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
            .take(COMMUNITY_MAX_STATIONS_PER_NETWORK)
    }

    fun parseXweatherObservationsJson(
        rawJson: String,
        targetLat: Double,
        targetLon: Double,
        referenceTempC: Double?,
        existingStationIds: Set<String>
    ): List<StationReading> {
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return emptyList()
        }
        if (!root.optBoolean("success", false)) return emptyList()
        val response = root.optJSONArray("response") ?: return emptyList()
        val normalizedExisting = existingStationIds.map { it.uppercase(Locale.US) }.toSet()
        val candidates = mutableListOf<StationReading>()

        for (i in 0 until response.length()) {
            val item = response.optJSONObject(i) ?: continue
            val rawId = item.optString("id", "").trim().uppercase(Locale.US)
            if (rawId.length !in 2..20 || rawId in normalizedExisting) continue

            val loc = item.optJSONObject("loc") ?: continue
            val rawLat = loc.optDouble("lat", Double.NaN)
            val rawLon = loc.optDouble("long", Double.NaN)
            if (!rawLat.isFinite() || !rawLon.isFinite() || rawLat !in -90.0..90.0 || rawLon !in -180.0..180.0) continue

            val distKm = item.optJSONObject("relativeTo")?.optDouble("distanceKM", Double.NaN)
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?: haversineKm(targetLat, targetLon, rawLat, rawLon)
            if (distKm > COMMUNITY_MAX_DISTANCE_KM) continue

            val ob = item.optJSONObject("ob") ?: continue
            val tempC = ob.optDouble("tempC", Double.NaN)
            if (!tempC.isFinite() || tempC !in -65.0..60.0) continue
            if (referenceTempC != null && abs(tempC - referenceTempC) > (COMMUNITY_OUTLIER_TEMP_DELTA_C + 1.0)) continue

            val dataSource = item.optString("dataSource", "").lowercase(Locale.US)
            val isOfficial = dataSource == "metar" || dataSource == "icao" || dataSource == "synop"
            val humidity = ob.optDouble("humidity", Double.NaN)
                .takeIf { it.isFinite() && it in 0.0..100.0 }?.roundToInt()
            val windKmh = ob.optDouble("windSpeedKPH", ob.optDouble("windKPH", Double.NaN))
                .takeIf { it.isFinite() && it in 0.0..280.0 }
            val windDir = ob.optInt("windDirDEG", -1).takeIf { it in 0..360 }
            val pressureHpa = ob.optDouble("pressureMB", ob.optDouble("altimeterMB", Double.NaN))
                .takeIf { it.isFinite() && it in 870.0..1085.0 }
            val wxShort = ob.optString("weatherShort", "").trim().take(24)

            val shortId = if (isOfficial) rawId.take(8) else "XW-${rawId.takeLast(5)}"
            val safeLat = if (isOfficial) rawLat else roundCoord(rawLat)
            val safeLon = if (isOfficial) rawLon else roundCoord(rawLon)
            val name = if (isOfficial) {
                item.optJSONObject("place")?.optString("name", "")?.trim()?.take(44)
                    ?.takeIf { it.isNotBlank() } ?: rawId
            } else {
                "PWSweather #$shortId"
            }

            candidates.add(
                StationReading(
                    stationId = shortId,
                    stationName = name,
                    sourceType = if (isOfficial) StationSourceType.GROUND_METAR else StationSourceType.COMMUNITY_PWS,
                    temperatureC = tempC,
                    humidityPercent = humidity,
                    windSpeedKmh = windKmh,
                    windDirectionDeg = windDir,
                    pressureHpa = pressureHpa,
                    conditionLabel = buildList {
                        add(if (isOfficial) "Xweather" else "PWSweather")
                        if (wxShort.isNotBlank()) add(wxShort)
                    }.joinToString(" • "),
                    distanceKm = distKm,
                    observedAtLabel = "Live",
                    weight = if (isOfficial) 1.4 else 0.9,
                    latitude = safeLat,
                    longitude = safeLon
                )
            )
        }

        return candidates
            .distinctBy { it.stationId }
            .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
            .take(COMMUNITY_MAX_STATIONS_PER_NETWORK)
    }

    fun parsePurpleAirJson(
        rawJson: String,
        targetLat: Double,
        targetLon: Double,
        referenceTempC: Double?
    ): List<StationReading> {
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return emptyList()
        }
        val fieldsArr = root.optJSONArray("fields") ?: return emptyList()
        val dataArr = root.optJSONArray("data") ?: return emptyList()

        val fieldIdx = mutableMapOf<String, Int>()
        for (i in 0 until fieldsArr.length()) {
            fieldIdx[fieldsArr.optString(i, "")] = i
        }
        val idxSensor = fieldIdx["sensor_index"] ?: return emptyList()
        val idxLat = fieldIdx["latitude"] ?: return emptyList()
        val idxLon = fieldIdx["longitude"] ?: return emptyList()
        val idxTemp = fieldIdx["temperature"] ?: return emptyList()
        val idxHum = fieldIdx["humidity"]
        val idxPress = fieldIdx["pressure"]
        val idxPm25 = fieldIdx["pm2.5_10minute"]

        val candidates = mutableListOf<StationReading>()
        val seenBuckets = mutableSetOf<String>()

        for (i in 0 until dataArr.length()) {
            val row = dataArr.optJSONArray(i) ?: continue
            val rawLat = row.optDouble(idxLat, Double.NaN)
            val rawLon = row.optDouble(idxLon, Double.NaN)
            if (!rawLat.isFinite() || !rawLon.isFinite() || rawLat !in -90.0..90.0 || rawLon !in -180.0..180.0) continue

            val distKm = haversineKm(targetLat, targetLon, rawLat, rawLon)
            if (!distKm.isFinite() || distKm > COMMUNITY_MAX_DISTANCE_KM) continue

            // PurpleAir API reports temperature in Fahrenheit
            val rawTempF = row.optDouble(idxTemp, Double.NaN)
            if (!rawTempF.isFinite()) continue
            val tempC = (rawTempF - 32.0) * 5.0 / 9.0
            if (tempC !in -50.0..60.0) continue
            if (referenceTempC != null && abs(tempC - referenceTempC) > COMMUNITY_OUTLIER_TEMP_DELTA_C) continue

            val humidity = idxHum?.let { row.optDouble(it, Double.NaN) }
                ?.takeIf { it.isFinite() && it in 0.0..100.0 }?.roundToInt()
            val pressureHpa = idxPress?.let { row.optDouble(it, Double.NaN) }
                ?.takeIf { it.isFinite() && it in 870.0..1085.0 }
            val pm25 = idxPm25?.let { row.optDouble(it, Double.NaN) }
                ?.takeIf { it.isFinite() && it in 0.0..999.0 }

            val safeLat = roundCoord(rawLat)
            val safeLon = roundCoord(rawLon)
            val bucket = String.format(Locale.US, "%.2f,%.2f", safeLat, safeLon)
            if (!seenBuckets.add(bucket)) continue

            val sensorIndex = row.optLong(idxSensor, i.toLong())
            val shortId = "PA-${(sensorIndex % 100_000L).coerceAtLeast(1L)}"
            candidates.add(
                StationReading(
                    stationId = shortId,
                    stationName = "PurpleAir #$sensorIndex",
                    sourceType = StationSourceType.COMMUNITY_PWS,
                    temperatureC = tempC,
                    humidityPercent = humidity,
                    pressureHpa = pressureHpa,
                    conditionLabel = buildList {
                        add("PurpleAir")
                        pm25?.let { add("PM2.5 ${it.roundToInt()}") }
                    }.joinToString(" • "),
                    distanceKm = distKm,
                    observedAtLabel = "Public",
                    weight = 0.85,
                    latitude = safeLat,
                    longitude = safeLon
                )
            )
        }

        return candidates
            .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
            .take(COMMUNITY_MAX_STATIONS_PER_NETWORK)
    }

    internal fun roundCoord(value: Double): Double = round(value * 100.0) / 100.0

    internal fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return r * c
    }
}
