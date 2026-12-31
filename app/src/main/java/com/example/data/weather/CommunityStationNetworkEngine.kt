package com.example.data.weather

import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_COMMUNITY_RESPONSE_BYTES = 1_572_864L // 1.5 MB safety cap
private const val SENSOR_COMMUNITY_RADIUS_KM = 25
private const val SYNOPTIC_RADIUS_MILES = 25
private const val MAX_COMMUNITY_STATIONS = COMMUNITY_MAX_STATIONS_PER_NETWORK
private const val MAX_AWC_METAR_STATIONS = COMMUNITY_MAX_STATIONS_PER_NETWORK
private const val MAX_ACCEPTABLE_DISTANCE_KM = COMMUNITY_MAX_DISTANCE_KM
private const val OUTLIER_TEMP_DELTA_C = COMMUNITY_OUTLIER_TEMP_DELTA_C

private val ALLOWED_COMMUNITY_HOSTS = setOf(
    "data.sensor.community",
    "api.sensor.community",
    "aviationweather.gov",
    "api.synopticdata.com",
    "api.netatmo.com",
    "data.api.xweather.com",
    "api.purpleair.com"
)

/**
 * Fetches nearby public/neighborhood weather stations worldwide to sharpen hyperlocal accuracy:
 *  - Keyless (auto-active): Sensor.Community & NOAA Aviation Weather Center global METAR
 *  - Optional account/key-backed: Synoptic/CWOP, Netatmo Weathermap, PWSweather/Xweather, PurpleAir
 *
 * Security & privacy guarantees:
 *  - Strict HTTPS-only host allowlist, redirects disabled, 1.5 MB response cap
 *  - Netatmo token & PurpleAir key sent via HTTP headers, never logged
 *  - Untrusted third-party inputs validated to physical ranges & outlier-filtered against base forecast
 *  - Zero PII: citizen stations use anonymous IDs and coordinates rounded to ~1 km (2 decimals)
 */
object CommunityStationNetworkEngine {
    private const val USER_AGENT = "SkyPulseWeatherApp/1.0"

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps || req.url.host.lowercase(Locale.US) !in ALLOWED_COMMUNITY_HOSTS) {
                throw IOException("Blocked disallowed community station request")
            }
            chain.proceed(req)
        }
        .build()

    suspend fun fetchNearbyPublicStations(
        location: GeoLocation,
        referenceTempC: Double,
        existingStationIds: Set<String>,
        enabledNetworks: Set<CommunityNetworkId> = CommunityNetworkId.defaultEnabledSet,
        networkCredentials: Map<CommunityNetworkId, CommunityNetworkCredentials> = emptyMap()
    ): List<StationReading> = withContext(Dispatchers.IO) {
        if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) {
            return@withContext emptyList()
        }
        coroutineScope {
            val citizenDeferred = async {
                if (CommunityNetworkId.SENSOR_COMMUNITY in enabledNetworks) {
                    fetchSensorCommunityStations(location, referenceTempC)
                } else emptyList()
            }
            val awcMetarDeferred = async {
                if (CommunityNetworkId.NOAA_AVIATION_METAR in enabledNetworks) {
                    fetchAviationWeatherMetarStations(location, referenceTempC, existingStationIds)
                } else emptyList()
            }
            val synopticDeferred = async {
                val creds = networkCredentials[CommunityNetworkId.SYNOPTIC_CWOP]
                if (CommunityNetworkId.SYNOPTIC_CWOP in enabledNetworks && creds?.isCompleteFor(CommunityNetworkId.SYNOPTIC_CWOP) == true) {
                    fetchSynopticStations(location, referenceTempC, existingStationIds, creds).getOrDefault(emptyList())
                } else emptyList()
            }
            val netatmoDeferred = async {
                val creds = networkCredentials[CommunityNetworkId.NETATMO_PUBLIC]
                if (CommunityNetworkId.NETATMO_PUBLIC in enabledNetworks && creds?.isCompleteFor(CommunityNetworkId.NETATMO_PUBLIC) == true) {
                    fetchNetatmoPublicStations(location, referenceTempC, creds).getOrDefault(emptyList())
                } else emptyList()
            }
            val xweatherDeferred = async {
                val creds = networkCredentials[CommunityNetworkId.XWEATHER_PWSWEATHER]
                if (CommunityNetworkId.XWEATHER_PWSWEATHER in enabledNetworks && creds?.isCompleteFor(CommunityNetworkId.XWEATHER_PWSWEATHER) == true) {
                    fetchXweatherStations(location, referenceTempC, existingStationIds, creds).getOrDefault(emptyList())
                } else emptyList()
            }
            val purpleAirDeferred = async {
                val creds = networkCredentials[CommunityNetworkId.PURPLEAIR]
                if (CommunityNetworkId.PURPLEAIR in enabledNetworks && creds?.isCompleteFor(CommunityNetworkId.PURPLEAIR) == true) {
                    fetchPurpleAirStations(location, referenceTempC, creds).getOrDefault(emptyList())
                } else emptyList()
            }

            val awc = awcMetarDeferred.await()
            val citizen = citizenDeferred.await()
            val synoptic = synopticDeferred.await()
            val netatmo = netatmoDeferred.await()
            val xweather = xweatherDeferred.await()
            val purpleAir = purpleAirDeferred.await()

            val total = (awc + synoptic + xweather + citizen + netatmo + purpleAir)
                .distinctBy { it.stationId }
            if (total.isNotEmpty()) {
                AppDebugLogger.info(
                    DebugCategory.WEATHER,
                    "Community stations merged: total=${total.size} (METAR=${awc.size}, SC=${citizen.size}, Synoptic=${synoptic.size}, Netatmo=${netatmo.size}, XW=${xweather.size}, PA=${purpleAir.size})"
                )
            }
            total
        }
    }

    suspend fun testNetworkConnection(
        networkId: CommunityNetworkId,
        location: GeoLocation,
        credentials: CommunityNetworkCredentials
    ): Result<Int> = withContext(Dispatchers.IO) {
        val validated = CommunityNetworkKeyValidator.validateForNetwork(
            network = networkId,
            primaryRaw = credentials.primaryKey,
            secondaryRaw = credentials.secondaryKey
        ).getOrElse { return@withContext Result.failure(it) }

        when (networkId) {
            CommunityNetworkId.SENSOR_COMMUNITY -> {
                Result.success(fetchSensorCommunityStations(location, referenceTempC = null).size)
            }
            CommunityNetworkId.NOAA_AVIATION_METAR -> {
                Result.success(fetchAviationWeatherMetarStations(location, referenceTempC = null, emptySet()).size)
            }
            CommunityNetworkId.SYNOPTIC_CWOP -> {
                fetchSynopticStations(location, referenceTempC = null, emptySet(), validated).map { it.size }
            }
            CommunityNetworkId.NETATMO_PUBLIC -> {
                fetchNetatmoPublicStations(location, referenceTempC = null, validated).map { it.size }
            }
            CommunityNetworkId.XWEATHER_PWSWEATHER -> {
                fetchXweatherStations(location, referenceTempC = null, emptySet(), validated).map { it.size }
            }
            CommunityNetworkId.PURPLEAIR -> {
                fetchPurpleAirStations(location, referenceTempC = null, validated).map { it.size }
            }
        }
    }

    private fun fetchSensorCommunityStations(
        location: GeoLocation,
        referenceTempC: Double?
    ): List<StationReading> {
        val latStr = String.format(Locale.US, "%.2f", location.latitude)
        val lonStr = String.format(Locale.US, "%.2f", location.longitude)
        val hosts = listOf("data.sensor.community", "api.sensor.community")

        for (host in hosts) {
            val url = "https://$host/airrohr/v1/filter/area=$latStr,$lonStr,$SENSOR_COMMUNITY_RADIUS_KM"
                .toHttpUrlOrNull() ?: continue
            val raw = executeSafeGet(url.toString()).getOrNull() ?: continue
            val parsed = parseSensorCommunityJson(
                rawJson = raw,
                targetLat = location.latitude,
                targetLon = location.longitude,
                referenceTempC = referenceTempC
            )
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    private fun fetchAviationWeatherMetarStations(
        location: GeoLocation,
        referenceTempC: Double?,
        existingStationIds: Set<String>
    ): List<StationReading> {
        val minLat = (location.latitude - 0.55).coerceIn(-89.9, 89.9)
        val maxLat = (location.latitude + 0.55).coerceIn(-89.9, 89.9)
        val minLon = (location.longitude - 0.65).coerceIn(-179.9, 179.9)
        val maxLon = (location.longitude + 0.65).coerceIn(-179.9, 179.9)
        val bbox = String.format(Locale.US, "%.2f,%.2f,%.2f,%.2f", minLat, minLon, maxLat, maxLon)

        val url = "https://aviationweather.gov/api/data/metar"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("bbox", bbox)
            ?.addQueryParameter("format", "json")
            ?.addQueryParameter("hours", "2")
            ?.build()
            ?: return emptyList()

        val raw = executeSafeGet(url.toString()).getOrNull() ?: return emptyList()
        return parseAviationWeatherMetarJson(
            rawJson = raw,
            targetLat = location.latitude,
            targetLon = location.longitude,
            referenceTempC = referenceTempC,
            existingStationIds = existingStationIds
        )
    }

    private fun fetchSynopticStations(
        location: GeoLocation,
        referenceTempC: Double?,
        existingStationIds: Set<String>,
        credentials: CommunityNetworkCredentials
    ): Result<List<StationReading>> {
        val token = CommunityNetworkKeyValidator.validate(credentials.primaryKey, "Synoptic API Token")
            .getOrElse { return Result.failure(it) }
        val radius = String.format(Locale.US, "%.3f,%.3f,%d", location.latitude, location.longitude, SYNOPTIC_RADIUS_MILES)
        val url = "https://api.synopticdata.com/v2/stations/latest"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("radius", radius)
            ?.addQueryParameter("vars", "air_temp,wind_speed,wind_direction,relative_humidity,altimeter")
            ?.addQueryParameter("units", "metric")
            ?.addQueryParameter("token", token)
            ?.build()
            ?: return Result.failure(IOException("Unable to build Synoptic request."))

        return executeSafeGet(url.toString()).map { raw ->
            CommunityNetworkParsers.parseSynopticJson(raw, location.latitude, location.longitude, referenceTempC, existingStationIds)
        }
    }

    private fun fetchNetatmoPublicStations(
        location: GeoLocation,
        referenceTempC: Double?,
        credentials: CommunityNetworkCredentials
    ): Result<List<StationReading>> {
        val token = CommunityNetworkKeyValidator.validate(credentials.primaryKey, "Netatmo Access Token")
            .getOrElse { return Result.failure(it) }
        val latNe = (location.latitude + 0.25).coerceIn(-85.0, 85.0)
        val latSw = (location.latitude - 0.25).coerceIn(-85.0, 85.0)
        val lonNe = (location.longitude + 0.30).coerceIn(-180.0, 180.0)
        val lonSw = (location.longitude - 0.30).coerceIn(-180.0, 180.0)
        val url = "https://api.netatmo.com/api/getpublicdata"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("lat_ne", String.format(Locale.US, "%.3f", latNe))
            ?.addQueryParameter("lon_ne", String.format(Locale.US, "%.3f", lonNe))
            ?.addQueryParameter("lat_sw", String.format(Locale.US, "%.3f", latSw))
            ?.addQueryParameter("lon_sw", String.format(Locale.US, "%.3f", lonSw))
            ?.addQueryParameter("required_data", "temperature")
            ?.addQueryParameter("filter", "true")
            ?.build()
            ?: return Result.failure(IOException("Unable to build Netatmo request."))

        return executeSafeGet(url.toString(), mapOf("Authorization" to "Bearer $token")).map { raw ->
            CommunityNetworkParsers.parseNetatmoPublicJson(raw, location.latitude, location.longitude, referenceTempC)
        }
    }

    private fun fetchXweatherStations(
        location: GeoLocation,
        referenceTempC: Double?,
        existingStationIds: Set<String>,
        credentials: CommunityNetworkCredentials
    ): Result<List<StationReading>> {
        val clientId = CommunityNetworkKeyValidator.validate(credentials.primaryKey, "Xweather Client ID")
            .getOrElse { return Result.failure(it) }
        val clientSecret = CommunityNetworkKeyValidator.validate(credentials.secondaryKey, "Xweather Client Secret")
            .getOrElse { return Result.failure(it) }
        val point = String.format(Locale.US, "%.3f,%.3f", location.latitude, location.longitude)
        val url = "https://data.api.xweather.com/observations/closest"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("p", point)
            ?.addQueryParameter("radius", "25miles")
            ?.addQueryParameter("limit", "6")
            ?.addQueryParameter("client_id", clientId)
            ?.addQueryParameter("client_secret", clientSecret)
            ?.build()
            ?: return Result.failure(IOException("Unable to build Xweather request."))

        return executeSafeGet(url.toString()).map { raw ->
            CommunityNetworkParsers.parseXweatherObservationsJson(raw, location.latitude, location.longitude, referenceTempC, existingStationIds)
        }
    }

    private fun fetchPurpleAirStations(
        location: GeoLocation,
        referenceTempC: Double?,
        credentials: CommunityNetworkCredentials
    ): Result<List<StationReading>> {
        val apiKey = CommunityNetworkKeyValidator.validate(credentials.primaryKey, "PurpleAir Read API Key")
            .getOrElse { return Result.failure(it) }
        val nwLat = (location.latitude + 0.25).coerceIn(-89.9, 89.9)
        val seLat = (location.latitude - 0.25).coerceIn(-89.9, 89.9)
        val nwLng = (location.longitude - 0.30).coerceIn(-179.9, 179.9)
        val seLng = (location.longitude + 0.30).coerceIn(-179.9, 179.9)
        val url = "https://api.purpleair.com/v1/sensors"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("location_type", "0")
            ?.addQueryParameter("fields", "name,latitude,longitude,temperature,humidity,pressure,pm2.5_10minute")
            ?.addQueryParameter("nwlat", String.format(Locale.US, "%.3f", nwLat))
            ?.addQueryParameter("nwlng", String.format(Locale.US, "%.3f", nwLng))
            ?.addQueryParameter("selat", String.format(Locale.US, "%.3f", seLat))
            ?.addQueryParameter("selng", String.format(Locale.US, "%.3f", seLng))
            ?.build()
            ?: return Result.failure(IOException("Unable to build PurpleAir request."))

        return executeSafeGet(url.toString(), mapOf("X-API-Key" to apiKey)).map { raw ->
            CommunityNetworkParsers.parsePurpleAirJson(raw, location.latitude, location.longitude, referenceTempC)
        }
    }

    private fun executeSafeGet(
        urlString: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): Result<String> {
        return try {
            val builder = Request.Builder()
                .url(urlString)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }

            httpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        401, 403 -> "Authentication rejected (HTTP ${resp.code}). Verify your key or token."
                        429 -> "Rate limit reached (HTTP 429). Try again shortly."
                        else -> "Service returned HTTP ${resp.code}."
                    }
                    return Result.failure(IOException(hint))
                }
                val body = resp.body ?: return Result.failure(IOException("Empty response body."))
                val source = body.source()
                source.request(MAX_COMMUNITY_RESPONSE_BYTES + 1L)
                if (source.buffer.size > MAX_COMMUNITY_RESPONSE_BYTES) {
                    return Result.failure(IOException("Response exceeded 1.5 MB safety limit."))
                }
                Result.success(source.buffer.clone().readUtf8())
            }
        } catch (_: IOException) {
            Result.failure(IOException("Network request failed."))
        } catch (_: Exception) {
            Result.failure(IOException("Unexpected connection error."))
        }
    }

    /**
     * Parses Sensor.Community public JSON array, skipping indoor units, invalid readings,
     * and temperature outliers that stray >6°C from the official base consensus.
     */
    fun parseSensorCommunityJson(
        rawJson: String,
        targetLat: Double,
        targetLon: Double,
        referenceTempC: Double?
    ): List<StationReading> {
        val arr = try {
            JSONArray(rawJson)
        } catch (_: Exception) {
            return emptyList()
        }

        val candidates = mutableListOf<StationReading>()
        val seenLocBuckets = mutableSetOf<String>()

        for (i in 0 until arr.length()) {
            val entry = arr.optJSONObject(i) ?: continue
            val loc = entry.optJSONObject("location") ?: continue
            if (loc.optInt("indoor", 0) != 0) continue

            val rawLat = loc.optString("latitude").toDoubleOrNull() ?: continue
            val rawLon = loc.optString("longitude").toDoubleOrNull() ?: continue
            if (rawLat !in -90.0..90.0 || rawLon !in -180.0..180.0) continue

            val distKm = CommunityNetworkParsers.haversineKm(targetLat, targetLon, rawLat, rawLon)
            if (!distKm.isFinite() || distKm > MAX_ACCEPTABLE_DISTANCE_KM) continue

            val values = entry.optJSONArray("sensordatavalues") ?: continue
            var tempC: Double? = null
            var humidity: Int? = null
            var pressureHpa: Double? = null
            var pm25: Double? = null

            for (j in 0 until values.length()) {
                val item = values.optJSONObject(j) ?: continue
                val type = item.optString("value_type", "")
                val num = item.optString("value").toDoubleOrNull() ?: continue
                if (!num.isFinite()) continue
                when (type) {
                    "temperature" -> if (num in -50.0..60.0) tempC = num
                    "humidity" -> if (num in 0.0..100.0) humidity = num.roundToInt()
                    "pressure" -> {
                        val hpa = if (num > 2000.0) num / 100.0 else num
                        if (hpa in 870.0..1085.0) pressureHpa = hpa
                    }
                    "P2" -> if (num in 0.0..999.0) pm25 = num
                }
            }

            val validTemp = tempC ?: continue
            if (referenceTempC != null && abs(validTemp - referenceTempC) > OUTLIER_TEMP_DELTA_C) continue

            val safeLat = CommunityNetworkParsers.roundCoord(rawLat)
            val safeLon = CommunityNetworkParsers.roundCoord(rawLon)
            val locBucket = String.format(Locale.US, "%.2f,%.2f", safeLat, safeLon)
            if (!seenLocBuckets.add(locBucket)) continue

            val sensorId = entry.optJSONObject("sensor")?.optLong("id", 0L) ?: 0L
            val shortId = if (sensorId > 0L) "SC-${sensorId % 100_000}" else "SC-${i + 1}"
            val condLabel = buildList {
                add("Citizen PWS")
                pm25?.let { add("PM2.5 ${it.roundToInt()}") }
            }.joinToString(" • ")

            candidates.add(
                StationReading(
                    stationId = shortId,
                    stationName = "Citizen Sensor #${if (sensorId > 0L) sensorId else i + 1}",
                    sourceType = StationSourceType.COMMUNITY_PWS,
                    temperatureC = validTemp,
                    humidityPercent = humidity,
                    pressureHpa = pressureHpa,
                    conditionLabel = condLabel,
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
            .take(MAX_COMMUNITY_STATIONS)
    }

    /**
     * Parses NOAA Aviation Weather Center global METAR JSON array for worldwide ground coverage.
     */
    fun parseAviationWeatherMetarJson(
        rawJson: String,
        targetLat: Double,
        targetLon: Double,
        referenceTempC: Double?,
        existingStationIds: Set<String>
    ): List<StationReading> {
        val arr = try {
            JSONArray(rawJson)
        } catch (_: Exception) {
            return emptyList()
        }

        val normalizedExisting = existingStationIds.map { it.uppercase(Locale.US) }.toSet()
        val candidates = mutableListOf<StationReading>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val icao = obj.optString("icaoId", "").trim().uppercase(Locale.US)
            if (icao.length !in 3..6 || icao in normalizedExisting) continue

            val lat = obj.optDouble("lat", Double.NaN)
            val lon = obj.optDouble("lon", Double.NaN)
            if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue

            val distKm = CommunityNetworkParsers.haversineKm(targetLat, targetLon, lat, lon)
            if (!distKm.isFinite() || distKm > MAX_ACCEPTABLE_DISTANCE_KM) continue

            val tempC = obj.optDouble("temp", Double.NaN)
            if (!tempC.isFinite() || tempC !in -65.0..60.0) continue
            if (referenceTempC != null && abs(tempC - referenceTempC) > (OUTLIER_TEMP_DELTA_C + 2.0)) continue

            val windKt = obj.optDouble("wspd", Double.NaN)
            val windKmh = if (windKt.isFinite() && windKt in 0.0..150.0) windKt * 1.852 else null
            val windDir = obj.optInt("wdir", -1).takeIf { it in 0..360 }
            val altim = obj.optDouble("altim", Double.NaN).takeIf { it.isFinite() && it in 870.0..1085.0 }
            val name = obj.optString("name", "").trim().take(48).ifBlank { "$icao Surface Station" }
            val wxString = obj.optString("wxString", "").trim().take(24)

            candidates.add(
                StationReading(
                    stationId = icao,
                    stationName = name,
                    sourceType = StationSourceType.GROUND_METAR,
                    temperatureC = tempC,
                    windSpeedKmh = windKmh,
                    windDirectionDeg = windDir,
                    pressureHpa = altim,
                    conditionLabel = if (wxString.isNotBlank()) "METAR • $wxString" else "Surface METAR",
                    distanceKm = distKm,
                    observedAtLabel = "Live",
                    weight = 1.5,
                    latitude = lat,
                    longitude = lon
                )
            )
        }

        return candidates
            .distinctBy { it.stationId }
            .sortedBy { it.distanceKm ?: Double.MAX_VALUE }
            .take(MAX_AWC_METAR_STATIONS)
    }
}
