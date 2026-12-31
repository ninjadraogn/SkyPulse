package com.example.ui.forecast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.ai.AiFeatureConfig
import com.example.data.firebase.SavedLocationDoc
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.weather.AlertAcknowledgementHelper
import com.example.data.weather.DailyForecastItem
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.ForecastSource
import com.example.data.weather.GeoLocation
import com.example.data.weather.GroundTruthReport
import com.example.data.weather.ModelHourlyProjection
import com.example.data.weather.OfflineWeatherCache
import com.example.data.weather.PersonalStationConfig
import com.example.data.weather.PwsSyncState
import com.example.data.weather.SevereAlert
import com.example.data.weather.SkyLabsEngine
import com.example.data.weather.SmartCardVisibilityConfig
import com.example.data.weather.SmartCardVisibilityEngine
import com.example.data.weather.StationReading
import com.example.data.weather.StationSourceType
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.SummaryTone
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WeatherFormatters
import com.example.ui.DailyAiSummaryUi
import com.example.ui.VoiceStatusUi
import com.example.ui.WeatherUiState
import com.example.ui.components.AddCardsDrawerSheet
import com.example.ui.components.FeatureHelpIconButton
import com.example.ui.components.ForecastInlineEditBanner
import com.example.ui.components.ModularForecastCardWrapper
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmSand
import com.example.ui.theme.PixelWarmTaupeFill
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastScreen(
    weatherState: WeatherUiState,
    isRefreshing: Boolean,
    isShowingOfflineCache: Boolean = false,
    offlineCacheTimestampMillis: Long? = null,
    preferences: UserPreferencesDoc,
    stationWeights: StationWeightConfig,
    selectedSource: ForecastSource,
    summaryTone: SummaryTone,
    layoutConfig: ForecastLayoutConfig,
    savedLocations: List<SavedLocationDoc>,
    savedLocationPreviews: Map<String, com.example.data.weather.SavedLocationPreview> = emptyMap(),
    homeLocationId: String?,
    isActiveLocationSaved: Boolean,
    dailyAiSummary: DailyAiSummaryUi,
    aiConfig: AiFeatureConfig = AiFeatureConfig(),
    personalStationConfig: PersonalStationConfig = PersonalStationConfig(),
    pwsState: PwsSyncState = PwsSyncState.Disconnected,
    activeGroundTruthReport: GroundTruthReport?,
    encryptedMeshEnabled: Boolean = false,
    meshSharingConfig: com.example.data.mesh.MeshSharingConfig = com.example.data.mesh.MeshSharingConfig(),
    isSignedIn: Boolean = false,
    hasCirclePassphrase: Boolean = false,
    regionalMeshSnapshot: com.example.data.mesh.RegionalMeshSnapshot? = null,
    voiceStatus: VoiceStatusUi,
    onSelectForecastSource: (ForecastSource) -> Unit,
    onUpdateStationWeights: (StationWeightConfig) -> Unit,
    onUpdateLayoutConfig: (ForecastLayoutConfig) -> Unit = {},
    onOpenLayoutCustomizer: () -> Unit,
    onOpenPwsSettings: () -> Unit = {},
    onOpenCommunityNetworks: () -> Unit = {},
    onOpenEncryptedSharingSettings: () -> Unit = {},
    onRefreshPws: () -> Unit = {},
    onSelectLocation: (GeoLocation) -> Unit,
    onSwipeSavedLocation: (Int) -> Unit,
    onOpenLocationManager: () -> Unit,
    onReadConditionsAloud: () -> Unit,
    onReadTextAloud: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceControlClick: () -> Unit,
    onRefreshAiSummary: () -> Unit,
    onSubmitGroundTruth: (String, String, String?, String?) -> Unit,
    onClearGroundTruth: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenPrecipitationMap: () -> Unit = onOpenRadar,
    onOpenMetricDetail: (BentoMetricDetailType) -> Unit = {},
    acknowledgedAlerts: Map<String, String> = emptyMap(),
    onAcknowledgeAlert: (SevereAlert) -> Unit = {},
    onAcknowledgeAllAlerts: (List<SevereAlert>) -> Unit = {},
    smartCardVisibilityConfig: SmartCardVisibilityConfig = SmartCardVisibilityConfig(),
    onUpdateSmartCardVisibilityConfig: (SmartCardVisibilityConfig) -> Unit = {},
    onOpenSmartCardsSettings: () -> Unit = {},
    onDeepAnalysisClick: () -> Unit,
    onToggleSaveCurrentLocation: () -> Unit,
    onRetry: () -> Unit
) {
    when (weatherState) {
        is WeatherUiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = PixelWarmPeach)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Syncing METAR, ECMWF, NOAA & ICON stations...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        is WeatherUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = PixelCardBlack
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = PixelCoralAlert,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Station Telemetry Offline",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = weatherState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PixelWarmPeach,
                                contentColor = Color(0xFF28180C)
                            ),
                            modifier = Modifier.testTag("retry_weather_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Retry Telemetry")
                        }
                    }
                }
            }
        }

        is WeatherUiState.Success -> {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRetry,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("forecast_pull_to_refresh")
            ) {
                ForecastContent(
                    bundle = weatherState.bundle,
                    isShowingOfflineCache = isShowingOfflineCache,
                    offlineCacheTimestampMillis = offlineCacheTimestampMillis,
                    useFahrenheit = preferences.useFahrenheit,
                    useMph = preferences.useMph,
                    stationWeights = stationWeights,
                    selectedSource = selectedSource,
                    summaryTone = summaryTone,
                    layoutConfig = layoutConfig,
                    savedLocations = savedLocations,
                    savedLocationPreviews = savedLocationPreviews,
                    homeLocationId = homeLocationId,
                    isActiveLocationSaved = isActiveLocationSaved,
                    dailyAiSummary = dailyAiSummary,
                    aiConfig = aiConfig,
                    personalStationConfig = personalStationConfig,
                    pwsState = pwsState,
                    activeGroundTruthReport = activeGroundTruthReport,
                    encryptedMeshEnabled = encryptedMeshEnabled,
                    meshSharingConfig = meshSharingConfig,
                    isSignedIn = isSignedIn,
                    hasCirclePassphrase = hasCirclePassphrase,
                    regionalMeshSnapshot = regionalMeshSnapshot,
                    voiceStatus = voiceStatus,
                    onSelectForecastSource = onSelectForecastSource,
                    onUpdateStationWeights = onUpdateStationWeights,
                    onUpdateLayoutConfig = onUpdateLayoutConfig,
                    onOpenLayoutCustomizer = onOpenLayoutCustomizer,
                    onOpenPwsSettings = onOpenPwsSettings,
                    onOpenCommunityNetworks = onOpenCommunityNetworks,
                    onOpenEncryptedSharingSettings = onOpenEncryptedSharingSettings,
                    onRefreshPws = onRefreshPws,
                    onSelectLocation = onSelectLocation,
                    onSwipeSavedLocation = onSwipeSavedLocation,
                    onOpenLocationManager = onOpenLocationManager,
                    onReadConditionsAloud = onReadConditionsAloud,
                    onReadTextAloud = onReadTextAloud,
                    onStopSpeaking = onStopSpeaking,
                    onVoiceControlClick = onVoiceControlClick,
                    onRefreshAiSummary = onRefreshAiSummary,
                    onSubmitGroundTruth = onSubmitGroundTruth,
                    onClearGroundTruth = onClearGroundTruth,
                    onOpenAlerts = onOpenAlerts,
                    onOpenRadar = onOpenRadar,
                    onOpenPrecipitationMap = onOpenPrecipitationMap,
                    onOpenMetricDetail = onOpenMetricDetail,
                    acknowledgedAlerts = acknowledgedAlerts,
                    onAcknowledgeAlert = onAcknowledgeAlert,
                    onAcknowledgeAllAlerts = onAcknowledgeAllAlerts,
                    smartCardVisibilityConfig = smartCardVisibilityConfig,
                    onUpdateSmartCardVisibilityConfig = onUpdateSmartCardVisibilityConfig,
                    onOpenSmartCardsSettings = onOpenSmartCardsSettings,
                    onDeepAnalysisClick = onDeepAnalysisClick,
                    onToggleSaveCurrentLocation = onToggleSaveCurrentLocation,
                    onRetry = onRetry
                )
            }
        }
    }
}

@Composable
private fun ForecastContent(
    bundle: WeatherBundle,
    isShowingOfflineCache: Boolean,
    offlineCacheTimestampMillis: Long?,
    useFahrenheit: Boolean,
    useMph: Boolean,
    stationWeights: StationWeightConfig,
    selectedSource: ForecastSource,
    summaryTone: SummaryTone,
    layoutConfig: ForecastLayoutConfig,
    savedLocations: List<SavedLocationDoc>,
    savedLocationPreviews: Map<String, com.example.data.weather.SavedLocationPreview>,
    homeLocationId: String?,
    isActiveLocationSaved: Boolean,
    dailyAiSummary: DailyAiSummaryUi,
    aiConfig: AiFeatureConfig,
    personalStationConfig: PersonalStationConfig,
    pwsState: PwsSyncState,
    activeGroundTruthReport: GroundTruthReport?,
    encryptedMeshEnabled: Boolean,
    meshSharingConfig: com.example.data.mesh.MeshSharingConfig,
    isSignedIn: Boolean,
    hasCirclePassphrase: Boolean,
    regionalMeshSnapshot: com.example.data.mesh.RegionalMeshSnapshot?,
    voiceStatus: VoiceStatusUi,
    onSelectForecastSource: (ForecastSource) -> Unit,
    onUpdateStationWeights: (StationWeightConfig) -> Unit,
    onUpdateLayoutConfig: (ForecastLayoutConfig) -> Unit,
    onOpenLayoutCustomizer: () -> Unit,
    onOpenPwsSettings: () -> Unit,
    onOpenCommunityNetworks: () -> Unit,
    onOpenEncryptedSharingSettings: () -> Unit,
    onRefreshPws: () -> Unit,
    onSelectLocation: (GeoLocation) -> Unit,
    onSwipeSavedLocation: (Int) -> Unit,
    onOpenLocationManager: () -> Unit,
    onReadConditionsAloud: () -> Unit,
    onReadTextAloud: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceControlClick: () -> Unit,
    onRefreshAiSummary: () -> Unit,
    onSubmitGroundTruth: (String, String, String?, String?) -> Unit,
    onClearGroundTruth: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenPrecipitationMap: () -> Unit,
    onOpenMetricDetail: (BentoMetricDetailType) -> Unit,
    acknowledgedAlerts: Map<String, String>,
    onAcknowledgeAlert: (SevereAlert) -> Unit,
    onAcknowledgeAllAlerts: (List<SevereAlert>) -> Unit,
    smartCardVisibilityConfig: SmartCardVisibilityConfig,
    onUpdateSmartCardVisibilityConfig: (SmartCardVisibilityConfig) -> Unit,
    onOpenSmartCardsSettings: () -> Unit,
    onDeepAnalysisClick: () -> Unit,
    onToggleSaveCurrentLocation: () -> Unit,
    onRetry: () -> Unit
) {
    val c = bundle.consensus
    val useImperial = useMph || useFahrenheit
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var selectedDayDetail by remember { mutableStateOf<DailyForecastItem?>(null) }
    var showGroundTruthSheet by remember { mutableStateOf(false) }
    var isEditMode by remember { mutableStateOf(false) }
    var customizerCardId by remember { mutableStateOf<ForecastCardId?>(null) }
    var showAddCardsDrawer by remember { mutableStateOf(false) }
    var draggedCardId by remember { mutableStateOf<ForecastCardId?>(null) }
    var dragGrabOffsetFromCenter by remember { mutableStateOf(Offset.Zero) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var lastSwapTimeMillis by remember { mutableLongStateOf(0L) }
    var listViewportBounds by remember { mutableStateOf(Rect.Zero) }
    val itemBounds = remember { mutableStateMapOf<ForecastCardId, Rect>() }
    val haptic = LocalHapticFeedback.current

    // Auto-scroll smoothly when dragging a tile near the top or bottom edge of the viewport
    LaunchedEffect(draggedCardId) {
        if (draggedCardId == null) return@LaunchedEffect
        while (draggedCardId != null) {
            val topEdge = listViewportBounds.top + 140f
            val bottomEdge = listViewportBounds.bottom - 140f
            val scrollDelta = when {
                listViewportBounds.height <= 0f -> 0f
                dragPointerRoot.y < topEdge -> -((topEdge - dragPointerRoot.y) * 0.16f).coerceIn(6f, 28f)
                dragPointerRoot.y > bottomEdge -> ((dragPointerRoot.y - bottomEdge) * 0.16f).coerceIn(6f, 28f)
                else -> 0f
            }
            if (scrollDelta != 0f) {
                listState.scrollBy(scrollDelta)
            }
            delay(16L)
        }
    }

    val skyLabsForecast = remember(bundle) { SkyLabsEngine.compute(bundle) }
    val normalizedLayout = remember(layoutConfig) { layoutConfig.normalized() }
    val normalizedSmartConfig = remember(smartCardVisibilityConfig) { smartCardVisibilityConfig.normalized() }
    val activeVisibleCards = remember(normalizedLayout, aiConfig.isDailySummaryActive, bundle.hourly, bundle.daily) {
        normalizedLayout.visibleCards().filter { card ->
            when (card) {
                ForecastCardId.AI_SUMMARY -> aiConfig.isDailySummaryActive
                ForecastCardId.HOURLY -> bundle.hourly.isNotEmpty()
                ForecastCardId.OUTDOOR_PLANNER -> bundle.hourly.isNotEmpty()
                ForecastCardId.TREND_CHART -> bundle.hourly.size >= 2
                ForecastCardId.TEN_DAY -> bundle.daily.isNotEmpty()
                else -> true
            }
        }
    }
    val smartEvaluations = remember(bundle, skyLabsForecast, normalizedSmartConfig) {
        SmartCardVisibilityEngine.evaluateAll(bundle, skyLabsForecast, normalizedSmartConfig)
    }
    val autoHiddenCards = remember(activeVisibleCards, bundle, skyLabsForecast, normalizedSmartConfig) {
        if (!normalizedSmartConfig.masterEnabled) {
            emptyList()
        } else {
            activeVisibleCards.filterNot { card ->
                SmartCardVisibilityEngine.shouldDisplayCard(card, bundle, skyLabsForecast, normalizedSmartConfig)
            }
        }
    }
    val displayedCards = remember(activeVisibleCards, autoHiddenCards, isEditMode) {
        if (isEditMode || autoHiddenCards.isEmpty()) {
            activeVisibleCards
        } else {
            val filtered = activeVisibleCards.filterNot { it in autoHiddenCards }
            if (filtered.isNotEmpty()) filtered else activeVisibleCards.take(1)
        }
    }

    val unacknowledgedAlerts = remember(bundle.alerts, acknowledgedAlerts) {
        bundle.alerts.filterNot { AlertAcknowledgementHelper.isAcknowledged(it, acknowledgedAlerts) }
    }

    val renderModularCard: @Composable (ForecastCardId) -> Unit = { cardId ->
        val canRemove = activeVisibleCards.size > 1
        val isThisDragging = draggedCardId == cardId
        val cardOptions = normalizedLayout.optionsFor(cardId)
        val curCenter = itemBounds[cardId]?.center
        val dragTx = if (isThisDragging && curCenter != null) {
            dragPointerRoot.x - dragGrabOffsetFromCenter.x - curCenter.x
        } else 0f
        val dragTy = if (isThisDragging && curCenter != null) {
            dragPointerRoot.y - dragGrabOffsetFromCenter.y - curCenter.y
        } else 0f

        val detailNote = when (cardId) {
            ForecastCardId.WEATHER_BRIEF -> "Tap the header to expand or collapse today's briefing."
            ForecastCardId.MINUTECAST -> "Tap to inspect full hourly & daily precipitation totals."
            ForecastCardId.AI_SUMMARY -> "Generated using your ${summaryTone.label.lowercase(Locale.US)} tone setting."
            ForecastCardId.PERSONAL_STATION -> "Connect or adjust sensors in Weather Station settings."
            ForecastCardId.FORECAST_SOURCE -> "Compare ECMWF, NOAA GFS & ICON side by side."
            ForecastCardId.HOURLY -> if (cardOptions.itemLimit > 0) "Showing next ${cardOptions.itemLimit} hours." else "Showing full hourly & uncertainty curve."
            ForecastCardId.TEN_DAY -> if (cardOptions.itemLimit > 0) "Showing ${cardOptions.itemLimit}-day outlook · tap any day for details." else "Tap any day for hourly temperature & rain curves."
            ForecastCardId.WEATHER_MAP -> "Tap preview to open the full interactive radar map."
            ForecastCardId.POLLEN_CARD -> "Grass, tree & weed pollen levels · tap for breakdown."
            ForecastCardId.MOON_ASTRONOMY -> "Also included inside Sunrise, sunset & moon · tap to open full view."
            ForecastCardId.SKY_LABS -> "Estimated from cloud cover, visibility & sun angle."
            ForecastCardId.STATION_CONSENSUS -> "Adjust weights to bias consensus toward trusted stations."
            ForecastCardId.OUTDOOR_PLANNER -> "Scored from rain risk, wind, UV & comfortable temperatures."
            ForecastCardId.WHAT_TO_WEAR -> "Layers and gear suggestions based on live feel, rain & UV."
            ForecastCardId.TREND_CHART -> "Tap or slide across the chart to inspect any hour."
            ForecastCardId.GROUND_TRUTH -> if (encryptedMeshEnabled) "Encrypted mesh sharing is enabled for your zone." else "Stored privately on this device unless sharing is enabled."
            else -> null
        }

        val inspectStationsAction: () -> Unit = {
            if (ForecastCardId.STATION_CONSENSUS in normalizedLayout.hidden) {
                showAddCardsDrawer = true
            } else {
                scope.launch {
                    val targetIdx = (listState.layoutInfo.totalItemsCount - 3).coerceAtLeast(0)
                    listState.animateScrollToItem(targetIdx)
                }
            }
        }

        ModularForecastCardWrapper(
            cardId = cardId,
            isEditMode = isEditMode,
            isDragging = isThisDragging,
            dragTranslationX = dragTx,
            dragTranslationY = dragTy,
            canRemove = canRemove,
            cardOptions = cardOptions,
            detailNote = detailNote,
            onBoundsChanged = { rect -> itemBounds[cardId] = rect },
            onCustomize = { customizerCardId = cardId },
            onEnterEditMode = { isEditMode = true },
            onDragStart = { startLocalOffset ->
                val bounds = itemBounds[cardId]
                val startRoot = if (bounds != null) bounds.topLeft + startLocalOffset else Offset.Zero
                dragGrabOffsetFromCenter = if (bounds != null) startRoot - bounds.center else Offset.Zero
                dragPointerRoot = startRoot
                lastSwapTimeMillis = 0L
                draggedCardId = cardId
            },
            onDragDelta = { dragAmount ->
                if (draggedCardId == cardId) {
                    dragPointerRoot += dragAmount
                    val now = System.currentTimeMillis()
                    if (now - lastSwapTimeMillis > 160L) {
                        val hitTarget = itemBounds.entries.firstOrNull { (otherId, rect) ->
                            otherId != cardId &&
                                otherId in activeVisibleCards &&
                                rect.contains(dragPointerRoot)
                        }?.key
                        if (hitTarget != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastSwapTimeMillis = now
                            onUpdateLayoutConfig(normalizedLayout.moveCardToTarget(cardId, hitTarget))
                        }
                    }
                }
            },
            onDragEnd = {
                if (draggedCardId == cardId) {
                    draggedCardId = null
                    dragGrabOffsetFromCenter = Offset.Zero
                }
            },
            onRemove = {
                onUpdateLayoutConfig(normalizedLayout.hideCard(cardId))
            }
        ) {
            when (cardId) {
                ForecastCardId.WEATHER_BRIEF -> PixelWeatherBriefCard(
                    bundle = bundle,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    aiSummaryOverride = if (aiConfig.isDailySummaryActive) dailyAiSummary.summaryText else null
                )

                ForecastCardId.MINUTECAST -> PixelMinutePrecipTimelineCard(
                    bundle = bundle,
                    useImperial = useImperial,
                    onOpenPrecipDetail = { onOpenMetricDetail(BentoMetricDetailType.PRECIPITATION) }
                )

                ForecastCardId.AI_SUMMARY -> PixelDailyAiSummaryCard(
                    summaryState = dailyAiSummary,
                    summaryTone = summaryTone,
                    onReadAloud = onReadTextAloud,
                    onRefresh = onRefreshAiSummary
                )

                ForecastCardId.PERSONAL_STATION -> MyWeatherStationCard(
                    config = personalStationConfig,
                    pwsState = pwsState,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    onOpenSettings = onOpenPwsSettings,
                    onRefresh = onRefreshPws
                )

                ForecastCardId.FORECAST_SOURCE -> PixelForecastSourceAndCompareCard(
                    selectedSource = selectedSource,
                    stations = bundle.stations,
                    modelProjections = bundle.modelProjections,
                    agreementPercent = c.agreementScorePercent,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    onSelectSource = onSelectForecastSource
                )

                ForecastCardId.HOURLY -> PixelHourlyForecastCard(
                    hourly = if (cardOptions.itemLimit > 0) bundle.hourly.take(cardOptions.itemLimit) else bundle.hourly,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    isDayNow = c.isDay,
                    modelProjections = bundle.modelProjections,
                    activeSource = selectedSource
                )

                ForecastCardId.OUTDOOR_PLANNER -> OutdoorPlannerCard(
                    bundle = bundle,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    showDetails = cardOptions.showDetails,
                    compact = cardOptions.compact
                )

                ForecastCardId.WHAT_TO_WEAR -> WhatToWearCard(
                    bundle = bundle,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    showDetails = cardOptions.showDetails,
                    compact = cardOptions.compact
                )

                ForecastCardId.TREND_CHART -> InteractiveTrendChartCard(
                    bundle = bundle,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    showDetails = cardOptions.showDetails,
                    compact = cardOptions.compact
                )

                ForecastCardId.TEN_DAY -> PixelTenDayForecastCard(
                    daily = if (cardOptions.itemLimit > 0) bundle.daily.take(cardOptions.itemLimit) else bundle.daily,
                    useFahrenheit = useFahrenheit,
                    onDayClick = { selectedDayDetail = it }
                )

                ForecastCardId.PRECIP_TILE -> PixelPrecipitationQuickTile(
                    bundle = bundle,
                    useImperial = useImperial,
                    onOpenPrecipitationDetail = {
                        if (!isEditMode) onOpenMetricDetail(BentoMetricDetailType.PRECIPITATION)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                ForecastCardId.CONSENSUS_TILE -> PixelConsensusQuickTile(
                    bundle = bundle,
                    onInspectStations = {
                        if (!isEditMode) inspectStationsAction()
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                ForecastCardId.WIND_TILE -> PixelWindCircleTile(
                    windSpeedKmh = c.windSpeedKmh,
                    windDirectionDeg = c.windDirectionDeg,
                    useMph = useMph,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.WIND) }
                )

                ForecastCardId.SUN_MOON_TILE -> PixelSunriseSunsetTile(
                    daylight = bundle.daylight,
                    nowMillis = bundle.fetchedAtMillis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.SUNRISE_SUNSET) }
                )

                ForecastCardId.UV_TILE -> PixelUvCookieTile(
                    uvIndex = c.uvIndex,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.UV) }
                )

                ForecastCardId.AIR_QUALITY_TILE -> PixelAirQualityTile(
                    airQuality = bundle.airQuality,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.AIR_QUALITY) }
                )

                ForecastCardId.VISIBILITY_TILE -> PixelVisibilityCircleTile(
                    visibilityKm = c.visibilityKm,
                    useImperial = useImperial,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.VISIBILITY) }
                )

                ForecastCardId.HUMIDITY_TILE -> PixelHumidityWaveTile(
                    humidityPercent = c.humidityPercent,
                    dewPointC = c.dewPointC,
                    useFahrenheit = useFahrenheit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.HUMIDITY) }
                )

                ForecastCardId.PRESSURE_TILE -> PixelPressureGaugeTile(
                    pressureHpa = c.pressureHpa,
                    useImperial = useImperial,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.PRESSURE) }
                )

                ForecastCardId.CLOUD_GUSTS_TILE -> PixelCloudAndGustsTile(
                    cloudCoverPercent = c.cloudCoverPercent,
                    windGustKmh = c.windGustKmh,
                    useMph = useMph,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .clickable(enabled = !isEditMode) { onOpenMetricDetail(BentoMetricDetailType.CLOUD_GUSTS) }
                )

                ForecastCardId.POLLEN_CARD -> PixelPollenPillCard(
                    airQuality = bundle.airQuality,
                    onClick = { if (!isEditMode) onOpenMetricDetail(BentoMetricDetailType.POLLEN) }
                )

                ForecastCardId.SKY_LABS -> PixelSkyLabsCard(
                    labs = skyLabsForecast,
                    onOpenAlertRules = onOpenAlerts
                )

                ForecastCardId.WEATHER_MAP -> PixelWeatherMapPreviewCard(
                    bundle = bundle,
                    onOpenRadar = onOpenPrecipitationMap
                )

                ForecastCardId.MOON_ASTRONOMY -> PixelMoonAstronomyCard(
                    daylight = bundle.daylight,
                    nowMillis = bundle.fetchedAtMillis,
                    cloudCoverPercent = c.cloudCoverPercent,
                    visibilityKm = c.visibilityKm,
                    compact = cardOptions.compact,
                    showDetails = cardOptions.showDetails,
                    onOpenSunAndMoon = { onOpenMetricDetail(BentoMetricDetailType.SUNRISE_SUNSET) }
                )

                ForecastCardId.STATION_CONSENSUS -> PixelMultiStationConsensusCard(
                    stations = if (cardOptions.itemLimit > 0) bundle.stations.take(cardOptions.itemLimit) else bundle.stations,
                    agreementPercent = c.agreementScorePercent,
                    tempSpreadC = c.tempSpreadC,
                    stationWeights = stationWeights,
                    useFahrenheit = useFahrenheit,
                    useMph = useMph,
                    showAiAnalysisButton = aiConfig.isCopilotChatActive,
                    onUpdateStationWeights = onUpdateStationWeights,
                    onOpenCommunityNetworks = onOpenCommunityNetworks,
                    onDeepAnalysisClick = onDeepAnalysisClick
                )

                ForecastCardId.GROUND_TRUTH -> PixelGroundTruthCheckInCard(
                    existingReport = activeGroundTruthReport,
                    stationConditionTitle = c.conditionTitle,
                    encryptedMeshEnabled = encryptedMeshEnabled,
                    meshSharingConfig = meshSharingConfig,
                    isSignedIn = isSignedIn,
                    hasCirclePassphrase = hasCirclePassphrase,
                    regionalMeshSnapshot = regionalMeshSnapshot,
                    onOpenReportSheet = { showGroundTruthSheet = true },
                    onOpenEncryptedSharingSettings = onOpenEncryptedSharingSettings,
                    onClearReport = onClearGroundTruth
                )
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columnCapacity = if (maxWidth >= 680.dp) 4 else 2
        val horizontalPadding = if (maxWidth >= 900.dp) 24.dp else 16.dp
        val packedRows = remember(displayedCards, columnCapacity) {
            val rows = mutableListOf<List<ForecastCardId>>()
            var currentRow = mutableListOf<ForecastCardId>()
            var usedSpan = 0
            for (card in displayedCards) {
                val cardSpan = card.span.coerceIn(1, columnCapacity)
                if (usedSpan + cardSpan > columnCapacity && currentRow.isNotEmpty()) {
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                    usedSpan = 0
                }
                currentRow.add(card)
                usedSpan += cardSpan
                if (usedSpan >= columnCapacity) {
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                    usedSpan = 0
                }
            }
            if (currentRow.isNotEmpty()) rows.add(currentRow)
            rows
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { listViewportBounds = it.boundsInRoot() },
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isShowingOfflineCache) {
                item(key = "offline_cache_banner") {
                    val ageLabel = OfflineWeatherCache.formatAgeLabel(
                        offlineCacheTimestampMillis ?: bundle.fetchedAtMillis
                    )
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PixelCardBlack.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_cache_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudOff,
                                    contentDescription = "Offline cached forecast",
                                    tint = PixelWarmPeach,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Offline • $ageLabel",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Showing last cached forecast for this city",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.68f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(
                                onClick = onRetry,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("offline_banner_retry_button")
                            ) {
                                Text("Retry", color = PixelWarmPeach, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // 1. Open-Sky Swipeable Pixel Weather Hero Header (always pinned at top)
            item(key = "pixel_open_sky_hero") {
                PixelOpenSkyHero(
                    bundle = bundle,
                    useFahrenheit = useFahrenheit,
                    isSaved = isActiveLocationSaved,
                    showVoiceAiPill = aiConfig.isVoiceCommandsActive,
                    voiceStatus = voiceStatus,
                    savedLocations = savedLocations,
                    savedLocationPreviews = savedLocationPreviews,
                    homeLocationId = homeLocationId,
                    onSelectLocation = onSelectLocation,
                    onSwipeSavedLocation = onSwipeSavedLocation,
                    onOpenLocationManager = onOpenLocationManager,
                    onToggleSaveCurrentLocation = onToggleSaveCurrentLocation,
                    onReadConditionsAloud = onReadConditionsAloud,
                    onStopSpeaking = onStopSpeaking,
                    onVoiceControlClick = onVoiceControlClick
                )
            }

            // Severe Weather Alert Banner (auto-hidden once acknowledged unless issuing agency updates it)
            if (unacknowledgedAlerts.isNotEmpty()) {
                item(key = "severe_alert_banner") {
                    val primaryAlert = unacknowledgedAlerts.first()
                    val isUpdated = AlertAcknowledgementHelper.wasUpdatedSinceAcknowledge(primaryAlert, acknowledgedAlerts)
                    PixelSevereAlertCard(
                        alert = primaryAlert,
                        totalCount = unacknowledgedAlerts.size,
                        isUpdated = isUpdated,
                        onAcknowledge = { onAcknowledgeAlert(primaryAlert) },
                        onAcknowledgeAll = if (unacknowledgedAlerts.size > 1) {
                            { onAcknowledgeAllAlerts(unacknowledgedAlerts) }
                        } else null,
                        onClick = onOpenAlerts
                    )
                }
            }

            // Inline Layout Edit Mode Banner (triggered by pressing & holding any card/tile or tapping Reorder)
            if (isEditMode) {
                item(key = "forecast_inline_edit_banner") {
                    ForecastInlineEditBanner(
                        hiddenCount = normalizedLayout.hidden.size,
                        onAddCards = { showAddCardsDrawer = true },
                        onOpenPresets = onOpenLayoutCustomizer,
                        onDone = {
                            draggedCardId = null
                            dragGrabOffsetFromCenter = Offset.Zero
                            isEditMode = false
                        }
                    )
                }
            }

            // Freeform span-packed grid: half-width tiles pair cleanly on phones (2 cols) and tablets (4 cols)
            packedRows.forEach { rowCards ->
                val rowKey = "modular_row_${rowCards.joinToString("_") { it.name }}"
                val rowContainsDragged = draggedCardId != null && rowCards.any { it == draggedCardId }
                val usedSpan = rowCards.sumOf { it.span.coerceIn(1, columnCapacity) }
                item(key = rowKey) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (rowContainsDragged) 20f else 0f)
                            .animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        rowCards.forEach { cardId ->
                            val itemWeight = cardId.span.coerceIn(1, columnCapacity).toFloat()
                            Box(
                                modifier = Modifier
                                    .weight(itemWeight)
                                    .zIndex(if (draggedCardId == cardId) 30f else 0f)
                            ) {
                                renderModularCard(cardId)
                            }
                        }
                        if (usedSpan < columnCapacity) {
                            Spacer(modifier = Modifier.weight((columnCapacity - usedSpan).toFloat()))
                        }
                    }
                }
            }

        // Footer Row: Quick Tip + Add Cards Drawer + Edit Mode + Saved Cities
        item(key = "pixel_footer_pill") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (autoHiddenCards.isNotEmpty() && !isEditMode) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = PixelCardBlack.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.38f)),
                        modifier = Modifier
                            .clickable(onClick = onOpenSmartCardsSettings)
                            .testTag("smart_auto_hidden_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${autoHiddenCards.size} calm card${if (autoHiddenCards.size == 1) "" else "s"} auto-hidden · Rules",
                                style = MaterialTheme.typography.labelLarge,
                                color = PixelWarmPeach,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = "Tip: Press, hold & drag any card to reorder, or customize Smart rules",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.58f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = PixelCardBlack,
                        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.48f)),
                        modifier = Modifier
                            .clickable { showAddCardsDrawer = true }
                            .testTag("open_add_cards_drawer_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = PixelWarmPeach,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (normalizedLayout.hidden.isNotEmpty()) {
                                    "Add Cards (${normalizedLayout.hidden.size})"
                                } else {
                                    "Cards"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = PixelWarmPeach
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (isEditMode) PixelWarmTaupeFill else PixelCardBlack,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .clickable { isEditMode = !isEditMode }
                            .testTag("toggle_inline_edit_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DashboardCustomize,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isEditMode) "Done" else "Reorder",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = PixelWarmPeach,
                        modifier = Modifier
                            .clickable(onClick = onOpenLocationManager)
                            .testTag("skypulse_footer_pill")
                    ) {
                        Text(
                            text = "Cities",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF28180C),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        }
        }
    }

    // Drill-down Modal Sheets
    selectedDayDetail?.let { day ->
        DailyForecastDetailSheet(
            day = day,
            dayHourly = bundle.hourlyForDate(day.dateIso),
            locationName = bundle.location.name,
            useFahrenheit = useFahrenheit,
            useMph = useMph,
            onReadDayAloud = onReadTextAloud,
            onDismiss = { selectedDayDetail = null }
        )
    }

    if (showAddCardsDrawer) {
        AddCardsDrawerSheet(
            config = normalizedLayout,
            onUpdateConfig = onUpdateLayoutConfig,
            onDismiss = { showAddCardsDrawer = false }
        )
    }

    customizerCardId?.let { cardId ->
        val visIdx = activeVisibleCards.indexOf(cardId)
        val ordIdx = normalizedLayout.order.indexOf(cardId)
        val (actionLabel, actionFn) = when (cardId) {
            ForecastCardId.PRECIP_TILE -> "Open Precipitation Breakdown" to { onOpenMetricDetail(BentoMetricDetailType.PRECIPITATION) }
            ForecastCardId.CONSENSUS_TILE -> "Manage Stations & Weights" to {
                if (ForecastCardId.STATION_CONSENSUS in normalizedLayout.hidden) {
                    showAddCardsDrawer = true
                } else {
                    scope.launch {
                        val targetIdx = (listState.layoutInfo.totalItemsCount - 3).coerceAtLeast(0)
                        listState.animateScrollToItem(targetIdx)
                    }
                }
                Unit
            }
            ForecastCardId.WIND_TILE -> "Open Wind Details" to { onOpenMetricDetail(BentoMetricDetailType.WIND) }
            ForecastCardId.SUN_MOON_TILE -> "Open Sunrise, Sunset & Moon" to { onOpenMetricDetail(BentoMetricDetailType.SUNRISE_SUNSET) }
            ForecastCardId.UV_TILE -> "Open UV Breakdown" to { onOpenMetricDetail(BentoMetricDetailType.UV) }
            ForecastCardId.AIR_QUALITY_TILE -> "Open Air Quality Details" to { onOpenMetricDetail(BentoMetricDetailType.AIR_QUALITY) }
            ForecastCardId.VISIBILITY_TILE -> "Open Visibility Details" to { onOpenMetricDetail(BentoMetricDetailType.VISIBILITY) }
            ForecastCardId.HUMIDITY_TILE -> "Open Humidity & Dew Point" to { onOpenMetricDetail(BentoMetricDetailType.HUMIDITY) }
            ForecastCardId.PRESSURE_TILE -> "Open Pressure Details" to { onOpenMetricDetail(BentoMetricDetailType.PRESSURE) }
            ForecastCardId.CLOUD_GUSTS_TILE -> "Open Cloud & Gust Details" to { onOpenMetricDetail(BentoMetricDetailType.CLOUD_GUSTS) }
            ForecastCardId.POLLEN_CARD -> "Open Pollen Breakdown" to { onOpenMetricDetail(BentoMetricDetailType.POLLEN) }
            ForecastCardId.MOON_ASTRONOMY -> "Open Sunrise, Sunset & Moon" to { onOpenMetricDetail(BentoMetricDetailType.SUNRISE_SUNSET) }
            ForecastCardId.MINUTECAST -> "Open Precipitation Breakdown" to { onOpenMetricDetail(BentoMetricDetailType.PRECIPITATION) }
            ForecastCardId.WEATHER_MAP -> "Open Live Radar Map" to onOpenPrecipitationMap
            ForecastCardId.PERSONAL_STATION -> "Configure Weather Station" to onOpenPwsSettings
            ForecastCardId.GROUND_TRUTH -> "Open Ground-Truth Check-In" to { showGroundTruthSheet = true }
            ForecastCardId.SKY_LABS -> "Open Smart Alert Rules" to onOpenAlerts
            ForecastCardId.AI_SUMMARY -> "Refresh AI Briefing" to onRefreshAiSummary
            else -> null to null
        }
        CardCustomizerSheet(
            cardId = cardId,
            config = normalizedLayout,
            canMoveUp = if (visIdx >= 0) visIdx > 0 else ordIdx > 0,
            canMoveDown = if (visIdx >= 0) visIdx < activeVisibleCards.lastIndex else ordIdx in 0 until normalizedLayout.order.lastIndex,
            canRemove = activeVisibleCards.size > 1 || cardId in normalizedLayout.hidden,
            quickActionLabel = actionLabel,
            onQuickAction = actionFn,
            smartVisibilityConfig = normalizedSmartConfig,
            smartEvaluation = smartEvaluations[cardId],
            onUpdateSmartVisibilityConfig = onUpdateSmartCardVisibilityConfig,
            onOpenSmartRules = onOpenSmartCardsSettings,
            onMoveUp = {
                val next = if (visIdx >= 0) {
                    normalizedLayout.moveVisibleCard(cardId, moveUp = true, activeVisible = activeVisibleCards)
                } else {
                    normalizedLayout.moveCard(cardId, moveUp = true)
                }
                onUpdateLayoutConfig(next)
            },
            onMoveDown = {
                val next = if (visIdx >= 0) {
                    normalizedLayout.moveVisibleCard(cardId, moveUp = false, activeVisible = activeVisibleCards)
                } else {
                    normalizedLayout.moveCard(cardId, moveUp = false)
                }
                onUpdateLayoutConfig(next)
            },
            onUpdateConfig = onUpdateLayoutConfig,
            onDismiss = { customizerCardId = null }
        )
    }

    if (showGroundTruthSheet) {
        GroundTruthReportSheet(
            locationName = bundle.location.name,
            stationConditionTitle = c.conditionTitle,
            initialReport = activeGroundTruthReport,
            encryptedMeshEnabled = encryptedMeshEnabled,
            meshSharingConfig = meshSharingConfig,
            isSignedIn = isSignedIn,
            hasCirclePassphrase = hasCirclePassphrase,
            onOpenEncryptedSharingSettings = onOpenEncryptedSharingSettings,
            onSubmit = onSubmitGroundTruth,
            onDismiss = { showGroundTruthSheet = false }
        )
    }
}

@Composable
private fun PixelOpenSkyHero(
    bundle: WeatherBundle,
    useFahrenheit: Boolean,
    isSaved: Boolean,
    showVoiceAiPill: Boolean,
    voiceStatus: VoiceStatusUi,
    savedLocations: List<SavedLocationDoc>,
    savedLocationPreviews: Map<String, com.example.data.weather.SavedLocationPreview>,
    homeLocationId: String?,
    onSelectLocation: (GeoLocation) -> Unit,
    onSwipeSavedLocation: (Int) -> Unit,
    onOpenLocationManager: () -> Unit,
    onToggleSaveCurrentLocation: () -> Unit,
    onReadConditionsAloud: () -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceControlClick: () -> Unit
) {
    val c = bundle.consensus
    val today = bundle.daily.firstOrNull()
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }

    val activeSavedIndex = remember(savedLocations, bundle.location) {
        savedLocations.indexOfFirst {
            abs(it.latitude - bundle.location.latitude) < 0.04 &&
                abs(it.longitude - bundle.location.longitude) < 0.04
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(savedLocations.size, bundle.location) {
                if (savedLocations.size >= 2) {
                    detectHorizontalDragGestures(
                        onDragStart = { accumulatedDrag = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            accumulatedDrag += dragAmount
                        },
                        onDragEnd = {
                            if (accumulatedDrag <= -90f) {
                                onSwipeSavedLocation(1)
                            } else if (accumulatedDrag >= 90f) {
                                onSwipeSavedLocation(-1)
                            }
                            accumulatedDrag = 0f
                        },
                        onDragCancel = { accumulatedDrag = 0f }
                    )
                }
            }
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Saved-city swipe indicator dots (when 2+ cities saved)
        if (savedLocations.size >= 2) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                savedLocations.take(8).forEachIndexed { idx, doc ->
                    val isSelected = idx == activeSavedIndex
                    Box(
                        modifier = Modifier
                            .size(width = if (isSelected) 18.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.35f)
                            )
                            .clickable { onSelectLocation(doc.toGeoLocation()) }
                    )
                }
            }
        }

        // Condition Icon + Label
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveWeatherGlyph(
                weatherCode = c.weatherCode,
                isDay = c.isDay,
                size = 30.dp
            )
            Text(
                text = c.conditionTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }

        // Oversized Pixel Weather Hero Temperature
        Text(
            text = WeatherFormatters.formatTemp(c.temperatureC, useFahrenheit),
            fontFamily = DisplayFontFamily,
            fontSize = 104.sp,
            lineHeight = 108.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-3).sp,
            color = Color.White,
            modifier = Modifier.padding(top = 4.dp)
        )

        Text(
            text = "Feels like ${WeatherFormatters.formatTemp(c.feelsLikeC, useFahrenheit)}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.92f)
        )
        if (today != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "High ${WeatherFormatters.formatTemp(today.tempMaxC, useFahrenheit)} · Low ${WeatherFormatters.formatTemp(today.tempMinC, useFahrenheit)}",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White.copy(alpha = 0.84f)
            )
        }

        if (savedLocations.size >= 2) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Swipe left or right to switch saved cities",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.58f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Translucent Pill Action Bar: Read Aloud • Voice AI • Save Location
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = if (voiceStatus.isSpeaking) PixelCoralAlert else Color.Black.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .clickable {
                        if (voiceStatus.isSpeaking) onStopSpeaking() else onReadConditionsAloud()
                    }
                    .testTag("read_conditions_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (voiceStatus.isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (voiceStatus.isSpeaking) "Stop audio" else "Read conditions aloud",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (voiceStatus.isSpeaking) "Stop" else "Read aloud",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            if (showVoiceAiPill) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = if (voiceStatus.isListening) PixelWarmPeach else Color.Black.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .clickable(onClick = onVoiceControlClick)
                        .testTag("hero_voice_control_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (voiceStatus.isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                            contentDescription = "Voice control",
                            tint = if (voiceStatus.isListening) Color(0xFF28180C) else PixelWarmPeach,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (voiceStatus.isListening) "Listening" else "Voice AI",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (voiceStatus.isListening) Color(0xFF28180C) else Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(100.dp),
                color = if (isSaved) PixelWarmTaupeFill.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.42f),
                border = BorderStroke(
                    1.dp,
                    if (isSaved) PixelWarmPeach.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .clickable(onClick = onToggleSaveCurrentLocation)
                    .testTag("save_location_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd,
                        contentDescription = if (isSaved) "Remove saved location" else "Save location",
                        tint = if (isSaved) PixelWarmPeach else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isSaved) "Saved" else "Save",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSaved) PixelWarmPeach else Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        // Quick Saved Cities Storm Watch Strip with live temp & severe alert badges
        if (savedLocations.isNotEmpty()) {
            val totalSavedCityAlerts = savedLocations.sumOf { doc ->
                savedLocationPreviews[doc.id]?.activeAlertCount ?: 0
            }
            Spacer(modifier = Modifier.height(14.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp)
            ) {
                items(savedLocations, key = { it.id }) { doc ->
                    val isSelected = abs(doc.latitude - bundle.location.latitude) < 0.04 &&
                        abs(doc.longitude - bundle.location.longitude) < 0.04
                    val isHome = doc.id == homeLocationId
                    val preview = savedLocationPreviews[doc.id]
                    val cityAlerts = preview?.activeAlertCount ?: 0
                    val hasAlert = cityAlerts > 0
                    val alertColor = when (preview?.topAlertSeverity) {
                        com.example.data.weather.AlertSeverity.EXTREME -> Color(0xFFFF3B5C)
                        com.example.data.weather.AlertSeverity.SEVERE -> Color(0xFFFF9F1C)
                        else -> Color(0xFFFACC15)
                    }
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = when {
                            hasAlert -> alertColor.copy(alpha = 0.24f)
                            isSelected -> PixelCardBlack.copy(alpha = 0.82f)
                            else -> Color.Black.copy(alpha = 0.30f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                hasAlert -> alertColor.copy(alpha = 0.88f)
                                isSelected -> PixelWarmPeach.copy(alpha = 0.65f)
                                else -> Color.White.copy(alpha = 0.15f)
                            }
                        ),
                        modifier = Modifier
                            .clickable { onSelectLocation(doc.toGeoLocation()) }
                            .testTag("saved_location_chip_${doc.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    hasAlert -> Icons.Filled.WarningAmber
                                    isHome -> Icons.Filled.Home
                                    doc.pinned -> Icons.Filled.PushPin
                                    else -> Icons.Filled.LocationOn
                                },
                                contentDescription = if (hasAlert) "$cityAlerts severe weather alerts in ${doc.name}" else null,
                                tint = when {
                                    hasAlert -> alertColor
                                    isSelected || isHome -> PixelWarmPeach
                                    else -> Color.White.copy(alpha = 0.8f)
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = doc.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) PixelWarmPeach else Color.White,
                                maxLines = 1
                            )
                            if (preview != null) {
                                Text(
                                    text = WeatherFormatters.formatTemp(preview.temperatureC, useFahrenheit),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            if (hasAlert) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = alertColor
                                ) {
                                    Text(
                                        text = "$cityAlerts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "manage_saved_locations_chip") {
                    val hasAnyWatchAlert = totalSavedCityAlerts > 0
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (hasAnyWatchAlert) Color(0xFFFF3B5C).copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.30f),
                        border = BorderStroke(
                            1.dp,
                            if (hasAnyWatchAlert) Color(0xFFFF5C7A).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier
                            .clickable(onClick = onOpenLocationManager)
                            .testTag("manage_locations_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (hasAnyWatchAlert) Icons.Filled.WarningAmber else Icons.Filled.AddLocationAlt,
                                contentDescription = "Open Saved Cities Storm Watch dashboard",
                                tint = if (hasAnyWatchAlert) Color(0xFFFF8FA3) else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (hasAnyWatchAlert) "$totalSavedCityAlerts Alerts • Watch" else "Cities Watch",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = if (hasAnyWatchAlert) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelMultiStationConsensusCard(
    stations: List<StationReading>,
    agreementPercent: Int,
    tempSpreadC: Double,
    stationWeights: StationWeightConfig,
    useFahrenheit: Boolean,
    useMph: Boolean,
    showAiAnalysisButton: Boolean,
    onUpdateStationWeights: (StationWeightConfig) -> Unit,
    onOpenCommunityNetworks: () -> Unit = {},
    onDeepAnalysisClick: () -> Unit
) {
    var showWeightTuning by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("multi_station_consensus_card")
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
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
                        Icon(
                            imageVector = Icons.Filled.Sensors,
                            contentDescription = null,
                            tint = PixelWarmPeach,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = stringResource(R.string.section_multi_station),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Spread ${WeatherFormatters.formatTempSpread(tempSpreadC, useFahrenheit)} • ${if (stationWeights.isDefault) "Weighted accuracy" else "Custom weights"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FeatureHelpIconButton(
                        title = "Multi-Station Consensus",
                        summary = "Blends nearby airport METAR stations, public community sensors, and global weather models for a sharper local reading.",
                        details = listOf(
                            "Agreement %" to "Measures how closely stations and models agree on current temperature and conditions. High agreement (85%+) signals stable, reliable telemetry.",
                            "Community Sensors" to "Nearby outdoor citizen sensors (Sensor.Community) and global METAR stations are filtered for outliers and rounded to ~1 km for contributor privacy.",
                            "Station Weights" to "Tap Tune Weights to give more influence to ground airport sensors (METAR), public community stations, or specific global forecast models."
                        ),
                        testTag = "help_station_consensus_button"
                    )
                    Text(
                        text = "$agreementPercent%",
                        style = MaterialTheme.typography.headlineSmall,
                        color = PixelWarmPeach,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { (agreementPercent / 100f).coerceIn(0f, 1f) },
                color = PixelWarmPeach,
                trackColor = PixelWarmTaupeFill.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onOpenCommunityNetworks,
                    modifier = Modifier.testTag("open_community_networks_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        tint = Color(0xFF5EEAD4),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Networks",
                        color = Color(0xFF5EEAD4)
                    )
                }
                TextButton(
                    onClick = { showWeightTuning = !showWeightTuning },
                    modifier = Modifier.testTag("toggle_station_weights_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = PixelWarmPeach,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showWeightTuning) "Hide Weights" else "Tune Weights",
                        color = PixelWarmPeach
                    )
                }
            }

            if (showWeightTuning) {
                StationWeightsTuningPanel(
                    weights = stationWeights,
                    onUpdateWeights = onUpdateStationWeights
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stations.forEach { station ->
                    PixelStationRow(
                        station = station,
                        weightMultiplier = stationWeights.weightFor(station),
                        useFahrenheit = useFahrenheit,
                        useMph = useMph
                    )
                }
            }

            if (showAiAnalysisButton) {
                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDeepAnalysisClick,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PixelWarmSand,
                        contentColor = Color(0xFF28180C)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("deep_station_analysis_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Analyze Station Spread with AI",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PixelStationRow(
    station: StationReading,
    weightMultiplier: Double,
    useFahrenheit: Boolean,
    useMph: Boolean
) {
    val (badgeBg, badgeText) = when (station.sourceType) {
        StationSourceType.PERSONAL_STATION -> Color(0xFF0E2920) to Color(0xFF34D399)
        StationSourceType.GROUND_METAR -> PixelWarmTaupeFill to PixelWarmPeach
        StationSourceType.COMMUNITY_PWS -> Color(0xFF0E292A) to Color(0xFF5EEAD4)
        StationSourceType.NUMERICAL_MODEL -> Color(0xFF1A2838) to Color(0xFF93C5FD)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PixelCardElevated
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeBg
            ) {
                Text(
                    text = station.stationId,
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeText,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.stationName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildList {
                    add(station.conditionLabel)
                    station.windSpeedKmh?.let { add(WeatherFormatters.formatWind(it, useMph)) }
                    station.distanceKm?.let { add(String.format(Locale.US, "%.1f km", it)) }
                    add(String.format(Locale.US, "%.1fx", weightMultiplier))
                }.joinToString(" • ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = WeatherFormatters.formatTempWithUnit(station.temperatureC, useFahrenheit),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                station.pressureHpa?.let {
                    Text(
                        text = "${it.roundToInt()} hPa",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PixelForecastSourceAndCompareCard(
    selectedSource: ForecastSource,
    stations: List<StationReading>,
    modelProjections: List<ModelHourlyProjection>,
    agreementPercent: Int,
    useFahrenheit: Boolean,
    useMph: Boolean,
    onSelectSource: (ForecastSource) -> Unit
) {
    var compareExpanded by remember { mutableStateOf(false) }
    val modelStations = remember(stations) {
        stations.filter { it.sourceType == StationSourceType.NUMERICAL_MODEL }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = PixelCardBlack,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("forecast_source_compare_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Forecast source",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = selectedSource.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.64f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FeatureHelpIconButton(
                        title = "Weather Forecast Models",
                        summary = "Different meteorology agencies run independent atmospheric simulations. Switching models lets you inspect each agency's outlook.",
                        details = listOf(
                            "Auto Consensus" to "Combines local station readings with all available global models for balanced accuracy.",
                            "ECMWF" to "European Centre medium-range model — widely regarded for synoptic storm tracks.",
                            "NOAA GFS" to "US National Weather Service global model — strong for North American frontal systems.",
                            "DWD ICON" to "German Weather Service model — high spatial resolution for precipitation timing."
                        ),
                        testTag = "help_forecast_source_button"
                    )
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (compareExpanded) PixelWarmPeach else PixelWarmTaupeFill.copy(alpha = 0.72f),
                        modifier = Modifier
                            .clickable { compareExpanded = !compareExpanded }
                            .testTag("compare_models_toggle_button")
                    ) {
                        Text(
                            text = if (compareExpanded) "Hide Compare" else "Compare Models",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (compareExpanded) Color(0xFF28180C) else PixelWarmPeach,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ForecastSource.entries, key = { it.name }) { source ->
                    val isSelected = source == selectedSource
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (isSelected) PixelWarmTaupeFill else PixelCardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) PixelWarmPeach.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.10f)
                        ),
                        modifier = Modifier
                            .clickable { onSelectSource(source) }
                            .testTag("forecast_source_${source.name}")
                    ) {
                        Text(
                            text = source.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (compareExpanded) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PixelCardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compare_models_panel")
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
                            Text(
                                text = "MODEL AGREEMENT",
                                style = MaterialTheme.typography.labelSmall,
                                color = PixelWarmPeach
                            )
                            Text(
                                text = when {
                                    agreementPercent >= 85 -> "$agreementPercent% • High Agreement"
                                    agreementPercent >= 70 -> "$agreementPercent% • Moderate Spread"
                                    else -> "$agreementPercent% • Models Diverging"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (agreementPercent >= 75) PixelWarmSand else PixelCoralAlert
                            )
                        }

                        if (modelStations.isEmpty() && modelProjections.isEmpty()) {
                            Text(
                                text = "Global model feeds (ECMWF, GFS, ICON) are syncing for this location.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        } else {
                            val keys = listOf("ECMWF", "GFS", "ICON")
                            keys.forEach { prefix ->
                                val st = modelStations.firstOrNull { it.stationId.contains(prefix, ignoreCase = true) }
                                val proj = modelProjections.firstOrNull { it.modelId.contains(prefix, ignoreCase = true) }
                                if (st != null || proj != null) {
                                    val maxT = proj?.hourlyTempsC?.maxOrNull()
                                    val minT = proj?.hourlyTempsC?.minOrNull()
                                    val peakRain = proj?.hourlyPrecipProbs?.maxOrNull()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = proj?.displayName ?: st?.stationId ?: prefix,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                            val subtitle = buildList {
                                                st?.conditionLabel?.let { add(it) }
                                                st?.windSpeedKmh?.let { add(WeatherFormatters.formatWind(it, useMph)) }
                                                peakRain?.let { add("Peak $it% rain") }
                                            }.joinToString(" • ")
                                            if (subtitle.isNotBlank()) {
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.68f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            val nowTemp = st?.temperatureC ?: proj?.hourlyTempsC?.firstOrNull()
                                            if (nowTemp != null) {
                                                Text(
                                                    text = WeatherFormatters.formatTempWithUnit(nowTemp, useFahrenheit),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = PixelWarmPeach
                                                )
                                            }
                                            if (maxT != null && minT != null) {
                                                Text(
                                                    text = "24h ${WeatherFormatters.formatTemp(maxT, useFahrenheit)}/${WeatherFormatters.formatTemp(minT, useFahrenheit)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.66f)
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
        }
    }
}

