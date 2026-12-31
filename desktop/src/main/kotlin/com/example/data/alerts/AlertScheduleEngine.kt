package com.example.data.alerts

import com.example.data.weather.AlertSeverity
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Device-local schedule settings for optional morning weather briefings and quiet hours.
 * Stored strictly locally (excluded from cloud backup) and wiped by one-tap data wipe.
 */
data class AlertScheduleConfig(
    val dailyBriefingEnabled: Boolean = false,
    val briefingHour: Int = 7,
    val briefingMinute: Int = 30,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val bypassQuietForExtreme: Boolean = true
) {
    val sanitized: AlertScheduleConfig
        get() = copy(
            briefingHour = briefingHour.coerceIn(0, 23),
            briefingMinute = briefingMinute.coerceIn(0, 59),
            quietStartHour = quietStartHour.coerceIn(0, 23),
            quietEndHour = quietEndHour.coerceIn(0, 23)
        )

    fun formattedBriefingTime(): String {
        val h12 = when (val h = briefingHour.coerceIn(0, 23) % 12) {
            0 -> 12
            else -> h
        }
        val amPm = if (briefingHour < 12) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d %s", h12, briefingMinute.coerceIn(0, 59), amPm)
    }

    fun formattedQuietWindow(): String {
        fun fmtHour(hour: Int): String {
            val clamped = hour.coerceIn(0, 23)
            val h12 = if (clamped % 12 == 0) 12 else clamped % 12
            val amPm = if (clamped < 12) "AM" else "PM"
            return "$h12 $amPm"
        }
        return "${fmtHour(quietStartHour)} – ${fmtHour(quietEndHour)}"
    }
}

/**
 * Pure, unit-testable evaluator for Quiet Hours suppression and Morning Weather Briefing delivery.
 */
object AlertScheduleEvaluator {

    fun isInQuietHours(hourOfDay: Int, config: AlertScheduleConfig): Boolean {
        if (!config.quietHoursEnabled) return false
        val h = hourOfDay.coerceIn(0, 23)
        val start = config.quietStartHour.coerceIn(0, 23)
        val end = config.quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start < end) {
            h in start until end
        } else {
            // Overnight range, e.g. 22:00 -> 07:00
            h >= start || h < end
        }
    }

    fun shouldSuppressAlert(
        severity: AlertSeverity,
        hourOfDay: Int,
        config: AlertScheduleConfig
    ): Boolean {
        if (!isInQuietHours(hourOfDay, config)) return false
        if (config.bypassQuietForExtreme && severity == AlertSeverity.EXTREME) return false
        return true
    }

    fun shouldSuppressSmartOrBriefing(hourOfDay: Int, config: AlertScheduleConfig): Boolean =
        isInQuietHours(hourOfDay, config)

    fun dayKey(calendar: Calendar): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)

    fun isBriefingDue(
        now: Calendar,
        lastSentDayKey: String,
        config: AlertScheduleConfig
    ): Boolean {
        if (!config.dailyBriefingEnabled) return false
        val todayKey = dayKey(now)
        if (lastSentDayKey == todayKey) return false
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val targetMinutes = config.briefingHour.coerceIn(0, 23) * 60 + config.briefingMinute.coerceIn(0, 59)
        // Deliver within a 3-hour window starting at target briefing time so OS Doze delays still deliver
        return nowMinutes in targetMinutes..(targetMinutes + 180)
    }

    fun buildMorningBriefingMessage(
        bundle: WeatherBundle,
        useFahrenheit: Boolean,
        useMph: Boolean
    ): Pair<String, String> {
        val c = bundle.consensus
        val today = bundle.daily.firstOrNull()
        val tempNow = WeatherFormatters.formatTempWithUnit(c.temperatureC, useFahrenheit)
        val title = "${bundle.location.name}: $tempNow • ${c.conditionTitle}"

        val parts = mutableListOf<String>()
        if (today != null) {
            val hi = WeatherFormatters.formatTemp(today.tempMaxC, useFahrenheit)
            val lo = WeatherFormatters.formatTemp(today.tempMinC, useFahrenheit)
            parts.add("H $hi / L $lo")
            if (today.precipProbability >= 15) {
                parts.add("${today.precipProbability}% rain chance")
            } else {
                parts.add("Low rain chance")
            }
        }
        val feels = WeatherFormatters.formatTemp(c.feelsLikeC, useFahrenheit)
        parts.add("Feels $feels")
        parts.add("Wind ${WeatherFormatters.formatWind(c.windSpeedKmh, useMph)}")

        val topAlert = bundle.alerts.firstOrNull()
        if (topAlert != null) {
            parts.add("Alert: ${topAlert.event}")
        }
        val stationNote = if (bundle.stations.size >= 2) {
            "${bundle.stations.size} stations (${c.agreementScorePercent}% match)"
        } else {
            ""
        }
        if (stationNote.isNotBlank()) parts.add(stationNote)

        return title to parts.joinToString(" • ")
    }

    fun buildSummaryFromSnapshot(
        locationName: String,
        tempDisplay: String,
        conditionTitle: String,
        highLowDisplay: String,
        rainSummaryLine: String,
        topAlertTitle: String
    ): Pair<String, String> {
        val title = "$locationName: $tempDisplay • $conditionTitle"
        val body = buildList {
            if (highLowDisplay.isNotBlank()) add(highLowDisplay)
            if (rainSummaryLine.isNotBlank()) add(rainSummaryLine)
            if (topAlertTitle.isNotBlank()) add("Active: $topAlertTitle")
        }.joinToString(" • ").ifBlank { "Tap SkyPulse to view today's forecast." }
        return title to body
    }

    fun currentHourOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMillis
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    fun sanitizeHour(hour: Int): Int = ((hour % 24) + 24) % 24
    fun sanitizeMinute(minute: Int): Int = ((minute % 60) + 60) % 60

    fun formatCompactDuration(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        return if (safe >= 60) "${safe / 60}h ${(safe % 60).toString().padStart(2, '0')}m"
        else "${safe.toDouble().roundToInt()}m"
    }
}
