package com.example.data.weather

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private const val OFFLINE_CACHE_PREFS = "skypulse_offline_weather_cache"
private const val KEY_CACHE_ENTRIES = "cached_bundles_json"
private const val MAX_CACHED_LOCATIONS = 5

data class CachedWeatherEntry(
    val locationKey: String,
    val cachedAtMillis: Long,
    val bundle: WeatherBundle
)

/**
 * Lightweight, privacy-safe offline weather cache (excluded from Android backups).
 * Stores up to the last 5 viewed forecasts with rounded coordinates so SkyPulse stays useful
 * offline, in tunnels, or off-grid with LoRa/Reticulum, clearly flagging forecast age.
 */
class OfflineWeatherCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        OFFLINE_CACHE_PREFS,
        Context.MODE_PRIVATE
    )

    fun saveBundle(bundle: WeatherBundle) {
        runCatching {
            val key = cacheKeyFor(bundle.location)
            val entries = loadEntriesInternal().filterNot { it.optString("key") == key }.toMutableList()
            val serialized = serializeBundle(bundle, key, System.currentTimeMillis())
            entries.add(0, serialized)
            val trimmed = JSONArray()
            entries.take(MAX_CACHED_LOCATIONS).forEach { trimmed.put(it) }
            prefs.edit().putString(KEY_CACHE_ENTRIES, trimmed.toString()).apply()
        }
    }

    fun loadBundleFor(location: GeoLocation): CachedWeatherEntry? {
        return runCatching {
            val targetKey = cacheKeyFor(location)
            val entries = loadEntriesInternal()
            val match = entries.firstOrNull { it.optString("key") == targetKey }
                ?: return@runCatching null
            deserializeBundle(match)
        }.getOrNull()
    }

    fun loadMostRecent(): CachedWeatherEntry? {
        return runCatching {
            val first = loadEntriesInternal().firstOrNull() ?: return@runCatching null
            deserializeBundle(first)
        }.getOrNull()
    }

    fun cachedLocationCount(): Int = runCatching { loadEntriesInternal().size }.getOrDefault(0)

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun loadEntriesInternal(): List<JSONObject> {
        val raw = prefs.getString(KEY_CACHE_ENTRIES, null) ?: return emptyList()
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(it) }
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
                bundle.stations.take(8).forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.stationId.take(24))
                        put("name", s.stationName.take(48))
                        put("type", s.sourceType.name)
                        put("temp", s.temperatureC)
                        s.feelsLikeC?.let { put("feels", it) }
                        s.humidityPercent?.let { put("hum", it) }
                        s.windSpeedKmh?.let { put("wind", it) }
                        s.windDirectionDeg?.let { put("wdir", it) }
                        s.pressureHpa?.let { put("pres", it) }
                        put("cond", s.conditionLabel.take(36))
                        s.distanceKm?.let { put("dist", it) }
                        put("obs", s.observedAtLabel.take(24))
                        put("wt", s.weight)
                    })
                }
            })
            put("hourly", JSONArray().apply {
                bundle.hourly.take(24).forEach { h ->
                    put(JSONObject().apply {
                        put("iso", h.timeIso)
                        put("lbl", h.hourLabel)
                        put("temp", h.temperatureC)
                        put("pp", h.precipProbability)
                        put("pmm", h.precipitationMm)
                        put("wind", h.windSpeedKmh)
                        put("code", h.weatherCode)
                        put("wdir", h.windDirectionDeg)
                        put("gust", h.windGustKmh)
                        put("hum", h.humidityPercent)
                        put("uv", h.uvIndex)
                    })
                }
            })
            put("daily", JSONArray().apply {
                bundle.daily.take(10).forEach { d ->
                    put(JSONObject().apply {
                        put("iso", d.dateIso)
                        put("lbl", d.dayLabel)
                        put("hi", d.tempMaxC)
                        put("lo", d.tempMinC)
                        put("pp", d.precipProbability)
                        put("psum", d.precipitationSumMm)
                        put("uv", d.uvIndexMax)
                        put("wind", d.windMaxKmh)
                        put("code", d.weatherCode)
                        d.secondaryPrecipBadge?.let { put("badge", it) }
                        put("rem", d.isTimeAwareRemaining)
                    })
                }
            })
            bundle.airQuality?.let { a ->
                put("aqi", JSONObject().apply {
                    put("us", a.usAqi)
                    a.pm25?.let { put("pm25", it) }
                    a.pm10?.let { put("pm10", it) }
                    a.ozone?.let { put("o3", it) }
                    a.nitrogenDioxide?.let { put("no2", it) }
                    a.uvIndex?.let { put("uv", it) }
                    a.uvIndexClearSky?.let { put("uvc", it) }
                })
            }
            bundle.daylight?.let { dl ->
                put("daylight", JSONObject().apply {
                    put("srIso", dl.sunriseIso)
                    put("ssIso", dl.sunsetIso)
                    put("srLbl", dl.sunriseLabel)
                    put("ssLbl", dl.sunsetLabel)
                    put("dur", dl.daylightDurationSeconds)
                    put("prog", dl.progressFraction.toDouble())
                    put("isDay", dl.isDaytime)
                    put("dawn", dl.dawnLabel)
                    put("dusk", dl.duskLabel)
                })
            }
            put("alerts", JSONArray().apply {
                bundle.alerts.take(10).forEach { al ->
                    put(JSONObject().apply {
                        put("id", al.id.take(64))
                        put("ev", al.event.take(64))
                        put("sev", al.severity.name)
                        put("cert", al.certainty.take(24))
                        put("urg", al.urgency.take(24))
                        put("head", al.headline.take(180))
                        put("desc", al.description.take(600))
                        put("inst", al.instruction.take(400))
                        put("area", al.areaDesc.take(180))
                        put("snd", al.senderName.take(80))
                        put("eff", al.effectiveIso)
                        put("exp", al.expiresIso)
                    })
                }
            })
        }
    }

    private fun deserializeBundle(obj: JSONObject): CachedWeatherEntry? {
        val key = obj.optString("key", "").takeIf { it.isNotBlank() } ?: return null
        val cachedAtMs = obj.optLong("cachedAtMs", 0L)
        if (cachedAtMs <= 0L) return null
        val locObj = obj.optJSONObject("loc") ?: return null
        val cObj = obj.optJSONObject("consensus") ?: return null

        val location = GeoLocation(
            name = locObj.optString("name", "Saved City"),
            region = locObj.optString("region", ""),
            country = locObj.optString("country", ""),
            latitude = locObj.optDouble("lat", 0.0),
            longitude = locObj.optDouble("lon", 0.0),
            timezone = locObj.optString("tz", "auto")
        )
        val consensus = ConsensusMetrics(
            temperatureC = cObj.optDouble("temp", 18.0),
            feelsLikeC = cObj.optDouble("feels", 18.0),
            humidityPercent = cObj.optInt("hum", 50),
            dewPointC = cObj.optDouble("dew", 8.0),
            windSpeedKmh = cObj.optDouble("wind", 8.0),
            windGustKmh = cObj.optDouble("gust", 12.0),
            windDirectionDeg = cObj.optInt("wdir", 0),
            pressureHpa = cObj.optDouble("pres", 1013.0),
            uvIndex = cObj.optDouble("uv", 0.0),
            cloudCoverPercent = cObj.optInt("cloud", 0),
            precipitationMm = cObj.optDouble("precip", 0.0),
            visibilityKm = cObj.optDouble("vis", 16.0),
            weatherCode = cObj.optInt("code", 0),
            conditionTitle = cObj.optString("title", "Clear"),
            isDay = cObj.optBoolean("day", true),
            agreementScorePercent = cObj.optInt("agree", 85),
            tempSpreadC = cObj.optDouble("spread", 0.5),
            activeStationCount = cObj.optInt("count", 1)
        )

        val stations = buildList {
            val arr = obj.optJSONArray("stations") ?: return@buildList
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val type = StationSourceType.entries.firstOrNull { it.name == s.optString("type") }
                    ?: StationSourceType.NUMERICAL_MODEL
                add(
                    StationReading(
                        stationId = s.optString("id"),
                        stationName = s.optString("name"),
                        sourceType = type,
                        temperatureC = s.optDouble("temp"),
                        feelsLikeC = if (s.has("feels")) s.optDouble("feels") else null,
                        humidityPercent = if (s.has("hum")) s.optInt("hum") else null,
                        windSpeedKmh = if (s.has("wind")) s.optDouble("wind") else null,
                        windDirectionDeg = if (s.has("wdir")) s.optInt("wdir") else null,
                        pressureHpa = if (s.has("pres")) s.optDouble("pres") else null,
                        conditionLabel = s.optString("cond"),
                        distanceKm = if (s.has("dist")) s.optDouble("dist") else null,
                        observedAtLabel = s.optString("obs", "Cached"),
                        weight = s.optDouble("wt", 1.0)
                    )
                )
            }
        }

        val hourly = buildList {
            val arr = obj.optJSONArray("hourly") ?: return@buildList
            for (i in 0 until arr.length()) {
                val h = arr.optJSONObject(i) ?: continue
                add(
                    HourlyForecastItem(
                        timeIso = h.optString("iso"),
                        hourLabel = h.optString("lbl"),
                        temperatureC = h.optDouble("temp"),
                        precipProbability = h.optInt("pp"),
                        precipitationMm = h.optDouble("pmm"),
                        windSpeedKmh = h.optDouble("wind"),
                        weatherCode = h.optInt("code"),
                        windDirectionDeg = h.optInt("wdir"),
                        windGustKmh = h.optDouble("gust"),
                        humidityPercent = h.optInt("hum", 55),
                        uvIndex = h.optDouble("uv", 0.0)
                    )
                )
            }
        }

        val daily = buildList {
            val arr = obj.optJSONArray("daily") ?: return@buildList
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                add(
                    DailyForecastItem(
                        dateIso = d.optString("iso"),
                        dayLabel = d.optString("lbl"),
                        tempMaxC = d.optDouble("hi"),
                        tempMinC = d.optDouble("lo"),
                        precipProbability = d.optInt("pp"),
                        precipitationSumMm = d.optDouble("psum"),
                        uvIndexMax = d.optDouble("uv"),
                        windMaxKmh = d.optDouble("wind"),
                        weatherCode = d.optInt("code"),
                        secondaryPrecipBadge = d.optString("badge", "").takeIf { it.isNotBlank() },
                        isTimeAwareRemaining = d.optBoolean("rem", false)
                    )
                )
            }
        }

        val airQuality = obj.optJSONObject("aqi")?.let { a ->
            AirQualityMetrics(
                usAqi = a.optInt("us"),
                pm25 = if (a.has("pm25")) a.optDouble("pm25") else null,
                pm10 = if (a.has("pm10")) a.optDouble("pm10") else null,
                ozone = if (a.has("o3")) a.optDouble("o3") else null,
                nitrogenDioxide = if (a.has("no2")) a.optDouble("no2") else null,
                uvIndex = if (a.has("uv")) a.optDouble("uv") else null,
                uvIndexClearSky = if (a.has("uvc")) a.optDouble("uvc") else null
            )
        }

        val daylight = obj.optJSONObject("daylight")?.let { dl ->
            DaylightTelemetry(
                sunriseIso = dl.optString("srIso"),
                sunsetIso = dl.optString("ssIso"),
                sunriseLabel = dl.optString("srLbl"),
                sunsetLabel = dl.optString("ssLbl"),
                daylightDurationSeconds = dl.optDouble("dur", 43200.0),
                progressFraction = dl.optDouble("prog", 0.5).toFloat().coerceIn(0f, 1f),
                isDaytime = dl.optBoolean("isDay", true),
                dawnLabel = dl.optString("dawn", ""),
                duskLabel = dl.optString("dusk", "")
            )
        }

        val alerts = buildList {
            val arr = obj.optJSONArray("alerts") ?: return@buildList
            for (i in 0 until arr.length()) {
                val al = arr.optJSONObject(i) ?: continue
                val sev = AlertSeverity.entries.firstOrNull { it.name == al.optString("sev") }
                    ?: AlertSeverity.MINOR
                add(
                    SevereAlert(
                        id = al.optString("id"),
                        event = al.optString("ev"),
                        severity = sev,
                        certainty = al.optString("cert"),
                        urgency = al.optString("urg"),
                        headline = al.optString("head"),
                        description = al.optString("desc"),
                        instruction = al.optString("inst"),
                        areaDesc = al.optString("area"),
                        senderName = al.optString("snd"),
                        effectiveIso = al.optString("eff"),
                        expiresIso = al.optString("exp")
                    )
                )
            }
        }

        val bundle = WeatherBundle(
            location = location,
            consensus = consensus,
            stations = stations,
            hourly = hourly,
            daily = daily,
            alerts = alerts,
            radar = null,
            airQuality = airQuality,
            daylight = daylight,
            fetchedAtMillis = cachedAtMs
        )
        return CachedWeatherEntry(locationKey = key, cachedAtMillis = cachedAtMs, bundle = bundle)
    }

    companion object {
        fun formatAgeLabel(cachedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
            val diffSec = ((nowMillis - cachedAtMillis) / 1000L).coerceAtLeast(0L)
            return when {
                diffSec < 60 -> "Updated just now"
                diffSec < 3600 -> "Updated ${diffSec / 60}m ago"
                diffSec < 86400 -> "Updated ${diffSec / 3600}h ago"
                else -> "Updated ${diffSec / 86400}d ago"
            }
        }
    }
}
