package com.example.data.weather

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class StationSourceType {
    PERSONAL_STATION,
    GROUND_METAR,
    COMMUNITY_PWS,
    NUMERICAL_MODEL
}

enum class AlertSeverity(val rank: Int, val label: String) {
    EXTREME(4, "Extreme"),
    SEVERE(3, "Severe"),
    MODERATE(2, "Moderate"),
    MINOR(1, "Advisory")
}

enum class RadarLayerType(val label: String) {
    PRECIPITATION("Doppler Radar"),
    SATELLITE_IR("IR Satellite")
}

enum class ForecastSource(val label: String, val subtitle: String, val stationPrefix: String?) {
    AUTO_CONSENSUS("Auto / Best", "Weighted METAR + Multi-Model", null),
    ECMWF("ECMWF", "ECMWF IFS Global 0.25°", "ECMWF"),
    GFS("NOAA GFS", "NOAA GFS Seamless", "GFS"),
    ICON("DWD ICON", "DWD ICON Atmospheric", "ICON")
}

enum class SummaryTone(val label: String, val subtitle: String) {
    MINIMAL("Minimal", "Crisp, data-first one-liner"),
    FRIENDLY("Friendly", "Warm, practical daily guidance"),
    SASSY("Sassy", "Witty, cheeky forecast quip")
}

data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

data class GeoLocation(
    val name: String,
    val region: String = "",
    val country: String = "",
    val latitude: Double,
    val longitude: Double,
    val timezone: String = "auto"
) {
    val displayTitle: String
        get() = listOf(name, region).filter { it.isNotBlank() }.joinToString(", ")

    val fullSubtitle: String
        get() = listOf(region, country).filter { it.isNotBlank() }.joinToString(", ")
}

data class StationWeightConfig(
    val metarWeight: Double = 1.6,
    val ecmwfWeight: Double = 1.0,
    val gfsWeight: Double = 1.0,
    val iconWeight: Double = 1.0,
    val personalStationWeight: Double = 2.5,
    val communityWeight: Double = 0.85
) {
    fun weightFor(station: StationReading): Double = when {
        station.sourceType == StationSourceType.PERSONAL_STATION -> personalStationWeight
        station.sourceType == StationSourceType.GROUND_METAR -> metarWeight
        station.sourceType == StationSourceType.COMMUNITY_PWS -> communityWeight
        station.stationId.contains("ECMWF", ignoreCase = true) -> ecmwfWeight
        station.stationId.contains("GFS", ignoreCase = true) -> gfsWeight
        station.stationId.contains("ICON", ignoreCase = true) -> iconWeight
        else -> station.weight
    }.coerceIn(0.0, 3.0)

    val isDefault: Boolean
        get() = metarWeight == 1.6 &&
            ecmwfWeight == 1.0 &&
            gfsWeight == 1.0 &&
            iconWeight == 1.0 &&
            communityWeight == 0.85
}

data class StationReading(
    val stationId: String,
    val stationName: String,
    val sourceType: StationSourceType,
    val temperatureC: Double,
    val feelsLikeC: Double? = null,
    val humidityPercent: Int? = null,
    val windSpeedKmh: Double? = null,
    val windDirectionDeg: Int? = null,
    val pressureHpa: Double? = null,
    val conditionLabel: String,
    val distanceKm: Double? = null,
    val observedAtLabel: String = "Live",
    val weight: Double = 1.0,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class ConsensusMetrics(
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPercent: Int,
    val dewPointC: Double,
    val windSpeedKmh: Double,
    val windGustKmh: Double,
    val windDirectionDeg: Int,
    val pressureHpa: Double,
    val uvIndex: Double,
    val cloudCoverPercent: Int,
    val precipitationMm: Double,
    val visibilityKm: Double,
    val weatherCode: Int,
    val conditionTitle: String,
    val isDay: Boolean,
    val agreementScorePercent: Int,
    val tempSpreadC: Double,
    val activeStationCount: Int
)

data class DailyPollenDay(
    val dateIso: String,
    val dayLabel: String,
    val grassLevel: Int,
    val treeLevel: Int,
    val weedLevel: Int
) {
    fun levelFor(categoryIndex: Int): Int = when (categoryIndex) {
        0 -> grassLevel
        1 -> treeLevel
        else -> weedLevel
    }.coerceIn(0, 4)

    companion object {
        fun ratingLabel(level: Int): String = when (level.coerceIn(0, 4)) {
            0 -> "None"
            1 -> "Low"
            2 -> "Moderate"
            3 -> "High"
            else -> "Very High"
        }

        fun grainsToLevel(grains: Double?): Int = when {
            grains == null || grains < 1.0 -> 0
            grains < 15.0 -> 1
            grains < 50.0 -> 2
            grains < 120.0 -> 3
            else -> 4
        }
    }
}

data class AirQualityMetrics(
    val usAqi: Int,
    val pm25: Double?,
    val pm10: Double?,
    val ozone: Double?,
    val nitrogenDioxide: Double?,
    val uvIndex: Double?,
    val uvIndexClearSky: Double?,
    val treePollen: Double? = null,
    val grassPollen: Double? = null,
    val weedPollen: Double? = null,
    val dailyPollenForecast: List<DailyPollenDay> = emptyList()
) {
    val categoryLabel: String
        get() = when {
            usAqi <= 50 -> "Good"
            usAqi <= 100 -> "Moderate"
            usAqi <= 150 -> "Sensitive Groups"
            usAqi <= 200 -> "Unhealthy"
            usAqi <= 300 -> "Very Unhealthy"
            else -> "Hazardous"
        }

    val hasPollenData: Boolean
        get() = treePollen != null || grassPollen != null || weedPollen != null || dailyPollenForecast.isNotEmpty()
}

data class DaylightTelemetry(
    val sunriseIso: String,
    val sunsetIso: String,
    val sunriseLabel: String,
    val sunsetLabel: String,
    val daylightDurationSeconds: Double,
    val progressFraction: Float,
    val isDaytime: Boolean,
    val dawnLabel: String = "",
    val duskLabel: String = ""
) {
    val resolvedDawnLabel: String
        get() = dawnLabel.ifBlank { shiftClockMinutes(sunriseIso, -28) ?: sunriseLabel }

    val resolvedDuskLabel: String
        get() = duskLabel.ifBlank { shiftClockMinutes(sunsetIso, +28) ?: sunsetLabel }

    val daylightDurationLabel: String
        get() {
            val totalMins = (daylightDurationSeconds / 60.0).roundToInt().coerceAtLeast(0)
            val h = totalMins / 60
            val m = totalMins % 60
            return "${h}h ${m}m"
        }

    companion object {
        private fun shiftClockMinutes(iso: String, deltaMinutes: Int): String? {
            if (!iso.contains("T")) return null
            val timePart = iso.substringAfter("T")
            val parts = timePart.split(":")
            val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val m = parts.getOrNull(1)?.take(2)?.toIntOrNull() ?: return null
            val total = ((h * 60 + m + deltaMinutes) % 1440 + 1440) % 1440
            val outH24 = total / 60
            val outM = total % 60
            val amPm = if (outH24 >= 12) "PM" else "AM"
            val outH12 = when {
                outH24 == 0 -> 12
                outH24 > 12 -> outH24 - 12
                else -> outH24
            }
            return String.format(java.util.Locale.US, "%d:%02d %s", outH12, outM, amPm)
        }
    }
}

data class PrecipNowcastPoint(
    val timeIso: String,
    val offsetMinutes: Int,
    val label: String,
    val precipitationMmPerHour: Double
) {
    val intensityLabel: String
        get() = when {
            precipitationMmPerHour < 0.1 -> "Dry"
            precipitationMmPerHour < 1.5 -> "Light"
            precipitationMmPerHour < 5.0 -> "Moderate"
            else -> "Heavy"
        }
}

data class SpatialFieldPoint(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Double,
    val windSpeedKmh: Double,
    val windDirectionDeg: Int,
    val dailyPrecipSumMm: Double = 0.0,
    val precipRateMmPerHour: Double = 0.0,
    val weatherCode: Int = 0,
    val windGustKmh: Double = 0.0
)

data class HourlyForecastItem(
    val timeIso: String,
    val hourLabel: String,
    val temperatureC: Double,
    val precipProbability: Int,
    val precipitationMm: Double,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val windDirectionDeg: Int = 0,
    val windGustKmh: Double = 0.0,
    val humidityPercent: Int = 55,
    val uvIndex: Double = 0.0
)

data class ModelHourlyProjection(
    val modelId: String,
    val displayName: String,
    val hourlyTempsC: List<Double>,
    val hourlyPrecipProbs: List<Int>,
    val hourlyPrecipMm: List<Double>
)

data class DailyForecastItem(
    val dateIso: String,
    val dayLabel: String,
    val tempMaxC: Double,
    val tempMinC: Double,
    val precipProbability: Int,
    val precipitationSumMm: Double,
    val uvIndexMax: Double,
    val windMaxKmh: Double,
    val weatherCode: Int,
    val secondaryPrecipBadge: String? = null,
    val isTimeAwareRemaining: Boolean = false
)

data class SevereAlert(
    val id: String,
    val event: String,
    val severity: AlertSeverity,
    val certainty: String,
    val urgency: String,
    val headline: String,
    val description: String,
    val instruction: String,
    val areaDesc: String,
    val senderName: String,
    val effectiveIso: String,
    val expiresIso: String,
    val polygons: List<List<GeoPoint>> = emptyList(),
    val stormMotion: ParsedNwsStormMotion? = null,
    val maxHailInches: Double? = null,
    val maxWindGustKmh: Double? = null,
    val tornadoTag: String? = null
)

/**
 * Tracks acknowledged severe weather alerts via a zero-PII SHA-256 content fingerprint.
 * If an issuing agency updates severity, headline, timing, instructions, or description,
 * the fingerprint changes and the warning automatically resurfaces as active/updated.
 */
object AlertAcknowledgementHelper {
    fun fingerprintFor(alert: SevereAlert): String {
        val payload = listOf(
            alert.id.trim(),
            alert.event.trim(),
            alert.severity.name,
            alert.headline.trim(),
            alert.effectiveIso.trim(),
            alert.expiresIso.trim(),
            alert.instruction.trim(),
            alert.description.trim()
        ).joinToString("|")
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun isAcknowledged(alert: SevereAlert, acknowledgedMap: Map<String, String>): Boolean {
        val saved = acknowledgedMap[alert.id] ?: return false
        return saved == fingerprintFor(alert)
    }

    fun wasUpdatedSinceAcknowledge(alert: SevereAlert, acknowledgedMap: Map<String, String>): Boolean {
        val saved = acknowledgedMap[alert.id] ?: return false
        return saved != fingerprintFor(alert)
    }
}

data class RadarFrame(
    val timestampEpochSec: Long,
    val path: String,
    val isNowcast: Boolean,
    val layerType: RadarLayerType
)

data class RadarMetadata(
    val host: String,
    val generatedAtEpochSec: Long,
    val pastFrames: List<RadarFrame>,
    val nowcastFrames: List<RadarFrame>,
    val satelliteFrames: List<RadarFrame>
) {
    val precipitationTimeline: List<RadarFrame>
        get() = pastFrames + nowcastFrames
}

data class WeatherBundle(
    val location: GeoLocation,
    val consensus: ConsensusMetrics,
    val stations: List<StationReading>,
    val hourly: List<HourlyForecastItem>,
    val daily: List<DailyForecastItem>,
    val alerts: List<SevereAlert>,
    val radar: RadarMetadata?,
    val radarStations: List<RadarStationInfo> = emptyList(),
    val airQuality: AirQualityMetrics? = null,
    val daylight: DaylightTelemetry? = null,
    val precipNowcast: List<PrecipNowcastPoint> = emptyList(),
    val spatialField: List<SpatialFieldPoint> = emptyList(),
    val modelProjections: List<ModelHourlyProjection> = emptyList(),
    val trackedStormCells: List<TrackedStormCell> = emptyList(),
    val activeSource: ForecastSource = ForecastSource.AUTO_CONSENSUS,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val extendedHourly: List<HourlyForecastItem> = emptyList()
) {
    fun hourlyForDate(dateIso: String): List<HourlyForecastItem> {
        val cleanDate = dateIso.take(10)
        if (cleanDate.length < 10) return emptyList()
        val source = if (extendedHourly.isNotEmpty()) extendedHourly else hourly
        return source.filter { it.timeIso.startsWith(cleanDate) }
    }
}

data class MoonAstronomyTelemetry(
    val phaseFraction: Double,
    val illuminationPercent: Int,
    val phaseName: String,
    val lunarAgeDays: Double,
    val isWaxing: Boolean,
    val daysToFullMoon: Int,
    val daysToNewMoon: Int,
    val nextFullMoonLabel: String,
    val nextNewMoonLabel: String
)

/**
 * Pure astronomical synodic lunar phase calculator (exact epoch 2000-01-06 18:14 UTC,
 * synodic period 29.53058867 days) requiring zero external API calls.
 */
object MoonAstronomyCalculator {
    private const val SYNODIC_MONTH_DAYS = 29.53058867
    private const val NEW_MOON_EPOCH_MS = 947182440000L // 2000-01-06T18:14:00Z
    private const val MS_PER_DAY = 86_400_000.0

    fun compute(nowMillis: Long = System.currentTimeMillis()): MoonAstronomyTelemetry {
        val daysSinceEpoch = (nowMillis - NEW_MOON_EPOCH_MS) / MS_PER_DAY
        val rawCycle = daysSinceEpoch / SYNODIC_MONTH_DAYS
        val phase = ((rawCycle - kotlin.math.floor(rawCycle)) + 1.0) % 1.0
        val lunarAge = phase * SYNODIC_MONTH_DAYS
        val illumination = ((1.0 - kotlin.math.cos(2.0 * kotlin.math.PI * phase)) / 2.0 * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
        val isWaxing = phase < 0.5

        val phaseName = when {
            phase < 0.03 || phase >= 0.97 -> "New Moon"
            phase < 0.22 -> "Waxing Crescent"
            phase < 0.28 -> "First Quarter"
            phase < 0.47 -> "Waxing Gibbous"
            phase < 0.53 -> "Full Moon"
            phase < 0.72 -> "Waning Gibbous"
            phase < 0.78 -> "Last Quarter"
            else -> "Waning Crescent"
        }

        val fullPhaseDelta = if (phase <= 0.5) (0.5 - phase) else (1.5 - phase)
        val newPhaseDelta = 1.0 - phase
        val daysToFull = (fullPhaseDelta * SYNODIC_MONTH_DAYS).roundToInt().coerceAtLeast(0)
        val daysToNew = (newPhaseDelta * SYNODIC_MONTH_DAYS).roundToInt().coerceAtLeast(0)

        val dateFmt = java.text.SimpleDateFormat("MMM d", java.util.Locale.US)
        val fullDate = dateFmt.format(java.util.Date(nowMillis + (fullPhaseDelta * SYNODIC_MONTH_DAYS * MS_PER_DAY).toLong()))
        val newDate = dateFmt.format(java.util.Date(nowMillis + (newPhaseDelta * SYNODIC_MONTH_DAYS * MS_PER_DAY).toLong()))

        return MoonAstronomyTelemetry(
            phaseFraction = phase,
            illuminationPercent = illumination,
            phaseName = phaseName,
            lunarAgeDays = lunarAge,
            isWaxing = isWaxing,
            daysToFullMoon = daysToFull,
            daysToNewMoon = daysToNew,
            nextFullMoonLabel = fullDate,
            nextNewMoonLabel = newDate
        )
    }
}

data class SavedLocationPreview(
    val temperatureC: Double,
    val tempMaxC: Double? = null,
    val tempMinC: Double? = null,
    val weatherCode: Int,
    val isDay: Boolean,
    val conditionTitle: String,
    val activeAlertCount: Int = 0,
    val topAlertSeverity: AlertSeverity? = null,
    val topAlertEvent: String? = null,
    val topAlertBadge: String? = null,
    val topAlertHeadline: String? = null
)

data class GroundTruthReport(
    val locationKey: String,
    val conditionLabel: String,
    val tempFeelDelta: String,
    val recordedAtMillis: Long,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val windEstimate: String? = null,
    val visibilityEstimate: String? = null
)

data class RawHourlySample(
    val dateIso: String,
    val hour24: Int,
    val weatherCode: Int,
    val precipProbability: Int,
    val precipitationMm: Double
)

data class ResolvedDaySummary(
    val weatherCode: Int,
    val precipProbability: Int,
    val precipitationSumMm: Double,
    val secondaryPrecipBadge: String?,
    val isTimeAwareRemaining: Boolean
)

/**
 * Fixes two classic weather app flaws:
 * 1. Computes each day's primary icon from the dominant condition during waking hours (7 AM - 9 PM),
 *    adding a concise secondary badge (e.g. "1h rain @ 1 AM") if brief precipitation falls outside
 *    that window rather than showing a rain icon for the whole sunny day.
 * 2. Makes Today strictly time-aware by excluding hours that have already passed when computing
 *    Today's icon, precipitation chance, and remaining rainfall total.
 */
object DailyWeatherSummaryEngine {
    fun isPrecipitationCode(code: Int): Boolean = code >= 51

    fun precipNoun(code: Int): String = when (code) {
        95, 96, 99 -> "storm"
        71, 73, 75, 77, 85, 86 -> "snow"
        else -> "rain"
    }

    fun formatCompactHour12(hour24: Int): String {
        val h = ((hour24 % 24) + 24) % 24
        return when {
            h == 0 -> "12 AM"
            h < 12 -> "$h AM"
            h == 12 -> "12 PM"
            else -> "${h - 12} PM"
        }
    }

    fun resolveDay(
        isToday: Boolean,
        currentHour24: Int,
        daySamples: List<RawHourlySample>,
        fallbackCode: Int,
        fallbackPrecipProb: Int,
        fallbackPrecipSumMm: Double
    ): ResolvedDaySummary {
        if (daySamples.isEmpty()) {
            return ResolvedDaySummary(
                weatherCode = fallbackCode,
                precipProbability = fallbackPrecipProb,
                precipitationSumMm = fallbackPrecipSumMm,
                secondaryPrecipBadge = null,
                isTimeAwareRemaining = isToday
            )
        }

        // For Today, strictly exclude hours that already passed
        val activeSamples = if (isToday) {
            daySamples.filter { it.hour24 >= currentHour24 }.ifEmpty { listOf(daySamples.last()) }
        } else {
            daySamples
        }

        val resolvedProb = if (isToday) {
            activeSamples.maxOfOrNull { it.precipProbability } ?: fallbackPrecipProb
        } else {
            maxOf(fallbackPrecipProb, activeSamples.maxOfOrNull { it.precipProbability } ?: 0)
        }

        val resolvedSumMm = if (isToday) {
            activeSamples.sumOf { it.precipitationMm.coerceAtLeast(0.0) }
        } else {
            fallbackPrecipSumMm.coerceAtLeast(0.0)
        }

        // Waking window (7 AM .. 9 PM inclusive)
        val wakingSamples = activeSamples.filter { it.hour24 in 7..21 }.ifEmpty { activeSamples }
        val isWetSample: (RawHourlySample) -> Boolean = { s ->
            (isPrecipitationCode(s.weatherCode) && (s.precipitationMm >= 0.1 || s.precipProbability >= 35)) ||
                s.precipitationMm >= 0.25
        }

        val wakingWet = wakingSamples.filter(isWetSample)
        val allWet = activeSamples.filter(isWetSample)
        val wakingWetRatio = wakingWet.size.toDouble() / wakingSamples.size.coerceAtLeast(1).toDouble()

        // Only give the entire day a wet primary icon if precipitation meaningfully spans waking hours
        val shouldShowWetPrimary = wakingWet.size >= 3 || (wakingSamples.size <= 4 && wakingWetRatio >= 0.5) || wakingWetRatio >= 0.32

        if (shouldShowWetPrimary && wakingWet.isNotEmpty()) {
            val dominantWetCode = wakingWet
                .groupingBy { it.weatherCode }
                .eachCount()
                .maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
                ?.key ?: fallbackCode
            return ResolvedDaySummary(
                weatherCode = dominantWetCode,
                precipProbability = resolvedProb,
                precipitationSumMm = resolvedSumMm,
                secondaryPrecipBadge = null,
                isTimeAwareRemaining = isToday
            )
        }

        // Dominant dry sky condition during waking hours
        val dryWaking = wakingSamples.filterNot { isPrecipitationCode(it.weatherCode) }
        val primaryDryCode = if (dryWaking.isNotEmpty()) {
            dryWaking.groupingBy { it.weatherCode }
                .eachCount()
                .maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key })
                ?.key ?: 2
        } else {
            wakingSamples.first().weatherCode.takeIf { !isPrecipitationCode(it) } ?: 2
        }

        // Add concise secondary badge if brief precipitation occurs (e.g. overnight 1 AM or quick passing shower)
        val badge = if (allWet.isNotEmpty()) {
            val firstWet = allWet.first()
            val strongestCode = allWet.maxByOrNull { it.weatherCode }?.weatherCode ?: firstWet.weatherCode
            val noun = precipNoun(strongestCode)
            val hrs = allWet.size
            "${hrs}h $noun @ ${formatCompactHour12(firstWet.hour24)}"
        } else {
            null
        }

        return ResolvedDaySummary(
            weatherCode = primaryDryCode,
            precipProbability = resolvedProb,
            precipitationSumMm = resolvedSumMm,
            secondaryPrecipBadge = badge,
            isTimeAwareRemaining = isToday
        )
    }
}

object ConsensusCalculator {
    fun recompute(
        baseConsensus: ConsensusMetrics,
        stations: List<StationReading>,
        weights: StationWeightConfig = StationWeightConfig(),
        autoDownweightOutliers: Boolean = true
    ): ConsensusMetrics {
        if (stations.isEmpty()) return baseConsensus

        val qualityAssessments = StationQualityEvaluator.evaluateAll(stations)
        val weightedPairs = stations.map { st ->
            st to StationQualityEvaluator.effectiveWeight(
                station = st,
                weights = weights,
                assessments = qualityAssessments,
                autoDownweightOutliers = autoDownweightOutliers
            )
        }
        val activePairs = weightedPairs.filter { it.second > 0.001 }
        if (activePairs.isEmpty()) return baseConsensus

        val totalWeight = activePairs.sumOf { it.second }
        val weightedTemp = activePairs.sumOf { it.first.temperatureC * it.second } / totalWeight

        val humidityStations = activePairs.mapNotNull { (s, w) -> s.humidityPercent?.let { it to w } }
        val weightedHumidity = if (humidityStations.isNotEmpty()) {
            (humidityStations.sumOf { it.first * it.second } / humidityStations.sumOf { it.second }).roundToInt()
        } else baseConsensus.humidityPercent

        val windStations = activePairs.mapNotNull { (s, w) -> s.windSpeedKmh?.let { it to w } }
        val weightedWind = if (windStations.isNotEmpty()) {
            windStations.sumOf { it.first * it.second } / windStations.sumOf { it.second }
        } else baseConsensus.windSpeedKmh

        val pressureStations = activePairs.mapNotNull { (s, w) -> s.pressureHpa?.let { it to w } }
        val weightedPressure = if (pressureStations.isNotEmpty()) {
            pressureStations.sumOf { it.first * it.second } / pressureStations.sumOf { it.second }
        } else baseConsensus.pressureHpa

        val temps = activePairs.map { it.first.temperatureC }
        val spreadC = (temps.maxOrNull() ?: weightedTemp) - (temps.minOrNull() ?: weightedTemp)
        val mean = temps.average()
        val stdDev = sqrt(temps.map { (it - mean).pow(2) }.average())

        val agreement = (100.0 - (stdDev * 11.0) - (spreadC * 2.5)).roundToInt().coerceIn(55, 99)

        return baseConsensus.copy(
            temperatureC = weightedTemp,
            humidityPercent = weightedHumidity,
            windSpeedKmh = weightedWind,
            pressureHpa = weightedPressure,
            agreementScorePercent = agreement,
            tempSpreadC = spreadC,
            activeStationCount = activePairs.size
        )
    }
}

object WeatherFormatters {
    /**
     * Always converts raw floating-point Celsius to Fahrenheit BEFORE rounding to avoid skipped
     * integer °F values (e.g., 65°F, 67°F, 69°F) caused by rounding °C first.
     */
    fun celsiusToFahrenheitExact(tempC: Double): Double = (tempC * 9.0 / 5.0) + 32.0

    fun displayTempInt(tempC: Double, useFahrenheit: Boolean): Int {
        val exact = if (useFahrenheit) celsiusToFahrenheitExact(tempC) else tempC
        return exact.roundToInt()
    }

    fun formatTemp(tempC: Double, useFahrenheit: Boolean): String {
        return "${displayTempInt(tempC, useFahrenheit)}°"
    }

    fun formatTempWithUnit(tempC: Double, useFahrenheit: Boolean): String {
        return "${displayTempInt(tempC, useFahrenheit)}°${if (useFahrenheit) "F" else "C"}"
    }

    fun formatTempSpread(spreadC: Double, useFahrenheit: Boolean): String {
        val delta = if (useFahrenheit) spreadC * 9.0 / 5.0 else spreadC
        return String.format(java.util.Locale.US, "±%.1f°%s", delta / 2.0, if (useFahrenheit) "F" else "C")
    }

    fun formatWind(kmh: Double, useMph: Boolean): String {
        val speed = if (useMph) kmh * 0.621371 else kmh
        return "${speed.roundToInt()} ${if (useMph) "mph" else "km/h"}"
    }

    fun windCardinal(degrees: Int): String {
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((degrees % 360) + 360) % 360
        return dirs[((normalized + 22.5) / 45.0).toInt() % 8]
    }

    fun formatPressure(hpa: Double, useImperial: Boolean): Pair<String, String> {
        return if (useImperial) {
            val inHg = hpa * 0.0295299830714
            String.format(java.util.Locale.US, "%.2f", inHg) to "inHg"
        } else {
            "${hpa.roundToInt()}" to "hPa"
        }
    }

    fun formatVisibility(km: Double, useImperial: Boolean): Pair<String, String> {
        return if (useImperial) {
            val miles = (km * 0.621371).coerceAtLeast(0.1)
            val label = if (miles >= 9.5) "${miles.roundToInt()}" else String.format(java.util.Locale.US, "%.1f", miles)
            label to "mi"
        } else {
            val label = if (km >= 9.5) "${km.roundToInt()}" else String.format(java.util.Locale.US, "%.1f", km.coerceAtLeast(0.1))
            label to "km"
        }
    }

    fun formatPrecipitationAmount(mm: Double, useImperial: Boolean): Pair<String, String> {
        return if (useImperial) {
            val inches = (mm / 25.4).coerceAtLeast(0.0)
            val label = when {
                inches < 0.005 -> "0"
                inches < 0.05 -> "<0.05"
                else -> String.format(java.util.Locale.US, "%.2f", inches)
            }
            label to "in"
        } else {
            val cleanMm = mm.coerceAtLeast(0.0)
            val label = when {
                cleanMm < 0.05 -> "0"
                cleanMm < 1.0 -> String.format(java.util.Locale.US, "%.1f", cleanMm)
                else -> String.format(java.util.Locale.US, "%.1f", cleanMm)
            }
            label to "mm"
        }
    }

    fun formatShortDate(dateIso: String): String {
        val parts = dateIso.split("-")
        if (parts.size < 3) return dateIso
        val month = parts[1].toIntOrNull() ?: return dateIso
        val day = parts[2].take(2).toIntOrNull() ?: return dateIso
        return "$month/$day"
    }

    fun formatUpdatedClock(epochMillis: Long): String {
        return try {
            val fmt = java.text.SimpleDateFormat("h:mm a", java.util.Locale.US)
            "Updated ${fmt.format(java.util.Date(epochMillis))}"
        } catch (_: Exception) {
            "Updated now"
        }
    }

    fun wmoConditionTitle(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1 -> "Mainly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog & Mist"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing Drizzle"
        61 -> "Light Rain"
        63 -> "Moderate Rain"
        65 -> "Heavy Rain"
        66, 67 -> "Freezing Rain"
        71 -> "Light Snow"
        73 -> "Moderate Snow"
        75 -> "Heavy Snow"
        77 -> "Snow Grains"
        80, 81 -> "Rain Showers"
        82 -> "Violent Rain Showers"
        85, 86 -> "Snow Showers"
        95 -> "Thunderstorm"
        96, 99 -> "Severe Thunderstorm & Hail"
        else -> "Variable Conditions"
    }
}

data class SunsetPrediction(
    val scorePercent: Int,
    val verdictLabel: String,
    val goldenHourWindow: String,
    val reason: String
)

data class RainbowPrediction(
    val probabilityPercent: Int,
    val verdictLabel: String,
    val reason: String
)

data class SkyLabsForecast(
    val sunset: SunsetPrediction,
    val rainbow: RainbowPrediction
)

/**
 * Computes physics-informed SkyPulse Labs forecasts (inspired by Acme Weather / Waveform):
 * - Sunset Quality Score (0-100): favors 25-70% mid/high cloud canvas, crisp visibility, low heavy rain,
 *   and moderate humidity.
 * - Rainbow Opportunity (0-100%): requires moisture/showers paired with partial sky breaks for sunlight.
 */
object SkyLabsEngine {
    fun compute(bundle: WeatherBundle): SkyLabsForecast {
        val c = bundle.consensus
        val clouds = c.cloudCoverPercent.coerceIn(0, 100)
        val humidity = c.humidityPercent.coerceIn(0, 100)
        val visKm = c.visibilityKm.coerceAtLeast(0.1)
        val maxUpcomingPrecipProb = bundle.hourly.take(6).maxOfOrNull { it.precipProbability } ?: 0
        val maxUpcomingPrecipMm = bundle.hourly.take(6).maxOfOrNull { it.precipitationMm } ?: c.precipitationMm
        val hasImmediateNowcastRain = bundle.precipNowcast.any { it.precipitationMmPerHour >= 0.15 }

        // 1. Sunset Quality Score (0..100)
        val cloudCanvasScore = when {
            clouds in 30..68 -> 52 // Ideal broken clouds to catch crimson/amber light
            clouds in 15..29 -> 42
            clouds in 69..82 -> 34
            clouds < 15 -> 30 // Clear sky = clean warm gradient, fewer dramatic cloud textures
            clouds in 83..92 -> 20
            else -> 10 // Solid overcast deck blocks horizon glow
        }
        val visibilityScore = when {
            visKm >= 14.0 -> 24
            visKm >= 9.0 -> 19
            visKm >= 5.0 -> 11
            else -> 4 // Fog or thick haze mutes sunset colors
        }
        val humidityScore = when {
            humidity in 25..62 -> 16
            humidity in 63..78 -> 10
            humidity < 25 -> 12
            else -> 5
        }
        val rainPenalty = when {
            c.precipitationMm >= 2.5 || maxUpcomingPrecipMm >= 3.5 -> -22
            c.precipitationMm >= 0.5 -> -8
            clouds in 30..75 && (c.precipitationMm > 0.0 || maxUpcomingPrecipProb >= 30) -> 6 // Post-shower clearing glow!
            else -> 4
        }

        val sunsetScore = (cloudCanvasScore + visibilityScore + humidityScore + rainPenalty).coerceIn(8, 98)
        val sunsetVerdict = when {
            sunsetScore >= 82 -> "Stunning Glow"
            sunsetScore >= 68 -> "Great Sunset"
            sunsetScore >= 50 -> "Fair Colors"
            sunsetScore >= 32 -> "Muted Sky"
            else -> "Clouded Out"
        }
        val sunsetReason = when {
            clouds >= 93 -> "Dense overcast (${clouds}% cloud cover) likely blocks direct horizon light."
            visKm < 5.0 -> "Reduced visibility from haze or fog may mute evening colors."
            clouds in 30..68 && visKm >= 9.0 -> "Sweet-spot ${clouds}% cloud canvas with crisp visibility for vivid orange & magenta light."
            clouds < 15 -> "Mostly clear sky (${clouds}% clouds) gives a clean golden gradient without dramatic cloud textures."
            else -> "Partial cloud breaks (${clouds}% cover) with ${humidity}% humidity give moderate evening color."
        }
        val goldenWindow = bundle.daylight?.sunsetLabel?.takeIf { it.isNotBlank() }
            ?.let { "Golden hour before $it" }
            ?: "1h before sunset"

        // 2. Rainbow Likelihood (0..100%)
        val hasRainSignal = hasImmediateNowcastRain ||
            c.precipitationMm >= 0.1 ||
            maxUpcomingPrecipMm >= 0.15 ||
            maxUpcomingPrecipProb >= 35
        val skyBreakScore = when {
            clouds in 25..78 -> 42 // Needs sun breaks opposite rain curtains
            clouds in 15..24 || clouds in 79..88 -> 24
            clouds > 88 -> 8 // Too overcast for direct sunbeam refraction
            else -> 12 // Too clear = rarely enough nearby rain drops
        }
        val moistureScore = when {
            hasImmediateNowcastRain || c.precipitationMm >= 0.2 -> 38
            maxUpcomingPrecipProb >= 55 || maxUpcomingPrecipMm >= 0.5 -> 30
            maxUpcomingPrecipProb >= 35 -> 20
            else -> 4
        }
        val sunAngleBonus = when {
            !c.isDay -> -45 // Sun is below horizon (no solar rainbow at night)
            bundle.daylight != null && (bundle.daylight.progressFraction < 0.28f || bundle.daylight.progressFraction > 0.70f) -> 16 // Low sun angle (< 42 deg) is prime rainbow geometry!
            else -> 4
        }

        val rawRainbow = if (!hasRainSignal) {
            (moistureScore + (if (c.isDay) 4 else 0)).coerceIn(2, 14)
        } else {
            (skyBreakScore + moistureScore + sunAngleBonus).coerceIn(5, 94)
        }
        val rainbowVerdict = when {
            !c.isDay -> "Nighttime"
            rawRainbow >= 70 -> "High Chance"
            rawRainbow >= 45 -> "Possible"
            rawRainbow >= 20 -> "Low Chance"
            else -> "Unlikely"
        }
        val rainbowReason = when {
            !c.isDay -> "Solar rainbows require sunlight — check again during morning or late-afternoon showers."
            !hasRainSignal -> "Air is dry with no nearby showers detected on radar."
            clouds > 88 -> "Showers are nearby, but heavy overcast (${clouds}%) limits direct sunlight breaks."
            rawRainbow >= 60 -> "Nearby showers plus ${clouds}% broken clouds create prime sunlight-through-rain geometry."
            else -> "Spotty moisture (${maxUpcomingPrecipProb}% precip chance) with mixed cloud cover."
        }

        return SkyLabsForecast(
            sunset = SunsetPrediction(
                scorePercent = sunsetScore,
                verdictLabel = sunsetVerdict,
                goldenHourWindow = goldenWindow,
                reason = sunsetReason
            ),
            rainbow = RainbowPrediction(
                probabilityPercent = rawRainbow,
                verdictLabel = rainbowVerdict,
                reason = rainbowReason
            )
        )
    }
}

enum class ForecastCardId(
    val label: String,
    val subtitle: String,
    val span: Int = 2, // 1 = half-width tile (pairs in 2-col grid), 2 = full-width card
    val detailToggleLabel: String = "Show card insight note",
    val supportsItemLimit: Boolean = false,
    val itemLimitOptions: List<Int> = emptyList(),
    val itemLimitUnit: String = ""
) {
    WEATHER_BRIEF(
        label = "Weather Brief",
        subtitle = "Live natural-language snapshot of today's sky",
        span = 2,
        detailToggleLabel = "Show brief highlight badge"
    ),
    MINUTECAST(
        label = "Next-Hour Rain",
        subtitle = "Minute-by-minute precipitation outlook for the next 60 min",
        span = 2,
        detailToggleLabel = "Show rain radar tip"
    ),
    AI_SUMMARY(
        label = "Daily AI Summary",
        subtitle = "One-liner briefing in your chosen tone",
        span = 2,
        detailToggleLabel = "Show tone & source badge"
    ),
    PERSONAL_STATION(
        label = "My Weather Station",
        subtitle = "Live backyard hardware telemetry & extra sensors",
        span = 2,
        detailToggleLabel = "Show sensor connection note"
    ),
    FORECAST_SOURCE(
        label = "Model Compare",
        subtitle = "Switch ECMWF, NOAA GFS, ICON & inspect spread",
        span = 2,
        detailToggleLabel = "Show spread explanation"
    ),
    HOURLY(
        label = "Hourly Forecast",
        subtitle = "24h strip plus multi-model uncertainty curve",
        span = 2,
        detailToggleLabel = "Show model outlook tip",
        supportsItemLimit = true,
        itemLimitOptions = listOf(6, 12, 0),
        itemLimitUnit = "hours"
    ),
    TEN_DAY(
        label = "10-Day Outlook",
        subtitle = "Tap any day for full hourly curves & rain breakdown",
        span = 2,
        detailToggleLabel = "Show tap-for-details hint",
        supportsItemLimit = true,
        itemLimitOptions = listOf(5, 7, 0),
        itemLimitUnit = "days"
    ),
    PRECIP_TILE(
        label = "Precipitation",
        subtitle = "Standalone rainfall total tile — drag anywhere",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    CONSENSUS_TILE(
        label = "Consensus",
        subtitle = "Standalone station agreement tile — drag anywhere",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    WEATHER_MAP(
        label = "Weather Map",
        subtitle = "Interactive precipitation radar snapshot card",
        span = 2,
        detailToggleLabel = "Show radar shortcut hint"
    ),
    WIND_TILE(
        label = "Wind",
        subtitle = "Live wind speed & direction compass tile",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    SUN_MOON_TILE(
        label = "Sun & Moon",
        subtitle = "Sunrise, sunset & live moon illumination — tap for full astronomy",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    UV_TILE(
        label = "UV Index",
        subtitle = "UV exposure rating tile",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    AIR_QUALITY_TILE(
        label = "Air Quality",
        subtitle = "Live AQI rating & spectrum tile",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    VISIBILITY_TILE(
        label = "Visibility",
        subtitle = "Horizontal visibility distance tile",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    HUMIDITY_TILE(
        label = "Humidity",
        subtitle = "Relative humidity & dew point tile",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    PRESSURE_TILE(
        label = "Pressure",
        subtitle = "Barometric pressure gauge tile",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    CLOUD_GUSTS_TILE(
        label = "Cloud & Gusts",
        subtitle = "Sky cloud cover & peak wind gust ring tile",
        span = 1,
        detailToggleLabel = "Show tap hint"
    ),
    POLLEN_CARD(
        label = "Pollen",
        subtitle = "Grass, tree & weed allergen levels card",
        span = 2,
        detailToggleLabel = "Show tap hint"
    ),
    MOON_ASTRONOMY(
        label = "Moon & Astronomy",
        subtitle = "Also built into Sun & moon; enable here as a standalone card",
        span = 2,
        detailToggleLabel = "Show next Full/New Moon & daylight chips"
    ),
    SKY_LABS(
        label = "SkyPulse Labs",
        subtitle = "Sunset glow score & rainbow optics probability",
        span = 2,
        detailToggleLabel = "Show golden-hour cue"
    ),
    STATION_CONSENSUS(
        label = "Station Weights",
        subtitle = "Live METAR/model telemetry & custom weighting",
        span = 2,
        detailToggleLabel = "Show weighting formula note",
        supportsItemLimit = true,
        itemLimitOptions = listOf(3, 5, 0),
        itemLimitUnit = "stations"
    ),
    OUTDOOR_PLANNER(
        label = "Outdoor & Commute",
        subtitle = "Best 2-hour window plus AM/PM commute comfort ratings",
        span = 2,
        detailToggleLabel = "Show hourly comfort breakdown"
    ),
    WHAT_TO_WEAR(
        label = "What to Wear",
        subtitle = "Clothing layers and gear tips tailored to live weather",
        span = 2,
        detailToggleLabel = "Show detailed gear notes"
    ),
    TREND_CHART(
        label = "24-Hour Trends",
        subtitle = "Interactive chart for temp, rain chance, wind & UV",
        span = 2,
        detailToggleLabel = "Show tap-to-inspect tip"
    ),
    GROUND_TRUTH(
        label = "Check-In",
        subtitle = "Log local conditions & optional encrypted mesh sharing",
        span = 2,
        detailToggleLabel = "Show privacy sharing badge"
    );

    val isHalfWidthTile: Boolean get() = span == 1
}

enum class CardAccentStyle(val label: String) {
    DEFAULT("Default"),
    WARM_PEACH("Warm Peach"),
    RAIN_BLUE("Sky Blue"),
    MINIMAL_OUTLINE("Crisp Outline")
}

data class ForecastCardOptions(
    val compact: Boolean = false,
    val showDetails: Boolean = true,
    val itemLimit: Int = 0,
    val accentStyle: CardAccentStyle = CardAccentStyle.DEFAULT,
    val customLabel: String = ""
) {
    fun normalized(cardId: ForecastCardId): ForecastCardOptions {
        val cleanLabel = customLabel.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(32)
        val validLimit = if (cardId.supportsItemLimit && itemLimit in cardId.itemLimitOptions) {
            itemLimit
        } else {
            0
        }
        return copy(
            itemLimit = validLimit,
            customLabel = cleanLabel
        )
    }

    fun isDefault(): Boolean =
        !compact && showDetails && itemLimit == 0 && accentStyle == CardAccentStyle.DEFAULT && customLabel.isBlank()
}

enum class BentoTileId(val label: String) {
    WIND("Wind"),
    SUNRISE_SUNSET("Sunrise, sunset & moon"),
    UV("UV index"),
    AIR_QUALITY("Air quality"),
    VISIBILITY("Visibility"),
    HUMIDITY("Humidity"),
    PRESSURE("Pressure"),
    CLOUD_GUSTS("Cloud cover & gusts"),
    POLLEN("Pollen")
}

enum class ForecastLayoutPreset(val label: String, val description: String) {
    PIXEL_CLEAN("Pixel Clean", "Lean & airy — Brief, Next-Hour Rain, Hourly, 10-Day, Map & Bento (Sun & Moon combined)"),
    DATA_NERD("Data Nerd", "All cards visible with Models, Stations & Labs up top"),
    STORM_CHASER("Storm Chaser", "Next-Hour Rain, Map, Models & Hourly front and center")
}

data class ForecastLayoutConfig(
    val order: List<ForecastCardId> = DEFAULT_PIXEL_CLEAN_ORDER,
    val hidden: Set<ForecastCardId> = DEFAULT_PIXEL_CLEAN_HIDDEN,
    val bentoOrder: List<BentoTileId> = BentoTileId.entries.toList(),
    val hiddenBentoTiles: Set<BentoTileId> = emptySet(),
    val cardOptions: Map<ForecastCardId, ForecastCardOptions> = emptyMap()
) {
    fun normalized(): ForecastLayoutConfig {
        val validDistinct = order.distinct()
        val missing = ForecastCardId.entries.filterNot { it in validDistinct }
        val validBento = bentoOrder.distinct()
        val missingBento = BentoTileId.entries.filterNot { it in validBento }
        val cleanOptions = cardOptions.entries
            .mapNotNull { (id, opts) ->
                val norm = opts.normalized(id)
                if (norm.isDefault()) null else id to norm
            }
            .toMap()
        return copy(
            order = validDistinct + missing,
            bentoOrder = validBento + missingBento,
            cardOptions = cleanOptions
        )
    }

    fun optionsFor(card: ForecastCardId): ForecastCardOptions =
        (cardOptions[card] ?: ForecastCardOptions()).normalized(card)

    fun updateCardOptions(card: ForecastCardId, options: ForecastCardOptions): ForecastLayoutConfig {
        val norm = normalized()
        val clean = options.normalized(card)
        val nextMap = norm.cardOptions.toMutableMap()
        if (clean.isDefault()) {
            nextMap.remove(card)
        } else {
            nextMap[card] = clean
        }
        return norm.copy(cardOptions = nextMap)
    }

    fun resetCardOptions(card: ForecastCardId): ForecastLayoutConfig =
        updateCardOptions(card, ForecastCardOptions())

    fun visibleCards(): List<ForecastCardId> = normalized().order.filterNot { it in hidden }

    fun visibleBentoTiles(): List<BentoTileId> = normalized().bentoOrder.filterNot { it in hiddenBentoTiles }

    fun moveCard(card: ForecastCardId, moveUp: Boolean): ForecastLayoutConfig {
        val norm = normalized()
        val list = norm.order.toMutableList()
        val idx = list.indexOf(card)
        if (idx == -1) return norm
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in list.indices) return norm
        val item = list.removeAt(idx)
        list.add(target, item)
        return norm.copy(order = list)
    }

    /**
     * Moves a card up or down relative to currently visible cards on the forecast screen
     * so inline reordering always shifts the card visually by one slot.
     */
    fun moveVisibleCard(card: ForecastCardId, moveUp: Boolean, activeVisible: List<ForecastCardId>): ForecastLayoutConfig {
        val norm = normalized()
        val visIdx = activeVisible.indexOf(card)
        if (visIdx == -1) return norm
        val targetVisIdx = if (moveUp) visIdx - 1 else visIdx + 1
        if (targetVisIdx !in activeVisible.indices) return norm
        val swapNeighbor = activeVisible[targetVisIdx]
        val list = norm.order.toMutableList()
        val idxA = list.indexOf(card)
        val idxB = list.indexOf(swapNeighbor)
        if (idxA == -1 || idxB == -1) return norm
        list[idxA] = swapNeighbor
        list[idxB] = card
        return norm.copy(order = list)
    }

    /**
     * Freeform Android home-screen style move: removes [dragged] from its current slot
     * and inserts it directly at [target]'s position in the layout order.
     */
    fun moveCardToTarget(dragged: ForecastCardId, target: ForecastCardId): ForecastLayoutConfig {
        if (dragged == target) return this
        val norm = normalized()
        val list = norm.order.toMutableList()
        val fromIdx = list.indexOf(dragged)
        val toIdx = list.indexOf(target)
        if (fromIdx == -1 || toIdx == -1 || fromIdx == toIdx) return norm
        val item = list.removeAt(fromIdx)
        list.add(toIdx, item)
        return norm.copy(order = list)
    }

    fun hideCard(card: ForecastCardId): ForecastLayoutConfig {
        val norm = normalized()
        val nextHidden = norm.hidden + card
        if (nextHidden.size >= ForecastCardId.entries.size) return norm
        return norm.copy(hidden = nextHidden)
    }

    fun showCard(card: ForecastCardId): ForecastLayoutConfig {
        val norm = normalized()
        return norm.copy(hidden = norm.hidden - card)
    }

    fun toggleVisibility(card: ForecastCardId): ForecastLayoutConfig {
        val norm = normalized()
        val nextHidden = if (card in norm.hidden) norm.hidden - card else norm.hidden + card
        // Prevent hiding every single card
        if (nextHidden.size >= ForecastCardId.entries.size) return norm
        return norm.copy(hidden = nextHidden)
    }

    fun moveBentoTile(tile: BentoTileId, moveUp: Boolean): ForecastLayoutConfig {
        val norm = normalized()
        val list = norm.bentoOrder.toMutableList()
        val idx = list.indexOf(tile)
        if (idx == -1) return norm
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in list.indices) return norm
        val item = list.removeAt(idx)
        list.add(target, item)
        return norm.copy(bentoOrder = list)
    }

    fun toggleBentoTile(tile: BentoTileId): ForecastLayoutConfig {
        val norm = normalized()
        val nextHidden = if (tile in norm.hiddenBentoTiles) norm.hiddenBentoTiles - tile else norm.hiddenBentoTiles + tile
        if (nextHidden.size >= BentoTileId.entries.size) return norm
        return norm.copy(hiddenBentoTiles = nextHidden)
    }

    companion object {
        val DEFAULT_PIXEL_CLEAN_ORDER: List<ForecastCardId> = listOf(
            ForecastCardId.WEATHER_BRIEF,
            ForecastCardId.MINUTECAST,
            ForecastCardId.HOURLY,
            ForecastCardId.OUTDOOR_PLANNER,
            ForecastCardId.WHAT_TO_WEAR,
            ForecastCardId.TREND_CHART,
            ForecastCardId.TEN_DAY,
            ForecastCardId.PRECIP_TILE,
            ForecastCardId.CONSENSUS_TILE,
            ForecastCardId.WEATHER_MAP,
            ForecastCardId.WIND_TILE,
            ForecastCardId.SUN_MOON_TILE,
            ForecastCardId.UV_TILE,
            ForecastCardId.AIR_QUALITY_TILE,
            ForecastCardId.VISIBILITY_TILE,
            ForecastCardId.HUMIDITY_TILE,
            ForecastCardId.PRESSURE_TILE,
            ForecastCardId.CLOUD_GUSTS_TILE,
            ForecastCardId.POLLEN_CARD,
            ForecastCardId.MOON_ASTRONOMY,
            ForecastCardId.SKY_LABS,
            ForecastCardId.AI_SUMMARY,
            ForecastCardId.FORECAST_SOURCE,
            ForecastCardId.STATION_CONSENSUS,
            ForecastCardId.PERSONAL_STATION,
            ForecastCardId.GROUND_TRUTH
        )

        val DEFAULT_PIXEL_CLEAN_HIDDEN: Set<ForecastCardId> = setOf(
            ForecastCardId.MOON_ASTRONOMY,
            ForecastCardId.SKY_LABS,
            ForecastCardId.AI_SUMMARY,
            ForecastCardId.FORECAST_SOURCE,
            ForecastCardId.STATION_CONSENSUS,
            ForecastCardId.PERSONAL_STATION,
            ForecastCardId.GROUND_TRUTH
        )

        fun forPreset(preset: ForecastLayoutPreset): ForecastLayoutConfig = when (preset) {
            ForecastLayoutPreset.PIXEL_CLEAN -> ForecastLayoutConfig(
                order = DEFAULT_PIXEL_CLEAN_ORDER,
                hidden = DEFAULT_PIXEL_CLEAN_HIDDEN
            )

            ForecastLayoutPreset.DATA_NERD -> ForecastLayoutConfig(
                order = listOf(
                    ForecastCardId.WEATHER_BRIEF,
                    ForecastCardId.MINUTECAST,
                    ForecastCardId.FORECAST_SOURCE,
                    ForecastCardId.PERSONAL_STATION,
                    ForecastCardId.HOURLY,
                    ForecastCardId.STATION_CONSENSUS,
                    ForecastCardId.PRECIP_TILE,
                    ForecastCardId.CONSENSUS_TILE,
                    ForecastCardId.WIND_TILE,
                    ForecastCardId.SUN_MOON_TILE,
                    ForecastCardId.UV_TILE,
                    ForecastCardId.AIR_QUALITY_TILE,
                    ForecastCardId.VISIBILITY_TILE,
                    ForecastCardId.HUMIDITY_TILE,
                    ForecastCardId.PRESSURE_TILE,
                    ForecastCardId.CLOUD_GUSTS_TILE,
                    ForecastCardId.POLLEN_CARD,
                    ForecastCardId.TEN_DAY,
                    ForecastCardId.MOON_ASTRONOMY,
                    ForecastCardId.SKY_LABS,
                    ForecastCardId.WEATHER_MAP,
                    ForecastCardId.AI_SUMMARY,
                    ForecastCardId.GROUND_TRUTH
                ),
                hidden = emptySet()
            )

            ForecastLayoutPreset.STORM_CHASER -> ForecastLayoutConfig(
                order = listOf(
                    ForecastCardId.MINUTECAST,
                    ForecastCardId.WEATHER_MAP,
                    ForecastCardId.PRECIP_TILE,
                    ForecastCardId.WIND_TILE,
                    ForecastCardId.CLOUD_GUSTS_TILE,
                    ForecastCardId.PRESSURE_TILE,
                    ForecastCardId.WEATHER_BRIEF,
                    ForecastCardId.FORECAST_SOURCE,
                    ForecastCardId.HOURLY,
                    ForecastCardId.STATION_CONSENSUS,
                    ForecastCardId.CONSENSUS_TILE,
                    ForecastCardId.VISIBILITY_TILE,
                    ForecastCardId.TEN_DAY,
                    ForecastCardId.SUN_MOON_TILE,
                    ForecastCardId.HUMIDITY_TILE,
                    ForecastCardId.UV_TILE,
                    ForecastCardId.AIR_QUALITY_TILE,
                    ForecastCardId.POLLEN_CARD,
                    ForecastCardId.MOON_ASTRONOMY,
                    ForecastCardId.PERSONAL_STATION,
                    ForecastCardId.AI_SUMMARY,
                    ForecastCardId.GROUND_TRUTH,
                    ForecastCardId.SKY_LABS
                ),
                hidden = setOf(ForecastCardId.SKY_LABS, ForecastCardId.AI_SUMMARY, ForecastCardId.MOON_ASTRONOMY)
            )
        }
    }
}

data class SmartAlertRules(
    val rainStartingSoon: Boolean = true,
    val highUvEnabled: Boolean = true,
    val highUvThreshold: Int = 7,
    val freezeAlertEnabled: Boolean = true,
    val highWindEnabled: Boolean = false,
    val highWindMphThreshold: Int = 25,
    val greatSunsetEnabled: Boolean = true,
    val rainbowAlertEnabled: Boolean = true
)

/**
 * Strictly non-personal hourly & daily widget cells for SkyPulse's Home Screen Widget suite.
 */
data class WidgetHourlySlot(
    val timeLabel: String,
    val tempDisplay: String,
    val precipBadge: String
)

data class WidgetDailySlot(
    val dayLabel: String,
    val highDisplay: String,
    val lowDisplay: String,
    val precipBadge: String
)

/**
 * Strictly non-personal weather snapshot persisted locally for SkyPulse's zero-dependency
 * Android Home Screen Widget suite (Current, Compact, Hourly, Severe Alerts, Detailed Telemetry).
 */
data class WidgetWeatherSnapshot(
    val locationName: String,
    val tempDisplay: String,
    val conditionTitle: String,
    val highLowDisplay: String,
    val rainSummaryLine: String,
    val updatedLabel: String,
    val feelsLikeDisplay: String = "",
    val windDisplay: String = "",
    val humidityDisplay: String = "",
    val uvDisplay: String = "",
    val aqiDisplay: String = "",
    val pressureDisplay: String = "",
    val activeAlertCount: Int = 0,
    val topAlertBadge: String = "",
    val topAlertTitle: String = "",
    val topAlertDetail: String = "",
    val hourlySlots: List<WidgetHourlySlot> = emptyList(),
    val dailySlots: List<WidgetDailySlot> = emptyList(),
    val stationCount: Int = 0,
    val communityStationCount: Int = 0,
    val consensusPercent: Int = 0
) {
    val consensusBadgeLabel: String
        get() = when {
            stationCount <= 0 -> ""
            communityStationCount > 0 && consensusPercent > 0 ->
                "$consensusPercent% • $stationCount stn ($communityStationCount local)"
            consensusPercent > 0 -> "$consensusPercent% • $stationCount stn"
            else -> "$stationCount stn"
        }
}

object WidgetSnapshotBuilder {
    fun fromBundle(
        bundle: WeatherBundle,
        useFahrenheit: Boolean,
        useMph: Boolean = useFahrenheit
    ): WidgetWeatherSnapshot {
        val c = bundle.consensus
        val today = bundle.daily.firstOrNull()
        val tempDisplay = WeatherFormatters.formatTemp(c.temperatureC, useFahrenheit)
        val highLowDisplay = if (today != null) {
            "H:${WeatherFormatters.formatTemp(today.tempMaxC, useFahrenheit)}  L:${WeatherFormatters.formatTemp(today.tempMinC, useFahrenheit)}"
        } else {
            "Feels ${WeatherFormatters.formatTemp(c.feelsLikeC, useFahrenheit)}"
        }

        val firstWetNowcast = bundle.precipNowcast.firstOrNull { it.precipitationMmPerHour >= 0.1 }
        val topAlert = bundle.alerts.firstOrNull()
        val rainSummary = when {
            topAlert != null -> "Alert: ${topAlert.event}"
            firstWetNowcast != null && firstWetNowcast.offsetMinutes == 0 ->
                "${firstWetNowcast.intensityLabel} rain now • ${c.agreementScorePercent}% station match"
            firstWetNowcast != null ->
                "Rain starting in ~${firstWetNowcast.offsetMinutes} min"
            today?.secondaryPrecipBadge != null ->
                "${today.secondaryPrecipBadge} • Dry now"
            else ->
                "No rain expected soon • ${c.agreementScorePercent}% agreement"
        }

        val topBadge = topAlert?.let {
            com.example.data.alerts.SevereAlertClassifier.classifyHazard(it).shortBadge
        } ?: ""

        val peakWind = maxOf(c.windSpeedKmh, c.windGustKmh)
        val windDisplay = if (c.windGustKmh > c.windSpeedKmh + 6.0) {
            "${WeatherFormatters.formatWind(c.windSpeedKmh, useMph)} (G ${WeatherFormatters.formatWind(peakWind, useMph)})"
        } else {
            "${WeatherFormatters.windCardinal(c.windDirectionDeg)} ${WeatherFormatters.formatWind(c.windSpeedKmh, useMph)}"
        }

        val hourlySlots = bundle.hourly.take(5).map { h ->
            WidgetHourlySlot(
                timeLabel = h.hourLabel.take(6),
                tempDisplay = WeatherFormatters.formatTemp(h.temperatureC, useFahrenheit),
                precipBadge = if (h.precipProbability >= 10) "${h.precipProbability}%" else "0%"
            )
        }

        val dailySlots = bundle.daily.take(4).mapIndexed { idx, d ->
            WidgetDailySlot(
                dayLabel = if (idx == 0) "Today" else d.dayLabel.take(4),
                highDisplay = WeatherFormatters.formatTemp(d.tempMaxC, useFahrenheit),
                lowDisplay = WeatherFormatters.formatTemp(d.tempMinC, useFahrenheit),
                precipBadge = "${d.precipProbability}%"
            )
        }

        val communityCount = bundle.stations.count {
            it.sourceType == StationSourceType.COMMUNITY_PWS || it.sourceType == StationSourceType.PERSONAL_STATION
        }

        return WidgetWeatherSnapshot(
            locationName = bundle.location.name.take(28),
            tempDisplay = tempDisplay,
            conditionTitle = c.conditionTitle.take(32),
            highLowDisplay = highLowDisplay,
            rainSummaryLine = rainSummary.take(54),
            updatedLabel = WeatherFormatters.formatUpdatedClock(bundle.fetchedAtMillis),
            feelsLikeDisplay = "Feels ${WeatherFormatters.formatTemp(c.feelsLikeC, useFahrenheit)}",
            windDisplay = windDisplay.take(24),
            humidityDisplay = "${c.humidityPercent}%",
            uvDisplay = String.format(java.util.Locale.US, "%.0f", c.uvIndex),
            aqiDisplay = bundle.airQuality?.usAqi?.toString() ?: "--",
            pressureDisplay = "${c.pressureHpa.toInt()} hPa",
            activeAlertCount = bundle.alerts.size,
            topAlertBadge = topBadge.take(16),
            topAlertTitle = (topAlert?.event ?: "").take(48),
            topAlertDetail = (topAlert?.headline ?: "").take(96),
            hourlySlots = hourlySlots,
            dailySlots = dailySlots,
            stationCount = bundle.stations.size,
            communityStationCount = communityCount,
            consensusPercent = c.agreementScorePercent
        )
    }
}


