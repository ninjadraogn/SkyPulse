package com.example.data.alerts

import com.example.data.weather.AlertAcknowledgementHelper
import com.example.data.weather.LocalTuningStore
import com.example.data.weather.SevereAlert
import com.example.data.weather.WeatherBundle

/**
 * Extracted alert lifecycle helper keeping acknowledgement, history merging, and
 * morning briefing preview logic decoupled from SkyPulseViewModel.
 */
class AlertLifecycleHelper(
    private val localTuningStore: LocalTuningStore,
    private val severeAlertNotifier: SevereAlertNotifier
) {
    fun mergeAndPersistHistory(
        existing: List<AlertHistoryEntry>,
        currentAlerts: List<SevereAlert>,
        acknowledgedAlerts: Map<String, String>
    ): List<AlertHistoryEntry> {
        val merged = AlertHistoryEngine.merge(
            existing = existing,
            currentAlerts = currentAlerts,
            acknowledgedAlerts = acknowledgedAlerts
        )
        localTuningStore.saveAlertHistory(merged)
        return merged
    }

    fun acknowledgeOne(
        current: Map<String, String>,
        alert: SevereAlert
    ): Map<String, String> {
        val next = current.toMutableMap()
        next[alert.id] = AlertAcknowledgementHelper.fingerprintFor(alert)
        localTuningStore.saveAcknowledgedAlerts(next)
        return next
    }

    fun acknowledgeAll(
        current: Map<String, String>,
        alerts: List<SevereAlert>
    ): Map<String, String> {
        if (alerts.isEmpty()) return current
        val next = current.toMutableMap()
        alerts.forEach { alert ->
            next[alert.id] = AlertAcknowledgementHelper.fingerprintFor(alert)
        }
        localTuningStore.saveAcknowledgedAlerts(next)
        return next
    }

    fun unacknowledgeOne(
        current: Map<String, String>,
        alert: SevereAlert
    ): Map<String, String> {
        val next = current.toMutableMap()
        next.remove(alert.id)
        localTuningStore.saveAcknowledgedAlerts(next)
        return next
    }

    fun sendTestMorningBriefing(
        rawBundle: WeatherBundle?,
        useFahrenheit: Boolean,
        useMph: Boolean
    ): Boolean {
        val (title, body, locName) = if (rawBundle != null) {
            val msg = AlertScheduleEvaluator.buildMorningBriefingMessage(
                bundle = rawBundle,
                useFahrenheit = useFahrenheit,
                useMph = useMph
            )
            Triple(msg.first, msg.second, rawBundle.location.name)
        } else {
            val snap = localTuningStore.loadWidgetSnapshot()
            if (snap != null) {
                val msg = AlertScheduleEvaluator.buildSummaryFromSnapshot(
                    locationName = snap.locationName,
                    tempDisplay = snap.tempDisplay,
                    conditionTitle = snap.conditionTitle,
                    highLowDisplay = snap.highLowDisplay,
                    rainSummaryLine = snap.rainSummaryLine,
                    topAlertTitle = snap.topAlertTitle
                )
                Triple(msg.first, msg.second, snap.locationName)
            } else {
                Triple(
                    "SkyPulse Morning Briefing",
                    "Sync a location to preview your personalized daily weather summary.",
                    "SkyPulse"
                )
            }
        }
        return severeAlertNotifier.notifyMorningBriefing(
            title = title,
            body = body,
            locationTitle = locName,
            isTestPreview = true
        )
    }
}
