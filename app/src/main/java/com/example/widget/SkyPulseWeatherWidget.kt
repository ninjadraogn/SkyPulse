package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.weather.LocalTuningStore

/**
 * Ad-free, zero-dependency Android Home Screen Weather Widget for SkyPulse.
 * Displays the active city's multi-station temperature, condition, high/low,
 * and immediate precipitation summary from strictly non-PII local telemetry storage.
 */
class SkyPulseWeatherWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            SkyPulseWidgetUpdater.updateAllWidgets(context)
        }

        internal fun updateAllInstances(context: Context, manager: AppWidgetManager) {
            val component = ComponentName(context, SkyPulseWeatherWidget::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids == null || ids.isEmpty()) return
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val snapshot = LocalTuningStore(context).loadWidgetSnapshot()
            val views = RemoteViews(context.packageName, R.layout.widget_skypulse_weather)

            if (snapshot != null) {
                views.setTextViewText(R.id.widget_city_name, snapshot.locationName)
                views.setTextViewText(R.id.widget_updated_label, snapshot.updatedLabel)
                views.setTextViewText(R.id.widget_temp_text, snapshot.tempDisplay)
                views.setTextViewText(R.id.widget_condition_text, snapshot.conditionTitle)
                val highLowWithConsensus = if (snapshot.communityStationCount > 0 && snapshot.consensusBadgeLabel.isNotBlank()) {
                    listOf(snapshot.highLowDisplay, snapshot.consensusBadgeLabel)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                } else {
                    snapshot.highLowDisplay
                }
                views.setTextViewText(R.id.widget_high_low_text, highLowWithConsensus)
                views.setTextViewText(R.id.widget_rain_summary, snapshot.rainSummaryLine)
            } else {
                views.setTextViewText(R.id.widget_city_name, context.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_updated_label, context.getString(R.string.widget_tap_to_sync))
                views.setTextViewText(R.id.widget_temp_text, "--°")
                views.setTextViewText(R.id.widget_condition_text, context.getString(R.string.widget_default_condition))
                views.setTextViewText(R.id.widget_high_low_text, "")
                views.setTextViewText(R.id.widget_rain_summary, context.getString(R.string.widget_default_rain_summary))
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
