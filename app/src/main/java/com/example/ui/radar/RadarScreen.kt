package com.example.ui.radar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.alerts.RadarLoopStormTrigger
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.GeoLocation
import com.example.data.weather.GroundTruthReport
import com.example.data.weather.HistoricalLookbackWindow
import com.example.data.weather.HistoricalLoopDirection
import com.example.data.weather.HistoricalLoopRange
import com.example.data.weather.HistoricalRadarEngine
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.RadarInspectorEngine
import com.example.data.weather.RadarStationLayerEngine
import com.example.data.weather.RadarStationProduct
import com.example.data.weather.RadarTileRemapMode
import com.example.data.weather.StationReading
import com.example.data.weather.StationSourceType
import com.example.data.weather.StormCellTrend
import com.example.data.weather.TrackedStormCell
import com.example.data.weather.WeatherFormatters
import com.example.ui.WeatherUiState
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

internal enum class RadarSourceMode(val label: String) {
    NEXRAD_HD("NEXRAD HD"),
    RAINVIEWER_GLOBAL("Global Radar"),
    IR_SATELLITE("IR Satellite")
}

internal enum class BaseMapStyle(
    val label: String,
    val tileTemplate: String,
    val labelOverlayTemplate: String? = null
) {
    DARK(
        label = "Dark",
        tileTemplate = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}",
        labelOverlayTemplate = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/{z}/{y}/{x}"
    ),
    STREETS(
        label = "Streets",
        tileTemplate = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"
    ),
    SATELLITE(
        label = "Satellite",
        tileTemplate = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
        labelOverlayTemplate = "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"
    )
}

@Composable
fun RadarScreen(
    weatherState: WeatherUiState,
    activeLocation: GeoLocation,
    preferences: UserPreferencesDoc,
    activeGroundTruthReport: GroundTruthReport? = null,
    encryptedMeshEnabled: Boolean = false,
    meshSharingConfig: com.example.data.mesh.MeshSharingConfig = com.example.data.mesh.MeshSharingConfig(),
    isSignedIn: Boolean = false,
    regionalMeshSnapshot: com.example.data.mesh.RegionalMeshSnapshot? = null,
    radarAlertAudioConfig: RadarStormAlertAudioConfig = RadarStormAlertAudioConfig(),
    radarPaletteConfig: RadarColorPaletteConfig = RadarColorPaletteConfig(),
    stationWeights: com.example.data.weather.StationWeightConfig = com.example.data.weather.StationWeightConfig(),
    onUpdateStationWeights: (com.example.data.weather.StationWeightConfig) -> Unit = {},
    activeRadarLoopTrigger: RadarLoopStormTrigger? = null,
    showRadarAiButton: Boolean = false,
    onRadarLoopFrameActive: (isLoopPlaying: Boolean, isLiveOrNowcastFrame: Boolean) -> Unit = { _, _ -> },
    onDismissRadarLoopAlert: () -> Unit = {},
    onOpenStormAudioSettings: () -> Unit = {},
    onOpenRadarPaletteSettings: () -> Unit = {},
    onOpenEncryptedSharingSettings: () -> Unit = {},
    onSubmitRadarReport: (conditionLabel: String, tempFeelDelta: String) -> Unit = { _, _ -> },
    onClearRadarReport: () -> Unit = {},
    onAskAiAboutRadar: () -> Unit,
    onOpenAlerts: () -> Unit = {}
) {
    val context = LocalContext.current
    val bundle = (weatherState as? WeatherUiState.Success)?.bundle
    val radarMeta = bundle?.radar

    // Dedicated Coil ImageLoader with generous RAM cache for zero-flicker multi-frame & multi-station playback
    val tileImageLoader = remember(context) {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val req = chain.request()
                if (!req.url.isHttps) {
                    throw java.io.IOException("Blocked non-HTTPS radar tile request")
                }
                val hardened = req.newBuilder()
                    .header("User-Agent", "SkyPulseWeatherApp/1.0 (Android Meteorological Radar)")
                    .build()
                chain.proceed(hardened)
            }
            .build()
        ImageLoader.Builder(context)
            .okHttpClient(okHttp)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.32)
                    .build()
            }
            .crossfade(false)
            .build()
    }

    // Default to NEXRAD HD inside North America for crisp official WSR-88D Doppler tiles, else Global Radar
    val isNorthAmerica = activeLocation.latitude in 18.0..62.0 && activeLocation.longitude in -132.0..-60.0
    var radarMode by remember(activeLocation.name) {
        mutableStateOf(if (isNorthAmerica) RadarSourceMode.NEXRAD_HD else RadarSourceMode.RAINVIEWER_GLOBAL)
    }
    var fieldOverlay by remember { mutableStateOf(MapFieldOverlay.NONE) }
    var baseMapStyle by remember { mutableStateOf(BaseMapStyle.DARK) }
    var zoomLevel by remember { mutableIntStateOf(7) }
    var centerLat by remember(activeLocation) { mutableStateOf(activeLocation.latitude) }
    var centerLon by remember(activeLocation) { mutableStateOf(activeLocation.longitude) }
    var pinchScaleAccum by remember { mutableFloatStateOf(1f) }

    // Multi-station WSR-88D Doppler radar layer state
    var selectedRadarStationIds by remember(activeLocation.name) { mutableStateOf<List<String>>(emptyList()) }
    var selectedRadarProduct by remember { mutableStateOf(RadarStationProduct.SUPER_RES_REFLECTIVITY) }
    var showCompositeUnderlay by remember { mutableStateOf(true) }
    var showRadarTowers by remember { mutableStateOf(true) }
    var showMultiStationSheet by remember { mutableStateOf(false) }

    var radarOpacity by remember { mutableFloatStateOf(0.82f) }
    var showAlertPolygons by remember { mutableStateOf(true) }
    var showStormTracks by remember { mutableStateOf(true) }
    var showStationPins by remember { mutableStateOf(true) }
    var showWindFlow by remember { mutableStateOf(true) }
    var showHudRings by remember { mutableStateOf(false) }
    var isExpandedViewport by remember { mutableStateOf(false) }
    var isCleanHudMode by remember { mutableStateOf(false) }
    var showProToolsSheet by remember { mutableStateOf(false) }
    var inspectedPinCoords by remember(activeLocation.name) { mutableStateOf<Pair<Double, Double>?>(null) }
    var inspectedStation by remember { mutableStateOf<StationReading?>(null) }
    var inspectedStormCell by remember { mutableStateOf<TrackedStormCell?>(null) }
    var showQuickReportSheet by remember { mutableStateOf(false) }

    var isPlaying by remember { mutableStateOf(true) }
    var playbackSpeedIndex by remember { mutableIntStateOf(1) } // 0=0.5x, 1=1x, 2=2x, 3=4x
    val speedOptions = listOf(0.5f to 1300L, 1f to 850L, 2f to 480L, 4f to 260L)
    var historicalWindow by remember { mutableStateOf(HistoricalLookbackWindow.PAST_1H) }
    var pastOnlyMode by remember { mutableStateOf(false) }
    var loopRange by remember { mutableStateOf(HistoricalLoopRange()) }
    var loopDirection by remember { mutableStateOf(HistoricalLoopDirection.FORWARD) }
    var pingPongForward by remember { mutableStateOf(true) }
    var frameIndex by remember { mutableIntStateOf(0) }
    var tileErrorLogged by remember(radarMode, historicalWindow, zoomLevel, selectedRadarStationIds, selectedRadarProduct) {
        mutableStateOf(false)
    }

    val frames: List<RadarTimelineFrame> = remember(radarMode, radarMeta, historicalWindow, pastOnlyMode) {
        val nowMs = System.currentTimeMillis()
        when (radarMode) {
            RadarSourceMode.NEXRAD_HD -> {
                val archiveSpecs = HistoricalRadarEngine.buildNexradHistoricalFrames(
                    window = historicalWindow,
                    nowMillis = nowMs
                )
                archiveSpecs.mapIndexed { idx, spec ->
                    val (digits, meridiem) = RadarScrubberMath.splitClockParts(spec.epochMillis)
                    val offsetBadge = HistoricalRadarEngine.formatRelativeOffset(spec.offsetMinutes)
                    val label = if (spec.offsetMinutes == 0) {
                        "NEXRAD LIVE"
                    } else {
                        "$offsetBadge • ${formatMillisTime(spec.epochMillis)}"
                    }
                    val isMajor = spec.offsetMinutes == 0 ||
                        idx == 0 ||
                        (historicalWindow.totalMinutes <= 180 && spec.offsetMinutes % 15 == 0) ||
                        (historicalWindow.totalMinutes > 180 && idx % 3 == 0)
                    RadarTimelineFrame(
                        label = label,
                        heroTimeDigits = digits,
                        heroTimeMeridiem = meridiem,
                        tickLabel = if (spec.offsetMinutes == 0) "NOW" else RadarScrubberMath.formatShortTickClock(spec.epochMillis),
                        isMajorTick = isMajor,
                        phase = if (spec.offsetMinutes == 0) RadarTimelinePhase.LIVE else RadarTimelinePhase.PAST,
                        isLiveOrNowcast = spec.offsetMinutes == 0,
                        epochMillis = spec.epochMillis,
                        offsetMinutes = spec.offsetMinutes,
                        tileUrlBuilder = { z, x, y -> spec.buildTileUrl(z, x, y) }
                    )
                }
            }
            RadarSourceMode.RAINVIEWER_GLOBAL -> {
                val rawFrames = if (pastOnlyMode) {
                    radarMeta?.pastFrames.orEmpty()
                } else {
                    radarMeta?.precipitationTimeline.orEmpty()
                }
                val pastCount = radarMeta?.pastFrames?.size ?: 0
                val liveAnchorSec = radarMeta?.pastFrames?.lastOrNull()?.timestampEpochSec ?: (nowMs / 1000L)
                if (rawFrames.isNotEmpty() && radarMeta != null) {
                    rawFrames.mapIndexed { idx, f ->
                        val frameMillis = f.timestampEpochSec * 1000L
                        val offsetMins = ((f.timestampEpochSec - liveAnchorSec) / 60L).toInt()
                        val (digits, meridiem) = RadarScrubberMath.splitClockParts(frameMillis)
                        val phase = when {
                            f.isNowcast -> RadarTimelinePhase.FUTURE
                            idx == pastCount - 1 -> RadarTimelinePhase.LIVE
                            else -> RadarTimelinePhase.PAST
                        }
                        val prefix = if (f.isNowcast) "NOWCAST" else "DOPPLER"
                        RadarTimelineFrame(
                            label = "$prefix • ${formatEpochTime(f.timestampEpochSec)}",
                            heroTimeDigits = digits,
                            heroTimeMeridiem = meridiem,
                            tickLabel = if (phase == RadarTimelinePhase.LIVE) {
                                "NOW"
                            } else {
                                RadarScrubberMath.formatShortTickClock(frameMillis)
                            },
                            isMajorTick = phase == RadarTimelinePhase.LIVE || idx % 3 == 0,
                            phase = phase,
                            isLiveOrNowcast = f.isNowcast || phase == RadarTimelinePhase.LIVE,
                            epochMillis = frameMillis,
                            offsetMinutes = offsetMins,
                            tileUrlBuilder = { z, x, y ->
                                "${radarMeta.host}${f.path}/256/$z/$x/$y/6/1_1.png"
                            }
                        )
                    }
                } else {
                    val (digits, meridiem) = RadarScrubberMath.splitClockParts(nowMs)
                    listOf(
                        RadarTimelineFrame(
                            label = "NEXRAD LIVE",
                            heroTimeDigits = digits,
                            heroTimeMeridiem = meridiem,
                            tickLabel = "NOW",
                            isMajorTick = true,
                            phase = RadarTimelinePhase.LIVE,
                            isLiveOrNowcast = true,
                            epochMillis = nowMs,
                            offsetMinutes = 0,
                            tileUrlBuilder = { z, x, y ->
                                "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/nexrad-n0q-900913/$z/$x/$y.png"
                            }
                        )
                    )
                }
            }
            RadarSourceMode.IR_SATELLITE -> {
                val satFrames = radarMeta?.satelliteFrames.orEmpty()
                val liveAnchorSec = satFrames.lastOrNull()?.timestampEpochSec ?: (nowMs / 1000L)
                if (satFrames.isNotEmpty() && radarMeta != null) {
                    satFrames.mapIndexed { idx, f ->
                        val frameMillis = f.timestampEpochSec * 1000L
                        val offsetMins = ((f.timestampEpochSec - liveAnchorSec) / 60L).toInt()
                        val (digits, meridiem) = RadarScrubberMath.splitClockParts(frameMillis)
                        val isLatest = idx == satFrames.lastIndex
                        RadarTimelineFrame(
                            label = "IR SAT • ${formatEpochTime(f.timestampEpochSec)}",
                            heroTimeDigits = digits,
                            heroTimeMeridiem = meridiem,
                            tickLabel = if (isLatest) "NOW" else RadarScrubberMath.formatShortTickClock(frameMillis),
                            isMajorTick = isLatest || idx % 3 == 0,
                            phase = if (isLatest) RadarTimelinePhase.LIVE else RadarTimelinePhase.PAST,
                            isLiveOrNowcast = isLatest,
                            epochMillis = frameMillis,
                            offsetMinutes = offsetMins,
                            tileUrlBuilder = { z, x, y ->
                                "${radarMeta.host}${f.path}/256/$z/$x/$y/0/0_0.png"
                            }
                        )
                    }
                } else {
                    val (digits, meridiem) = RadarScrubberMath.splitClockParts(nowMs)
                    listOf(
                        RadarTimelineFrame(
                            label = "GOES IR LIVE",
                            heroTimeDigits = digits,
                            heroTimeMeridiem = meridiem,
                            tickLabel = "NOW",
                            isMajorTick = true,
                            phase = RadarTimelinePhase.LIVE,
                            isLiveOrNowcast = true,
                            epochMillis = nowMs,
                            offsetMinutes = 0,
                            tileUrlBuilder = { z, x, y ->
                                "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/goes-ir-4km-900913/$z/$x/$y.png"
                            }
                        )
                    )
                }
            }
        }
    }

    LaunchedEffect(radarMode, historicalWindow, pastOnlyMode, frames.size) {
        val lastIdx = (frames.size - 1).coerceAtLeast(0)
        loopRange = HistoricalLoopRange(0, lastIdx)
        pingPongForward = true
        frameIndex = lastIdx
        AppDebugLogger.info(
            DebugCategory.RADAR,
            "Radar layer active: ${radarMode.label} (${historicalWindow.shortLabel})",
            "frames=${frames.size} zoom=Z$zoomLevel center=${String.format(Locale.US, "%.2f,%.2f", centerLat, centerLon)}"
        )
    }

    LaunchedEffect(isPlaying, frames.size, playbackSpeedIndex, loopRange, loopDirection) {
        val frameDelay = speedOptions[playbackSpeedIndex].second
        while (isPlaying && frames.size > 1) {
            delay(frameDelay)
            val (nextIdx, nextDir) = loopRange.advance(
                currentIndex = frameIndex,
                frameCount = frames.size,
                direction = loopDirection,
                goingForward = pingPongForward
            )
            frameIndex = nextIdx
            pingPongForward = nextDir
        }
    }

    val currentFrame = frames.getOrNull(frameIndex)
    val activeFrameOffsetMinutes = currentFrame?.offsetMinutes ?: 0
    val activeHistoricalLookbackMinutes = if (radarMode == RadarSourceMode.NEXRAD_HD) {
        historicalWindow.totalMinutes
    } else {
        120
    }

    // Evaluate severe storm warnings & tracked tornado/severe cells during active radar loop playback
    LaunchedEffect(isPlaying, frameIndex, currentFrame?.isLiveOrNowcast, bundle?.fetchedAtMillis, radarAlertAudioConfig) {
        if (isPlaying && currentFrame != null) {
            onRadarLoopFrameActive(true, currentFrame.isLiveOrNowcast)
        }
    }

    // Prefetch next 3 upcoming radar frames around the viewport into RAM cache for stutter-free loop playback
    LaunchedEffect(frames, frameIndex, zoomLevel, centerLat, centerLon, showCompositeUnderlay) {
        if (!showCompositeUnderlay || frames.size <= 1) return@LaunchedEffect
        val nTiles = 1 shl zoomLevel
        val cx = kotlin.math.floor(((centerLon + 180.0) / 360.0) * nTiles).toInt()
        val latRad = Math.toRadians(centerLat.coerceIn(-82.0, 82.0))
        val cy = kotlin.math.floor((1.0 - kotlin.math.ln(kotlin.math.tan(latRad) + 1.0 / kotlin.math.cos(latRad)) / kotlin.math.PI) / 2.0 * nTiles).toInt()
        for (step in 1..minOf(3, frames.size - 1)) {
            val upcoming = frames[(frameIndex + step) % frames.size]
            for (dy in -1..1) {
                val ty = cy + dy
                if (ty !in 0 until nTiles) continue
                for (dx in -1..1) {
                    val tx = ((cx + dx) % nTiles + nTiles) % nTiles
                    val url = upcoming.tileUrlBuilder(zoomLevel, tx, ty)
                    if (url.isNotBlank()) {
                        tileImageLoader.enqueue(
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
    }

    // Smooth infinite animations for Doppler sweep & wind flow particles
    val animTransition = rememberInfiniteTransition(label = "radarAnimations")
    val sweepAngle by animTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweepAngle"
    )
    val windPhase by animTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "windPhase"
    )

    val groundStations = remember(bundle?.stations) {
        bundle?.stations?.filter {
            (it.sourceType == StationSourceType.GROUND_METAR ||
                it.sourceType == StationSourceType.PERSONAL_STATION ||
                it.sourceType == StationSourceType.COMMUNITY_PWS) &&
                it.latitude != null && it.longitude != null
        }.orEmpty()
    }
    val nearbyRadarStations = remember(bundle?.radarStations) {
        bundle?.radarStations.orEmpty()
    }
    val alertsWithPolygons = remember(bundle?.alerts) {
        bundle?.alerts?.filter { it.polygons.isNotEmpty() }.orEmpty()
    }
    val trackedStormCells = remember(bundle?.trackedStormCells) {
        bundle?.trackedStormCells.orEmpty()
    }
    val spatialField = bundle?.spatialField.orEmpty()
    val pinInspection = remember(inspectedPinCoords, activeLocation, bundle?.alerts, trackedStormCells, spatialField) {
        val coords = inspectedPinCoords ?: return@remember null
        RadarInspectorEngine.inspectLocation(
            pinLat = coords.first,
            pinLon = coords.second,
            userLat = activeLocation.latitude,
            userLon = activeLocation.longitude,
            alerts = bundle?.alerts.orEmpty(),
            stormCells = trackedStormCells,
            spatialField = spatialField
        )
    }
    val inspectedAlertIds = remember(pinInspection) {
        pinInspection?.containingAlerts?.map { it.id }?.toSet().orEmpty()
    }
    val showCompositeLayer = selectedRadarStationIds.isEmpty() || showCompositeUnderlay
    val activeStationLayerBuilders = remember(selectedRadarStationIds, selectedRadarProduct) {
        selectedRadarStationIds.map { stationId ->
            { z: Int, x: Int, y: Int ->
                RadarStationLayerEngine.buildSingleStationTileUrl(
                    stationId = stationId,
                    product = selectedRadarProduct,
                    z = z,
                    x = x,
                    y = y
                )
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availableHeight = maxHeight
        val isWideRadar = maxWidth >= 680.dp
        val dynamicViewportHeight = when {
            isCleanHudMode -> (availableHeight * 0.88f).coerceIn(280.dp, 760.dp)
            isExpandedViewport -> (availableHeight * 0.80f).coerceIn(280.dp, 660.dp)
            isWideRadar -> (availableHeight * 0.68f).coerceIn(260.dp, 540.dp)
            else -> (availableHeight * 0.56f).coerceIn(300.dp, 460.dp)
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (isWideRadar) 20.dp else 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Immediate Precipitation Summary & Live Storm ETA Callout (hidden in Clean HUD mode for full map focus)
        if (!isCleanHudMode) {
            TopRadarNowcastBanner(nowcast = bundle?.precipNowcast.orEmpty())
            if (bundle != null) {
                StormEtaCalloutBanner(
                    bundle = bundle,
                    useImperial = preferences.useMph || preferences.useFahrenheit
                )
            }
            if (regionalMeshSnapshot != null && regionalMeshSnapshot.totalRecentCount > 0) {
                val summary = regionalMeshSnapshot.conditionBreakdown
                    .take(3)
                    .joinToString(" · ") { (cond, cnt) -> "$cond ($cnt)" }
                val transports = regionalMeshSnapshot.reports
                    .map { it.sourceTransport }
                    .distinct()
                    .take(2)
                    .joinToString(" · ")
                val zoneShort = meshSharingConfig.zonePrecision.shortLabel
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xE60D261D),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenEncryptedSharingSettings)
                        .testTag("radar_e2ee_area_consensus_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "E2EE Zone ($zoneShort): $summary",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = transports.ifBlank { "AES-256" },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF34D399),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Active Radar Loop Severe Storm Audio/Vibration Warning Banner
        if (activeRadarLoopTrigger != null) {
            ActiveRadarLoopAlertBanner(
                trigger = activeRadarLoopTrigger,
                onOpenAudioSettings = onOpenStormAudioSettings,
                onDismiss = onDismissRadarLoopAlert
            )
        }

        val chipColors = FilterChipDefaults.filterChipColors(
            containerColor = PixelCardBlack.copy(alpha = 0.86f),
            labelColor = Color.White.copy(alpha = 0.80f),
            iconColor = Color.White.copy(alpha = 0.80f),
            selectedContainerColor = PixelWarmTaupeFill,
            selectedLabelColor = PixelWarmPeach,
            selectedLeadingIconColor = PixelWarmPeach
        )

        // Streamlined Quick Chips (Pro instruments live in the collapsible Pro Tools drawer)
        if (!isCleanHudMode) {
            val activeProCount = listOf(
                selectedRadarStationIds.isNotEmpty(),
                radarPaletteConfig.requiresTileRemapping,
                fieldOverlay != MapFieldOverlay.NONE,
                radarAlertAudioConfig.radarLoopAlertsEnabled
            ).count { it }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FeatureHelpIconButton(
                        title = "Pro Doppler Radar Tools",
                        summary = "Inspect live weather radar with meteorology-grade layers, storm tracks, and historical replay.",
                        details = listOf(
                            "NEXRAD HD vs Global" to "NEXRAD HD uses official US WSR-88D Doppler radar with up to 24-hour archive replay. Global Radar works worldwide with future nowcast frames.",
                            "Base Velocity & Dual-Pane" to "Open Pro Tools to inspect wind motion toward/away from a single radar tower (rotation/shear) and compare Reflectivity side-by-side.",
                            "A–B Loop & Scrub Dial" to "Drag the bottom ruler dial to step frame-by-frame, or set A–B endpoints to loop a specific storm passage."
                        ),
                        testTag = "help_pro_radar_tools_button"
                    )
                }
                item {
                    FilterChip(
                        selected = activeProCount > 0,
                        onClick = { showProToolsSheet = true },
                        shape = RoundedCornerShape(50),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = activeProCount > 0,
                            borderColor = PixelWarmPeach.copy(alpha = 0.45f),
                            selectedBorderColor = PixelWarmPeach
                        ),
                        leadingIcon = {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(if (activeProCount > 0) "Pro Tools ($activeProCount)" else "Pro Tools")
                        },
                        modifier = Modifier.testTag("radar_pro_tools_chip")
                    )
                }
                item {
                    FilterChip(
                        selected = fieldOverlay == MapFieldOverlay.NONE,
                        onClick = {
                            val modes = RadarSourceMode.entries
                            radarMode = modes[(radarMode.ordinal + 1) % modes.size]
                            fieldOverlay = MapFieldOverlay.NONE
                        },
                        shape = RoundedCornerShape(50),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = fieldOverlay == MapFieldOverlay.NONE,
                            borderColor = Color.White.copy(alpha = 0.16f),
                            selectedBorderColor = PixelWarmPeach.copy(alpha = 0.55f)
                        ),
                        leadingIcon = {
                            Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(if (fieldOverlay != MapFieldOverlay.NONE) fieldOverlay.label else radarMode.label) },
                        modifier = Modifier.testTag("radar_source_cycle_chip")
                    )
                }
                item {
                    val hasSevereTracks = trackedStormCells.isNotEmpty()
                    FilterChip(
                        selected = showStormTracks,
                        onClick = { showStormTracks = !showStormTracks },
                        shape = RoundedCornerShape(50),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = showStormTracks,
                            borderColor = if (hasSevereTracks) {
                                stormSeverityColor(trackedStormCells.first().severity, radarPaletteConfig).copy(alpha = 0.5f)
                            } else {
                                Color.White.copy(alpha = 0.16f)
                            },
                            selectedBorderColor = if (hasSevereTracks) {
                                stormSeverityColor(trackedStormCells.first().severity, radarPaletteConfig)
                            } else {
                                PixelWarmPeach.copy(alpha = 0.55f)
                            }
                        ),
                        leadingIcon = {
                            Icon(Icons.Filled.Timeline, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(if (hasSevereTracks) "Tracks (${trackedStormCells.size})" else "Tracks")
                        },
                        modifier = Modifier.testTag("radar_toggle_storm_tracks")
                    )
                }
                item {
                    FilterChip(
                        selected = showAlertPolygons,
                        onClick = { showAlertPolygons = !showAlertPolygons },
                        shape = RoundedCornerShape(50),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = showAlertPolygons,
                            borderColor = Color.White.copy(alpha = 0.16f),
                            selectedBorderColor = PixelWarmPeach.copy(alpha = 0.55f)
                        ),
                        leadingIcon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Polygons (${alertsWithPolygons.size})") },
                        modifier = Modifier.testTag("radar_toggle_alert_polygons")
                    )
                }
                item {
                    FilterChip(
                        selected = isCleanHudMode,
                        onClick = { isCleanHudMode = true },
                        shape = RoundedCornerShape(50),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isCleanHudMode,
                            borderColor = Color.White.copy(alpha = 0.16f),
                            selectedBorderColor = PixelWarmPeach
                        ),
                        leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Clean Map") },
                        modifier = Modifier.testTag("radar_clean_hud_chip")
                    )
                }
            }
        }

        // Pro Sub-Pixel Smooth Interactive 5x5 Radar Viewport (scales dynamically to portrait/landscape/tablet)
        val viewportHeight = dynamicViewportHeight
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF06101E),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(viewportHeight)
                .clip(RoundedCornerShape(26.dp))
                .testTag("live_radar_viewport")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            ) {
                val density = LocalDensity.current
                val widthPx = with(density) { maxWidth.toPx() }
                val heightPx = with(density) { maxHeight.toPx() }
                val tileSizePx = (maxOf(widthPx, heightPx) / 2.6f).coerceAtLeast(220f)
                val tileSizeDp = with(density) { tileSizePx.toDp() }

                val (exactTileX, exactTileY) = latLonToExactTile(centerLat, centerLon, zoomLevel)
                val baseTileX = floor(exactTileX).toInt()
                val baseTileY = floor(exactTileY).toInt()
                val fracX = (exactTileX - baseTileX).toFloat()
                val fracY = (exactTileY - baseTileY).toFloat()
                val maxTiles = 1 shl zoomLevel

                // Proactively prefetch visible radar frames & multi-station tiles into RAM cache
                // so timeline animation transitions smoothly without ever disappearing/blinking
                PrefetchRadarViewportTiles(
                    frameUrlBuilders = remember(frames, showCompositeLayer) {
                        if (showCompositeLayer) frames.map { it.tileUrlBuilder } else emptyList()
                    },
                    extraLayerUrlBuilders = activeStationLayerBuilders,
                    zoomLevel = zoomLevel,
                    baseTileX = baseTileX,
                    baseTileY = baseTileY,
                    imageLoader = tileImageLoader
                )

                // Continuous pan, pinch-to-zoom, and tap-to-inspect radar pin gesture surface
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(zoomLevel, tileSizePx, centerLat, centerLon, widthPx, heightPx) {
                            detectTapGestures { tapOffset ->
                                val curExact = latLonToExactTile(centerLat, centerLon, zoomLevel)
                                val tapTileX = curExact.first + ((tapOffset.x - widthPx / 2f) / tileSizePx)
                                val tapTileY = curExact.second + ((tapOffset.y - heightPx / 2f) / tileSizePx)
                                val (tapLat, tapLon) = exactTileToLatLon(tapTileX, tapTileY, zoomLevel)
                                inspectedPinCoords = tapLat.coerceIn(-80.0, 80.0) to (((tapLon + 540.0) % 360.0) - 180.0)
                            }
                        }
                        .pointerInput(zoomLevel, tileSizePx) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val curExact = latLonToExactTile(centerLat, centerLon, zoomLevel)
                                val newExactX = curExact.first - (pan.x / tileSizePx)
                                val newExactY = curExact.second - (pan.y / tileSizePx)
                                val (newLat, newLon) = exactTileToLatLon(newExactX, newExactY, zoomLevel)
                                centerLat = newLat.coerceIn(-80.0, 80.0)
                                centerLon = ((newLon + 540.0) % 360.0) - 180.0

                                pinchScaleAccum *= zoom
                                if (pinchScaleAccum > 1.35f) {
                                    zoomLevel = (zoomLevel + 1).coerceAtMost(10)
                                    pinchScaleAccum = 1f
                                } else if (pinchScaleAccum < 0.72f) {
                                    zoomLevel = (zoomLevel - 1).coerceAtLeast(3)
                                    pinchScaleAccum = 1f
                                }
                            }
                        }
                ) {
                    // 5x5 Tile Grid positioned with sub-pixel precision around viewport center
                    for (dy in -2..2) {
                        for (dx in -2..2) {
                            val tileX = ((baseTileX + dx) % maxTiles + maxTiles) % maxTiles
                            val tileY = baseTileY + dy
                            if (tileY !in 0 until maxTiles) continue

                            val offsetX = (widthPx / 2f + (dx - fracX) * tileSizePx).roundToInt()
                            val offsetY = (heightPx / 2f + (dy - fracY) * tileSizePx).roundToInt()

                            val baseUrl = baseMapStyle.tileTemplate
                                .replace("{z}", zoomLevel.toString())
                                .replace("{x}", tileX.toString())
                                .replace("{y}", tileY.toString())
                            val labelOverlayUrl = baseMapStyle.labelOverlayTemplate
                                ?.replace("{z}", zoomLevel.toString())
                                ?.replace("{x}", tileX.toString())
                                ?.replace("{y}", tileY.toString())

                            val radarUrl = currentFrame?.tileUrlBuilder?.invoke(zoomLevel, tileX, tileY)

                            key(zoomLevel, tileX, tileY) {
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(offsetX, offsetY) }
                                        .size(tileSizeDp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(baseUrl)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .listener(
                                                onError = { _, err ->
                                                    if (!tileErrorLogged) {
                                                        tileErrorLogged = true
                                                        AppDebugLogger.warn(
                                                            DebugCategory.RADAR,
                                                            "Base map tile error (${baseMapStyle.label})",
                                                            err.throwable.message
                                                        )
                                                    }
                                                }
                                            )
                                            .build(),
                                        imageLoader = tileImageLoader,
                                        contentDescription = null,
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (labelOverlayUrl != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(labelOverlayUrl)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .build(),
                                            imageLoader = tileImageLoader,
                                            contentDescription = null,
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .alpha(0.85f)
                                        )
                                    }
                                    // Smooth double-buffered composite radar layer (never flashes blank on frame change)
                                    if (showCompositeLayer && radarUrl != null) {
                                        val compositeAlpha = if (selectedRadarStationIds.isEmpty()) {
                                            radarOpacity
                                        } else {
                                            (radarOpacity * 0.52f).coerceAtLeast(0.24f)
                                        }
                                        val compositeRemapMode = if (radarMode == RadarSourceMode.IR_SATELLITE) {
                                            RadarTileRemapMode.NONE
                                        } else {
                                            RadarTileRemapMode.REFLECTIVITY
                                        }
                                        SmoothRadarTile(
                                            tileUrl = radarUrl,
                                            imageLoader = tileImageLoader,
                                            opacity = compositeAlpha,
                                            paletteConfig = radarPaletteConfig,
                                            remapMode = compositeRemapMode,
                                            modifier = Modifier.fillMaxSize(),
                                            onLoadError = { errMsg ->
                                                if (!tileErrorLogged) {
                                                    tileErrorLogged = true
                                                    AppDebugLogger.warn(
                                                        DebugCategory.RADAR,
                                                        "Weather tile error (${radarMode.label})",
                                                        errMsg
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    // Smooth multi-station single-site NEXRAD RIDGE radar layers stacked cleanly on map
                                    val stationRemapMode = when (selectedRadarProduct) {
                                        RadarStationProduct.BASE_VELOCITY,
                                        RadarStationProduct.STORM_REL_VELOCITY -> RadarTileRemapMode.VELOCITY
                                        else -> RadarTileRemapMode.REFLECTIVITY
                                    }
                                    selectedRadarStationIds.forEach { stationId ->
                                        key(stationId) {
                                            val stationTileUrl = RadarStationLayerEngine.buildSingleStationTileUrl(
                                                stationId = stationId,
                                                product = selectedRadarProduct,
                                                z = zoomLevel,
                                                x = tileX,
                                                y = tileY
                                            )
                                            SmoothRadarTile(
                                                tileUrl = stationTileUrl,
                                                imageLoader = tileImageLoader,
                                                opacity = radarOpacity,
                                                paletteConfig = radarPaletteConfig,
                                                remapMode = stationRemapMode,
                                                modifier = Modifier.fillMaxSize(),
                                                onLoadError = { errMsg ->
                                                    if (!tileErrorLogged) {
                                                        tileErrorLogged = true
                                                        AppDebugLogger.warn(
                                                            DebugCategory.RADAR,
                                                            "Station radar tile error ($stationId ${selectedRadarProduct.code})",
                                                            errMsg
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Spatial Temp/Wind Field, NWS Alert Polygons, Wind Streamlines & Doppler HUD Rings Canvas
                    val cyan = MaterialTheme.colorScheme.primary
                    val amber = MaterialTheme.colorScheme.secondary
                    val windDirDeg = bundle?.consensus?.windDirectionDeg ?: 270
                    val windSpeedKmh = bundle?.consensus?.windSpeedKmh ?: 12.0

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxRadius = size.minDimension * 0.44f

                        // 1) Temperature / Wind Speed Spatial Field Overlay
                        if (fieldOverlay != MapFieldOverlay.NONE) {
                            drawSpatialFieldOverlay(
                                mode = fieldOverlay,
                                fieldPoints = spatialField,
                                zoomLevel = zoomLevel,
                                exactCenterX = exactTileX,
                                exactCenterY = exactTileY,
                                tileSizePx = tileSizePx,
                                latLonToTile = ::latLonToExactTile,
                                palette = radarPaletteConfig
                            )
                        }

                        // 2) Official NWS Alert Polygons Overlay (highlights polygons matching tapped pin)
                        if (showAlertPolygons && alertsWithPolygons.isNotEmpty()) {
                            drawAlertPolygonsOverlay(
                                alerts = alertsWithPolygons,
                                zoomLevel = zoomLevel,
                                exactCenterX = exactTileX,
                                exactCenterY = exactTileY,
                                tileSizePx = tileSizePx,
                                latLonToTile = ::latLonToExactTile,
                                palette = radarPaletteConfig,
                                selectedAlertIds = inspectedAlertIds
                            )
                        }

                        // 2a) Vector Storm Tracking Cones, Historical Breadcrumb Trails & Replay Positions
                        if (showStormTracks && trackedStormCells.isNotEmpty()) {
                            drawStormTrackingOverlays(
                                cells = trackedStormCells,
                                selectedCellId = inspectedStormCell?.id,
                                trackPulsePhase = windPhase,
                                targetLat = activeLocation.latitude,
                                targetLon = activeLocation.longitude,
                                zoomLevel = zoomLevel,
                                exactCenterX = exactTileX,
                                exactCenterY = exactTileY,
                                tileSizePx = tileSizePx,
                                latLonToTile = ::latLonToExactTile,
                                palette = radarPaletteConfig,
                                activeFrameOffsetMinutes = activeFrameOffsetMinutes,
                                historicalLookbackMinutes = activeHistoricalLookbackMinutes
                            )
                        }

                        // 2b) Multi-Station WSR-88D Doppler Coverage Rings (125 nm)
                        if (showRadarTowers && selectedRadarStationIds.isNotEmpty()) {
                            drawRadarStationCoverageRings(
                                stations = nearbyRadarStations,
                                selectedStationIds = selectedRadarStationIds,
                                zoomLevel = zoomLevel,
                                exactCenterX = exactTileX,
                                exactCenterY = exactTileY,
                                tileSizePx = tileSizePx,
                                latLonToTile = ::latLonToExactTile
                            )
                        }

                        // 3) Animated Wind Flow Streamlines
                        if (showWindFlow || fieldOverlay == MapFieldOverlay.WIND_SPEED) {
                            val flowRad = Math.toRadians((windDirDeg + 90).toDouble())
                            val vx = cos(flowRad).toFloat()
                            val vy = sin(flowRad).toFloat()
                            val streakLen = (18f + (windSpeedKmh.toFloat() * 0.65f)).coerceIn(18f, 54f)
                            val streakColor = if (fieldOverlay == MapFieldOverlay.WIND_SPEED) {
                                windColorForKmh(windSpeedKmh, radarPaletteConfig)
                            } else Color.White
                            val cols = 6
                            val rows = 6
                            for (r in 0 until rows) {
                                for (c in 0 until cols) {
                                    val cellPhase = (windPhase + ((r * 7 + c * 13) % 10) / 10f) % 1f
                                    val baseX = ((c + 0.5f) / cols) * size.width
                                    val baseY = ((r + 0.5f) / rows) * size.height
                                    val shift = (cellPhase - 0.5f) * 52f
                                    val sx = baseX + vx * shift
                                    val sy = baseY + vy * shift
                                    val alpha = sin(cellPhase * PI).toFloat().coerceIn(0f, 1f) *
                                        if (fieldOverlay == MapFieldOverlay.WIND_SPEED) 0.72f else 0.42f
                                    drawLine(
                                        color = streakColor.copy(alpha = alpha),
                                        start = Offset(sx, sy),
                                        end = Offset(sx + vx * streakLen, sy + vy * streakLen),
                                        strokeWidth = if (fieldOverlay == MapFieldOverlay.WIND_SPEED) 2.8f else 2.2f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        if (showHudRings && !isCleanHudMode) {
                            listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
                                drawCircle(
                                    color = cyan.copy(alpha = 0.28f),
                                    radius = maxRadius * frac,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 1.4f)
                                )
                            }
                            drawLine(
                                color = cyan.copy(alpha = 0.14f),
                                start = Offset(cx, 0f),
                                end = Offset(cx, size.height),
                                strokeWidth = 1f
                            )
                            drawLine(
                                color = cyan.copy(alpha = 0.14f),
                                start = Offset(0f, cy),
                                end = Offset(size.width, cy),
                                strokeWidth = 1f
                            )
                            val rad = Math.toRadians(sweepAngle.toDouble())
                            drawLine(
                                color = cyan.copy(alpha = 0.55f),
                                start = Offset(cx, cy),
                                end = Offset(
                                    cx + (cos(rad) * maxRadius).toFloat(),
                                    cy + (sin(rad) * maxRadius).toFloat()
                                ),
                                strokeWidth = 2.6f
                            )
                        }

                        // Tap-to-Inspect Radar Pin Crosshair & Distance Tether
                        if (pinInspection != null) {
                            drawRadarInspectorPin(
                                pinLat = pinInspection.latitude,
                                pinLon = pinInspection.longitude,
                                userLat = activeLocation.latitude,
                                userLon = activeLocation.longitude,
                                hasActiveAlert = pinInspection.containingAlerts.isNotEmpty(),
                                pulsePhase = windPhase,
                                zoomLevel = zoomLevel,
                                exactCenterX = exactTileX,
                                exactCenterY = exactTileY,
                                tileSizePx = tileSizePx,
                                latLonToTile = ::latLonToExactTile
                            )
                        }

                        // Active Location Pin Beacon (reprojected accurately when user pans!)
                        val (locTx, locTy) = latLonToExactTile(activeLocation.latitude, activeLocation.longitude, zoomLevel)
                        val locPxX = cx + ((locTx - exactTileX) * tileSizePx).toFloat()
                        val locPxY = cy + ((locTy - exactTileY) * tileSizePx).toFloat()
                        if (locPxX in -20f..(size.width + 20f) && locPxY in -20f..(size.height + 20f)) {
                            drawCircle(color = amber.copy(alpha = 0.26f), radius = 18f, center = Offset(locPxX, locPxY))
                            drawCircle(color = Color.White, radius = 8f, center = Offset(locPxX, locPxY))
                            drawCircle(color = amber, radius = 5.5f, center = Offset(locPxX, locPxY))
                        }

                        // Coarse Anonymized E2EE Zone Circle (zero exact GPS coordinates ever shown)
                        if (regionalMeshSnapshot != null && regionalMeshSnapshot.totalRecentCount > 0) {
                            val cell = regionalMeshSnapshot.gridCell
                            val stepDeg = cell.precision.gridStepDeg
                            val zoneCenterLat = cell.latBucket + stepDeg / 2.0
                            val zoneCenterLon = cell.lonBucket + stepDeg / 2.0
                            val (zTx, zTy) = latLonToExactTile(zoneCenterLat, zoneCenterLon, zoomLevel)
                            val (eTx, _) = latLonToExactTile(zoneCenterLat, zoneCenterLon + stepDeg / 2.0, zoomLevel)
                            val zPxX = cx + ((zTx - exactTileX) * tileSizePx).toFloat()
                            val zPxY = cy + ((zTy - exactTileY) * tileSizePx).toFloat()
                            val zRadiusPx = kotlin.math.abs((eTx - zTx) * tileSizePx).toFloat().coerceIn(22f, 220f)
                            val meshGreen = Color(0xFF34D399)
                            if (zPxX in -zRadiusPx..(size.width + zRadiusPx) && zPxY in -zRadiusPx..(size.height + zRadiusPx)) {
                                drawCircle(
                                    color = meshGreen.copy(alpha = 0.14f),
                                    radius = zRadiusPx,
                                    center = Offset(zPxX, zPxY)
                                )
                                drawCircle(
                                    color = meshGreen.copy(alpha = 0.72f),
                                    radius = zRadiusPx,
                                    center = Offset(zPxX, zPxY),
                                    style = Stroke(width = 2.2f)
                                )
                            }
                        }
                    }

                    // Regional Temperature / Wind Speed / 24h Accumulation Callout Badges
                    if (fieldOverlay != MapFieldOverlay.NONE && spatialField.isNotEmpty()) {
                        val useImperial = preferences.useMph || preferences.useFahrenheit
                        spatialField.forEach { pt ->
                            val (pTx, pTy) = latLonToExactTile(pt.latitude, pt.longitude, zoomLevel)
                            val pxX = (widthPx / 2f + (pTx - exactTileX) * tileSizePx).roundToInt()
                            val pxY = (heightPx / 2f + (pTy - exactTileY) * tileSizePx).roundToInt()
                            if (pxX in 24..(widthPx.toInt() - 80) && pxY in 54..(heightPx.toInt() - 44)) {
                                val badgeColor = when (fieldOverlay) {
                                    MapFieldOverlay.TEMPERATURE -> temperatureColorForCelsius(pt.temperatureC, radarPaletteConfig)
                                    MapFieldOverlay.WIND_SPEED -> windColorForKmh(pt.windSpeedKmh, radarPaletteConfig)
                                    MapFieldOverlay.ACCUMULATION -> accumulationColorForMm(pt.dailyPrecipSumMm, radarPaletteConfig)
                                    MapFieldOverlay.NONE -> Color.White
                                }
                                val badgeText = when (fieldOverlay) {
                                    MapFieldOverlay.TEMPERATURE -> WeatherFormatters.formatTempWithUnit(pt.temperatureC, preferences.useFahrenheit)
                                    MapFieldOverlay.WIND_SPEED -> "${WeatherFormatters.windCardinal(pt.windDirectionDeg)} ${WeatherFormatters.formatWind(pt.windSpeedKmh, preferences.useMph)}"
                                    MapFieldOverlay.ACCUMULATION -> {
                                        val (amt, unit) = WeatherFormatters.formatPrecipitationAmount(pt.dailyPrecipSumMm, useImperial)
                                        "$amt $unit"
                                    }
                                    MapFieldOverlay.NONE -> ""
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                                    border = BorderStroke(1.2.dp, badgeColor.copy(alpha = 0.85f)),
                                    modifier = Modifier.offset { IntOffset(pxX - 34, pxY - 14) }
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Tappable Coarse E2EE Zone Report Pin Badge (opens Encrypted Sharing settings)
                    if (regionalMeshSnapshot != null && regionalMeshSnapshot.totalRecentCount > 0) {
                        val cell = regionalMeshSnapshot.gridCell
                        val stepDeg = cell.precision.gridStepDeg
                        val (zTx, zTy) = latLonToExactTile(
                            cell.latBucket + stepDeg / 2.0,
                            cell.lonBucket + stepDeg / 2.0,
                            zoomLevel
                        )
                        val zPxX = (widthPx / 2f + (zTx - exactTileX) * tileSizePx).roundToInt()
                        val zPxY = (heightPx / 2f + (zTy - exactTileY) * tileSizePx).roundToInt()
                        if (zPxX in 16..(widthPx.toInt() - 120) && zPxY in 48..(heightPx.toInt() - 48)) {
                            val topEntry = regionalMeshSnapshot.conditionBreakdown.maxByOrNull { it.second }
                            val topLabel = topEntry?.let { "${it.first} (${it.second})" }
                                ?: "${regionalMeshSnapshot.totalRecentCount} report(s)"
                            val meshGreen = Color(0xFF34D399)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .offset { IntOffset(zPxX - 64, zPxY + 14) }
                                    .minimumInteractiveComponentSize()
                                    .clickable { onOpenEncryptedSharingSettings() }
                                    .testTag("radar_e2ee_zone_pin")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF0A2A20).copy(alpha = 0.94f),
                                    border = BorderStroke(1.2.dp, meshGreen.copy(alpha = 0.85f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Shield,
                                            contentDescription = "Encrypted nearby reports zone",
                                            tint = meshGreen,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "E2EE ${cell.precision.shortLabel} • $topLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = meshGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Live Tappable Physical METAR Station Pins plotted at exact coordinates (48dp touch target)
                    if (showStationPins && groundStations.isNotEmpty()) {
                        groundStations.forEach { st ->
                            val sLat = st.latitude ?: return@forEach
                            val sLon = st.longitude ?: return@forEach
                            val (sTx, sTy) = latLonToExactTile(sLat, sLon, zoomLevel)
                            val pxX = (widthPx / 2f + (sTx - exactTileX) * tileSizePx).roundToInt()
                            val pxY = (heightPx / 2f + (sTy - exactTileY) * tileSizePx).roundToInt()
                            if (pxX in 16..(widthPx.toInt() - 90) && pxY in 48..(heightPx.toInt() - 36)) {
                                val pinColor = when (st.sourceType) {
                                    StationSourceType.PERSONAL_STATION -> Color(0xFF34D399)
                                    StationSourceType.COMMUNITY_PWS -> Color(0xFF5EEAD4)
                                    StationSourceType.GROUND_METAR,
                                    StationSourceType.NUMERICAL_MODEL -> MaterialTheme.colorScheme.tertiary
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .offset { IntOffset(pxX - 44, pxY - 24) }
                                        .minimumInteractiveComponentSize()
                                        .clickable { inspectedStation = st }
                                        .testTag("radar_station_pin_${st.stationId}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                        border = BorderStroke(1.3.dp, pinColor.copy(alpha = 0.95f))
                                    ) {
                                        Text(
                                            text = "${st.stationId} ${WeatherFormatters.formatTemp(st.temperatureC, preferences.useFahrenheit)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = pinColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Waze-style Pinned Local Condition Report Marker on Radar Map
                    if (activeGroundTruthReport != null) {
                        val repLat = if (activeGroundTruthReport.latitude != 0.0) activeGroundTruthReport.latitude else activeLocation.latitude
                        val repLon = if (activeGroundTruthReport.longitude != 0.0) activeGroundTruthReport.longitude else activeLocation.longitude
                        val (rTx, rTy) = latLonToExactTile(repLat, repLon, zoomLevel)
                        val rPxX = (widthPx / 2f + (rTx - exactTileX) * tileSizePx).roundToInt()
                        val rPxY = (heightPx / 2f + (rTy - exactTileY) * tileSizePx).roundToInt()
                        if (rPxX in 16..(widthPx.toInt() - 96) && rPxY in 48..(heightPx.toInt() - 48)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .offset { IntOffset(rPxX - 52, rPxY - 46) }
                                    .minimumInteractiveComponentSize()
                                    .clickable { showQuickReportSheet = true }
                                    .testTag("radar_user_report_pin")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = PixelWarmPeach,
                                    border = BorderStroke(1.5.dp, Color.White)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = radarConditionIcon(activeGroundTruthReport.conditionLabel),
                                            contentDescription = "Your reported weather condition",
                                            tint = Color(0xFF28180C),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "You: ${activeGroundTruthReport.conditionLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF28180C)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Interactive Nearby WSR-88D Doppler Radar Tower Pins (Tap to toggle station radar layer!)
                    if (showRadarTowers && nearbyRadarStations.isNotEmpty()) {
                        nearbyRadarStations.forEach { tower ->
                            val (tTx, tTy) = latLonToExactTile(tower.latitude, tower.longitude, zoomLevel)
                            val tPxX = (widthPx / 2f + (tTx - exactTileX) * tileSizePx).roundToInt()
                            val tPxY = (heightPx / 2f + (tTy - exactTileY) * tileSizePx).roundToInt()
                            if (tPxX in 16..(widthPx.toInt() - 90) && tPxY in 48..(heightPx.toInt() - 36)) {
                                val selIdx = selectedRadarStationIds.indexOfFirst { it.equals(tower.id, ignoreCase = true) }
                                val isSelected = selIdx >= 0
                                val towerColor = if (isSelected) {
                                    MULTI_STATION_ACCENTS[selIdx % MULTI_STATION_ACCENTS.size]
                                } else {
                                    Color.White.copy(alpha = 0.85f)
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .offset { IntOffset(tPxX - 42, tPxY - 24) }
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            selectedRadarStationIds = RadarStationLayerEngine.toggleStationSelection(
                                                currentSelectedIds = selectedRadarStationIds,
                                                stationId = tower.id
                                            )
                                        }
                                        .testTag("radar_tower_pin_${tower.id}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isSelected) towerColor else Color(0xFF0A1424).copy(alpha = 0.92f),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) Color.White else PixelWarmPeach.copy(alpha = 0.72f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CellTower,
                                                contentDescription = "Toggle ${tower.id} Doppler radar layer",
                                                tint = if (isSelected) Color(0xFF1A120A) else PixelWarmPeach,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = tower.id,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSelected) Color(0xFF1A120A) else Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Interactive Vector Storm Cell Badges & Projected Arrival Time Pills (+15m/+30m/+60m)
                    if (showStormTracks && trackedStormCells.isNotEmpty()) {
                        trackedStormCells.forEach { cell ->
                            val accent = stormSeverityColor(cell.severity, radarPaletteConfig)
                            val (cTx, cTy) = latLonToExactTile(cell.latitude, cell.longitude, zoomLevel)
                            val cPxX = (widthPx / 2f + (cTx - exactTileX) * tileSizePx).roundToInt()
                            val cPxY = (heightPx / 2f + (cTy - exactTileY) * tileSizePx).roundToInt()
                            if (cPxX in 16..(widthPx.toInt() - 96) && cPxY in 48..(heightPx.toInt() - 40)) {
                                val trendMarker = when (cell.trend) {
                                    StormCellTrend.INTENSIFYING -> " ▲"
                                    StormCellTrend.WEAKENING -> " ▼"
                                    StormCellTrend.STEADY -> ""
                                }
                                val badgeLabel = when {
                                    cell.arrival.isOverhead -> "${cell.label}$trendMarker • NOW"
                                    cell.arrival.willImpactTarget && cell.arrival.etaMinutes != null ->
                                        "${cell.label}$trendMarker • ${cell.arrival.etaMinutes}m"
                                    else -> "${cell.label}$trendMarker"
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .offset { IntOffset(cPxX - 44, cPxY - 38) }
                                        .minimumInteractiveComponentSize()
                                        .clickable { inspectedStormCell = cell }
                                        .testTag("radar_storm_cell_pin_${cell.id}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFF0A101D).copy(alpha = 0.94f),
                                        border = BorderStroke(1.5.dp, accent)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Bolt,
                                                contentDescription = "Inspect tracked storm cell ${cell.label}",
                                                tint = accent,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }

                            // Compact +15m, +30m, +60m arrival time pills along the projected vector
                            cell.waypoints
                                .filter { it.offsetMinutes == 15 || it.offsetMinutes == 30 || it.offsetMinutes == 60 }
                                .forEach { wp ->
                                    val (wTx, wTy) = latLonToExactTile(wp.latitude, wp.longitude, zoomLevel)
                                    val wPxX = (widthPx / 2f + (wTx - exactTileX) * tileSizePx).roundToInt()
                                    val wPxY = (heightPx / 2f + (wTy - exactTileY) * tileSizePx).roundToInt()
                                    if (wPxX in 24..(widthPx.toInt() - 68) && wPxY in 54..(heightPx.toInt() - 36)) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF080F1B).copy(alpha = 0.86f),
                                            border = BorderStroke(1.dp, accent.copy(alpha = 0.72f)),
                                            modifier = Modifier.offset { IntOffset(wPxX + 8, wPxY - 11) }
                                        ) {
                                            Text(
                                                text = "+${wp.offsetMinutes}m",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                        }
                    }

                    // Top-Left Live Status & Active Multi-Station HUD Pill (compact in Clean HUD mode)
                    val hudStatusLabel = if (selectedRadarStationIds.isNotEmpty()) {
                        val sitesText = selectedRadarStationIds.joinToString("+")
                        "LIVE • $sitesText (${selectedRadarProduct.code})"
                    } else {
                        currentFrame?.label ?: "SYNCING RADAR"
                    }
                    if (!isCleanHudMode) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .minimumInteractiveComponentSize()
                                .clickable { showProToolsSheet = true }
                                .testTag("radar_hud_status_pill")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedRadarStationIds.isNotEmpty()) PixelWarmPeach.copy(alpha = 0.75f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selectedRadarStationIds.isNotEmpty() || currentFrame?.isLiveOrNowcast == true) {
                                                    PixelWarmPeach
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                }
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = hudStatusLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Bottom-Left Distance Scale & Tap-to-Inspect Hint HUD
                        val kmPerTile = (40075.016686 * cos(Math.toRadians(centerLat)) / (1 shl zoomLevel)).coerceAtLeast(1.0)
                        val scaleDistanceLabel = if (preferences.useMph) {
                            "${(kmPerTile * 0.45 * 0.621371).roundToInt().coerceAtLeast(1)} mi"
                        } else {
                            "${(kmPerTile * 0.45).roundToInt().coerceAtLeast(1)} km"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.82f),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Z$zoomLevel • $scaleDistanceLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (pinInspection == null) "Tap map to inspect" else String.format(Locale.US, "%.2f°, %.2f°", centerLat, centerLon),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Bottom-Right Quick "Report" Button (48dp touch target)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .minimumInteractiveComponentSize()
                                .clickable { showQuickReportSheet = true }
                                .testTag("radar_quick_report_button")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = PixelWarmPeach,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AddLocationAlt,
                                        contentDescription = "Report local weather conditions on Radar",
                                        tint = Color(0xFF28180C),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (activeGroundTruthReport != null) "Reported" else "Report",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF28180C)
                                    )
                                }
                            }
                        }

                        // Slimmed Right-Side Floating Map Controls (5 clean controls instead of 7 stacked)
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RadarMapButton(
                                icon = Icons.Filled.Add,
                                contentDescription = "Zoom in radar",
                                onClick = { zoomLevel = (zoomLevel + 1).coerceAtMost(10) },
                                testTag = "radar_zoom_in"
                            )
                            RadarMapButton(
                                icon = Icons.Filled.Remove,
                                contentDescription = "Zoom out radar",
                                onClick = { zoomLevel = (zoomLevel - 1).coerceAtLeast(3) },
                                testTag = "radar_zoom_out"
                            )
                            RadarMapButton(
                                icon = Icons.Filled.MyLocation,
                                contentDescription = "Recenter radar on active station",
                                onClick = {
                                    centerLat = activeLocation.latitude
                                    centerLon = activeLocation.longitude
                                },
                                testTag = "radar_recenter"
                            )
                            RadarMapButton(
                                icon = Icons.Filled.Tune,
                                contentDescription = "Open Pro Radar Tools drawer",
                                onClick = { showProToolsSheet = true },
                                testTag = "radar_pro_tools_map_button"
                            )
                            RadarMapButton(
                                icon = if (isExpandedViewport) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = if (isExpandedViewport) "Compact radar view" else "Expand radar view",
                                onClick = { isExpandedViewport = !isExpandedViewport },
                                testTag = "radar_expand_toggle"
                            )
                        }
                    } else {
                        // Clutter-Free Clean HUD Floating Pill (Play/Pause + Timestamp + Show HUD)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = PixelCardBlack.copy(alpha = 0.86f),
                            border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                                .testTag("radar_clean_hud_floating_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = { isPlaying = !isPlaying },
                                    modifier = Modifier.testTag("radar_clean_hud_play_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause radar loop" else "Play radar loop",
                                        tint = PixelWarmPeach,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = hudStatusLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { isCleanHudMode = false }
                                        .testTag("radar_clean_hud_exit_button")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = PixelWarmTaupeFill,
                                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.65f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Visibility,
                                                contentDescription = "Show full radar HUD",
                                                tint = PixelWarmPeach,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Show HUD",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PixelWarmPeach,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive Tap-to-Inspect Radar Pin Card (shows NWS warning polygon match, storm ETA to pin & telemetry)
        if (pinInspection != null) {
            RadarPinInspectionCard(
                inspection = pinInspection,
                preferences = preferences,
                palette = radarPaletteConfig,
                onCenterOnPin = {
                    centerLat = pinInspection.latitude
                    centerLon = pinInspection.longitude
                },
                onOpenAlerts = onOpenAlerts,
                onInspectCell = { cell ->
                    inspectedStormCell = cell
                },
                onDismiss = { inspectedPinCoords = null }
            )
        }

        // Tactile Historical Radar Time-Slider, A-B Loop Bracket & Ruler-Tick Playback Bar
        val speedLabel = when (playbackSpeedIndex) {
            0 -> "0.5x"
            1 -> "1x"
            2 -> "2x"
            else -> "4x"
        }
        RadarLoopPlaybackControlBar(
            frames = frames,
            frameIndex = frameIndex,
            isPlaying = isPlaying,
            playbackSpeedLabel = speedLabel,
            frameDelayMs = speedOptions[playbackSpeedIndex].second,
            radarOpacity = radarOpacity,
            baseMapLabel = baseMapStyle.label,
            fieldOverlay = fieldOverlay,
            useFahrenheit = preferences.useFahrenheit,
            useMph = preferences.useMph,
            activeStationProduct = if (selectedRadarStationIds.isNotEmpty()) selectedRadarProduct else null,
            paletteConfig = radarPaletteConfig,
            supportsMultiHourArchive = radarMode == RadarSourceMode.NEXRAD_HD,
            historicalWindow = historicalWindow,
            pastOnlyMode = pastOnlyMode,
            loopRange = loopRange,
            loopDirection = loopDirection,
            onSelectHistoricalWindow = { window ->
                historicalWindow = window
            },
            onTogglePastOnlyMode = {
                pastOnlyMode = !pastOnlyMode
            },
            onSetLoopStart = {
                val norm = loopRange.normalized(frames.size)
                val newStart = frameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
                val newEnd = if (newStart > norm.endIndex) (frames.size - 1).coerceAtLeast(newStart) else norm.endIndex
                loopRange = HistoricalLoopRange(newStart, newEnd)
            },
            onSetLoopEnd = {
                val norm = loopRange.normalized(frames.size)
                val newEnd = frameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
                val newStart = if (newEnd < norm.startIndex) 0 else norm.startIndex
                loopRange = HistoricalLoopRange(newStart, newEnd)
            },
            onClearLoopRange = {
                loopRange = HistoricalLoopRange(0, (frames.size - 1).coerceAtLeast(0))
            },
            onToggleLoopDirection = {
                loopDirection = if (loopDirection == HistoricalLoopDirection.FORWARD) {
                    HistoricalLoopDirection.PING_PONG
                } else {
                    HistoricalLoopDirection.FORWARD
                }
                pingPongForward = true
            },
            onTogglePlayPause = { isPlaying = !isPlaying },
            onSelectFrame = { idx, pausePlayback ->
                if (pausePlayback) isPlaying = false
                frameIndex = idx.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            },
            onCycleSpeed = {
                playbackSpeedIndex = (playbackSpeedIndex + 1) % speedOptions.size
            },
            onOpacityChange = { radarOpacity = it }
        )

        // Active NWS Alert Polygon Quick Banner
        if (showAlertPolygons && alertsWithPolygons.isNotEmpty()) {
            ActivePolygonAlertBanner(
                alertsWithPolygons = alertsWithPolygons,
                onOpenAlerts = onOpenAlerts
            )
        }

        // Vector Storm Tracking Summary & Historical Replay Analysis Card
        StormTrackingSummaryCard(
            trackedCells = trackedStormCells,
            consensusWindFromDeg = bundle?.consensus?.windDirectionDeg,
            consensusWindSpeedKmh = bundle?.consensus?.windSpeedKmh,
            preferences = preferences,
            showStormTracks = showStormTracks,
            palette = radarPaletteConfig,
            activeFrameOffsetMinutes = activeFrameOffsetMinutes,
            historicalLookbackMinutes = activeHistoricalLookbackMinutes,
            targetLat = activeLocation.latitude,
            targetLon = activeLocation.longitude,
            onToggleStormTracks = { showStormTracks = !showStormTracks },
            onInspectCell = { cell ->
                centerLat = cell.latitude
                centerLon = cell.longitude
                zoomLevel = zoomLevel.coerceAtLeast(7)
                inspectedStormCell = cell
            }
        )

        // Rain Arrival Countdown & 15-Minute Intensity Timeline
        if (bundle != null && bundle.precipNowcast.isNotEmpty()) {
            RainArrivalTimelineCard(nowcast = bundle.precipNowcast)
        }

        // Radar AI Storm Assessment CTA (opt-in AI feature)
        if (showRadarAiButton) {
            FilledTonalButton(
                onClick = onAskAiAboutRadar,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = PixelWarmSand,
                    contentColor = Color(0xFF1A120A)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("radar_ai_analysis_button")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Analyze Incoming Storm Cells with AI",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
    }

    inspectedStation?.let { station ->
        RadarStationInspectorSheet(
            station = station,
            allStations = groundStations,
            consensusTempC = bundle?.consensus?.temperatureC,
            preferences = preferences,
            stationWeights = stationWeights,
            onUpdateStationWeights = onUpdateStationWeights,
            onCenterOnStation = {
                station.latitude?.let { centerLat = it }
                station.longitude?.let { centerLon = it }
                zoomLevel = zoomLevel.coerceAtLeast(8)
            },
            onDismiss = { inspectedStation = null }
        )
    }

    inspectedStormCell?.let { cell ->
        StormCellDetailSheet(
            cell = cell,
            preferences = preferences,
            palette = radarPaletteConfig,
            onCenterOnCell = {
                centerLat = cell.latitude
                centerLon = cell.longitude
                zoomLevel = zoomLevel.coerceAtLeast(7)
            },
            onDismiss = { inspectedStormCell = null }
        )
    }

    if (showQuickReportSheet) {
        QuickRadarReportSheet(
            locationName = activeLocation.name,
            existingReport = activeGroundTruthReport,
            encryptedMeshEnabled = encryptedMeshEnabled,
            meshSharingConfig = meshSharingConfig,
            isSignedIn = isSignedIn,
            onOpenEncryptedSharingSettings = onOpenEncryptedSharingSettings,
            onSelectCondition = { cond ->
                onSubmitRadarReport(cond, "Spot On")
            },
            onClearReport = onClearRadarReport,
            onDismiss = { showQuickReportSheet = false }
        )
    }

    if (showMultiStationSheet) {
        MultiStationRadarSheet(
            radarStations = nearbyRadarStations,
            selectedStationIds = selectedRadarStationIds,
            selectedProduct = selectedRadarProduct,
            showCompositeUnderlay = showCompositeUnderlay,
            showRadarTowersOnMap = showRadarTowers,
            useMph = preferences.useMph,
            onToggleStation = { stationId ->
                selectedRadarStationIds = RadarStationLayerEngine.toggleStationSelection(
                    currentSelectedIds = selectedRadarStationIds,
                    stationId = stationId
                )
            },
            onSelectStationsPreset = { ids ->
                selectedRadarStationIds = ids
            },
            onSelectProduct = { product ->
                selectedRadarProduct = product
                // Auto-hide reflectivity mosaic underlay when viewing Velocity or Dual-Pol CC so colors stay crisp
                if (product == RadarStationProduct.BASE_VELOCITY ||
                    product == RadarStationProduct.STORM_REL_VELOCITY ||
                    product == RadarStationProduct.CORRELATION_COEFF
                ) {
                    showCompositeUnderlay = false
                }
            },
            onToggleCompositeUnderlay = { showCompositeUnderlay = it },
            onToggleRadarTowersOnMap = { showRadarTowers = it },
            onCenterOnRadarStation = { tower ->
                centerLat = tower.latitude
                centerLon = tower.longitude
                zoomLevel = zoomLevel.coerceAtLeast(7)
            },
            onDismiss = { showMultiStationSheet = false }
        )
    }

    if (showProToolsSheet) {
        RadarProToolsSheet(
            radarMode = radarMode,
            baseMapStyle = baseMapStyle,
            fieldOverlay = fieldOverlay,
            radarOpacity = radarOpacity,
            showAlertPolygons = showAlertPolygons,
            alertPolygonCount = alertsWithPolygons.size,
            showStormTracks = showStormTracks,
            trackedStormCount = trackedStormCells.size,
            showStationPins = showStationPins,
            groundStationCount = groundStations.size,
            showWindFlow = showWindFlow,
            showHudRings = showHudRings,
            selectedRadarStationCount = selectedRadarStationIds.size,
            nearbyRadarStationCount = nearbyRadarStations.size,
            selectedRadarProduct = selectedRadarProduct,
            radarPaletteConfig = radarPaletteConfig,
            radarAlertAudioConfig = radarAlertAudioConfig,
            onSelectRadarMode = { radarMode = it },
            onSelectBaseMapStyle = { baseMapStyle = it },
            onSelectFieldOverlay = { fieldOverlay = it },
            onOpacityChange = { radarOpacity = it },
            onToggleAlertPolygons = { showAlertPolygons = !showAlertPolygons },
            onToggleStormTracks = { showStormTracks = !showStormTracks },
            onToggleStationPins = { showStationPins = !showStationPins },
            onToggleWindFlow = { showWindFlow = !showWindFlow },
            onToggleHudRings = { showHudRings = !showHudRings },
            onOpenMultiStationSheet = { showMultiStationSheet = true },
            onOpenRadarPaletteSettings = onOpenRadarPaletteSettings,
            onOpenStormAudioSettings = onOpenStormAudioSettings,
            onDismiss = { showProToolsSheet = false }
        )
    }
}

@Composable
private fun RadarMapButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun latLonToExactTile(latDeg: Double, lonDeg: Double, zoom: Int): Pair<Double, Double> {
    val n = (1 shl zoom).toDouble()
    val x = ((lonDeg + 180.0) / 360.0) * n
    val latRad = Math.toRadians(latDeg.coerceIn(-85.0511, 85.0511))
    val y = (1.0 - asinh(tan(latRad)) / PI) / 2.0 * n
    return x to y
}

private fun exactTileToLatLon(tileX: Double, tileY: Double, zoom: Int): Pair<Double, Double> {
    val n = (1 shl zoom).toDouble()
    val lonDeg = (tileX / n) * 360.0 - 180.0
    val latRad = atan(sinh(PI * (1.0 - 2.0 * tileY / n)))
    val latDeg = Math.toDegrees(latRad)
    return latDeg to lonDeg
}

private fun formatEpochTime(epochSeconds: Long): String {
    return try {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochSeconds * 1000L))
    } catch (_: Exception) {
        "Live"
    }
}

private fun formatMillisTime(millis: Long): String {
    return try {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
    } catch (_: Exception) {
        "Live"
    }
}
