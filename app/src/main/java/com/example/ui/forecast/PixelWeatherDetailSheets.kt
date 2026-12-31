package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.mesh.RegionalMeshSnapshot
import com.example.data.weather.DailyForecastItem
import com.example.data.weather.GroundTruthReport
import com.example.data.weather.HourlyForecastItem
import com.example.data.weather.SummaryTone
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.DailyAiSummaryUi
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import java.util.Locale
import kotlin.math.roundToInt

enum class BentoMetricDetailType(val title: String, val screenHeader: String) {
    PRECIPITATION("Daily & Hourly Precipitation", "Precipitation"),
    WIND("Wind & Gust Vector", "Wind"),
    SUNRISE_SUNSET("Sunrise, Sunset & Moon", "Sunrise, sunset & moon"),
    UV("UV Index & Sun Exposure", "UV index"),
    AIR_QUALITY("Air Quality & Particulates", "Air quality"),
    VISIBILITY("Atmospheric Visibility", "Visibility"),
    HUMIDITY("Humidity & Dew Point", "Humidity"),
    PRESSURE("Barometric Pressure", "Pressure"),
    CLOUD_GUSTS("Cloud Cover & Wind Gusts", "Cloud cover"),
    POLLEN("Pollen & Allergen Count", "Pollen")
}

@Composable
fun PixelDailyAiSummaryCard(
    summaryState: DailyAiSummaryUi,
    summaryTone: SummaryTone = SummaryTone.FRIENDLY,
    onReadAloud: (String) -> Unit,
    onRefresh: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pixel_daily_ai_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "AI Weather Summary",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PixelWarmPeach
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PixelWarmTaupeFill.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = summaryTone.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmSand,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (summaryState.summaryText.isNotBlank()) {
                        IconButton(
                            onClick = { onReadAloud(summaryState.summaryText) },
                            modifier = Modifier.testTag("read_ai_summary_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Read AI summary aloud",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !summaryState.isLoading,
                        modifier = Modifier.testTag("refresh_ai_summary_button")
                    ) {
                        if (summaryState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = PixelWarmPeach
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Regenerate AI summary",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            when {
                summaryState.summaryText.isNotBlank() -> {
                    Text(
                        text = summaryState.summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        lineHeight = 20.sp
                    )
                }
                summaryState.isLoading -> {
                    Text(
                        text = "Synthesizing live multi-station conditions into today's briefing...",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
                else -> {
                    Text(
                        text = summaryState.errorMessage ?: "Tap refresh to generate an AI weather briefing for this city.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
fun PixelGroundTruthCheckInCard(
    existingReport: GroundTruthReport?,
    stationConditionTitle: String,
    encryptedMeshEnabled: Boolean = false,
    meshSharingConfig: com.example.data.mesh.MeshSharingConfig = com.example.data.mesh.MeshSharingConfig(),
    isSignedIn: Boolean = false,
    hasCirclePassphrase: Boolean = false,
    regionalMeshSnapshot: RegionalMeshSnapshot? = null,
    onOpenReportSheet: () -> Unit,
    onOpenEncryptedSharingSettings: () -> Unit = {},
    onClearReport: () -> Unit
) {
    val activeMediums = meshSharingConfig.activeMediumBadges(isSignedIn)
    val isLiveE2eeActive = encryptedMeshEnabled && activeMediums.isNotEmpty()
    val zoneShort = meshSharingConfig.zonePrecision.shortLabel
    val areaCount = regionalMeshSnapshot?.totalRecentCount ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ground_truth_checkin_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Signature Google Weather warm peach callout bubble above the report card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PixelWarmPeach,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Text(
                text = if (existingReport == null) {
                    "Submit a report if the weather conditions don't look right."
                } else {
                    "Checked in: ${existingReport.conditionLabel} (${existingReport.tempFeelDelta}) vs station $stationConditionTitle"
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF28180C),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = PixelCardBlack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (existingReport != null) Icons.Filled.CheckCircle else Icons.Filled.CloudQueue,
                            contentDescription = null,
                            tint = if (existingReport != null) PixelWarmPeach else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Report current weather",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        FeatureHelpIconButton(
                            title = "Encrypted Weather Reports",
                            summary = "By default, reports stay strictly private on your phone. You can optionally opt in to End-to-End Encrypted Regional Sharing (AES-256-GCM) or export Account-Free Encrypted Packets.",
                            details = listOf(
                                "Private by default" to "Unless you opt in, nothing leaves your phone — your check-in compares against METAR/model stations and pins your own Radar map.",
                                "Opt-in Multi-Medium E2EE Mesh" to "Encrypts only your chosen fields using AES-256-GCM snapped to your chosen zone ($zoneShort) under a blind HMAC tag — works without a Google account over Open Relay, Reticulum, or Meshtastic LoRa.",
                                "Customizable Data" to "Tap Encrypted Sharing below to change zone size (~1 km to ~25 km), toggle Wind/Visibility fields, or send compact <200B SKYPULSE2 radio packets."
                            ),
                            testTag = "help_ground_truth_reports"
                        )
                    }
                    if (existingReport != null) {
                        TextButton(
                            onClick = onClearReport,
                            modifier = Modifier.testTag("clear_ground_truth_button")
                        ) {
                            Text("Clear", color = PixelWarmPeach)
                        }
                    }
                }

                Text(
                    text = if (existingReport == null) {
                        "Log what you actually see outside to compare against local METAR and model stations."
                    } else {
                        "Recorded ${WeatherFormatters.formatUpdatedClock(existingReport.recordedAtMillis).replace("Updated ", "at ")} • Pinned on your Radar map."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f)
                )

                // Live Decrypted E2EE Area Consensus (when nearby reports or imported packets exist)
                if (regionalMeshSnapshot != null && areaCount > 0) {
                    val summaryLine = regionalMeshSnapshot.conditionBreakdown
                        .take(3)
                        .joinToString(" · ") { (cond, cnt) -> "$cond ($cnt)" }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E2920),
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("e2ee_area_consensus_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EnhancedEncryption,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (regionalMeshSnapshot.isPrivateCircle) {
                                        "Private Circle E2EE ($zoneShort) • $areaCount verified report(s)"
                                    } else {
                                        "Verified E2EE Zone ($zoneShort) • $areaCount report(s)"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF34D399),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            val transportSummary = regionalMeshSnapshot.reports
                                .map { it.sourceTransport }
                                .distinct()
                                .take(3)
                                .joinToString(" · ")
                            Text(
                                text = "Anonymous nearby reports: $summaryLine${if (transportSummary.isNotBlank()) "  ($transportSummary)" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.90f)
                            )
                        }
                    }
                }

                // Privacy & Security Status Pill (tappable -> opens Encrypted Sharing & Security sheet)
                val statusAccent = if (isLiveE2eeActive) Color(0xFF34D399) else PixelWarmPeach
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PixelCardElevated,
                    border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenEncryptedSharingSettings)
                        .testTag("open_encrypted_sharing_card_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiveE2eeActive) Icons.Filled.Shield else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = statusAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isLiveE2eeActive && hasCirclePassphrase ->
                                        "E2EE Active ($zoneShort) • Private Circle • ${activeMediums.joinToString(" + ")}"
                                    isLiveE2eeActive ->
                                        "E2EE Active ($zoneShort) • ${activeMediums.joinToString(" + ")}"
                                    else ->
                                        "Private on-device only • Tap for Opt-In Multi-Medium E2EE Sharing"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = statusAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isLiveE2eeActive) {
                                    "AES-256-GCM • Fields: ${meshSharingConfig.sharedFieldsSummary()} • Tap to customize zone size or Reticulum/Meshtastic mediums"
                                } else {
                                    "Opt in to share over Open Relay, Reticulum, or Meshtastic LoRa with no Google account and customizable zone radius."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                lineHeight = 15.sp
                            )
                        }
                    }
                }

                Button(
                    onClick = onOpenReportSheet,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmSand,
                        contentColor = Color(0xFF28180C)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_ground_truth_sheet_button")
                ) {
                    Text(
                        text = if (existingReport == null) "Submit a report" else "Update my report",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroundTruthReportSheet(
    locationName: String,
    stationConditionTitle: String,
    initialReport: GroundTruthReport?,
    encryptedMeshEnabled: Boolean = false,
    meshSharingConfig: com.example.data.mesh.MeshSharingConfig = com.example.data.mesh.MeshSharingConfig(),
    isSignedIn: Boolean = false,
    hasCirclePassphrase: Boolean = false,
    onOpenEncryptedSharingSettings: () -> Unit = {},
    onSubmit: (conditionLabel: String, tempFeelDelta: String, windEstimate: String?, visibilityEstimate: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val conditions = listOf("Clear", "Rain", "Snow", "Fog", "Wind", "Lightning", "Partly Cloudy", "Overcast")
    val feelOptions = listOf("Feels Cooler", "Spot On", "Feels Warmer")
    val windOptions = listOf("Calm", "Breezy", "Windy", "Gusty")
    val visibilityOptions = listOf("Clear", "Hazy", "Poor", "Dense Fog")

    var selectedCondition by remember { mutableStateOf(initialReport?.conditionLabel ?: conditions.first()) }
    var selectedFeel by remember { mutableStateOf(initialReport?.tempFeelDelta ?: "Spot On") }
    var selectedWind by remember { mutableStateOf(initialReport?.windEstimate ?: "Breezy") }
    var selectedVisibility by remember { mutableStateOf(initialReport?.visibilityEstimate ?: "Clear") }
    val activeMediums = meshSharingConfig.activeMediumBadges(isSignedIn)
    val isE2eeBroadcasting = encryptedMeshEnabled && activeMediums.isNotEmpty()
    val zoneShort = meshSharingConfig.zonePrecision.shortLabel

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 760.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Ground-Truth Check-In • $locationName",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )
            Text(
                text = "Stations currently report: $stationConditionTitle. What are you seeing right now?",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f)
            )

            Text(
                text = "SKY CONDITION",
                style = MaterialTheme.typography.labelMedium,
                color = PixelWarmPeach
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                conditions.forEach { cond ->
                    FilterChip(
                        selected = selectedCondition == cond,
                        onClick = { selectedCondition = cond },
                        label = { Text(cond) },
                        modifier = Modifier.testTag("report_condition_$cond")
                    )
                }
            }

            if (meshSharingConfig.shareTempFeel || !isE2eeBroadcasting) {
                Text(
                    text = "TEMPERATURE ACCURACY",
                    style = MaterialTheme.typography.labelMedium,
                    color = PixelWarmPeach
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    feelOptions.forEach { feel ->
                        FilterChip(
                            selected = selectedFeel == feel,
                            onClick = { selectedFeel = feel },
                            label = { Text(feel) },
                            modifier = Modifier.testTag("report_feel_$feel")
                        )
                    }
                }
            }

            if (meshSharingConfig.shareWindEstimate) {
                Text(
                    text = "WIND INTENSITY (CUSTOM SHARED FIELD)",
                    style = MaterialTheme.typography.labelMedium,
                    color = PixelWarmPeach
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    windOptions.forEach { wind ->
                        FilterChip(
                            selected = selectedWind == wind,
                            onClick = { selectedWind = wind },
                            label = { Text(wind) },
                            modifier = Modifier.testTag("report_wind_$wind")
                        )
                    }
                }
            }

            if (meshSharingConfig.shareVisibilityEstimate) {
                Text(
                    text = "VISIBILITY (CUSTOM SHARED FIELD)",
                    style = MaterialTheme.typography.labelMedium,
                    color = PixelWarmPeach
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibilityOptions.forEach { vis ->
                        FilterChip(
                            selected = selectedVisibility == vis,
                            onClick = { selectedVisibility = vis },
                            label = { Text(vis) },
                            modifier = Modifier.testTag("report_vis_$vis")
                        )
                    }
                }
            }

            val boxAccent = if (isE2eeBroadcasting) Color(0xFF34D399) else PixelWarmPeach
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, boxAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isE2eeBroadcasting) Icons.Filled.EnhancedEncryption else Icons.Filled.Info,
                                contentDescription = null,
                                tint = boxAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isE2eeBroadcasting) {
                                    "E2EE Multi-Medium Sharing ON ($zoneShort)"
                                } else {
                                    "Private On-Device Mode (Sharing OFF)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = boxAccent
                            )
                        }
                        TextButton(
                            onClick = {
                                onDismiss()
                                onOpenEncryptedSharingSettings()
                            },
                            modifier = Modifier.testTag("report_sheet_open_e2ee_settings")
                        ) {
                            Text("Customize", color = boxAccent)
                        }
                    }

                    if (isE2eeBroadcasting) {
                        Text(
                            text = "• Mediums: ${activeMediums.joinToString(" + ")} • Fields: ${meshSharingConfig.sharedFieldsSummary()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f),
                            lineHeight = 17.sp
                        )
                        Text(
                            text = "• AES-256-GCM encrypted & snapped to a $zoneShort grid under a blind HMAC tag${if (hasCirclePassphrase) " (Private Circle Passphrase)" else ""}. Zero GPS or account PII stored.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            lineHeight = 17.sp
                        )
                    } else {
                        Text(
                            text = "• Stored on this device only: Updates your Forecast comparison and places a personal \"You: $selectedCondition\" pin on your Radar map.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.80f),
                            lineHeight = 17.sp
                        )
                        Text(
                            text = "• Tap Customize above to enable account-free sharing over Open Relay, Reticulum, or Meshtastic LoRa with ~1 km to ~25 km zones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onSubmit(
                        selectedCondition,
                        selectedFeel,
                        if (meshSharingConfig.shareWindEstimate) selectedWind else null,
                        if (meshSharingConfig.shareVisibilityEstimate) selectedVisibility else null
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isE2eeBroadcasting) Color(0xFF34D399) else PixelWarmPeach,
                    contentColor = Color(0xFF0A1A14)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("submit_ground_truth_button")
            ) {
                Text(
                    text = if (isE2eeBroadcasting) {
                        "Encrypt & Share ($zoneShort)"
                    } else {
                        "Save Private Ground-Truth Log"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyForecastDetailSheet(
    day: DailyForecastItem,
    dayHourly: List<HourlyForecastItem> = emptyList(),
    locationName: String,
    useFahrenheit: Boolean,
    useMph: Boolean,
    onReadDayAloud: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val useImperial = useMph || useFahrenheit
    val (rainVal, rainUnit) = WeatherFormatters.formatPrecipitationAmount(day.precipitationSumMm, useImperial)
    val condTitle = WeatherFormatters.wmoConditionTitle(day.weatherCode)
    val spokenText = "${day.dayLabel} in $locationName: $condTitle with a high of " +
        "${WeatherFormatters.formatTempWithUnit(day.tempMaxC, useFahrenheit)} and a low of " +
        "${WeatherFormatters.formatTempWithUnit(day.tempMinC, useFahrenheit)}. " +
        "Precipitation chance is ${day.precipProbability} percent with $rainVal $rainUnit expected, " +
        "peak winds up to ${WeatherFormatters.formatWind(day.windMaxKmh, useMph)}, and max UV index ${String.format(Locale.US, "%.1f", day.uvIndexMax)}."

    var selectedHourIdx by remember(day.dateIso, dayHourly.size) {
        val noonIdx = dayHourly.indexOfFirst { it.timeIso.contains("T12:") || it.hourLabel.equals("12p", true) }
        mutableIntStateOf(if (noonIdx >= 0) noonIdx else 0)
    }
    val clampedIdx = if (dayHourly.isNotEmpty()) selectedHourIdx.coerceIn(0, dayHourly.lastIndex) else 0
    val selectedHour = dayHourly.getOrNull(clampedIdx)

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${day.dayLabel} • ${WeatherFormatters.formatShortDate(day.dateIso)}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$condTitle • $locationName",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PixelWarmPeach
                    )
                }
                ExpressiveWeatherGlyph(
                    weatherCode = day.weatherCode,
                    isDay = true,
                    size = 44.dp
                )
            }

            // Hourly breakdown curve + interactive hour selector when multi-day hourly data is available
            if (dayHourly.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_hourly_breakdown_section")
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
                            Text(
                                text = "HOURLY BREAKDOWN (${dayHourly.size}H)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PixelWarmPeach
                            )
                            selectedHour?.let { hr ->
                                Text(
                                    text = "${hr.hourLabel} · ${WeatherFormatters.formatTempWithUnit(hr.temperatureC, useFahrenheit)} · ${hr.precipProbability}% rain",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }

                        // Smooth Canvas temperature curve with rain chance bars
                        DayHourlyCurveCanvas(
                            hours = dayHourly,
                            selectedIndex = clampedIdx,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                        )

                        // Selected hour inspector pill
                        selectedHour?.let { hr ->
                            val (hrRain, hrUnit) = WeatherFormatters.formatPrecipitationAmount(hr.precipitationMm, useImperial)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = WeatherFormatters.wmoConditionTitle(hr.weatherCode),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Wind ${WeatherFormatters.formatWind(hr.windSpeedKmh, useMph)} · Rain $hrRain $hrUnit · UV ${String.format(Locale.US, "%.0f", hr.uvIndex)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }

                        // Tappable hourly chips across the whole day
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(dayHourly, key = { idx, h -> "${h.timeIso}_$idx" }) { idx, hr ->
                                val isSel = idx == clampedIdx
                                val hr24 = hr.timeIso.substringAfter("T", "").take(2).toIntOrNull() ?: 12
                                val hrIsDay = hr24 in 6..19
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSel) PixelWarmTaupeFill else PixelCardElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSel) PixelWarmPeach else Color.White.copy(alpha = 0.08f)
                                    ),
                                    modifier = Modifier
                                        .clickable { selectedHourIdx = idx }
                                        .testTag("day_detail_hour_$idx")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = hr.hourLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSel) PixelWarmPeach else Color.White.copy(alpha = 0.75f),
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                        )
                                        ExpressiveWeatherGlyph(
                                            weatherCode = hr.weatherCode,
                                            isDay = hrIsDay,
                                            size = 20.dp
                                        )
                                        Text(
                                            text = WeatherFormatters.formatTemp(hr.temperatureC, useFahrenheit),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${hr.precipProbability}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = if (hr.precipProbability >= 25) PixelRainBlue else Color.White.copy(alpha = 0.45f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailStatPill("HIGH / LOW", "${WeatherFormatters.formatTemp(day.tempMaxC, useFahrenheit)} / ${WeatherFormatters.formatTemp(day.tempMinC, useFahrenheit)}", Modifier.weight(1f))
                DetailStatPill("PRECIPITATION", "${day.precipProbability}% • $rainVal $rainUnit", Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailStatPill("MAX WIND", WeatherFormatters.formatWind(day.windMaxKmh, useMph), Modifier.weight(1f))
                DetailStatPill("MAX UV INDEX", String.format(Locale.US, "%.1f", day.uvIndexMax), Modifier.weight(1f))
            }

            if (!day.secondaryPrecipBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PixelRainBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, PixelRainBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Brief precipitation note: ${day.secondaryPrecipBadge} — waking hours stay predominantly $condTitle.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PixelRainBlue,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            } else if (day.isTimeAwareRemaining) {
                Text(
                    text = "Time-aware summary: already-passed hours today are excluded.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PixelWarmPeach.copy(alpha = 0.82f)
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = when {
                        day.precipProbability >= 60 -> "High rain likelihood — pack waterproof layers and allow extra commute time."
                        day.uvIndexMax >= 6.0 -> "Strong daytime UV expected — apply SPF 30+ sunscreen and sunglasses around midday."
                        day.windMaxKmh >= 35.0 -> "Gusty winds projected — secure loose outdoor items and expect brisk wind chill."
                        else -> "Relatively settled conditions expected across regional forecast models."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(16.dp)
                )
            }

            Button(
                onClick = { onReadDayAloud(spokenText) },
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelWarmPeach,
                    contentColor = Color(0xFF28180C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("read_day_detail_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Read ${day.dayLabel} Forecast Aloud", fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun DayHourlyCurveCanvas(
    hours: List<HourlyForecastItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (hours.isEmpty()) return@Canvas
        val padH = 10.dp.toPx()
        val padTop = 10.dp.toPx()
        val padBottom = 10.dp.toPx()
        val w = (size.width - padH * 2).coerceAtLeast(10f)
        val h = (size.height - padTop - padBottom).coerceAtLeast(10f)

        val minT = hours.minOf { it.temperatureC }
        val maxT = hours.maxOf { it.temperatureC }
        val spanT = (maxT - minT).coerceAtLeast(1.5)
        val count = hours.size
        val stepX = if (count > 1) w / (count - 1) else 0f

        // Subtle precipitation probability bars along the bottom
        val barW = (w / count.coerceAtLeast(1) * 0.45f).coerceIn(3.dp.toPx(), 10.dp.toPx())
        hours.forEachIndexed { idx, hr ->
            if (hr.precipProbability >= 10) {
                val x = padH + idx * stepX
                val barH = h * (hr.precipProbability / 100f) * 0.42f
                drawRoundRect(
                    color = PixelRainBlue.copy(alpha = 0.28f),
                    topLeft = Offset(x - barW / 2f, padTop + h - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
        }

        val pts = hours.mapIndexed { idx, hr ->
            val x = padH + idx * stepX
            val norm = ((hr.temperatureC - minT) / spanT).toFloat().coerceIn(0f, 1f)
            val y = padTop + h * (1f - norm)
            Offset(x, y)
        }

        if (pts.size >= 2) {
            val linePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(pts.last().x, padTop + h)
                lineTo(pts.first().x, padTop + h)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(PixelWarmPeach.copy(alpha = 0.28f), Color.Transparent),
                    startY = padTop,
                    endY = padTop + h
                )
            )
            drawPath(
                path = linePath,
                color = PixelWarmPeach,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        val selPt = pts.getOrNull(selectedIndex.coerceIn(0, pts.lastIndex))
        if (selPt != null) {
            drawLine(
                color = PixelWarmPeach.copy(alpha = 0.35f),
                start = Offset(selPt.x, padTop),
                end = Offset(selPt.x, padTop + h),
                strokeWidth = 1.dp.toPx()
            )
            drawCircle(color = PixelCardBlack, radius = 6.5.dp.toPx(), center = selPt)
            drawCircle(color = PixelWarmPeach, radius = 4.5.dp.toPx(), center = selPt)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BentoMetricDetailSheet(
    metricType: BentoMetricDetailType,
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    useMph: Boolean,
    onDismiss: () -> Unit
) {
    val c = bundle.consensus
    val useImperial = useMph || useFahrenheit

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
            Text(
                text = metricType.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )

            when (metricType) {
                BentoMetricDetailType.PRECIPITATION -> {
                    val todayMm = bundle.daily.firstOrNull()?.precipitationSumMm ?: c.precipitationMm
                    val (rainVal, rainUnit) = WeatherFormatters.formatPrecipitationAmount(todayMm, useImperial)
                    DetailStatPill("TODAY'S TOTAL", "$rainVal $rainUnit", Modifier.fillMaxWidth())
                }

                BentoMetricDetailType.AIR_QUALITY, BentoMetricDetailType.POLLEN -> {
                    AirQualityPollenUvCard(
                        airQuality = bundle.airQuality,
                        fallbackUvIndex = c.uvIndex
                    )
                }

                BentoMetricDetailType.SUNRISE_SUNSET -> {
                    bundle.daylight?.let { solar ->
                        DaylightSolarArcCard(daylight = solar)
                    } ?: Text(
                        text = "Solar telemetry unavailable for this coordinate.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MoonAstronomySection(
                        daylight = bundle.daylight,
                        nowMillis = bundle.fetchedAtMillis,
                        cloudCoverPercent = c.cloudCoverPercent,
                        visibilityKm = c.visibilityKm,
                        compact = false,
                        showDetails = true
                    )
                }

                BentoMetricDetailType.WIND -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        DetailStatPill("SUSTAINED", WeatherFormatters.formatWind(c.windSpeedKmh, useMph), Modifier.weight(1f))
                        DetailStatPill("PEAK GUSTS", WeatherFormatters.formatWind(c.windGustKmh, useMph), Modifier.weight(1f))
                    }
                    DetailStatPill(
                        "WIND DIRECTION",
                        "From ${WeatherFormatters.windCardinal(c.windDirectionDeg)} (${c.windDirectionDeg}°)",
                        Modifier.fillMaxWidth()
                    )
                    Surface(shape = RoundedCornerShape(20.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Station Wind Readings", style = MaterialTheme.typography.labelLarge, color = PixelWarmPeach)
                            bundle.stations.filter { it.windSpeedKmh != null }.take(5).forEach { st ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(st.stationName, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                                    Text(
                                        WeatherFormatters.formatWind(st.windSpeedKmh ?: 0.0, useMph),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                BentoMetricDetailType.UV -> {
                    val uv = bundle.airQuality?.uvIndex ?: c.uvIndex
                    val clearSkyUv = bundle.airQuality?.uvIndexClearSky
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        DetailStatPill("CURRENT UV", String.format(Locale.US, "%.1f", uv), Modifier.weight(1f))
                        DetailStatPill("CLEAR-SKY UV", clearSkyUv?.let { String.format(Locale.US, "%.1f", it) } ?: "--", Modifier.weight(1f))
                    }
                    Surface(shape = RoundedCornerShape(20.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = when {
                                uv < 3.0 -> "Low UV risk right now. Safe for extended outdoor activity with minimal sun protection."
                                uv < 6.0 -> "Moderate UV exposure. Wear sunglasses and SPF 30+ sunscreen if outdoors for more than 30 minutes."
                                uv < 8.0 -> "High UV exposure. Seek shade between 11 AM and 3 PM and apply broad-spectrum SPF 50."
                                else -> "Very High to Extreme UV. Unprotected skin can burn rapidly — limit direct midday exposure."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                BentoMetricDetailType.VISIBILITY -> {
                    val (vVal, vUnit) = WeatherFormatters.formatVisibility(c.visibilityKm, useImperial)
                    DetailStatPill("HORIZONTAL VISIBILITY", "$vVal $vUnit", Modifier.fillMaxWidth())
                    Surface(shape = RoundedCornerShape(20.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = when {
                                c.visibilityKm >= 12.0 -> "Crystal clear atmospheric visibility across local METAR observation corridors."
                                c.visibilityKm >= 5.0 -> "Good general visibility with light haze or distant cloud mist."
                                else -> "Reduced visibility due to fog, mist, smoke, or active precipitation — drive cautiously."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                BentoMetricDetailType.HUMIDITY -> {
                    val dewC = c.dewPointC
                    val comfort = when {
                        dewC < 10.0 -> "Crisp & Dry"
                        dewC < 16.0 -> "Comfortable"
                        dewC < 20.0 -> "Noticeably Humid"
                        else -> "Muggy & Sticky"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        DetailStatPill("RELATIVE HUMIDITY", "${c.humidityPercent}%", Modifier.weight(1f))
                        DetailStatPill("DEW POINT", WeatherFormatters.formatTempWithUnit(dewC, useFahrenheit), Modifier.weight(1f))
                    }
                    DetailStatPill("COMFORT LEVEL", comfort, Modifier.fillMaxWidth())
                }

                BentoMetricDetailType.PRESSURE -> {
                    val (inHgVal, _) = WeatherFormatters.formatPressure(c.pressureHpa, useImperial = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        DetailStatPill("IMPERIAL", "$inHgVal inHg", Modifier.weight(1f))
                        DetailStatPill("METRIC", "${c.pressureHpa.roundToInt()} hPa", Modifier.weight(1f))
                    }
                    Surface(shape = RoundedCornerShape(20.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = when {
                                c.pressureHpa < 1005.0 -> "Low barometric pressure system — typically associated with storm fronts, clouds, and precipitation."
                                c.pressureHpa > 1020.0 -> "High-pressure ridge — generally brings calmer winds, drier air, and clearer skies."
                                else -> "Near standard sea-level pressure (1013 hPa / 29.92 inHg) indicating transitional or steady conditions."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                BentoMetricDetailType.CLOUD_GUSTS -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        DetailStatPill("SKY CLOUD COVER", "${c.cloudCoverPercent}%", Modifier.weight(1f))
                        DetailStatPill("WIND GUSTS", WeatherFormatters.formatWind(c.windGustKmh, useMph), Modifier.weight(1f))
                    }
                    Surface(shape = RoundedCornerShape(20.dp), color = PixelCardBlack, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Cloud opacity is currently ${c.cloudCoverPercent}% (${c.conditionTitle}). Sustained winds are ${WeatherFormatters.formatWind(c.windSpeedKmh, useMph)} with gusts reaching ${WeatherFormatters.formatWind(c.windGustKmh, useMph)}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun DetailStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, PixelWarmTaupeFill.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PixelWarmPeach
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}
