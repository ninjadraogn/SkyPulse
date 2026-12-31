package com.example.ui.radar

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.alerts.RadarAlertMinSeverity
import com.example.data.alerts.RadarLoopStormTrigger
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.alerts.StormAudioToneProfile
import com.example.data.alerts.StormVibrationPattern
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import kotlin.math.roundToInt

/**
 * High-visibility dismissible warning banner shown directly above the radar viewport when an
 * active radar loop detects a severe storm warning or severe/tornado tracked cell.
 */
@Composable
internal fun ActiveRadarLoopAlertBanner(
    trigger: RadarLoopStormTrigger,
    onOpenAudioSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = if (trigger.isTornadoOrExtreme) Color(0xFFFF3B5C) else PixelCoralAlert
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.82f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radar_active_storm_alert_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.24f)
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = trigger.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = trigger.detailLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 2
                )
                Text(
                    text = "Audio: ${trigger.resolvedTone.label} • Vibe: ${trigger.resolvedVibration.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PixelWarmPeach,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onOpenAudioSettings,
                modifier = Modifier.testTag("radar_alert_banner_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Configure storm alert audio and vibration",
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("radar_alert_banner_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Silence and dismiss storm alert banner",
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StormAlertAudioSheet(
    config: RadarStormAlertAudioConfig,
    localNotificationsEnabled: Boolean,
    onUpdateConfig: (RadarStormAlertAudioConfig) -> Unit,
    onToggleLocalNotifications: (Boolean) -> Unit,
    onPreviewTone: (StormAudioToneProfile, Int) -> Unit,
    onPreviewVibration: (StormVibrationPattern) -> Unit,
    onTestFullAlert: (previewTornado: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = Color(0xFF1A120A),
        checkedTrackColor = PixelWarmPeach,
        uncheckedThumbColor = Color.White.copy(alpha = 0.75f),
        uncheckedTrackColor = PixelCardElevated
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PixelCardBlack,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PixelWarmPeach.copy(alpha = 0.18f)
                ) {
                    Icon(
                        imageVector = if (config.radarLoopAlertsEnabled) {
                            Icons.Filled.NotificationsActive
                        } else {
                            Icons.Filled.NotificationsOff
                        },
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Radar Storm Audio & Vibration",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Custom tones & tactile patterns when severe warnings appear in active radar loops",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
            }

            // Master Radar Loop Severe Alerts Toggle
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Radar Loop Alerts",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Trigger audio & vibration when severe cells or warnings enter the loop",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = config.radarLoopAlertsEnabled,
                            onCheckedChange = {
                                onUpdateConfig(config.copy(radarLoopAlertsEnabled = it))
                            },
                            colors = switchColors,
                            modifier = Modifier.testTag("storm_audio_master_switch")
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Heads-Up System Notifications",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Post Android storm notifications that open directly to Radar",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = localNotificationsEnabled,
                            onCheckedChange = onToggleLocalNotifications,
                            colors = switchColors,
                            modifier = Modifier.testTag("storm_audio_system_notif_switch")
                        )
                    }
                }
            }

            // Custom Audio Tone Profile Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Custom Audio Alert Tone",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Tap to preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StormAudioToneProfile.entries.forEach { profile ->
                        val isSelected = config.audioTone == profile &&
                            (config.audioEnabled || profile == StormAudioToneProfile.SILENT)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) PixelWarmPeach.copy(alpha = 0.16f) else PixelCardElevated,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val updated = config.copy(
                                        audioTone = profile,
                                        audioEnabled = profile != StormAudioToneProfile.SILENT
                                    )
                                    onUpdateConfig(updated)
                                    if (profile != StormAudioToneProfile.SILENT) {
                                        onPreviewTone(profile, updated.volumePercent)
                                    }
                                }
                                .testTag("storm_audio_tone_${profile.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isSelected) PixelWarmPeach else Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = profile.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.68f)
                                    )
                                }
                                if (profile != StormAudioToneProfile.SILENT) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Preview ${profile.label}",
                                        tint = if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.55f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Alert Tone Volume Slider
            if (config.audioEnabled && config.audioTone != StormAudioToneProfile.SILENT) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PixelCardElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "VOLUME ${config.volumePercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.width(88.dp)
                        )
                        Slider(
                            value = config.volumePercent.toFloat(),
                            onValueChange = { value ->
                                onUpdateConfig(config.copy(volumePercent = value.roundToInt().coerceIn(20, 100)))
                            },
                            valueRange = 20f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = PixelWarmPeach,
                                activeTrackColor = PixelWarmPeach,
                                inactiveTrackColor = PixelCardBlack
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("storm_audio_volume_slider")
                        )
                    }
                }
            }

            // Custom Vibration Pattern Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            imageVector = Icons.Filled.Vibration,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Custom Vibration Pattern",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Tap to feel",
                        style = MaterialTheme.typography.labelSmall,
                        color = PixelWarmPeach
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StormVibrationPattern.entries.forEach { pattern ->
                        val isSelected = config.vibrationPattern == pattern &&
                            (config.vibrationEnabled || pattern == StormVibrationPattern.OFF)
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (isSelected) PixelWarmPeach else PixelCardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    val updated = config.copy(
                                        vibrationPattern = pattern,
                                        vibrationEnabled = pattern != StormVibrationPattern.OFF
                                    )
                                    onUpdateConfig(updated)
                                    if (pattern != StormVibrationPattern.OFF) {
                                        onPreviewVibration(pattern)
                                    }
                                }
                                .testTag("storm_vibration_${pattern.name}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = pattern.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) Color(0xFF1A120A) else Color.White
                                )
                            }
                        }
                    }
                }
                Text(
                    text = config.vibrationPattern.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            // Severity Threshold & Tornado Escalation
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Minimum Radar Trigger Severity",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RadarAlertMinSeverity.entries.forEach { sev ->
                            val selected = config.minSeverity == sev
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = if (selected) PixelWarmPeach else PixelCardBlack,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { onUpdateConfig(config.copy(minSeverity = sev)) }
                                    .testTag("storm_min_severity_${sev.name}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(
                                        text = sev.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color(0xFF1A120A) else Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Escalate Tornado Warnings",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Automatically switch to Storm Siren + SOS vibration for Tornado / Extreme warnings",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = config.autoEscalateTornado,
                            onCheckedChange = { onUpdateConfig(config.copy(autoEscalateTornado = it)) },
                            colors = switchColors,
                            modifier = Modifier.testTag("storm_auto_escalate_switch")
                        )
                    }
                }
            }

            // Test Actions (Severe Storm & Tornado Escalation Preview)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { onTestFullAlert(false) },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = PixelWarmSand,
                        contentColor = Color(0xFF1A120A)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("storm_audio_test_severe_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test Severe", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { onTestFullAlert(true) },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.2.dp, Color(0xFFFF3B5C).copy(alpha = 0.85f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF3B5C)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("storm_audio_test_tornado_button")
                ) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test Tornado", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
