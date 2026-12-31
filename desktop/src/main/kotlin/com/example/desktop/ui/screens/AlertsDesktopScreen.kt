package com.example.desktop.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.alerts.*
import com.example.data.weather.AlertSeverity
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.state.SkyPulseDesktopController
import com.example.desktop.state.SkyPulseDesktopUiState
import com.example.desktop.ui.theme.*

@Composable
fun AlertsDesktopScreen(
    state: SkyPulseDesktopUiState,
    controller: SkyPulseDesktopController
) {
    val clipboard = LocalClipboardManager.current
    var exportedNotice by remember { mutableStateOf<String?>(null) }

    Row(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Left Column: Active Alerts + Deduplicated Alert History
        Column(
            modifier = Modifier.weight(1.35f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Severe Weather Alerts & History", style = MaterialTheme.typography.headlineMedium)

            // Active Unacknowledged Alerts
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Active Unacknowledged Alerts (${state.activeUnacknowledgedAlerts.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (state.activeUnacknowledgedAlerts.isEmpty()) {
                        Text(
                            "No active unacknowledged warnings for ${state.selectedLocation.displayTitle}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.activeUnacknowledgedAlerts.forEach { alert ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = AlertCrimsonContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "[${alert.severity.label.uppercase()}] ${alert.event}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = OnAlertCrimsonContainer
                                        )
                                        FilledTonalButton(onClick = { controller.acknowledgeAlert(alert) }) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Acknowledge")
                                        }
                                    }
                                    if (alert.headline.isNotBlank()) {
                                        Text(alert.headline, style = MaterialTheme.typography.bodyMedium, color = OnAlertCrimsonContainer)
                                    }
                                    if (alert.instruction.isNotBlank()) {
                                        Text(alert.instruction, style = MaterialTheme.typography.bodySmall, color = OnAlertCrimsonContainer.copy(alpha = 0.85f))
                                    }
                                    Text(
                                        "Source: ${alert.senderName.ifBlank { "Official Bulletin" }} • Area: ${alert.areaDesc}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnAlertCrimsonContainer.copy(alpha = 0.75f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Deduplicated Local Alert History (max 50)
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Local Alert History (${state.alertHistory.size}/50)", style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                val report = controller.exportAlertHistoryReport()
                                clipboard.setText(AnnotatedString(report))
                                exportedNotice = "Copied zero-PII plain-text alert report to clipboard."
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export Report")
                            }
                            OutlinedButton(onClick = controller::clearAlertHistory) {
                                Text("Clear")
                            }
                        }
                    }

                    exportedNotice?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = TelemetryMint)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlertHistoryFilter.entries.forEach { f ->
                            FilterChip(
                                selected = state.alertHistoryFilter == f,
                                onClick = { controller.setAlertHistoryFilter(f) },
                                label = { Text(f.label) }
                            )
                        }
                    }

                    val filtered = AlertHistoryEngine.filter(state.alertHistory, state.alertHistoryFilter)
                    if (filtered.isEmpty()) {
                        Text("No alert history entries match this filter.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        filtered.forEach { entry ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${entry.event} (${entry.severity.label})", style = MaterialTheme.typography.titleSmall, color = PixelWarmPeach)
                                        Text(
                                            when {
                                                entry.isActive && entry.isAcknowledged -> "Active (Ack'd)"
                                                entry.isActive -> "Active"
                                                else -> "Expired"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (entry.isActive) AlertCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (entry.headline.isNotBlank()) {
                                        Text(entry.headline, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (entry.areaDesc.isNotBlank()) {
                                        Text("Area: ${entry.areaDesc}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right Column: Morning Briefing, Quiet Hours & Storm Audio Cues
        Column(
            modifier = Modifier.weight(0.95f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val sched = state.alertScheduleConfig
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Morning Briefing & Quiet Hours", style = MaterialTheme.typography.titleLarge)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily Morning Briefing", style = MaterialTheme.typography.titleSmall)
                            Text("Target time: ${sched.formattedBriefingTime()} (3h grace window)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = sched.dailyBriefingEnabled,
                            onCheckedChange = { controller.updateAlertSchedule(sched.copy(dailyBriefingEnabled = it)) }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Briefing Hour:", style = MaterialTheme.typography.bodySmall)
                        listOf(6, 7, 8, 9).forEach { hr ->
                            FilterChip(
                                selected = sched.briefingHour == hr,
                                onClick = { controller.updateAlertSchedule(sched.copy(briefingHour = hr)) },
                                label = { Text("$hr AM") }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Quiet Hours", style = MaterialTheme.typography.titleSmall)
                            Text("Window: ${sched.formattedQuietWindow()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = sched.quietHoursEnabled,
                            onCheckedChange = { controller.updateAlertSchedule(sched.copy(quietHoursEnabled = it)) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bypass Quiet Hours for EXTREME", style = MaterialTheme.typography.titleSmall)
                            Text("Always notify for Tornado / Flash Flood Emergencies", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = sched.bypassQuietForExtreme,
                            onCheckedChange = { controller.updateAlertSchedule(sched.copy(bypassQuietForExtreme = it)) }
                        )
                    }
                }
            }

            // Storm Audio Cues
            val audio = state.stormAudioConfig
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Storm Alert Audio & TTS", style = MaterialTheme.typography.titleLarge)
                        Switch(
                            checked = audio.enabled,
                            onCheckedChange = { controller.updateStormAudioConfig(audio.copy(enabled = it)) }
                        )
                    }
                    StormAudioToneProfile.entries.forEach { profile ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = audio.toneProfile == profile,
                                onClick = { controller.updateStormAudioConfig(audio.copy(toneProfile = profile)) }
                            )
                            Column {
                                Text(profile.label, style = MaterialTheme.typography.titleSmall)
                                Text(profile.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Speak severe alerts aloud (${DesktopPlatform.speechBackendLabel})", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = audio.speakAlertsAloud,
                            onCheckedChange = { controller.updateStormAudioConfig(audio.copy(speakAlertsAloud = it)) }
                        )
                    }
                    FilledTonalButton(
                        onClick = controller::testStormAudioAndToast,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Test ${DesktopPlatform.notificationBackendLabel} & Audio Tone")
                    }
                }
            }
        }
    }
}
