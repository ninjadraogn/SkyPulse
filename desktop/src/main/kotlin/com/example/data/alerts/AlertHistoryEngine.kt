package com.example.data.alerts

import com.example.data.weather.AlertAcknowledgementHelper
import com.example.data.weather.AlertSeverity
import com.example.data.weather.SevereAlert
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AlertHistoryFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    EXPIRED("Expired"),
    ACKNOWLEDGED("Ack'd")
}

data class AlertHistoryEntry(
    val id: String,
    val event: String,
    val severity: AlertSeverity,
    val headline: String,
    val areaDesc: String,
    val senderName: String,
    val effectiveIso: String,
    val expiresIso: String,
    val firstSeenMillis: Long,
    val lastSeenMillis: Long,
    val isActive: Boolean,
    val isAcknowledged: Boolean
)

/**
 * Pure, unit-testable engine for deduplicated local severe alert history tracking, filtering,
 * and sanitized plain-text report generation (zero PII).
 */
object AlertHistoryEngine {

    const val MAX_ENTRIES = 50

    fun merge(
        existing: List<AlertHistoryEntry>,
        currentAlerts: List<SevereAlert>,
        acknowledgedAlerts: Map<String, String>,
        nowMillis: Long = System.currentTimeMillis(),
        maxEntries: Int = MAX_ENTRIES
    ): List<AlertHistoryEntry> {
        val byId = LinkedHashMap<String, AlertHistoryEntry>()
        existing.forEach { entry ->
            byId[entry.id] = entry.copy(isActive = false)
        }

        currentAlerts.forEach { alert ->
            val prev = byId[alert.id]
            val acked = AlertAcknowledgementHelper.isAcknowledged(alert, acknowledgedAlerts)
            byId[alert.id] = AlertHistoryEntry(
                id = alert.id,
                event = alert.event,
                severity = alert.severity,
                headline = alert.headline.ifBlank { alert.event }.take(240),
                areaDesc = alert.areaDesc.take(200),
                senderName = alert.senderName.take(80),
                effectiveIso = alert.effectiveIso,
                expiresIso = alert.expiresIso,
                firstSeenMillis = prev?.firstSeenMillis ?: nowMillis,
                lastSeenMillis = nowMillis,
                isActive = true,
                isAcknowledged = acked
            )
        }

        return byId.values
            .sortedWith(
                compareByDescending<AlertHistoryEntry> { it.isActive }
                    .thenByDescending { it.lastSeenMillis }
            )
            .take(maxEntries.coerceAtLeast(1))
    }

    fun filter(
        entries: List<AlertHistoryEntry>,
        filter: AlertHistoryFilter
    ): List<AlertHistoryEntry> = when (filter) {
        AlertHistoryFilter.ALL -> entries
        AlertHistoryFilter.ACTIVE -> entries.filter { it.isActive }
        AlertHistoryFilter.EXPIRED -> entries.filter { !it.isActive }
        AlertHistoryFilter.ACKNOWLEDGED -> entries.filter { it.isAcknowledged }
    }

    fun formatShareableReport(
        entries: List<AlertHistoryEntry>,
        locationLabel: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val safeLocation = locationLabel.ifBlank { "Selected Area" }.take(60)
        return buildString {
            appendLine("SkyPulse Severe Alert History Report")
            appendLine("Area: $safeLocation")
            appendLine("Generated: ${df.format(Date(nowMillis))}")
            appendLine("Total Entries: ${entries.size} (${entries.count { it.isActive }} active)")
            appendLine("---")
            if (entries.isEmpty()) {
                appendLine("No recorded severe weather alerts.")
            } else {
                entries.forEachIndexed { idx, entry ->
                    val status = when {
                        entry.isActive && entry.isAcknowledged -> "ACTIVE (ACKNOWLEDGED)"
                        entry.isActive -> "ACTIVE"
                        else -> "EXPIRED"
                    }
                    appendLine("${idx + 1}. [${entry.severity.name}] ${entry.event} — $status")
                    if (entry.headline.isNotBlank() && entry.headline != entry.event) {
                        appendLine("   ${entry.headline}")
                    }
                    if (entry.areaDesc.isNotBlank()) {
                        appendLine("   Affected: ${entry.areaDesc}")
                    }
                    if (entry.senderName.isNotBlank()) {
                        appendLine("   Source: ${entry.senderName}")
                    }
                    appendLine("   Last Seen: ${df.format(Date(entry.lastSeenMillis))}")
                }
            }
        }.trimEnd()
    }
}
