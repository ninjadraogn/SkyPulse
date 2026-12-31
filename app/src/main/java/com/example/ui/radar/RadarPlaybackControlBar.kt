package com.example.ui.radar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.example.data.weather.HistoricalLookbackWindow
import com.example.data.weather.HistoricalLoopDirection
import com.example.data.weather.HistoricalLoopRange
import com.example.data.weather.HistoricalRadarEngine
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.RadarStationProduct
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class RadarTimelinePhase(val badge: String) {
    PAST("PAST"),
    LIVE("LIVE"),
    FUTURE("FUTURE")
}

internal data class RadarTimelineFrame(
    val label: String,
    val heroTimeDigits: String,
    val heroTimeMeridiem: String,
    val tickLabel: String,
    val isMajorTick: Boolean,
    val phase: RadarTimelinePhase,
    val isLiveOrNowcast: Boolean,
    val epochMillis: Long = System.currentTimeMillis(),
    val offsetMinutes: Int = 0,
    val tileUrlBuilder: (z: Int, x: Int, y: Int) -> String
)

/**
 * Pure math helpers for the radar tick-dial scrubber so frame stepping, drag scrubbing,
 * and tap-to-inspect behavior are deterministic and unit-tested.
 */
object RadarScrubberMath {
    fun stepFrame(currentIndex: Int, delta: Int, frameCount: Int): Int {
        if (frameCount <= 0) return 0
        return (currentIndex + delta).coerceIn(0, frameCount - 1)
    }

    /**
     * Converts a horizontal drag delta (dragging left advances forward in time, dragging right rewinds,
     * matching a physical sliding ruler under a fixed center needle) into a clamped fractional frame index.
     */
    fun dragPosition(
        currentPosition: Float,
        dragDeltaPx: Float,
        tickSpacingPx: Float,
        frameCount: Int
    ): Float {
        if (frameCount <= 1 || tickSpacingPx <= 0f) return 0f
        val deltaFrames = -dragDeltaPx / tickSpacingPx
        return (currentPosition + deltaFrames).coerceIn(0f, (frameCount - 1).toFloat())
    }

    /**
     * Converts a direct tap X coordinate on the ruler track into the nearest frame index.
     */
    fun frameIndexFromTap(
        tapX: Float,
        trackWidthPx: Float,
        currentPosition: Float,
        tickSpacingPx: Float,
        frameCount: Int
    ): Int {
        if (frameCount <= 1 || tickSpacingPx <= 0f) return 0
        val centerX = trackWidthPx / 2f
        val offsetFrames = (tapX - centerX) / tickSpacingPx
        return (currentPosition + offsetFrames).roundToInt().coerceIn(0, frameCount - 1)
    }

    fun splitClockParts(millis: Long): Pair<String, String> {
        return try {
            val digits = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date(millis))
            val meridiem = SimpleDateFormat("a", Locale.getDefault()).format(Date(millis)).uppercase(Locale.US)
            digits to meridiem
        } catch (_: Exception) {
            "LIVE" to ""
        }
    }

    fun formatShortTickClock(millis: Long): String {
        return try {
            val minute = SimpleDateFormat("m", Locale.US).format(Date(millis)).toIntOrNull() ?: 0
            if (minute == 0) {
                SimpleDateFormat("h a", Locale.getDefault()).format(Date(millis)).uppercase(Locale.US)
            } else {
                SimpleDateFormat("h:mm", Locale.getDefault()).format(Date(millis))
            }
        } catch (_: Exception) {
            ""
        }
    }
}

private val WarmScrubberSurface = Color(0xFF1F1A14)
private val WarmLegendPillBg = Color(0xFF17130F)

@Composable
internal fun RadarLoopPlaybackControlBar(
    frames: List<RadarTimelineFrame>,
    frameIndex: Int,
    isPlaying: Boolean,
    playbackSpeedLabel: String,
    frameDelayMs: Long,
    radarOpacity: Float,
    baseMapLabel: String,
    fieldOverlay: MapFieldOverlay,
    useFahrenheit: Boolean,
    useMph: Boolean,
    activeStationProduct: RadarStationProduct?,
    paletteConfig: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    supportsMultiHourArchive: Boolean = true,
    historicalWindow: HistoricalLookbackWindow = HistoricalLookbackWindow.PAST_1H,
    pastOnlyMode: Boolean = false,
    loopRange: HistoricalLoopRange = HistoricalLoopRange(),
    loopDirection: HistoricalLoopDirection = HistoricalLoopDirection.FORWARD,
    onSelectHistoricalWindow: (HistoricalLookbackWindow) -> Unit = {},
    onTogglePastOnlyMode: () -> Unit = {},
    onSetLoopStart: () -> Unit = {},
    onSetLoopEnd: () -> Unit = {},
    onClearLoopRange: () -> Unit = {},
    onToggleLoopDirection: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSelectFrame: (index: Int, pausePlayback: Boolean) -> Unit,
    onCycleSpeed: () -> Unit,
    onOpacityChange: (Float) -> Unit
) {
    val safeIndex = frameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
    val currentFrame = frames.getOrNull(safeIndex)
    val normRange = remember(loopRange, frames.size) { loopRange.normalized(frames.size) }
    val hasCustomLoopRange = remember(loopRange, frames.size) { loopRange.isCustomRange(frames.size) }
    val liveIndex = remember(frames) {
        val explicitLive = frames.indexOfLast { it.phase == RadarTimelinePhase.LIVE }
        if (explicitLive >= 0) explicitLive else (frames.size - 1).coerceAtLeast(0)
    }
    var showLegendAndOpacityDrawer by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radar_playback_control_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Floating Compact Light -> Heavy Intensity Legend Pill perched above the playback card
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Subtle frame counter & relative offset indicator on left
            Surface(
                shape = RoundedCornerShape(50),
                color = WarmLegendPillBg.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val phase = currentFrame?.phase ?: RadarTimelinePhase.LIVE
                    val phaseColor = when (phase) {
                        RadarTimelinePhase.FUTURE -> Color(0xFF38BDF8)
                        RadarTimelinePhase.LIVE -> PixelWarmPeach
                        RadarTimelinePhase.PAST -> Color(0xFF7DD3FC)
                    }
                    val offsetBadge = HistoricalRadarEngine.formatRelativeOffset(currentFrame?.offsetMinutes ?: 0)
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(phaseColor)
                    )
                    Text(
                        text = "$offsetBadge • ${safeIndex + 1}/${frames.size.coerceAtLeast(1)} • $baseMapLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.86f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Pixel Weather–style floating "Light [gradient] Heavy v" pill
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { showLegendAndOpacityDrawer = !showLegendAndOpacityDrawer }
                    .testTag("radar_legend_drawer_toggle")
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = WarmLegendPillBg.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when {
                                fieldOverlay == MapFieldOverlay.TEMPERATURE -> "Cold"
                                fieldOverlay == MapFieldOverlay.WIND_SPEED -> "Calm"
                                activeStationProduct == RadarStationProduct.BASE_VELOCITY ||
                                    activeStationProduct == RadarStationProduct.STORM_REL_VELOCITY -> "In"
                                else -> "Light"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        val pillStops = remember(fieldOverlay, activeStationProduct, paletteConfig) {
                            val paletteRamp = paletteConfig.radarStopsArgb.map { Color(it) }
                            when {
                                activeStationProduct == RadarStationProduct.BASE_VELOCITY ||
                                    activeStationProduct == RadarStationProduct.STORM_REL_VELOCITY -> listOf(
                                    Color(paletteConfig.velocityInboundArgb),
                                    Color(0xFF94A3B8),
                                    Color(paletteConfig.velocityOutboundArgb)
                                )
                                paletteConfig.requiresTileRemapping -> paletteRamp
                                fieldOverlay == MapFieldOverlay.TEMPERATURE -> listOf(
                                    Color(0xFF38BDF8), Color(0xFF4ADE80), Color(0xFFFACC15), Color(0xFFFB7185)
                                )
                                fieldOverlay == MapFieldOverlay.WIND_SPEED -> listOf(
                                    Color(0xFF38BDF8), Color(0xFF4ADE80), Color(0xFFFACC15), Color(0xFFF97316)
                                )
                                else -> listOf(
                                    Color(0xFF22C55E),
                                    Color(0xFFFACC15),
                                    Color(0xFFF97316),
                                    Color(0xFFEF4444),
                                    Color(0xFFA855F7)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(pillStops))
                        )
                        Text(
                            text = when {
                                fieldOverlay == MapFieldOverlay.TEMPERATURE -> "Hot"
                                fieldOverlay == MapFieldOverlay.WIND_SPEED -> "Gale"
                                activeStationProduct == RadarStationProduct.BASE_VELOCITY ||
                                    activeStationProduct == RadarStationProduct.STORM_REL_VELOCITY -> "Out"
                                else -> "Heavy"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Icon(
                            imageVector = if (showLegendAndOpacityDrawer) {
                                Icons.Filled.KeyboardArrowDown
                            } else {
                                Icons.Filled.KeyboardArrowUp
                            },
                            contentDescription = if (showLegendAndOpacityDrawer) {
                                "Hide radar opacity and detailed scale"
                            } else {
                                "Show radar opacity and detailed scale"
                            },
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Main Warm-Espresso Tactile Radar Playback & Scrubber Card
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = WarmScrubberSurface,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Speed Pill (left) | Hero Clock Timestamp (center) | Circular Play/Pause Button (right)
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    // Left: Playback Speed Toggle (48dp touch target)
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onCycleSpeed)
                            .testTag("radar_speed_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = PixelCardElevated,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Speed,
                                    contentDescription = "Cycle radar loop speed",
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = playbackSpeedLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PixelWarmPeach,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Center: Prominent Hero Timestamp ("10:10 PM") just like Pixel Weather
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.testTag("radar_hero_timestamp")
                    ) {
                        Text(
                            text = currentFrame?.heroTimeDigits ?: "LIVE",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                        val meridiem = currentFrame?.heroTimeMeridiem
                        if (!meridiem.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = meridiem,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White.copy(alpha = 0.86f),
                                modifier = Modifier.padding(bottom = 4.dp),
                                maxLines = 1
                            )
                        }
                    }

                    // Right: Circular Play / Pause Control (52dp touch target)
                    Surface(
                        shape = CircleShape,
                        color = if (isPlaying) PixelWarmTaupeFill else Color(0xFF2D241B),
                        border = BorderStroke(
                            width = 1.5.dp,
                            color = if (isPlaying) PixelWarmPeach else PixelWarmPeach.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        IconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("radar_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause radar loop" else "Play radar loop",
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                // Historical Lookback Archive Window Selector (1H..24H for NEXRAD HD, or Past-Only toggle for Global)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (supportsMultiHourArchive) {
                                    "HISTORICAL ARCHIVE • ${historicalWindow.title.uppercase(Locale.US)}"
                                } else if (pastOnlyMode) {
                                    "HISTORICAL REPLAY • PAST FRAMES ONLY"
                                } else {
                                    "RADAR TIMELINE • PAST + NOWCAST"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.68f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (hasCustomLoopRange && frames.size > 1) {
                            val startBadge = HistoricalRadarEngine.formatRelativeOffset(
                                frames.getOrNull(normRange.startIndex)?.offsetMinutes ?: 0
                            )
                            val endBadge = HistoricalRadarEngine.formatRelativeOffset(
                                frames.getOrNull(normRange.endIndex)?.offsetMinutes ?: 0
                            )
                            Text(
                                text = "A–B: $startBadge → $endBadge",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (supportsMultiHourArchive) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("radar_historical_window_row")
                        ) {
                            items(HistoricalLookbackWindow.entries) { window ->
                                val selected = window == historicalWindow
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectHistoricalWindow(window) },
                                    label = {
                                        Text(
                                            text = window.shortLabel,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    shape = RoundedCornerShape(50),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PixelCardElevated,
                                        labelColor = Color.White.copy(alpha = 0.78f),
                                        selectedContainerColor = PixelWarmTaupeFill,
                                        selectedLabelColor = PixelWarmPeach
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = Color.White.copy(alpha = 0.12f),
                                        selectedBorderColor = PixelWarmPeach.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier.testTag("radar_history_window_${window.shortLabel}")
                                )
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = pastOnlyMode,
                                onClick = onTogglePastOnlyMode,
                                label = { Text(if (pastOnlyMode) "Past Frames Only (Active)" else "Loop Past Frames Only") },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = PixelCardElevated,
                                    labelColor = Color.White.copy(alpha = 0.78f),
                                    selectedContainerColor = PixelWarmTaupeFill,
                                    selectedLabelColor = PixelWarmPeach
                                ),
                                modifier = Modifier.testTag("radar_history_past_only_toggle")
                            )
                        }
                    }
                }

                // Precision Continuous Historical Time-Slider with A-B Loop Range Indicator
                if (frames.size > 1) {
                    val lastIdx = (frames.size - 1).coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Slider(
                            value = safeIndex.toFloat(),
                            onValueChange = { raw ->
                                val idx = raw.roundToInt().coerceIn(0, lastIdx)
                                if (idx != safeIndex) {
                                    onSelectFrame(idx, true)
                                }
                            },
                            valueRange = 0f..lastIdx.toFloat(),
                            steps = (frames.size - 2).coerceAtLeast(0),
                            colors = SliderDefaults.colors(
                                thumbColor = if (currentFrame?.offsetMinutes == 0) PixelWarmPeach else Color(0xFF38BDF8),
                                activeTrackColor = if (currentFrame?.offsetMinutes == 0) PixelWarmPeach else Color(0xFF38BDF8),
                                inactiveTrackColor = PixelCardElevated,
                                activeTickColor = Color.White.copy(alpha = 0.45f),
                                inactiveTickColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("radar_historical_time_slider")
                        )

                        // Visual A-B Loop Window Span Bar + Start/Current/End Labels
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .padding(horizontal = 8.dp)
                        ) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.12f),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                            val startFrac = normRange.startIndex.toFloat() / lastIdx.toFloat()
                            val endFrac = normRange.endIndex.toFloat() / lastIdx.toFloat()
                            val x0 = size.width * startFrac
                            val w = (size.width * (endFrac - startFrac)).coerceAtLeast(6f)
                            drawRoundRect(
                                color = if (hasCustomLoopRange) Color(0xFF38BDF8) else PixelWarmPeach.copy(alpha = 0.55f),
                                topLeft = Offset(x0, 0f),
                                size = Size(w, size.height),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = HistoricalRadarEngine.formatRelativeOffset(frames.first().offsetMinutes),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.58f)
                            )
                            val currentDateLabel = remember(currentFrame?.epochMillis, historicalWindow) {
                                val ms = currentFrame?.epochMillis ?: System.currentTimeMillis()
                                val pattern = if (historicalWindow.totalMinutes >= 720) "MMM d • h:mm a" else "h:mm a"
                                runCatching { SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms)) }.getOrDefault("")
                            }
                            Text(
                                text = "${HistoricalRadarEngine.formatRelativeOffset(currentFrame?.offsetMinutes ?: 0)} • $currentDateLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = if ((currentFrame?.offsetMinutes ?: 0) < 0) Color(0xFF7DD3FC) else PixelWarmPeach,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = HistoricalRadarEngine.formatRelativeOffset(frames.last().offsetMinutes),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.58f)
                            )
                        }
                    }
                }

                // Tactile Ruler-Tick Dial Scrubber (drag to scrub smoothly, tap any tick to inspect)
                RadarTickDialScrubber(
                    frames = frames,
                    frameIndex = safeIndex,
                    isPlaying = isPlaying,
                    frameDelayMs = frameDelayMs,
                    onScrubToFrame = { idx -> onSelectFrame(idx, true) }
                )

                // Historical Storm Analysis A-B Loop Bracket & Bounce Mode Row
                if (frames.size > 2) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("radar_ab_loop_controls_row")
                    ) {
                        item {
                            FilterChip(
                                selected = loopDirection == HistoricalLoopDirection.PING_PONG,
                                onClick = onToggleLoopDirection,
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (loopDirection == HistoricalLoopDirection.PING_PONG) {
                                            Icons.AutoMirrored.Filled.CompareArrows
                                        } else {
                                            Icons.Filled.Repeat
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text(loopDirection.label) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = PixelCardElevated,
                                    labelColor = Color.White.copy(alpha = 0.82f),
                                    selectedContainerColor = Color(0xFF38BDF8).copy(alpha = 0.22f),
                                    selectedLabelColor = Color(0xFF7DD3FC),
                                    selectedLeadingIconColor = Color(0xFF7DD3FC)
                                ),
                                modifier = Modifier.testTag("radar_loop_direction_toggle")
                            )
                        }
                        item {
                            FilterChip(
                                selected = normRange.startIndex > 0,
                                onClick = onSetLoopStart,
                                label = { Text("Set A (${HistoricalRadarEngine.formatRelativeOffset(frames.getOrNull(normRange.startIndex)?.offsetMinutes ?: 0)})") },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = PixelCardElevated,
                                    labelColor = Color.White.copy(alpha = 0.82f),
                                    selectedContainerColor = Color(0xFF38BDF8).copy(alpha = 0.20f),
                                    selectedLabelColor = Color(0xFF7DD3FC)
                                ),
                                modifier = Modifier.testTag("radar_loop_set_a_button")
                            )
                        }
                        item {
                            FilterChip(
                                selected = normRange.endIndex < frames.lastIndex,
                                onClick = onSetLoopEnd,
                                label = { Text("Set B (${HistoricalRadarEngine.formatRelativeOffset(frames.getOrNull(normRange.endIndex)?.offsetMinutes ?: 0)})") },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = PixelCardElevated,
                                    labelColor = Color.White.copy(alpha = 0.82f),
                                    selectedContainerColor = Color(0xFF38BDF8).copy(alpha = 0.20f),
                                    selectedLabelColor = Color(0xFF7DD3FC)
                                ),
                                modifier = Modifier.testTag("radar_loop_set_b_button")
                            )
                        }
                        if (hasCustomLoopRange) {
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = onClearLoopRange,
                                    label = { Text("Reset A–B") },
                                    shape = RoundedCornerShape(50),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PixelWarmTaupeFill,
                                        labelColor = PixelWarmPeach
                                    ),
                                    modifier = Modifier.testTag("radar_loop_clear_ab_button")
                                )
                            }
                        }
                    }
                }

                // Precision Frame-by-Frame Step Controls (Previous | Jump to Live / Status | Next)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val canStepPrev = safeIndex > 0
                    val canStepNext = safeIndex < frames.lastIndex

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (canStepPrev) PixelCardElevated else PixelCardElevated.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (canStepPrev) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f)
                        )
                    ) {
                        IconButton(
                            onClick = {
                                val target = RadarScrubberMath.stepFrame(safeIndex, -1, frames.size)
                                onSelectFrame(target, true)
                            },
                            enabled = canStepPrev,
                            modifier = Modifier.testTag("radar_step_prev_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipPrevious,
                                contentDescription = "Previous radar frame",
                                tint = if (canStepPrev) Color.White else Color.White.copy(alpha = 0.30f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Center status / quick Jump-to-Live pill
                    val isAtLive = safeIndex == liveIndex
                    if (!isAtLive && frames.size > 1) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onSelectFrame(liveIndex, true) }
                                .testTag("radar_jump_live_button")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = PixelWarmPeach.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "Jump to Live",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PixelWarmPeach,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (isPlaying) "Drag dial to scrub frames" else "Paused • Step or drag dial",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.58f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (canStepNext) PixelCardElevated else PixelCardElevated.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (canStepNext) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f)
                        )
                    ) {
                        IconButton(
                            onClick = {
                                val target = RadarScrubberMath.stepFrame(safeIndex, +1, frames.size)
                                onSelectFrame(target, true)
                            },
                            enabled = canStepNext,
                            modifier = Modifier.testTag("radar_step_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = "Next radar frame",
                                tint = if (canStepNext) Color.White else Color.White.copy(alpha = 0.30f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Expandable Radar Opacity & Full Technical Scale Legend Drawer
                AnimatedVisibility(
                    visible = showLegendAndOpacityDrawer,
                    enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "OPACITY ${(radarOpacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.width(96.dp)
                            )
                            Slider(
                                value = radarOpacity,
                                onValueChange = onOpacityChange,
                                valueRange = 0.25f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = PixelWarmPeach,
                                    activeTrackColor = PixelWarmPeach,
                                    inactiveTrackColor = PixelCardElevated
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("radar_opacity_slider")
                            )
                        }
                        RadarFieldLegendBar(
                            mode = fieldOverlay,
                            useFahrenheit = useFahrenheit,
                            useMph = useMph,
                            activeStationProduct = activeStationProduct,
                            palette = paletteConfig
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarTickDialScrubber(
    frames: List<RadarTimelineFrame>,
    frameIndex: Int,
    isPlaying: Boolean,
    frameDelayMs: Long,
    onScrubToFrame: (Int) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    val tickSpacingPx = with(density) { 26.dp.toPx() }
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(frameIndex.toFloat()) }
    val latestFrames by rememberUpdatedState(frames)
    val latestOnScrub by rememberUpdatedState(onScrubToFrame)

    // Keep dragPosition synced whenever external frameIndex updates while user is not dragging
    LaunchedEffect(frameIndex, isDragging) {
        if (!isDragging) {
            dragPosition = frameIndex.toFloat()
        }
    }

    val animDuration = if (isPlaying) {
        (frameDelayMs * 0.65f).roundToInt().coerceIn(160, 420)
    } else {
        160
    }
    val animatedIndex by animateFloatAsState(
        targetValue = frameIndex.toFloat(),
        animationSpec = tween(durationMillis = animDuration, easing = FastOutSlowInEasing),
        label = "radarDialScrubPos"
    )
    val displayPos = if (isDragging) dragPosition else animatedIndex
    val latestDisplayPos by rememberUpdatedState(displayPos)

    val labelStyle = remember {
        TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .semantics {
                contentDescription = "Radar timeline scrubber, frame ${frameIndex + 1} of ${frames.size.coerceAtLeast(1)}"
            }
            .pointerInput(frames.size, tickSpacingPx) {
                if (frames.size <= 1) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        dragPosition = latestDisplayPos.coerceIn(0f, (latestFrames.size - 1).toFloat())
                        latestOnScrub(dragPosition.roundToInt())
                    },
                    onDragEnd = {
                        val snapped = dragPosition.roundToInt().coerceIn(0, (latestFrames.size - 1).coerceAtLeast(0))
                        dragPosition = snapped.toFloat()
                        isDragging = false
                        latestOnScrub(snapped)
                    },
                    onDragCancel = {
                        val snapped = dragPosition.roundToInt().coerceIn(0, (latestFrames.size - 1).coerceAtLeast(0))
                        dragPosition = snapped.toFloat()
                        isDragging = false
                        latestOnScrub(snapped)
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val prevRounded = dragPosition.roundToInt()
                        val updated = RadarScrubberMath.dragPosition(
                            currentPosition = dragPosition,
                            dragDeltaPx = dragAmount,
                            tickSpacingPx = tickSpacingPx,
                            frameCount = latestFrames.size
                        )
                        dragPosition = updated
                        val newRounded = updated.roundToInt()
                        if (newRounded != prevRounded) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnScrub(newRounded)
                        }
                    }
                )
            }
            .pointerInput(frames.size, tickSpacingPx) {
                if (frames.size <= 1) return@pointerInput
                detectTapGestures { offset ->
                    val tappedIdx = RadarScrubberMath.frameIndexFromTap(
                        tapX = offset.x,
                        trackWidthPx = size.width.toFloat(),
                        currentPosition = latestDisplayPos,
                        tickSpacingPx = tickSpacingPx,
                        frameCount = latestFrames.size
                    )
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    dragPosition = tappedIdx.toFloat()
                    latestOnScrub(tappedIdx)
                }
            }
            .testTag("radar_timeline_scrubber")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerX = size.width / 2f
            val tickCenterY = size.height * 0.40f
            val minorHalfH = 9.dp.toPx()
            val majorHalfH = 14.5.dp.toPx()
            val needleHalfH = 19.dp.toPx()
            val labelTopY = size.height * 0.69f

            // Draw scrolling vertical ticks & time labels beneath major ticks
            frames.forEachIndexed { idx, frame ->
                val x = centerX + (idx - displayPos) * tickSpacingPx
                if (x < -36f || x > size.width + 36f) return@forEachIndexed

                val distFromCenter = abs(x - centerX)
                val edgeFade = (1f - (distFromCenter / (size.width * 0.52f))).coerceIn(0.14f, 1f)
                val nearNeedle = abs(idx - displayPos) < 0.35f

                // Skip drawing the background tick directly behind the solid center needle
                if (!nearNeedle) {
                    val baseColor = when (frame.phase) {
                        RadarTimelinePhase.FUTURE -> Color(0xFF7DD3FC)
                        RadarTimelinePhase.LIVE -> PixelWarmPeach
                        RadarTimelinePhase.PAST -> Color.White
                    }
                    val tickHalfH = if (frame.isMajorTick) majorHalfH else minorHalfH
                    val tickAlpha = (if (frame.isMajorTick) 0.72f else 0.40f) * edgeFade
                    drawLine(
                        color = baseColor.copy(alpha = tickAlpha),
                        start = Offset(x, tickCenterY - tickHalfH),
                        end = Offset(x, tickCenterY + tickHalfH),
                        strokeWidth = if (frame.isMajorTick) 2.4.dp.toPx() else 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Subtle dot above the LIVE anchor tick
                if (frame.phase == RadarTimelinePhase.LIVE) {
                    drawCircle(
                        color = PixelWarmPeach.copy(alpha = 0.9f * edgeFade),
                        radius = 2.6.dp.toPx(),
                        center = Offset(x, tickCenterY - needleHalfH - 4.dp.toPx())
                    )
                }

                // Draw crisp clock labels beneath major ticks
                if (frame.isMajorTick && frame.tickLabel.isNotBlank()) {
                    val measured = textMeasurer.measure(
                        text = frame.tickLabel,
                        style = labelStyle.copy(
                            color = if (nearNeedle) {
                                PixelWarmPeach
                            } else {
                                Color.White.copy(alpha = 0.62f * edgeFade)
                            }
                        )
                    )
                    val textX = x - measured.size.width / 2f
                    if (textX >= 4f && textX + measured.size.width <= size.width - 4f) {
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(textX, labelTopY)
                        )
                    }
                }
            }

            // Fixed Warm-Peach Glowing Center Indicator Needle
            val needleWidth = 4.2.dp.toPx()
            drawRoundRect(
                color = PixelWarmPeach.copy(alpha = 0.24f),
                topLeft = Offset(centerX - needleWidth * 1.6f, tickCenterY - needleHalfH - 2.dp.toPx()),
                size = Size(needleWidth * 3.2f, needleHalfH * 2f + 4.dp.toPx()),
                cornerRadius = CornerRadius(needleWidth * 1.6f, needleWidth * 1.6f)
            )
            drawRoundRect(
                color = PixelWarmPeach,
                topLeft = Offset(centerX - needleWidth / 2f, tickCenterY - needleHalfH),
                size = Size(needleWidth, needleHalfH * 2f),
                cornerRadius = CornerRadius(needleWidth / 2f, needleWidth / 2f)
            )
        }
    }
}
