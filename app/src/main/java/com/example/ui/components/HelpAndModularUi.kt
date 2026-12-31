package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.weather.BentoTileId
import com.example.data.weather.CardAccentStyle
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastCardOptions
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.ForecastLayoutPreset
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill

val LocalShowHelpIcons = compositionLocalOf { true }

/**
 * Accessible 48dp help icon button that opens a concise plain-English guide dialog
 * for technical meteorological features (model spread, station weights, NEXRAD velocity, etc.).
 */
@Composable
fun FeatureHelpIconButton(
    title: String,
    summary: String,
    details: List<Pair<String, String>> = emptyList(),
    testTag: String,
    tint: Color = Color.White.copy(alpha = 0.72f),
    modifier: Modifier = Modifier
) {
    if (!LocalShowHelpIcons.current) return
    var showDialog by remember { mutableStateOf(false) }

    IconButton(
        onClick = { showDialog = true },
        modifier = modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = "Help: $title",
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = PixelCardElevated,
            titleContentColor = Color.White,
            textContentColor = Color.White.copy(alpha = 0.88f),
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = null,
                    tint = PixelWarmPeach,
                    modifier = Modifier.size(26.dp)
                )
            },
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        lineHeight = 20.sp
                    )
                    if (details.isNotEmpty()) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        details.forEach { (heading, body) ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = heading,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PixelWarmPeach
                                )
                                Text(
                                    text = body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.80f),
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showDialog = false },
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmPeach,
                        contentColor = Color(0xFF28180C)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_dismiss")
                ) {
                    Text("Got it", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

/**
 * Wraps any standalone forecast card or half-width metric tile for Android home-screen style
 * freeform drag-and-drop: long-press anywhere on a tile and drag left/right/up/down to drop it
 * directly onto any other slot. Edit mode shows only clean floating Customize and Remove badges.
 */
@Composable
fun ModularForecastCardWrapper(
    cardId: ForecastCardId,
    isEditMode: Boolean,
    isDragging: Boolean = false,
    dragTranslationX: Float = 0f,
    dragTranslationY: Float = 0f,
    canRemove: Boolean,
    cardOptions: ForecastCardOptions = ForecastCardOptions(),
    detailNote: String? = null,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onCustomize: () -> Unit = {},
    onEnterEditMode: () -> Unit,
    onDragStart: (androidx.compose.ui.geometry.Offset) -> Unit = {},
    onDragDelta: (androidx.compose.ui.geometry.Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentOnEnterEditMode by rememberUpdatedState(onEnterEditMode)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val customBorderColor = when (cardOptions.accentStyle) {
        CardAccentStyle.DEFAULT -> Color.Transparent
        CardAccentStyle.WARM_PEACH -> PixelWarmPeach.copy(alpha = 0.55f)
        CardAccentStyle.RAIN_BLUE -> PixelRainBlue.copy(alpha = 0.55f)
        CardAccentStyle.MINIMAL_OUTLINE -> Color.White.copy(alpha = 0.24f)
    }

    val borderColor by animateColorAsState(
        targetValue = when {
            isDragging -> PixelWarmPeach
            isEditMode -> PixelWarmPeach.copy(alpha = 0.72f)
            else -> customBorderColor
        },
        animationSpec = tween(160),
        label = "modular_card_border"
    )
    val showAccentBorder = cardOptions.accentStyle != CardAccentStyle.DEFAULT

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (cardOptions.compact && !isEditMode && !cardId.isHalfWidthTile) {
                    Modifier.padding(horizontal = 4.dp)
                } else {
                    Modifier
                }
            )
            .zIndex(if (isDragging) 30f else if (isEditMode) 1f else 0f)
            .graphicsLayer {
                translationX = if (isDragging) dragTranslationX else 0f
                translationY = if (isDragging) dragTranslationY else 0f
                scaleX = if (isDragging) 1.05f else if (isEditMode) 0.985f else 1f
                scaleY = if (isDragging) 1.05f else if (isEditMode) 0.985f else 1f
                shadowElevation = if (isDragging) 32f else 0f
            }
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            }
            .pointerInput(cardId, isEditMode) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startLocalOffset ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnEnterEditMode()
                        currentOnDragStart(startLocalOffset)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDragDelta(dragAmount)
                    },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragEnd() }
                )
            }
            .testTag("modular_card_wrapper_${cardId.name}")
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.Transparent,
            border = if (isEditMode || isDragging || showAccentBorder) {
                BorderStroke(
                    width = if (isDragging) 2.2.dp else if (isEditMode) 1.5.dp else 1.dp,
                    color = borderColor
                )
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (cardOptions.compact) 4.dp else 6.dp)
            ) {
                if (cardOptions.customLabel.isNotBlank() && !isEditMode) {
                    Text(
                        text = cardOptions.customLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when (cardOptions.accentStyle) {
                            CardAccentStyle.RAIN_BLUE -> PixelRainBlue
                            CardAccentStyle.MINIMAL_OUTLINE -> Color.White.copy(alpha = 0.72f)
                            else -> PixelWarmPeach
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 16.dp, top = 8.dp)
                            .testTag("card_custom_label_${cardId.name}")
                    )
                }
                content()
                if (cardOptions.showDetails && !detailNote.isNullOrBlank() && !isEditMode && !cardId.isHalfWidthTile) {
                    Text(
                        text = detailNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.56f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = if (cardOptions.compact) 2.dp else 4.dp)
                            .testTag("card_detail_note_${cardId.name}")
                    )
                }
            }
        }

        // Minimal Android home-screen style corner badges in edit mode (zero bulky arrow rows!)
        if (isEditMode && !isDragging) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCustomize,
                    modifier = Modifier.testTag("inline_customize_${cardId.name}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PixelCardElevated.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Customize ${cardId.label}",
                            tint = PixelWarmPeach,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(15.dp)
                        )
                    }
                }
                if (canRemove) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRemove()
                        },
                        modifier = Modifier.testTag("inline_remove_${cardId.name}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = PixelCardElevated.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, PixelCoralAlert.copy(alpha = 0.65f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Hide ${cardId.label}",
                                tint = PixelCoralAlert,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ForecastInlineEditBanner(
    hiddenCount: Int,
    onAddCards: () -> Unit,
    onOpenPresets: () -> Unit,
    onDone: () -> Unit
) {
    BackHandler(enabled = true) { onDone() }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = PixelCardElevated,
        border = BorderStroke(1.2.dp, PixelWarmPeach.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("forecast_inline_edit_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
                        imageVector = Icons.Filled.DashboardCustomize,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(19.dp)
                    )
                    Column {
                        Text(
                            text = "Editing Home Layout",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Hold & drag any tile anywhere on screen · tap gear to customize",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmPeach,
                        contentColor = Color(0xFF28180C)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("inline_edit_done_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onAddCards)
                        .testTag("inline_edit_add_cards_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (hiddenCount > 0) "Add Tiles ($hiddenCount)" else "Manage Tiles",
                            style = MaterialTheme.typography.labelLarge,
                            color = PixelWarmPeach,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onOpenPresets)
                        .testTag("inline_edit_presets_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Presets & Reset",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BentoTileCustomizerSheet(
    config: ForecastLayoutConfig,
    onUpdateConfig: (ForecastLayoutConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val normalized = config.normalized()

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
            Text(
                text = "Customize Bento Metric Tiles",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Reorder or hide individual gauges in your Bento grid.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(normalized.bentoOrder, key = { _, tile -> tile.name }) { index, tile ->
                    val isVisible = tile !in normalized.hiddenBentoTiles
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
                                .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tile.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isVisible) Color.White else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onUpdateConfig(normalized.moveBentoTile(tile, moveUp = true)) },
                                enabled = index > 0,
                                modifier = Modifier.testTag("bento_up_${tile.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Move ${tile.label} up",
                                    tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.25f)
                                )
                            }
                            IconButton(
                                onClick = { onUpdateConfig(normalized.moveBentoTile(tile, moveUp = false)) },
                                enabled = index < normalized.bentoOrder.lastIndex,
                                modifier = Modifier.testTag("bento_down_${tile.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Move ${tile.label} down",
                                    tint = if (index < normalized.bentoOrder.lastIndex) Color.White else Color.White.copy(alpha = 0.25f)
                                )
                            }
                            Switch(
                                checked = isVisible,
                                onCheckedChange = { onUpdateConfig(normalized.toggleBentoTile(tile)) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF1A120A),
                                    checkedTrackColor = PixelWarmPeach
                                ),
                                modifier = Modifier.testTag("bento_toggle_${tile.name}")
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sleek 1-tap Add Cards Drawer so users start with a lean Pixel-clean Forecast home screen
 * and can add pro meteorology cards (Models, Stations, Labs, PWS, Ground-Truth) anytime.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCardsDrawerSheet(
    config: ForecastLayoutConfig,
    onUpdateConfig: (ForecastLayoutConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val normalized = config.normalized()
    val hiddenCards = normalized.order.filter { it in normalized.hidden }
    val visibleCards = normalized.order.filterNot { it in normalized.hidden }
    val haptic = LocalHapticFeedback.current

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add Forecast Cards",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (hiddenCards.isEmpty()) {
                            "All ${ForecastCardId.entries.size} modular cards are active on your home screen."
                        } else {
                            "${hiddenCards.size} additional card(s) ready to add with one tap."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            // Quick Preset Row: Lean Pixel Clean vs Restore All
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateConfig(ForecastLayoutConfig.forPreset(ForecastLayoutPreset.PIXEL_CLEAN))
                        }
                        .testTag("add_cards_lean_preset_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Lean Pixel Default",
                            style = MaterialTheme.typography.labelLarge,
                            color = PixelWarmPeach,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = PixelCardBlack,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateConfig(normalized.copy(hidden = emptySet()))
                        }
                        .testTag("add_cards_show_all_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Show All Cards",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hiddenCards.isNotEmpty()) {
                    item(key = "hdr_available") {
                        Text(
                            text = "AVAILABLE TO ADD",
                            style = MaterialTheme.typography.labelSmall,
                            color = PixelWarmPeach,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(hiddenCards, key = { "add_${it.name}" }) { card ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = PixelCardBlack,
                            border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.30f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = card.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = card.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.68f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onUpdateConfig(normalized.showCard(card))
                                    },
                                    shape = RoundedCornerShape(100.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PixelWarmPeach,
                                        contentColor = Color(0xFF28180C)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("drawer_add_card_${card.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Add ${card.label}",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                item(key = "hdr_active") {
                    Text(
                        text = "ACTIVE ON HOME SCREEN (${visibleCards.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(visibleCards, key = { "active_${it.name}" }) { card ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PixelCardBlack.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = card.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.56f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateConfig(normalized.hideCard(card))
                                },
                                enabled = visibleCards.size > 1,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("drawer_hide_card_${card.name}")
                            ) {
                                Text(
                                    text = "Hide",
                                    color = if (visibleCards.size > 1) PixelCoralAlert else Color.White.copy(alpha = 0.28f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
