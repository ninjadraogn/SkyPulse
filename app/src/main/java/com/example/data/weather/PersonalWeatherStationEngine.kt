package com.example.data.weather

import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val MAX_PWS_RESPONSE_BYTES = 262_144 // 256 KB safety cap

enum class PersonalStationProvider(
    val displayName: String,
    val shortLabel: String,
    val compatibleHardware: String,
    val setupHint: String,
    val needsStationId: Boolean,
    val needsMacAddress: Boolean,
    val needsApplicationKey: Boolean,
    val needsCustomUrl: Boolean,
    val apiKeyLabel: String,
    val apiKeyOptional: Boolean = false
) {
    TEMPEST(
        displayName = "Tempest (WeatherFlow)",
        shortLabel = "Tempest",
        compatibleHardware = "WeatherFlow Tempest smart station",
        setupHint = "Find your numeric Station ID and Personal Access Token in tempestwx.com → Settings → Data Authorizations.",
        needsStationId = true,
        needsMacAddress = false,
        needsApplicationKey = false,
        needsCustomUrl = false,
        apiKeyLabel = "Personal Access Token"
    ),
    AMBIENT_WEATHER(
        displayName = "Ambient Weather",
        shortLabel = "Ambient",
        compatibleHardware = "WS-2902, WS-2000, WS-5000 & compatible stations",
        setupHint = "Create an API Key and Application Key in your AmbientWeather.net Account Settings. MAC address is optional if you have one station.",
        needsStationId = false,
        needsMacAddress = true,
        needsApplicationKey = true,
        needsCustomUrl = false,
        apiKeyLabel = "Ambient API Key"
    ),
    ECOWITT(
        displayName = "Ecowitt Cloud",
        shortLabel = "Ecowitt",
        compatibleHardware = "WS90, Wittboy, GW1100 / GW2000 & Ecowitt add-on sensors",
        setupHint = "Generate an Application Key and API Key in ecowitt.net → User Profile, and copy your gateway MAC address.",
        needsStationId = false,
        needsMacAddress = true,
        needsApplicationKey = true,
        needsCustomUrl = false,
        apiKeyLabel = "Ecowitt API Key"
    ),
    WEATHER_UNDERGROUND(
        displayName = "Weather Underground PWS",
        shortLabel = "WU PWS",
        compatibleHardware = "AcuRite 5-in-1, VEVOR 7-in-1 / 5-in-1, Logia 7-in-1, Davis & any WU-linked station",
        setupHint = "Link your AcuRite, VEVOR, or Logia console to Wunderground.com, then enter your PWS Station ID (e.g. KCASANFR123) and WU API Key.",
        needsStationId = true,
        needsMacAddress = false,
        needsApplicationKey = false,
        needsCustomUrl = false,
        apiKeyLabel = "Weather Underground API Key"
    ),
    CUSTOM_HTTPS_JSON(
        displayName = "Custom HTTPS JSON",
        shortLabel = "Custom",
        compatibleHardware = "Home Assistant webhook, WeeWX, CumulusMX, or personal HTTPS endpoint",
        setupHint = "Provide a public HTTPS JSON endpoint returning standard metric fields (temp_c, humidity, wind_kmh, indoor_temp_c, solar_wm2, etc.). Optional Bearer token.",
        needsStationId = false,
        needsMacAddress = false,
        needsApplicationKey = false,
        needsCustomUrl = true,
        apiKeyLabel = "Optional Bearer Token",
        apiKeyOptional = true
    )
}

data class PersonalStationConfig(
    val enabled: Boolean = false,
    val provider: PersonalStationProvider = PersonalStationProvider.WEATHER_UNDERGROUND,
    val nickname: String = "",
    val stationId: String = "",
    val macAddress: String = "",
    val customEndpointUrl: String = "",
    val useInConsensus: Boolean = true
) {
    val resolvedName: String
        get() = nickname.trim().ifBlank {
            when {
                stationId.isNotBlank() -> "${provider.shortLabel} ${stationId.trim()}"
                else -> "My ${provider.shortLabel} Station"
            }
        }
}

data class PersonalStationObservation(
    val stationId: String,
    val stationName: String,
    val provider: PersonalStationProvider,
    val observedAtMillis: Long,
    val temperatureC: Double,
    val feelsLikeC: Double? = null,
    val dewPointC: Double? = null,
    val humidityPercent: Int? = null,
    val windSpeedKmh: Double? = null,
    val windGustKmh: Double? = null,
    val windDirectionDeg: Int? = null,
    val pressureHpa: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    // Extra hardware-only sensors beyond standard forecast feeds
    val indoorTempC: Double? = null,
    val indoorHumidityPercent: Int? = null,
    val solarRadiationWm2: Double? = null,
    val illuminanceLux: Int? = null,
    val uvIndex: Double? = null,
    val rainRateMmPerHour: Double? = null,
    val dailyRainMm: Double? = null,
    val lightningStrikeCount: Int? = null,
    val lightningLastDistanceKm: Double? = null,
    val pm25UgM3: Double? = null,
    val soilMoisturePercent: Int? = null,
    val soilTempC: Double? = null,
    val batteryStatus: String? = null
) {
    val extraSensorCount: Int
        get() = listOf(
            indoorTempC != null || indoorHumidityPercent != null,
            solarRadiationWm2 != null,
            illuminanceLux != null,
            uvIndex != null,
            rainRateMmPerHour != null || dailyRainMm != null,
            lightningStrikeCount != null || lightningLastDistanceKm != null,
            pm25UgM3 != null,
            soilMoisturePercent != null || soilTempC != null,
            !batteryStatus.isNullOrBlank()
        ).count { it }

    fun toStationReading(): StationReading {
        val condSummary = buildList {
            add("Backyard PWS")
            rainRateMmPerHour?.takeIf { it > 0.05 }?.let { add("Rain active") }
            lightningStrikeCount?.takeIf { it > 0 }?.let { add("$it strikes") }
        }.joinToString(" • ")

        return StationReading(
            stationId = "MY PWS",
            stationName = stationName,
            sourceType = StationSourceType.PERSONAL_STATION,
            temperatureC = temperatureC,
            feelsLikeC = feelsLikeC,
            humidityPercent = humidityPercent,
            windSpeedKmh = windSpeedKmh,
            windDirectionDeg = windDirectionDeg,
            pressureHpa = pressureHpa,
            conditionLabel = condSummary,
            distanceKm = 0.0,
            observedAtLabel = "Home Sensor",
            weight = 2.5,
            latitude = latitude,
            longitude = longitude
        )
    }
}

sealed interface PwsSyncState {
    data object Disconnected : PwsSyncState
    data object Syncing : PwsSyncState
    data class Connected(val observation: PersonalStationObservation) : PwsSyncState
    data class Error(val message: String) : PwsSyncState
}

/**
 * Strict input & URL validation for Personal Weather Station connections.
 * Prevents injection into query/path segments and blocks unsafe/internal network endpoints.
 */
object PwsInputValidator {
    private val TEMPEST_ID_REGEX = Regex("^[0-9]{1,12}$")
    private val WU_STATION_ID_REGEX = Regex("^[A-Za-z0-9_-]{3,40}$")
    private val MAC_REGEX = Regex("^([0-9A-Fa-f]{2}[:\\-]){5}[0-9A-Fa-f]{2}$")
    private val SAFE_KEY_REGEX = Regex("^[A-Za-z0-9._~:/?#\\[\\]@!$&'()*+,;=\\-]{6,256}$")

    fun validateStationId(provider: PersonalStationProvider, rawId: String): Result<String> {
        val trimmed = rawId.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Enter your station ID."))
        return when (provider) {
            PersonalStationProvider.TEMPEST -> {
                if (TEMPEST_ID_REGEX.matches(trimmed)) Result.success(trimmed)
                else Result.failure(IllegalArgumentException("Tempest Station ID must be numeric (e.g. 12345)."))
            }
            PersonalStationProvider.WEATHER_UNDERGROUND -> {
                if (WU_STATION_ID_REGEX.matches(trimmed)) Result.success(trimmed.uppercase(Locale.US))
                else Result.failure(IllegalArgumentException("Station ID must be 3–40 letters/digits (e.g. KCASANFR123)."))
            }
            else -> Result.success(trimmed)
        }
    }

    fun normalizeMacAddress(rawMac: String, required: Boolean): Result<String> {
        val trimmed = rawMac.trim()
        if (trimmed.isEmpty()) {
            return if (required) {
                Result.failure(IllegalArgumentException("Enter your weather station MAC address (e.g. AA:BB:CC:DD:EE:FF)."))
            } else {
                Result.success("")
            }
        }
        if (!MAC_REGEX.matches(trimmed)) {
            return Result.failure(IllegalArgumentException("MAC address must look like AA:BB:CC:DD:EE:FF."))
        }
        return Result.success(trimmed.replace('-', ':').uppercase(Locale.US))
    }

    fun validateCredentialToken(rawToken: String, label: String, required: Boolean): Result<String> {
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) {
            return if (required) {
                Result.failure(IllegalArgumentException("Enter your $label."))
            } else {
                Result.success("")
            }
        }
        if (trimmed.any { it.isWhitespace() || it.code < 33 } || !SAFE_KEY_REGEX.matches(trimmed)) {
            return Result.failure(IllegalArgumentException("$label contains invalid whitespace or characters."))
        }
        return Result.success(trimmed)
    }

    fun validateCustomHttpsUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your station's HTTPS JSON endpoint URL."))
        }
        if (trimmed.length > 250) {
            return Result.failure(IllegalArgumentException("Endpoint URL is too long (max 250 characters)."))
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Endpoint URL is malformed."))
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only secure HTTPS URLs are permitted."))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Credentials must not be embedded inside the URL."))
        }
        val host = uri.host?.lowercase(Locale.US)
            ?: return Result.failure(IllegalArgumentException("Endpoint URL is missing a valid host."))
        if (uri.port != -1 && uri.port != 443) {
            return Result.failure(IllegalArgumentException("Custom station endpoints must use standard HTTPS port 443."))
        }
        if (isBlockedHost(host)) {
            return Result.failure(IllegalArgumentException("Local, private, or link-local hosts are not allowed."))
        }
        return Result.success(trimmed)
    }

    fun isBlockedHost(host: String): Boolean {
        val clean = host.trim().trimEnd('.').lowercase(Locale.US)
        if (clean.isEmpty() ||
            clean == "localhost" ||
            clean.endsWith(".localhost") ||
            clean.endsWith(".local") ||
            clean.endsWith(".internal") ||
            clean == "metadata.google.internal"
        ) {
            return true
        }
        // Check literal IPv4/IPv6 ranges without triggering DNS lookup in unit tests
        val stripped = clean.removePrefix("[").removeSuffix("]")
        val ipv4Parts = stripped.split(".")
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return a == 0 ||
                a == 10 ||
                a == 127 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 100 && b in 64..127) ||
                a >= 224
        }
        if (stripped.contains(":")) {
            // Block IPv6 loopback (::1), unspecified (::), link-local (fe80::), ULA (fc00::/fd00::)
            val norm = stripped.lowercase(Locale.US)
            if (norm == "::1" || norm == "::" || norm.startsWith("fe80:") ||
                norm.startsWith("fc") || norm.startsWith("fd") || norm.startsWith("::ffff:")
            ) {
                return true
            }
        }
        return false
    }

    fun verifyResolvedAddressesSafe(host: String): Boolean {
        return try {
            val addresses = InetAddress.getAllByName(host)
            addresses.isNotEmpty() && addresses.none { addr ->
                addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isMulticastAddress ||
                    isBlockedHost(addr.hostAddress.orEmpty())
            }
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Pure JSON payload parsers for all supported home weather station APIs.
 * Keeps raw floating-point temperatures in Celsius internally for precision.
 */
object PwsPayloadParser {
    private val moshiAdapter = Moshi.Builder().build().adapter(Any::class.java)

    private fun fToC(f: Double): Double = (f - 32.0) * 5.0 / 9.0
    private fun mphToKmh(mph: Double): Double = mph * 1.609344
    private fun msToKmh(ms: Double): Double = ms * 3.6
    private fun inHgToHpa(inHg: Double): Double = inHg * 33.8638866667
    private fun inToMm(inches: Double): Double = inches * 25.4
    private fun miToKm(miles: Double): Double = miles * 1.609344

    @Suppress("UNCHECKED_CAST")
    private fun parseJsonObject(rawJson: String): Map<String, Any?> {
        val parsed = moshiAdapter.fromJson(rawJson)
        return (parsed as? Map<String, Any?>) ?: error("Expected JSON object.")
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseJsonArray(rawJson: String): List<Any?> {
        val parsed = moshiAdapter.fromJson(rawJson)
        return (parsed as? List<Any?>) ?: error("Expected JSON array.")
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.optObj(key: String): Map<String, Any?>? =
        this[key] as? Map<String, Any?>

    private fun Map<String, Any?>.optArr(key: String): List<Any?>? =
        this[key] as? List<Any?>

    private fun Map<String, Any?>.optStr(key: String, fallback: String = ""): String {
        val raw = this[key] ?: return fallback
        return when (raw) {
            is String -> raw
            is Number -> {
                val d = raw.toDouble()
                if (d == d.toLong().toDouble()) d.toLong().toString() else raw.toString()
            }
            else -> raw.toString()
        }
    }

    private fun Map<String, Any?>.optLongVal(key: String, fallback: Long = 0L): Long {
        val raw = this[key] ?: return fallback
        return when (raw) {
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull() ?: fallback
            else -> fallback
        }
    }

    private fun Map<String, Any?>.optFiniteDouble(vararg keys: String): Double? {
        for (k in keys) {
            val raw = this[k] ?: continue
            val num = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().toDoubleOrNull()
                else -> null
            }
            if (num != null && num.isFinite()) return num
        }
        return null
    }

    private fun Map<String, Any?>.optFiniteInt(vararg keys: String): Int? =
        optFiniteDouble(*keys)?.roundToInt()

    fun parseTempest(
        rawJson: String,
        config: PersonalStationConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<PersonalStationObservation> = runCatching {
        val root = parseJsonObject(rawJson)
        val statusObj = root.optObj("status")
        if (statusObj != null && (statusObj.optFiniteInt("status_code") ?: 0) != 0) {
            error(statusObj.optStr("status_message", "Tempest API returned an error"))
        }
        @Suppress("UNCHECKED_CAST")
        val obs = (root.optArr("obs")?.firstOrNull() as? Map<String, Any?>)
            ?: error("Tempest station has no recent live observations.")

        val tempC = obs.optFiniteDouble("air_temperature")
            ?: error("Tempest observation missing air_temperature.")
        val tsSec = obs.optLongVal("timestamp", 0L)
        val stationName = config.nickname.trim().ifBlank {
            root.optStr("station_name", "").ifBlank { config.resolvedName }
        }
        val windAvgMs = obs.optFiniteDouble("wind_avg")
        val windGustMs = obs.optFiniteDouble("wind_gust")
        val precipLastMinMm = obs.optFiniteDouble("precip")

        PersonalStationObservation(
            stationId = config.stationId.ifBlank { root.optStr("station_id", "TEMPEST") },
            stationName = stationName,
            provider = PersonalStationProvider.TEMPEST,
            observedAtMillis = if (tsSec > 0L) tsSec * 1000L else nowMillis,
            temperatureC = tempC,
            feelsLikeC = obs.optFiniteDouble("feels_like"),
            dewPointC = obs.optFiniteDouble("dew_point"),
            humidityPercent = obs.optFiniteInt("relative_humidity")?.coerceIn(0, 100),
            windSpeedKmh = windAvgMs?.let { msToKmh(it) },
            windGustKmh = windGustMs?.let { msToKmh(it) },
            windDirectionDeg = obs.optFiniteInt("wind_direction"),
            pressureHpa = obs.optFiniteDouble("sea_level_pressure", "barometric_pressure", "station_pressure"),
            latitude = root.optFiniteDouble("latitude"),
            longitude = root.optFiniteDouble("longitude"),
            solarRadiationWm2 = obs.optFiniteDouble("solar_radiation"),
            illuminanceLux = obs.optFiniteInt("brightness"),
            uvIndex = obs.optFiniteDouble("uv"),
            rainRateMmPerHour = precipLastMinMm?.let { (it * 60.0).coerceAtLeast(0.0) },
            dailyRainMm = obs.optFiniteDouble("precip_accum_local_day", "precip_accum_local_day_final"),
            lightningStrikeCount = obs.optFiniteInt("lightning_strike_count_last_3hr", "lightning_strike_count"),
            lightningLastDistanceKm = obs.optFiniteDouble("lightning_strike_last_distance")
        )
    }

    fun parseAmbientWeather(
        rawJson: String,
        config: PersonalStationConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<PersonalStationObservation> = runCatching {
        val devices = parseJsonArray(rawJson)
        if (devices.isEmpty()) error("No Ambient Weather devices found for this API key.")

        val desiredMac = config.macAddress.trim().uppercase(Locale.US)
        var selected: Map<String, Any?>? = null
        for (item in devices) {
            @Suppress("UNCHECKED_CAST")
            val d = item as? Map<String, Any?> ?: continue
            val mac = d.optStr("macAddress", "").uppercase(Locale.US)
            if (desiredMac.isBlank() || mac == desiredMac) {
                selected = d
                break
            }
        }
        val device = selected ?: error("Ambient Weather MAC address $desiredMac was not found on this account.")
        val lastData = device.optObj("lastData")
            ?: error("Ambient Weather device has no recent telemetry.")
        val info = device.optObj("info")
        val coords = info?.optObj("coords")?.optObj("coords")

        val tempF = lastData.optFiniteDouble("tempf")
            ?: error("Ambient Weather payload missing outdoor tempf.")

        val stationName = config.nickname.trim().ifBlank {
            info?.optStr("name", "")?.takeIf { it.isNotBlank() } ?: config.resolvedName
        }
        val battOut = lastData.optFiniteInt("battout")
        val batteryLabel = when (battOut) {
            1 -> "Good"
            0 -> "Low"
            else -> null
        }

        PersonalStationObservation(
            stationId = device.optStr("macAddress", "AMBIENT"),
            stationName = stationName,
            provider = PersonalStationProvider.AMBIENT_WEATHER,
            observedAtMillis = lastData.optLongVal("dateutc", nowMillis).takeIf { it > 0L } ?: nowMillis,
            temperatureC = fToC(tempF),
            feelsLikeC = lastData.optFiniteDouble("feelsLike")?.let(::fToC),
            dewPointC = lastData.optFiniteDouble("dewPoint")?.let(::fToC),
            humidityPercent = lastData.optFiniteInt("humidity")?.coerceIn(0, 100),
            windSpeedKmh = lastData.optFiniteDouble("windspeedmph")?.let(::mphToKmh),
            windGustKmh = lastData.optFiniteDouble("windgustmph")?.let(::mphToKmh),
            windDirectionDeg = lastData.optFiniteInt("winddir"),
            pressureHpa = lastData.optFiniteDouble("baromrelin", "baromabsin")?.let(::inHgToHpa),
            latitude = coords?.optFiniteDouble("lat"),
            longitude = coords?.optFiniteDouble("lon"),
            indoorTempC = lastData.optFiniteDouble("tempinf")?.let(::fToC),
            indoorHumidityPercent = lastData.optFiniteInt("humidityin")?.coerceIn(0, 100),
            solarRadiationWm2 = lastData.optFiniteDouble("solarradiation"),
            uvIndex = lastData.optFiniteDouble("uv"),
            rainRateMmPerHour = lastData.optFiniteDouble("hourlyrainin")?.let(::inToMm),
            dailyRainMm = lastData.optFiniteDouble("dailyrainin")?.let(::inToMm),
            lightningStrikeCount = lastData.optFiniteInt("lightning_day"),
            lightningLastDistanceKm = lastData.optFiniteDouble("lightning_distance")?.let(::miToKm),
            pm25UgM3 = lastData.optFiniteDouble("pm25", "pm25_in"),
            soilMoisturePercent = lastData.optFiniteInt("soilhum1")?.coerceIn(0, 100),
            soilTempC = lastData.optFiniteDouble("soiltemp1f")?.let(::fToC),
            batteryStatus = batteryLabel
        )
    }

    fun parseEcowitt(
        rawJson: String,
        config: PersonalStationConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<PersonalStationObservation> = runCatching {
        val root = parseJsonObject(rawJson)
        val code = root.optFiniteInt("code") ?: 0
        if (code != 0) {
            error(root.optStr("msg", "Ecowitt API returned code $code"))
        }
        val data = root.optObj("data") ?: error("Ecowitt response missing data object.")
        val outdoor = data.optObj("outdoor") ?: error("Ecowitt payload missing outdoor sensor block.")

        fun readUnitVal(parent: Map<String, Any?>?, field: String): Pair<Double, String>? {
            val obj = parent?.optObj(field) ?: return null
            val v = obj.optFiniteDouble("value") ?: return null
            return v to obj.optStr("unit", "")
        }

        fun parseTempC(parent: Map<String, Any?>?, field: String): Double? {
            val (v, unit) = readUnitVal(parent, field) ?: return null
            return if (unit.contains("F", ignoreCase = true) || unit.contains("℉")) fToC(v) else v
        }

        fun parseSpeedKmh(parent: Map<String, Any?>?, field: String): Double? {
            val (v, unit) = readUnitVal(parent, field) ?: return null
            return when {
                unit.contains("mph", ignoreCase = true) -> mphToKmh(v)
                unit.contains("m/s", ignoreCase = true) -> msToKmh(v)
                unit.contains("kn", ignoreCase = true) -> v * 1.852
                else -> v
            }
        }

        fun parsePressureHpa(parent: Map<String, Any?>?, field: String): Double? {
            val (v, unit) = readUnitVal(parent, field) ?: return null
            return if (unit.contains("inHg", ignoreCase = true)) inHgToHpa(v) else v
        }

        fun parseRainMm(parent: Map<String, Any?>?, field: String): Double? {
            val (v, unit) = readUnitVal(parent, field) ?: return null
            return if (unit.contains("in", ignoreCase = true)) inToMm(v) else v
        }

        val tempC = parseTempC(outdoor, "temperature")
            ?: error("Ecowitt outdoor block missing temperature.")

        val indoor = data.optObj("indoor")
        val wind = data.optObj("wind")
        val pressure = data.optObj("pressure")
        val solar = data.optObj("solar_and_uvi")
        val rain = data.optObj("rainfall_piezo") ?: data.optObj("rainfall")
        val lightning = data.optObj("lightning")
        val pm25 = data.optObj("pm25_ch1")
        val soil = data.optObj("soil_ch1")
        val battery = data.optObj("battery")

        val battVal = readUnitVal(battery, "sensor_array")
            ?: readUnitVal(battery, "haptic_array_battery")
            ?: readUnitVal(battery, "ws90cap_volt")
        val battLabel = battVal?.let { (v, u) ->
            if (u.contains("V", ignoreCase = true)) String.format(Locale.US, "%.2fV", v)
            else if (v <= 0.0) "Good" else "Check"
        }

        val timeSec = outdoor.optObj("temperature")?.optLongVal("time", 0L) ?: 0L
        val lightningDist = readUnitVal(lightning, "distance")?.let { (v, u) ->
            if (u.contains("mi", ignoreCase = true)) miToKm(v) else v
        }

        PersonalStationObservation(
            stationId = config.macAddress.ifBlank { "ECOWITT" },
            stationName = config.resolvedName,
            provider = PersonalStationProvider.ECOWITT,
            observedAtMillis = if (timeSec > 0L) timeSec * 1000L else nowMillis,
            temperatureC = tempC,
            feelsLikeC = parseTempC(outdoor, "feels_like"),
            dewPointC = parseTempC(outdoor, "dew_point"),
            humidityPercent = readUnitVal(outdoor, "humidity")?.first?.roundToInt()?.coerceIn(0, 100),
            windSpeedKmh = parseSpeedKmh(wind, "wind_speed"),
            windGustKmh = parseSpeedKmh(wind, "wind_gust"),
            windDirectionDeg = readUnitVal(wind, "wind_direction")?.first?.roundToInt(),
            pressureHpa = parsePressureHpa(pressure, "relative") ?: parsePressureHpa(pressure, "absolute"),
            indoorTempC = parseTempC(indoor, "temperature"),
            indoorHumidityPercent = readUnitVal(indoor, "humidity")?.first?.roundToInt()?.coerceIn(0, 100),
            solarRadiationWm2 = readUnitVal(solar, "solar")?.first,
            uvIndex = readUnitVal(solar, "uvi")?.first,
            rainRateMmPerHour = parseRainMm(rain, "rain_rate"),
            dailyRainMm = parseRainMm(rain, "daily"),
            lightningStrikeCount = readUnitVal(lightning, "count")?.first?.roundToInt(),
            lightningLastDistanceKm = lightningDist,
            pm25UgM3 = readUnitVal(pm25, "pm25")?.first,
            soilMoisturePercent = readUnitVal(soil, "soilmoisture")?.first?.roundToInt()?.coerceIn(0, 100),
            batteryStatus = battLabel
        )
    }

    fun parseWeatherUnderground(
        rawJson: String,
        config: PersonalStationConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<PersonalStationObservation> = runCatching {
        val root = parseJsonObject(rawJson)
        @Suppress("UNCHECKED_CAST")
        val obs = (root.optArr("observations")?.firstOrNull() as? Map<String, Any?>)
            ?: error("No live observation found for Weather Underground station ${config.stationId}.")
        val metric = obs.optObj("metric")
            ?: error("Weather Underground payload missing metric telemetry block.")
        val tempC = metric.optFiniteDouble("temp")
            ?: error("Weather Underground payload missing temperature.")

        val neighborhood = obs.optStr("neighborhood", "").trim()
        val stationName = config.nickname.trim().ifBlank {
            if (neighborhood.isNotBlank()) "$neighborhood (${obs.optStr("stationID", config.stationId)})"
            else config.resolvedName
        }
        val feelsLike = metric.optFiniteDouble("heatIndex", "windChill")
        val epochSec = obs.optLongVal("epoch", 0L)

        PersonalStationObservation(
            stationId = obs.optStr("stationID", config.stationId),
            stationName = stationName,
            provider = PersonalStationProvider.WEATHER_UNDERGROUND,
            observedAtMillis = if (epochSec > 0L) epochSec * 1000L else nowMillis,
            temperatureC = tempC,
            feelsLikeC = feelsLike,
            dewPointC = metric.optFiniteDouble("dewpt"),
            humidityPercent = obs.optFiniteInt("humidity")?.coerceIn(0, 100),
            windSpeedKmh = metric.optFiniteDouble("windSpeed"),
            windGustKmh = metric.optFiniteDouble("windGust"),
            windDirectionDeg = obs.optFiniteInt("winddir"),
            pressureHpa = metric.optFiniteDouble("pressure"),
            latitude = obs.optFiniteDouble("lat"),
            longitude = obs.optFiniteDouble("lon"),
            solarRadiationWm2 = obs.optFiniteDouble("solarRadiation"),
            uvIndex = obs.optFiniteDouble("uv"),
            rainRateMmPerHour = metric.optFiniteDouble("precipRate"),
            dailyRainMm = metric.optFiniteDouble("precipTotal")
        )
    }

    fun parseCustomJson(
        rawJson: String,
        config: PersonalStationConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<PersonalStationObservation> = runCatching {
        val root = parseJsonObject(rawJson)
        val body = root.optObj("observation") ?: root.optObj("data") ?: root
        val tempC = body.optFiniteDouble("temperatureC", "temp_c", "temperature", "outdoor_temp_c")
            ?: body.optFiniteDouble("tempf", "temp_f")?.let(::fToC)
            ?: error("Custom JSON must include temperatureC / temp_c / temp_f.")

        val indoorC = body.optFiniteDouble("indoorTempC", "indoor_temp_c")
            ?: body.optFiniteDouble("indoor_temp_f", "tempinf")?.let(::fToC)

        val windKmh = body.optFiniteDouble("windSpeedKmh", "wind_kmh", "wind_speed_kmh")
            ?: body.optFiniteDouble("wind_mph")?.let(::mphToKmh)
            ?: body.optFiniteDouble("wind_ms")?.let(::msToKmh)

        val gustKmh = body.optFiniteDouble("windGustKmh", "wind_gust_kmh")
            ?: body.optFiniteDouble("wind_gust_mph")?.let(::mphToKmh)

        val pressureHpa = body.optFiniteDouble("pressureHpa", "pressure_hpa", "pressure")
            ?: body.optFiniteDouble("pressure_inhg")?.let(::inHgToHpa)

        PersonalStationObservation(
            stationId = body.optStr("stationId", "").ifBlank { "CUSTOM" },
            stationName = config.nickname.trim().ifBlank {
                body.optStr("stationName", "").ifBlank { config.resolvedName }
            },
            provider = PersonalStationProvider.CUSTOM_HTTPS_JSON,
            observedAtMillis = body.optLongVal("timestampMillis", nowMillis).takeIf { it > 0L } ?: nowMillis,
            temperatureC = tempC,
            feelsLikeC = body.optFiniteDouble("feelsLikeC", "feels_like_c"),
            dewPointC = body.optFiniteDouble("dewPointC", "dew_point_c"),
            humidityPercent = body.optFiniteInt("humidity", "humidityPercent", "relative_humidity")?.coerceIn(0, 100),
            windSpeedKmh = windKmh,
            windGustKmh = gustKmh,
            windDirectionDeg = body.optFiniteInt("windDirectionDeg", "wind_dir", "wind_direction"),
            pressureHpa = pressureHpa,
            latitude = body.optFiniteDouble("latitude", "lat"),
            longitude = body.optFiniteDouble("longitude", "lon"),
            indoorTempC = indoorC,
            indoorHumidityPercent = body.optFiniteInt("indoorHumidity", "indoor_humidity", "humidityin")?.coerceIn(0, 100),
            solarRadiationWm2 = body.optFiniteDouble("solarRadiationWm2", "solar_wm2", "solar_radiation"),
            illuminanceLux = body.optFiniteInt("illuminanceLux", "lux", "brightness"),
            uvIndex = body.optFiniteDouble("uvIndex", "uv", "uvi"),
            rainRateMmPerHour = body.optFiniteDouble("rainRateMmPerHour", "rain_rate_mmh", "precip_rate_mmh"),
            dailyRainMm = body.optFiniteDouble("dailyRainMm", "daily_rain_mm", "precip_total_mm"),
            lightningStrikeCount = body.optFiniteInt("lightningCount", "lightning_count"),
            lightningLastDistanceKm = body.optFiniteDouble("lightningDistanceKm", "lightning_distance_km"),
            pm25UgM3 = body.optFiniteDouble("pm25", "pm25_ugm3"),
            soilMoisturePercent = body.optFiniteInt("soilMoisturePercent", "soil_moisture")?.coerceIn(0, 100),
            soilTempC = body.optFiniteDouble("soilTempC", "soil_temp_c"),
            batteryStatus = body.optStr("batteryStatus", "").takeIf { it.isNotBlank() }?.take(24)
        )
    }
}

/**
 * Live HTTPS client for fetching observations from the user's personal weather station.
 * Never logs API keys, application keys, tokens, or URLs containing secrets.
 */
class PersonalWeatherStationClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun fetchLiveObservation(
        config: PersonalStationConfig,
        credentials: PwsCredentials?
    ): Result<PersonalStationObservation> = withContext(Dispatchers.IO) {
        try {
            val apiKey = credentials?.apiKey.orEmpty()
            val appKey = credentials?.applicationKey.orEmpty()

            val requestBuilder = Request.Builder()
                .header("Accept", "application/json")
                .header("User-Agent", "SkyPulse-Weather-Android/1.0")

            when (config.provider) {
                PersonalStationProvider.TEMPEST -> {
                    val stationId = PwsInputValidator.validateStationId(config.provider, config.stationId).getOrThrow()
                    val token = PwsInputValidator.validateCredentialToken(apiKey, "Personal Access Token", required = true).getOrThrow()
                    val url = "https://swd.weatherflow.com/swd/rest/observations/station/$stationId"
                        .toHttpUrl()
                        .newBuilder()
                        .addQueryParameter("token", token)
                        .build()
                    requestBuilder.url(url)
                }

                PersonalStationProvider.AMBIENT_WEATHER -> {
                    val validatedApi = PwsInputValidator.validateCredentialToken(apiKey, "Ambient API Key", required = true).getOrThrow()
                    val validatedApp = PwsInputValidator.validateCredentialToken(appKey, "Application Key", required = true).getOrThrow()
                    PwsInputValidator.normalizeMacAddress(config.macAddress, required = false).getOrThrow()
                    val url = "https://rt.ambientweather.net/v1/devices"
                        .toHttpUrl()
                        .newBuilder()
                        .addQueryParameter("applicationKey", validatedApp)
                        .addQueryParameter("apiKey", validatedApi)
                        .build()
                    requestBuilder.url(url)
                }

                PersonalStationProvider.ECOWITT -> {
                    val validatedApi = PwsInputValidator.validateCredentialToken(apiKey, "Ecowitt API Key", required = true).getOrThrow()
                    val validatedApp = PwsInputValidator.validateCredentialToken(appKey, "Application Key", required = true).getOrThrow()
                    val mac = PwsInputValidator.normalizeMacAddress(config.macAddress, required = true).getOrThrow()
                    val url = "https://api.ecowitt.net/api/v3/device/real_time"
                        .toHttpUrl()
                        .newBuilder()
                        .addQueryParameter("application_key", validatedApp)
                        .addQueryParameter("api_key", validatedApi)
                        .addQueryParameter("mac", mac)
                        .addQueryParameter("call_back", "all")
                        .build()
                    requestBuilder.url(url)
                }

                PersonalStationProvider.WEATHER_UNDERGROUND -> {
                    val stationId = PwsInputValidator.validateStationId(config.provider, config.stationId).getOrThrow()
                    val validatedKey = PwsInputValidator.validateCredentialToken(apiKey, "Weather Underground API Key", required = true).getOrThrow()
                    val url = "https://api.weather.com/v2/pws/observations/current"
                        .toHttpUrl()
                        .newBuilder()
                        .addQueryParameter("stationId", stationId)
                        .addQueryParameter("format", "json")
                        .addQueryParameter("units", "m")
                        .addQueryParameter("numericPrecision", "decimal")
                        .addQueryParameter("apiKey", validatedKey)
                        .build()
                    requestBuilder.url(url)
                }

                PersonalStationProvider.CUSTOM_HTTPS_JSON -> {
                    val safeUrl = PwsInputValidator.validateCustomHttpsUrl(config.customEndpointUrl).getOrThrow()
                    val parsed = safeUrl.toHttpUrl()
                    if (!PwsInputValidator.verifyResolvedAddressesSafe(parsed.host)) {
                        throw IllegalArgumentException("Custom endpoint resolved to a private or unreachable network address.")
                    }
                    requestBuilder.url(parsed)
                    if (apiKey.isNotBlank()) {
                        val safeToken = PwsInputValidator.validateCredentialToken(apiKey, "Bearer Token", required = false).getOrThrow()
                        requestBuilder.header("Authorization", "Bearer $safeToken")
                    }
                }
            }

            val rawBody = httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val code = response.code
                    val hint = when (code) {
                        401, 403 -> "Authentication failed (HTTP $code). Verify your station API key/token."
                        404 -> "Station not found (HTTP 404). Verify your Station ID or MAC address."
                        429 -> "Provider rate limit reached (HTTP 429). Try again in a moment."
                        else -> "${config.provider.shortLabel} service returned HTTP $code."
                    }
                    throw IOException(hint)
                }
                val body = response.body ?: throw IOException("Empty response from weather station provider.")
                val source = body.source()
                source.request(MAX_PWS_RESPONSE_BYTES.toLong() + 1L)
                if (source.buffer.size > MAX_PWS_RESPONSE_BYTES) {
                    throw IOException("Station response exceeded 256 KB safety limit.")
                }
                source.buffer.clone().readUtf8()
            }

            val parsed = when (config.provider) {
                PersonalStationProvider.TEMPEST -> PwsPayloadParser.parseTempest(rawBody, config)
                PersonalStationProvider.AMBIENT_WEATHER -> PwsPayloadParser.parseAmbientWeather(rawBody, config)
                PersonalStationProvider.ECOWITT -> PwsPayloadParser.parseEcowitt(rawBody, config)
                PersonalStationProvider.WEATHER_UNDERGROUND -> PwsPayloadParser.parseWeatherUnderground(rawBody, config)
                PersonalStationProvider.CUSTOM_HTTPS_JSON -> PwsPayloadParser.parseCustomJson(rawBody, config)
            }

            parsed.onSuccess { obs ->
                AppDebugLogger.info(
                    DebugCategory.WEATHER,
                    "Synced personal station (${obs.provider.shortLabel}) with ${obs.extraSensorCount} extra sensor metrics"
                )
            }
            parsed
        } catch (e: Exception) {
            // Log strictly provider label and non-secret message (never keys or URLs)
            val safeReason = e.message?.take(140) ?: "Connection failed"
            AppDebugLogger.warn(
                DebugCategory.WEATHER,
                "Personal station sync failed (${config.provider.shortLabel}): $safeReason"
            )
            Result.failure(IOException(safeReason))
        }
    }
}
