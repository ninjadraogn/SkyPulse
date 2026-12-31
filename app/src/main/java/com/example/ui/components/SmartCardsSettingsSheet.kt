package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.CardVisibilityMode
import com.example.data.weather.ForecastCardId
import com.example.data.weather.SkyLabsEngine
import com.example.data.weather.SmartCardEvaluation
import com.example.data.weather.SmartCardThresholds
import com.example.data.weather.SmartCardVisibilityConfig
import com.example.data.weather.SmartCardVisibilityEngine
import com.example.data.weather.SmartVisibilityPreset
import com.example.data.weather.WeatherBundle
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill

/**
 * Full-featured settings sheet letting users choose which weather cards are
 * contextually smart (auto-show when conditions matter, auto-hide when calm)
 * vs. always shown, plus customizable trigger thresholds for each metric.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCardsSettingsSheet(
    config: SmartCardVisibilityConfig,
    activeBundle: WeatherBundle?,
    useMph: Boolean,
    onUpdateConfig: (SmartCardVisibilityConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val normalized = config.normalized()
    val liveEvaluations: Map<ForecastCardId, SmartCardEvaluation> = remember(activeBundle, normalized) {
        if (activeBundle == null) {
            emptyMap()
        } else {
            SmartCardVisibilityEngine.evaluateAll(
                bundle = activeBundle,
                skyLabs = SkyLabsEngine.compute(activeBundle),
                config = normalized
            )
        }
    }
    val smartCount = SmartCardVisibilityConfig.SMART_ELIGIBLE_CARDS.count {
        normalized.modeFor(it) == CardVisibilityMode.SMART
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated,
        sheetMaxWidth = 760.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Smart Contextual Cards",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (normalized.masterEnabled) {
                                "$smartCount card(s) dynamically adapt to live weather"
                            } else {
                                "Paused — all enabled cards stay visible"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
                TextButton(
                    onClick = { onUpdateConfig(SmartCardVisibilityConfig()) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("smart_cards_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", color = PixelWarmPeach)
                }
            }

            // Master switch
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardBlack,
                border = BorderStroke(
                    1.dp,
                    if (normalized.masterEnabled) PixelWarmPeach.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable Smart Auto-Show & Hide",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Cards appear when rain, wind, UV, poor air, or fog approach — and tuck away when calm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = normalized.masterEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateConfig(normalized.copy(masterEnabled = enabled))
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1A120A),
                            checkedTrackColor = PixelWarmPeach
                        ),
                        modifier = Modifier.testTag("smart_cards_master_switch")
                    )
                }
            }

            // Quick Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmartVisibilityPreset.entries.forEach { preset ->
                    val isPresetMatch = when (preset) {
                        SmartVisibilityPreset.SHOW_ALL -> !normalized.masterEnabled
                        SmartVisibilityPreset.BALANCED ->
                            normalized.masterEnabled && normalized.modes == SmartCardVisibilityConfig.DEFAULT_BALANCED_MODES
                        SmartVisibilityPreset.MINIMAL ->
                            normalized.masterEnabled && normalized.modes.values.all { it == CardVisibilityMode.SMART }
                    }
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (isPresetMatch) PixelWarmTaupeFill else PixelCardBlack,
                        border = BorderStroke(
                            1.dp,
                            if (isPresetMatch) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable {
                                onUpdateConfig(SmartCardVisibilityConfig.forPreset(preset))
                            }
                            .testTag("smart_cards_preset_${preset.name}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isPresetMatch) PixelWarmPeach else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Per-card rules & live status list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = SmartCardVisibilityConfig.SMART_ELIGIBLE_CARDS,
                    key = { it.name }
                ) { cardId ->
                    val mode = normalized.modeFor(cardId)
                    val eval = liveEvaluations[cardId]
                    val isSmartActive = normalized.masterEnabled && mode == CardVisibilityMode.SMART
                    val isShowingNow = if (!isSmartActive) true else (eval?.isRelevant ?: true)

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PixelCardBlack,
                        border = BorderStroke(
                            1.dp,
                            if (isSmartActive) PixelWarmPeach.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.09f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cardId.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val statusText = when {
                                        !normalized.masterEnabled -> "Always shown (Smart paused)"
                                        mode == CardVisibilityMode.ALWAYS -> "Always shown"
                                        eval != null -> eval.reason
                                        else -> "Auto-adapts to weather"
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isShowingNow) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                            contentDescription = null,
                                            tint = when {
                                                !isSmartActive -> Color.White.copy(alpha = 0.56f)
                                                isShowingNow -> Color(0xFF34D399)
                                                else -> PixelWarmPeach.copy(alpha = 0.85f)
                                            },
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = when {
                                                !isSmartActive -> Color.White.copy(alpha = 0.62f)
                                                isShowingNow -> Color(0xFF34D399)
                                                else -> PixelWarmPeach.copy(alpha = 0.88f)
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Compact 2-choice Always / Smart segmented toggle
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CardVisibilityMode.entries.forEach { option ->
                                        val selected = mode == option
                                        Surface(
                                            shape = RoundedCornerShape(100.dp),
                                            color = if (selected) {
                                                if (option == CardVisibilityMode.SMART) PixelWarmPeach else PixelWarmTaupeFill
                                            } else {
                                                PixelCardElevated
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clickable(enabled = normalized.masterEnabled) {
                                                    onUpdateConfig(normalized.withMode(cardId, option))
                                                }
                                                .testTag("smart_rule_${cardId.name}_${option.name}")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = option.shortLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = when {
                                                        !normalized.masterEnabled -> Color.White.copy(alpha = 0.35f)
                                                        selected && option == CardVisibilityMode.SMART -> Color(0xFF28180C)
                                                        selected -> PixelWarmPeach
                                                        else -> Color.White.copy(alpha = 0.80f)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Customizable trigger threshold chips when Smart mode is enabled
                            if (isSmartActive) {
                                ThresholdChipEditorForCard(
                                    cardId = cardId,
                                    thresholds = normalized.thresholds,
                                    useMph = useMph,
                                    onUpdateThresholds = { updater ->
                                        onUpdateConfig(normalized.withThresholds(updater))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThresholdChipEditorForCard(
    cardId: ForecastCardId,
    thresholds: SmartCardThresholds,
    useMph: Boolean,
    onUpdateThresholds: ((SmartCardThresholds) -> SmartCardThresholds) -> Unit
) {
    when (cardId) {
        ForecastCardId.MINUTECAST,
        ForecastCardId.PRECIP_TILE,
        ForecastCardId.WEATHER_MAP -> ThresholdRow(
            label = "Show when rain chance ≥",
            options = listOf(15, 25, 40, 60),
            selected = thresholds.rainChancePercent,
            formatOption = { "$it%" },
            testTagPrefix = "threshold_rain_${cardId.name}",
            onSelect = { value -> onUpdateThresholds { it.copy(rainChancePercent = value) } }
        )

        ForecastCardId.WIND_TILE -> ThresholdRow(
            label = "Show when wind ≥",
            options = listOf(8, 12, 18, 25),
            selected = thresholds.windMph,
            formatOption = { mph ->
                if (useMph) "$mph mph" else "${(mph * 1.60934).toInt()} km/h"
            },
            testTagPrefix = "threshold_wind",
            onSelect = { value -> onUpdateThresholds { it.copy(windMph = value) } }
        )

        ForecastCardId.CLOUD_GUSTS_TILE -> ThresholdRow(
            label = "Show when cloud cover ≥",
            options = listOf(40, 60, 75, 90),
            selected = thresholds.cloudCoverPercent,
            formatOption = { "$it%" },
            testTagPrefix = "threshold_cloud",
            onSelect = { value -> onUpdateThresholds { it.copy(cloudCoverPercent = value) } }
        )

        ForecastCardId.UV_TILE -> ThresholdRow(
            label = "Show when UV ≥",
            options = listOf(2, 3, 5, 7),
            selected = thresholds.uvIndex,
            formatOption = { "UV $it" },
            testTagPrefix = "threshold_uv",
            onSelect = { value -> onUpdateThresholds { it.copy(uvIndex = value) } }
        )

        ForecastCardId.AIR_QUALITY_TILE -> ThresholdRow(
            label = "Show when AQI ≥",
            options = listOf(35, 51, 75, 101),
            selected = thresholds.aqiThreshold,
            formatOption = { "$it" },
            testTagPrefix = "threshold_aqi",
            onSelect = { value -> onUpdateThresholds { it.copy(aqiThreshold = value) } }
        )

        ForecastCardId.VISIBILITY_TILE -> ThresholdRow(
            label = "Show when visibility ≤",
            options = listOf(3, 6, 9, 12),
            selected = thresholds.visibilityMiles,
            formatOption = { mi ->
                if (useMph) "$mi mi" else "${(mi * 1.60934).toInt()} km"
            },
            testTagPrefix = "threshold_visibility",
            onSelect = { value -> onUpdateThresholds { it.copy(visibilityMiles = value) } }
        )

        ForecastCardId.HUMIDITY_TILE -> ThresholdRow(
            label = "Show when humidity ≥",
            options = listOf(60, 70, 80, 90),
            selected = thresholds.humidityPercent,
            formatOption = { "$it%" },
            testTagPrefix = "threshold_humidity",
            onSelect = { value -> onUpdateThresholds { it.copy(humidityPercent = value) } }
        )

        ForecastCardId.PRESSURE_TILE -> ThresholdRow(
            label = "Show on pressure swing ≥",
            options = listOf(5, 8, 12, 16),
            selected = thresholds.pressureDeviationHpa,
            formatOption = { "$it hPa" },
            testTagPrefix = "threshold_pressure",
            onSelect = { value -> onUpdateThresholds { it.copy(pressureDeviationHpa = value) } }
        )

        ForecastCardId.POLLEN_CARD -> ThresholdRow(
            label = "Show when pollen level ≥",
            options = listOf(1, 2, 3),
            selected = thresholds.pollenLevel,
            formatOption = { lvl -> "$lvl/4" },
            testTagPrefix = "threshold_pollen",
            onSelect = { value -> onUpdateThresholds { it.copy(pollenLevel = value) } }
        )

        ForecastCardId.SKY_LABS -> ThresholdRow(
            label = "Show when sunset score ≥",
            options = listOf(45, 55, 70, 85),
            selected = thresholds.skyLabsScore,
            formatOption = { "$it%" },
            testTagPrefix = "threshold_skylabs",
            onSelect = { value -> onUpdateThresholds { it.copy(skyLabsScore = value) } }
        )

        else -> {
            val triggerCopy = when (cardId) {
                ForecastCardId.SUN_MOON_TILE, ForecastCardId.MOON_ASTRONOMY ->
                    "Appears near sunrise/sunset or on clear moonlit nights."
                ForecastCardId.CONSENSUS_TILE ->
                    "Appears automatically when weather models disagree (<88% match)."
                else -> null
            }
            if (triggerCopy != null) {
                Text(
                    text = triggerCopy,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.60f)
                )
            }
        }
    }
}

@Composable
private fun ThresholdRow(
    label: String,
    options: List<Int>,
    selected: Int,
    formatOption: (Int) -> String,
    testTagPrefix: String,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.68f)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { value ->
                val isSelected = value == selected
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) PixelWarmTaupeFill else PixelCardElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.12f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { onSelect(value) }
                        .testTag("${testTagPrefix}_$value")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatOption(value),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
