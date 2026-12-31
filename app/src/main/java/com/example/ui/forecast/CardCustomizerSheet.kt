package com.example.ui.forecast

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.weather.CardAccentStyle
import com.example.data.weather.CardVisibilityMode
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.SmartCardEvaluation
import com.example.data.weather.SmartCardVisibilityConfig
import com.example.data.weather.SmartCardVisibilityEngine
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill

/**
 * Per-card customization bottom sheet giving every modular Forecast card its own
 * visibility, ordering, label, density, accent frame, detail toggle, item count (where relevant),
 * and quick jump to its dedicated feature sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardCustomizerSheet(
    cardId: ForecastCardId,
    config: ForecastLayoutConfig,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean,
    quickActionLabel: String? = null,
    onQuickAction: (() -> Unit)? = null,
    smartVisibilityConfig: SmartCardVisibilityConfig? = null,
    smartEvaluation: SmartCardEvaluation? = null,
    onUpdateSmartVisibilityConfig: ((SmartCardVisibilityConfig) -> Unit)? = null,
    onOpenSmartRules: (() -> Unit)? = null,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onUpdateConfig: (ForecastLayoutConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val normalized = config.normalized()
    val options = normalized.optionsFor(cardId)
    val isVisible = cardId !in normalized.hidden
    var labelDraft by remember(cardId, options.customLabel) {
        mutableStateOf(options.customLabel)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PixelCardElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = cardId.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = cardId.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
                TextButton(
                    onClick = {
                        labelDraft = ""
                        onUpdateConfig(normalized.resetCardOptions(cardId))
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("card_customizer_reset_${cardId.name}")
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

            // Visibility + Position card
            Surface(
                shape = RoundedCornerShape(20.dp),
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
                            Text(
                                text = "Show on Forecast",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isVisible) "Currently visible on your home screen" else "Hidden from home screen",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                        Switch(
                            checked = isVisible,
                            enabled = !isVisible || canRemove,
                            onCheckedChange = {
                                onUpdateConfig(normalized.toggleVisibility(cardId))
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A120A),
                                checkedTrackColor = PixelWarmPeach
                            ),
                            modifier = Modifier.testTag("card_customizer_visibility_${cardId.name}")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PixelCardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (canMoveUp) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(enabled = canMoveUp, onClick = onMoveUp)
                                .testTag("card_customizer_up_${cardId.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = null,
                                    tint = if (canMoveUp) Color.White else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Move Up",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (canMoveUp) Color.White else Color.White.copy(alpha = 0.28f)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PixelCardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (canMoveDown) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(enabled = canMoveDown, onClick = onMoveDown)
                                .testTag("card_customizer_down_${cardId.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (canMoveDown) Color.White else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Move Down",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (canMoveDown) Color.White else Color.White.copy(alpha = 0.28f)
                                )
                            }
                        }
                    }
                }
            }

            // Smart contextual visibility rule for condition-aware cards
            if (smartVisibilityConfig != null &&
                onUpdateSmartVisibilityConfig != null &&
                SmartCardVisibilityEngine.isEligible(cardId)
            ) {
                val smartNorm = smartVisibilityConfig.normalized()
                val currentMode = smartNorm.modeFor(cardId)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(
                        1.dp,
                        if (smartNorm.masterEnabled && currentMode == CardVisibilityMode.SMART) {
                            PixelWarmPeach.copy(alpha = 0.42f)
                        } else {
                            Color.White.copy(alpha = 0.10f)
                        }
                    ),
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
                                Text(
                                    text = "Smart Visibility",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium
                                )
                                val subtitleText = when {
                                    !smartNorm.masterEnabled -> "Smart mode is paused globally in Settings"
                                    currentMode == CardVisibilityMode.ALWAYS -> "Stays visible regardless of weather"
                                    smartEvaluation != null -> smartEvaluation.reason
                                    else -> "Appears only when weather triggers it"
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (smartNorm.masterEnabled && currentMode == CardVisibilityMode.SMART) {
                                        PixelWarmPeach
                                    } else {
                                        Color.White.copy(alpha = 0.65f)
                                    }
                                )
                            }
                            if (onOpenSmartRules != null) {
                                TextButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenSmartRules()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("card_customizer_tune_smart_${cardId.name}")
                                ) {
                                    Text("Rules", color = PixelWarmPeach)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CardVisibilityMode.entries.forEach { option ->
                                val selected = currentMode == option
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) PixelWarmTaupeFill else PixelCardElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            val updated = smartNorm
                                                .copy(masterEnabled = if (option == CardVisibilityMode.SMART) true else smartNorm.masterEnabled)
                                                .withMode(cardId, option)
                                            onUpdateSmartVisibilityConfig(updated)
                                        }
                                        .testTag("card_customizer_smart_mode_${option.name}_${cardId.name}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) PixelWarmPeach else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Custom optional label
            OutlinedTextField(
                value = labelDraft,
                onValueChange = { raw ->
                    val cleaned = raw.replace(Regex("[\\r\\n\\t]+"), " ").take(32)
                    labelDraft = cleaned
                    onUpdateConfig(
                        normalized.updateCardOptions(cardId, options.copy(customLabel = cleaned))
                    )
                },
                label = { Text("Custom card label (optional)") },
                placeholder = { Text("e.g., Morning Check, Storm Watch") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PixelWarmPeach,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.20f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = PixelWarmPeach,
                    unfocusedLabelColor = Color.White.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_customizer_label_${cardId.name}")
            )

            // Density selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Card Density",
                    style = MaterialTheme.typography.labelLarge,
                    color = PixelWarmPeach,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(false to "Standard", true to "Compact").forEach { (compactVal, title) ->
                        val selected = options.compact == compactVal
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) PixelWarmTaupeFill else PixelCardBlack,
                            border = BorderStroke(
                                1.dp,
                                if (selected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable {
                                    onUpdateConfig(
                                        normalized.updateCardOptions(cardId, options.copy(compact = compactVal))
                                    )
                                }
                                .testTag("card_customizer_density_${if (compactVal) "compact" else "standard"}_${cardId.name}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) PixelWarmPeach else Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Card-specific item limit (Hourly, 10-Day, Bento Tiles, Station Consensus)
            if (cardId.supportsItemLimit && cardId.itemLimitOptions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "How many ${cardId.itemLimitUnit} to show",
                        style = MaterialTheme.typography.labelLarge,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cardId.itemLimitOptions.forEach { limit ->
                            val selected = options.itemLimit == limit
                            val chipLabel = if (limit == 0) "All" else "$limit"
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) PixelWarmTaupeFill else PixelCardBlack,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) PixelWarmPeach else Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        onUpdateConfig(
                                            normalized.updateCardOptions(cardId, options.copy(itemLimit = limit))
                                        )
                                    }
                                    .testTag("card_customizer_limit_${limit}_${cardId.name}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) PixelWarmPeach else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Frame accent style
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Card Frame Accent",
                    style = MaterialTheme.typography.labelLarge,
                    color = PixelWarmPeach,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardAccentStyle.entries.forEach { style ->
                        val selected = options.accentStyle == style
                        val swatchColor = when (style) {
                            CardAccentStyle.DEFAULT -> Color.White.copy(alpha = 0.25f)
                            CardAccentStyle.WARM_PEACH -> PixelWarmPeach
                            CardAccentStyle.RAIN_BLUE -> PixelRainBlue
                            CardAccentStyle.MINIMAL_OUTLINE -> Color.White.copy(alpha = 0.72f)
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) PixelWarmTaupeFill else PixelCardBlack,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) swatchColor else Color.White.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable {
                                    onUpdateConfig(
                                        normalized.updateCardOptions(cardId, options.copy(accentStyle = style))
                                    )
                                }
                                .testTag("card_customizer_accent_${style.name}_${cardId.name}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = style.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Card-specific detail toggle
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PixelCardBlack,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = cardId.detailToggleLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = options.showDetails,
                        onCheckedChange = { checked ->
                            onUpdateConfig(
                                normalized.updateCardOptions(cardId, options.copy(showDetails = checked))
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1A120A),
                            checkedTrackColor = PixelWarmPeach
                        ),
                        modifier = Modifier.testTag("card_customizer_details_${cardId.name}")
                    )
                }
            }

            // Dedicated quick action button for this card's own tool
            if (quickActionLabel != null && onQuickAction != null) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Button(
                    onClick = {
                        onDismiss()
                        onQuickAction()
                    },
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmPeach,
                        contentColor = Color(0xFF28180C)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("card_customizer_action_${cardId.name}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = quickActionLabel,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
