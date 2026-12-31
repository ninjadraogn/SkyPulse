package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.ForecastLayoutPreset
import com.example.data.weather.SkyLabsForecast
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill

@Composable
fun PixelSkyLabsCard(
    labs: SkyLabsForecast,
    onOpenAlertRules: () -> Unit
) {
    val sunsetGradient = Brush.horizontalGradient(
        listOf(
            Color(0xFFFFB74D),
            Color(0xFFFF7043),
            Color(0xFFEC407A)
        )
    )
    val rainbowGradient = Brush.horizontalGradient(
        listOf(
            Color(0xFFFF6B6B),
            Color(0xFFFFD166),
            Color(0xFF06D6A0),
            Color(0xFF4EA8DE),
            Color(0xFF9B5DE5)
        )
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pixel_sky_labs_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    Surface(
                        shape = CircleShape,
                        color = PixelWarmPeach.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WbTwilight,
                            contentDescription = "SkyPulse Labs",
                            tint = PixelWarmPeach,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "SkyPulse Labs",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Sunset glow & rainbow optics",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.62f)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FeatureHelpIconButton(
                        title = "SkyPulse Labs Optics",
                        summary = "Estimates tonight's sunset vibrancy and rainbow chances from live atmospheric telemetry.",
                        details = listOf(
                            "Sunset Glow Score" to "Combines cloud fraction (broken mid/high clouds around 30%–70% catch the richest red/gold light), visibility clarity, and humidity.",
                            "Rainbow Opportunity" to "Looks for nearby showers combined with partial sun breaks at low-to-medium sun angles."
                        ),
                        testTag = "help_sky_labs_button"
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PixelCardElevated,
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onOpenAlertRules)
                            .testTag("sky_labs_alert_rules_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Alert Rules",
                                style = MaterialTheme.typography.labelMedium,
                                color = PixelWarmPeach,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Sunset Quality Tile
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TONIGHT'S SUNSET",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmSand,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = labs.sunset.verdictLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = labs.sunset.goldenHourWindow,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                        Text(
                            text = "${labs.sunset.scorePercent}",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PixelWarmPeach
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.12f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((labs.sunset.scorePercent / 100f).coerceIn(0.06f, 1f))
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(sunsetGradient)
                        )
                    }

                    Text(
                        text = labs.sunset.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }

            // Rainbow Likelihood Tile
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFF7AD7F0),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "RAINBOW OPPORTUNITY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF7AD7F0),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = labs.rainbow.verdictLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "${labs.rainbow.probabilityPercent}%",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.12f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((labs.rainbow.probabilityPercent / 100f).coerceIn(0.05f, 1f))
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(rainbowGradient)
                        )
                    }

                    Text(
                        text = labs.rainbow.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastLayoutCustomizerSheet(
    config: ForecastLayoutConfig,
    aiSummaryActive: Boolean = false,
    onUpdateConfig: (ForecastLayoutConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val normalized = config.normalized()
    val editableOrder = remember(normalized, aiSummaryActive) {
        if (aiSummaryActive) normalized.order else normalized.order.filter { it != ForecastCardId.AI_SUMMARY }
    }
    var customizerCardId by remember { mutableStateOf<ForecastCardId?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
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
                    Icon(
                        imageVector = Icons.Filled.DashboardCustomize,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Customize Forecast Layout",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tip: Press & hold any card on the Forecast screen to move or remove it directly",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                }
                TextButton(
                    onClick = { onUpdateConfig(ForecastLayoutConfig()) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("layout_reset_default_button")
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

            // One-tap layout presets (CARROT-style)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ForecastLayoutPreset.entries.forEach { preset ->
                    val presetConfig = ForecastLayoutConfig.forPreset(preset)
                    val isActive = normalized == presetConfig
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isActive) PixelWarmTaupeFill else PixelCardBlack,
                        border = BorderStroke(
                            1.dp,
                            if (isActive) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onUpdateConfig(presetConfig) }
                            .testTag("layout_preset_${preset.name}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isActive) PixelWarmPeach else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(editableOrder, key = { _, card -> card.name }) { _, card ->
                    val index = normalized.order.indexOf(card)
                    val isVisible = card !in normalized.hidden
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isVisible) PixelCardBlack else PixelCardBlack.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (isVisible) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isVisible) Color.White else Color.White.copy(alpha = 0.45f),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = card.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isVisible) Color.White.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.32f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = { customizerCardId = card },
                                modifier = Modifier.testTag("layout_customize_${card.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = "Customize ${card.label}",
                                    tint = if (normalized.optionsFor(card).isDefault()) {
                                        Color.White.copy(alpha = 0.65f)
                                    } else {
                                        PixelWarmPeach
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            IconButton(
                                onClick = { onUpdateConfig(normalized.moveCard(card, moveUp = true)) },
                                enabled = index > 0,
                                modifier = Modifier.testTag("layout_up_${card.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Move ${card.label} up",
                                    tint = if (index > 0) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { onUpdateConfig(normalized.moveCard(card, moveUp = false)) },
                                enabled = index < normalized.order.lastIndex,
                                modifier = Modifier.testTag("layout_down_${card.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Move ${card.label} down",
                                    tint = if (index < normalized.order.lastIndex) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Switch(
                                checked = isVisible,
                                onCheckedChange = { onUpdateConfig(normalized.toggleVisibility(card)) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF1A120A),
                                    checkedTrackColor = PixelWarmPeach
                                ),
                                modifier = Modifier.testTag("layout_toggle_${card.name}")
                            )
                        }
                    }
                }
            }

            Text(
                text = "Every metric tile and card is now standalone. Long-press and drag any tile directly on your Forecast screen to drop it anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f)
            )
        }
    }

    customizerCardId?.let { cardId ->
        val idx = normalized.order.indexOf(cardId)
        CardCustomizerSheet(
            cardId = cardId,
            config = normalized,
            canMoveUp = idx > 0,
            canMoveDown = idx in 0 until normalized.order.lastIndex,
            canRemove = normalized.visibleCards().size > 1,
            onMoveUp = { onUpdateConfig(normalized.moveCard(cardId, moveUp = true)) },
            onMoveDown = { onUpdateConfig(normalized.moveCard(cardId, moveUp = false)) },
            onUpdateConfig = onUpdateConfig,
            onDismiss = { customizerCardId = null }
        )
    }
}
