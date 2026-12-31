package com.example.desktop.platform

import com.example.data.weather.ConsensusMetrics
import com.example.data.weather.DailyForecastItem
import com.example.data.weather.GeoLocation
import com.example.data.weather.HourlyForecastItem
import com.example.data.weather.StationReading
import com.example.data.weather.StationSourceType
import com.example.data.weather.WeatherBundle
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class CachedWeatherEntry(
    val locationKey: String,
    val cachedAtMillis: Long,
    val bundle: WeatherBundle
)

/**
 * Privacy-safe offline weather cache stored locally under `%APPDATA%\SkyPulse\skypulse_offline_cache.json`.
 * Rounds coordinates to ~1 km precision (2 decimals) and stores up to 5 recent forecasts.
 */
class DesktopOfflineWeatherCache(private val store: WindowsJsonStore) {

    private companion object {
        const val KEY_CACHE_ENTRIES = "cached_bundles_json"
        const val MAX_CACHED_LOCATIONS = 5
    }

    fun saveBundle(bundle: WeatherBundle) {
        runCatching {
            val key = cacheKeyFor(bundle.location)
            val entries = loadEntriesInternal().filterNot { it.optString("key") == key }.toMutableList()
            entries.add(0, serializeBundle(bundle, key, System.currentTimeMillis()))
            val trimmed = JSONArray().apply { entries.take(MAX_CACHED_LOCATIONS).forEach(::put) }
            store.putString(KEY_CACHE_ENTRIES, trimmed.toString())
        }
    }

    fun loadBundleFor(location: GeoLocation): CachedWeatherEntry? = runCatching {
        val targetKey = cacheKeyFor(location)
        val match = loadEntriesInternal().firstOrNull { it.optString("key") == targetKey } ?: return@runCatching null
        deserializeBundle(match)
    }.getOrNull()

    fun loadMostRecent(): CachedWeatherEntry? = runCatching {
        val first = loadEntriesInternal().firstOrNull() ?: return@runCatching null
        deserializeBundle(first)
    }.getOrNull()

    fun cachedLocationCount(): Int = runCatching { loadEntriesInternal().size }.getOrDefault(0)

    fun clearAll() = store.clearAll()

    private fun loadEntriesInternal(): List<JSONObject> {
        val raw = store.getString(KEY_CACHE_ENTRIES) ?: return emptyList()
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let(::add)
            }
        }
    }

    private fun cacheKeyFor(location: GeoLocation): String {
        val lat = String.format(Locale.US, "%.2f", location.latitude)
        val lon = String.format(Locale.US, "%.2f", location.longitude)
        return "${location.name.trim().lowercase(Locale.US)}_$lat,$lon"
    }

    private fun serializeBundle(bundle: WeatherBundle, key: String, cachedAtMs: Long): JSONObject {
        val loc = bundle.location
        val c = bundle.consensus
        return JSONObject().apply {
            put("key", key)
            put("cachedAtMs", cachedAtMs)
            put("loc", JSONObject().apply {
                put("name", loc.name.take(64))
                put("region", loc.region.take(64))
                put("country", loc.country.take(64))
                put("lat", kotlin.math.round(loc.latitude * 100.0) / 100.0)
                put("lon", kotlin.math.round(loc.longitude * 100.0) / 100.0)
                put("tz", loc.timezone.take(48))
            })
            put("consensus", JSONObject().apply {
                put("temp", c.temperatureC)
                put("feels", c.feelsLikeC)
                put("hum", c.humidityPercent)
                put("dew", c.dewPointC)
                put("wind", c.windSpeedKmh)
                put("gust", c.windGustKmh)
                put("wdir", c.windDirectionDeg)
                put("pres", c.pressureHpa)
                put("uv", c.uvIndex)
                put("cloud", c.cloudCoverPercent)
                put("precip", c.precipitationMm)
                put("vis", c.visibilityKm)
                put("code", c.weatherCode)
                put("title", c.conditionTitle.take(48))
                put("day", c.isDay)
                put("agree", c.agreementScorePercent)
                put("spread", c.tempSpreadC)
                put("count", c.activeStationCount)
            })
            put("stations", JSONArray().apply {
                bundle.stations.take(12).forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.stationId.take(24))
                        put("name", s.stationName.take(48))
                        put("type", s.sourceType.name)
                        put("temp", s.temperatureC)
                        s.humidityPercent?.let { put("hum", it) }
                        s.windSpeedKmh?.let { put("wind", it) }
                        s.pressureHpa?.let { put("pres", it) }
                        put("cond", s.conditionLabel.take(36))
                        s.distanceKm?.let { put("dist", it) }
                        put("weight", s.weight)
                    })
                }
            })
            put("hourly", JSONArray().apply {
                bundle.hourly.take(24).forEach { h ->
                    put(JSONObject().apply {
                        put("iso", h.timeIso)
                        put("lbl", h.hourLabel)
                        put("temp", h.temperatureC)
                        put("pop", h.precipProbability)
                        put("pmm", h.precipitationMm)
                        put("wind", h.windSpeedKmh)
                        put("uv", h.uvIndex)
                        put("code", h.weatherCode)
                        put("hum", h.humidityPercent)
                    })
                }
            })
            put("daily", JSONArray().apply {
                bundle.daily.take(7).forEach { d ->
                    put(JSONObject().apply {
                        put("iso", d.dateIso)
                        put("lbl", d.dayLabel)
                        put("code", d.weatherCode)
                        put("max", d.tempMaxC)
                        put("min", d.tempMinC)
                        put("pop", d.precipProbability)
                        put("pmm", d.precipitationSumMm)
                        put("wind", d.windMaxKmh)
                        put("uv", d.uvIndexMax)
                    })
                }
            })
        }
    }

    private fun deserializeBundle(obj: JSONObject): CachedWeatherEntry {
        val locObj = obj.getJSONObject("loc")
        val location = GeoLocation(
            name = locObj.optString("name"),
            region = locObj.optString("region"),
            country = locObj.optString("country"),
            latitude = locObj.optDouble("lat"),
            longitude = locObj.optDouble("lon"),
            timezone = locObj.optString("tz", "auto")
        )
        val cObj = obj.getJSONObject("consensus")
        val consensus = ConsensusMetrics(
            temperatureC = cObj.optDouble("temp"),
            feelsLikeC = cObj.optDouble("feels"),
            humidityPercent = cObj.optInt("hum"),
            dewPointC = cObj.optDouble("dew"),
            windSpeedKmh = cObj.optDouble("wind"),
            windGustKmh = cObj.optDouble("gust"),
            windDirectionDeg = cObj.optInt("wdir"),
            pressureHpa = cObj.optDouble("pres", 1013.0),
            uvIndex = cObj.optDouble("uv"),
            cloudCoverPercent = cObj.optInt("cloud"),
            precipitationMm = cObj.optDouble("precip"),
            visibilityKm = cObj.optDouble("vis", 16.0),
            weatherCode = cObj.optInt("code"),
            conditionTitle = cObj.optString("title", "Clear"),
            isDay = cObj.optBoolean("day", true),
            agreementScorePercent = cObj.optInt("agree", 90),
            tempSpreadC = cObj.optDouble("spread", 0.5),
            activeStationCount = cObj.optInt("count", 1)
        )
        val stationsArr = obj.optJSONArray("stations") ?: JSONArray()
        val stations = buildList {
            for (i in 0 until stationsArr.length()) {
                val s = stationsArr.optJSONObject(i) ?: continue
                val type = StationSourceType.entries.firstOrNull { it.name == s.optString("type") }
                    ?: StationSourceType.NUMERICAL_MODEL
                add(
                    StationReading(
                        stationId = s.optString("id"),
                        stationName = s.optString("name"),
                        sourceType = type,
                        temperatureC = s.optDouble("temp"),
                        humidityPercent = if (s.has("hum")) s.optInt("hum") else null,
                        windSpeedKmh = if (s.has("wind")) s.optDouble("wind") else null,
                        pressureHpa = if (s.has("pres")) s.optDouble("pres") else null,
                        conditionLabel = s.optString("cond"),
                        distanceKm = if (s.has("dist")) s.optDouble("dist") else null,
                        weight = s.optDouble("weight", 1.0)
                    )
                )
            }
        }
        val hourlyArr = obj.optJSONArray("hourly") ?: JSONArray()
        val hourly = buildList {
            for (i in 0 until hourlyArr.length()) {
                val h = hourlyArr.optJSONObject(i) ?: continue
                add(
                    HourlyForecastItem(
                        timeIso = h.optString("iso"),
                        hourLabel = h.optString("lbl"),
                        temperatureC = h.optDouble("temp"),
                        precipProbability = h.optInt("pop"),
                        precipitationMm = h.optDouble("pmm"),
                        windSpeedKmh = h.optDouble("wind"),
                        weatherCode = h.optInt("code"),
                        humidityPercent = h.optInt("hum", 55),
                        uvIndex = h.optDouble("uv")
                    )
                )
            }
        }
        val dailyArr = obj.optJSONArray("daily") ?: JSONArray()
        val daily = buildList {
            for (i in 0 until dailyArr.length()) {
                val d = dailyArr.optJSONObject(i) ?: continue
                add(
                    DailyForecastItem(
                        dateIso = d.optString("iso"),
                        dayLabel = d.optString("lbl"),
                        tempMaxC = d.optDouble("max"),
                        tempMinC = d.optDouble("min"),
                        precipProbability = d.optInt("pop"),
                        precipitationSumMm = d.optDouble("pmm"),
                        uvIndexMax = d.optDouble("uv"),
                        windMaxKmh = d.optDouble("wind"),
                        weatherCode = d.optInt("code")
                    )
                )
            }
        }
        return CachedWeatherEntry(
            locationKey = obj.optString("key"),
            cachedAtMillis = obj.optLong("cachedAtMs"),
            bundle = WeatherBundle(
                location = location,
                consensus = consensus,
                stations = stations,
                hourly = hourly,
                daily = daily,
                alerts = emptyList(),
                radar = null,
                fetchedAtMillis = obj.optLong("cachedAtMs")
            )
        )
    }
}
