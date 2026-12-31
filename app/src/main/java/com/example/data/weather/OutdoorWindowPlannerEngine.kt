package com.example.data.weather

import kotlin.math.abs
import kotlin.math.roundToInt

enum class ComfortRating(val label: String) {
    GREAT("Great"),
    FAIR("Fair"),
    POOR("Caution")
}

data class HourlyComfortSlot(
    val hourLabel: String,
    val hourOfDay: Int,
    val score: Int,
    val rating: ComfortRating,
    val temperatureC: Double,
    val precipProbability: Int,
    val windSpeedKmh: Double,
    val uvIndex: Double,
    val reason: String
)

data class CommuteWindowSummary(
    val label: String,
    val windowText: String,
    val score: Int,
    val rating: ComfortRating,
    val summary: String,
    val temperatureC: Double,
    val precipProbability: Int,
    val windSpeedKmh: Double
)

data class OutdoorWindowPlan(
    val bestWindowLabel: String,
    val bestWindowScore: Int,
    val bestWindowRating: ComfortRating,
    val bestWindowSummary: String,
    val morningCommute: CommuteWindowSummary?,
    val eveningCommute: CommuteWindowSummary?,
    val hourlySlots: List<HourlyComfortSlot>
)

/**
 * Computes outdoor comfort scores, the best contiguous 2-hour window, and AM/PM commute ratings
 * from hourly forecast telemetry using pure, unit-testable heuristics.
 */
object OutdoorWindowPlannerEngine {

    fun evaluate(
        hourly: List<HourlyForecastItem>,
        useFahrenheit: Boolean = true,
        useMph: Boolean = true
    ): OutdoorWindowPlan? {
        val sample = hourly.take(24)
        if (sample.isEmpty()) return null

        val slots = sample.map { item ->
            val hour = parseHour(item.timeIso)
            val (score, reason) = scoreHour(item, useFahrenheit, useMph)
            HourlyComfortSlot(
                hourLabel = item.hourLabel,
                hourOfDay = hour,
                score = score,
                rating = ratingFor(score),
                temperatureC = item.temperatureC,
                precipProbability = item.precipProbability,
                windSpeedKmh = item.windSpeedKmh,
                uvIndex = item.uvIndex,
                reason = reason
            )
        }

        val bestPair = findBestTwoHourWindow(slots)
        val bestLabel = if (bestPair.size >= 2) {
            "${bestPair.first().hourLabel} – ${bestPair.last().hourLabel}"
        } else {
            bestPair.first().hourLabel
        }
        val bestScore = bestPair.map { it.score }.average().roundToInt()
        val bestTemp = WeatherFormatters.formatTempWithUnit(
            bestPair.map { it.temperatureC }.average(),
            useFahrenheit
        )
        val bestPrecip = bestPair.maxOf { it.precipProbability }
        val bestWind = WeatherFormatters.formatWind(bestPair.maxOf { it.windSpeedKmh }, useMph)
        val bestSummary = buildString {
            append(bestTemp)
            append(" • ")
            append(if (bestPrecip <= 15) "Dry" else "$bestPrecip% rain risk")
            append(" • Wind $bestWind")
        }

        val morning = buildCommuteSummary("AM Commute", "7–9 AM", slots, 7..9, useFahrenheit, useMph)
        val evening = buildCommuteSummary("PM Commute", "4–6 PM", slots, 16..18, useFahrenheit, useMph)

        return OutdoorWindowPlan(
            bestWindowLabel = bestLabel,
            bestWindowScore = bestScore,
            bestWindowRating = ratingFor(bestScore),
            bestWindowSummary = bestSummary,
            morningCommute = morning,
            eveningCommute = evening,
            hourlySlots = slots.take(12)
        )
    }

    internal fun scoreHour(
        item: HourlyForecastItem,
        useFahrenheit: Boolean = true,
        useMph: Boolean = true
    ): Pair<Int, String> {
        var score = 100
        var topPenalty = 0
        var topReason = "Comfortable conditions"

        fun applyPenalty(points: Int, reason: String) {
            if (points <= 0) return
            score -= points
            if (points > topPenalty) {
                topPenalty = points
                topReason = reason
            }
        }

        // Precipitation risk
        when {
            item.precipProbability >= 70 || item.precipitationMm >= 2.5 ->
                applyPenalty(48, "Heavy rain risk (${item.precipProbability}%)")
            item.precipProbability >= 40 || item.precipitationMm >= 0.8 ->
                applyPenalty(28, "Showers possible (${item.precipProbability}%)")
            item.precipProbability >= 20 ->
                applyPenalty(12, "Spotty rain chance (${item.precipProbability}%)")
        }

        // Wind comfort (km/h)
        when {
            item.windSpeedKmh >= 42.0 ->
                applyPenalty(34, "Strong wind (${WeatherFormatters.formatWind(item.windSpeedKmh, useMph)})")
            item.windSpeedKmh >= 28.0 ->
                applyPenalty(18, "Breezy (${WeatherFormatters.formatWind(item.windSpeedKmh, useMph)})")
            item.windSpeedKmh >= 20.0 ->
                applyPenalty(8, "Light breeze")
        }

        // Temperature comfort band (15..24°C)
        val tempPenalty = when {
            item.temperatureC < 0.0 -> 36
            item.temperatureC < 7.0 -> 24
            item.temperatureC < 15.0 -> ((15.0 - item.temperatureC) * 1.6).roundToInt()
            item.temperatureC > 34.0 -> 40
            item.temperatureC > 29.0 -> 24
            item.temperatureC > 24.0 -> ((item.temperatureC - 24.0) * 2.0).roundToInt()
            else -> 0
        }
        if (tempPenalty >= 10) {
            val formatted = WeatherFormatters.formatTempWithUnit(item.temperatureC, useFahrenheit)
            val label = if (item.temperatureC < 15.0) "Chilly ($formatted)" else "Hot ($formatted)"
            applyPenalty(tempPenalty, label)
        } else {
            score -= tempPenalty
        }

        // High UV exposure
        when {
            item.uvIndex >= 8.0 -> applyPenalty(16, "Very high UV (${item.uvIndex.roundToInt()})")
            item.uvIndex >= 6.0 -> applyPenalty(8, "High UV (${item.uvIndex.roundToInt()})")
        }

        return score.coerceIn(0, 100) to topReason
    }

    internal fun ratingFor(score: Int): ComfortRating = when {
        score >= 75 -> ComfortRating.GREAT
        score >= 50 -> ComfortRating.FAIR
        else -> ComfortRating.POOR
    }

    private fun findBestTwoHourWindow(slots: List<HourlyComfortSlot>): List<HourlyComfortSlot> {
        if (slots.size == 1) return slots
        val daylightPairs = (0 until slots.lastIndex)
            .map { listOf(slots[it], slots[it + 1]) }
        val preferred = daylightPairs.filter { pair ->
            val h = pair.first().hourOfDay
            h in 6..20
        }.ifEmpty { daylightPairs }
        return preferred.maxByOrNull { pair -> pair.map { it.score }.average() } ?: listOf(slots.first())
    }

    private fun buildCommuteSummary(
        label: String,
        windowText: String,
        slots: List<HourlyComfortSlot>,
        hourRange: IntRange,
        useFahrenheit: Boolean,
        useMph: Boolean
    ): CommuteWindowSummary? {
        val matching = slots.filter { it.hourOfDay in hourRange }
        if (matching.isEmpty()) return null
        val avgScore = matching.map { it.score }.average().roundToInt()
        val avgTemp = matching.map { it.temperatureC }.average()
        val maxPrecip = matching.maxOf { it.precipProbability }
        val maxWind = matching.maxOf { it.windSpeedKmh }
        val primaryReason = matching.minByOrNull { it.score }?.reason ?: "Smooth conditions"
        val summary = buildString {
            append(primaryReason)
            append(" • ")
            append(WeatherFormatters.formatTempWithUnit(avgTemp, useFahrenheit))
            if (maxWind >= 20.0) {
                append(" • ${WeatherFormatters.formatWind(maxWind, useMph)}")
            }
        }
        return CommuteWindowSummary(
            label = label,
            windowText = windowText,
            score = avgScore,
            rating = ratingFor(avgScore),
            summary = summary,
            temperatureC = avgTemp,
            precipProbability = maxPrecip,
            windSpeedKmh = maxWind
        )
    }

    internal fun parseHour(timeIso: String): Int {
        val tIndex = timeIso.indexOf('T')
        if (tIndex == -1 || tIndex + 3 > timeIso.length) return -1
        return timeIso.substring(tIndex + 1, tIndex + 3).toIntOrNull() ?: -1
    }
}
