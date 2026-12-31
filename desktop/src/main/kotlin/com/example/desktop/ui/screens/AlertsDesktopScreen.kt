package com.example.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
    val t = LocalSkyPulseTokens.current
    val clipboard = LocalClipboardManager.current
    var exportedNotice by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 1280.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Severe Weather Alerts & History", style = MaterialTheme.typography.headlineMedium, color = t.textPrimary)
                    Text(
                        "Official severe weather monitoring, quiet hours, and local notification audio",
                        style = MaterialTheme.typography.bodySmall,
                        color = t.textSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkyPulsePill(
                        label = "Export Report",
                        selected = false,
                        onClick = {
                            val report = controller.exportAlertHistoryReport()
                            clipboard.setText(AnnotatedString(report))
                            exportedNotice = "Copied zero-PII plain-text alert report to clipboard."
                        },
                        leadingContent = {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = t.accentText, modifier = Modifier.size(14.dp))
                        }
                    )
                    SkyPulsePill(
                        label = "Clear History",
                        selected = false,
                        onClick = controller::clearAlertHistory
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Column: Active Alerts + Deduplicated Alert History
                Column(
                    modifier = Modifier.weight(1.3f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Active Unacknowledged Alerts Card
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SkyPulseSectionTitle(
                                title = "Active Unacknowledged Alerts (${state.activeUnacknowledgedAlerts.size})"
                            )
                            if (state.activeUnacknowledgedAlerts.isEmpty()) {
                                SkyPulseBadge(
                                    text = "ALL CLEAR",
                                    textColor = t.good,
                                    backgroundColor = t.goodSoft,
                                    borderColor = t.goodBorder
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        if (state.activeUnacknowledgedAlerts.isEmpty()) {
                            SkyPulseSubCard(
                                backgroundColor = t.goodSoft,
                                accentBorder = t.goodBorder,
                                contentPadding = PaddingValues(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = t.good, modifier = Modifier.size(18.dp))
                                    Text(
                                        "No active unacknowledged warnings for ${state.selectedLocation.displayTitle}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = t.textPrimary
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                state.activeUnacknowledgedAlerts.forEach { alert ->
                                    SkyPulseSubCard(
                                        backgroundColor = t.dangerSoft,
                                        accentBorder = t.dangerBorder,
                                        contentPadding = PaddingValues(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "[${alert.severity.label.uppercase()}] ${alert.event}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = t.danger
                                            )
                                            Button(onClick = { controller.acknowledgeAlert(alert) }) {
                                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Acknowledge")
                                            }
                                        }
                                        if (alert.headline.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(alert.headline, style = MaterialTheme.typography.bodyMedium, color = t.textPrimary)
                                        }
                                        if (alert.instruction.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(alert.instruction, style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "Source: ${alert.senderName.ifBlank { "Official Bulletin" }} • Area: ${alert.areaDesc}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = t.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Deduplicated Local Alert History
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SkyPulseSectionTitle(title = "Local Alert History (${state.alertHistory.size}/50)")
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AlertHistoryFilter.entries.forEach { f ->
                                        SkyPulsePill(
                                            label = f.label,
                                            selected = state.alertHistoryFilter == f,
                                            onClick = { controller.setAlertHistoryFilter(f) }
                                        )
                                    }
                                }
                            }

                            exportedNotice?.let {
                                Text(it, style = MaterialTheme.typography.labelMedium, color = t.good)
                            }

                            val filtered = AlertHistoryEngine.filter(state.alertHistory, state.alertHistoryFilter)
                            if (filtered.isEmpty()) {
                                Text("No alert history entries match this filter.", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    filtered.forEach { entry ->
                                        val accentStrip = when {
                                            entry.isActive && entry.severity.rank >= AlertSeverity.SEVERE.rank -> t.danger
                                            entry.isActive -> t.warn
                                            else -> t.textMuted.copy(alpha = 0.55f)
                                        }
                                        val sevColor = if (entry.severity.rank >= AlertSeverity.SEVERE.rank) t.danger else t.warn
                                        val sevBg = if (entry.severity.rank >= AlertSeverity.SEVERE.rank) t.dangerSoft else t.warnSoft

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(t.subRadius))
                                                .background(t.cardSubtleBg)
                                                .border(1.dp, t.cardBorder, RoundedCornerShape(t.subRadius))
                                                .height(IntrinsicSize.Min)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .fillMaxHeight()
                                                    .background(accentStrip)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f).padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(entry.event, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                                        SkyPulseBadge(
                                                            text = entry.severity.label,
                                                            textColor = sevColor,
                                                            backgroundColor = sevBg
                                                        )
                                                    }
                                                    Text(
                                                        when {
                                                            entry.isActive && entry.isAcknowledged -> "Active (Ack'd)"
                                                            entry.isActive -> "Active"
                                                            else -> "Expired"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (entry.isActive) t.danger else t.textMuted
                                                    )
                                                }
                                                if (entry.headline.isNotBlank()) {
                                                    Text(entry.headline, style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                                                }
                                                if (entry.areaDesc.isNotBlank()) {
                                                    Text("Area: ${entry.areaDesc}", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                                                }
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
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SkyPulseSectionTitle(title = "Morning Briefing & Quiet Hours")

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Daily Morning Briefing", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                    Text("Target: ${sched.formattedBriefingTime()} (3h grace window)", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                }
                                Switch(
                                    checked = sched.dailyBriefingEnabled,
                                    onCheckedChange = { controller.updateAlertSchedule(sched.copy(dailyBriefingEnabled = it)) }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Briefing Hour:", style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                                listOf(6, 7, 8, 9).forEach { hr ->
                                    SkyPulsePill(
                                        label = "$hr AM",
                                        selected = sched.briefingHour == hr,
                                        onClick = { controller.updateAlertSchedule(sched.copy(briefingHour = hr)) }
                                    )
                                }
                            }

                            HorizontalDivider(color = t.divider)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Quiet Hours", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                    Text("Window: ${sched.formattedQuietWindow()}", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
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
                                    Text("Bypass Quiet Hours for EXTREME", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                    Text("Always notify for Tornado / Flash Flood Emergencies", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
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
                    SkyPulseCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SkyPulseSectionTitle(title = "Storm Alert Audio & TTS")
                                Switch(
                                    checked = audio.enabled,
                                    onCheckedChange = { controller.updateStormAudioConfig(audio.copy(enabled = it)) }
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                StormAudioToneProfile.entries.forEach { profile ->
                                    val selected = audio.toneProfile == profile
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(t.subRadius))
                                            .background(if (selected) t.accentSoft else t.cardSubtleBg)
                                            .border(1.dp, if (selected) t.accentBorder else t.cardBorder, RoundedCornerShape(t.subRadius))
                                            .clickable { controller.updateStormAudioConfig(audio.copy(toneProfile = profile)) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RadioButton(
                                            selected = selected,
                                            onClick = { controller.updateStormAudioConfig(audio.copy(toneProfile = profile)) },
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(profile.label, style = MaterialTheme.typography.titleSmall, color = if (selected) t.accentText else t.textPrimary)
                                            Text(profile.description, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Speak severe alerts aloud (${DesktopPlatform.speechBackendLabel})", style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                                Switch(
                                    checked = audio.speakAlertsAloud,
                                    onCheckedChange = { controller.updateStormAudioConfig(audio.copy(speakAlertsAloud = it)) }
                                )
                            }
                            Button(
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
    }
}
