package com.example.ui.radar

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Umbrella
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelRainBlue
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private data class PrecipMapFrame(
    val epochMillis: Long,
    val digits: String,
    val meridiem: String,
    val tickLabel: String,
    val isHourTick: Boolean,
    val isFuture: Boolean,
    val tileUrl: (z: Int, x: Int, y: Int) -> String?
)

/**
 * Full-screen minimalist Pixel Weather-style Precipitation Map with:
 * - Minimal "<- Precipitation" top header + "Pro Radar" shortcut + Help icon
 * - Full-bleed dark-teal map with pan/pinch zoom, RainViewer/NEXRAD overlay & coral pin
 * - Floating "Light [gradient] Heavy ^" intensity pill with expandable opacity slider
 * - Warm-espresso bottom playback card with centered hero timestamp, circular Play/Pause,
 *   and smooth ruler-tick dial scrubber with warm-peach center needle.
 */
@Composable
fun PixelPrecipitationMapScreen(
    bundle: WeatherBundle,
    onBack: () -> Unit,
    onOpenProRadar: () -> Unit
) {
    BackHandler(enabled = true) { onBack() }

    val context = LocalContext.current
    val density = LocalDensity.current
    val location = bundle.location
    val isUsLocation = location.latitude in 24.0..50.5 && location.longitude in -126.0..-66.0

    val frames = remember(bundle.radar, isUsLocation) {
        buildPrecipMapFrames(bundle, isUsLocation)
    }

    val initialLiveIdx = remember(frames) {
        val lastPast = frames.indexOfLast { !it.isFuture }
        if (lastPast >= 0) lastPast else 0
    }

    var frameIndex by remember(frames) { mutableIntStateOf(initialLiveIdx) }
    var isPlaying by remember { mutableStateOf(false) }
    var showLegendDrawer by remember { mutableStateOf(false) }
    var radarOpacity by remember { mutableFloatStateOf(0.76f) }

    var mapLat by remember(location) { mutableStateOf(location.latitude) }
    var mapLon by remember(location) { mutableStateOf(location.longitude) }
    var mapZoom by remember { mutableFloatStateOf(7f) }

    // Dedicated RAM-backed Coil loader with crossfade(false) so animated radar playback never flashes blank
    val mapImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.28)
                    .build()
            }
            .crossfade(false)
            .build()
    }

    LaunchedEffect(isPlaying, frames.size) {
        while (isPlaying && frames.size > 1) {
            delay(520L)
            frameIndex = (frameIndex + 1) % frames.size
        }
    }

    val safeIndex = frameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
    val currentFrame = frames.getOrNull(safeIndex)

    // Pre-warm radar frame tiles around current viewport for buttery-smooth scrubbing and looping
    val prewarmZ = mapZoom.roundToInt().coerceIn(4, 11)
    val prewarmNTiles = 1 shl prewarmZ
    val prewarmCenterX = floor(((mapLon + 180.0) / 360.0) * prewarmNTiles).toInt()
    val prewarmLatRad = Math.toRadians(mapLat.coerceIn(-82.0, 82.0))
    val prewarmCenterY = floor((1.0 - ln(tan(prewarmLatRad) + 1.0 / cos(prewarmLatRad)) / PI) / 2.0 * prewarmNTiles).toInt()

    LaunchedEffect(frames, prewarmZ, prewarmCenterX, prewarmCenterY) {
        frames.take(14).forEach { frame ->
            for (dy in -1..1) {
                val ty = prewarmCenterY + dy
                if (ty !in 0 until prewarmNTiles) continue
                for (dx in -1..1) {
                    val tx = ((prewarmCenterX + dx) % prewarmNTiles + prewarmNTiles) % prewarmNTiles
                    val url = frame.tileUrl(prewarmZ, tx, ty) ?: continue
                    mapImageLoader.enqueue(
                        ImageRequest.Builder(context)
                            .data(url)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1D26))
            .testTag("pixel_precip_map_screen")
    ) {
        // 1. Full-bleed interactive precipitation map canvas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val nextZoom = (mapZoom + (zoomChange - 1f) * 1.4f).coerceIn(4f, 11f)
                        val tileScale = 256.0 * 2.0.pow(nextZoom.toDouble())
                        val worldX = ((mapLon + 180.0) / 360.0) * tileScale - pan.x.toDouble()
                        val latRad = Math.toRadians(mapLat.coerceIn(-82.0, 82.0))
                        val worldY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * tileScale - pan.y.toDouble()

                        mapZoom = nextZoom
                        mapLon = ((worldX / tileScale) * 360.0 - 180.0).coerceIn(-179.9, 179.9)
                        val n = PI - 2.0 * PI * (worldY / tileScale)
                        mapLat = Math.toDegrees(atan(sinh(n))).coerceIn(-82.0, 82.0)
                    }
                }
        ) {
            val zInt = mapZoom.roundToInt().coerceIn(4, 11)
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val tileSizePx = 256f * 2f.pow(mapZoom - zInt)
            val tileSizeDp = with(density) { tileSizePx.toDp() }
            val nTiles = 1 shl zInt

            val centerWorldX = ((mapLon + 180.0) / 360.0) * nTiles
            val centerLatRad = Math.toRadians(mapLat.coerceIn(-82.0, 82.0))
            val centerWorldY = (1.0 - ln(tan(centerLatRad) + 1.0 / cos(centerLatRad)) / PI) / 2.0 * nTiles

            val centerTileX = floor(centerWorldX).toInt()
            val centerTileY = floor(centerWorldY).toInt()
            val fracX = (centerWorldX - centerTileX).toFloat()
            val fracY = (centerWorldY - centerTileY).toFloat()

            val colsHalf = (widthPx / tileSizePx / 2f).toInt() + 2
            val rowsHalf = (heightPx / tileSizePx / 2f).toInt() + 2

            for (dy in -rowsHalf..rowsHalf) {
                val ty = centerTileY + dy
                if (ty !in 0 until nTiles) continue
                for (dx in -colsHalf..colsHalf) {
                    val tx = ((centerTileX + dx) % nTiles + nTiles) % nTiles
                    val leftPx = widthPx / 2f + (dx - fracX) * tileSizePx
                    val topPx = heightPx / 2f + (dy - fracY) * tileSizePx

                    val baseUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/$zInt/$ty/$tx"
                    val refUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/$zInt/$ty/$tx"
                    val radarUrl = currentFrame?.tileUrl?.invoke(zInt, tx, ty)

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                            .size(tileSizeDp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(baseUrl)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            imageLoader = mapImageLoader,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!radarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(radarUrl)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .build(),
                                imageLoader = mapImageLoader,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                alpha = radarOpacity,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(refUrl)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            imageLoader = mapImageLoader,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            alpha = 0.85f,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Signature cool teal-ocean atmospheric glaze matching Pixel Weather map
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1A4352).copy(alpha = 0.22f))
            )

            // Coral Location Pin projected onto live coordinates
            val pinWorldX = ((location.longitude + 180.0) / 360.0) * nTiles
            val pinLatRad = Math.toRadians(location.latitude.coerceIn(-82.0, 82.0))
            val pinWorldY = (1.0 - ln(tan(pinLatRad) + 1.0 / cos(pinLatRad)) / PI) / 2.0 * nTiles
            val pinScreenX = widthPx / 2f + ((pinWorldX - centerWorldX) * tileSizePx).toFloat()
            val pinScreenY = heightPx / 2f + ((pinWorldY - centerWorldY) * tileSizePx).toFloat()
            val pinHalfPx = with(density) { 20.dp.toPx() }

            if (pinScreenX in -80f..(widthPx + 80f) && pinScreenY in -80f..(heightPx + 80f)) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pinScreenX - pinHalfPx).roundToInt(),
                                (pinScreenY - pinHalfPx * 1.6f).roundToInt()
                            )
                        }
                        .size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = "${location.name} location marker",
                        tint = PixelCoralAlert,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
        }

        // Top subtle dark scrim for header legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xCC0A1318), Color.Transparent)
                    )
                )
        )

        // 2. Top Bar + Live Storm ETA Callout Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("precip_map_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to forecast",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = "Precipitation",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FeatureHelpIconButton(
                        title = "Precipitation Radar Map",
                        summary = "Drag the timeline dial at the bottom to scrub through live Doppler radar and upcoming precipitation nowcasts.",
                        details = listOf(
                            "Intensity Scale" to "Green marks light rain, yellow/orange is moderate-to-heavy rainfall, and red/purple highlights intense downpours or hail cores.",
                            "Pro Radar" to "Tap Pro Radar for NEXRAD Base Velocity, 24-hour archive loops, storm cell tracks, and dual-pane inspection."
                        ),
                        testTag = "help_precip_map_button",
                        tint = Color.White.copy(alpha = 0.88f)
                    )

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = Color(0xCC1B1611),
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onOpenProRadar)
                            .testTag("precip_map_open_pro_radar_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radar,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Pro Radar",
                                style = MaterialTheme.typography.labelLarge,
                                color = PixelWarmPeach,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            StormEtaCalloutBanner(
                bundle = bundle,
                useImperial = isUsLocation,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        // 3. Bottom Control Stack: Floating Light-Heavy Pill + Warm Espresso Playback Dial Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Quick Recenter FAB
                Surface(
                    shape = CircleShape,
                    color = Color(0xE61A1510),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    IconButton(
                        onClick = {
                            mapLat = location.latitude
                            mapLon = location.longitude
                            mapZoom = 7f
                        },
                        modifier = Modifier.testTag("precip_map_recenter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            contentDescription = "Recenter map on ${location.name}",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Pixel Weather floating "Light [gradient] Heavy ^" pill
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { showLegendDrawer = !showLegendDrawer }
                        .testTag("precip_map_legend_pill")
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xF21B1611),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = "Light",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color(0xFF22C55E),
                                                Color(0xFFFACC15),
                                                Color(0xFFF97316),
                                                Color(0xFFEF4444),
                                                Color(0xFFA855F7)
                                            )
                                        )
                                    )
                            )
                            Text(
                                text = "Heavy",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Icon(
                                imageVector = if (showLegendDrawer) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                                contentDescription = if (showLegendDrawer) "Hide opacity" else "Show opacity",
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Warm Espresso Bottom Scrubber Card (matching video 00:00–00:13)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF1F1A14),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Centered Hero Timestamp + Right Circular Play/Pause Button
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.testTag("precip_map_hero_timestamp")
                        ) {
                            Text(
                                text = currentFrame?.digits ?: "LIVE",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                            val meridiem = currentFrame?.meridiem
                            if (!meridiem.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = meridiem,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (isPlaying) PixelWarmTaupeFill else Color(0xFF2D241B),
                            border = BorderStroke(
                                1.5.dp,
                                if (isPlaying) PixelWarmPeach else PixelWarmPeach.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.align(Alignment.CenterEnd)
                        ) {
                            IconButton(
                                onClick = { isPlaying = !isPlaying },
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("precip_map_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause precipitation loop" else "Play precipitation loop",
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    // Smooth Ruler-Tick Dial Scrubber
                    PrecipRulerTickScrubber(
                        frames = frames,
                        frameIndex = safeIndex,
                        isPlaying = isPlaying,
                        onScrubToFrame = { idx ->
                            isPlaying = false
                            frameIndex = idx
                        }
                    )

                    AnimatedVisibility(
                        visible = showLegendDrawer,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "OPACITY ${(radarOpacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                                modifier = Modifier.width(96.dp)
                            )
                            Slider(
                                value = radarOpacity,
                                onValueChange = { radarOpacity = it },
                                valueRange = 0.25f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = PixelWarmPeach,
                                    activeTrackColor = PixelWarmPeach,
                                    inactiveTrackColor = PixelCardElevated
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("precip_map_opacity_slider")
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class StormEtaVisual(
    val badgeText: String,
    val detailText: String,
    val accentColor: Color,
    val isUrgent: Boolean
)

/**
 * Live Storm ETA & Precipitation Approach Callout computed directly from tracked storm vectors
 * and 15-minute precipitation nowcast telemetry.
 */
@Composable
fun StormEtaCalloutBanner(
    bundle: WeatherBundle,
    useImperial: Boolean,
    modifier: Modifier = Modifier
) {
    val cells = bundle.trackedStormCells
    val overheadCell = cells.firstOrNull { it.arrival.isOverhead }
    val approachingCell = cells
        .filter { it.arrival.willImpactTarget && it.arrival.etaMinutes != null }
        .minByOrNull { it.arrival.etaMinutes ?: Int.MAX_VALUE }
    val nearbyCell = cells.minByOrNull { it.arrival.currentDistanceKm }
    val firstWetNowcast = bundle.precipNowcast.firstOrNull { it.precipitationMmPerHour >= 0.15 }

    fun formatDist(km: Double): String = if (useImperial) {
        "${(km * 0.621371).roundToInt().coerceAtLeast(1)} mi"
    } else {
        "${km.roundToInt().coerceAtLeast(1)} km"
    }

    val visual = when {
        overheadCell != null -> StormEtaVisual(
            badgeText = "OVERHEAD",
            detailText = "${overheadCell.title} moving ${WeatherFormatters.windCardinal(overheadCell.headingTowardDeg)} at ${WeatherFormatters.formatWind(overheadCell.speedKmh, useImperial)}",
            accentColor = PixelCoralAlert,
            isUrgent = true
        )
        approachingCell != null -> StormEtaVisual(
            badgeText = "ETA ~${approachingCell.arrival.etaMinutes} MIN",
            detailText = "${approachingCell.title} · ${formatDist(approachingCell.arrival.currentDistanceKm)} away",
            accentColor = PixelCoralAlert,
            isUrgent = true
        )
        firstWetNowcast != null && firstWetNowcast.offsetMinutes == 0 -> StormEtaVisual(
            badgeText = "RAIN NOW",
            detailText = "${firstWetNowcast.intensityLabel} precipitation currently falling over ${bundle.location.name}",
            accentColor = PixelRainBlue,
            isUrgent = false
        )
        firstWetNowcast != null -> StormEtaVisual(
            badgeText = "ETA ~${firstWetNowcast.offsetMinutes} MIN",
            detailText = "${firstWetNowcast.intensityLabel} rain approaching ${bundle.location.name}",
            accentColor = PixelRainBlue,
            isUrgent = false
        )
        nearbyCell != null -> StormEtaVisual(
            badgeText = "NEARBY CELL",
            detailText = "${nearbyCell.title} passing ${formatDist(nearbyCell.arrival.closestApproachKm)} away",
            accentColor = PixelWarmPeach,
            isUrgent = false
        )
        else -> StormEtaVisual(
            badgeText = "ALL CLEAR",
            detailText = "No approaching storm cells or rain bands detected nearby",
            accentColor = Color(0xFF4ADE80),
            isUrgent = false
        )
    }

    val color = visual.accentColor
    val urgent = visual.isUrgent
    val icon = when {
        urgent -> Icons.Filled.Bolt
        color == PixelRainBlue -> Icons.Filled.Umbrella
        else -> Icons.Filled.CheckCircle
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xEB18130E),
        border = BorderStroke(1.dp, color.copy(alpha = if (urgent) 0.70f else 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("storm_eta_callout_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(17.dp)
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = color.copy(alpha = 0.22f)
            ) {
                Text(
                    text = visual.badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = color,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Text(
                text = visual.detailText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PrecipRulerTickScrubber(
    frames: List<PrecipMapFrame>,
    frameIndex: Int,
    isPlaying: Boolean,
    onScrubToFrame: (Int) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    val tickSpacingPx = with(density) { 18.dp.toPx() }
    var isDragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(frameIndex.toFloat()) }

    val latestFrames by rememberUpdatedState(frames)
    val latestOnScrub by rememberUpdatedState(onScrubToFrame)

    LaunchedEffect(frameIndex, isDragging) {
        if (!isDragging) dragPos = frameIndex.toFloat()
    }

    val animatedPos by animateFloatAsState(
        targetValue = frameIndex.toFloat(),
        animationSpec = tween(durationMillis = if (isPlaying) 420 else 160, easing = FastOutSlowInEasing),
        label = "precip_dial_pos"
    )
    val activePos = if (isDragging) dragPos else animatedPos

    val labelStyle = TextStyle(
        color = Color.White.copy(alpha = 0.72f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .clipToBounds()
            .pointerInput(frames.size) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        dragPos = frameIndex.toFloat()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val count = latestFrames.size
                        if (count <= 1) return@detectHorizontalDragGestures
                        val next = (dragPos - dragAmount / tickSpacingPx).coerceIn(0f, (count - 1).toFloat())
                        val prevIdx = dragPos.roundToInt()
                        val nextIdx = next.roundToInt()
                        dragPos = next
                        if (nextIdx != prevIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnScrub(nextIdx)
                        }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false }
                )
            }
            .pointerInput(frames.size) {
                detectTapGestures { offset ->
                    val count = latestFrames.size
                    if (count <= 1) return@detectTapGestures
                    val centerX = size.width / 2f
                    val idx = (activePos + (offset.x - centerX) / tickSpacingPx)
                        .roundToInt()
                        .coerceIn(0, count - 1)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnScrub(idx)
                }
            }
            .testTag("precip_map_tick_dial")
    ) {
        val cx = size.width / 2f
        val baselineY = 36.dp.toPx()

        frames.forEachIndexed { idx, frame ->
            val x = cx + (idx - activePos) * tickSpacingPx
            if (x < -40f || x > size.width + 40f) return@forEachIndexed
            val dist = abs(idx - activePos)
            val tickHeight = if (frame.isHourTick) 16.dp.toPx() else 9.dp.toPx()
            val alpha = (1f - (abs(x - cx) / (size.width * 0.54f))).coerceIn(0.18f, 0.92f)
            val tickColor = if (dist < 0.45f) Color.Transparent else Color.White.copy(alpha = alpha * 0.65f)

            drawLine(
                color = tickColor,
                start = Offset(x, baselineY - tickHeight),
                end = Offset(x, baselineY),
                strokeWidth = if (frame.isHourTick) 2.2.dp.toPx() else 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )

            if (frame.isHourTick && frame.tickLabel.isNotBlank()) {
                val measured = textMeasurer.measure(frame.tickLabel, style = labelStyle)
                val lx = x - measured.size.width / 2f
                if (lx > -16f && lx + measured.size.width < size.width + 16f) {
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(lx, baselineY + 8.dp.toPx()),
                        alpha = alpha
                    )
                }
            }
        }

        // Tall warm-peach center needle (matching Pixel Weather video)
        drawLine(
            color = PixelWarmPeach,
            start = Offset(cx, 6.dp.toPx()),
            end = Offset(cx, baselineY + 2.dp.toPx()),
            strokeWidth = 3.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun buildPrecipMapFrames(
    bundle: WeatherBundle,
    isUsLocation: Boolean
): List<PrecipMapFrame> {
    val radar = bundle.radar
    val rawFrames = radar?.precipitationTimeline.orEmpty()
    val host = radar?.host.orEmpty()

    if (rawFrames.isNotEmpty() && host.isNotBlank()) {
        return rawFrames.mapIndexed { idx, frame ->
            val ms = frame.timestampEpochSec * 1000L
            val (digits, meridiem) = RadarScrubberMath.splitClockParts(ms)
            val minute = runCatching {
                SimpleDateFormat("m", Locale.US).format(Date(ms)).toInt()
            }.getOrDefault(idx * 10)
            val isHour = minute == 0 || (idx == 0 && rawFrames.size <= 6)
            val tickLabel = if (isHour) {
                runCatching {
                    SimpleDateFormat("h a", Locale.getDefault()).format(Date(ms)).uppercase(Locale.US)
                }.getOrDefault("")
            } else {
                ""
            }
            PrecipMapFrame(
                epochMillis = ms,
                digits = digits,
                meridiem = meridiem,
                tickLabel = tickLabel,
                isHourTick = isHour,
                isFuture = frame.isNowcast,
                tileUrl = { z, x, y -> "$host${frame.path}/256/$z/$x/$y/2/1_1.png" }
            )
        }
    }

    // Fallback to live IEM NEXRAD 5-minute archive frames (past 55 min to live) when RainViewer metadata is unavailable
    val nowMs = System.currentTimeMillis()
    val roundedNow = (nowMs / 600_000L) * 600_000L
    val offsets = listOf(-50, -40, -30, -20, -10, 0)
    return offsets.map { minOff ->
        val ms = roundedNow + minOff * 60_000L
        val (digits, meridiem) = RadarScrubberMath.splitClockParts(ms)
        val minute = runCatching { SimpleDateFormat("m", Locale.US).format(Date(ms)).toInt() }.getOrDefault(0)
        val isHour = minute == 0 || minOff == 0
        val tickLabel = if (isHour) {
            runCatching { SimpleDateFormat("h a", Locale.getDefault()).format(Date(ms)).uppercase(Locale.US) }.getOrDefault("")
        } else {
            ""
        }
        val iemLayer = if (minOff == 0) "nexrad-n0q-900913" else "nexrad-n0q-900913-m${abs(minOff).toString().padStart(2, '0')}m"
        PrecipMapFrame(
            epochMillis = ms,
            digits = digits,
            meridiem = meridiem,
            tickLabel = tickLabel,
            isHourTick = isHour,
            isFuture = false,
            tileUrl = { z, x, y ->
                if (isUsLocation) {
                    "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/$iemLayer/$z/$x/$y.png"
                } else {
                    null
                }
            }
        )
    }
}
