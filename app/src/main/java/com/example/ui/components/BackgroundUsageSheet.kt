package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.alerts.BackgroundHealthLevel
import com.example.data.alerts.BackgroundPowerMode
import com.example.data.alerts.BackgroundRunRecord
import com.example.data.alerts.BackgroundSettingsIntents
import com.example.data.alerts.BackgroundUsageConfig
import com.example.data.alerts.OsBackgroundHealthSnapshot
import com.example.data.alerts.RealTimeSevereMonitorConfig
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackgroundUsageSheet(
    usageConfig: BackgroundUsageConfig,
    monitorConfig: RealTimeSevereMonitorConfig,
    healthSnapshot: OsBackgroundHealthSnapshot,
    runHistory: List<BackgroundRunRecord>,
    lastWidgetSyncMillis: Long,
    isRunningSyncNow: Boolean,
    onSelectPowerMode: (BackgroundPowerMode) -> Unit,
    onUpdateUsageConfig: (BackgroundUsageConfig) -> Unit,
    onRunBackgroundSyncNow: () -> Unit,
    onRefreshHealth: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val healthAccent = when (healthSnapshot.healthLevel) {
        BackgroundHealthLevel.OPTIMAL -> Color(0xFF34D399)
        BackgroundHealthLevel.LIMITED -> PixelWarmPeach
        BackgroundHealthLevel.RESTRICTED -> PixelCoralAlert
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Background Usage & Battery",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Doze-friendly severe weather watch & 5-widget background sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = healthAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, healthAccent.copy(alpha = 0.48f))
                ) {
                    Text(
                        text = healthSnapshot.healthLevel.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = healthAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Live Android OS Background Health Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, healthAccent.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = healthAccent.copy(alpha = 0.18f)
                        ) {
                            Icon(
                                imageVector = when (healthSnapshot.healthLevel) {
                                    BackgroundHealthLevel.OPTIMAL -> Icons.Filled.CheckCircle
                                    BackgroundHealthLevel.LIMITED -> Icons.Filled.BatteryChargingFull
                                    BackgroundHealthLevel.RESTRICTED -> Icons.Filled.WarningAmber
                                },
                                contentDescription = null,
                                tint = healthAccent,
                                modifier = Modifier
                                    .padding(9.dp)
                                    .size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = healthSnapshot.headline,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = healthSnapshot.guidance,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.74f)
                            )
                        }
                    }

                    // OS Diagnostic Status Chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiagnosticStatusPill(
                            label = if (healthSnapshot.isBackgroundRestricted) "OS: Restricted" else "OS: Allowed",
                            accent = if (healthSnapshot.isBackgroundRestricted) PixelCoralAlert else Color(0xFF34D399)
                        )
                        DiagnosticStatusPill(
                            label = if (healthSnapshot.isBatteryOptimizationExempt) "Battery: Unrestricted" else "Battery: Optimized",
                            accent = if (healthSnapshot.isBatteryOptimizationExempt) Color(0xFF34D399) else PixelWarmPeach
                        )
                        DiagnosticStatusPill(
                            label = "Bucket: ${healthSnapshot.standbyBucketLabel}",
                            accent = Color.White.copy(alpha = 0.78f)
                        )
                        DiagnosticStatusPill(
                            label = if (healthSnapshot.alertJobScheduled) "Severe Watch: Armed" else "Severe Watch: Off",
                            accent = if (healthSnapshot.alertJobScheduled) Color(0xFF34D399) else Color.White.copy(alpha = 0.55f)
                        )
                        DiagnosticStatusPill(
                            label = if (healthSnapshot.widgetJobScheduled) "Widget Sync: Armed" else "Widget Sync: Off",
                            accent = if (healthSnapshot.widgetJobScheduled) Color(0xFF34D399) else Color.White.copy(alpha = 0.55f)
                        )
                        if (healthSnapshot.isPowerSaveMode) {
                            DiagnosticStatusPill(label = "Power Saver ON", accent = PixelWarmPeach)
                        }
                        if (healthSnapshot.isDataSaverActive) {
                            DiagnosticStatusPill(label = "Data Saver ON", accent = PixelWarmPeach)
                        }
                    }

                    // Direct OS Settings Shortcuts (Play-Compliant, zero restricted permissions)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                BackgroundSettingsIntents.openAppBackgroundUsageSettings(context)
                                onRefreshHealth()
                            },
                            shape = RoundedCornerShape(100.dp),
                            border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("bg_open_android_app_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "App Usage",
                                style = MaterialTheme.typography.labelLarge,
                                color = PixelWarmPeach
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                BackgroundSettingsIntents.openBatteryOptimizationList(context)
                                onRefreshHealth()
                            },
                            shape = RoundedCornerShape(100.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("bg_open_battery_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Battery List",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Adaptive Power Profile Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Background Power Profile",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BackgroundPowerMode.entries.forEach { mode ->
                        val selected = usageConfig.powerMode == mode
                        val accent = when (mode) {
                            BackgroundPowerMode.ECO -> Color(0xFF34D399)
                            BackgroundPowerMode.BALANCED -> PixelWarmPeach
                            BackgroundPowerMode.STORM_GUARD -> PixelCoralAlert
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) accent.copy(alpha = 0.18f) else PixelCardBlack,
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .clickable { onSelectPowerMode(mode) }
                                .testTag("bg_power_mode_${mode.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) accent else Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${mode.defaultAlertIntervalMinutes}m / ${mode.defaultWidgetIntervalMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.66f)
                                )
                            }
                        }
                    }
                }
                Text(
                    text = usageConfig.powerMode.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            // Granular Background Controls
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = PixelCardBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BgPolicyToggleRow(
                        title = "Background Widget Sync (All 5 Widgets)",
                        subtitle = if (lastWidgetSyncMillis > 0L) {
                            "Last updated ${WeatherFormatters.formatUpdatedClock(lastWidgetSyncMillis)} • refreshes temp, hourly & 4-day outlook"
                        } else {
                            "Keeps all 5 home screen widgets updated even when app is closed"
                        },
                        checked = usageConfig.widgetBackgroundSyncEnabled,
                        onCheckedChange = { onUpdateUsageConfig(usageConfig.copy(widgetBackgroundSyncEnabled = it)) },
                        testTag = "bg_widget_sync_switch"
                    )

                    if (usageConfig.widgetBackgroundSyncEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Widget Refresh Cadence (Doze-Batched)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(30 to "30m", 60 to "1h", 120 to "2h", 180 to "3h").forEach { (mins, label) ->
                                    val selected = usageConfig.widgetSyncIntervalMinutes == mins
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onUpdateUsageConfig(usageConfig.copy(widgetSyncIntervalMinutes = mins)) },
                                        label = { Text(label) },
                                        shape = RoundedCornerShape(50),
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = PixelCardElevated,
                                            labelColor = Color.White.copy(alpha = 0.78f),
                                            selectedContainerColor = PixelWarmTaupeFill,
                                            selectedLabelColor = PixelWarmPeach
                                        ),
                                        modifier = Modifier.testTag("bg_widget_interval_$mins")
                                    )
                                }
                            }
                        }

                        BgPolicyToggleRow(
                            title = "Wi-Fi Only for Full Widget Sync",
                            subtitle = "Save cellular data on routine widget updates (severe alerts still use any network)",
                            checked = usageConfig.wifiOnlyWidgetSync,
                            onCheckedChange = { onUpdateUsageConfig(usageConfig.copy(wifiOnlyWidgetSync = it)) },
                            testTag = "bg_wifi_only_widgets_switch"
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    BgPolicyToggleRow(
                        title = "Auto-Boost During Active Severe Warnings",
                        subtitle = "Automatically tightens alert checks to every 15 min when a Tornado, Flood, or High Wind warning is active",
                        checked = usageConfig.autoBoostDuringActiveSevereAlert,
                        onCheckedChange = { onUpdateUsageConfig(usageConfig.copy(autoBoostDuringActiveSevereAlert = it)) },
                        testTag = "bg_storm_auto_boost_switch"
                    )

                    BgPolicyToggleRow(
                        title = "Pause Routine Sync on Battery Saver",
                        subtitle = "Defers full widget refreshes when Android Power Saver is enabled",
                        checked = usageConfig.pauseRoutineSyncOnPowerSaver,
                        onCheckedChange = { onUpdateUsageConfig(usageConfig.copy(pauseRoutineSyncOnPowerSaver = it)) },
                        testTag = "bg_pause_power_saver_switch"
                    )

                    BgPolicyToggleRow(
                        title = "Pause Routine Sync on Low Battery",
                        subtitle = "Skips non-critical widget fetches when battery drops low",
                        checked = usageConfig.pauseRoutineSyncOnLowBattery,
                        onCheckedChange = { onUpdateUsageConfig(usageConfig.copy(pauseRoutineSyncOnLowBattery = it)) },
                        testTag = "bg_pause_low_battery_switch"
                    )

                    BgPolicyToggleRow(
                        title = "Auto-Restore After Phone Restart",
                        subtitle = "Persists OS JobScheduler tasks across device reboots & app updates",
                        checked = usageConfig.autoRescheduleOnBoot,
                        onCheckedChange = { onUpdateUsageConfig(usageConfig.copy(autoRescheduleOnBoot = it)) },
                        testTag = "bg_boot_restore_switch"
                    )
                }
            }

            // Immediate Verification Sync Action
            Button(
                onClick = {
                    onRunBackgroundSyncNow()
                    onRefreshHealth()
                },
                enabled = !isRunningSyncNow,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelWarmPeach,
                    contentColor = Color(0xFF28180C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("bg_run_sync_now_button")
            ) {
                if (isRunningSyncNow) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color(0xFF28180C),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunningSyncNow) "Running Alerts & 5-Widget Sync..." else "Run Background Sync Now",
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Transparent Background Run Audit Trail
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = PixelCardBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Recent Background Activity (${runHistory.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (runHistory.isEmpty()) {
                        Text(
                            text = "No background sync runs recorded yet. Tap \"Run Background Sync Now\" above to verify end-to-end alert & widget sync, or wait for Android's next Doze window (alert cadence: ${monitorConfig.backgroundPollMinutes}m).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    } else {
                        runHistory.take(6).forEach { record ->
                            val badgeColor = if (record.outcome.isHealthy) Color(0xFF34D399) else PixelCoralAlert
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = PixelCardElevated,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (record.alertsFound > 0) Icons.Filled.Bolt else Icons.Filled.Schedule,
                                                contentDescription = null,
                                                tint = badgeColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "${record.jobType.label} • ${record.outcome.label}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = badgeColor
                                            )
                                        }
                                        Text(
                                            text = "${WeatherFormatters.formatUpdatedClock(record.timestampMillis)} (${record.durationMs}ms)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.6f)
                                        )
                                    }
                                    Text(
                                        text = record.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.84f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Battery & Privacy Note
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "SkyPulse stops foreground polling immediately when minimized and uses native Android JobScheduler batching — zero persistent wake locks and zero background GPS tracking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.62f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DiagnosticStatusPill(
    label: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun BgPolicyToggleRow(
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
                color = Color.White.copy(alpha = 0.68f)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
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
