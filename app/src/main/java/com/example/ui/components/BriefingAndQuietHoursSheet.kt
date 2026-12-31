package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.alerts.AlertScheduleConfig
import com.example.data.alerts.AlertScheduleEvaluator
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BriefingAndQuietHoursSheet(
    config: AlertScheduleConfig,
    onUpdateConfig: (AlertScheduleConfig) -> Unit,
    onSendTestBriefing: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(config) { mutableStateOf(config.sanitized) }

    fun update(newConfig: AlertScheduleConfig) {
        val safe = newConfig.sanitized
        draft = safe
        onUpdateConfig(safe)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14181F),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WbTwilight,
                    contentDescription = null,
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "Morning Briefing & Quiet Hours",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Daily forecast summary and overnight notification silence",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            // Morning Briefing Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PixelCardBlack,
                border = BorderStroke(
                    1.dp,
                    if (draft.dailyBriefingEnabled) PixelWarmPeach.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Morning Briefing",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Once-daily local notification with high/low, rain chance, wind & active alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = draft.dailyBriefingEnabled,
                            onCheckedChange = { update(draft.copy(dailyBriefingEnabled = it)) },
                            modifier = Modifier.testTag("toggle_daily_briefing")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Delivery time",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val total = (draft.briefingHour * 60 + draft.briefingMinute - 30 + 1440) % 1440
                                    update(
                                        draft.copy(
                                            briefingHour = AlertScheduleEvaluator.sanitizeHour(total / 60),
                                            briefingMinute = AlertScheduleEvaluator.sanitizeMinute(total % 60)
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("briefing_time_minus_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "Earlier briefing time",
                                    tint = PixelWarmPeach
                                )
                            }
                            Text(
                                text = draft.formattedBriefingTime(),
                                style = MaterialTheme.typography.titleSmall,
                                color = PixelWarmPeach,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    val total = (draft.briefingHour * 60 + draft.briefingMinute + 30) % 1440
                                    update(
                                        draft.copy(
                                            briefingHour = AlertScheduleEvaluator.sanitizeHour(total / 60),
                                            briefingMinute = AlertScheduleEvaluator.sanitizeMinute(total % 60)
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("briefing_time_plus_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Later briefing time",
                                    tint = PixelWarmPeach
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onSendTestBriefing,
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PixelWarmSand,
                            contentColor = Color(0xFF28180C)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("send_test_briefing_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send Test Briefing Now", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Quiet Hours Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PixelCardBlack,
                border = BorderStroke(
                    1.dp,
                    if (draft.quietHoursEnabled) Color(0xFF93C5FD).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bedtime,
                                contentDescription = null,
                                tint = Color(0xFF93C5FD),
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Quiet Hours",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Silences routine weather alerts during ${draft.formattedQuietWindow()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = draft.quietHoursEnabled,
                            onCheckedChange = { update(draft.copy(quietHoursEnabled = it)) },
                            modifier = Modifier.testTag("toggle_quiet_hours")
                        )
                    }

                    HourStepperRow(
                        label = "Start hour",
                        hour = draft.quietStartHour,
                        testTagPrefix = "quiet_start",
                        onChange = { update(draft.copy(quietStartHour = AlertScheduleEvaluator.sanitizeHour(it))) }
                    )
                    HourStepperRow(
                        label = "End hour",
                        hour = draft.quietEndHour,
                        testTagPrefix = "quiet_end",
                        onChange = { update(draft.copy(quietEndHour = AlertScheduleEvaluator.sanitizeHour(it))) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bypass for Extreme Warnings",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Recommended: keeps tornado & life-safety alerts active overnight",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = draft.bypassQuietForExtreme,
                            onCheckedChange = { update(draft.copy(bypassQuietForExtreme = it)) },
                            modifier = Modifier.testTag("toggle_quiet_bypass_extreme")
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("briefing_quiet_done_button")
            ) {
                Text("Done")
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun HourStepperRow(
    label: String,
    hour: Int,
    testTagPrefix: String,
    onChange: (Int) -> Unit
) {
    val h12 = if (hour % 12 == 0) 12 else hour % 12
    val amPm = if (hour < 12) "AM" else "PM"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.85f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onChange(hour - 1) },
                modifier = Modifier.testTag("${testTagPrefix}_minus")
            ) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = "Earlier $label",
                    tint = Color(0xFF93C5FD)
                )
            }
            Text(
                text = "$h12:00 $amPm",
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFF93C5FD),
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = { onChange(hour + 1) },
                modifier = Modifier.testTag("${testTagPrefix}_plus")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Later $label",
                    tint = Color(0xFF93C5FD)
                )
            }
        }
    }
}
