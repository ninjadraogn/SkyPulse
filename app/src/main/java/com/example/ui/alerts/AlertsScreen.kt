package com.example.ui.alerts

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.alerts.BackgroundHealthLevel
import com.example.data.alerts.BackgroundUsageConfig
import com.example.data.alerts.OsBackgroundHealthSnapshot
import com.example.data.alerts.RealTimeSevereMonitorConfig
import com.example.data.alerts.SevereAlertClassifier
import com.example.data.alerts.SevereHazardCategory
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.AlertAcknowledgementHelper
import com.example.data.weather.AlertSeverity
import com.example.data.weather.SevereAlert
import com.example.data.weather.SmartAlertRules
import com.example.data.weather.WeatherFormatters
import com.example.ui.LiveSearchAlertReport
import com.example.ui.VoiceStatusUi
import com.example.ui.WeatherUiState
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertsScreen(
    weatherState: WeatherUiState,
    preferences: UserPreferencesDoc,
    localNotificationsEnabled: Boolean,
    realTimeMonitorConfig: RealTimeSevereMonitorConfig = RealTimeSevereMonitorConfig(),
    backgroundUsageConfig: BackgroundUsageConfig = BackgroundUsageConfig(),
    backgroundHealthSnapshot: OsBackgroundHealthSnapshot? = null,
    lastRealtimeScanMillis: Long = 0L,
    isScanningRealtimeHazards: Boolean = false,
    smartAlertRules: SmartAlertRules,
    acknowledgedAlerts: Map<String, String> = emptyMap(),
    alertHistory: List<com.example.data.alerts.AlertHistoryEntry> = emptyList(),
    onClearAlertHistory: () -> Unit = {},
    stormPrepCheckedIds: Set<String> = emptySet(),
    onToggleStormPrepItem: (String) -> Unit = {},
    onResetStormPrepChecklist: () -> Unit = {},
    voiceStatus: VoiceStatusUi,
    liveSearchReport: LiveSearchAlertReport,
    showLiveStormSearch: Boolean = false,
    onToggleLocalNotifications: (Boolean) -> Unit,
    onUpdateRealTimeMonitorConfig: (RealTimeSevereMonitorConfig) -> Unit = {},
    onScanRealTimeHazardsNow: () -> Unit = {},
    onSendTestHazardPush: (SevereHazardCategory) -> Unit = {},
    onOpenWidgetGallery: () -> Unit = {},
    onOpenBackgroundUsageSettings: () -> Unit = {},
    onUpdateSmartAlertRules: (SmartAlertRules) -> Unit,
    onAcknowledgeAlert: (SevereAlert) -> Unit = {},
    onAcknowledgeAllAlerts: (List<SevereAlert>) -> Unit = {},
    onUnacknowledgeAlert: (SevereAlert) -> Unit = {},
    onUpdateAlertLevel: (String) -> Unit,
    onReadTextAloud: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onRunLiveStormSearch: () -> Unit
) {
    val context = LocalContext.current
    val bundle = (weatherState as? WeatherUiState.Success)?.bundle
    val allAlerts = bundle?.alerts.orEmpty()

    val minRank = when (preferences.alertLevel) {
        "EXTREME" -> AlertSeverity.EXTREME.rank
        "SEVERE" -> AlertSeverity.SEVERE.rank
        "MODERATE" -> AlertSeverity.MODERATE.rank
        else -> AlertSeverity.MINOR.rank
    }
    val filteredAlerts = allAlerts.filter { it.severity.rank >= minRank }
    val activeAlerts = remember(filteredAlerts, acknowledgedAlerts) {
        filteredAlerts.filterNot { AlertAcknowledgementHelper.isAcknowledged(it, acknowledgedAlerts) }
    }
    val ackedAlerts = remember(filteredAlerts, acknowledgedAlerts) {
        filteredAlerts.filter { AlertAcknowledgementHelper.isAcknowledged(it, acknowledgedAlerts) }
    }
    var showAcknowledgedSection by remember { mutableStateOf(false) }
    var showAlertHistorySheet by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPad = if (maxWidth >= 720.dp) 24.dp else 16.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp),
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // Severity Filter Bar
        item(key = "alert_filter_row") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.section_severe_alerts),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ALL" to "All", "MODERATE" to "Moderate+", "SEVERE" to "Severe+", "EXTREME" to "Extreme").forEach { (key, label) ->
                        FilterChip(
                            selected = preferences.alertLevel == key,
                            onClick = { onUpdateAlertLevel(key) },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PixelCardBlack.copy(alpha = 0.85f),
                                labelColor = Color.White.copy(alpha = 0.78f),
                                selectedContainerColor = PixelWarmTaupeFill,
                                selectedLabelColor = PixelWarmPeach
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = preferences.alertLevel == key,
                                borderColor = Color.White.copy(alpha = 0.16f),
                                selectedBorderColor = PixelWarmPeach.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.testTag("alert_filter_$key")
                        )
                    }
                }
            }
        }

        // Local Severe Weather Notifications Control Card
        item(key = "local_notifications_card") {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = PixelCardBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (localNotificationsEnabled) PixelWarmPeach.copy(alpha = 0.18f) else PixelCardElevated
                        ) {
                            Icon(
                                imageVector = if (localNotificationsEnabled) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                                contentDescription = null,
                                tint = if (localNotificationsEnabled) PixelWarmPeach else Color.White.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Local Severe Alert Notifications",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (localNotificationsEnabled) {
                                    "Armed for ${preferences.alertLevel.lowercase().replaceFirstChar { it.uppercase() }} advisories on sync"
                                } else {
                                    "Paused — enable to receive Android status alerts"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = localNotificationsEnabled,
                        onCheckedChange = onToggleLocalNotifications,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1A120A),
                            checkedTrackColor = PixelWarmPeach
                        ),
                        modifier = Modifier.testTag("alerts_local_notifications_switch")
                    )
                }
            }
        }

        // Real-Time Severe Hazard Push Monitor (Tornado, Flash Flood, High Wind)
        item(key = "realtime_hazard_monitor_card") {
            RealTimeSevereHazardMonitorCard(
                config = realTimeMonitorConfig,
                backgroundUsageConfig = backgroundUsageConfig,
                backgroundHealthSnapshot = backgroundHealthSnapshot,
                notificationsEnabled = localNotificationsEnabled,
                lastScanMillis = lastRealtimeScanMillis,
                isScanning = isScanningRealtimeHazards,
                useMph = preferences.useMph,
                onUpdateConfig = onUpdateRealTimeMonitorConfig,
                onScanNow = onScanRealTimeHazardsNow,
                onSendTestPush = onSendTestHazardPush,
                onOpenWidgetGallery = onOpenWidgetGallery,
                onOpenBackgroundUsage = onOpenBackgroundUsageSettings
            )
        }

        // Custom Smart Alert Rules (Zero-Spam Targeted Triggers)
        item(key = "smart_alert_rules_card") {
            SmartAlertRulesCard(
                rules = smartAlertRules,
                useFahrenheit = preferences.useFahrenheit,
                useMph = preferences.useMph,
                notificationsEnabled = localNotificationsEnabled,
                onUpdateRules = onUpdateSmartAlertRules
            )
        }

        // Google Search Grounded Live Storm Watch Card (opt-in Gemini feature)
        if (showLiveStormSearch) {
            item(key = "google_search_storm_watch") {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = PixelCardBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = PixelWarmPeach.copy(alpha = 0.18f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier
                                    .padding(9.dp)
                                    .size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Search Storm Watch",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Real-time Google Search grounded weather & emergency reports",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }

                    if (liveSearchReport.isLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = PixelWarmPeach
                            )
                            Text(
                                text = "Searching live weather bulletins...",
                                style = MaterialTheme.typography.bodySmall,
                                color = PixelWarmPeach
                            )
                        }
                    }

                    if (liveSearchReport.errorMessage != null) {
                        Text(
                            text = liveSearchReport.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = PixelCoralAlert
                        )
                    }

                    if (liveSearchReport.text.isNotBlank()) {
                        Text(
                            text = liveSearchReport.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.90f)
                        )
                        if (liveSearchReport.sources.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                liveSearchReport.sources.forEach { src ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = PixelCardElevated,
                                        modifier = Modifier.clickable {
                                            if (src.uri.startsWith("https://")) {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(src.uri))
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = null,
                                                tint = PixelWarmPeach,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = src.title.take(32),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PixelWarmPeach
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunLiveStormSearch,
                            enabled = !liveSearchReport.isLoading,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PixelWarmSand,
                                contentColor = Color(0xFF1A120A)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("live_storm_search_button")
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (liveSearchReport.text.isBlank()) "Scan Live Web Advisories" else "Refresh Scan",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (liveSearchReport.text.isNotBlank()) {
                            FilledTonalButton(
                                onClick = {
                                    if (voiceStatus.isSpeaking) onStopSpeaking()
                                    else onReadTextAloud(liveSearchReport.text)
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = PixelCardElevated,
                                    contentColor = PixelWarmPeach
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (voiceStatus.isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Read live advisory report aloud",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        // Official Station & NWS Active Alerts (unacknowledged + updated)
        if (activeAlerts.isEmpty() && ackedAlerts.isEmpty()) {
            item(key = "no_alerts_empty_state") {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = PixelCardBlack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = PixelWarmPeach.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "All Clear",
                                tint = PixelWarmPeach,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(32.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.label_no_active_alerts),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.label_no_active_alerts_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                }
            }
        } else {
            if (activeAlerts.isEmpty()) {
                item(key = "all_alerts_acknowledged_state") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = PixelCardBlack,
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("all_alerts_acknowledged_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "All warnings acknowledged",
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "All active warnings acknowledged",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "You'll be alerted right away if any warning is updated or a new one is issued.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                            }
                        }
                    }
                }
            } else {
                if (activeAlerts.size > 1) {
                    item(key = "acknowledge_all_alerts_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${activeAlerts.size} Active Warnings",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedButton(
                                onClick = { onAcknowledgeAllAlerts(activeAlerts) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("alerts_acknowledge_all_button")
                            ) {
                                Text(
                                    text = "Acknowledge All (${activeAlerts.size})",
                                    color = PixelWarmPeach,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                items(activeAlerts, key = { it.id }) { alert ->
                    val isUpdated = AlertAcknowledgementHelper.wasUpdatedSinceAcknowledge(alert, acknowledgedAlerts)
                    SevereAlertCard(
                        alert = alert,
                        isSpeaking = voiceStatus.isSpeaking,
                        isAcknowledged = false,
                        isUpdated = isUpdated,
                        onAcknowledge = { onAcknowledgeAlert(alert) },
                        onReadAloud = {
                            if (voiceStatus.isSpeaking) {
                                onStopSpeaking()
                            } else {
                                val spoken = "${alert.severity.label} weather alert: ${alert.event}. " +
                                    "${alert.headline}. ${alert.instruction.ifBlank { alert.description.take(320) }}"
                                onReadTextAloud(spoken)
                            }
                        }
                    )
                }
            }

            if (ackedAlerts.isNotEmpty()) {
                item(key = "acknowledged_alerts_toggle") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PixelCardBlack.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAcknowledgedSection = !showAcknowledgedSection }
                            .testTag("acknowledged_alerts_section_toggle")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Acknowledged warnings (${ackedAlerts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White.copy(alpha = 0.82f),
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = if (showAcknowledgedSection) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showAcknowledgedSection) "Hide acknowledged warnings" else "Show acknowledged warnings",
                                tint = PixelWarmPeach
                            )
                        }
                    }
                }
                if (showAcknowledgedSection) {
                    items(ackedAlerts, key = { "ack_${it.id}" }) { alert ->
                        SevereAlertCard(
                            alert = alert,
                            isSpeaking = voiceStatus.isSpeaking,
                            isAcknowledged = true,
                            isUpdated = false,
                            onUnacknowledge = { onUnacknowledgeAlert(alert) },
                            onReadAloud = {
                                if (voiceStatus.isSpeaking) {
                                    onStopSpeaking()
                                } else {
                                    val spoken = "${alert.severity.label} weather alert: ${alert.event}. " +
                                        "${alert.headline}. ${alert.instruction.ifBlank { alert.description.take(320) }}"
                                    onReadTextAloud(spoken)
                                }
                            }
                        )
                    }
                }
            }
        }

        item(key = "storm_prep_checklist_card") {
            StormPrepChecklistCard(
                alerts = allAlerts,
                checkedIds = stormPrepCheckedIds,
                onToggleItem = onToggleStormPrepItem,
                onResetChecklist = onResetStormPrepChecklist
            )
        }

        item(key = "alert_history_entry_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAlertHistorySheet = true }
                    .testTag("open_alert_history_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Open severe alert history and export report",
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Alert History & Report",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (alertHistory.isEmpty()) {
                                    "Logs active and expired warnings locally for export"
                                } else {
                                    "${alertHistory.size} recorded warning(s) • Tap to filter or share"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                    Text(
                        text = "View",
                        style = MaterialTheme.typography.labelLarge,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAlertHistorySheet) {
        AlertHistorySheet(
            history = alertHistory,
            locationLabel = bundle?.location?.name.orEmpty(),
            onClearHistory = onClearAlertHistory,
            onDismiss = { showAlertHistorySheet = false }
        )
    }
}

@Composable
private fun SevereAlertCard(
    alert: SevereAlert,
    isSpeaking: Boolean,
    isAcknowledged: Boolean = false,
    isUpdated: Boolean = false,
    onAcknowledge: (() -> Unit)? = null,
    onUnacknowledge: (() -> Unit)? = null,
    onReadAloud: () -> Unit
) {
    val accent: Color = when {
        isAcknowledged -> Color.White.copy(alpha = 0.55f)
        alert.severity == AlertSeverity.EXTREME || alert.severity == AlertSeverity.SEVERE -> PixelCoralAlert
        alert.severity == AlertSeverity.MODERATE -> PixelWarmPeach
        else -> PixelWarmSand
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (isAcknowledged) PixelCardBlack.copy(alpha = 0.65f) else PixelCardBlack,
        border = BorderStroke(1.2.dp, accent.copy(alpha = if (isAcknowledged) 0.2f else 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alert_card_${alert.id}")
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val hazardCategory = SevereAlertClassifier.classifyHazard(alert)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${hazardCategory.shortBadge} • ${alert.severity.label.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (isUpdated) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = PixelWarmPeach.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "Updated",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (isAcknowledged) "Acknowledged" else alert.certainty,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f)
                )
            }

            Text(
                text = alert.event,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = alert.headline,
                style = MaterialTheme.typography.titleSmall,
                color = accent
            )

            if (alert.areaDesc.isNotBlank()) {
                Text(
                    text = "Affected Areas: ${alert.areaDesc}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f)
                )
            }

            if (alert.instruction.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PixelCardElevated
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Safety Instructions",
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "SAFETY ACTION",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = alert.instruction,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }

            if (alert.description.isNotBlank()) {
                Text(
                    text = alert.description.take(420) + if (alert.description.length > 420) "..." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            Text(
                text = alert.senderName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.58f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isAcknowledged && onAcknowledge != null) {
                    Button(
                        onClick = onAcknowledge,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PixelWarmPeach,
                            contentColor = Color(0xFF28180C)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("alert_ack_button_${alert.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Acknowledge", fontWeight = FontWeight.SemiBold)
                    }
                } else if (isAcknowledged && onUnacknowledge != null) {
                    OutlinedButton(
                        onClick = onUnacknowledge,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("alert_restore_button_${alert.id}")
                    ) {
                        Text("Restore", color = PixelWarmPeach, fontWeight = FontWeight.SemiBold)
                    }
                }

                FilledTonalButton(
                    onClick = onReadAloud,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = PixelCardElevated,
                        contentColor = PixelWarmPeach
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSpeaking) "Stop" else "Read")
                }
            }
        }
    }
}

@Composable
private fun SmartAlertRulesCard(
    rules: SmartAlertRules,
    useFahrenheit: Boolean,
    useMph: Boolean,
    notificationsEnabled: Boolean,
    onUpdateRules: (SmartAlertRules) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val activeCount = listOf(
        rules.rainStartingSoon,
        rules.highUvEnabled,
        rules.freezeAlertEnabled,
        rules.highWindEnabled,
        rules.greatSunsetEnabled,
        rules.rainbowAlertEnabled
    ).count { it }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_alert_rules_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp)
                    .testTag("toggle_smart_rules_expand"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PixelWarmPeach.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Custom Smart Alert Rules",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (notificationsEnabled) {
                                "$activeCount of 6 zero-spam triggers active"
                            } else {
                                "Enable local notifications above to arm triggers"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FeatureHelpIconButton(
                        title = "Custom Smart Alert Rules",
                        summary = "Arm zero-spam local alerts that notify you only when your chosen weather thresholds are crossed.",
                        details = listOf(
                            "Rain Starting Soon" to "Warns when precipitation is approaching within the next hour.",
                            "UV, Freeze & High Wind" to "Custom numeric thresholds tailored to your outdoor plans, garden, or commute.",
                            "Sunset & Rainbow" to "Optional SkyPulse Labs alerts when optical conditions peak."
                        ),
                        testTag = "help_smart_alert_rules_button"
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse smart rules" else "Expand smart rules",
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                    SmartRuleToggleRow(
                        title = "Rain Starting Soon",
                        subtitle = "Alert when precipitation is 15–30 min away",
                        checked = rules.rainStartingSoon,
                        onCheckedChange = { onUpdateRules(rules.copy(rainStartingSoon = it)) },
                        testTag = "smart_rule_rain_soon"
                    )

                    SmartRuleToggleRow(
                        title = "High UV Warning",
                        subtitle = "Notify when UV index reaches ${rules.highUvThreshold}+",
                        checked = rules.highUvEnabled,
                        onCheckedChange = { onUpdateRules(rules.copy(highUvEnabled = it)) },
                        testTag = "smart_rule_uv"
                    )
                    if (rules.highUvEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(6, 7, 8).forEach { uv ->
                                FilterChip(
                                    selected = rules.highUvThreshold == uv,
                                    onClick = { onUpdateRules(rules.copy(highUvThreshold = uv)) },
                                    label = { Text("UV $uv+") },
                                    shape = RoundedCornerShape(50),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PixelCardElevated,
                                        labelColor = Color.White.copy(alpha = 0.78f),
                                        selectedContainerColor = PixelWarmTaupeFill,
                                        selectedLabelColor = PixelWarmPeach
                                    )
                                )
                            }
                        }
                    }

                    SmartRuleToggleRow(
                        title = "Freeze Risk Alert",
                        subtitle = if (useFahrenheit) "Notify when 12h low drops to ≤ 32°F" else "Notify when 12h low drops to ≤ 0°C",
                        checked = rules.freezeAlertEnabled,
                        onCheckedChange = { onUpdateRules(rules.copy(freezeAlertEnabled = it)) },
                        testTag = "smart_rule_freeze"
                    )

                    SmartRuleToggleRow(
                        title = "High Wind Gusts",
                        subtitle = if (useMph) "Alert at ${rules.highWindMphThreshold}+ mph gusts" else "Alert at ${(rules.highWindMphThreshold * 1.609).toInt()}+ km/h gusts",
                        checked = rules.highWindEnabled,
                        onCheckedChange = { onUpdateRules(rules.copy(highWindEnabled = it)) },
                        testTag = "smart_rule_wind"
                    )
                    if (rules.highWindEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(20, 25, 35).forEach { mph ->
                                val label = if (useMph) "$mph mph" else "${(mph * 1.609).toInt()} km/h"
                                FilterChip(
                                    selected = rules.highWindMphThreshold == mph,
                                    onClick = { onUpdateRules(rules.copy(highWindMphThreshold = mph)) },
                                    label = { Text(label) },
                                    shape = RoundedCornerShape(50),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PixelCardElevated,
                                        labelColor = Color.White.copy(alpha = 0.78f),
                                        selectedContainerColor = PixelWarmTaupeFill,
                                        selectedLabelColor = PixelWarmPeach
                                    )
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    SmartRuleToggleRow(
                        title = "Great Sunset Tonight (Labs)",
                        subtitle = "Alert when SkyPulse sunset glow score reaches 75+",
                        checked = rules.greatSunsetEnabled,
                        onCheckedChange = { onUpdateRules(rules.copy(greatSunsetEnabled = it)) },
                        testTag = "smart_rule_sunset"
                    )

                    SmartRuleToggleRow(
                        title = "Rainbow Opportunity (Labs)",
                        subtitle = "Alert when sun breaks & showers reach 60%+ chance",
                        checked = rules.rainbowAlertEnabled,
                        onCheckedChange = { onUpdateRules(rules.copy(rainbowAlertEnabled = it)) },
                        testTag = "smart_rule_rainbow"
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartRuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF1A120A),
                checkedTrackColor = PixelWarmPeach
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RealTimeSevereHazardMonitorCard(
    config: RealTimeSevereMonitorConfig,
    backgroundUsageConfig: BackgroundUsageConfig,
    backgroundHealthSnapshot: OsBackgroundHealthSnapshot?,
    notificationsEnabled: Boolean,
    lastScanMillis: Long,
    isScanning: Boolean,
    useMph: Boolean,
    onUpdateConfig: (RealTimeSevereMonitorConfig) -> Unit,
    onScanNow: () -> Unit,
    onSendTestPush: (SevereHazardCategory) -> Unit,
    onOpenWidgetGallery: () -> Unit,
    onOpenBackgroundUsage: () -> Unit
) {
    val isLive = config.enabled && notificationsEnabled
    val lastScanText = if (lastScanMillis > 0L) {
        WeatherFormatters.formatUpdatedClock(lastScanMillis)
    } else {
        "Ready to scan"
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        border = BorderStroke(
            1.2.dp,
            if (isLive) PixelCoralAlert.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("realtime_severe_monitor_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isLive) PixelCoralAlert.copy(alpha = 0.20f) else PixelCardElevated
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = null,
                            tint = if (isLive) PixelCoralAlert else Color.White.copy(alpha = 0.6f),
                            modifier = Modifier
                                .padding(10.dp)
                                .size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Real-Time Severe Hazard Monitor",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isLive) {
                                "Live watch (${config.foregroundPollMinutes}m active / ${config.backgroundPollMinutes}m bg) • $lastScanText"
                            } else {
                                "Paused — enable notifications & monitor for live pushes"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isLive) PixelWarmPeach else Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { onUpdateConfig(config.copy(enabled = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF1A120A),
                        checkedTrackColor = PixelCoralAlert
                    ),
                    modifier = Modifier.testTag("realtime_monitor_master_switch")
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Dedicated Tornado, Flash Flood & High Wind Push Toggles
            HazardPushToggleRow(
                icon = Icons.Filled.Bolt,
                iconTint = PixelCoralAlert,
                title = "Tornado Warnings & Watches",
                subtitle = "Critical heads-up push + urgent pulse vibration & siren",
                checked = config.tornadoEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(tornadoEnabled = it)) },
                testTag = "hazard_toggle_tornado"
            )

            HazardPushToggleRow(
                icon = Icons.Filled.WaterDrop,
                iconTint = Color(0xFF38BDF8),
                title = "Flash Flood Warnings",
                subtitle = "NWS flood warnings + torrential downpour rate spikes",
                checked = config.flashFloodEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(flashFloodEnabled = it)) },
                testTag = "hazard_toggle_flash_flood"
            )

            HazardPushToggleRow(
                icon = Icons.Filled.Air,
                iconTint = PixelWarmPeach,
                title = "High Wind Warnings",
                subtitle = if (useMph) {
                    "NWS wind warnings & live gusts ≥ ${config.highWindGustThresholdMph} mph"
                } else {
                    "NWS wind warnings & live gusts ≥ ${(config.highWindGustThresholdMph * 1.609).toInt()} km/h"
                },
                checked = config.highWindEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(highWindEnabled = it)) },
                testTag = "hazard_toggle_high_wind"
            )

            if (config.highWindEnabled) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(35, 45, 55, 65).forEach { mph ->
                        val label = if (useMph) "$mph mph" else "${(mph * 1.609).toInt()} km/h"
                        FilterChip(
                            selected = config.highWindGustThresholdMph == mph,
                            onClick = { onUpdateConfig(config.copy(highWindGustThresholdMph = mph)) },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PixelCardElevated,
                                labelColor = Color.White.copy(alpha = 0.78f),
                                selectedContainerColor = PixelWarmTaupeFill,
                                selectedLabelColor = PixelWarmPeach
                            ),
                            modifier = Modifier.testTag("hazard_wind_threshold_$mph")
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Background Polling Interval & Tornado Audio Siren
            SmartRuleToggleRow(
                title = "Background Severe Weather Watch",
                subtitle = "Periodically checks NWS & live anemometers even when app is closed",
                checked = config.backgroundPollingEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(backgroundPollingEnabled = it)) },
                testTag = "hazard_toggle_background_watch"
            )

            if (config.backgroundPollingEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60).forEach { mins ->
                        FilterChip(
                            selected = config.backgroundPollMinutes == mins,
                            onClick = { onUpdateConfig(config.copy(backgroundPollMinutes = mins)) },
                            label = { Text("Every ${mins}m") },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = PixelCardElevated,
                                labelColor = Color.White.copy(alpha = 0.78f),
                                selectedContainerColor = PixelWarmTaupeFill,
                                selectedLabelColor = PixelWarmPeach
                            ),
                            modifier = Modifier.testTag("hazard_bg_interval_$mins")
                        )
                    }
                }
            }

            SmartRuleToggleRow(
                title = "Tornado Siren Audio Override",
                subtitle = "Sound urgent NOAA tornado tone immediately when a Tornado Warning arrives",
                checked = config.playAudioSirenOnTornado,
                onCheckedChange = { onUpdateConfig(config.copy(playAudioSirenOnTornado = it)) },
                testTag = "hazard_toggle_tornado_siren"
            )

            // Background App Usage & Battery Health Shortcut
            val bgAccent = when (backgroundHealthSnapshot?.healthLevel) {
                BackgroundHealthLevel.RESTRICTED -> PixelCoralAlert
                BackgroundHealthLevel.LIMITED -> PixelWarmPeach
                else -> Color(0xFF34D399)
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PixelCardElevated,
                border = BorderStroke(1.dp, bgAccent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenBackgroundUsage)
                    .testTag("alerts_open_background_usage_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BatteryChargingFull,
                            contentDescription = null,
                            tint = bgAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Background Usage • ${backgroundUsageConfig.powerMode.label}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = backgroundHealthSnapshot?.headline ?: "Configure Doze batching, boot restore & OS battery usage",
                                style = MaterialTheme.typography.bodySmall,
                                color = bgAccent
                            )
                        }
                    }
                    Text(
                        text = "Tune",
                        style = MaterialTheme.typography.labelLarge,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Action Row: Scan Now + Add Severe Alerts Widget
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onScanNow,
                    enabled = !isScanning,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmSand,
                        contentColor = Color(0xFF1A120A)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("realtime_scan_now_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF1A120A)
                        )
                    } else {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isScanning) "Scanning..." else "Scan Live Now",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = onOpenWidgetGallery,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("alerts_open_widgets_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Widgets,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Widgets", color = PixelWarmPeach)
                }
            }

            // Quick Push Notification Test Triggers
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "TEST REAL-TIME PUSH CHANNELS",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f),
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { onSendTestPush(SevereHazardCategory.TORNADO) },
                        label = { Text("Test Tornado") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PixelCoralAlert.copy(alpha = 0.16f),
                            labelColor = PixelCoralAlert
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = PixelCoralAlert.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.testTag("test_push_tornado")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onSendTestPush(SevereHazardCategory.FLASH_FLOOD) },
                        label = { Text("Test Flash Flood") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF38BDF8).copy(alpha = 0.16f),
                            labelColor = Color(0xFF7DD3FC)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = Color(0xFF38BDF8).copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("test_push_flash_flood")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onSendTestPush(SevereHazardCategory.HIGH_WIND) },
                        label = { Text("Test High Wind") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PixelWarmPeach.copy(alpha = 0.16f),
                            labelColor = PixelWarmPeach
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = PixelWarmPeach.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("test_push_high_wind")
                    )
                }
            }
        }
    }
}

@Composable
private fun HazardPushToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF1A120A),
                checkedTrackColor = iconTint
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
