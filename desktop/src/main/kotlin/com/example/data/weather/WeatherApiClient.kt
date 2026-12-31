package com.example.data.weather

import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "WeatherApiClient"
private const val USER_AGENT = "SkyPulseWeatherApp/1.0 (https://skypulse.app; contact@skypulse.app)"

private val ALLOWED_HOSTS = setOf(
    "api.open-meteo.com",
    "air-quality-api.open-meteo.com",
    "geocoding-api.open-meteo.com",
    "api.weather.gov",
    "api.rainviewer.com",
    "api.met.no"
)

private val OPEN_METEO_HOSTS = setOf(
    "api.open-meteo.com",
    "air-quality-api.open-meteo.com",
    "geocoding-api.open-meteo.com"
)

private const val BUNDLE_CACHE_TTL_MS = 180_000L
private const val PREVIEW_CACHE_TTL_MS = 300_000L
private const val OPEN_METEO_MIN_SPACING_MS = 220L

data class RealTimeHazardTelemetry(
    val alerts: List<SevereAlert>,
    val windSpeedKmh: Double?,
    val windGustKmh: Double?,
    val precipRateMmPerHour: Double?,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

class WeatherApiClient {
    private data class CachedBundleEntry(val bundle: WeatherBundle, val cachedAtMs: Long)
    private data class CachedPreviewEntry(val preview: SavedLocationPreview, val cachedAtMs: Long)
    private data class SafeHttpResponse(
        val body: String?,
        val statusCode: Int,
        val retryAfterSec: Long? = null
    )

    companion object {
        private val openMeteoMutex = Mutex()
        @Volatile private var lastOpenMeteoCallMs: Long = 0L
        @Volatile private var openMeteoCooldownUntilMs: Long = 0L
        @Volatile private var last429LogMs: Long = 0L
        private val bundleCache = ConcurrentHashMap<String, CachedBundleEntry>()
        private val previewCache = ConcurrentHashMap<String, CachedPreviewEntry>()

        private fun cacheKey(location: GeoLocation): String =
            String.format(Locale.US, "%.2f,%.2f", location.latitude, location.longitude)

        private fun isOpenMeteoInCooldown(): Boolean =
            System.currentTimeMillis() < openMeteoCooldownUntilMs

        private fun triggerOpenMeteoCooldown(retryAfterSec: Long?) {
            val now = System.currentTimeMillis()
            val waitMs = ((retryAfterSec ?: 75L).coerceIn(45L, 180L)) * 1000L
            openMeteoCooldownUntilMs = maxOf(openMeteoCooldownUntilMs, now + waitMs)
            if (now - last429LogMs > 15_000L) {
                last429LogMs = now
                AppDebugLogger.info(
                    DebugCategory.WEATHER,
                    "Open-Meteo rate limit (HTTP 429) detected — switching to MET Norway & NOAA live fallback",
                    "Cooling down Open-Meteo for ${waitMs / 1000L}s to avoid rate-limit errors"
                )
            }
        }
    }

    @Volatile
    private var cachedWsr88dCatalog: List<RadarStationInfo>? = null

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps) {
                throw java.io.IOException("Blocked non-HTTPS weather request")
            }
            chain.proceed(req)
        }
        .build()

    suspend fun fetchCompleteWeather(
        location: GeoLocation,
        forceRefresh: Boolean = false,
        enabledCommunityNetworks: Set<CommunityNetworkId> = CommunityNetworkId.defaultEnabledSet,
        communityCredentials: Map<CommunityNetworkId, CommunityNetworkCredentials> = emptyMap()
    ): Result<WeatherBundle> =
        withContext(Dispatchers.IO) {
            val key = cacheKey(location)
            val cached = bundleCache[key]
            if (!forceRefresh && cached != null &&
                (System.currentTimeMillis() - cached.cachedAtMs) < BUNDLE_CACHE_TTL_MS
            ) {
                return@withContext Result.success(cached.bundle.copy(location = location))
            }

            try {
                require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0) {
                    "Invalid coordinates provided."
                }
                coroutineScope {
                    val isUsRadarCoverage = location.latitude in 12.0..72.0 &&
                        (location.longitude in -175.0..-60.0 || location.longitude in 140.0..150.0)

                    // Launch non-Open-Meteo official feeds immediately in parallel
                    val nwsGroundAndPrimaryDeferred = async { fetchNwsGroundStationsAndPrimaryRadar(location) }
                    val radarCatalogDeferred = async {
                        if (isUsRadarCoverage) fetchWsr88dStationCatalog() else emptyList()
                    }
                    val nwsAlertsDeferred = async { fetchNwsAlerts(location) }
                    val radarDeferred = async { fetchRainViewerRadar() }

                    // Fetch primary forecast first (serialized Open-Meteo -> MET Norway -> NOAA NWS)
                    val primaryForecast = fetchPrimaryForecastWithFallback(
                        location = location,
                        nwsPointContextDeferred = nwsGroundAndPrimaryDeferred
                    )

                    // Only fetch optional Open-Meteo enrichments sequentially if Open-Meteo is healthy (not 429'd)
                    val modelBundle = if (!isOpenMeteoInCooldown()) {
                        fetchNumericalModelStations(location)
                    } else {
                        emptyList<StationReading>() to emptyList<ModelHourlyProjection>()
                    }
                    val airQuality = if (!isOpenMeteoInCooldown()) {
                        fetchAirQualityAndPollen(location)
                    } else {
                        null
                    }
                    val spatialField = if (!isOpenMeteoInCooldown()) {
                        fetchRegionalSpatialField(location)
                    } else {
                        emptyList()
                    }

                    val modelStations = buildList {
                        addAll(modelBundle.first)
                        primaryForecast.extraStation?.let { add(it) }
                    }
                    val modelProjections = modelBundle.second
                    val nwsPointContext = nwsGroundAndPrimaryDeferred.await()
                    val nwsStations = nwsPointContext.stations
                    val primaryRadarStationId = nwsPointContext.primaryRadarStationId
                    val communityStationsDeferred = async {
                        CommunityStationNetworkEngine.fetchNearbyPublicStations(
                            location = location,
                            referenceTempC = primaryForecast.baseConsensus.temperatureC,
                            existingStationIds = nwsStations.map { it.stationId }.toSet(),
                            enabledNetworks = enabledCommunityNetworks,
                            networkCredentials = communityCredentials
                        )
                    }
                    val regionalSevereDeferred = async {
                        fetchRegionalSevereStormWarnings(location, nwsPointContext.stateCode)
                    }
                    val nearbyRadarStations = RadarStationLayerEngine.selectNearbyRadarStations(
                        targetLat = location.latitude,
                        targetLon = location.longitude,
                        allStations = radarCatalogDeferred.await(),
                        primaryStationId = primaryRadarStationId
                    )
                    val nwsAlerts = nwsAlertsDeferred.await()
                    val regionalSevereAlerts = regionalSevereDeferred.await()
                    val radarMetadata = radarDeferred.await()
                    val communityStations = communityStationsDeferred.await()

                    val combinedStations = (nwsStations + communityStations + modelStations)
                        .distinctBy { it.stationId }

                    val consensus = ConsensusCalculator.recompute(
                        baseConsensus = primaryForecast.baseConsensus,
                        stations = combinedStations
                    )

                    val derivedAlerts = deriveGlobalSevereAdvisories(
                        location = location,
                        consensus = consensus,
                        existingNwsAlerts = nwsAlerts
                    )

                    val allAlerts = (nwsAlerts + derivedAlerts)
                        .distinctBy { it.id }
                        .sortedByDescending { it.severity.rank }

                    val stormTrackingAlerts = (allAlerts + regionalSevereAlerts)
                        .distinctBy { it.id }

                    val trackedStormCells = StormCellTrackerEngine.buildTrackedStormCells(
                        targetLocation = location,
                        alerts = stormTrackingAlerts,
                        spatialField = spatialField,
                        consensusWindFromDeg = consensus.windDirectionDeg,
                        consensusWindSpeedKmh = consensus.windSpeedKmh
                    )

                    val polyCount = allAlerts.sumOf { it.polygons.size }
                    AppDebugLogger.info(
                        DebugCategory.WEATHER,
                        "Synced ${location.displayTitle} via ${primaryForecast.providerName}: ${combinedStations.size} stations, ${allAlerts.size} alerts",
                        "Agreement ${consensus.agreementScorePercent}% | METAR=${nwsStations.size} | Community=${communityStations.size} | RadarSites=${nearbyRadarStations.size} | StormCells=${trackedStormCells.size} | Models=${modelStations.size} (${modelProjections.size} curves) | AlertPolys=$polyCount | AQI=${airQuality?.usAqi ?: "N/A"} | FieldPts=${spatialField.size}"
                    )

                    val bundle = WeatherBundle(
                        location = location,
                        consensus = consensus,
                        stations = combinedStations,
                        hourly = primaryForecast.hourly,
                        daily = primaryForecast.daily,
                        alerts = allAlerts,
                        radar = radarMetadata,
                        radarStations = nearbyRadarStations,
                        airQuality = airQuality,
                        daylight = primaryForecast.daylight,
                        precipNowcast = primaryForecast.precipNowcast,
                        spatialField = spatialField,
                        modelProjections = modelProjections,
                        trackedStormCells = trackedStormCells,
                        fetchedAtMillis = System.currentTimeMillis(),
                        extendedHourly = primaryForecast.extendedHourly
                    )
                    bundleCache[key] = CachedBundleEntry(bundle, System.currentTimeMillis())
                    Result.success(bundle)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cached != null) {
                    AppDebugLogger.warn(
                        DebugCategory.WEATHER,
                        "Using recent cached telemetry for ${location.displayTitle}",
                        e.message
                    )
                    return@withContext Result.success(cached.bundle.copy(location = location))
                }
                AppDebugLogger.error(DebugCategory.WEATHER, "Failed to fetch multi-station weather bundle", e)
                AppDebugLogger.error(DebugCategory.WEATHER, "Weather bundle fetch failed", e)
                Result.failure(e)
            }
        }

    suspend fun searchLocations(rawQuery: String): Result<List<GeoLocation>> =
        withContext(Dispatchers.IO) {
            try {
                val cleaned = rawQuery.trim().take(80)
                if (cleaned.length < 2) return@withContext Result.success(emptyList())
                val encoded = URLEncoder.encode(cleaned, "UTF-8")
                val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=en&format=json"
                val body = executeSafeGet(url) ?: return@withContext Result.success(emptyList())
                val json = JSONObject(body)
                val results = json.optJSONArray("results") ?: return@withContext Result.success(emptyList())
                val list = buildList {
                    for (i in 0 until results.length()) {
                        val item = results.optJSONObject(i) ?: continue
                        val lat = item.optDouble("latitude", Double.NaN)
                        val lon = item.optDouble("longitude", Double.NaN)
                        if (lat.isNaN() || lon.isNaN()) continue
                        add(
                            GeoLocation(
                                name = item.optString("name", "Unknown"),
                                region = item.optString("admin1", ""),
                                country = item.optString("country", ""),
                                latitude = lat,
                                longitude = lon,
                                timezone = item.optString("timezone", "auto")
                            )
                        )
                    }
                }
                Result.success(list)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppDebugLogger.error(DebugCategory.LOCATION, "Location search failed", e)
                Result.failure(e)
            }
        }

    suspend fun fetchLocationPreview(location: GeoLocation): SavedLocationPreview? =
        withContext(Dispatchers.IO) {
            try {
                if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) {
                    return@withContext null
                }
                val key = cacheKey(location)
                previewCache[key]?.takeIf {
                    (System.currentTimeMillis() - it.cachedAtMs) < PREVIEW_CACHE_TTL_MS
                }?.let { return@withContext it.preview }

                val lat = String.format(Locale.US, "%.4f", location.latitude)
                val lon = String.format(Locale.US, "%.4f", location.longitude)
                coroutineScope {
                    val alertsDeferred = async {
                        runCatching { fetchNwsAlerts(location) }.getOrDefault(emptyList())
                    }
                    val basePreview: SavedLocationPreview? = if (!isOpenMeteoInCooldown()) {
                        val url = "https://api.open-meteo.com/v1/forecast" +
                            "?latitude=$lat&longitude=$lon" +
                            "&current=temperature_2m,weather_code,is_day" +
                            "&daily=temperature_2m_max,temperature_2m_min" +
                            "&timezone=auto&forecast_days=1"
                        val body = executeOpenMeteoGet(url)
                        if (body != null) {
                            val root = JSONObject(body)
                            val current = root.optJSONObject("current")
                            val temp = current?.optDouble("temperature_2m", Double.NaN) ?: Double.NaN
                            if (!temp.isNaN() && current != null) {
                                val code = current.optInt("weather_code", 2)
                                val isDay = current.optInt("is_day", 1) == 1
                                val daily = root.optJSONObject("daily")
                                val hi = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, Double.NaN)?.takeUnless { it.isNaN() }
                                val lo = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, Double.NaN)?.takeUnless { it.isNaN() }
                                SavedLocationPreview(
                                    temperatureC = temp,
                                    tempMaxC = hi,
                                    tempMinC = lo,
                                    weatherCode = code,
                                    isDay = isDay,
                                    conditionTitle = WeatherFormatters.wmoConditionTitle(code)
                                )
                            } else null
                        } else null
                    } else null

                    val resolvedBase = basePreview ?: run {
                        val metBody = executeSafeGet(
                            "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=$lat&lon=$lon"
                        )
                        metBody?.let { MetNorwayParser.parsePreview(it) }
                    } ?: return@coroutineScope null

                    val alerts = alertsDeferred.await().sortedByDescending { it.severity.rank }
                    val topAlert = alerts.firstOrNull()
                    val topBadge = topAlert?.let {
                        com.example.data.alerts.SevereAlertClassifier.classifyHazard(it).shortBadge
                    }
                    val enriched = resolvedBase.copy(
                        activeAlertCount = alerts.size,
                        topAlertSeverity = topAlert?.severity,
                        topAlertEvent = topAlert?.event,
                        topAlertBadge = topBadge,
                        topAlertHeadline = topAlert?.headline
                    )
                    previewCache[key] = CachedPreviewEntry(enriched, System.currentTimeMillis())
                    enriched
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    /**
     * Ultra-lightweight real-time hazard poll (official NWS active alerts + live Open-Meteo wind gusts
     * and precipitation rate) designed for fast 2-minute foreground checks and background JobService syncs.
     */
    suspend fun fetchRealTimeAlertsAndWindSnapshot(location: GeoLocation): Result<RealTimeHazardTelemetry> =
        withContext(Dispatchers.IO) {
            try {
                require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0) {
                    "Invalid coordinates for hazard scan."
                }
                coroutineScope {
                    val alertsDeferred = async { fetchNwsAlerts(location) }
                    val windDeferred = async {
                        val lat = String.format(Locale.US, "%.4f", location.latitude)
                        val lon = String.format(Locale.US, "%.4f", location.longitude)
                        if (!isOpenMeteoInCooldown()) {
                            val url = "https://api.open-meteo.com/v1/forecast" +
                                "?latitude=$lat&longitude=$lon" +
                                "&current=wind_speed_10m,wind_gusts_10m,precipitation" +
                                "&wind_speed_unit=kmh&timezone=auto&forecast_days=1"
                            val body = executeOpenMeteoGet(url)
                            val current = body?.let { JSONObject(it).optJSONObject("current") }
                            if (current != null) {
                                val wind = current.optDouble("wind_speed_10m", Double.NaN).takeUnless { it.isNaN() }
                                val gust = current.optDouble("wind_gusts_10m", Double.NaN).takeUnless { it.isNaN() }
                                val precip = current.optDouble("precipitation", Double.NaN).takeUnless { it.isNaN() }
                                return@async Triple(wind, gust, precip)
                            }
                        }
                        val metBody = executeSafeGet(
                            "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=$lat&lon=$lon"
                        ) ?: return@async Triple(null, null, null)
                        val parsed = MetNorwayParser.parseForecast(metBody, location)
                            ?: return@async Triple(null, null, null)
                        Triple(
                            parsed.baseConsensus.windSpeedKmh,
                            parsed.baseConsensus.windGustKmh,
                            parsed.baseConsensus.precipitationMm
                        )
                    }
                    val alerts = alertsDeferred.await()
                    val (wind, gust, precip) = windDeferred.await()
                    Result.success(
                        RealTimeHazardTelemetry(
                            alerts = alerts,
                            windSpeedKmh = wind,
                            windGustKmh = gust,
                            precipRateMmPerHour = precip,
                            scannedAtMillis = System.currentTimeMillis()
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "Real-time hazard scan failed: ${e.message}")
                Result.failure(e)
            }
        }

    private suspend fun executeOpenMeteoGet(urlString: String): String? {
        if (isOpenMeteoInCooldown()) return null
        return openMeteoMutex.withLock {
            if (isOpenMeteoInCooldown()) return@withLock null
            val elapsed = System.currentTimeMillis() - lastOpenMeteoCallMs
            if (elapsed < OPEN_METEO_MIN_SPACING_MS) {
                delay(OPEN_METEO_MIN_SPACING_MS - elapsed)
            }
            lastOpenMeteoCallMs = System.currentTimeMillis()
            val result = executeSafeGetDetailed(urlString)
            if (result.statusCode == 429) {
                triggerOpenMeteoCooldown(result.retryAfterSec)
                return@withLock null
            }
            result.body
        }
    }

    private fun executeSafeGet(urlString: String, acceptHeader: String = "application/json"): String? {
        return executeSafeGetDetailed(urlString, acceptHeader).body
    }

    private fun executeSafeGetDetailed(
        urlString: String,
        acceptHeader: String = "application/json"
    ): SafeHttpResponse {
        val parsed = urlString.toHttpUrlOrNull() ?: return SafeHttpResponse(null, 0)
        if (parsed.scheme != "https" || parsed.host !in ALLOWED_HOSTS) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "Blocked disallowed host or non-HTTPS URL: ${parsed.host}")
            return SafeHttpResponse(null, 0)
        }
        val request = Request.Builder()
            .url(parsed)
            .header("User-Agent", USER_AGENT)
            .header("Accept", acceptHeader)
            .get()
            .build()
        return httpClient.newCall(request).execute().use { response ->
            val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
            if (!response.isSuccessful) {
                if (response.code == 429 && parsed.host in OPEN_METEO_HOSTS) {
                    triggerOpenMeteoCooldown(retryAfter)
                } else {
                    AppDebugLogger.warn(DebugCategory.WEATHER, "HTTP ${response.code} from ${parsed.host}${parsed.encodedPath}")
                    AppDebugLogger.warn(
                        if (parsed.host == "api.rainviewer.com") DebugCategory.RADAR else DebugCategory.WEATHER,
                        "HTTP ${response.code} from ${parsed.host}",
                        parsed.encodedPath
                    )
                }
                SafeHttpResponse(null, response.code, retryAfter)
            } else {
                SafeHttpResponse(response.body?.string(), response.code, retryAfter)
            }
        }
    }

    private suspend fun fetchPrimaryForecastWithFallback(
        location: GeoLocation,
        nwsPointContextDeferred: kotlinx.coroutines.Deferred<NwsPointContext>
    ): PrimaryForecastPayload {
        // 1. Primary: Open-Meteo (if not in HTTP 429 cooldown)
        if (!isOpenMeteoInCooldown()) {
            try {
                fetchOpenMeteoBestMatch(location)?.let { return it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "Open-Meteo primary failed, attempting live fallbacks: ${e.message}")
            }
        }

        // 2. Global live fallback: Official MET Norway Locationforecast 2.0 (free, worldwide, no rate-limit issues)
        try {
            val lat = String.format(Locale.US, "%.4f", location.latitude)
            val lon = String.format(Locale.US, "%.4f", location.longitude)
            val metBody = executeSafeGet(
                "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=$lat&lon=$lon"
            )
            if (!metBody.isNullOrBlank()) {
                MetNorwayParser.parseForecast(metBody, location)?.let { return it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "MET Norway fallback failed, attempting NOAA NWS fallback: ${e.message}")
        }

        // 3. US official government fallback: NOAA NWS api.weather.gov hourly + daily forecast + METAR
        try {
            val nwsCtx = runCatching { nwsPointContextDeferred.await() }
                .getOrDefault(NwsPointContext(emptyList(), null, null))
            val hourlyBody = nwsCtx.forecastHourlyUrl?.let {
                executeSafeGet(it, acceptHeader = "application/geo+json")
            }
            val dailyBody = nwsCtx.forecastDailyUrl?.let {
                executeSafeGet(it, acceptHeader = "application/geo+json")
            }
            NwsForecastFallbackParser.parseForecast(
                hourlyBody = hourlyBody,
                dailyBody = dailyBody,
                location = location,
                groundStations = nwsCtx.stations
            )?.let { return it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "NOAA NWS fallback failed: ${e.message}")
        }

        throw IllegalStateException("Weather services are temporarily unreachable. Please retry in a moment.")
    }

    private suspend fun fetchOpenMeteoBestMatch(location: GeoLocation): PrimaryForecastPayload? {
        val lat = String.format(Locale.US, "%.4f", location.latitude)
        val lon = String.format(Locale.US, "%.4f", location.longitude)
        val currentParams = listOf(
            "temperature_2m",
            "relative_humidity_2m",
            "apparent_temperature",
            "is_day",
            "precipitation",
            "weather_code",
            "cloud_cover",
            "pressure_msl",
            "wind_speed_10m",
            "wind_direction_10m",
            "wind_gusts_10m",
            "dew_point_2m"
        ).joinToString(",")

        val hourlyParams = listOf(
            "temperature_2m",
            "relative_humidity_2m",
            "precipitation_probability",
            "precipitation",
            "weather_code",
            "wind_speed_10m",
            "wind_direction_10m",
            "wind_gusts_10m",
            "visibility",
            "uv_index"
        ).joinToString(",")

        val dailyParams = listOf(
            "weather_code",
            "temperature_2m_max",
            "temperature_2m_min",
            "uv_index_max",
            "precipitation_sum",
            "precipitation_probability_max",
            "wind_speed_10m_max",
            "sunrise",
            "sunset",
            "daylight_duration"
        ).joinToString(",")

        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=$currentParams" +
            "&minutely_15=precipitation" +
            "&hourly=$hourlyParams" +
            "&daily=$dailyParams" +
            "&timezone=auto" +
            "&forecast_days=10"

        val body = executeOpenMeteoGet(url) ?: return null
        val root = JSONObject(body)
        val current = root.optJSONObject("current") ?: return null

        fun optDouble(key: String): Double? {
            if (!current.has(key) || current.isNull(key)) return null
            val v = current.optDouble(key, Double.NaN)
            return if (v.isNaN()) null else v
        }

        fun optInt(key: String): Int? = optDouble(key)?.roundToInt()

        val bestTemp = optDouble("temperature_2m") ?: 18.0
        val bestFeels = optDouble("apparent_temperature") ?: bestTemp
        val bestHumidity = optInt("relative_humidity_2m") ?: 55
        val bestDewPoint = optDouble("dew_point_2m") ?: (bestTemp - ((100 - bestHumidity) / 5.0))
        val bestWind = optDouble("wind_speed_10m") ?: 10.0
        val bestGust = optDouble("wind_gusts_10m") ?: bestWind
        val bestWindDir = optInt("wind_direction_10m") ?: 0
        val bestPressure = optDouble("pressure_msl") ?: 1013.2
        val bestCloud = optInt("cloud_cover") ?: 20
        val bestPrecip = optDouble("precipitation") ?: 0.0
        val bestCode = optInt("weather_code") ?: 0
        val bestIsDay = (optInt("is_day") ?: 1) == 1

        // Parse Hourly (next 24 hours for display + full multi-day hourly samples for waking-hours daily icons)
        val hourlyJson = root.optJSONObject("hourly")
        var currentUv = 0.0
        var currentVisibilityKm = 16.0
        val hourlyList = mutableListOf<HourlyForecastItem>()
        val extendedHourlyList = mutableListOf<HourlyForecastItem>()
        val allHourlyByDate = LinkedHashMap<String, MutableList<RawHourlySample>>()
        val currentTimeStr = current.optString("time", "")
        val currentHour24 = currentTimeStr.substringAfter("T", "").take(2).toIntOrNull() ?: 12

        if (hourlyJson != null) {
            val times = hourlyJson.optJSONArray("time")
            val temps = hourlyJson.optJSONArray("temperature_2m_best_match")
                ?: hourlyJson.optJSONArray("temperature_2m")
            val probs = hourlyJson.optJSONArray("precipitation_probability_best_match")
                ?: hourlyJson.optJSONArray("precipitation_probability")
            val precips = hourlyJson.optJSONArray("precipitation_best_match")
                ?: hourlyJson.optJSONArray("precipitation")
            val codes = hourlyJson.optJSONArray("weather_code_best_match")
                ?: hourlyJson.optJSONArray("weather_code")
            val winds = hourlyJson.optJSONArray("wind_speed_10m_best_match")
                ?: hourlyJson.optJSONArray("wind_speed_10m")
            val windDirs = hourlyJson.optJSONArray("wind_direction_10m_best_match")
                ?: hourlyJson.optJSONArray("wind_direction_10m")
            val windGusts = hourlyJson.optJSONArray("wind_gusts_10m_best_match")
                ?: hourlyJson.optJSONArray("wind_gusts_10m")
            val humidities = hourlyJson.optJSONArray("relative_humidity_2m_best_match")
                ?: hourlyJson.optJSONArray("relative_humidity_2m")
            val uvs = hourlyJson.optJSONArray("uv_index_best_match")
                ?: hourlyJson.optJSONArray("uv_index")
            val visibilities = hourlyJson.optJSONArray("visibility_best_match")
                ?: hourlyJson.optJSONArray("visibility")

            val currentHourPrefix = currentTimeStr.take(13)
            var startIdx = 0
            if (times != null && currentHourPrefix.length == 13) {
                for (i in 0 until times.length()) {
                    if (times.optString(i).startsWith(currentHourPrefix)) {
                        startIdx = i
                        break
                    }
                }
            }

            if (uvs != null && startIdx < uvs.length() && !uvs.isNull(startIdx)) {
                currentUv = uvs.optDouble(startIdx, 0.0)
            }
            if (visibilities != null && startIdx < visibilities.length() && !visibilities.isNull(startIdx)) {
                currentVisibilityKm = (visibilities.optDouble(startIdx, 16000.0) / 1000.0).coerceAtLeast(0.5)
            }

            if (times != null && temps != null) {
                // Collect every hourly sample across all 10 forecast days for waking-hours daily logic & day-tap breakdown
                for (i in 0 until times.length()) {
                    val iso = times.optString(i)
                    if (iso.length < 13 || !iso.contains("T")) continue
                    val dateKey = iso.substringBefore("T")
                    val hr24 = iso.substringAfter("T").take(2).toIntOrNull() ?: continue
                    val hrCode = codes?.optInt(i, bestCode) ?: bestCode
                    val hrProb = probs?.optInt(i, 0) ?: 0
                    val hrPrecip = precips?.optDouble(i, 0.0)?.takeUnless { it.isNaN() } ?: 0.0
                    val sample = RawHourlySample(
                        dateIso = dateKey,
                        hour24 = hr24,
                        weatherCode = hrCode,
                        precipProbability = hrProb,
                        precipitationMm = hrPrecip
                    )
                    allHourlyByDate.getOrPut(dateKey) { mutableListOf() }.add(sample)

                    val tempVal = temps.optDouble(i, bestTemp)
                    if (!tempVal.isNaN()) {
                        val hrWind = winds?.optDouble(i, bestWind)?.takeUnless { it.isNaN() } ?: bestWind
                        val item = HourlyForecastItem(
                            timeIso = iso,
                            hourLabel = if (i == startIdx) "Now" else formatHourLabel(iso),
                            temperatureC = tempVal,
                            precipProbability = hrProb,
                            precipitationMm = hrPrecip,
                            windSpeedKmh = hrWind,
                            weatherCode = hrCode,
                            windDirectionDeg = windDirs?.optInt(i, bestWindDir) ?: bestWindDir,
                            windGustKmh = windGusts?.optDouble(i, hrWind * 1.25)?.takeUnless { it.isNaN() } ?: (hrWind * 1.25),
                            humidityPercent = humidities?.optInt(i, bestHumidity) ?: bestHumidity,
                            uvIndex = uvs?.optDouble(i, 0.0)?.takeUnless { it.isNaN() } ?: 0.0
                        )
                        extendedHourlyList.add(item)
                        if (i in startIdx until (startIdx + 24)) {
                            hourlyList.add(item)
                        }
                    }
                }
            }
        }

        // Parse 10-Day Daily using waking-hours dominant condition + time-aware Today calculation
        val dailyJson = root.optJSONObject("daily")
        val dailyList = mutableListOf<DailyForecastItem>()
        if (dailyJson != null) {
            val dates = dailyJson.optJSONArray("time")
            val maxTemps = dailyJson.optJSONArray("temperature_2m_max_best_match")
                ?: dailyJson.optJSONArray("temperature_2m_max")
            val minTemps = dailyJson.optJSONArray("temperature_2m_min_best_match")
                ?: dailyJson.optJSONArray("temperature_2m_min")
            val codes = dailyJson.optJSONArray("weather_code_best_match")
                ?: dailyJson.optJSONArray("weather_code")
            val probs = dailyJson.optJSONArray("precipitation_probability_max_best_match")
                ?: dailyJson.optJSONArray("precipitation_probability_max")
            val sums = dailyJson.optJSONArray("precipitation_sum_best_match")
                ?: dailyJson.optJSONArray("precipitation_sum")
            val uvMax = dailyJson.optJSONArray("uv_index_max_best_match")
                ?: dailyJson.optJSONArray("uv_index_max")
            val windMax = dailyJson.optJSONArray("wind_speed_10m_max_best_match")
                ?: dailyJson.optJSONArray("wind_speed_10m_max")

            if (dates != null && maxTemps != null && minTemps != null) {
                for (i in 0 until dates.length()) {
                    val iso = dates.optString(i)
                    val hi = maxTemps.optDouble(i, bestTemp)
                    val lo = minTemps.optDouble(i, bestTemp - 5.0)
                    if (hi.isNaN() || lo.isNaN()) continue
                    val rawCode = codes?.optInt(i, bestCode) ?: bestCode
                    val rawProb = probs?.optInt(i, 0) ?: 0
                    val rawSum = sums?.optDouble(i, 0.0)?.takeUnless { it.isNaN() } ?: 0.0
                    val resolved = DailyWeatherSummaryEngine.resolveDay(
                        isToday = i == 0,
                        currentHour24 = currentHour24,
                        daySamples = allHourlyByDate[iso].orEmpty(),
                        fallbackCode = rawCode,
                        fallbackPrecipProb = rawProb,
                        fallbackPrecipSumMm = rawSum
                    )
                    dailyList.add(
                        DailyForecastItem(
                            dateIso = iso,
                            dayLabel = if (i == 0) "Today" else formatDayLabel(iso),
                            tempMaxC = hi,
                            tempMinC = lo,
                            precipProbability = resolved.precipProbability,
                            precipitationSumMm = resolved.precipitationSumMm,
                            uvIndexMax = uvMax?.optDouble(i, 0.0)?.takeUnless { it.isNaN() } ?: 0.0,
                            windMaxKmh = windMax?.optDouble(i, bestWind)?.takeUnless { it.isNaN() } ?: bestWind,
                            weatherCode = resolved.weatherCode,
                            secondaryPrecipBadge = resolved.secondaryPrecipBadge,
                            isTimeAwareRemaining = resolved.isTimeAwareRemaining
                        )
                    )
                }
            }
        }

        // Parse Sunrise / Sunset Daylight Progress
        var daylightTelemetry: DaylightTelemetry? = null
        if (dailyJson != null) {
            val sunrises = dailyJson.optJSONArray("sunrise_best_match") ?: dailyJson.optJSONArray("sunrise")
            val sunsets = dailyJson.optJSONArray("sunset_best_match") ?: dailyJson.optJSONArray("sunset")
            val durations = dailyJson.optJSONArray("daylight_duration_best_match")
                ?: dailyJson.optJSONArray("daylight_duration")
            val sunriseIso = sunrises?.optString(0).orEmpty()
            val sunsetIso = sunsets?.optString(0).orEmpty()
            val currentIso = current.optString("time", "")
            if (sunriseIso.contains("T") && sunsetIso.contains("T")) {
                val sunriseMins = isoTimeToMinutesOfDay(sunriseIso)
                val sunsetMins = isoTimeToMinutesOfDay(sunsetIso)
                val currentMins = isoTimeToMinutesOfDay(currentIso)
                val span = (sunsetMins - sunriseMins).coerceAtLeast(1)
                val progress = ((currentMins - sunriseMins).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val durSec = durations?.optDouble(0, span * 60.0)
                    ?.takeUnless { it.isNaN() } ?: (span * 60.0)
                daylightTelemetry = DaylightTelemetry(
                    sunriseIso = sunriseIso,
                    sunsetIso = sunsetIso,
                    sunriseLabel = formatClockTime(sunriseIso),
                    sunsetLabel = formatClockTime(sunsetIso),
                    daylightDurationSeconds = durSec,
                    progressFraction = progress,
                    isDaytime = bestIsDay
                )
            }
        }

        // Parse 15-Minute Precipitation Nowcast (next 3 hours = 12 intervals)
        val precipNowcast = mutableListOf<PrecipNowcastPoint>()
        val minutelyJson = root.optJSONObject("minutely_15")
        val currentIsoTime = current.optString("time", "")
        if (minutelyJson != null) {
            val mTimes = minutelyJson.optJSONArray("time")
            val mPrecip = minutelyJson.optJSONArray("precipitation_best_match")
                ?: minutelyJson.optJSONArray("precipitation")
            if (mTimes != null && mPrecip != null && mTimes.length() > 0) {
                var startIdx = 0
                if (currentIsoTime.length >= 16) {
                    for (i in 0 until mTimes.length()) {
                        if (mTimes.optString(i) >= currentIsoTime.take(16)) {
                            startIdx = i
                            break
                        }
                    }
                }
                val endIdx = minOf(startIdx + 12, mTimes.length())
                for (i in startIdx until endIdx) {
                    val step = i - startIdx
                    val offsetMin = step * 15
                    val mm15 = mPrecip.optDouble(i, 0.0).takeUnless { it.isNaN() } ?: 0.0
                    precipNowcast.add(
                        PrecipNowcastPoint(
                            timeIso = mTimes.optString(i),
                            offsetMinutes = offsetMin,
                            label = if (offsetMin == 0) "Now" else "+${offsetMin}m",
                            precipitationMmPerHour = (mm15 * 4.0).coerceAtLeast(0.0)
                        )
                    )
                }
            }
        }
        // Fallback to hourly precipitation if minutely_15 is unavailable for region
        if (precipNowcast.isEmpty() && hourlyList.isNotEmpty()) {
            hourlyList.take(6).forEachIndexed { idx, h ->
                precipNowcast.add(
                    PrecipNowcastPoint(
                        timeIso = h.timeIso,
                        offsetMinutes = idx * 60,
                        label = if (idx == 0) "Now" else "+${idx}h",
                        precipitationMmPerHour = h.precipitationMm.coerceAtLeast(0.0)
                    )
                )
            }
        }

        val baseConsensus = ConsensusMetrics(
            temperatureC = bestTemp,
            feelsLikeC = bestFeels,
            humidityPercent = bestHumidity,
            dewPointC = bestDewPoint,
            windSpeedKmh = bestWind,
            windGustKmh = bestGust,
            windDirectionDeg = bestWindDir,
            pressureHpa = bestPressure,
            uvIndex = currentUv,
            cloudCoverPercent = bestCloud,
            precipitationMm = bestPrecip,
            visibilityKm = currentVisibilityKm,
            weatherCode = bestCode,
            conditionTitle = WeatherFormatters.wmoConditionTitle(bestCode),
            isDay = bestIsDay,
            agreementScorePercent = 94,
            tempSpreadC = 0.0,
            activeStationCount = 1
        )

        return PrimaryForecastPayload(
            baseConsensus = baseConsensus,
            hourly = hourlyList,
            daily = dailyList,
            daylight = daylightTelemetry,
            precipNowcast = precipNowcast,
            providerName = "Open-Meteo",
            extendedHourly = extendedHourlyList
        )
    }

    /**
     * Consolidates ECMWF, NOAA GFS, and DWD ICON into a SINGLE Open-Meteo multi-model HTTP request
     * to prevent concurrent HTTP 429 rate-limit bursts.
     */
    private suspend fun fetchNumericalModelStations(
        location: GeoLocation
    ): Pair<List<StationReading>, List<ModelHourlyProjection>> {
        if (isOpenMeteoInCooldown()) return emptyList<StationReading>() to emptyList()
        return try {
            val lat = String.format(Locale.US, "%.4f", location.latitude)
            val lon = String.format(Locale.US, "%.4f", location.longitude)
            val vars = "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m"
            val hourlyVars = "temperature_2m,precipitation_probability,precipitation"
            val specs = listOf(
                Triple("ecmwf_ifs025", "ECMWF-IFS", "ECMWF IFS Global (0.25°)"),
                Triple("gfs_seamless", "NOAA-GFS", "NOAA GFS Seamless"),
                Triple("icon_seamless", "DWD-ICON", "DWD ICON Atmospheric")
            )
            val modelsCsv = specs.joinToString(",") { it.first }
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat&longitude=$lon" +
                "&current=$vars" +
                "&hourly=$hourlyVars" +
                "&models=$modelsCsv&timezone=auto&forecast_days=2"
            val body = executeOpenMeteoGet(url) ?: return emptyList<StationReading>() to emptyList()
            val root = JSONObject(body)
            val cur = root.optJSONObject("current") ?: return emptyList<StationReading>() to emptyList()
            val hJson = root.optJSONObject("hourly")
            val hTimes = hJson?.optJSONArray("time")
            val curPrefix = cur.optString("time", "").take(13)
            var startIdx = 0
            if (hTimes != null && curPrefix.length == 13) {
                for (i in 0 until hTimes.length()) {
                    if (hTimes.optString(i).startsWith(curPrefix)) {
                        startIdx = i
                        break
                    }
                }
            }

            val stations = mutableListOf<StationReading>()
            val projections = mutableListOf<ModelHourlyProjection>()

            specs.forEach { (modelParam, stationId, displayName) ->
                fun optModelDouble(baseKey: String): Double? {
                    val keyed = "${baseKey}_$modelParam"
                    val key = if (cur.has(keyed) && !cur.isNull(keyed)) keyed else baseKey
                    if (!cur.has(key) || cur.isNull(key)) return null
                    val v = cur.optDouble(key, Double.NaN)
                    return if (v.isNaN()) null else v
                }

                val temp = optModelDouble("temperature_2m") ?: return@forEach
                val code = optModelDouble("weather_code")?.roundToInt() ?: 0
                stations.add(
                    StationReading(
                        stationId = stationId,
                        stationName = displayName,
                        sourceType = StationSourceType.NUMERICAL_MODEL,
                        temperatureC = temp,
                        feelsLikeC = optModelDouble("apparent_temperature"),
                        humidityPercent = optModelDouble("relative_humidity_2m")?.roundToInt(),
                        windSpeedKmh = optModelDouble("wind_speed_10m"),
                        windDirectionDeg = optModelDouble("wind_direction_10m")?.roundToInt(),
                        pressureHpa = optModelDouble("pressure_msl"),
                        conditionLabel = WeatherFormatters.wmoConditionTitle(code),
                        distanceKm = null,
                        observedAtLabel = "Model Sync",
                        weight = 1.0
                    )
                )

                if (hJson != null && hTimes != null) {
                    val hTemps = hJson.optJSONArray("temperature_2m_$modelParam")
                        ?: hJson.optJSONArray("temperature_2m")
                    val hProbs = hJson.optJSONArray("precipitation_probability_$modelParam")
                        ?: hJson.optJSONArray("precipitation_probability")
                    val hPrecips = hJson.optJSONArray("precipitation_$modelParam")
                        ?: hJson.optJSONArray("precipitation")
                    if (hTemps != null) {
                        val endIdx = minOf(startIdx + 24, hTimes.length())
                        val tList = mutableListOf<Double>()
                        val pList = mutableListOf<Int>()
                        val mmList = mutableListOf<Double>()
                        for (i in startIdx until endIdx) {
                            val t = hTemps.optDouble(i, Double.NaN)
                            if (t.isNaN()) continue
                            tList.add(t)
                            pList.add(hProbs?.optInt(i, 0) ?: 0)
                            mmList.add(hPrecips?.optDouble(i, 0.0)?.takeUnless { it.isNaN() } ?: 0.0)
                        }
                        if (tList.size >= 2) {
                            projections.add(
                                ModelHourlyProjection(
                                    modelId = stationId,
                                    displayName = displayName,
                                    hourlyTempsC = tList,
                                    hourlyPrecipProbs = pList,
                                    hourlyPrecipMm = mmList
                                )
                            )
                        }
                    }
                }
            }
            stations to projections
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "Multi-model ensemble unavailable", e.message)
            emptyList<StationReading>() to emptyList()
        }
    }

    private suspend fun fetchAirQualityAndPollen(location: GeoLocation): AirQualityMetrics? {
        if (isOpenMeteoInCooldown()) return null
        return try {
            val lat = String.format(Locale.US, "%.4f", location.latitude)
            val lon = String.format(Locale.US, "%.4f", location.longitude)
            val currentVars = listOf(
                "us_aqi",
                "pm2_5",
                "pm10",
                "ozone",
                "nitrogen_dioxide",
                "uv_index",
                "uv_index_clear_sky",
                "alder_pollen",
                "birch_pollen",
                "grass_pollen",
                "mugwort_pollen",
                "olive_pollen",
                "ragweed_pollen"
            ).joinToString(",")
            val hourlyPollenVars = "alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen"
            val url = "https://air-quality-api.open-meteo.com/v1/air-quality" +
                "?latitude=$lat&longitude=$lon&current=$currentVars&hourly=$hourlyPollenVars&forecast_days=5&timezone=auto"
            val body = executeOpenMeteoGet(url) ?: return null
            val root = JSONObject(body)
            val current = root.optJSONObject("current") ?: return null

            fun optVal(key: String): Double? {
                if (!current.has(key) || current.isNull(key)) return null
                val v = current.optDouble(key, Double.NaN)
                return if (v.isNaN()) null else v
            }

            val aqi = optVal("us_aqi")?.roundToInt() ?: return null
            val treeMax = listOfNotNull(optVal("alder_pollen"), optVal("birch_pollen"), optVal("olive_pollen")).maxOrNull()
            val weedMax = listOfNotNull(optVal("mugwort_pollen"), optVal("ragweed_pollen")).maxOrNull()

            // Aggregate 5-day hourly pollen peaks into daily 0..4 levels for Grass, Tree, and Weed
            val dailyPollen = mutableListOf<DailyPollenDay>()
            val hObj = root.optJSONObject("hourly")
            val hTimes = hObj?.optJSONArray("time")
            if (hObj != null && hTimes != null && hTimes.length() > 0) {
                val hGrass = hObj.optJSONArray("grass_pollen")
                val hAlder = hObj.optJSONArray("alder_pollen")
                val hBirch = hObj.optJSONArray("birch_pollen")
                val hOlive = hObj.optJSONArray("olive_pollen")
                val hMugwort = hObj.optJSONArray("mugwort_pollen")
                val hRagweed = hObj.optJSONArray("ragweed_pollen")

                val dayBuckets = LinkedHashMap<String, Triple<Double, Double, Double>>()
                for (i in 0 until hTimes.length()) {
                    val dateIso = hTimes.optString(i).substringBefore("T")
                    if (dateIso.length < 10) continue
                    val g = hGrass?.optDouble(i, Double.NaN)?.takeUnless { it.isNaN() } ?: 0.0
                    val t = listOfNotNull(
                        hAlder?.optDouble(i, Double.NaN)?.takeUnless { it.isNaN() },
                        hBirch?.optDouble(i, Double.NaN)?.takeUnless { it.isNaN() },
                        hOlive?.optDouble(i, Double.NaN)?.takeUnless { it.isNaN() }
                    ).maxOrNull() ?: 0.0
                    val w = listOfNotNull(
                        hMugwort?.optDouble(i, Double.NaN)?.takeUnless { it.isNaN() },
                        hRagweed?.optDouble(i, Double.NaN)?.takeUnless { it.isNaN() }
                    ).maxOrNull() ?: 0.0
                    val prev = dayBuckets[dateIso]
                    dayBuckets[dateIso] = if (prev == null) {
                        Triple(g, t, w)
                    } else {
                        Triple(maxOf(prev.first, g), maxOf(prev.second, t), maxOf(prev.third, w))
                    }
                }
                dayBuckets.entries.take(5).forEachIndexed { idx, (dateIso, peaks) ->
                    dailyPollen.add(
                        DailyPollenDay(
                            dateIso = dateIso,
                            dayLabel = if (idx == 0) "Today" else formatDayLabel(dateIso),
                            grassLevel = DailyPollenDay.grainsToLevel(peaks.first),
                            treeLevel = DailyPollenDay.grainsToLevel(peaks.second),
                            weedLevel = DailyPollenDay.grainsToLevel(peaks.third)
                        )
                    )
                }
            }

            AirQualityMetrics(
                usAqi = aqi.coerceIn(0, 500),
                pm25 = optVal("pm2_5"),
                pm10 = optVal("pm10"),
                ozone = optVal("ozone"),
                nitrogenDioxide = optVal("nitrogen_dioxide"),
                uvIndex = optVal("uv_index"),
                uvIndexClearSky = optVal("uv_index_clear_sky"),
                treePollen = treeMax,
                grassPollen = optVal("grass_pollen"),
                weedPollen = weedMax,
                dailyPollenForecast = dailyPollen
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "Air quality telemetry unavailable", e.message)
            null
        }
    }

    private suspend fun fetchRegionalSpatialField(location: GeoLocation): List<SpatialFieldPoint> {
        if (isOpenMeteoInCooldown()) return emptyList()
        return try {
            val dLat = 0.85
            val dLon = (0.85 / cos(Math.toRadians(location.latitude)).coerceAtLeast(0.25)).coerceIn(0.6, 2.2)
            val points = listOf(
                Triple("Center", location.latitude, location.longitude),
                Triple("North", (location.latitude + dLat).coerceIn(-80.0, 80.0), location.longitude),
                Triple("South", (location.latitude - dLat).coerceIn(-80.0, 80.0), location.longitude),
                Triple("East", location.latitude, ((location.longitude + dLon + 540.0) % 360.0) - 180.0),
                Triple("West", location.latitude, ((location.longitude - dLon + 540.0) % 360.0) - 180.0)
            )
            val lats = points.joinToString(",") { String.format(Locale.US, "%.3f", it.second) }
            val lons = points.joinToString(",") { String.format(Locale.US, "%.3f", it.third) }
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lats&longitude=$lons&current=temperature_2m,wind_speed_10m,wind_direction_10m,precipitation,weather_code,wind_gusts_10m&daily=precipitation_sum&forecast_days=1&timezone=auto"
            val body = executeOpenMeteoGet(url) ?: return emptyList()
            val trimmed = body.trim()
            val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray().put(JSONObject(trimmed))
            buildList {
                for (i in 0 until minOf(arr.length(), points.size)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val cur = item.optJSONObject("current") ?: continue
                    val temp = cur.optDouble("temperature_2m", Double.NaN)
                    val wind = cur.optDouble("wind_speed_10m", Double.NaN)
                    val dir = cur.optDouble("wind_direction_10m", 270.0)
                    val precipNow = cur.optDouble("precipitation", 0.0).takeUnless { it.isNaN() } ?: 0.0
                    val codeNow = cur.optInt("weather_code", 0)
                    val gustNow = cur.optDouble("wind_gusts_10m", 0.0).takeUnless { it.isNaN() } ?: 0.0
                    val accumMm = item.optJSONObject("daily")
                        ?.optJSONArray("precipitation_sum")
                        ?.optDouble(0, 0.0)
                        ?.takeUnless { it.isNaN() } ?: 0.0
                    if (temp.isNaN() || wind.isNaN()) continue
                    add(
                        SpatialFieldPoint(
                            label = points[i].first,
                            latitude = points[i].second,
                            longitude = points[i].third,
                            temperatureC = temp,
                            windSpeedKmh = wind,
                            windDirectionDeg = dir.roundToInt(),
                            dailyPrecipSumMm = accumMm.coerceAtLeast(0.0),
                            precipRateMmPerHour = precipNow.coerceAtLeast(0.0),
                            weatherCode = codeNow,
                            windGustKmh = gustNow.coerceAtLeast(0.0)
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.RADAR, "Regional temp/wind field unavailable", e.message)
            emptyList()
        }
    }

    private fun fetchWsr88dStationCatalog(): List<RadarStationInfo> {
        cachedWsr88dCatalog?.takeIf { it.isNotEmpty() }?.let { return it }
        return try {
            val body = executeSafeGet(
                "https://api.weather.gov/radar/stations?stationType=WSR-88D",
                acceptHeader = "application/geo+json"
            ) ?: return emptyList()
            val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
            val parsed = buildList {
                for (i in 0 until features.length()) {
                    val feature = features.optJSONObject(i) ?: continue
                    val props = feature.optJSONObject("properties") ?: continue
                    val id = props.optString("id").trim().uppercase(Locale.US)
                    if (RadarStationLayerEngine.toIemRidgeSiteCode(id) == null) continue
                    val name = props.optString("name", id).ifBlank { id }
                    val stationType = props.optString("stationType", "WSR-88D").ifBlank { "WSR-88D" }
                    val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                    val lon = coords.optDouble(0, Double.NaN)
                    val lat = coords.optDouble(1, Double.NaN)
                    if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
                    add(
                        RadarStationInfo(
                            id = id,
                            name = name,
                            stationType = stationType,
                            latitude = lat,
                            longitude = lon
                        )
                    )
                }
            }
            if (parsed.isNotEmpty()) {
                cachedWsr88dCatalog = parsed
                AppDebugLogger.info(
                    DebugCategory.RADAR,
                    "Loaded ${parsed.size} live NWS WSR-88D radar towers"
                )
            }
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.RADAR, "WSR-88D radar station catalog unavailable", e.message)
            emptyList()
        }
    }

    private data class NwsPointContext(
        val stations: List<StationReading>,
        val primaryRadarStationId: String?,
        val stateCode: String?,
        val forecastHourlyUrl: String? = null,
        val forecastDailyUrl: String? = null
    )

    private suspend fun fetchNwsGroundStationsAndPrimaryRadar(location: GeoLocation): NwsPointContext =
        coroutineScope {
            try {
                val lat = String.format(Locale.US, "%.4f", location.latitude)
                val lon = String.format(Locale.US, "%.4f", location.longitude)
                val pointsBody = executeSafeGet(
                    "https://api.weather.gov/points/$lat,$lon",
                    acceptHeader = "application/geo+json"
                ) ?: return@coroutineScope NwsPointContext(emptyList(), null, null)

                val pointsProps = JSONObject(pointsBody).optJSONObject("properties")
                val primaryRadarStation = pointsProps
                    ?.optString("radarStation")
                    ?.trim()
                    ?.uppercase(Locale.US)
                    ?.takeIf { RadarStationLayerEngine.toIemRidgeSiteCode(it) != null }

                val stateCode = pointsProps
                    ?.optJSONObject("relativeLocation")
                    ?.optJSONObject("properties")
                    ?.optString("state")
                    ?.trim()
                    ?.uppercase(Locale.US)
                    ?.takeIf { it.matches(Regex("^[A-Z]{2}$")) }

                val forecastHourlyUrl = pointsProps
                    ?.optString("forecastHourly")
                    ?.takeIf { it.startsWith("https://api.weather.gov/") }
                val forecastDailyUrl = pointsProps
                    ?.optString("forecast")
                    ?.takeIf { it.startsWith("https://api.weather.gov/") }

                val stationsUrl = pointsProps
                    ?.optString("observationStations")
                    ?.takeIf { it.startsWith("https://api.weather.gov/") }
                    ?: return@coroutineScope NwsPointContext(
                        emptyList(), primaryRadarStation, stateCode, forecastHourlyUrl, forecastDailyUrl
                    )

                val stationsBody = executeSafeGet(stationsUrl, acceptHeader = "application/geo+json")
                    ?: return@coroutineScope NwsPointContext(
                        emptyList(), primaryRadarStation, stateCode, forecastHourlyUrl, forecastDailyUrl
                    )
                val features = JSONObject(stationsBody).optJSONArray("features")
                    ?: return@coroutineScope NwsPointContext(
                        emptyList(), primaryRadarStation, stateCode, forecastHourlyUrl, forecastDailyUrl
                    )

                data class CandidateStation(
                    val id: String,
                    val name: String,
                    val distanceKm: Double?,
                    val lat: Double?,
                    val lon: Double?
                )

                val candidateStations = buildList {
                    val maxCandidates = minOf(5, features.length())
                    for (i in 0 until maxCandidates) {
                        val feature = features.optJSONObject(i) ?: continue
                        val props = feature.optJSONObject("properties") ?: continue
                        val stationId = props.optString("stationIdentifier").takeIf { it.isNotBlank() } ?: continue
                        val stationName = props.optString("name", stationId)
                        val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates")
                        val stLon = coords?.optDouble(0, Double.NaN) ?: Double.NaN
                        val stLat = coords?.optDouble(1, Double.NaN) ?: Double.NaN
                        val validCoords = !stLat.isNaN() && !stLon.isNaN()
                        val distKm = if (validCoords) {
                            haversineKm(location.latitude, location.longitude, stLat, stLon)
                        } else null
                        add(
                            CandidateStation(
                                id = stationId,
                                name = stationName,
                                distanceKm = distKm,
                                lat = if (validCoords) stLat else null,
                                lon = if (validCoords) stLon else null
                            )
                        )
                    }
                }

                val readings = candidateStations.map { candidate ->
                    async {
                        val safeId = candidate.id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                        val obsBody = executeSafeGet(
                            "https://api.weather.gov/stations/$safeId/observations/latest",
                            acceptHeader = "application/geo+json"
                        ) ?: return@async null
                        val props = JSONObject(obsBody).optJSONObject("properties") ?: return@async null
                        val tempObj = props.optJSONObject("temperature")
                        val tempVal = tempObj?.optDouble("value", Double.NaN) ?: Double.NaN
                        if (tempVal.isNaN()) return@async null

                        val humidityVal = props.optJSONObject("relativeHumidity")
                            ?.optDouble("value", Double.NaN)
                            ?.takeUnless { it.isNaN() }
                            ?.roundToInt()

                        val windObj = props.optJSONObject("windSpeed")
                        val windVal = windObj?.optDouble("value", Double.NaN)?.takeUnless { it.isNaN() }
                        val windUnit = windObj?.optString("unitCode", "") ?: ""
                        val windKmh = windVal?.let {
                            if (windUnit.contains("m_s-1")) it * 3.6 else it
                        }

                        val windDir = props.optJSONObject("windDirection")
                            ?.optDouble("value", Double.NaN)
                            ?.takeUnless { it.isNaN() }
                            ?.roundToInt()

                        val pressurePa = props.optJSONObject("barometricPressure")
                            ?.optDouble("value", Double.NaN)
                            ?.takeUnless { it.isNaN() }
                        val pressureHpa = pressurePa?.let { it / 100.0 }

                        val textDesc = props.optString("textDescription", "").ifBlank { "METAR Active" }

                        StationReading(
                            stationId = safeId,
                            stationName = candidate.name,
                            sourceType = StationSourceType.GROUND_METAR,
                            temperatureC = tempVal,
                            feelsLikeC = null,
                            humidityPercent = humidityVal,
                            windSpeedKmh = windKmh,
                            windDirectionDeg = windDir,
                            pressureHpa = pressureHpa,
                            conditionLabel = textDesc,
                            distanceKm = candidate.distanceKm,
                            observedAtLabel = "METAR Live",
                            weight = 1.6,
                            latitude = candidate.lat,
                            longitude = candidate.lon
                        )
                    }
                }.awaitAll().filterNotNull()
                NwsPointContext(readings, primaryRadarStation, stateCode, forecastHourlyUrl, forecastDailyUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "NWS ground station telemetry unavailable for coordinates")
                NwsPointContext(emptyList(), null, null)
            }
        }

    private fun parseNwsAlertFeature(
        feature: JSONObject,
        fallbackId: String,
        fallbackArea: String
    ): Triple<SevereAlert, Boolean, List<String>>? {
        val props = feature.optJSONObject("properties") ?: return null
        val id = props.optString("id", fallbackId).ifBlank { fallbackId }
        val event = props.optString("event", "Weather Advisory")
        val severityRaw = props.optString("severity", "Minor")
        val severity = when (severityRaw.lowercase(Locale.US)) {
            "extreme" -> AlertSeverity.EXTREME
            "severe" -> AlertSeverity.SEVERE
            "moderate" -> AlertSeverity.MODERATE
            else -> AlertSeverity.MINOR
        }
        val inlinePolys = parseGeoJsonPolygons(feature.optJSONObject("geometry"))
        val zoneUrls = buildList {
            val zones = props.optJSONArray("affectedZones")
            if (zones != null) {
                for (zIdx in 0 until minOf(2, zones.length())) {
                    val u = zones.optString(zIdx)
                    if (u.startsWith("https://api.weather.gov/zones/")) {
                        add(u)
                    }
                }
            }
        }

        // Parse official NOAA NWS CAP storm tracking parameters (motion vector, hail, gust, tornado tag)
        val params = props.optJSONObject("parameters")
        val motionRaw = params?.optJSONArray("eventMotionDescription")?.optString(0)
        val parsedMotion = StormCellTrackerEngine.parseNwsEventMotion(motionRaw)
        val maxHailInches = params?.optJSONArray("maxHailSize")
            ?.optString(0)
            ?.trim()
            ?.toDoubleOrNull()
            ?.takeIf { it in 0.25..8.0 }
        val maxWindGustKmh = params?.optJSONArray("maxWindGust")
            ?.optString(0)
            ?.let { rawGust ->
                Regex("""(\d{2,3})""").find(rawGust)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            }
            ?.takeIf { it in 20.0..220.0 }
            ?.let { mph -> mph * 1.60934 }
        val tornadoTag = params?.optJSONArray("tornadoDetection")
            ?.optString(0)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.take(40)

        val alert = SevereAlert(
            id = id,
            event = event,
            severity = severity,
            certainty = props.optString("certainty", "Observed"),
            urgency = props.optString("urgency", "Expected"),
            headline = props.optString("headline", event).ifBlank { event },
            description = props.optString("description", "").trim(),
            instruction = props.optString("instruction", "").trim(),
            areaDesc = props.optString("areaDesc", fallbackArea),
            senderName = props.optString("senderName", "National Weather Service"),
            effectiveIso = props.optString("effective", ""),
            expiresIso = props.optString("expires", ""),
            polygons = inlinePolys,
            stormMotion = parsedMotion,
            maxHailInches = maxHailInches,
            maxWindGustKmh = maxWindGustKmh,
            tornadoTag = tornadoTag
        )
        return Triple(alert, inlinePolys.isEmpty(), zoneUrls)
    }

    private fun fetchRegionalSevereStormWarnings(
        location: GeoLocation,
        stateCode: String?
    ): List<SevereAlert> {
        if (stateCode == null || !stateCode.matches(Regex("^[A-Z]{2}$"))) return emptyList()
        return try {
            val url = "https://api.weather.gov/alerts/active" +
                "?area=$stateCode&status=actual&message_type=alert" +
                "&event=Tornado%20Warning,Severe%20Thunderstorm%20Warning,Flash%20Flood%20Warning"
            val body = executeSafeGet(url, acceptHeader = "application/geo+json") ?: return emptyList()
            val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
            buildList {
                val maxFeatures = minOf(25, features.length())
                for (i in 0 until maxFeatures) {
                    val f = features.optJSONObject(i) ?: continue
                    val parsed = parseNwsAlertFeature(f, "nws_reg_$i", location.displayTitle) ?: continue
                    val alert = parsed.first
                    if (alert.stormMotion != null || alert.polygons.isNotEmpty()) {
                        add(alert)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.RADAR, "Regional NWS storm warnings unavailable", e.message)
            emptyList()
        }
    }

    private suspend fun fetchNwsAlerts(location: GeoLocation): List<SevereAlert> = coroutineScope {
        try {
            val lat = String.format(Locale.US, "%.4f", location.latitude)
            val lon = String.format(Locale.US, "%.4f", location.longitude)
            val body = executeSafeGet(
                "https://api.weather.gov/alerts/active?point=$lat,$lon",
                acceptHeader = "application/geo+json"
            ) ?: return@coroutineScope emptyList()
            val features = JSONObject(body).optJSONArray("features") ?: return@coroutineScope emptyList()

            val rawItems = buildList {
                for (i in 0 until features.length()) {
                    val f = features.optJSONObject(i) ?: continue
                    val parsed = parseNwsAlertFeature(f, "nws_$i", location.displayTitle) ?: continue
                    add(parsed)
                }
            }

            // Enrich up to 3 alerts lacking inline geometry by fetching their official NWS zone GeoJSON
            var zoneFetchBudget = 3
            rawItems.map { (alert, needsZone, zoneUrls) ->
                if (needsZone && zoneUrls.isNotEmpty() && zoneFetchBudget > 0) {
                    zoneFetchBudget--
                    async {
                        val fetchedPolys = zoneUrls.flatMap { zoneUrl ->
                            val zBody = executeSafeGet(zoneUrl, acceptHeader = "application/geo+json")
                            if (zBody != null) {
                                parseGeoJsonPolygons(JSONObject(zBody).optJSONObject("geometry"))
                            } else emptyList()
                        }
                        alert.copy(polygons = fetchedPolys)
                    }
                } else {
                    async { alert }
                }
            }.awaitAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "NWS active alerts unavailable for coordinates")
            emptyList()
        }
    }

    private fun parseGeoJsonPolygons(geometry: JSONObject?): List<List<GeoPoint>> {
        if (geometry == null) return emptyList()
        val type = geometry.optString("type", "")
        val coords = geometry.optJSONArray("coordinates") ?: return emptyList()

        fun extractRing(ringArr: JSONArray?): List<GeoPoint> {
            if (ringArr == null) return emptyList()
            val raw = buildList {
                for (i in 0 until ringArr.length()) {
                    val pt = ringArr.optJSONArray(i) ?: continue
                    val lon = pt.optDouble(0, Double.NaN)
                    val lat = pt.optDouble(1, Double.NaN)
                    if (!lat.isNaN() && !lon.isNaN()) {
                        add(GeoPoint(latitude = lat, longitude = lon))
                    }
                }
            }
            // Downsample huge county polygons cleanly for smooth 60fps Compose Canvas rendering
            if (raw.size <= 90) return raw
            val step = (raw.size / 80).coerceAtLeast(1)
            return raw.filterIndexed { idx, _ -> idx % step == 0 || idx == raw.lastIndex }
        }

        return when (type) {
            "Polygon" -> {
                val outer = extractRing(coords.optJSONArray(0))
                if (outer.size >= 3) listOf(outer) else emptyList()
            }
            "MultiPolygon" -> {
                buildList {
                    for (i in 0 until minOf(6, coords.length())) {
                        val poly = coords.optJSONArray(i) ?: continue
                        val outer = extractRing(poly.optJSONArray(0))
                        if (outer.size >= 3) add(outer)
                    }
                }
            }
            else -> emptyList()
        }
    }

    private fun fetchRainViewerRadar(): RadarMetadata? {
        return try {
            val body = executeSafeGet("https://api.rainviewer.com/public/weather-maps.json")
                ?: return null
            val root = JSONObject(body)
            val host = root.optString("host", "https://tilecache.rainviewer.com")
                .takeIf { it.startsWith("https://") } ?: "https://tilecache.rainviewer.com"
            val generated = root.optLong("generated", System.currentTimeMillis() / 1000L)

            val radarObj = root.optJSONObject("radar")
            val pastArray = radarObj?.optJSONArray("past")
            val nowcastArray = radarObj?.optJSONArray("nowcast")
            val satArray = root.optJSONObject("satellite")?.optJSONArray("infrared")

            fun parseFrames(arr: JSONArray?, isNowcast: Boolean, layer: RadarLayerType): List<RadarFrame> {
                if (arr == null) return emptyList()
                return buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val time = obj.optLong("time", 0L)
                        val path = obj.optString("path", "")
                        if (time > 0 && path.startsWith("/")) {
                            add(RadarFrame(time, path, isNowcast, layer))
                        }
                    }
                }
            }

            RadarMetadata(
                host = host,
                generatedAtEpochSec = generated,
                pastFrames = parseFrames(pastArray, false, RadarLayerType.PRECIPITATION),
                nowcastFrames = parseFrames(nowcastArray, true, RadarLayerType.PRECIPITATION),
                satelliteFrames = parseFrames(satArray, false, RadarLayerType.SATELLITE_IR)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.RADAR, "RainViewer radar metadata unavailable")
            null
        }
    }

    private fun computeMultiStationConsensus(
        baseConsensus: ConsensusMetrics,
        stations: List<StationReading>
    ): ConsensusMetrics {
        if (stations.isEmpty()) return baseConsensus

        val totalWeight = stations.sumOf { it.weight }
        val weightedTemp = stations.sumOf { it.temperatureC * it.weight } / totalWeight

        val humidityStations = stations.mapNotNull { s -> s.humidityPercent?.let { it to s.weight } }
        val weightedHumidity = if (humidityStations.isNotEmpty()) {
            (humidityStations.sumOf { it.first * it.second } / humidityStations.sumOf { it.second }).roundToInt()
        } else baseConsensus.humidityPercent

        val windStations = stations.mapNotNull { s -> s.windSpeedKmh?.let { it to s.weight } }
        val weightedWind = if (windStations.isNotEmpty()) {
            windStations.sumOf { it.first * it.second } / windStations.sumOf { it.second }
        } else baseConsensus.windSpeedKmh

        val pressureStations = stations.mapNotNull { s -> s.pressureHpa?.let { it to s.weight } }
        val weightedPressure = if (pressureStations.isNotEmpty()) {
            pressureStations.sumOf { it.first * it.second } / pressureStations.sumOf { it.second }
        } else baseConsensus.pressureHpa

        val temps = stations.map { it.temperatureC }
        val spreadC = (temps.maxOrNull() ?: weightedTemp) - (temps.minOrNull() ?: weightedTemp)
        val mean = temps.average()
        val stdDev = sqrt(temps.map { (it - mean).pow(2) }.average())

        // High agreement when stations closely concur; drops smoothly as spread/stdDev grows
        val agreement = (100.0 - (stdDev * 11.0) - (spreadC * 2.5)).roundToInt().coerceIn(55, 99)

        return baseConsensus.copy(
            temperatureC = weightedTemp,
            humidityPercent = weightedHumidity,
            windSpeedKmh = weightedWind,
            pressureHpa = weightedPressure,
            agreementScorePercent = agreement,
            tempSpreadC = spreadC,
            activeStationCount = stations.size
        )
    }

    private fun deriveGlobalSevereAdvisories(
        location: GeoLocation,
        consensus: ConsensusMetrics,
        existingNwsAlerts: List<SevereAlert>
    ): List<SevereAlert> {
        if (existingNwsAlerts.isNotEmpty()) return emptyList()
        val advisories = mutableListOf<SevereAlert>()
        if (consensus.weatherCode in listOf(95, 96, 99)) {
            advisories.add(
                SevereAlert(
                    id = "wmo_storm_${location.latitude.roundToInt()}_${location.longitude.roundToInt()}",
                    event = if (consensus.weatherCode == 95) "Thunderstorm Advisory" else "Severe Thunderstorm & Hail Risk",
                    severity = if (consensus.weatherCode == 95) AlertSeverity.MODERATE else AlertSeverity.SEVERE,
                    certainty = "Observed",
                    urgency = "Immediate",
                    headline = "Active convective thunderstorm telemetry detected across monitored stations.",
                    description = "Multi-station weather telemetry indicates active thunderstorm conditions near ${location.displayTitle} with wind gusts up to ${consensus.windGustKmh.roundToInt()} km/h.",
                    instruction = "Move indoors away from windows, monitor live Doppler radar movement, and avoid open exposed terrain.",
                    areaDesc = location.displayTitle,
                    senderName = "SkyPulse Multi-Station Telemetry",
                    effectiveIso = "Active Now",
                    expiresIso = "Monitoring"
                )
            )
        }
        if (consensus.windGustKmh >= 60.0) {
            advisories.add(
                SevereAlert(
                    id = "wmo_wind_${location.latitude.roundToInt()}_${location.longitude.roundToInt()}",
                    event = "High Wind Gust Advisory",
                    severity = if (consensus.windGustKmh >= 85.0) AlertSeverity.SEVERE else AlertSeverity.MODERATE,
                    certainty = "Observed",
                    urgency = "Expected",
                    headline = "Elevated wind gusts of ${consensus.windGustKmh.roundToInt()} km/h detected.",
                    description = "Consensus station anemometers report strong wind gusts that may impact high-profile vehicles and unsecured outdoor objects.",
                    instruction = "Secure loose outdoor items and use caution when driving on exposed roadways.",
                    areaDesc = location.displayTitle,
                    senderName = "SkyPulse Multi-Station Telemetry",
                    effectiveIso = "Active Now",
                    expiresIso = "Monitoring"
                )
            )
        }
        if (consensus.temperatureC >= 38.0) {
            advisories.add(
                SevereAlert(
                    id = "wmo_heat_${location.latitude.roundToInt()}_${location.longitude.roundToInt()}",
                    event = "Excessive Heat Advisory",
                    severity = AlertSeverity.SEVERE,
                    certainty = "Observed",
                    urgency = "Immediate",
                    headline = "Dangerous heat index detected across local stations.",
                    description = "Multi-station temperature readings exceed 38°C (100°F), creating elevated heat illness risk.",
                    instruction = "Stay hydrated, limit strenuous outdoor activity, and remain in air-conditioned spaces.",
                    areaDesc = location.displayTitle,
                    senderName = "SkyPulse Multi-Station Telemetry",
                    effectiveIso = "Active Now",
                    expiresIso = "Monitoring"
                )
            )
        }
        return advisories
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return abs(r * c)
    }

    private fun formatHourLabel(iso: String): String {
        return try {
            val hour = iso.substringAfter("T").take(2).toInt()
            when {
                hour == 0 -> "12a"
                hour < 12 -> "${hour}a"
                hour == 12 -> "12p"
                else -> "${hour - 12}p"
            }
        } catch (_: Exception) {
            iso.takeLast(5)
        }
    }

    private fun formatDayLabel(iso: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parser.parse(iso) ?: return iso
            SimpleDateFormat("EEE", Locale.US).format(date)
        } catch (_: Exception) {
            iso
        }
    }

    private fun isoTimeToMinutesOfDay(iso: String): Int {
        return try {
            val timePart = iso.substringAfter("T", "")
            val parts = timePart.split(":")
            val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val m = parts.getOrNull(1)?.take(2)?.toIntOrNull() ?: 0
            (h * 60 + m).coerceIn(0, 1440)
        } catch (_: Exception) {
            720
        }
    }

    private fun formatClockTime(iso: String): String {
        return try {
            val timePart = iso.substringAfter("T", "")
            val parts = timePart.split(":")
            val hour24 = parts.getOrNull(0)?.toIntOrNull() ?: return iso
            val min = parts.getOrNull(1)?.take(2)?.toIntOrNull() ?: 0
            val amPm = if (hour24 >= 12) "PM" else "AM"
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            String.format(Locale.US, "%d:%02d %s", hour12, min, amPm)
        } catch (_: Exception) {
            iso.takeLast(5)
        }
    }
}
