package com.example.ui.radar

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.StationQualityEvaluator
import com.example.data.weather.StationQualityLevel
import com.example.data.weather.StationReading
import com.example.data.weather.StationSourceType
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.WeatherFormatters
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.TelemetryMonoFamily
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Enhanced station pin inspector sheet showing live telemetry, outlier quality assessment,
 * deviation vs consensus, and an inline source weight slider for instant consensus tuning.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarStationInspectorSheet(
    station: StationReading,
    allStations: List<StationReading>,
    consensusTempC: Double?,
    preferences: UserPreferencesDoc,
    stationWeights: StationWeightConfig,
    onUpdateStationWeights: (StationWeightConfig) -> Unit,
    onCenterOnStation: () -> Unit,
    onDismiss: () -> Unit
) {
    val quality = remember(station, allStations) {
        StationQualityEvaluator.evaluateSingle(station, allStations)
    }
    val sourceColor = when (station.sourceType) {
        StationSourceType.PERSONAL_STATION -> Color(0xFF34D399)
        StationSourceType.COMMUNITY_PWS -> Color(0xFF5EEAD4)
        StationSourceType.GROUND_METAR -> PixelWarmPeach
        StationSourceType.NUMERICAL_MODEL -> PixelWarmSand
    }
    val qualityColor = when (quality.qualityLevel) {
        StationQualityLevel.TRUSTED -> Color(0xFF34D399)
        StationQualityLevel.GOOD -> Color(0xFF5EEAD4)
        StationQualityLevel.OUTLIER -> PixelCoralAlert
        StationQualityLevel.LIMITED -> PixelWarmSand
    }
    val sourceLabel = when (station.sourceType) {
        StationSourceType.PERSONAL_STATION -> "Personal Station"
        StationSourceType.COMMUNITY_PWS -> "Community PWS"
        StationSourceType.GROUND_METAR -> "Airport METAR"
        StationSourceType.NUMERICAL_MODEL -> "Weather Model"
    }

    val initialWeight = when (station.sourceType) {
        StationSourceType.COMMUNITY_PWS -> stationWeights.communityWeight
        StationSourceType.GROUND_METAR -> stationWeights.metarWeight
        StationSourceType.PERSONAL_STATION -> stationWeights.personalStationWeight
        StationSourceType.NUMERICAL_MODEL -> stationWeights.ecmwfWeight
    }.toFloat().coerceIn(0f, 3f)
    var sliderWeight by remember(station.stationId, initialWeight) { mutableFloatStateOf(initialWeight) }

    fun applyWeight(value: Float) {
        val rounded = (value * 10f).roundToInt() / 10.0
        val updated = when (station.sourceType) {
            StationSourceType.COMMUNITY_PWS -> stationWeights.copy(communityWeight = rounded)
            StationSourceType.GROUND_METAR -> stationWeights.copy(metarWeight = rounded)
            StationSourceType.PERSONAL_STATION -> stationWeights.copy(personalStationWeight = rounded)
            StationSourceType.NUMERICAL_MODEL -> stationWeights.copy(ecmwfWeight = rounded)
        }
        onUpdateStationWeights(updated)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = sourceColor.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sensors,
                            contentDescription = "$sourceLabel sensor icon",
                            tint = sourceColor,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "${station.stationId} • $sourceLabel",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = TelemetryMonoFamily,
                            color = sourceColor
                        )
                        Text(
                            text = station.stationName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = WeatherFormatters.formatTempWithUnit(station.temperatureC, preferences.useFahrenheit),
                    style = MaterialTheme.typography.headlineMedium,
                    color = PixelWarmSand,
                    fontWeight = FontWeight.Bold
                )
            }

            // Quality + Consensus Delta Banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = qualityColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, qualityColor.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("station_quality_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (quality.qualityLevel == StationQualityLevel.OUTLIER) {
                            Icons.Filled.WarningAmber
                        } else {
                            Icons.Filled.CheckCircle
                        },
                        contentDescription = "Station quality status ${quality.qualityLevel.label}",
                        tint = qualityColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        val deltaText = consensusTempC?.let { cTemp ->
                            " • ${StationQualityEvaluator.formatDelta(station.temperatureC - cTemp, preferences.useFahrenheit)} vs consensus"
                        }.orEmpty()
                        Text(
                            text = "Quality: ${quality.qualityLevel.label}$deltaText",
                            style = MaterialTheme.typography.labelLarge,
                            color = qualityColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = quality.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            Text(
                text = buildString {
                    append(station.conditionLabel)
                    append(" • ")
                    append(station.observedAtLabel)
                    station.distanceKm?.let {
                        append(String.format(Locale.US, " • %.1f km away", it))
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StationMetricPill(
                    icon = Icons.Filled.WaterDrop,
                    label = "HUMIDITY",
                    value = station.humidityPercent?.let { "$it%" } ?: "N/A",
                    modifier = Modifier.weight(1f)
                )
                StationMetricPill(
                    icon = Icons.Filled.Air,
                    label = "WIND",
                    value = station.windSpeedKmh?.let { speed ->
                        val dir = station.windDirectionDeg?.let { "${WeatherFormatters.windCardinal(it)} " }.orEmpty()
                        "$dir${WeatherFormatters.formatWind(speed, preferences.useMph)}"
                    } ?: "Calm / N/A",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StationMetricPill(
                    icon = Icons.Filled.Compress,
                    label = "PRESSURE",
                    value = station.pressureHpa?.let { "${it.roundToInt()} hPa" } ?: "N/A",
                    modifier = Modifier.weight(1f)
                )
                StationMetricPill(
                    icon = Icons.Filled.Thermostat,
                    label = "COORDINATES",
                    value = if (station.latitude != null && station.longitude != null) {
                        String.format(Locale.US, "%.2f°, %.2f°", station.latitude, station.longitude)
                    } else "Regional",
                    modifier = Modifier.weight(1f)
                )
            }

            // Inline Source Weight Slider
            run {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = null,
                                    tint = sourceColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "$sourceLabel Weight",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.1fx", sliderWeight),
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = TelemetryMonoFamily,
                                color = sourceColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = sliderWeight,
                            onValueChange = { sliderWeight = it },
                            onValueChangeFinished = { applyWeight(sliderWeight) },
                            valueRange = 0f..3f,
                            colors = SliderDefaults.colors(
                                thumbColor = sourceColor,
                                activeTrackColor = sourceColor
                            ),
                            modifier = Modifier.testTag("station_inspector_weight_slider")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("station_inspector_close_button")
                ) {
                    Text("Close")
                }
                Button(
                    onClick = {
                        onCenterOnStation()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sourceColor,
                        contentColor = Color(0xFF0A0F14)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("station_inspector_center_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Center Map", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
