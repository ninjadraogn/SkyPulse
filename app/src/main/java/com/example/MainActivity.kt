package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.MeteorologyAiService
import com.example.data.ai.SecureAiKeyStore
import com.example.data.ai.VoiceAudioEngine
import com.example.data.ai.configureAppCheck
import com.example.data.alerts.BackgroundHealthInspector
import com.example.data.alerts.SevereAlertNotifier
import com.example.data.alerts.SevereWeatherMonitorScheduler
import com.example.data.alerts.StormAudioAlertPlayer
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugLevel
import com.example.data.firebase.LOCAL_PRIVATE_USER_ID
import com.example.data.firebase.LocalPrivateDataRepository
import com.example.data.firebase.SkyPulseDataRepository
import com.example.data.firebase.SkyPulseFirestoreRepository
import com.example.data.mesh.DecentralizedMeshTransports
import com.example.data.mesh.EncryptedPeerRelayCache
import com.example.data.mesh.EncryptedWeatherMeshRepository
import com.example.data.mesh.MeshConnectivityMonitor
import com.example.data.mesh.SecureMeshPassphraseStore
import com.example.data.weather.DeviceLocationProvider
import com.example.data.weather.LocalTuningStore
import com.example.data.weather.OfflineWeatherCache
import com.example.data.weather.PersonalWeatherStationClient
import com.example.data.weather.SecureCommunityCredentialStore
import com.example.data.weather.SecurePwsCredentialStore
import com.example.data.weather.StationQualityEvaluator
import com.example.data.weather.StationQualityLevel
import com.example.data.weather.WeatherApiClient
import com.example.ui.FirestoreListState
import com.example.ui.SkyPulseTab
import com.example.ui.SkyPulseViewModel
import com.example.ui.WeatherUiState
import com.example.ui.alerts.AlertsScreen
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutUser
import com.example.ui.components.AiConfigurationSheet
import com.example.ui.components.AppIconManager
import com.example.ui.components.BackgroundUsageSheet
import com.example.ui.components.DebugLogSheet
import com.example.ui.components.EncryptedSharingSecuritySheet
import com.example.ui.components.LocalShowHelpIcons
import com.example.ui.components.LocationManagerSheet
import com.example.ui.components.MultiCityComparisonSheet
import com.example.ui.components.PrivacyOnboardingSheet
import com.example.ui.components.SettingsAndAccountSheet
import com.example.ui.components.SettingsProfileSheet
import com.example.ui.components.WidgetGallerySheet
import com.example.ui.forecast.AtmosphericWeatherBackdrop
import com.example.ui.forecast.BentoMetricDetailType
import com.example.ui.forecast.CommunityStationNetworksSheet
import com.example.ui.forecast.ForecastLayoutCustomizerSheet
import com.example.ui.forecast.ForecastScreen
import com.example.ui.forecast.PersonalWeatherStationSheet
import com.example.ui.forecast.PixelMetricDetailScreen
import com.example.ui.radar.PixelPrecipitationMapScreen
import com.example.ui.radar.RadarPaletteSheet
import com.example.ui.radar.RadarScreen
import com.example.ui.radar.StormAlertAudioSheet
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCoralAlert
import com.example.ui.theme.PixelWarmPeach
import com.example.ui.theme.PixelWarmTaupeFill
import com.example.ui.theme.SkyPulseTheme
import com.example.ui.voice.VoiceCopilotScreen
import com.example.widget.SkyPulseWeatherWidget
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        val initialOpenTab = intent?.getStringExtra("open_tab")

        setContent {
            SkyPulseTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SkyPulseRoot(initialOpenTab = initialOpenTab)
                }
            }
        }
    }
}

@Composable
private fun SkyPulseRoot(initialOpenTab: String?) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    val activeUserId = user?.uid ?: LOCAL_PRIVATE_USER_ID
    val isSignedIn = user != null
    val displayName = user?.displayName?.takeIf { it.isNotBlank() } ?: "Private Mode"

    // No mandatory sign-in wall: launches straight into 100% private on-device mode when signed out,
    // and seamlessly switches to optional Google Cloud Sync if the user chooses to sign in from Settings.
    key(activeUserId) {
        SkyPulseMainApp(
            currentUserId = activeUserId,
            isSignedIn = isSignedIn,
            userDisplayName = displayName,
            initialOpenTab = initialOpenTab,
            onAuthStateChanged = { currentUser = Firebase.auth.currentUser }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkyPulseMainApp(
    currentUserId: String,
    isSignedIn: Boolean,
    userDisplayName: String,
    initialOpenTab: String?,
    onAuthStateChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SkyPulseViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val firestoreDb: FirebaseFirestore? = if (isSignedIn) {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    FirebaseFirestore.getInstance(databaseId)
                } else {
                    null
                }
                val dataRepository: SkyPulseDataRepository = if (firestoreDb != null) {
                    SkyPulseFirestoreRepository(firestoreDb)
                } else {
                    LocalPrivateDataRepository(app)
                }
                SkyPulseViewModel(
                    currentUserId = currentUserId,
                    dataRepository = dataRepository,
                    weatherClient = WeatherApiClient(),
                    aiService = MeteorologyAiService(),
                    voiceEngine = VoiceAudioEngine(app),
                    locationProvider = DeviceLocationProvider(app),
                    severeAlertNotifier = SevereAlertNotifier(app),
                    stormAudioPlayer = StormAudioAlertPlayer(app),
                    localTuningStore = LocalTuningStore(app),
                    secureAiKeyStore = SecureAiKeyStore(app),
                    secureMeshPassphraseStore = SecureMeshPassphraseStore(app),
                    decentralizedTransports = DecentralizedMeshTransports(app),
                    encryptedMeshRepository = firestoreDb?.let { EncryptedWeatherMeshRepository(it) },
                    offlineWeatherCache = OfflineWeatherCache(app),
                    peerRelayCache = EncryptedPeerRelayCache(app),
                    pwsClient = PersonalWeatherStationClient(),
                    securePwsStore = SecurePwsCredentialStore(app),
                    secureCommunityStore = SecureCommunityCredentialStore(app),
                    onWidgetSnapshotUpdated = { SkyPulseWeatherWidget.requestUpdate(app) },
                    onRealTimeMonitorScheduleChanged = { monitorCfg, notifEnabled ->
                        SevereWeatherMonitorScheduler.syncSchedule(app, monitorCfg, notifEnabled)
                    }
                )
            }
        }
    )

    LaunchedEffect(initialOpenTab) {
        when (initialOpenTab) {
            "alerts" -> viewModel.selectTab(SkyPulseTab.ALERTS)
            "radar" -> viewModel.selectTab(SkyPulseTab.RADAR)
        }
    }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeLocation by viewModel.activeLocation.collectAsStateWithLifecycle()
    val weatherState by viewModel.weatherState.collectAsStateWithLifecycle()
    val stationWeights by viewModel.stationWeights.collectAsStateWithLifecycle()
    val forecastSource by viewModel.forecastSource.collectAsStateWithLifecycle()
    val summaryTone by viewModel.summaryTone.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val hasCustomApiKey by viewModel.hasCustomApiKey.collectAsStateWithLifecycle()
    val forecastLayoutConfig by viewModel.forecastLayoutConfig.collectAsStateWithLifecycle()
    val smartCardVisibilityConfig by viewModel.smartCardVisibilityConfig.collectAsStateWithLifecycle()
    val smartAlertRules by viewModel.smartAlertRules.collectAsStateWithLifecycle()
    val acknowledgedAlerts by viewModel.acknowledgedAlerts.collectAsStateWithLifecycle()
    val localNotificationsEnabled by viewModel.localNotificationsEnabled.collectAsStateWithLifecycle()
    val showHelpIcons by viewModel.showHelpIcons.collectAsStateWithLifecycle()
    val oledTrueBlack by viewModel.oledTrueBlack.collectAsStateWithLifecycle()
    val radarAlertAudioConfig by viewModel.radarAlertAudioConfig.collectAsStateWithLifecycle()
    val radarPaletteConfig by viewModel.radarPaletteConfig.collectAsStateWithLifecycle()
    val realTimeMonitorConfig by viewModel.realTimeMonitorConfig.collectAsStateWithLifecycle()
    val backgroundUsageConfig by viewModel.backgroundUsageConfig.collectAsStateWithLifecycle()
    val backgroundRunHistory by viewModel.backgroundRunHistory.collectAsStateWithLifecycle()
    val lastWidgetBackgroundSyncMillis by viewModel.lastWidgetBackgroundSyncMillis.collectAsStateWithLifecycle()
    val isRunningBackgroundSyncNow by viewModel.isRunningBackgroundSyncNow.collectAsStateWithLifecycle()
    val lastRealtimeScanMillis by viewModel.lastRealtimeScanMillis.collectAsStateWithLifecycle()
    val isScanningRealtimeHazards by viewModel.isScanningRealtimeHazards.collectAsStateWithLifecycle()
    val latestWidgetSnapshot by viewModel.latestWidgetSnapshot.collectAsStateWithLifecycle()
    val activeRadarLoopTrigger by viewModel.activeRadarLoopTrigger.collectAsStateWithLifecycle()
    val personalStationConfig by viewModel.personalStationConfig.collectAsStateWithLifecycle()
    val hasPwsCredentials by viewModel.hasPwsCredentials.collectAsStateWithLifecycle()
    val pwsState by viewModel.pwsState.collectAsStateWithLifecycle()
    val enabledCommunityNetworks by viewModel.enabledCommunityNetworks.collectAsStateWithLifecycle()
    val configuredCommunityNetworks by viewModel.configuredCommunityNetworks.collectAsStateWithLifecycle()
    val communityNetworkTestStates by viewModel.communityNetworkTestStates.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isLocatingGps by viewModel.isLocatingGps.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearchingLocations by viewModel.isSearchingLocations.collectAsStateWithLifecycle()
    val savedLocationsState by viewModel.savedLocationsState.collectAsStateWithLifecycle()
    val orderedSavedLocations by viewModel.orderedSavedLocations.collectAsStateWithLifecycle()
    val homeLocationId by viewModel.homeLocationId.collectAsStateWithLifecycle()
    val savedLocationPreviews by viewModel.savedLocationPreviews.collectAsStateWithLifecycle()
    val isActiveLocationSaved by viewModel.isActiveLocationSaved.collectAsStateWithLifecycle()
    val dailyAiSummary by viewModel.dailyAiSummary.collectAsStateWithLifecycle()
    val groundTruthReports by viewModel.groundTruthReports.collectAsStateWithLifecycle()
    val activeGroundTruthReport = groundTruthReports[viewModel.locationKeyFor(activeLocation)]
    val encryptedMeshEnabled by viewModel.encryptedMeshEnabled.collectAsStateWithLifecycle()
    val meshSharingConfig by viewModel.meshSharingConfig.collectAsStateWithLifecycle()
    val hasCirclePassphrase by viewModel.hasCirclePassphrase.collectAsStateWithLifecycle()
    val regionalMeshSnapshot by viewModel.regionalMeshSnapshot.collectAsStateWithLifecycle()
    val meshSyncError by viewModel.meshSyncError.collectAsStateWithLifecycle()
    val lastMeshDispatchSummary by viewModel.lastMeshDispatchSummary.collectAsStateWithLifecycle()
    val transportHealthChecks by viewModel.transportHealthChecks.collectAsStateWithLifecycle()
    val isRunningMeshDiagnostics by viewModel.isRunningMeshDiagnostics.collectAsStateWithLifecycle()
    val pendingRelayPacketCount by viewModel.pendingRelayPacketCount.collectAsStateWithLifecycle()
    val isReRelayingPackets by viewModel.isReRelayingPackets.collectAsStateWithLifecycle()
    val isShowingOfflineCache by viewModel.isShowingOfflineCache.collectAsStateWithLifecycle()
    val offlineCacheTimestampMillis by viewModel.offlineCacheTimestampMillis.collectAsStateWithLifecycle()
    val cachedForecastCount by viewModel.cachedForecastCount.collectAsStateWithLifecycle()
    val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val chatMessagesState by viewModel.chatMessagesState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()
    val selectedAiMode by viewModel.selectedAiMode.collectAsStateWithLifecycle()
    val isAiGenerating by viewModel.isAiGenerating.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val streamingSources by viewModel.streamingSources.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val micAmplitude by viewModel.micAmplitude.collectAsStateWithLifecycle()
    val liveSearchReport by viewModel.liveSearchAlertReport.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val alertScheduleConfig by viewModel.alertScheduleConfig.collectAsStateWithLifecycle()
    val alertHistory by viewModel.alertHistory.collectAsStateWithLifecycle()
    val autoDownweightOutliers by viewModel.autoDownweightOutliers.collectAsStateWithLifecycle()
    val stormPrepCheckedIds by viewModel.stormPrepCheckedIds.collectAsStateWithLifecycle()
    val debugLogs by AppDebugLogger.entries.collectAsStateWithLifecycle()
    val debugErrorCount = remember(debugLogs) { debugLogs.count { it.level == DebugLevel.ERROR } }

    val visibleTabs = remember(aiConfig.isCopilotTabVisible) {
        SkyPulseTab.entries.filter { it != SkyPulseTab.COPILOT || aiConfig.isCopilotTabVisible }
    }

    var showLocationSheet by remember { mutableStateOf(false) }
    var showCityComparisonSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showEncryptedSharingSheet by remember { mutableStateOf(false) }
    var showAiConfigSheet by remember { mutableStateOf(false) }
    var showStormAudioSheet by remember { mutableStateOf(false) }
    var showRadarPaletteSheet by remember { mutableStateOf(false) }
    var showWidgetGallerySheet by remember { mutableStateOf(false) }
    var showBackgroundUsageSheet by remember { mutableStateOf(false) }
    var showPwsSheet by remember { mutableStateOf(false) }
    var showCommunityNetworksSheet by remember { mutableStateOf(false) }
    var showBriefingQuietSheet by remember { mutableStateOf(false) }
    var showDebugLogSheet by remember { mutableStateOf(false) }
    var showLayoutCustomizerSheet by remember { mutableStateOf(false) }
    var showSmartCardsSheet by remember { mutableStateOf(false) }
    var showSettingsProfileSheet by remember { mutableStateOf(false) }
    var selectedAppIcon by remember(context) { mutableStateOf(AppIconManager.currentIcon(context)) }
    var activeMetricDetail by remember { mutableStateOf<BentoMetricDetailType?>(null) }
    var lastRenderedMetricDetail by remember { mutableStateOf<BentoMetricDetailType?>(null) }
    if (activeMetricDetail != null) {
        lastRenderedMetricDetail = activeMetricDetail
    }
    var showFullscreenPrecipMap by remember { mutableStateOf(false) }
    var backgroundHealthSnapshot by remember { mutableStateOf(BackgroundHealthInspector.inspect(context)) }
    val snackbarHostState = remember { SnackbarHostState() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForegroundChanged(true)
                    backgroundHealthSnapshot = BackgroundHealthInspector.inspect(context)
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppForegroundChanged(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    LaunchedEffect(showLocationSheet, showCityComparisonSheet) {
        if (showLocationSheet || showCityComparisonSheet) {
            viewModel.refreshSavedLocationPreviews()
        }
    }

    // Automatic store-and-forward re-relay when Wi-Fi or cellular returns
    val connectivityMonitor = remember(context) { MeshConnectivityMonitor(context) }
    LaunchedEffect(connectivityMonitor, encryptedMeshEnabled) {
        var wasConnected = true
        connectivityMonitor.observeTransportAvailability().collect { isOnline ->
            if (isOnline && !wasConnected && encryptedMeshEnabled && viewModel.pendingRelayPacketCount.value > 0) {
                viewModel.reRelayCachedMeshPackets()
            }
            wasConnected = isOnline
        }
    }

    // Return to Forecast tab on system back from secondary tabs
    BackHandler(enabled = selectedTab != SkyPulseTab.FORECAST) {
        viewModel.selectTab(SkyPulseTab.FORECAST)
    }

    // Runtime Permission Launchers
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture()
        } else if (aiConfig.isCopilotTabVisible) {
            viewModel.selectTab(SkyPulseTab.COPILOT)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.useDeviceGpsLocation()
        }
    }

    val handleVoiceToggle: () -> Unit = {
        if (voiceStatus.isListening) {
            viewModel.stopVoiceCaptureAndExecute()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                viewModel.startVoiceCapture()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setLocalNotificationsEnabled(granted)
    }

    val handleToggleLocalNotifications: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setLocalNotificationsEnabled(false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                viewModel.setLocalNotificationsEnabled(true)
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.setLocalNotificationsEnabled(true)
        }
    }

    val handleRequestGps: () -> Unit = {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            viewModel.useDeviceGpsLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    val weatherBundle = (weatherState as? WeatherUiState.Success)?.bundle
    val outlierStationCount = remember(weatherBundle) {
        weatherBundle?.stations?.let { stations ->
            StationQualityEvaluator.evaluateAll(stations).values.count {
                it.qualityLevel == StationQualityLevel.OUTLIER
            }
        } ?: 0
    }
    val activeAlertCount = weatherBundle?.alerts.orEmpty().count {
        !com.example.data.weather.AlertAcknowledgementHelper.isAcknowledged(it, acknowledgedAlerts)
    }
    val isForecastTab = selectedTab == SkyPulseTab.FORECAST

    CompositionLocalProvider(LocalShowHelpIcons provides showHelpIcons) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscapePhone = maxWidth > maxHeight && maxHeight < 540.dp
        val useNavigationRail = maxWidth >= 600.dp || isLandscapePhone
        val maxContentWidth = if (maxWidth >= 900.dp) 1280.dp else 960.dp

        Box(modifier = Modifier.fillMaxSize()) {
            // Condition-adaptive atmospheric sky backdrop across the entire app (or pure #000000 OLED mode)
            AtmosphericWeatherBackdrop(
                weatherCode = weatherBundle?.consensus?.weatherCode ?: 2,
                isDay = weatherBundle?.consensus?.isDay ?: false,
                oledTrueBlack = oledTrueBlack,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle dim scrim on secondary tabs so dense maps, alerts, and chat remain crisp
            if (!isForecastTab && !oledTrueBlack) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f))
                )
            }

            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = androidx.compose.ui.graphics.Color.Transparent,
                            titleContentColor = androidx.compose.ui.graphics.Color.White,
                            actionIconContentColor = androidx.compose.ui.graphics.Color.White
                        ),
                        title = {
                            Column(
                                modifier = Modifier
                                    .clickable { showLocationSheet = true }
                                    .padding(vertical = 4.dp, horizontal = 4.dp)
                                    .testTag("location_selector_pill")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = activeLocation.name,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = androidx.compose.ui.graphics.Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 200.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Select location",
                                        tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = weatherBundle?.let {
                                        com.example.data.weather.WeatherFormatters.formatUpdatedClock(it.fetchedAtMillis)
                                    } ?: activeLocation.region.ifBlank { "Syncing..." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.82f),
                                    maxLines = 1
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.refreshWeather() },
                                enabled = !isRefreshing,
                                modifier = Modifier.testTag("refresh_weather_button")
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = androidx.compose.ui.graphics.Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Refresh weather stations"
                                    )
                                }
                            }
                            if (debugErrorCount > 0) {
                                IconButton(
                                    onClick = { showDebugLogSheet = true },
                                    modifier = Modifier.testTag("open_debug_log_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            Badge(containerColor = MaterialTheme.colorScheme.error) {
                                                Text(text = debugErrorCount.coerceAtMost(99).toString())
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.BugReport,
                                            contentDescription = "Open diagnostic debug log"
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { showSettingsSheet = true },
                                modifier = Modifier.testTag("open_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = "Settings and account"
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = PixelCardBlack.copy(alpha = 0.96f)
                        ) {
                            visibleTabs.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        activeMetricDetail = null
                                        showFullscreenPrecipMap = false
                                        viewModel.selectTab(tab)
                                    },
                                    icon = {
                                        TabNavIcon(
                                            tab = tab,
                                            selected = selected,
                                            alertCount = activeAlertCount
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = PixelWarmPeach,
                                        selectedTextColor = PixelWarmPeach,
                                        indicatorColor = PixelWarmTaupeFill.copy(alpha = 0.45f),
                                        unselectedIconColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f),
                                        unselectedTextColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = PixelCardBlack.copy(alpha = 0.96f)
                        ) {
                            visibleTabs.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        activeMetricDetail = null
                                        showFullscreenPrecipMap = false
                                        viewModel.selectTab(tab)
                                    },
                                    icon = {
                                        TabNavIcon(
                                            tab = tab,
                                            selected = selected,
                                            alertCount = activeAlertCount
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = PixelWarmPeach,
                                        selectedTextColor = PixelWarmPeach,
                                        indicatorColor = PixelWarmTaupeFill.copy(alpha = 0.45f),
                                        unselectedIconColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f),
                                        unselectedTextColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = maxContentWidth)
                        ) {
                            Crossfade(
                                targetState = selectedTab,
                                animationSpec = tween(durationMillis = 220),
                                label = "main_tab_crossfade"
                            ) { currentTab ->
                            when (currentTab) {
                                SkyPulseTab.FORECAST -> ForecastScreen(
                                    weatherState = weatherState,
                                    isRefreshing = isRefreshing,
                                    isShowingOfflineCache = isShowingOfflineCache,
                                    offlineCacheTimestampMillis = offlineCacheTimestampMillis,
                                    preferences = preferences,
                                    stationWeights = stationWeights,
                                    selectedSource = forecastSource,
                                    summaryTone = summaryTone,
                                    layoutConfig = forecastLayoutConfig,
                                    savedLocations = orderedSavedLocations,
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
                                    acknowledgedAlerts = acknowledgedAlerts,
                                    smartCardVisibilityConfig = smartCardVisibilityConfig,
                                    voiceStatus = voiceStatus,
                                    onSelectForecastSource = viewModel::selectForecastSource,
                                    onUpdateStationWeights = viewModel::updateStationWeights,
                                    onUpdateLayoutConfig = viewModel::updateForecastLayoutConfig,
                                    onUpdateSmartCardVisibilityConfig = viewModel::updateSmartCardVisibilityConfig,
                                    onOpenSmartCardsSettings = { showSmartCardsSheet = true },
                                    onOpenLayoutCustomizer = { showLayoutCustomizerSheet = true },
                                    onOpenPwsSettings = { showPwsSheet = true },
                                    onOpenCommunityNetworks = { showCommunityNetworksSheet = true },
                                    onOpenEncryptedSharingSettings = { showEncryptedSharingSheet = true },
                                    onRefreshPws = { viewModel.refreshPersonalStation() },
                                    onSelectLocation = viewModel::selectLocation,
                                    onSwipeSavedLocation = viewModel::swipeSavedLocation,
                                    onOpenLocationManager = { showLocationSheet = true },
                                    onReadConditionsAloud = viewModel::readCurrentConditionsAloud,
                                    onReadTextAloud = viewModel::readTextAloud,
                                    onStopSpeaking = viewModel::stopSpeaking,
                                    onVoiceControlClick = {
                                        if (!voiceStatus.isListening && aiConfig.isCopilotTabVisible) {
                                            viewModel.selectTab(SkyPulseTab.COPILOT)
                                        }
                                        handleVoiceToggle()
                                    },
                                    onRefreshAiSummary = { viewModel.refreshDailyAiSummary() },
                                    onSubmitGroundTruth = viewModel::submitGroundTruthReport,
                                    onClearGroundTruth = viewModel::clearGroundTruthReport,
                                    onOpenAlerts = { viewModel.selectTab(SkyPulseTab.ALERTS) },
                                    onAcknowledgeAlert = viewModel::acknowledgeAlert,
                                    onAcknowledgeAllAlerts = viewModel::acknowledgeAlerts,
                                    onOpenRadar = { viewModel.selectTab(SkyPulseTab.RADAR) },
                                    onOpenPrecipitationMap = { showFullscreenPrecipMap = true },
                                    onOpenMetricDetail = { metric -> activeMetricDetail = metric },
                                    onDeepAnalysisClick = viewModel::runDeepStormAnalysis,
                                    onToggleSaveCurrentLocation = { viewModel.toggleSaveLocation() },
                                    onRetry = { viewModel.refreshWeather() }
                                )

                                SkyPulseTab.RADAR -> RadarScreen(
                                    weatherState = weatherState,
                                    activeLocation = activeLocation,
                                    preferences = preferences,
                                    activeGroundTruthReport = activeGroundTruthReport,
                                    encryptedMeshEnabled = encryptedMeshEnabled,
                                    meshSharingConfig = meshSharingConfig,
                                    isSignedIn = isSignedIn,
                                    regionalMeshSnapshot = regionalMeshSnapshot,
                                    radarAlertAudioConfig = radarAlertAudioConfig,
                                    radarPaletteConfig = radarPaletteConfig,
                                    stationWeights = stationWeights,
                                    onUpdateStationWeights = viewModel::updateStationWeights,
                                    activeRadarLoopTrigger = activeRadarLoopTrigger,
                                    showRadarAiButton = aiConfig.isRadarAiActive,
                                    onRadarLoopFrameActive = viewModel::onRadarLoopFrameActive,
                                    onDismissRadarLoopAlert = viewModel::dismissRadarLoopAlert,
                                    onOpenStormAudioSettings = { showStormAudioSheet = true },
                                    onOpenRadarPaletteSettings = { showRadarPaletteSheet = true },
                                    onOpenEncryptedSharingSettings = { showEncryptedSharingSheet = true },
                                    onSubmitRadarReport = viewModel::submitGroundTruthReport,
                                    onClearRadarReport = viewModel::clearGroundTruthReport,
                                    onAskAiAboutRadar = {
                                        if (aiConfig.isCopilotTabVisible) {
                                            viewModel.selectTab(SkyPulseTab.COPILOT)
                                        }
                                        viewModel.sendChatMessage(
                                            rawPrompt = "Based on the current multi-station precipitation telemetry and Doppler radar for ${activeLocation.displayTitle}, what storm cells or precipitation changes should I expect over the next 3 hours?"
                                        )
                                    },
                                    onOpenAlerts = { viewModel.selectTab(SkyPulseTab.ALERTS) }
                                )

                                SkyPulseTab.ALERTS -> AlertsScreen(
                                    weatherState = weatherState,
                                    preferences = preferences,
                                    localNotificationsEnabled = localNotificationsEnabled,
                                    realTimeMonitorConfig = realTimeMonitorConfig,
                                    lastRealtimeScanMillis = lastRealtimeScanMillis,
                                    isScanningRealtimeHazards = isScanningRealtimeHazards,
                                    smartAlertRules = smartAlertRules,
                                    acknowledgedAlerts = acknowledgedAlerts,
                                    alertHistory = alertHistory,
                                    onClearAlertHistory = viewModel::clearAlertHistory,
                                    stormPrepCheckedIds = stormPrepCheckedIds,
                                    onToggleStormPrepItem = viewModel::toggleStormPrepItem,
                                    onResetStormPrepChecklist = viewModel::resetStormPrepChecklist,
                                    voiceStatus = voiceStatus,
                                    liveSearchReport = liveSearchReport,
                                    showLiveStormSearch = aiConfig.isLiveStormSearchActive,
                                    onToggleLocalNotifications = handleToggleLocalNotifications,
                                    onUpdateRealTimeMonitorConfig = viewModel::updateRealTimeMonitorConfig,
                                    backgroundUsageConfig = backgroundUsageConfig,
                                    backgroundHealthSnapshot = backgroundHealthSnapshot,
                                    onScanRealTimeHazardsNow = { viewModel.scanRealTimeSevereAlertsNow(announceIfClear = true) },
                                    onSendTestHazardPush = viewModel::sendTestSevereHazardNotification,
                                    onOpenWidgetGallery = { showWidgetGallerySheet = true },
                                    onOpenBackgroundUsageSettings = {
                                        backgroundHealthSnapshot = BackgroundHealthInspector.inspect(context)
                                        showBackgroundUsageSheet = true
                                    },
                                    onUpdateSmartAlertRules = viewModel::updateSmartAlertRules,
                                    onAcknowledgeAlert = viewModel::acknowledgeAlert,
                                    onAcknowledgeAllAlerts = viewModel::acknowledgeAlerts,
                                    onUnacknowledgeAlert = viewModel::unacknowledgeAlert,
                                    onUpdateAlertLevel = { level ->
                                        viewModel.updatePreferences(alertLevel = level)
                                    },
                                    onReadTextAloud = viewModel::readTextAloud,
                                    onStopSpeaking = viewModel::stopSpeaking,
                                    onRunLiveStormSearch = viewModel::runLiveStormSearchBriefing
                                )

                                SkyPulseTab.COPILOT -> VoiceCopilotScreen(
                                    chatState = chatMessagesState,
                                    selectedMode = selectedAiMode,
                                    isAiGenerating = isAiGenerating,
                                    streamingReply = streamingReply,
                                    streamingSources = streamingSources,
                                    aiError = aiError,
                                    voiceStatus = voiceStatus,
                                    micAmplitude = micAmplitude,
                                    aiConfig = aiConfig,
                                    onOpenAiSettings = { showAiConfigSheet = true },
                                    onSelectMode = viewModel::setAiMode,
                                    onSendMessage = { prompt -> viewModel.sendChatMessage(prompt) },
                                    onToggleVoiceCapture = handleVoiceToggle,
                                    onReadTextAloud = viewModel::readTextAloud,
                                    onStopSpeaking = viewModel::stopSpeaking,
                                    onClearHistory = viewModel::clearChatHistory
                                )
                            }
                            }
                    }
                }
            }
        }

            // Full-screen Pixel Weather drill-down metric screen rendered ABOVE Scaffold (covers TopAppBar & NavigationBar cleanly)
            AnimatedVisibility(
                visible = activeMetricDetail != null && weatherBundle != null,
                enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 14 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 14 }
            ) {
                val detailMetric = activeMetricDetail ?: lastRenderedMetricDetail
                if (detailMetric != null && weatherBundle != null) {
                    PixelMetricDetailScreen(
                        metricType = detailMetric,
                        bundle = weatherBundle,
                        useFahrenheit = preferences.useFahrenheit,
                        useMph = preferences.useMph,
                        onBack = { activeMetricDetail = null }
                    )
                }
            }

            // Full-screen Pixel Weather Precipitation Map rendered ABOVE Scaffold
            AnimatedVisibility(
                visible = showFullscreenPrecipMap && weatherBundle != null,
                enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 14 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 14 }
            ) {
                if (weatherBundle != null) {
                    PixelPrecipitationMapScreen(
                        bundle = weatherBundle,
                        onBack = { showFullscreenPrecipMap = false },
                        onOpenProRadar = {
                            showFullscreenPrecipMap = false
                            viewModel.selectTab(SkyPulseTab.RADAR)
                        }
                    )
                }
            }
        }
    }
    }

    if (showLocationSheet) {
        LocationManagerSheet(
            activeLocation = activeLocation,
            isActiveLocationSaved = isActiveLocationSaved,
            useFahrenheit = preferences.useFahrenheit,
            orderedSavedLocations = orderedSavedLocations,
            homeLocationId = homeLocationId,
            savedLocationPreviews = savedLocationPreviews,
            searchQuery = searchQuery,
            searchResults = searchResults,
            isSearching = isSearchingLocations,
            isLocatingGps = isLocatingGps,
            savedLocationsState = savedLocationsState,
            onSearchQueryChange = viewModel::updateSearchQuery,
            onRequestGpsLocation = handleRequestGps,
            onToggleSaveActiveLocation = { viewModel.toggleSaveLocation() },
            onSelectLocation = viewModel::selectLocation,
            onSaveLocation = { loc -> viewModel.saveCurrentLocation(loc, pinned = false) },
            onSetHomeLocation = viewModel::setHomeLocation,
            onMoveSavedLocation = viewModel::moveSavedLocation,
            onDeleteSaved = { id, name -> viewModel.deleteSavedLocation(id, name) },
            onOpenLocationRadar = { loc ->
                viewModel.selectLocation(loc)
                viewModel.selectTab(SkyPulseTab.RADAR)
            },
            onOpenCityComparison = { showCityComparisonSheet = true },
            onRefreshPreviews = { viewModel.refreshSavedLocationPreviews() },
            onDismiss = { showLocationSheet = false }
        )
    }

    if (showCityComparisonSheet) {
        MultiCityComparisonSheet(
            activeLocation = activeLocation,
            activeBundle = weatherBundle,
            savedLocations = orderedSavedLocations,
            previews = savedLocationPreviews,
            useFahrenheit = preferences.useFahrenheit,
            useMph = preferences.useMph,
            onSelectCity = viewModel::selectLocation,
            onRefreshPreviews = { viewModel.refreshSavedLocationPreviews() },
            onDismiss = { showCityComparisonSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsAndAccountSheet(
            isSignedIn = isSignedIn,
            userDisplayName = userDisplayName,
            preferences = preferences,
            localNotificationsEnabled = localNotificationsEnabled,
            aiConfig = aiConfig,
            radarAlertAudioConfig = radarAlertAudioConfig,
            radarPaletteConfig = radarPaletteConfig,
            backgroundUsageConfig = backgroundUsageConfig,
            backgroundHealthSnapshot = backgroundHealthSnapshot,
            personalStationConfig = personalStationConfig,
            pwsState = pwsState,
            summaryTone = summaryTone,
            onSelectSummaryTone = viewModel::setSummaryTone,
            onUpdateUnits = { useF, useMph ->
                viewModel.updatePreferences(useFahrenheit = useF, useMph = useMph)
            },
            onToggleVoiceAutoRead = { autoRead ->
                viewModel.updatePreferences(voiceAutoRead = autoRead)
            },
            onToggleLocalNotifications = handleToggleLocalNotifications,
            showHelpIcons = showHelpIcons,
            onToggleShowHelpIcons = viewModel::setShowHelpIcons,
            oledTrueBlack = oledTrueBlack,
            onToggleOledTrueBlack = viewModel::setOledTrueBlack,
            encryptedMeshEnabled = encryptedMeshEnabled,
            meshSharingConfig = meshSharingConfig,
            hasCirclePassphrase = hasCirclePassphrase,
            cachedForecastCount = cachedForecastCount,
            pendingRelayPacketCount = pendingRelayPacketCount,
            onReopenOnboarding = { viewModel.reopenOnboarding() },
            onWipeAllLocalData = {
                viewModel.wipeAllLocalData()
            },
            onOpenEncryptedSharingSettings = { showEncryptedSharingSheet = true },
            onOpenAiSettings = { showAiConfigSheet = true },
            onOpenStormAudioSettings = { showStormAudioSheet = true },
            onOpenRadarPaletteSettings = { showRadarPaletteSheet = true },
            onOpenBackgroundUsageSettings = {
                backgroundHealthSnapshot = BackgroundHealthInspector.inspect(context)
                showBackgroundUsageSheet = true
            },
            onOpenPwsSettings = { showPwsSheet = true },
            communityEnabledCount = enabledCommunityNetworks.size,
            communityConnectedKeyCount = configuredCommunityNetworks.size,
            onOpenCommunityNetworks = { showCommunityNetworksSheet = true },
            onOpenWidgetGallery = { showWidgetGallerySheet = true },
            onOpenLayoutCustomizer = { showLayoutCustomizerSheet = true },
            smartCardVisibilityConfig = smartCardVisibilityConfig,
            onOpenSmartCardsSettings = { showSmartCardsSheet = true },
            alertScheduleConfig = alertScheduleConfig,
            onOpenBriefingSettings = { showBriefingQuietSheet = true },
            autoDownweightOutliers = autoDownweightOutliers,
            onToggleAutoDownweightOutliers = viewModel::setAutoDownweightOutliers,
            outlierStationCount = outlierStationCount,
            onOpenSettingsProfile = { showSettingsProfileSheet = true },
            selectedAppIcon = selectedAppIcon,
            onSelectAppIcon = { variant ->
                if (variant != selectedAppIcon && AppIconManager.switchIcon(context, variant)) {
                    selectedAppIcon = variant
                    scope.launch {
                        snackbarHostState.showSnackbar("App icon switched to ${variant.label} — your home screen will refresh shortly")
                    }
                }
            },
            onOpenDebugLog = { showDebugLogSheet = true },
            onSignInWithGoogle = {
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        onAuthStateChanged()
                        scope.launch {
                            snackbarHostState.showSnackbar("Google Cloud Sync enabled")
                        }
                    },
                    onAuthError = { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    scope = scope,
                    onAuthCancelled = {}
                )
            },
            onSignOut = {
                viewModel.stopSpeaking()
                signOutUser(credentialManager, scope)
                onAuthStateChanged()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showSmartCardsSheet) {
        com.example.ui.components.SmartCardsSettingsSheet(
            config = smartCardVisibilityConfig,
            activeBundle = weatherBundle,
            useMph = preferences.useMph,
            onUpdateConfig = viewModel::updateSmartCardVisibilityConfig,
            onDismiss = { showSmartCardsSheet = false }
        )
    }

    if (showEncryptedSharingSheet) {
        EncryptedSharingSecuritySheet(
            isSignedIn = isSignedIn,
            encryptedMeshEnabled = encryptedMeshEnabled,
            meshSharingConfig = meshSharingConfig,
            hasCirclePassphrase = hasCirclePassphrase,
            regionalMeshSnapshot = regionalMeshSnapshot,
            activeLocalReport = activeGroundTruthReport,
            activeBundle = weatherBundle,
            meshSyncError = meshSyncError,
            lastDispatchSummary = lastMeshDispatchSummary,
            transportHealthChecks = transportHealthChecks,
            isRunningDiagnostics = isRunningMeshDiagnostics,
            pendingRelayPacketCount = pendingRelayPacketCount,
            isReRelayingPackets = isReRelayingPackets,
            onRunDiagnostics = viewModel::runTransportDiagnostics,
            onReRelayPackets = viewModel::reRelayCachedMeshPackets,
            onToggleEncryptedMesh = viewModel::setEncryptedMeshEnabled,
            onUpdateMeshSharingConfig = viewModel::updateMeshSharingConfig,
            onSaveCirclePassphrase = viewModel::saveCirclePassphrase,
            onClearCirclePassphrase = viewModel::clearCirclePassphrase,
            onGeneratePortablePacket = viewModel::generatePortableEncryptedPacket,
            onImportPortablePacket = viewModel::importPortableEncryptedPacket,
            onSignInWithGoogle = {
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        onAuthStateChanged()
                        scope.launch {
                            snackbarHostState.showSnackbar("Signed in for optional Google Cloud relay")
                        }
                    },
                    onAuthError = { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    scope = scope,
                    onAuthCancelled = {}
                )
            },
            onDismiss = { showEncryptedSharingSheet = false }
        )
    }

    if (showStormAudioSheet) {
        StormAlertAudioSheet(
            config = radarAlertAudioConfig,
            localNotificationsEnabled = localNotificationsEnabled,
            onUpdateConfig = viewModel::updateRadarAlertAudioConfig,
            onToggleLocalNotifications = handleToggleLocalNotifications,
            onPreviewTone = viewModel::previewStormAudioTone,
            onPreviewVibration = viewModel::previewStormVibration,
            onTestFullAlert = { previewTornado ->
                viewModel.triggerTestRadarStormAlert(previewTornado = previewTornado)
            },
            onDismiss = { showStormAudioSheet = false }
        )
    }

    if (showRadarPaletteSheet) {
        RadarPaletteSheet(
            config = radarPaletteConfig,
            onUpdateConfig = viewModel::updateRadarPaletteConfig,
            onDismiss = { showRadarPaletteSheet = false }
        )
    }

    if (showAiConfigSheet) {
        AiConfigurationSheet(
            aiConfig = aiConfig,
            hasSavedCustomKey = hasCustomApiKey,
            onUpdateAiConfig = viewModel::updateAiConfig,
            onSaveCustomApiKey = viewModel::saveCustomApiKey,
            onClearCustomApiKey = viewModel::clearCustomApiKey,
            onDismiss = { showAiConfigSheet = false }
        )
    }

    if (showLayoutCustomizerSheet) {
        ForecastLayoutCustomizerSheet(
            config = forecastLayoutConfig,
            aiSummaryActive = aiConfig.isDailySummaryActive,
            onUpdateConfig = viewModel::updateForecastLayoutConfig,
            onDismiss = { showLayoutCustomizerSheet = false }
        )
    }

    if (showPwsSheet) {
        PersonalWeatherStationSheet(
            config = personalStationConfig,
            hasSavedCredentials = hasPwsCredentials,
            pwsState = pwsState,
            onSaveAndTest = viewModel::saveAndTestPersonalStation,
            onDisconnect = viewModel::removePersonalStation,
            onDismiss = { showPwsSheet = false }
        )
    }

    if (showCommunityNetworksSheet) {
        CommunityStationNetworksSheet(
            enabledNetworks = enabledCommunityNetworks,
            configuredNetworks = configuredCommunityNetworks,
            testStates = communityNetworkTestStates,
            onToggleNetwork = viewModel::toggleCommunityNetwork,
            onSaveAndTest = viewModel::saveAndTestCommunityNetwork,
            onRemoveCredentials = viewModel::removeCommunityNetworkCredentials,
            onOpenPersonalStation = { showPwsSheet = true },
            onDismiss = { showCommunityNetworksSheet = false }
        )
    }

    if (showBriefingQuietSheet) {
        com.example.ui.components.BriefingAndQuietHoursSheet(
            config = alertScheduleConfig,
            onUpdateConfig = viewModel::updateAlertScheduleConfig,
            onSendTestBriefing = viewModel::sendTestMorningBriefing,
            onDismiss = { showBriefingQuietSheet = false }
        )
    }

    if (showWidgetGallerySheet) {
        WidgetGallerySheet(
            snapshot = latestWidgetSnapshot,
            onPinResultMessage = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            },
            onDismiss = { showWidgetGallerySheet = false }
        )
    }

    if (showBackgroundUsageSheet) {
        BackgroundUsageSheet(
            usageConfig = backgroundUsageConfig,
            monitorConfig = realTimeMonitorConfig,
            healthSnapshot = backgroundHealthSnapshot,
            runHistory = backgroundRunHistory,
            lastWidgetSyncMillis = lastWidgetBackgroundSyncMillis,
            isRunningSyncNow = isRunningBackgroundSyncNow,
            onSelectPowerMode = { mode ->
                viewModel.selectBackgroundPowerMode(mode)
                backgroundHealthSnapshot = BackgroundHealthInspector.inspect(context)
            },
            onUpdateUsageConfig = { cfg ->
                viewModel.updateBackgroundUsageConfig(cfg)
                backgroundHealthSnapshot = BackgroundHealthInspector.inspect(context)
            },
            onRunBackgroundSyncNow = {
                viewModel.runBackgroundSyncNow()
            },
            onRefreshHealth = {
                backgroundHealthSnapshot = BackgroundHealthInspector.inspect(context)
            },
            onDismiss = { showBackgroundUsageSheet = false }
        )
    }

    if (showSettingsProfileSheet) {
        SettingsProfileSheet(
            currentProfile = viewModel.buildPortableSettingsProfile(),
            onApplyImportedProfile = viewModel::applyImportedSettingsProfile,
            onDismiss = { showSettingsProfileSheet = false }
        )
    }

    if (showDebugLogSheet) {
        DebugLogSheet(onDismiss = { showDebugLogSheet = false })
    }

    if (!onboardingCompleted) {
        PrivacyOnboardingSheet(
            onConfigureEncryptedSharing = {
                viewModel.completeOnboarding()
                showEncryptedSharingSheet = true
            },
            onContinuePrivate = {
                viewModel.completeOnboarding()
            }
        )
    }
}

@Composable
private fun TabNavIcon(
    tab: SkyPulseTab,
    selected: Boolean,
    alertCount: Int
) {
    val icon = when (tab) {
        SkyPulseTab.FORECAST -> if (selected) Icons.Filled.Cloud else Icons.Outlined.Cloud
        SkyPulseTab.RADAR -> if (selected) Icons.Filled.Radar else Icons.Outlined.Radar
        SkyPulseTab.ALERTS -> if (selected) Icons.Filled.WarningAmber else Icons.Outlined.WarningAmber
        SkyPulseTab.COPILOT -> if (selected) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq
    }
    if (tab == SkyPulseTab.ALERTS && alertCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.error) {
                    Text(text = alertCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
