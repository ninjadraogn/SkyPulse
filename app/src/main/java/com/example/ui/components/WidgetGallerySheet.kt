package com.example.ui.components

import android.appwidget.AppWidgetProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.weather.WidgetWeatherSnapshot
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.widget.SkyPulseAlertsWidget
import com.example.widget.SkyPulseCompactWidget
import com.example.widget.SkyPulseDetailedWidget
import com.example.widget.SkyPulseHourlyWidget
import com.example.widget.SkyPulseWeatherWidget
import com.example.widget.SkyPulseWidgetUpdater

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetGallerySheet(
    snapshot: WidgetWeatherSnapshot?,
    onPinResultMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    fun pinWidget(label: String, providerClass: Class<out AppWidgetProvider>) {
        SkyPulseWidgetUpdater.updateAllWidgets(context)
        val ok = SkyPulseWidgetUpdater.requestPinWidget(context, providerClass)
        if (ok) {
            onPinResultMessage("Requested to add $label widget to your home screen")
        } else {
            onPinResultMessage("Long-press your home screen → Widgets → SkyPulse to add $label")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Widgets,
                    contentDescription = null,
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SkyPulse Home Screen Widgets",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "5 live, ad-free widgets synced automatically with your stations & severe alerts",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            // 1. Severe Alerts & Storm Watch (4x2)
            WidgetPreviewCard(
                title = "Severe Alerts & Storm Watch",
                sizeBadge = "4×2",
                description = "Live Tornado, Flash Flood & High Wind status with 1-tap Alerts & Radar shortcuts",
                testTag = "pin_widget_alerts",
                onPin = { pinWidget("SkyPulse Severe Alerts", SkyPulseAlertsWidget::class.java) }
            ) {
                val hasAlert = snapshot != null && snapshot.activeAlertCount > 0 && snapshot.topAlertTitle.isNotBlank()
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (hasAlert) Color(0xFF1E0D12) else Color(0xFF0C0E14),
                    border = BorderStroke(
                        1.dp,
                        if (hasAlert) PixelCoralAlert.copy(alpha = 0.8f) else PixelWarmPeach.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val alertSnapshot = snapshot?.takeIf { hasAlert }
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (alertSnapshot != null) PixelCoralAlert else Color(0xFF1E4D31)
                            ) {
                                Text(
                                    text = alertSnapshot?.topAlertBadge?.ifBlank { "ALERT" } ?: "ALL CLEAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = snapshot?.locationName ?: "SkyPulse",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = snapshot?.updatedLabel ?: "Live",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                        Text(
                            text = alertSnapshot?.topAlertTitle ?: "Monitoring Tornado, Flood & Wind",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (alertSnapshot != null) {
                                alertSnapshot.topAlertDetail.ifBlank { alertSnapshot.rainSummaryLine }
                            } else {
                                snapshot?.let { "Wind ${it.windDisplay} • ${it.rainSummaryLine}" }
                                    ?: "Real-time hazard watch armed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2. Compact Weather Pill (2x1)
            WidgetPreviewCard(
                title = "Compact Weather Pill",
                sizeBadge = "2×1",
                description = "Minimal temperature, city, condition, and H/L badge for tight home screens",
                testTag = "pin_widget_compact",
                onPin = { pinWidget("SkyPulse Compact", SkyPulseCompactWidget::class.java) }
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0C0E14),
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth(0.66f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = snapshot?.tempDisplay ?: "72°",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Column {
                            Text(
                                text = snapshot?.locationName ?: "SkyPulse",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = snapshot?.conditionTitle ?: "Mostly Clear",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = snapshot?.highLowDisplay?.ifBlank { "H:76° L:58°" } ?: "H:76° L:58°",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                }
            }

            // 3. Hourly Forecast Strip (4x2)
            WidgetPreviewCard(
                title = "Next-5-Hours Forecast",
                sizeBadge = "4×2",
                description = "5-hour temperature curve and hourly rain chance columns at a glance",
                testTag = "pin_widget_hourly",
                onPin = { pinWidget("SkyPulse Hourly", SkyPulseHourlyWidget::class.java) }
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0C0E14),
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = snapshot?.locationName ?: "SkyPulse",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${snapshot?.tempDisplay ?: "--°"} • ${snapshot?.conditionTitle ?: "Forecast"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val slots = snapshot?.hourlySlots?.take(5).orEmpty()
                            for (i in 0 until 5) {
                                val s = slots.getOrNull(i)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF161922), RoundedCornerShape(10.dp))
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text(
                                        text = s?.timeLabel ?: "${i + 1}h",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.65f)
                                    )
                                    Text(
                                        text = s?.tempDisplay ?: "--°",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = s?.precipBadge ?: "0%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF7DD3FC)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Detailed Telemetry & 4-Day Outlook (4x3)
            WidgetPreviewCard(
                title = "Live Telemetry & 4-Day Outlook",
                sizeBadge = "4×3",
                description = "Wind, humidity, UV index, Air Quality (AQI), and a 4-day high/low forecast",
                testTag = "pin_widget_detailed",
                onPin = { pinWidget("SkyPulse Telemetry & 4-Day", SkyPulseDetailedWidget::class.java) }
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0C0E14),
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = snapshot?.locationName ?: "SkyPulse",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${snapshot?.conditionTitle ?: "Live"} • ${snapshot?.feelsLikeDisplay ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PixelWarmPeach
                                )
                            }
                            Text(
                                text = snapshot?.tempDisplay ?: "--°",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            TelemetryMiniBox("WIND", snapshot?.windDisplay?.ifBlank { "--" } ?: "--", Modifier.weight(1.3f))
                            TelemetryMiniBox("HUMID", snapshot?.humidityDisplay?.ifBlank { "--%" } ?: "--%", Modifier.weight(0.9f))
                            TelemetryMiniBox("UV", snapshot?.uvDisplay?.ifBlank { "--" } ?: "--", Modifier.weight(0.75f))
                            TelemetryMiniBox("AQI", snapshot?.aqiDisplay?.ifBlank { "--" } ?: "--", Modifier.weight(0.8f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val days = snapshot?.dailySlots?.take(4).orEmpty()
                            for (i in 0 until 4) {
                                val d = days.getOrNull(i)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF161922), RoundedCornerShape(10.dp))
                                        .padding(vertical = 5.dp)
                                ) {
                                    Text(
                                        text = d?.dayLabel ?: "Day",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (i == 0) PixelWarmPeach else Color.White.copy(alpha = 0.72f),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (d != null) "${d.highDisplay}/${d.lowDisplay}" else "--/--",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Classic Current Weather & Rain Pill (4x2)
            WidgetPreviewCard(
                title = "Current Weather & Rain Summary",
                sizeBadge = "4×2",
                description = "Large temperature hero, high/low, and immediate precipitation arrival pill",
                testTag = "pin_widget_classic",
                onPin = { pinWidget("SkyPulse Weather", SkyPulseWeatherWidget::class.java) }
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0C0E14),
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = snapshot?.tempDisplay ?: "--°",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Column {
                                Text(
                                    text = snapshot?.locationName ?: "SkyPulse",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${snapshot?.conditionTitle ?: "Forecast"} • ${snapshot?.highLowDisplay ?: ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PixelWarmPeach
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1B1D24), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = snapshot?.rainSummaryLine ?: "No rain expected soon",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmSand,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun WidgetPreviewCard(
    title: String,
    sizeBadge: String,
    description: String,
    testTag: String,
    onPin: () -> Unit,
    previewContent: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = PixelWarmPeach.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = sizeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
            }

            previewContent()

            FilledTonalButton(
                onClick = onPin,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = PixelWarmSand,
                    contentColor = Color(0xFF1A120A)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.AddToHomeScreen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Add to Home Screen",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TelemetryMiniBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color(0xFF161922), RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = Color.White.copy(alpha = 0.6f),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
