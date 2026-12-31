package com.example.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.weather.AlertSeverity
import com.example.data.weather.LocalTuningStore
import com.example.data.weather.SevereAlert
import com.example.data.weather.SkyLabsEngine
import com.example.data.weather.SmartAlertRules
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import java.util.Collections
import kotlin.math.roundToInt

private const val CHANNEL_ID = "skypulse_severe_alerts"
private const val CHANNEL_NAME = "Severe Weather Alerts"
private const val SMART_CHANNEL_ID = "skypulse_smart_alerts"
private const val SMART_CHANNEL_NAME = "Smart Weather Triggers"
private const val RADAR_STORM_CHANNEL_ID = "skypulse_radar_loop_storms"
private const val RADAR_STORM_CHANNEL_NAME = "Radar Severe Storm Warnings"
private const val MORNING_BRIEFING_CHANNEL_ID = "skypulse_morning_briefing"
private const val MORNING_BRIEFING_CHANNEL_NAME = "Daily Morning Briefing"
private const val MORNING_BRIEFING_NOTIF_ID = 77401

/**
 * Dispatches deduplicated local Android notifications for active severe weather advisories
 * and user-configured zero-spam Smart Alert Rules (rain starting soon, UV, freeze, wind, sunset, rainbow).
 * Respects Android 13+ POST_NOTIFICATIONS runtime permission.
 */
class SevereAlertNotifier(context: Context) {
    private val appContext = context.applicationContext
    private val localStore = LocalTuningStore(appContext)
    private val notifiedAlertIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    init {
        ensureNotificationChannel()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNewAlerts(
        locationTitle: String,
        alerts: List<SevereAlert>,
        minAlertLevel: String,
        enabled: Boolean
    ): Int {
        if (!enabled || alerts.isEmpty()) return 0
        if (!hasNotificationPermission()) {
            AppDebugLogger.warn(
                DebugCategory.WEATHER,
                "Skipped local alert notification (POST_NOTIFICATIONS not granted)"
            )
            return 0
        }

        val minRank = when (minAlertLevel) {
            "EXTREME" -> AlertSeverity.EXTREME.rank
            "SEVERE" -> AlertSeverity.SEVERE.rank
            "MODERATE" -> AlertSeverity.MODERATE.rank
            else -> AlertSeverity.MINOR.rank
        }

        val schedule = localStore.loadAlertScheduleConfig()
        val nowHour = AlertScheduleEvaluator.currentHourOfDay()
        val eligible = alerts.filter {
            it.severity.rank >= minRank &&
                !AlertScheduleEvaluator.shouldSuppressAlert(it.severity, nowHour, schedule)
        }
        var dispatched = 0
        val manager = NotificationManagerCompat.from(appContext)

        eligible.take(3).forEach { alert ->
            val dedupeKey = "${alert.id}_${alert.effectiveIso}"
            if (!notifiedAlertIds.add(dedupeKey)) return@forEach

            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_tab", "alerts")
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                alert.id.hashCode(),
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val priority = when (alert.severity) {
                AlertSeverity.EXTREME, AlertSeverity.SEVERE -> NotificationCompat.PRIORITY_HIGH
                AlertSeverity.MODERATE -> NotificationCompat.PRIORITY_DEFAULT
                AlertSeverity.MINOR -> NotificationCompat.PRIORITY_LOW
            }

            val bodyText = buildString {
                append(alert.headline)
                if (alert.instruction.isNotBlank()) {
                    append("\nAction: ")
                    append(alert.instruction.take(180))
                }
            }

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("${alert.severity.label.uppercase()}: ${alert.event}")
                .setSubText(locationTitle)
                .setContentText(alert.headline)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setPriority(priority)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                manager.notify(alert.id.hashCode(), notification)
                dispatched++
            } catch (e: SecurityException) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "Notification blocked by OS permission", e.message)
            }
        }

        if (dispatched > 0) {
            AppDebugLogger.info(
                DebugCategory.WEATHER,
                "Dispatched $dispatched local severe alert notification(s) for $locationTitle"
            )
        }
        return dispatched
    }

    /**
     * Evaluates user-defined custom weather triggers (Rain Soon, High UV, Freeze, Wind Gusts,
     * Great Sunset, Rainbow Chance) with strict per-day deduplication and a max cap of 2 per sync.
     */
    fun notifySmartRules(
        bundle: WeatherBundle,
        rules: SmartAlertRules,
        useFahrenheit: Boolean,
        useMph: Boolean,
        enabled: Boolean
    ): Int {
        if (!enabled || !hasNotificationPermission()) return 0
        val schedule = localStore.loadAlertScheduleConfig()
        if (AlertScheduleEvaluator.shouldSuppressSmartOrBriefing(AlertScheduleEvaluator.currentHourOfDay(), schedule)) {
            return 0
        }

        val c = bundle.consensus
        val labs = SkyLabsEngine.compute(bundle)
        val todayIso = bundle.daily.firstOrNull()?.dateIso ?: "today"
        val locTag = bundle.location.name.lowercase().take(24)

        val candidates = mutableListOf<Triple<String, String, String>>()

        // 1. Rain starting soon (15-30 min)
        if (rules.rainStartingSoon) {
            val nextWet = bundle.precipNowcast.firstOrNull {
                it.offsetMinutes in 1..30 && it.precipitationMmPerHour >= 0.15
            }
            if (nextWet != null) {
                candidates += Triple(
                    "rain_soon_${locTag}_$todayIso",
                    "Rain starting in ~${nextWet.offsetMinutes} min",
                    "${nextWet.intensityLabel} precipitation approaching ${bundle.location.name}."
                )
            }
        }

        // 2. High UV Warning
        if (rules.highUvEnabled && c.uvIndex >= rules.highUvThreshold.toDouble()) {
            candidates += Triple(
                "high_uv_${locTag}_$todayIso",
                "High UV Index (${c.uvIndex.roundToInt()})",
                "UV in ${bundle.location.name} reached ${String.format(java.util.Locale.US, "%.1f", c.uvIndex)}. Sun protection recommended."
            )
        }

        // 3. Freeze Risk (current or next 12h <= 0°C / 32°F)
        if (rules.freezeAlertEnabled) {
            val minNext12C = minOf(
                c.temperatureC,
                bundle.hourly.take(12).minOfOrNull { it.temperatureC } ?: c.temperatureC
            )
            if (minNext12C <= 0.0) {
                candidates += Triple(
                    "freeze_${locTag}_$todayIso",
                    "Freeze Risk (${WeatherFormatters.formatTempWithUnit(minNext12C, useFahrenheit)})",
                    "Temperatures in ${bundle.location.name} drop to freezing within 12 hours."
                )
            }
        }

        // 4. High Wind Gusts
        if (rules.highWindEnabled) {
            val thresholdKmh = rules.highWindMphThreshold / 0.621371
            val peakGust = maxOf(c.windSpeedKmh, c.windGustKmh)
            if (peakGust >= thresholdKmh) {
                candidates += Triple(
                    "wind_${locTag}_$todayIso",
                    "Strong Wind Gusts (${WeatherFormatters.formatWind(peakGust, useMph)})",
                    "Gusty winds detected across ${bundle.location.name} stations."
                )
            }
        }

        // 5. SkyPulse Labs: Great Sunset Tonight
        if (rules.greatSunsetEnabled && labs.sunset.scorePercent >= 75) {
            candidates += Triple(
                "sunset_${locTag}_$todayIso",
                "${labs.sunset.verdictLabel} Tonight (${labs.sunset.scorePercent}/100)",
                "${labs.sunset.goldenHourWindow}. ${labs.sunset.reason}"
            )
        }

        // 6. SkyPulse Labs: Rainbow Likely
        if (rules.rainbowAlertEnabled && labs.rainbow.probabilityPercent >= 60) {
            candidates += Triple(
                "rainbow_${locTag}_$todayIso",
                "Rainbow Opportunity (${labs.rainbow.probabilityPercent}%)",
                labs.rainbow.reason
            )
        }

        if (candidates.isEmpty()) return 0

        val manager = NotificationManagerCompat.from(appContext)
        var dispatched = 0
        candidates.take(2).forEach { (dedupeKey, title, body) ->
            if (!notifiedAlertIds.add(dedupeKey)) return@forEach

            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_tab", "forecast")
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                dedupeKey.hashCode(),
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(appContext, SMART_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setSubText(bundle.location.name)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                manager.notify(dedupeKey.hashCode(), notification)
                dispatched++
            } catch (e: SecurityException) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "Smart notification blocked by OS", e.message)
            }
        }
        return dispatched
    }

    /**
     * Dispatches a high-priority heads-up notification when a severe storm warning or severe/tornado
     * tracked cell is detected inside an active radar loop, applying the user's custom vibration cadence.
     */
    fun notifyRadarLoopStormWarning(
        locationTitle: String,
        trigger: RadarLoopStormTrigger,
        enabled: Boolean,
        forcePreview: Boolean = false
    ): Boolean {
        if (!enabled) return false
        if (!hasNotificationPermission()) {
            AppDebugLogger.warn(
                DebugCategory.RADAR,
                "Skipped radar storm warning notification (POST_NOTIFICATIONS not granted)"
            )
            return false
        }
        if (!forcePreview && !notifiedAlertIds.add(trigger.dedupeKey)) {
            return false
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "radar")
        }
        val requestCode = if (forcePreview) 90421 else trigger.dedupeKey.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, RADAR_STORM_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(trigger.title)
            .setSubText("$locationTitle • Active Radar")
            .setContentText(trigger.detailLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(trigger.detailLine))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (trigger.resolvedVibration != StormVibrationPattern.OFF &&
            trigger.resolvedVibration.timingsMs.isNotEmpty()
        ) {
            builder.setVibrate(trigger.resolvedVibration.timingsMs)
        } else {
            builder.setVibrate(longArrayOf(0L))
        }

        return try {
            NotificationManagerCompat.from(appContext).notify(requestCode, builder.build())
            AppDebugLogger.info(
                DebugCategory.RADAR,
                "Dispatched radar storm warning notification (${trigger.resolvedTone.label} / ${trigger.resolvedVibration.label})",
                trigger.title
            )
            true
        } catch (e: SecurityException) {
            AppDebugLogger.warn(DebugCategory.RADAR, "Radar storm notification blocked by OS", e.message)
            false
        }
    }

    /**
     * Dispatches dedicated high-priority Android notifications for Tornado, Flash Flood, High Wind,
     * and Severe Weather hazards using hazard-specific channels, vibration cadences, and an "Open Radar" action.
     * Deduplicates persistently across foreground polls and background JobService runs.
     */
    fun notifyRealTimeHazardPushes(
        locationTitle: String,
        pushes: List<RealTimeHazardPush>,
        enabled: Boolean
    ): List<RealTimeHazardPush> {
        if (!enabled || pushes.isEmpty()) return emptyList()
        if (!hasNotificationPermission()) {
            AppDebugLogger.warn(
                DebugCategory.WEATHER,
                "Skipped real-time severe hazard push (POST_NOTIFICATIONS not granted)"
            )
            return emptyList()
        }

        val manager = NotificationManagerCompat.from(appContext)
        val schedule = localStore.loadAlertScheduleConfig()
        val nowHour = AlertScheduleEvaluator.currentHourOfDay()
        val delivered = mutableListOf<RealTimeHazardPush>()

        pushes.take(4).forEach { push ->
            if (!push.isTestPreview) {
                val isExtreme = push.category == SevereHazardCategory.TORNADO
                val effectiveSeverity = if (isExtreme) AlertSeverity.EXTREME else AlertSeverity.SEVERE
                if (AlertScheduleEvaluator.shouldSuppressAlert(effectiveSeverity, nowHour, schedule)) {
                    return@forEach
                }
                if (!notifiedAlertIds.add(push.dedupeKey) || localStore.wasHazardKeyDispatched(push.dedupeKey)) {
                    return@forEach
                }
            }

            val notificationId = if (push.isTestPreview) {
                88000 + push.category.ordinal
            } else {
                push.dedupeKey.hashCode()
            }

            val alertsIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_tab", "alerts")
            }
            val openAlertsPendingIntent = PendingIntent.getActivity(
                appContext,
                notificationId,
                alertsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val radarIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_tab", "radar")
            }
            val openRadarPendingIntent = PendingIntent.getActivity(
                appContext,
                notificationId + 17,
                radarIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val vibrationPattern = when (push.category) {
                SevereHazardCategory.TORNADO -> StormVibrationPattern.TORNADO_PULSE.timingsMs
                SevereHazardCategory.FLASH_FLOOD -> StormVibrationPattern.SOS_MORSE.timingsMs
                SevereHazardCategory.HIGH_WIND -> StormVibrationPattern.RADAR_HEARTBEAT.timingsMs
                SevereHazardCategory.OTHER_SEVERE -> StormVibrationPattern.GENTLE_DOUBLE.timingsMs
            }

            val bodyText = buildString {
                append(push.headline)
                if (push.safetyInstruction.isNotBlank()) {
                    append("\nSafety: ")
                    append(push.safetyInstruction.take(220))
                }
            }

            val notification = NotificationCompat.Builder(appContext, push.category.channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(push.title)
                .setSubText("$locationTitle • ${push.category.shortBadge}")
                .setContentText(push.headline)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setPriority(
                    if (push.category == SevereHazardCategory.TORNADO) {
                        NotificationCompat.PRIORITY_MAX
                    } else {
                        NotificationCompat.PRIORITY_HIGH
                    }
                )
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVibrate(vibrationPattern)
                .setAutoCancel(true)
                .setContentIntent(openAlertsPendingIntent)
                .addAction(0, "Open Radar", openRadarPendingIntent)
                .build()

            try {
                manager.notify(notificationId, notification)
                if (!push.isTestPreview) {
                    localStore.markHazardKeyDispatched(push.dedupeKey)
                }
                delivered += push
            } catch (e: SecurityException) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "Hazard push blocked by OS permission", e.message)
            }
        }

        if (delivered.isNotEmpty()) {
            AppDebugLogger.info(
                DebugCategory.WEATHER,
                "Pushed ${delivered.size} real-time severe hazard alert(s) for $locationTitle",
                delivered.joinToString(", ") { it.title }
            )
        }
        return delivered
    }

    fun notifyMorningBriefing(
        title: String,
        body: String,
        locationTitle: String,
        isTestPreview: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission()) {
            AppDebugLogger.warn(
                DebugCategory.WEATHER,
                "Skipped morning briefing notification (POST_NOTIFICATIONS not granted)"
            )
            return false
        }
        val todayKey = AlertScheduleEvaluator.dayKey(java.util.Calendar.getInstance())
        if (!isTestPreview && localStore.loadLastBriefingDayKey() == todayKey) {
            return false
        }

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "forecast")
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            MORNING_BRIEFING_NOTIF_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, MORNING_BRIEFING_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setSubText("$locationTitle • Morning Briefing")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(MORNING_BRIEFING_NOTIF_ID, notification)
            if (!isTestPreview) {
                localStore.saveLastBriefingDayKey(todayKey)
            }
            AppDebugLogger.info(
                DebugCategory.WEATHER,
                "Dispatched morning weather briefing for $locationTitle"
            )
            true
        } catch (e: SecurityException) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "Morning briefing blocked by OS permission", e.message)
            false
        }
    }

    fun resetSessionHistory() {
        notifiedAlertIds.clear()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = appContext.getSystemService(NotificationManager::class.java) ?: return
            val severeChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time NWS watches, warnings, and severe multi-station advisories"
                enableVibration(true)
            }
            val tornadoChannel = NotificationChannel(
                SevereHazardCategory.TORNADO.channelId,
                SevereHazardCategory.TORNADO.channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = SevereHazardCategory.TORNADO.channelDescription
                enableVibration(true)
                vibrationPattern = StormVibrationPattern.TORNADO_PULSE.timingsMs
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val flashFloodChannel = NotificationChannel(
                SevereHazardCategory.FLASH_FLOOD.channelId,
                SevereHazardCategory.FLASH_FLOOD.channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = SevereHazardCategory.FLASH_FLOOD.channelDescription
                enableVibration(true)
                vibrationPattern = StormVibrationPattern.SOS_MORSE.timingsMs
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val highWindChannel = NotificationChannel(
                SevereHazardCategory.HIGH_WIND.channelId,
                SevereHazardCategory.HIGH_WIND.channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = SevereHazardCategory.HIGH_WIND.channelDescription
                enableVibration(true)
                vibrationPattern = StormVibrationPattern.RADAR_HEARTBEAT.timingsMs
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val radarStormChannel = NotificationChannel(
                RADAR_STORM_CHANNEL_ID,
                RADAR_STORM_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Severe storm & tornado warnings detected in active radar loops with custom audio and vibration"
                enableVibration(true)
                vibrationPattern = StormVibrationPattern.TORNADO_PULSE.timingsMs
            }
            val smartChannel = NotificationChannel(
                SMART_CHANNEL_ID,
                SMART_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Targeted rain, UV, freeze, wind, sunset, and rainbow alerts with zero spam"
            }
            val briefingChannel = NotificationChannel(
                MORNING_BRIEFING_CHANNEL_ID,
                MORNING_BRIEFING_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Optional once-daily morning weather briefing for your active city"
            }
            nm.createNotificationChannel(severeChannel)
            nm.createNotificationChannel(tornadoChannel)
            nm.createNotificationChannel(flashFloodChannel)
            nm.createNotificationChannel(highWindChannel)
            nm.createNotificationChannel(radarStormChannel)
            nm.createNotificationChannel(smartChannel)
            nm.createNotificationChannel(briefingChannel)
        }
    }
}
