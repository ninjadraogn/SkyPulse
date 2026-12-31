package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.weather.LocalTuningStore

/**
 * Unified updater & pin helper for SkyPulse's 5 Android Home Screen Widgets:
 * 1. SkyPulseWeatherWidget (4x2 Current Weather & Rain Summary)
 * 2. SkyPulseCompactWidget (2x1 Compact Pill)
 * 3. SkyPulseHourlyWidget (4x2 Next-5-Hours Forecast)
 * 4. SkyPulseAlertsWidget (4x2 Live Severe Alerts & Radar Shortcut)
 * 5. SkyPulseDetailedWidget (4x3 Live Telemetry & 4-Day Outlook)
 */
object SkyPulseWidgetUpdater {
    fun updateAllWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        SkyPulseWeatherWidget.updateAllInstances(appContext, manager)
        SkyPulseCompactWidget.updateAllInstances(appContext, manager)
        SkyPulseHourlyWidget.updateAllInstances(appContext, manager)
        SkyPulseAlertsWidget.updateAllInstances(appContext, manager)
        SkyPulseDetailedWidget.updateAllInstances(appContext, manager)
    }

    fun requestPinWidget(context: Context, providerClass: Class<out AppWidgetProvider>): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(appContext, providerClass)
        return try {
            manager.requestPinAppWidget(provider, null, null)
        } catch (_: Exception) {
            false
        }
    }

    internal fun buildTabPendingIntent(
        context: Context,
        requestCode: Int,
        openTab: String? = null
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!openTab.isNullOrBlank()) {
                putExtra("open_tab", openTab)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/**
 * 2x1 Compact Weather Pill Widget.
 */
class SkyPulseCompactWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateAllInstances(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SkyPulseCompactWidget::class.java)) ?: return
            for (id in ids) updateWidget(context, manager, id)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val snapshot = LocalTuningStore(context).loadWidgetSnapshot()
            val views = RemoteViews(context.packageName, R.layout.widget_skypulse_compact)

            if (snapshot != null) {
                views.setTextViewText(R.id.compact_temp_text, snapshot.tempDisplay)
                views.setTextViewText(R.id.compact_city_name, snapshot.locationName)
                val statusLine = if (snapshot.activeAlertCount > 0 && snapshot.topAlertBadge.isNotBlank()) {
                    "${snapshot.topAlertBadge} • ${snapshot.conditionTitle}"
                } else {
                    snapshot.conditionTitle
                }
                views.setTextViewText(R.id.compact_condition_text, statusLine)
                val hlLine = if (snapshot.consensusBadgeLabel.isNotBlank() && snapshot.communityStationCount > 0) {
                    "${snapshot.highLowDisplay} • ${snapshot.consensusPercent}%"
                } else {
                    snapshot.highLowDisplay
                }
                views.setTextViewText(R.id.compact_hl_text, hlLine)
            } else {
                views.setTextViewText(R.id.compact_temp_text, "--°")
                views.setTextViewText(R.id.compact_city_name, context.getString(R.string.app_name))
                views.setTextViewText(R.id.compact_condition_text, context.getString(R.string.widget_default_condition))
                views.setTextViewText(R.id.compact_hl_text, context.getString(R.string.widget_tap_to_sync))
            }

            views.setOnClickPendingIntent(
                R.id.compact_widget_root,
                SkyPulseWidgetUpdater.buildTabPendingIntent(context, 10000 + widgetId)
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}

/**
 * 4x2 Next-5-Hours Temperature & Rain Probability Forecast Widget.
 */
class SkyPulseHourlyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        private val timeIds = intArrayOf(
            R.id.hourly_time_0, R.id.hourly_time_1, R.id.hourly_time_2, R.id.hourly_time_3, R.id.hourly_time_4
        )
        private val tempIds = intArrayOf(
            R.id.hourly_temp_0, R.id.hourly_temp_1, R.id.hourly_temp_2, R.id.hourly_temp_3, R.id.hourly_temp_4
        )
        private val rainIds = intArrayOf(
            R.id.hourly_rain_0, R.id.hourly_rain_1, R.id.hourly_rain_2, R.id.hourly_rain_3, R.id.hourly_rain_4
        )

        fun updateAllInstances(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SkyPulseHourlyWidget::class.java)) ?: return
            for (id in ids) updateWidget(context, manager, id)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val snapshot = LocalTuningStore(context).loadWidgetSnapshot()
            val views = RemoteViews(context.packageName, R.layout.widget_skypulse_hourly)

            if (snapshot != null) {
                views.setTextViewText(R.id.hourly_city_name, snapshot.locationName)
                views.setTextViewText(
                    R.id.hourly_current_summary,
                    "${snapshot.tempDisplay} • ${snapshot.conditionTitle}"
                )
                for (i in 0 until 5) {
                    val slot = snapshot.hourlySlots.getOrNull(i)
                    views.setTextViewText(timeIds[i], slot?.timeLabel ?: "--")
                    views.setTextViewText(tempIds[i], slot?.tempDisplay ?: "--°")
                    views.setTextViewText(rainIds[i], slot?.precipBadge ?: "--")
                }
            } else {
                views.setTextViewText(R.id.hourly_city_name, context.getString(R.string.app_name))
                views.setTextViewText(R.id.hourly_current_summary, context.getString(R.string.widget_tap_to_sync))
                for (i in 0 until 5) {
                    views.setTextViewText(timeIds[i], "--")
                    views.setTextViewText(tempIds[i], "--°")
                    views.setTextViewText(rainIds[i], "0%")
                }
            }

            views.setOnClickPendingIntent(
                R.id.hourly_widget_root,
                SkyPulseWidgetUpdater.buildTabPendingIntent(context, 20000 + widgetId, openTab = "forecast")
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}

/**
 * 4x2 Real-Time Severe Alerts & Storm Watch Widget (Tornado, Flash Flood, High Wind status + Radar shortcut).
 */
class SkyPulseAlertsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateAllInstances(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SkyPulseAlertsWidget::class.java)) ?: return
            for (id in ids) updateWidget(context, manager, id)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val snapshot = LocalTuningStore(context).loadWidgetSnapshot()
            val views = RemoteViews(context.packageName, R.layout.widget_skypulse_alerts)

            if (snapshot != null && snapshot.activeAlertCount > 0 && snapshot.topAlertTitle.isNotBlank()) {
                views.setInt(R.id.alerts_widget_root, "setBackgroundResource", R.drawable.widget_skypulse_alert_bg)
                views.setInt(R.id.alerts_widget_badge, "setBackgroundResource", R.drawable.widget_skypulse_alert_badge_bg)
                val badgeLabel = snapshot.topAlertBadge.ifBlank { "ALERT" }
                val countSuffix = if (snapshot.activeAlertCount > 1) " (+${snapshot.activeAlertCount - 1})" else ""
                views.setTextViewText(R.id.alerts_widget_badge, "$badgeLabel$countSuffix")
                views.setTextViewText(R.id.alerts_widget_city, snapshot.locationName)
                views.setTextViewText(R.id.alerts_widget_updated, snapshot.updatedLabel)
                views.setTextViewText(R.id.alerts_widget_title, snapshot.topAlertTitle)
                views.setTextViewText(
                    R.id.alerts_widget_detail,
                    snapshot.topAlertDetail.ifBlank { snapshot.rainSummaryLine }
                )
            } else {
                views.setInt(R.id.alerts_widget_root, "setBackgroundResource", R.drawable.widget_skypulse_bg)
                views.setInt(R.id.alerts_widget_badge, "setBackgroundResource", R.drawable.widget_skypulse_clear_badge_bg)
                views.setTextViewText(R.id.alerts_widget_badge, "ALL CLEAR")
                views.setTextViewText(
                    R.id.alerts_widget_city,
                    snapshot?.locationName ?: context.getString(R.string.app_name)
                )
                views.setTextViewText(
                    R.id.alerts_widget_updated,
                    snapshot?.updatedLabel ?: context.getString(R.string.widget_tap_to_sync)
                )
                views.setTextViewText(
                    R.id.alerts_widget_title,
                    context.getString(R.string.widget_alerts_clear_title)
                )
                val windAndRain = if (snapshot != null && snapshot.windDisplay.isNotBlank()) {
                    "Wind ${snapshot.windDisplay} • ${snapshot.rainSummaryLine}"
                } else {
                    context.getString(R.string.widget_alerts_clear_detail)
                }
                views.setTextViewText(R.id.alerts_widget_detail, windAndRain)
            }

            val alertsIntent = SkyPulseWidgetUpdater.buildTabPendingIntent(context, 30000 + widgetId, openTab = "alerts")
            val radarIntent = SkyPulseWidgetUpdater.buildTabPendingIntent(context, 35000 + widgetId, openTab = "radar")
            views.setOnClickPendingIntent(R.id.alerts_widget_root, alertsIntent)
            views.setOnClickPendingIntent(R.id.alerts_widget_open_alerts, alertsIntent)
            views.setOnClickPendingIntent(R.id.alerts_widget_open_radar, radarIntent)
            manager.updateAppWidget(widgetId, views)
        }
    }
}

/**
 * 4x3 Detailed Telemetry (Wind, Humidity, UV, AQI) & 4-Day Forecast Outlook Widget.
 */
class SkyPulseDetailedWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        private val dayIds = intArrayOf(
            R.id.detailed_day_0, R.id.detailed_day_1, R.id.detailed_day_2, R.id.detailed_day_3
        )
        private val hiLoIds = intArrayOf(
            R.id.detailed_hi_lo_0, R.id.detailed_hi_lo_1, R.id.detailed_hi_lo_2, R.id.detailed_hi_lo_3
        )
        private val rainIds = intArrayOf(
            R.id.detailed_rain_0, R.id.detailed_rain_1, R.id.detailed_rain_2, R.id.detailed_rain_3
        )

        fun updateAllInstances(context: Context, manager: AppWidgetManager) {
            val ids = manager.getAppWidgetIds(ComponentName(context, SkyPulseDetailedWidget::class.java)) ?: return
            for (id in ids) updateWidget(context, manager, id)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val snapshot = LocalTuningStore(context).loadWidgetSnapshot()
            val views = RemoteViews(context.packageName, R.layout.widget_skypulse_detailed)

            if (snapshot != null) {
                views.setTextViewText(R.id.detailed_city_name, snapshot.locationName)
                val condLine = buildList {
                    add(snapshot.conditionTitle)
                    if (snapshot.consensusBadgeLabel.isNotBlank()) add(snapshot.consensusBadgeLabel)
                    else if (snapshot.feelsLikeDisplay.isNotBlank()) add(snapshot.feelsLikeDisplay)
                }.joinToString(" • ")
                views.setTextViewText(R.id.detailed_condition_line, condLine)
                views.setTextViewText(R.id.detailed_temp_text, snapshot.tempDisplay)
                views.setTextViewText(R.id.detailed_wind_value, snapshot.windDisplay.ifBlank { "--" })
                views.setTextViewText(R.id.detailed_humidity_value, snapshot.humidityDisplay.ifBlank { "--%" })
                views.setTextViewText(R.id.detailed_uv_value, snapshot.uvDisplay.ifBlank { "--" })
                views.setTextViewText(R.id.detailed_aqi_value, snapshot.aqiDisplay.ifBlank { "--" })

                for (i in 0 until 4) {
                    val day = snapshot.dailySlots.getOrNull(i)
                    views.setTextViewText(dayIds[i], day?.dayLabel ?: "--")
                    views.setTextViewText(
                        hiLoIds[i],
                        if (day != null) "${day.highDisplay}/${day.lowDisplay}" else "-- / --"
                    )
                    views.setTextViewText(rainIds[i], day?.precipBadge ?: "0%")
                }
            } else {
                views.setTextViewText(R.id.detailed_city_name, context.getString(R.string.app_name))
                views.setTextViewText(R.id.detailed_condition_line, context.getString(R.string.widget_default_condition))
                views.setTextViewText(R.id.detailed_temp_text, "--°")
                views.setTextViewText(R.id.detailed_wind_value, "--")
                views.setTextViewText(R.id.detailed_humidity_value, "--%")
                views.setTextViewText(R.id.detailed_uv_value, "--")
                views.setTextViewText(R.id.detailed_aqi_value, "--")
            }

            views.setOnClickPendingIntent(
                R.id.detailed_widget_root,
                SkyPulseWidgetUpdater.buildTabPendingIntent(context, 40000 + widgetId, openTab = "forecast")
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}
