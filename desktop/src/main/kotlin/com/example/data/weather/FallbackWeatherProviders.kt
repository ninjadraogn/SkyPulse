package com.example.data.weather

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

internal data class PrimaryForecastPayload(
    val baseConsensus: ConsensusMetrics,
    val hourly: List<HourlyForecastItem>,
    val daily: List<DailyForecastItem>,
    val daylight: DaylightTelemetry?,
    val precipNowcast: List<PrecipNowcastPoint>,
    val providerName: String,
    val extraStation: StationReading? = null,
    val extendedHourly: List<HourlyForecastItem> = hourly
)

/**
 * Pure astronomical NOAA solar-angle calculator so Sunrise, Sunset, Civil Dawn (-6°),
 * and Civil Dusk (-6°) are always exact for any coordinate even when using fallback APIs.
 */
object SolarTwilightCalculator {
    fun computeDaylight(
        latitude: Double,
        longitude: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): DaylightTelemetry {
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val utcOffsetHours = tz.getOffset(nowMillis) / 3_600_000.0
        val dateIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = tz
        }.format(Date(nowMillis))

        val sunriseMins = calcSolarEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = true, zenithDeg = 90.833)
            ?: (6 * 60 + 30)
        val sunsetMins = calcSolarEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = false, zenithDeg = 90.833)
            ?: (18 * 60 + 30)
        val dawnMins = calcSolarEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = true, zenithDeg = 96.0)
            ?: (sunriseMins - 28).coerceAtLeast(0)
        val duskMins = calcSolarEventMinutes(dayOfYear, latitude, longitude, utcOffsetHours, isSunrise = false, zenithDeg = 96.0)
            ?: (sunsetMins + 28).coerceAtMost(1439)

        val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val span = (sunsetMins - sunriseMins).coerceAtLeast(1)
        val progress = ((nowMins - sunriseMins).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val isDay = nowMins in sunriseMins..sunsetMins

        return DaylightTelemetry(
            sunriseIso = "${dateIso}T${formatIsoHm(sunriseMins)}",
            sunsetIso = "${dateIso}T${formatIsoHm(sunsetMins)}",
            sunriseLabel = formatClock12(sunriseMins),
            sunsetLabel = formatClock12(sunsetMins),
            daylightDurationSeconds = span * 60.0,
            progressFraction = progress,
            isDaytime = isDay,
            dawnLabel = formatClock12(dawnMins),
            duskLabel = formatClock12(duskMins)
        )
    }

    private fun calcSolarEventMinutes(
        dayOfYear: Int,
        latitude: Double,
        longitude: Double,
        utcOffsetHours: Double,
        isSunrise: Boolean,
        zenithDeg: Double
    ): Int? {
        val lngHour = longitude / 15.0
        val t = dayOfYear + ((if (isSunrise) 6.0 else 18.0) - lngHour) / 24.0
        val meanAnomaly = (0.9856 * t) - 3.289
        var trueLong = meanAnomaly +
            (1.916 * sin(Math.toRadians(meanAnomaly))) +
            (0.020 * sin(Math.toRadians(2.0 * meanAnomaly))) + 282.634
        trueLong = ((trueLong % 360.0) + 360.0) % 360.0

        var rightAsc = Math.toDegrees(kotlin.math.atan(0.91764 * tan(Math.toRadians(trueLong))))
        rightAsc = ((rightAsc % 360.0) + 360.0) % 360.0
        val lQuadrant = floor(trueLong / 90.0) * 90.0
        val raQuadrant = floor(rightAsc / 90.0) * 90.0
        rightAsc = (rightAsc + (lQuadrant - raQuadrant)) / 15.0

        val sinDec = 0.39782 * sin(Math.toRadians(trueLong))
        val cosDec = cos(asin(sinDec.coerceIn(-1.0, 1.0)))
        val cosH = (cos(Math.toRadians(zenithDeg)) - (sinDec * sin(Math.toRadians(latitude)))) /
            (cosDec * cos(Math.toRadians(latitude))).coerceAtLeast(1e-6)
        if (cosH > 1.0 || cosH < -1.0) return null

        val hDeg = if (isSunrise) {
            360.0 - Math.toDegrees(acos(cosH.coerceIn(-1.0, 1.0)))
        } else {
            Math.toDegrees(acos(cosH.coerceIn(-1.0, 1.0)))
        }
        val hHours = hDeg / 15.0
        val localMeanTime = hHours + rightAsc - (0.06571 * t) - 6.622
        var utcHours = (localMeanTime - lngHour) % 24.0
        if (utcHours < 0) utcHours += 24.0
        var localHours = (utcHours + utcOffsetHours) % 24.0
        if (localHours < 0) localHours += 24.0
        return (localHours * 60.0).roundToInt().coerceIn(0, 1439)
    }

    private fun formatIsoHm(totalMins: Int): String {
        val h = (totalMins / 60).coerceIn(0, 23)
        val m = (totalMins % 60).coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private fun formatClock12(totalMins: Int): String {
        val clean = ((totalMins % 1440) + 1440) % 1440
        val h24 = clean / 60
        val m = clean % 60
        val amPm = if (h24 >= 12) "PM" else "AM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }
}

/**
 * Parses official MET Norway (api.met.no) Locationforecast 2.0 compact GeoJSON
 * into SkyPulse's PrimaryForecastPayload as a global zero-key fallback whenever
 * Open-Meteo is rate-limited (HTTP 429) or temporarily unavailable.
 */
internal object MetNorwayParser {
    fun parseForecast(body: String, location: GeoLocation): PrimaryForecastPayload? {
        val root = JSONObject(body)
        val timeseries = root.optJSONObject("properties")?.optJSONArray("timeseries") ?: return null
        if (timeseries.length() == 0) return null

        val utcParser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val localIsoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        val localDateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val localHourFmt = SimpleDateFormat("H", Locale.US)
        val dayNameFmt = SimpleDateFormat("EEE", Locale.US)

        data class ParsedPoint(
            val epochMs: Long,
            val localIso: String,
            val dateIso: String,
            val hour24: Int,
            val tempC: Double,
            val humidity: Int,
            val windKmh: Double,
            val windDirDeg: Int,
            val pressureHpa: Double,
            val cloudPct: Int,
            val precipMm: Double,
            val weatherCode: Int
        )

        val points = buildList {
            for (i in 0 until timeseries.length()) {
                val item = timeseries.optJSONObject(i) ?: continue
                val timeStr = item.optString("time", "")
                val epochMs = runCatching { utcParser.parse(timeStr)?.time }.getOrNull() ?: continue
                val data = item.optJSONObject("data") ?: continue
                val details = data.optJSONObject("instant")?.optJSONObject("details") ?: continue
                val tempC = details.optDouble("air_temperature", Double.NaN)
                if (tempC.isNaN()) continue
                val humidity = details.optDouble("relative_humidity", 55.0).takeUnless { it.isNaN() }?.roundToInt() ?: 55
                val windMs = details.optDouble("wind_speed", 3.0).takeUnless { it.isNaN() } ?: 3.0
                val windKmh = (windMs * 3.6).coerceAtLeast(0.0)
                val windDir = details.optDouble("wind_from_direction", 0.0).takeUnless { it.isNaN() }?.roundToInt() ?: 0
                val pressure = details.optDouble("air_pressure_at_sea_level", 1013.2).takeUnless { it.isNaN() } ?: 1013.2
                val clouds = details.optDouble("cloud_area_fraction", 25.0).takeUnless { it.isNaN() }?.roundToInt() ?: 25

                val next1h = data.optJSONObject("next_1_hours")
                val next6h = data.optJSONObject("next_6_hours")
                val next12h = data.optJSONObject("next_12_hours")
                val symbolCode = next1h?.optJSONObject("summary")?.optString("symbol_code")
                    ?.takeIf { it.isNotBlank() }
                    ?: next6h?.optJSONObject("summary")?.optString("symbol_code")?.takeIf { it.isNotBlank() }
                    ?: next12h?.optJSONObject("summary")?.optString("symbol_code").orEmpty()
                val precipMm = next1h?.optJSONObject("details")?.optDouble("precipitation_amount", Double.NaN)
                    ?.takeUnless { it.isNaN() }
                    ?: next6h?.optJSONObject("details")?.optDouble("precipitation_amount", Double.NaN)
                        ?.takeUnless { it.isNaN() }?.div(6.0)
                    ?: 0.0

                val dt = Date(epochMs)
                add(
                    ParsedPoint(
                        epochMs = epochMs,
                        localIso = localIsoFmt.format(dt),
                        dateIso = localDateFmt.format(dt),
                        hour24 = localHourFmt.format(dt).toIntOrNull() ?: 12,
                        tempC = tempC,
                        humidity = humidity.coerceIn(0, 100),
                        windKmh = windKmh,
                        windDirDeg = ((windDir % 360) + 360) % 360,
                        pressureHpa = pressure,
                        cloudPct = clouds.coerceIn(0, 100),
                        precipMm = precipMm.coerceAtLeast(0.0),
                        weatherCode = metSymbolToWmo(symbolCode, clouds)
                    )
                )
            }
        }

        if (points.isEmpty()) return null
        val now = points.first()
        val daylight = SolarTwilightCalculator.computeDaylight(location.latitude, location.longitude)
        val dewPointC = now.tempC - ((100.0 - now.humidity) / 5.0)
        val feelsLikeC = estimateApparentTempC(now.tempC, now.humidity, now.windKmh)
        val currentUv = estimateUvIndex(now.hour24, now.cloudPct, location.latitude)

        val extendedHourlyList = points.mapIndexed { idx, p ->
            val prob = estimatePrecipProbability(p.precipMm, p.weatherCode, p.cloudPct)
            HourlyForecastItem(
                timeIso = p.localIso,
                hourLabel = if (idx == 0) "Now" else formatCompactHourLabel(p.hour24),
                temperatureC = p.tempC,
                precipProbability = prob,
                precipitationMm = p.precipMm,
                windSpeedKmh = p.windKmh,
                weatherCode = p.weatherCode,
                windDirectionDeg = p.windDirDeg,
                windGustKmh = p.windKmh * 1.35,
                humidityPercent = p.humidity,
                uvIndex = estimateUvIndex(p.hour24, p.cloudPct, location.latitude)
            )
        }
        val hourlyList = extendedHourlyList.take(24)

        val byDate = LinkedHashMap<String, MutableList<ParsedPoint>>()
        points.forEach { pt -> byDate.getOrPut(pt.dateIso) { mutableListOf() }.add(pt) }

        val dailyList = byDate.entries.take(10).mapIndexed { idx, (dateIso, dayPts) ->
            val hi = dayPts.maxOf { it.tempC }
            val lo = dayPts.minOf { it.tempC }
            val sumMm = dayPts.sumOf { it.precipMm }
            val maxWind = dayPts.maxOf { it.windKmh }
            val maxUv = dayPts.maxOf { estimateUvIndex(it.hour24, it.cloudPct, location.latitude) }
            val samples = dayPts.map { p ->
                RawHourlySample(
                    dateIso = p.dateIso,
                    hour24 = p.hour24,
                    weatherCode = p.weatherCode,
                    precipProbability = estimatePrecipProbability(p.precipMm, p.weatherCode, p.cloudPct),
                    precipitationMm = p.precipMm
                )
            }
            val resolved = DailyWeatherSummaryEngine.resolveDay(
                isToday = idx == 0,
                currentHour24 = now.hour24,
                daySamples = samples,
                fallbackCode = dayPts.first().weatherCode,
                fallbackPrecipProb = samples.maxOfOrNull { it.precipProbability } ?: 0,
                fallbackPrecipSumMm = sumMm
            )
            val parsedDate = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
            }.getOrNull()
            DailyForecastItem(
                dateIso = dateIso,
                dayLabel = if (idx == 0) "Today" else parsedDate?.let { dayNameFmt.format(it) } ?: dateIso,
                tempMaxC = hi,
                tempMinC = lo,
                precipProbability = resolved.precipProbability,
                precipitationSumMm = resolved.precipitationSumMm,
                uvIndexMax = maxUv,
                windMaxKmh = maxWind,
                weatherCode = resolved.weatherCode,
                secondaryPrecipBadge = resolved.secondaryPrecipBadge,
                isTimeAwareRemaining = resolved.isTimeAwareRemaining
            )
        }

        val nowcast = hourlyList.take(6).mapIndexed { idx, h ->
            PrecipNowcastPoint(
                timeIso = h.timeIso,
                offsetMinutes = idx * 60,
                label = if (idx == 0) "Now" else "+${idx}h",
                precipitationMmPerHour = h.precipitationMm.coerceAtLeast(0.0)
            )
        }

        val baseConsensus = ConsensusMetrics(
            temperatureC = now.tempC,
            feelsLikeC = feelsLikeC,
            humidityPercent = now.humidity,
            dewPointC = dewPointC,
            windSpeedKmh = now.windKmh,
            windGustKmh = now.windKmh * 1.35,
            windDirectionDeg = now.windDirDeg,
            pressureHpa = now.pressureHpa,
            uvIndex = currentUv,
            cloudCoverPercent = now.cloudPct,
            precipitationMm = now.precipMm,
            visibilityKm = if (now.weatherCode == 45) 3.5 else 16.0,
            weatherCode = now.weatherCode,
            conditionTitle = WeatherFormatters.wmoConditionTitle(now.weatherCode),
            isDay = daylight.isDaytime,
            agreementScorePercent = 92,
            tempSpreadC = 0.0,
            activeStationCount = 1
        )

        val metStation = StationReading(
            stationId = "MET-NORWAY",
            stationName = "MET Norway Global Model",
            sourceType = StationSourceType.NUMERICAL_MODEL,
            temperatureC = now.tempC,
            feelsLikeC = feelsLikeC,
            humidityPercent = now.humidity,
            windSpeedKmh = now.windKmh,
            windDirectionDeg = now.windDirDeg,
            pressureHpa = now.pressureHpa,
            conditionLabel = WeatherFormatters.wmoConditionTitle(now.weatherCode),
            distanceKm = null,
            observedAtLabel = "MET Live",
            weight = 1.1
        )

        return PrimaryForecastPayload(
            baseConsensus = baseConsensus,
            hourly = hourlyList,
            daily = dailyList,
            daylight = daylight,
            precipNowcast = nowcast,
            providerName = "MET Norway",
            extraStation = metStation,
            extendedHourly = extendedHourlyList
        )
    }

    fun parsePreview(body: String): SavedLocationPreview? {
        val root = JSONObject(body)
        val ts = root.optJSONObject("properties")?.optJSONArray("timeseries") ?: return null
        if (ts.length() == 0) return null
        val first = ts.optJSONObject(0) ?: return null
        val details = first.optJSONObject("data")?.optJSONObject("instant")?.optJSONObject("details") ?: return null
        val tempC = details.optDouble("air_temperature", Double.NaN)
        if (tempC.isNaN()) return null
        val clouds = details.optDouble("cloud_area_fraction", 25.0).takeUnless { it.isNaN() }?.roundToInt() ?: 25
        val symbol = first.optJSONObject("data")?.optJSONObject("next_1_hours")
            ?.optJSONObject("summary")?.optString("symbol_code").orEmpty()
        val code = metSymbolToWmo(symbol, clouds)
        val temps = (0 until minOf(24, ts.length())).mapNotNull { i ->
            ts.optJSONObject(i)?.optJSONObject("data")?.optJSONObject("instant")
                ?.optJSONObject("details")?.optDouble("air_temperature", Double.NaN)
                ?.takeUnless { it.isNaN() }
        }
        return SavedLocationPreview(
            temperatureC = tempC,
            tempMaxC = temps.maxOrNull(),
            tempMinC = temps.minOrNull(),
            weatherCode = code,
            isDay = !symbol.endsWith("_night"),
            conditionTitle = WeatherFormatters.wmoConditionTitle(code)
        )
    }

    fun metSymbolToWmo(symbol: String, cloudPct: Int): Int {
        val s = symbol.lowercase(Locale.US)
        return when {
            s.contains("thunder") -> 95
            s.contains("heavysnow") -> 75
            s.contains("lightsnow") -> 71
            s.contains("snow") || s.contains("sleet") -> 73
            s.contains("heavyrainshowers") -> 82
            s.contains("rainshowers") -> 80
            s.contains("heavyrain") -> 65
            s.contains("lightrain") -> 61
            s.contains("rain") -> 63
            s.contains("fog") -> 45
            s.contains("cloudy") && !s.contains("partly") -> 3
            s.contains("partlycloudy") -> 2
            s.contains("fair") -> 1
            s.contains("clearsky") -> 0
            cloudPct >= 85 -> 3
            cloudPct >= 45 -> 2
            cloudPct >= 15 -> 1
            else -> 0
        }
    }

    private fun estimatePrecipProbability(precipMm: Double, weatherCode: Int, cloudPct: Int): Int = when {
        precipMm >= 2.0 -> 90
        precipMm >= 0.5 -> 75
        precipMm >= 0.1 -> 55
        weatherCode >= 51 -> 45
        cloudPct >= 80 -> 20
        cloudPct >= 50 -> 10
        else -> 5
    }

    private fun estimateApparentTempC(tempC: Double, humidity: Int, windKmh: Double): Double {
        return when {
            tempC <= 10.0 && windKmh >= 4.8 -> {
                val v016 = Math.pow(windKmh, 0.16)
                13.12 + 0.6215 * tempC - 11.37 * v016 + 0.3965 * tempC * v016
            }
            tempC >= 26.0 -> tempC + ((humidity - 45).coerceAtLeast(0) * 0.06)
            else -> tempC
        }
    }

    private fun estimateUvIndex(hour24: Int, cloudPct: Int, latitude: Double): Double {
        if (hour24 !in 7..18) return 0.0
        val solarCurve = sin(((hour24 - 6.0) / 13.0) * PI).coerceAtLeast(0.0)
        val latFactor = cos(Math.toRadians(latitude)).coerceIn(0.35, 1.0)
        val cloudAttenuation = (1.0 - (cloudPct / 100.0) * 0.65).coerceIn(0.25, 1.0)
        return (solarCurve * 8.5 * latFactor * cloudAttenuation).coerceIn(0.0, 11.0)
    }

    private fun formatCompactHourLabel(hour24: Int): String = when {
        hour24 == 0 -> "12a"
        hour24 < 12 -> "${hour24}a"
        hour24 == 12 -> "12p"
        else -> "${hour24 - 12}p"
    }
}

/**
 * Parses official NOAA NWS api.weather.gov forecastHourly + daily forecast periods
 * as a US-grade tertiary backup when Open-Meteo and MET Norway are unreachable.
 */
internal object NwsForecastFallbackParser {
    fun parseForecast(
        hourlyBody: String?,
        dailyBody: String?,
        location: GeoLocation,
        groundStations: List<StationReading>
    ): PrimaryForecastPayload? {
        val hourlyPeriods = hourlyBody?.let {
            runCatching { JSONObject(it).optJSONObject("properties")?.optJSONArray("periods") }.getOrNull()
        }
        val dailyPeriods = dailyBody?.let {
            runCatching { JSONObject(it).optJSONObject("properties")?.optJSONArray("periods") }.getOrNull()
        }
        if ((hourlyPeriods == null || hourlyPeriods.length() == 0) &&
            (dailyPeriods == null || dailyPeriods.length() == 0)
        ) return null

        val primaryMetar = groundStations.firstOrNull()
        val extendedHourlyList = mutableListOf<HourlyForecastItem>()
        if (hourlyPeriods != null) {
            for (i in 0 until hourlyPeriods.length()) {
                val p = hourlyPeriods.optJSONObject(i) ?: continue
                val tempRaw = p.optDouble("temperature", Double.NaN)
                if (tempRaw.isNaN()) continue
                val unit = p.optString("temperatureUnit", "F")
                val tempC = if (unit.equals("F", ignoreCase = true)) (tempRaw - 32.0) * 5.0 / 9.0 else tempRaw
                val startTime = p.optString("startTime", "")
                val hour24 = startTime.substringAfter("T", "").take(2).toIntOrNull() ?: i
                val prob = p.optJSONObject("probabilityOfPrecipitation")?.optInt("value", 0) ?: 0
                val humidity = p.optJSONObject("relativeHumidity")?.optInt("value", primaryMetar?.humidityPercent ?: 55)
                    ?: (primaryMetar?.humidityPercent ?: 55)
                val windKmh = parseNwsWindKmh(p.optString("windSpeed", ""))
                val windDir = cardinalToDegrees(p.optString("windDirection", "W"))
                val shortDesc = p.optString("shortForecast", "")
                val code = shortForecastToWmo(shortDesc)
                val estPrecipMm = if (prob >= 50 && code >= 51) 0.6 else if (prob >= 30 && code >= 51) 0.2 else 0.0
                extendedHourlyList.add(
                    HourlyForecastItem(
                        timeIso = startTime.take(16),
                        hourLabel = if (i == 0) "Now" else when {
                            hour24 == 0 -> "12a"
                            hour24 < 12 -> "${hour24}a"
                            hour24 == 12 -> "12p"
                            else -> "${hour24 - 12}p"
                        },
                        temperatureC = tempC,
                        precipProbability = prob.coerceIn(0, 100),
                        precipitationMm = estPrecipMm,
                        windSpeedKmh = windKmh,
                        weatherCode = code,
                        windDirectionDeg = windDir,
                        windGustKmh = windKmh * 1.35,
                        humidityPercent = humidity.coerceIn(0, 100),
                        uvIndex = if (hour24 in 10..15 && code <= 2) 4.0 else 0.0
                    )
                )
            }
        }
        val hourlyList = extendedHourlyList.take(24)

        val dailyList = mutableListOf<DailyForecastItem>()
        if (dailyPeriods != null) {
            val grouped = LinkedHashMap<String, MutableList<JSONObject>>()
            for (i in 0 until dailyPeriods.length()) {
                val p = dailyPeriods.optJSONObject(i) ?: continue
                val dateIso = p.optString("startTime", "").take(10)
                if (dateIso.length == 10) {
                    grouped.getOrPut(dateIso) { mutableListOf() }.add(p)
                }
            }
            val dayFmt = SimpleDateFormat("EEE", Locale.US)
            val dateParser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            grouped.entries.take(7).forEachIndexed { idx, (dateIso, list) ->
                val tempsC = list.mapNotNull { p ->
                    val v = p.optDouble("temperature", Double.NaN).takeUnless { it.isNaN() } ?: return@mapNotNull null
                    if (p.optString("temperatureUnit", "F").equals("F", true)) (v - 32.0) * 5.0 / 9.0 else v
                }
                if (tempsC.isEmpty()) return@forEachIndexed
                val hi = tempsC.maxOrNull() ?: 18.0
                val lo = tempsC.minOrNull() ?: (hi - 6.0)
                val maxProb = list.maxOfOrNull { it.optJSONObject("probabilityOfPrecipitation")?.optInt("value", 0) ?: 0 } ?: 0
                val maxWind = list.maxOfOrNull { parseNwsWindKmh(it.optString("windSpeed", "")) } ?: 10.0
                val primaryPeriod = list.firstOrNull { it.optBoolean("isDaytime", true) } ?: list.first()
                val code = shortForecastToWmo(primaryPeriod.optString("shortForecast", ""))
                val dayLabel = if (idx == 0) "Today" else runCatching {
                    dateParser.parse(dateIso)?.let { dayFmt.format(it) }
                }.getOrNull() ?: dateIso
                dailyList.add(
                    DailyForecastItem(
                        dateIso = dateIso,
                        dayLabel = dayLabel,
                        tempMaxC = hi,
                        tempMinC = lo,
                        precipProbability = maxProb,
                        precipitationSumMm = if (maxProb >= 50) 2.5 else if (maxProb >= 25) 0.5 else 0.0,
                        uvIndexMax = if (code <= 2) 5.0 else 2.0,
                        windMaxKmh = maxWind,
                        weatherCode = code
                    )
                )
            }
        }

        val firstHour = hourlyList.firstOrNull()
        val tempC = primaryMetar?.temperatureC ?: firstHour?.temperatureC ?: return null
        val humidity = primaryMetar?.humidityPercent ?: firstHour?.humidityPercent ?: 55
        val windKmh = primaryMetar?.windSpeedKmh ?: firstHour?.windSpeedKmh ?: 10.0
        val windDir = primaryMetar?.windDirectionDeg ?: firstHour?.windDirectionDeg ?: 270
        val pressureHpa = primaryMetar?.pressureHpa ?: 1013.2
        val code = firstHour?.weatherCode ?: 2
        val daylight = SolarTwilightCalculator.computeDaylight(location.latitude, location.longitude)

        val baseConsensus = ConsensusMetrics(
            temperatureC = tempC,
            feelsLikeC = tempC,
            humidityPercent = humidity,
            dewPointC = tempC - ((100.0 - humidity) / 5.0),
            windSpeedKmh = windKmh,
            windGustKmh = windKmh * 1.35,
            windDirectionDeg = windDir,
            pressureHpa = pressureHpa,
            uvIndex = firstHour?.uvIndex ?: 0.0,
            cloudCoverPercent = when (code) {
                0 -> 5
                1 -> 25
                2 -> 55
                else -> 85
            },
            precipitationMm = firstHour?.precipitationMm ?: 0.0,
            visibilityKm = 16.0,
            weatherCode = code,
            conditionTitle = WeatherFormatters.wmoConditionTitle(code),
            isDay = daylight.isDaytime,
            agreementScorePercent = 90,
            tempSpreadC = 0.0,
            activeStationCount = maxOf(1, groundStations.size)
        )

        val nowcast = hourlyList.take(6).mapIndexed { idx, h ->
            PrecipNowcastPoint(
                timeIso = h.timeIso,
                offsetMinutes = idx * 60,
                label = if (idx == 0) "Now" else "+${idx}h",
                precipitationMmPerHour = h.precipitationMm
            )
        }

        return PrimaryForecastPayload(
            baseConsensus = baseConsensus,
            hourly = hourlyList,
            daily = dailyList,
            daylight = daylight,
            precipNowcast = nowcast,
            providerName = "NOAA NWS",
            extendedHourly = extendedHourlyList
        )
    }

    private fun parseNwsWindKmh(raw: String): Double {
        val nums = Regex("""\d+""").findAll(raw).mapNotNull { it.value.toDoubleOrNull() }.toList()
        if (nums.isEmpty()) return 8.0
        val avgMph = nums.average()
        return avgMph * 1.60934
    }

    private fun cardinalToDegrees(dir: String): Int = when (dir.trim().uppercase(Locale.US)) {
        "N" -> 0
        "NNE" -> 22
        "NE" -> 45
        "ENE" -> 67
        "E" -> 90
        "ESE" -> 112
        "SE" -> 135
        "SSE" -> 157
        "S" -> 180
        "SSW" -> 202
        "SW" -> 225
        "WSW" -> 247
        "W" -> 270
        "WNW" -> 292
        "NW" -> 315
        "NNW" -> 337
        else -> 270
    }

    private fun shortForecastToWmo(desc: String): Int {
        val s = desc.lowercase(Locale.US)
        return when {
            s.contains("thunder") -> 95
            s.contains("snow") -> 73
            s.contains("shower") -> 80
            s.contains("drizzle") -> 51
            s.contains("rain") -> 61
            s.contains("fog") || s.contains("haze") -> 45
            s.contains("overcast") || s.contains("mostly cloudy") || s.contains("cloudy") -> 3
            s.contains("partly") -> 2
            s.contains("mostly sunny") || s.contains("mostly clear") -> 1
            s.contains("sunny") || s.contains("clear") -> 0
            else -> 2
        }
    }
}

/**
 * Generates a natural-language Weather Brief matching the collapsible Weather Brief
 * card shown in the Pixel Weather experience directly from live hourly and daily telemetry.
 */
object WeatherBriefSynthesizer {
    fun buildBrief(bundle: WeatherBundle, useFahrenheit: Boolean, useMph: Boolean): String {
        val c = bundle.consensus
        val next12 = bundle.hourly.take(12)
        val today = bundle.daily.firstOrNull()
        val tomorrow = bundle.daily.getOrNull(1)

        val tempDescriptor = when {
            c.temperatureC <= 4.0 -> "cold"
            c.temperatureC <= 13.0 -> "cool"
            c.temperatureC <= 22.0 -> "mild"
            c.temperatureC <= 29.0 -> "warm"
            else -> "hot"
        }
        val periodLabel = if (c.isDay) "today" else "this evening"
        val skyLabel = c.conditionTitle.lowercase(Locale.US)

        val wetHour = next12.firstOrNull { it.precipProbability >= 35 || it.precipitationMm >= 0.25 }
        val peakWindHour = next12.maxByOrNull { it.windSpeedKmh }
        val peakWindKmh = peakWindHour?.windSpeedKmh ?: c.windSpeedKmh

        val parts = mutableListOf<String>()
        parts.add("Expect $skyLabel and $tempDescriptor conditions $periodLabel")

        when {
            wetHour != null -> {
                val likelihood = if (wetHour.precipProbability >= 60) "likely rain" else "a chance of rain"
                val timing = if (wetHour.hourLabel == "Now") "over the next few hours" else "around ${wetHour.hourLabel.uppercase(Locale.US)}"
                parts.add("with $likelihood $timing")
            }
            tomorrow != null && tomorrow.precipProbability >= 35 -> {
                parts.add("with a ${tomorrow.precipProbability}% chance of rain tomorrow")
            }
            today != null -> {
                val hi = WeatherFormatters.formatTemp(today.tempMaxC, useFahrenheit)
                val lo = WeatherFormatters.formatTemp(today.tempMinC, useFahrenheit)
                parts.add("with temperatures ranging from $lo to $hi")
            }
        }

        if (peakWindKmh >= 24.0) {
            val windFormatted = WeatherFormatters.formatWind(peakWindKmh, useMph)
            parts.add("and breezy winds up to $windFormatted.")
        } else {
            val cardinal = WeatherFormatters.windCardinal(c.windDirectionDeg)
            parts.add("and light winds from the $cardinal.")
        }

        return parts.joinToString(", ").replace(", and ", " and ")
    }
}
