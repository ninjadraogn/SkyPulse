package com.example.data.alerts

import com.example.data.weather.AlertSeverity
import com.example.data.weather.SevereAlert
import com.example.data.weather.WeatherFormatters
import kotlin.math.roundToInt

/**
 * High-priority severe weather hazard categories supported by SkyPulse's
 * real-time alert notification system.
 */
enum class SevereHazardCategory(
    val shortBadge: String,
    val displayTitle: String,
    val channelId: String,
    val channelName: String,
    val channelDescription: String,
    val priorityRank: Int,
    val defaultSafetyAction: String
) {
    TORNADO(
        shortBadge = "TORNADO",
        displayTitle = "Tornado Warnings & Watches",
        channelId = "skypulse_hazard_tornado",
        channelName = "Tornado Alerts (Critical)",
        channelDescription = "Immediate high-priority tornado warnings and emergencies with urgent vibration",
        priorityRank = 4,
        defaultSafetyAction = "Move immediately to an interior room on the lowest floor away from windows."
    ),
    FLASH_FLOOD(
        shortBadge = "FLASH FLOOD",
        displayTitle = "Flash Flood Warnings",
        channelId = "skypulse_hazard_flash_flood",
        channelName = "Flash Flood Alerts (Urgent)",
        channelDescription = "Real-time flash flood warnings, rapid rain-rate spikes, and flood emergencies",
        priorityRank = 3,
        defaultSafetyAction = "Turn around, don't drown. Move to higher ground immediately and avoid flooded roadways."
    ),
    HIGH_WIND(
        shortBadge = "HIGH WIND",
        displayTitle = "High Wind & Severe Gusts",
        channelId = "skypulse_hazard_high_wind",
        channelName = "High Wind Alerts",
        channelDescription = "Damaging wind warnings, severe gusts, and anemometer threshold alerts",
        priorityRank = 2,
        defaultSafetyAction = "Stay indoors away from windows and tall trees, and secure loose outdoor objects."
    ),
    OTHER_SEVERE(
        shortBadge = "SEVERE",
        displayTitle = "Other Severe Advisories",
        channelId = "skypulse_severe_alerts",
        channelName = "Severe Weather Alerts",
        channelDescription = "Real-time NWS watches, warnings, and severe multi-station advisories",
        priorityRank = 1,
        defaultSafetyAction = "Monitor live Doppler radar and follow local emergency guidance."
    )
}

/**
 * User-configurable real-time severe hazard monitoring settings.
 * Persisted locally in LocalTuningStore with zero personal information.
 */
data class RealTimeSevereMonitorConfig(
    val enabled: Boolean = true,
    val backgroundPollingEnabled: Boolean = true,
    val tornadoEnabled: Boolean = true,
    val flashFloodEnabled: Boolean = true,
    val highWindEnabled: Boolean = true,
    val otherSevereEnabled: Boolean = true,
    val highWindGustThresholdMph: Int = 45,
    val foregroundPollMinutes: Int = 2,
    val backgroundPollMinutes: Int = 15,
    val playAudioSirenOnTornado: Boolean = true
) {
    fun normalized(): RealTimeSevereMonitorConfig = copy(
        highWindGustThresholdMph = highWindGustThresholdMph.coerceIn(25, 80),
        foregroundPollMinutes = foregroundPollMinutes.coerceIn(1, 10),
        backgroundPollMinutes = when {
            backgroundPollMinutes <= 15 -> 15
            backgroundPollMinutes <= 30 -> 30
            else -> 60
        }
    )

    fun isCategoryEnabled(category: SevereHazardCategory): Boolean = when (category) {
        SevereHazardCategory.TORNADO -> tornadoEnabled
        SevereHazardCategory.FLASH_FLOOD -> flashFloodEnabled
        SevereHazardCategory.HIGH_WIND -> highWindEnabled
        SevereHazardCategory.OTHER_SEVERE -> otherSevereEnabled
    }

    fun activeHazardSummary(): String {
        if (!enabled) return "Real-time monitor paused"
        val active = buildList {
            if (tornadoEnabled) add("Tornado")
            if (flashFloodEnabled) add("Flash Flood")
            if (highWindEnabled) add("High Wind")
            if (otherSevereEnabled) add("Severe")
        }
        return if (active.isEmpty()) {
            "No hazards selected"
        } else {
            active.joinToString(" • ")
        }
    }
}

data class RealTimeHazardPush(
    val dedupeKey: String,
    val category: SevereHazardCategory,
    val severity: AlertSeverity,
    val title: String,
    val headline: String,
    val safetyInstruction: String,
    val areaDesc: String,
    val isLiveTelemetryDerived: Boolean = false,
    val isTestPreview: Boolean = false
)

/**
 * Pure Kotlin real-time severe weather classifier and evaluator.
 * Evaluates official NWS alerts alongside live station anemometer wind gusts and
 * extreme rain-rate telemetry to generate urgent, deduplicated hazard pushes.
 */
object SevereAlertClassifier {

    fun classifyHazard(event: String, headline: String = "", tornadoTag: String? = null): SevereHazardCategory {
        val text = "$event $headline ${tornadoTag.orEmpty()}".lowercase()
        return when {
            !tornadoTag.isNullOrBlank() ||
                text.contains("tornado") ||
                text.contains("funnel cloud") ||
                text.contains("waterspout") -> SevereHazardCategory.TORNADO

            text.contains("flash flood") ||
                text.contains("flood emergency") ||
                text.contains("flood warning") ||
                text.contains("areal flood") ||
                text.contains("debris flow") -> SevereHazardCategory.FLASH_FLOOD

            text.contains("high wind") ||
                text.contains("extreme wind") ||
                text.contains("damaging wind") ||
                text.contains("wind advisory") ||
                text.contains("wind warning") ||
                text.contains("gale warning") ||
                text.contains("squall") -> SevereHazardCategory.HIGH_WIND

            else -> SevereHazardCategory.OTHER_SEVERE
        }
    }

    fun classifyHazard(alert: SevereAlert): SevereHazardCategory =
        classifyHazard(alert.event, alert.headline, alert.tornadoTag)

    fun evaluateRealTimeHazards(
        alerts: List<SevereAlert>,
        locationName: String,
        windSpeedKmh: Double?,
        windGustKmh: Double?,
        precipRateMmPerHour: Double?,
        config: RealTimeSevereMonitorConfig,
        minAlertLevel: String = "MODERATE",
        useMph: Boolean = true,
        dayStamp: String = "live"
    ): List<RealTimeHazardPush> {
        val safeConfig = config.normalized()
        if (!safeConfig.enabled) return emptyList()

        val minRank = when (minAlertLevel) {
            "EXTREME" -> AlertSeverity.EXTREME.rank
            "SEVERE" -> AlertSeverity.SEVERE.rank
            "MODERATE" -> AlertSeverity.MODERATE.rank
            else -> AlertSeverity.MINOR.rank
        }

        val pushes = mutableListOf<RealTimeHazardPush>()
        var hasFloodAlert = false
        var hasWindAlert = false

        alerts.forEach { alert ->
            val category = classifyHazard(alert)
            if (category == SevereHazardCategory.FLASH_FLOOD) hasFloodAlert = true
            if (category == SevereHazardCategory.HIGH_WIND) hasWindAlert = true

            if (!safeConfig.isCategoryEnabled(category)) return@forEach

            // Tornado, Flash Flood, and High Wind warnings always qualify regardless of low filter;
            // other general advisories respect minAlertLevel.
            val bypassMinRank = category == SevereHazardCategory.TORNADO ||
                category == SevereHazardCategory.FLASH_FLOOD ||
                category == SevereHazardCategory.HIGH_WIND
            if (!bypassMinRank && alert.severity.rank < minRank) return@forEach

            val titlePrefix = "${category.shortBadge}: ${alert.event}"
            pushes += RealTimeHazardPush(
                dedupeKey = "rt_${category.name}_${alert.id}_${alert.effectiveIso}",
                category = category,
                severity = alert.severity,
                title = titlePrefix.take(90),
                headline = alert.headline.ifBlank { "${alert.event} active for $locationName" },
                safetyInstruction = alert.instruction.ifBlank { category.defaultSafetyAction },
                areaDesc = alert.areaDesc.ifBlank { locationName },
                isLiveTelemetryDerived = false
            )
        }

        // Real-time anemometer High Wind Warning fallback (works globally & immediately on gust spikes)
        val peakWindKmh = maxOf(windSpeedKmh ?: 0.0, windGustKmh ?: 0.0)
        val windThresholdKmh = safeConfig.highWindGustThresholdMph / 0.621371
        if (safeConfig.highWindEnabled && !hasWindAlert && peakWindKmh >= windThresholdKmh) {
            val formattedPeak = WeatherFormatters.formatWind(peakWindKmh, useMph)
            val severity = if (peakWindKmh >= 93.0) AlertSeverity.EXTREME else AlertSeverity.SEVERE
            val locKey = locationName.lowercase().filter { it.isLetterOrDigit() }.take(20).ifBlank { "loc" }
            pushes += RealTimeHazardPush(
                dedupeKey = "rt_telemetry_wind_${locKey}_${safeConfig.highWindGustThresholdMph}_$dayStamp",
                category = SevereHazardCategory.HIGH_WIND,
                severity = severity,
                title = "HIGH WIND WARNING ($formattedPeak gusts)",
                headline = "Real-time station anemometers detected $formattedPeak winds near $locationName.",
                safetyInstruction = SevereHazardCategory.HIGH_WIND.defaultSafetyAction,
                areaDesc = locationName,
                isLiveTelemetryDerived = true
            )
        }

        // Real-time extreme rainfall rate Flash Flood risk detection (>= 35 mm/h torrential downpour)
        if (safeConfig.flashFloodEnabled && !hasFloodAlert && (precipRateMmPerHour ?: 0.0) >= 35.0) {
            val rateMm = precipRateMmPerHour ?: 35.0
            val rateLabel = if (useMph) {
                String.format(java.util.Locale.US, "%.1f in/hr", rateMm / 25.4)
            } else {
                "${rateMm.roundToInt()} mm/hr"
            }
            val locKey = locationName.lowercase().filter { it.isLetterOrDigit() }.take(20).ifBlank { "loc" }
            pushes += RealTimeHazardPush(
                dedupeKey = "rt_telemetry_flood_${locKey}_$dayStamp",
                category = SevereHazardCategory.FLASH_FLOOD,
                severity = AlertSeverity.SEVERE,
                title = "FLASH FLOOD RISK ($rateLabel downpour)",
                headline = "Extreme rainfall rate ($rateLabel) detected near $locationName — rapid runoff possible.",
                safetyInstruction = SevereHazardCategory.FLASH_FLOOD.defaultSafetyAction,
                areaDesc = locationName,
                isLiveTelemetryDerived = true
            )
        }

        return pushes
            .distinctBy { it.dedupeKey }
            .sortedWith(
                compareByDescending<RealTimeHazardPush> { it.category.priorityRank }
                    .thenByDescending { it.severity.rank }
            )
    }

    fun buildSampleTestPush(
        category: SevereHazardCategory,
        locationName: String,
        useMph: Boolean = true
    ): RealTimeHazardPush {
        val city = locationName.ifBlank { "your area" }
        return when (category) {
            SevereHazardCategory.TORNADO -> RealTimeHazardPush(
                dedupeKey = "test_tornado_${System.currentTimeMillis()}",
                category = SevereHazardCategory.TORNADO,
                severity = AlertSeverity.EXTREME,
                title = "TEST • TORNADO WARNING",
                headline = "Doppler-indicated rotation detected approaching $city. Seek shelter now.",
                safetyInstruction = category.defaultSafetyAction,
                areaDesc = city,
                isTestPreview = true
            )
            SevereHazardCategory.FLASH_FLOOD -> RealTimeHazardPush(
                dedupeKey = "test_flash_flood_${System.currentTimeMillis()}",
                category = SevereHazardCategory.FLASH_FLOOD,
                severity = AlertSeverity.SEVERE,
                title = "TEST • FLASH FLOOD WARNING",
                headline = "Torrential rainfall causing rapid street & creek flooding near $city.",
                safetyInstruction = category.defaultSafetyAction,
                areaDesc = city,
                isTestPreview = true
            )
            SevereHazardCategory.HIGH_WIND -> {
                val gustLabel = if (useMph) "62 mph" else "100 km/h"
                RealTimeHazardPush(
                    dedupeKey = "test_high_wind_${System.currentTimeMillis()}",
                    category = SevereHazardCategory.HIGH_WIND,
                    severity = AlertSeverity.SEVERE,
                    title = "TEST • HIGH WIND WARNING ($gustLabel)",
                    headline = "Damaging wind gusts up to $gustLabel detected across $city stations.",
                    safetyInstruction = category.defaultSafetyAction,
                    areaDesc = city,
                    isTestPreview = true
                )
            }
            SevereHazardCategory.OTHER_SEVERE -> RealTimeHazardPush(
                dedupeKey = "test_severe_${System.currentTimeMillis()}",
                category = SevereHazardCategory.OTHER_SEVERE,
                severity = AlertSeverity.SEVERE,
                title = "TEST • SEVERE WEATHER WARNING",
                headline = "Severe storm advisory test notification for $city.",
                safetyInstruction = category.defaultSafetyAction,
                areaDesc = city,
                isTestPreview = true
            )
        }
    }
}
