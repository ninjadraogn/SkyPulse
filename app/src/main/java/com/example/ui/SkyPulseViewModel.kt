package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiChatMode
import com.example.data.ai.AiFeatureConfig
import com.example.data.ai.AiProviderMode
import com.example.data.ai.GroundingSource
import com.example.data.ai.MeteorologyAiService
import com.example.data.ai.SecureAiKeyStore
import com.example.data.ai.VoiceAudioEngine
import com.example.data.ai.VoiceCommandAction
import com.example.data.alerts.AlertHistoryEngine
import com.example.data.alerts.AlertHistoryEntry
import com.example.data.alerts.AlertLifecycleHelper
import com.example.data.alerts.AlertScheduleConfig
import com.example.data.alerts.AlertScheduleEvaluator
import com.example.data.alerts.BackgroundPowerMode
import com.example.data.alerts.BackgroundRunRecord
import com.example.data.alerts.BackgroundSyncJobType
import com.example.data.alerts.BackgroundSyncOutcome
import com.example.data.alerts.BackgroundUsageConfig
import com.example.data.alerts.RadarLoopStormDetector
import com.example.data.alerts.RadarLoopStormTrigger
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.alerts.RealTimeHazardPush
import com.example.data.alerts.RealTimeSevereMonitorConfig
import com.example.data.alerts.SevereAlertClassifier
import com.example.data.alerts.SevereAlertNotifier
import com.example.data.alerts.SevereHazardCategory
import com.example.data.alerts.StormAudioAlertPlayer
import com.example.data.alerts.StormAudioToneProfile
import com.example.data.alerts.StormVibrationPattern
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.firebase.ChatMessageDoc
import com.example.data.firebase.LocalPrivateDataRepository
import com.example.data.firebase.SavedLocationDoc
import com.example.data.firebase.SkyPulseDataRepository
import com.example.data.firebase.UserPreferencesDoc
import com.example.data.mesh.DecentralizedMeshTransports
import com.example.data.mesh.EncryptedPeerRelayCache
import com.example.data.mesh.EncryptedWeatherMeshCrypto
import com.example.data.mesh.EncryptedWeatherMeshRepository
import com.example.data.mesh.MediumDispatchOutcome
import com.example.data.mesh.MeshSharingConfig
import com.example.data.mesh.RegionalMeshSnapshot
import com.example.data.mesh.SecureMeshPassphraseStore
import com.example.data.mesh.TransportHealthCheck
import com.example.data.weather.CommunityNetworkCredentials
import com.example.data.weather.CommunityNetworkId
import com.example.data.weather.CommunityNetworkKeyValidator
import com.example.data.weather.CommunityNetworkHelper
import com.example.data.weather.CommunityNetworkTestState
import com.example.data.weather.CommunityStationNetworkEngine
import com.example.data.weather.ConsensusCalculator
import com.example.data.weather.DeviceLocationProvider
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.ForecastSource
import com.example.data.weather.GeoLocation
import com.example.data.weather.GroundTruthReport
import com.example.data.weather.LocalTuningStore
import com.example.data.weather.OfflineWeatherCache
import com.example.data.weather.PersonalStationConfig
import com.example.data.weather.PersonalStationObservation
import com.example.data.weather.PersonalWeatherStationClient
import com.example.data.weather.PwsCredentials
import com.example.data.weather.PwsSyncState
import com.example.data.weather.RadarColorPaletteConfig
import com.example.data.weather.SavedLocationPreview
import com.example.data.weather.SecureCommunityCredentialStore
import com.example.data.weather.SecurePwsCredentialStore
import com.example.data.weather.SmartAlertRules
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.SummaryTone
import com.example.data.weather.WeatherApiClient
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WidgetSnapshotBuilder
import com.example.data.weather.WidgetWeatherSnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TAG = "SkyPulseViewModel"
private const val STOP_TIMEOUT_MS = 5000L

enum class SkyPulseTab(val route: String, val label: String) {
    FORECAST("forecast", "Forecast"),
    RADAR("radar", "Radar"),
    ALERTS("alerts", "Alerts"),
    COPILOT("copilot", "Voice AI")
}

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val bundle: WeatherBundle) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
}

sealed interface FirestoreListState<out T> {
    data object Loading : FirestoreListState<Nothing>
    data class Success<T>(val data: T) : FirestoreListState<T>
    data class Error(val message: String) : FirestoreListState<Nothing>
}

data class VoiceStatusUi(
    val isListening: Boolean = false,
    val isProcessing: Boolean = false,
    val isSpeaking: Boolean = false,
    val lastTranscript: String = "",
    val lastStatusLabel: String = "Ready for voice command",
    val errorMessage: String? = null
)

data class LiveSearchAlertReport(
    val isLoading: Boolean = false,
    val text: String = "",
    val sources: List<GroundingSource> = emptyList(),
    val errorMessage: String? = null
)

data class DailyAiSummaryUi(
    val isLoading: Boolean = false,
    val summaryText: String = "",
    val errorMessage: String? = null,
    val forLocationKey: String = ""
)

val DEFAULT_WEATHER_LOCATION = GeoLocation(
    name = "San Francisco",
    region = "California",
    country = "United States",
    latitude = 37.7749,
    longitude = -122.4194
)

class SkyPulseViewModel(
    private val currentUserId: String,
    private val dataRepository: SkyPulseDataRepository,
    private val weatherClient: WeatherApiClient,
    private val aiService: MeteorologyAiService,
    private val voiceEngine: VoiceAudioEngine,
    private val locationProvider: DeviceLocationProvider,
    private val severeAlertNotifier: SevereAlertNotifier,
    private val stormAudioPlayer: StormAudioAlertPlayer,
    private val localTuningStore: LocalTuningStore,
    private val secureAiKeyStore: SecureAiKeyStore,
    private val pwsClient: PersonalWeatherStationClient,
    private val securePwsStore: SecurePwsCredentialStore,
    private val secureCommunityStore: SecureCommunityCredentialStore? = null,
    private val secureMeshPassphraseStore: SecureMeshPassphraseStore,
    private val decentralizedTransports: DecentralizedMeshTransports? = null,
    private val encryptedMeshRepository: EncryptedWeatherMeshRepository? = null,
    private val offlineWeatherCache: OfflineWeatherCache? = null,
    private val peerRelayCache: EncryptedPeerRelayCache? = null,
    private val onWidgetSnapshotUpdated: () -> Unit = {},
    private val onRealTimeMonitorScheduleChanged: (RealTimeSevereMonitorConfig, Boolean) -> Unit = { _, _ -> }
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(SkyPulseTab.FORECAST)
    val selectedTab: StateFlow<SkyPulseTab> = _selectedTab.asStateFlow()

    private val _stationWeights = MutableStateFlow(localTuningStore.loadWeights())
    val stationWeights: StateFlow<StationWeightConfig> = _stationWeights.asStateFlow()

    private val _enabledCommunityNetworks = MutableStateFlow(localTuningStore.loadEnabledCommunityNetworks())
    val enabledCommunityNetworks: StateFlow<Set<CommunityNetworkId>> = _enabledCommunityNetworks.asStateFlow()

    private val _configuredCommunityNetworks = MutableStateFlow(secureCommunityStore?.configuredNetworkIds().orEmpty())
    val configuredCommunityNetworks: StateFlow<Set<CommunityNetworkId>> = _configuredCommunityNetworks.asStateFlow()

    private val _communityNetworkTestStates = MutableStateFlow<Map<CommunityNetworkId, CommunityNetworkTestState>>(emptyMap())
    val communityNetworkTestStates: StateFlow<Map<CommunityNetworkId, CommunityNetworkTestState>> = _communityNetworkTestStates.asStateFlow()

    private val _forecastSource = MutableStateFlow(localTuningStore.loadForecastSource())
    val forecastSource: StateFlow<ForecastSource> = _forecastSource.asStateFlow()

    private val _summaryTone = MutableStateFlow(localTuningStore.loadSummaryTone())
    val summaryTone: StateFlow<SummaryTone> = _summaryTone.asStateFlow()

    private val _aiConfig = MutableStateFlow(localTuningStore.loadAiFeatureConfig())
    val aiConfig: StateFlow<AiFeatureConfig> = _aiConfig.asStateFlow()

    private val _hasCustomApiKey = MutableStateFlow(secureAiKeyStore.hasApiKey())
    val hasCustomApiKey: StateFlow<Boolean> = _hasCustomApiKey.asStateFlow()

    private val _forecastLayoutConfig = MutableStateFlow(localTuningStore.loadForecastLayoutConfig())
    val forecastLayoutConfig: StateFlow<ForecastLayoutConfig> = _forecastLayoutConfig.asStateFlow()

    private val _smartCardVisibilityConfig = MutableStateFlow(localTuningStore.loadSmartCardVisibilityConfig())
    val smartCardVisibilityConfig: StateFlow<com.example.data.weather.SmartCardVisibilityConfig> =
        _smartCardVisibilityConfig.asStateFlow()

    private val _smartAlertRules = MutableStateFlow(localTuningStore.loadSmartAlertRules())
    val smartAlertRules: StateFlow<SmartAlertRules> = _smartAlertRules.asStateFlow()

    private val _acknowledgedAlerts = MutableStateFlow(localTuningStore.loadAcknowledgedAlerts())
    val acknowledgedAlerts: StateFlow<Map<String, String>> = _acknowledgedAlerts.asStateFlow()

    private val _alertHistory = MutableStateFlow(localTuningStore.loadAlertHistory())
    val alertHistory: StateFlow<List<AlertHistoryEntry>> = _alertHistory.asStateFlow()

    private val _localNotificationsEnabled = MutableStateFlow(localTuningStore.isLocalNotificationsEnabled())
    val localNotificationsEnabled: StateFlow<Boolean> = _localNotificationsEnabled.asStateFlow()

    private val _alertScheduleConfig = MutableStateFlow(localTuningStore.loadAlertScheduleConfig())
    val alertScheduleConfig: StateFlow<AlertScheduleConfig> = _alertScheduleConfig.asStateFlow()

    private val _showHelpIcons = MutableStateFlow(localTuningStore.isShowHelpIconsEnabled())
    val showHelpIcons: StateFlow<Boolean> = _showHelpIcons.asStateFlow()

    private val _oledTrueBlack = MutableStateFlow(localTuningStore.isOledTrueBlackEnabled())
    val oledTrueBlack: StateFlow<Boolean> = _oledTrueBlack.asStateFlow()

    private val _autoDownweightOutliers = MutableStateFlow(localTuningStore.isAutoDownweightOutliersEnabled())
    val autoDownweightOutliers: StateFlow<Boolean> = _autoDownweightOutliers.asStateFlow()

    private val _stormPrepCheckedIds = MutableStateFlow(localTuningStore.loadStormPrepCheckedIds())
    val stormPrepCheckedIds: StateFlow<Set<String>> = _stormPrepCheckedIds.asStateFlow()

    private val alertLifecycleHelper = AlertLifecycleHelper(localTuningStore, severeAlertNotifier)
    private val communityNetworkHelper = CommunityNetworkHelper(localTuningStore, secureCommunityStore)

    private val _radarAlertAudioConfig = MutableStateFlow(localTuningStore.loadRadarAlertAudioConfig())
    val radarAlertAudioConfig: StateFlow<RadarStormAlertAudioConfig> = _radarAlertAudioConfig.asStateFlow()

    private val _radarPaletteConfig = MutableStateFlow(localTuningStore.loadRadarPaletteConfig())
    val radarPaletteConfig: StateFlow<RadarColorPaletteConfig> = _radarPaletteConfig.asStateFlow()

    private val _realTimeMonitorConfig = MutableStateFlow(localTuningStore.loadRealTimeMonitorConfig())
    val realTimeMonitorConfig: StateFlow<RealTimeSevereMonitorConfig> = _realTimeMonitorConfig.asStateFlow()

    private val _backgroundUsageConfig = MutableStateFlow(localTuningStore.loadBackgroundUsageConfig())
    val backgroundUsageConfig: StateFlow<BackgroundUsageConfig> = _backgroundUsageConfig.asStateFlow()

    private val _backgroundRunHistory = MutableStateFlow(localTuningStore.loadBackgroundRunHistory())
    val backgroundRunHistory: StateFlow<List<BackgroundRunRecord>> = _backgroundRunHistory.asStateFlow()

    private val _lastWidgetBackgroundSyncMillis = MutableStateFlow(localTuningStore.loadLastWidgetBackgroundSyncMillis())
    val lastWidgetBackgroundSyncMillis: StateFlow<Long> = _lastWidgetBackgroundSyncMillis.asStateFlow()

    private val _isRunningBackgroundSyncNow = MutableStateFlow(false)
    val isRunningBackgroundSyncNow: StateFlow<Boolean> = _isRunningBackgroundSyncNow.asStateFlow()

    private var isAppInForeground: Boolean = true

    private val _lastRealtimeScanMillis = MutableStateFlow(localTuningStore.loadLastRealtimeScanMillis())
    val lastRealtimeScanMillis: StateFlow<Long> = _lastRealtimeScanMillis.asStateFlow()

    private val _isScanningRealtimeHazards = MutableStateFlow(false)
    val isScanningRealtimeHazards: StateFlow<Boolean> = _isScanningRealtimeHazards.asStateFlow()

    private val _latestWidgetSnapshot = MutableStateFlow(localTuningStore.loadWidgetSnapshot())
    val latestWidgetSnapshot: StateFlow<WidgetWeatherSnapshot?> = _latestWidgetSnapshot.asStateFlow()

    private val _activeRadarLoopTrigger = MutableStateFlow<RadarLoopStormTrigger?>(null)
    val activeRadarLoopTrigger: StateFlow<RadarLoopStormTrigger?> = _activeRadarLoopTrigger.asStateFlow()

    private val _personalStationConfig = MutableStateFlow(localTuningStore.loadPersonalStationConfig())
    val personalStationConfig: StateFlow<PersonalStationConfig> = _personalStationConfig.asStateFlow()

    private val _hasPwsCredentials = MutableStateFlow(securePwsStore.hasCredentials())
    val hasPwsCredentials: StateFlow<Boolean> = _hasPwsCredentials.asStateFlow()

    private val _pwsState = MutableStateFlow<PwsSyncState>(PwsSyncState.Disconnected)
    val pwsState: StateFlow<PwsSyncState> = _pwsState.asStateFlow()

    private val triggeredRadarLoopKeys = mutableSetOf<String>()

    private var rawWeatherBundle: WeatherBundle? = null

    private val _activeLocation = MutableStateFlow(DEFAULT_WEATHER_LOCATION)
    val activeLocation: StateFlow<GeoLocation> = _activeLocation.asStateFlow()

    private val _weatherState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val weatherState: StateFlow<WeatherUiState> = _weatherState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isLocatingGps = MutableStateFlow(false)
    val isLocatingGps: StateFlow<Boolean> = _isLocatingGps.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<GeoLocation>>(emptyList())
    val searchResults: StateFlow<List<GeoLocation>> = _searchResults.asStateFlow()

    private val _isSearchingLocations = MutableStateFlow(false)
    val isSearchingLocations: StateFlow<Boolean> = _isSearchingLocations.asStateFlow()

    private val _selectedAiMode = MutableStateFlow(AiChatMode.FAST)
    val selectedAiMode: StateFlow<AiChatMode> = _selectedAiMode.asStateFlow()

    private val _isAiGenerating = MutableStateFlow(false)
    val isAiGenerating: StateFlow<Boolean> = _isAiGenerating.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _streamingSources = MutableStateFlow<List<GroundingSource>>(emptyList())
    val streamingSources: StateFlow<List<GroundingSource>> = _streamingSources.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _voiceStatus = MutableStateFlow(VoiceStatusUi())
    val voiceStatus: StateFlow<VoiceStatusUi> = _voiceStatus.asStateFlow()

    private val _liveSearchAlertReport = MutableStateFlow(LiveSearchAlertReport())
    val liveSearchAlertReport: StateFlow<LiveSearchAlertReport> = _liveSearchAlertReport.asStateFlow()

    private val _dailyAiSummary = MutableStateFlow(DailyAiSummaryUi())
    val dailyAiSummary: StateFlow<DailyAiSummaryUi> = _dailyAiSummary.asStateFlow()

    private val _homeLocationId = MutableStateFlow(localTuningStore.loadHomeLocationId())
    val homeLocationId: StateFlow<String?> = _homeLocationId.asStateFlow()

    private val _savedLocationOrder = MutableStateFlow(localTuningStore.loadLocationOrder())

    private val _savedLocationPreviews = MutableStateFlow<Map<String, SavedLocationPreview>>(emptyMap())
    val savedLocationPreviews: StateFlow<Map<String, SavedLocationPreview>> = _savedLocationPreviews.asStateFlow()

    private val _groundTruthReports = MutableStateFlow(localTuningStore.loadGroundTruthReports())
    val groundTruthReports: StateFlow<Map<String, GroundTruthReport>> = _groundTruthReports.asStateFlow()

    // Opt-in End-to-End Encrypted Regional Weather Mesh (strictly OFF by default)
    private val _encryptedMeshEnabled = MutableStateFlow(localTuningStore.isEncryptedMeshEnabled())
    val encryptedMeshEnabled: StateFlow<Boolean> = _encryptedMeshEnabled.asStateFlow()

    private val _meshSharingConfig = MutableStateFlow(localTuningStore.loadMeshSharingConfig())
    val meshSharingConfig: StateFlow<MeshSharingConfig> = _meshSharingConfig.asStateFlow()

    private val _hasCirclePassphrase = MutableStateFlow(secureMeshPassphraseStore.hasCirclePassphrase())
    val hasCirclePassphrase: StateFlow<Boolean> = _hasCirclePassphrase.asStateFlow()

    private val _meshPassphraseVersion = MutableStateFlow(0)

    private val _isBroadcastingMeshReport = MutableStateFlow(false)
    val isBroadcastingMeshReport: StateFlow<Boolean> = _isBroadcastingMeshReport.asStateFlow()

    private val _meshSyncError = MutableStateFlow<String?>(null)
    val meshSyncError: StateFlow<String?> = _meshSyncError.asStateFlow()

    private val _lastMeshDispatchSummary = MutableStateFlow<String?>(null)
    val lastMeshDispatchSummary: StateFlow<String?> = _lastMeshDispatchSummary.asStateFlow()

    private val _transportHealthChecks = MutableStateFlow<List<TransportHealthCheck>>(emptyList())
    val transportHealthChecks: StateFlow<List<TransportHealthCheck>> = _transportHealthChecks.asStateFlow()

    private val _isRunningMeshDiagnostics = MutableStateFlow(false)
    val isRunningMeshDiagnostics: StateFlow<Boolean> = _isRunningMeshDiagnostics.asStateFlow()

    private val _pendingRelayPacketCount = MutableStateFlow(
        peerRelayCache?.countUnexpired(_meshSharingConfig.value.reportLifetime.durationMillis) ?: 0
    )
    val pendingRelayPacketCount: StateFlow<Int> = _pendingRelayPacketCount.asStateFlow()

    private val _isReRelayingPackets = MutableStateFlow(false)
    val isReRelayingPackets: StateFlow<Boolean> = _isReRelayingPackets.asStateFlow()

    private val _isShowingOfflineCache = MutableStateFlow(false)
    val isShowingOfflineCache: StateFlow<Boolean> = _isShowingOfflineCache.asStateFlow()

    private val _offlineCacheTimestampMillis = MutableStateFlow<Long?>(null)
    val offlineCacheTimestampMillis: StateFlow<Long?> = _offlineCacheTimestampMillis.asStateFlow()

    private val _cachedForecastCount = MutableStateFlow(offlineWeatherCache?.cachedLocationCount() ?: 0)
    val cachedForecastCount: StateFlow<Int> = _cachedForecastCount.asStateFlow()

    private val _onboardingCompleted = MutableStateFlow(localTuningStore.isOnboardingCompleted())
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    private val _cloudMeshSnapshot = MutableStateFlow<RegionalMeshSnapshot?>(null)
    private val _importedPeerReports = MutableStateFlow<List<EncryptedWeatherMeshCrypto.DecryptedRegionalReport>>(emptyList())
    private var meshObserverJob: Job? = null

    val regionalMeshSnapshot: StateFlow<RegionalMeshSnapshot?> = combine(
        _activeLocation,
        _cloudMeshSnapshot,
        _importedPeerReports,
        _meshPassphraseVersion,
        _meshSharingConfig
    ) { loc, cloudSnap, importedPeers, _, config ->
        val cell = EncryptedWeatherMeshCrypto.toRegionalGridCell(
            loc.latitude,
            loc.longitude,
            config.zonePrecision
        )
        val passphrase = secureMeshPassphraseStore.loadCirclePassphrase()
        val cellHash = EncryptedWeatherMeshCrypto.computeBlindCellHash(cell, passphrase)
        val nowMs = System.currentTimeMillis()
        val minEpochSec = (nowMs - config.reportLifetime.durationMillis) / 1000L

        val matchingImported = importedPeers.filter {
            it.cellHash == cellHash && it.roundedEpochSec >= minEpochSec
        }
        val baseReports = if (cloudSnap != null && cloudSnap.gridCell.canonicalId == cell.canonicalId) {
            cloudSnap.reports.filter { it.roundedEpochSec >= minEpochSec }
        } else {
            emptyList()
        }
        val mergedReports = (baseReports + matchingImported)
            .sortedByDescending { it.roundedEpochSec }
            .distinctBy { it.reportId }

        if (cloudSnap != null && cloudSnap.gridCell.canonicalId == cell.canonicalId) {
            cloudSnap.copy(reports = mergedReports)
        } else {
            RegionalMeshSnapshot(
                gridCell = cell,
                blindCellTagPreview = "${cellHash.take(8)}…${cellHash.takeLast(6)}",
                activeEpochBucket = EncryptedWeatherMeshCrypto.currentTimeBucket(nowMs),
                isPrivateCircle = !passphrase.isNullOrBlank(),
                reports = mergedReports
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null
    )

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    val micAmplitude: StateFlow<Float> = voiceEngine.amplitude

    // Two-tier repository flow error unwrapping
    val savedLocationsState: StateFlow<FirestoreListState<List<SavedLocationDoc>>> =
        dataRepository.observeSavedLocations(currentUserId)
            .map<List<SavedLocationDoc>, FirestoreListState<List<SavedLocationDoc>>> {
                FirestoreListState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing saved locations", root)
                emit(FirestoreListState.Error(root.message ?: "Failed to load saved locations"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = FirestoreListState.Loading
            )

    val orderedSavedLocations: StateFlow<List<SavedLocationDoc>> =
        combine(savedLocationsState, _homeLocationId, _savedLocationOrder) { state, homeId, customOrder ->
            val raw = (state as? FirestoreListState.Success)?.data.orEmpty()
            val indexMap = customOrder.withIndex().associate { it.value to it.index }
            raw.sortedWith(
                compareByDescending<SavedLocationDoc> { it.id == homeId }
                    .thenBy { indexMap[it.id] ?: Int.MAX_VALUE }
                    .thenByDescending { it.pinned }
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val isActiveLocationSaved: StateFlow<Boolean> =
        combine(_activeLocation, savedLocationsState) { active, savedState ->
            val saved = (savedState as? FirestoreListState.Success)?.data.orEmpty()
            saved.any { isSameLocation(it, active) }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false
        )

    val chatMessagesState: StateFlow<FirestoreListState<List<ChatMessageDoc>>> =
        dataRepository.observeChatMessages(currentUserId)
            .map<List<ChatMessageDoc>, FirestoreListState<List<ChatMessageDoc>>> {
                FirestoreListState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing chat messages", root)
                emit(FirestoreListState.Error(root.message ?: "Failed to load conversation history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = FirestoreListState.Loading
            )

    val preferencesState: StateFlow<UserPreferencesDoc> =
        dataRepository.observePreferences(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing user preferences", firestoreError ?: error)
                emit(UserPreferencesDoc(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UserPreferencesDoc(userId = currentUserId)
            )

    private var weatherJob: Job? = null
    private var pwsJob: Job? = null
    private var searchJob: Job? = null
    private var aiJob: Job? = null
    private var dailySummaryJob: Job? = null
    private var previewsJob: Job? = null
    private var realtimeMonitorLoopJob: Job? = null
    private var hasAutoSelectedSaved = false
    private var lastSyncedCloudProfileJson: String? = null
    private var isApplyingRemoteCloudProfile = false

    init {
        refreshWeather(_activeLocation.value)
        if (_personalStationConfig.value.enabled) {
            refreshPersonalStation()
        }
        syncRealTimeMonitorLifecycle()
        viewModelScope.launch {
            voiceEngine.isSpeaking.collect { speaking ->
                _voiceStatus.value = _voiceStatus.value.copy(
                    isSpeaking = speaking,
                    lastStatusLabel = if (speaking) "Reading aloud..." else if (_voiceStatus.value.isListening) "Listening..." else "Ready for voice command"
                )
            }
        }
        viewModelScope.launch {
            voiceEngine.isRecording.collect { recording ->
                _voiceStatus.value = _voiceStatus.value.copy(
                    isListening = recording,
                    lastStatusLabel = if (recording) "Listening to your command..." else _voiceStatus.value.lastStatusLabel
                )
            }
        }
        viewModelScope.launch {
            orderedSavedLocations.collect { list ->
                if (!hasAutoSelectedSaved && list.isNotEmpty()) {
                    hasAutoSelectedSaved = true
                    val homeId = _homeLocationId.value
                    val primary = list.firstOrNull { it.id == homeId }
                        ?: list.firstOrNull { it.pinned }
                        ?: list.first()
                    if (!isSameLocation(primary, _activeLocation.value)) {
                        selectLocation(primary.toGeoLocation())
                    }
                }
                if (list.isNotEmpty()) {
                    refreshSavedLocationPreviews(list)
                }
            }
        }
        if (currentUserId != com.example.data.firebase.LOCAL_PRIVATE_USER_ID) {
            viewModelScope.launch {
                preferencesState.collect { doc ->
                    val remoteJson = doc.portableProfileJson.trim()
                    if (remoteJson.isNotEmpty() && remoteJson != lastSyncedCloudProfileJson) {
                        val imported = com.example.data.security.SettingsProfileEngine.importJson(remoteJson)
                        if (imported is com.example.data.security.SettingsImportResult.Success) {
                            lastSyncedCloudProfileJson = remoteJson
                            applyRemoteCloudSettingsProfile(imported.profile)
                        }
                    }
                }
            }
        }
        restartRegionalMeshObserver()
    }

    private fun restartRegionalMeshObserver() {
        meshObserverJob?.cancel()
        if (!_encryptedMeshEnabled.value) {
            _cloudMeshSnapshot.value = null
            _meshSyncError.value = null
            return
        }
        val loc = _activeLocation.value
        val config = _meshSharingConfig.value.normalized()
        val passphrase = secureMeshPassphraseStore.loadCirclePassphrase()
        val cell = EncryptedWeatherMeshCrypto.toRegionalGridCell(loc.latitude, loc.longitude, config.zonePrecision)
        val cellHash = EncryptedWeatherMeshCrypto.computeBlindCellHash(cell, passphrase)
        val topic = EncryptedWeatherMeshCrypto.computeOpenRelayTopic(cellHash)
        val transports = decentralizedTransports
        val repo = encryptedMeshRepository

        meshObserverJob = viewModelScope.launch {
            _meshSyncError.value = null

            // Optional Google Cloud Firestore relay
            if (config.googleCloudRelayEnabled && repo != null) {
                launch {
                    repo.observeRegionalReports(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        circlePassphrase = passphrase,
                        config = config
                    ).catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Encrypted cloud mesh observer error", root)
                        _meshSyncError.value = root.localizedMessage ?: "Cloud relay temporarily unavailable"
                    }.collect { snap ->
                        _cloudMeshSnapshot.value = snap
                        _meshSyncError.value = null
                    }
                }
            } else {
                _cloudMeshSnapshot.value = null
            }

            if (transports != null) {
                val rawCacheHook: (String, String) -> Unit = { token, src ->
                    if (peerRelayCache?.storePacket(
                            compactPacket = token,
                            sourceTransport = src,
                            topicHint = topic,
                            maxAgeMillis = config.reportLifetime.durationMillis
                        ) == true
                    ) {
                        _pendingRelayPacketCount.value =
                            peerRelayCache.countUnexpired(config.reportLifetime.durationMillis)
                    }
                }

                // Account-free Open HTTPS Pub-Sub Relay
                if (config.openRelayEnabled) {
                    launch {
                        transports.observeOpenRelay(
                            baseUrl = config.openRelayBaseUrl,
                            topic = topic,
                            expectedLat = loc.latitude,
                            expectedLon = loc.longitude,
                            config = config,
                            circlePassphrase = passphrase,
                            onRawPacketReceived = rawCacheHook
                        ).collect { batch ->
                            mergeIncomingPeerReports(batch)
                        }
                    }
                }

                // Account-free, zero-internet Reticulum LAN UDP Multicast
                if (config.reticulumLanEnabled) {
                    launch {
                        transports.observeReticulumLanUdp(
                            expectedLat = loc.latitude,
                            expectedLon = loc.longitude,
                            config = config,
                            circlePassphrase = passphrase,
                            onRawPacketReceived = rawCacheHook
                        ).collect { report ->
                            mergeIncomingPeerReports(listOf(report))
                        }
                    }
                }

                // Account-free Reticulum TCP/HDLC transport node (rnsd)
                if (config.reticulumTcpEnabled && config.reticulumTcpHost.isNotBlank()) {
                    launch {
                        transports.observeReticulumTcpNode(
                            host = config.reticulumTcpHost,
                            port = config.reticulumTcpPort,
                            expectedLat = loc.latitude,
                            expectedLon = loc.longitude,
                            config = config,
                            circlePassphrase = passphrase,
                            onRawPacketReceived = rawCacheHook
                        ).collect { report ->
                            mergeIncomingPeerReports(listOf(report))
                        }
                    }
                }

                // Account-free Meshtastic LoRa TCP node
                if (config.meshtasticTcpEnabled && config.meshtasticTcpHost.isNotBlank()) {
                    launch {
                        transports.observeMeshtasticTcpNode(
                            host = config.meshtasticTcpHost,
                            port = config.meshtasticTcpPort,
                            expectedLat = loc.latitude,
                            expectedLon = loc.longitude,
                            config = config,
                            circlePassphrase = passphrase,
                            onRawPacketReceived = rawCacheHook
                        ).collect { report ->
                            mergeIncomingPeerReports(listOf(report))
                        }
                    }
                }
            }
        }
    }

    private fun mergeIncomingPeerReports(
        incoming: List<EncryptedWeatherMeshCrypto.DecryptedRegionalReport>
    ) {
        if (incoming.isEmpty()) return
        val incomingIds = incoming.map { it.reportId }.toSet()
        val kept = _importedPeerReports.value.filterNot { it.reportId in incomingIds }
        _importedPeerReports.value = (incoming + kept)
            .sortedByDescending { it.roundedEpochSec }
            .take(40)
    }

    fun completeOnboarding() {
        localTuningStore.setOnboardingCompleted(true)
        _onboardingCompleted.value = true
    }

    fun reopenOnboarding() {
        _onboardingCompleted.value = false
    }

    fun runTransportDiagnostics() {
        val transports = decentralizedTransports ?: return
        if (_isRunningMeshDiagnostics.value) return
        val config = _meshSharingConfig.value.normalized()
        viewModelScope.launch {
            _isRunningMeshDiagnostics.value = true
            val checks = transports.runTransportDiagnostics(
                config = config,
                isSignedIn = encryptedMeshRepository != null
            )
            _transportHealthChecks.value = checks
            _isRunningMeshDiagnostics.value = false
            val ok = checks.count { it.isEnabled && it.isReachable }
            val enabled = checks.count { it.isEnabled }
            _bannerMessage.value = "Mesh check: $ok/$enabled enabled transport(s) reachable"
        }
    }

    fun reRelayCachedMeshPackets() {
        val transports = decentralizedTransports ?: return
        val cache = peerRelayCache ?: return
        if (_isReRelayingPackets.value) return
        val config = _meshSharingConfig.value.normalized()
        val cached = cache.loadPackets(config.reportLifetime.durationMillis)
        _pendingRelayPacketCount.value = cached.size
        if (cached.isEmpty()) {
            _bannerMessage.value = "Relay cache is empty — no pending encrypted packets"
            return
        }
        viewModelScope.launch {
            _isReRelayingPackets.value = true
            var forwardedPackets = 0
            for (item in cached.take(15)) {
                val outcomes = coroutineScope {
                    val jobs = mutableListOf<kotlinx.coroutines.Deferred<MediumDispatchOutcome>>()
                    if (config.openRelayEnabled && item.topicHint.isNotBlank()) {
                        jobs.add(async { transports.publishToOpenRelay(config.openRelayBaseUrl, item.topicHint, item.compactPacket) })
                    }
                    if (config.reticulumLanEnabled) {
                        jobs.add(async { transports.broadcastReticulumLanUdp(item.compactPacket) })
                    }
                    if (config.reticulumTcpEnabled && config.reticulumTcpHost.isNotBlank()) {
                        jobs.add(async { transports.publishToReticulumTcpNode(config.reticulumTcpHost, config.reticulumTcpPort, item.compactPacket) })
                    }
                    if (config.meshtasticTcpEnabled && config.meshtasticTcpHost.isNotBlank()) {
                        jobs.add(async { transports.publishToMeshtasticTcpNode(config.meshtasticTcpHost, config.meshtasticTcpPort, item.compactPacket) })
                    }
                    jobs.awaitAll()
                }
                if (outcomes.any { it.succeeded }) forwardedPackets++
            }
            _isReRelayingPackets.value = false
            _bannerMessage.value = "Re-relayed $forwardedPackets/${cached.take(15).size} cached encrypted packet(s) across active mediums"
        }
    }

    fun wipeAllLocalData(onComplete: () -> Unit = {}) {
        meshObserverJob?.cancel()
        localTuningStore.clearAll()
        offlineWeatherCache?.clearAll()
        peerRelayCache?.clearAll()
        secureMeshPassphraseStore.clearCirclePassphrase()
        secureAiKeyStore.clearApiKey()
        securePwsStore.clearCredentials()
        secureCommunityStore?.clearAll()
        EncryptedWeatherMeshCrypto.clearDerivedKeyCache()
        AppDebugLogger.clear()
        (dataRepository as? LocalPrivateDataRepository)?.clearAllLocalData()

        _encryptedMeshEnabled.value = false
        _meshSharingConfig.value = MeshSharingConfig()
        _hasCirclePassphrase.value = false
        _hasCustomApiKey.value = false
        _hasPwsCredentials.value = false
        _enabledCommunityNetworks.value = CommunityNetworkId.defaultEnabledSet
        _configuredCommunityNetworks.value = emptySet()
        _communityNetworkTestStates.value = emptyMap()
        _groundTruthReports.value = emptyMap()
        _importedPeerReports.value = emptyList()
        _cloudMeshSnapshot.value = null
        _lastMeshDispatchSummary.value = null
        _transportHealthChecks.value = emptyList()
        _pendingRelayPacketCount.value = 0
        _cachedForecastCount.value = 0
        _isShowingOfflineCache.value = false
        _offlineCacheTimestampMillis.value = null
        _stationWeights.value = StationWeightConfig()
        _forecastSource.value = ForecastSource.AUTO_CONSENSUS
        _summaryTone.value = SummaryTone.FRIENDLY
        _aiConfig.value = AiFeatureConfig()
        _personalStationConfig.value = PersonalStationConfig()
        _pwsState.value = PwsSyncState.Disconnected
        _forecastLayoutConfig.value = ForecastLayoutConfig()
        _smartCardVisibilityConfig.value = com.example.data.weather.SmartCardVisibilityConfig()
        _smartAlertRules.value = SmartAlertRules()
        _acknowledgedAlerts.value = emptyMap()
        _alertHistory.value = emptyList()
        _autoDownweightOutliers.value = true
        _stormPrepCheckedIds.value = emptySet()
        _localNotificationsEnabled.value = true
        _alertScheduleConfig.value = AlertScheduleConfig()
        _showHelpIcons.value = true
        _oledTrueBlack.value = false
        _radarAlertAudioConfig.value = RadarStormAlertAudioConfig()
        _radarPaletteConfig.value = RadarColorPaletteConfig()
        _realTimeMonitorConfig.value = RealTimeSevereMonitorConfig()
        _backgroundUsageConfig.value = BackgroundUsageConfig()
        _backgroundRunHistory.value = emptyList()
        _homeLocationId.value = null
        _savedLocationOrder.value = emptyList()
        _onboardingCompleted.value = false
        _bannerMessage.value = "All local data, caches, keys, and logs securely wiped"
        onComplete()
    }

    fun selectTab(tab: SkyPulseTab) {
        _selectedTab.value = tab
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun selectLocation(location: GeoLocation) {
        _activeLocation.value = location
        _liveSearchAlertReport.value = LiveSearchAlertReport()
        refreshWeather(location)
        restartRegionalMeshObserver()
    }

    fun refreshWeather(
        location: GeoLocation = _activeLocation.value,
        forceRefresh: Boolean = false
    ) {
        weatherJob?.cancel()
        weatherJob = viewModelScope.launch {
            if (_weatherState.value !is WeatherUiState.Success) {
                val cachedEntry = offlineWeatherCache?.loadBundleFor(location)
                if (cachedEntry != null) {
                    rawWeatherBundle = cachedEntry.bundle
                    val resolvedCached = applyForecastView(
                        raw = cachedEntry.bundle,
                        weights = _stationWeights.value,
                        source = _forecastSource.value
                    )
                    _weatherState.value = WeatherUiState.Success(resolvedCached)
                    _isShowingOfflineCache.value = true
                    _offlineCacheTimestampMillis.value = cachedEntry.cachedAtMillis
                } else {
                    _weatherState.value = WeatherUiState.Loading
                }
            }
            _isRefreshing.value = true
            if (_personalStationConfig.value.enabled) {
                refreshPersonalStation()
            }
            val result = weatherClient.fetchCompleteWeather(
                location = location,
                forceRefresh = forceRefresh,
                enabledCommunityNetworks = _enabledCommunityNetworks.value,
                communityCredentials = secureCommunityStore?.loadAllCredentials().orEmpty()
            )
            _isRefreshing.value = false
            result.fold(
                onSuccess = { bundle ->
                    rawWeatherBundle = bundle
                    val resolvedBundle = applyForecastView(
                        raw = bundle,
                        weights = _stationWeights.value,
                        source = _forecastSource.value
                    )
                    val weightedConsensus = resolvedBundle.consensus
                    _weatherState.value = WeatherUiState.Success(resolvedBundle)
                    _isShowingOfflineCache.value = false
                    _offlineCacheTimestampMillis.value = bundle.fetchedAtMillis
                    offlineWeatherCache?.saveBundle(resolvedBundle)
                    _cachedForecastCount.value = offlineWeatherCache?.cachedLocationCount() ?: 0

                    // Update preview map immediately if this matches a saved location
                    findSavedMatch(bundle.location)?.let { saved ->
                        val today = resolvedBundle.daily.firstOrNull()
                        val topAlert = resolvedBundle.alerts.maxByOrNull { it.severity.rank }
                        val topBadge = topAlert?.let {
                            com.example.data.alerts.SevereAlertClassifier.classifyHazard(it).shortBadge
                        }
                        _savedLocationPreviews.value = _savedLocationPreviews.value + (
                            saved.id to SavedLocationPreview(
                                temperatureC = weightedConsensus.temperatureC,
                                tempMaxC = today?.tempMaxC,
                                tempMinC = today?.tempMinC,
                                weatherCode = weightedConsensus.weatherCode,
                                isDay = weightedConsensus.isDay,
                                conditionTitle = weightedConsensus.conditionTitle,
                                activeAlertCount = resolvedBundle.alerts.size,
                                topAlertSeverity = topAlert?.severity,
                                topAlertEvent = topAlert?.event,
                                topAlertBadge = topBadge,
                                topAlertHeadline = topAlert?.headline
                            )
                        )
                    }

                    // Auto-refresh Daily AI Summary ONLY when the user has enabled Daily AI Summary
                    val locKey = locationKeyFor(bundle.location)
                    if (_aiConfig.value.isDailySummaryActive &&
                        (_dailyAiSummary.value.forLocationKey != locKey || _dailyAiSummary.value.summaryText.isBlank())
                    ) {
                        refreshDailyAiSummary(resolvedBundle)
                    }

                    val prefs = preferencesState.value
                    localTuningStore.saveMonitoredLocation(
                        location = bundle.location,
                        useFahrenheit = prefs.useFahrenheit,
                        useMph = prefs.useMph,
                        minAlertLevel = prefs.alertLevel
                    )
                    syncWidgetSnapshot(resolvedBundle, prefs.useFahrenheit, prefs.useMph)

                    val dayStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(bundle.fetchedAtMillis))
                    val realTimePushes = SevereAlertClassifier.evaluateRealTimeHazards(
                        alerts = bundle.alerts,
                        locationName = bundle.location.name,
                        windSpeedKmh = resolvedBundle.consensus.windSpeedKmh,
                        windGustKmh = resolvedBundle.consensus.windGustKmh,
                        precipRateMmPerHour = resolvedBundle.consensus.precipitationMm,
                        config = _realTimeMonitorConfig.value,
                        minAlertLevel = prefs.alertLevel,
                        useMph = prefs.useMph,
                        dayStamp = dayStamp
                    )
                    val pushedHazards = severeAlertNotifier.notifyRealTimeHazardPushes(
                        locationTitle = bundle.location.displayTitle,
                        pushes = realTimePushes,
                        enabled = _localNotificationsEnabled.value
                    )
                    triggerTornadoAudioIfNeeded(pushedHazards)
                    _lastRealtimeScanMillis.value = bundle.fetchedAtMillis
                    localTuningStore.saveLastRealtimeScanMillis(bundle.fetchedAtMillis)

                    severeAlertNotifier.notifySmartRules(
                        bundle = resolvedBundle,
                        rules = _smartAlertRules.value,
                        useFahrenheit = prefs.useFahrenheit,
                        useMph = prefs.useMph,
                        enabled = _localNotificationsEnabled.value
                    )
                },
                onFailure = { err ->
                    AppDebugLogger.error(
                        DebugCategory.WEATHER,
                        "Weather telemetry refresh failed for ${location.displayTitle}",
                        err
                    )
                    val fallback = offlineWeatherCache?.loadBundleFor(location)
                    if (fallback != null) {
                        rawWeatherBundle = fallback.bundle
                        val resolvedFallback = applyForecastView(
                            raw = fallback.bundle,
                            weights = _stationWeights.value,
                            source = _forecastSource.value
                        )
                        _weatherState.value = WeatherUiState.Success(resolvedFallback)
                        _isShowingOfflineCache.value = true
                        _offlineCacheTimestampMillis.value = fallback.cachedAtMillis
                        _bannerMessage.value = "Offline — showing cached forecast (${OfflineWeatherCache.formatAgeLabel(fallback.cachedAtMillis)})"
                    } else if (_weatherState.value !is WeatherUiState.Success) {
                        _weatherState.value = WeatherUiState.Error(
                            err.localizedMessage ?: "Unable to fetch multi-station weather telemetry."
                        )
                    } else {
                        _isShowingOfflineCache.value = true
                    }
                }
            )
        }
    }

    private fun applyForecastView(
        raw: WeatherBundle,
        weights: StationWeightConfig,
        source: ForecastSource
    ): WeatherBundle {
        val pwsObs = (_pwsState.value as? PwsSyncState.Connected)?.observation
        val combinedStations = if (pwsObs != null && _personalStationConfig.value.enabled && _personalStationConfig.value.useInConsensus) {
            listOf(pwsObs.toStationReading()) + raw.stations
        } else {
            raw.stations
        }
        val baseConsensus = ConsensusCalculator.recompute(
            baseConsensus = raw.consensus,
            stations = combinedStations,
            weights = weights,
            autoDownweightOutliers = _autoDownweightOutliers.value
        )
        val prefix = source.stationPrefix
            ?: return raw.copy(
                consensus = baseConsensus,
                stations = combinedStations,
                activeSource = source
            )

        val matchedStation = combinedStations.firstOrNull {
            it.stationId.contains(prefix, ignoreCase = true)
        }
        val matchedProjection = raw.modelProjections.firstOrNull {
            it.modelId.contains(prefix, ignoreCase = true)
        }

        val overriddenConsensus = if (matchedStation != null) {
            baseConsensus.copy(
                temperatureC = matchedStation.temperatureC,
                feelsLikeC = matchedStation.feelsLikeC ?: baseConsensus.feelsLikeC,
                humidityPercent = matchedStation.humidityPercent ?: baseConsensus.humidityPercent,
                windSpeedKmh = matchedStation.windSpeedKmh ?: baseConsensus.windSpeedKmh,
                pressureHpa = matchedStation.pressureHpa ?: baseConsensus.pressureHpa,
                conditionTitle = matchedStation.conditionLabel.ifBlank { baseConsensus.conditionTitle }
            )
        } else {
            baseConsensus
        }

        val overriddenHourly = if (matchedProjection != null && matchedProjection.hourlyTempsC.isNotEmpty()) {
            raw.hourly.mapIndexed { idx, item ->
                val t = matchedProjection.hourlyTempsC.getOrNull(idx) ?: item.temperatureC
                val p = matchedProjection.hourlyPrecipProbs.getOrNull(idx) ?: item.precipProbability
                val mm = matchedProjection.hourlyPrecipMm.getOrNull(idx) ?: item.precipitationMm
                item.copy(
                    temperatureC = t,
                    precipProbability = p,
                    precipitationMm = mm
                )
            }
        } else {
            raw.hourly
        }

        return raw.copy(
            consensus = overriddenConsensus,
            stations = combinedStations,
            hourly = overriddenHourly,
            activeSource = source
        )
    }

    fun saveAndTestPersonalStation(
        config: PersonalStationConfig,
        rawApiKey: String,
        rawAppKey: String
    ) {
        val existingCreds = securePwsStore.loadCredentials()
        val effectiveApi = rawApiKey.trim().ifBlank { existingCreds?.apiKey.orEmpty() }
        val effectiveApp = rawAppKey.trim().ifBlank { existingCreds?.applicationKey.orEmpty() }

        if (rawApiKey.isNotBlank() || rawAppKey.isNotBlank()) {
            val saved = securePwsStore.saveCredentials(effectiveApi, effectiveApp)
            _hasPwsCredentials.value = securePwsStore.hasCredentials()
            if (!saved) {
                _pwsState.value = PwsSyncState.Error("Could not encrypt station credentials on this device.")
                return
            }
        }

        _personalStationConfig.value = config
        localTuningStore.savePersonalStationConfig(config)
        refreshPersonalStation(
            overrideCredentials = PwsCredentials(apiKey = effectiveApi, applicationKey = effectiveApp),
            announceResult = true
        )
    }

    fun refreshPersonalStation(
        overrideCredentials: PwsCredentials? = null,
        announceResult: Boolean = false
    ) {
        val cfg = _personalStationConfig.value
        if (!cfg.enabled) {
            _pwsState.value = PwsSyncState.Disconnected
            recomputeCurrentWeatherWithPws()
            return
        }
        pwsJob?.cancel()
        pwsJob = viewModelScope.launch {
            _pwsState.value = PwsSyncState.Syncing
            val creds = overrideCredentials ?: securePwsStore.loadCredentials()
            val result = pwsClient.fetchLiveObservation(cfg, creds)
            result.fold(
                onSuccess = { obs ->
                    _pwsState.value = PwsSyncState.Connected(obs)
                    recomputeCurrentWeatherWithPws()
                    if (announceResult) {
                        _bannerMessage.value = "Connected to ${obs.stationName} (${obs.extraSensorCount} extra sensors)"
                    }
                },
                onFailure = { err ->
                    _pwsState.value = PwsSyncState.Error(err.message ?: "Unable to connect to weather station.")
                    recomputeCurrentWeatherWithPws()
                }
            )
        }
    }

    fun removePersonalStation() {
        pwsJob?.cancel()
        securePwsStore.clearCredentials()
        localTuningStore.clearPersonalStationConfig()
        _hasPwsCredentials.value = false
        _personalStationConfig.value = PersonalStationConfig()
        _pwsState.value = PwsSyncState.Disconnected
        recomputeCurrentWeatherWithPws()
        _bannerMessage.value = "Personal weather station disconnected and keys wiped"
    }

    fun toggleCommunityNetwork(network: CommunityNetworkId, enabled: Boolean) {
        _enabledCommunityNetworks.value = communityNetworkHelper.toggleNetwork(
            currentEnabled = _enabledCommunityNetworks.value,
            network = network,
            enabled = enabled
        )
        refreshWeather(forceRefresh = true)
    }

    fun saveAndTestCommunityNetwork(
        network: CommunityNetworkId,
        rawCredentials: CommunityNetworkCredentials
    ) {
        val store = secureCommunityStore ?: return
        val existing = store.loadCredentials(network)
        val merged = CommunityNetworkCredentials(
            primaryKey = rawCredentials.primaryKey.trim().ifBlank { existing?.primaryKey.orEmpty() },
            secondaryKey = rawCredentials.secondaryKey.trim().ifBlank { existing?.secondaryKey.orEmpty() }
        )
        val validated = CommunityNetworkKeyValidator.validateForNetwork(
            network = network,
            primaryRaw = merged.primaryKey,
            secondaryRaw = merged.secondaryKey
        ).getOrElse { err ->
            _communityNetworkTestStates.value = _communityNetworkTestStates.value +
                (network to CommunityNetworkTestState.Error(err.message ?: "Invalid key."))
            return
        }

        _communityNetworkTestStates.value = _communityNetworkTestStates.value +
            (network to CommunityNetworkTestState.Testing)

        viewModelScope.launch {
            val testResult = CommunityStationNetworkEngine.testNetworkConnection(
                networkId = network,
                location = _activeLocation.value,
                credentials = validated
            )
            testResult.fold(
                onSuccess = { count ->
                    store.saveCredentials(network, validated)
                    _configuredCommunityNetworks.value = store.configuredNetworkIds()
                    val updatedEnabled = _enabledCommunityNetworks.value + network
                    _enabledCommunityNetworks.value = updatedEnabled
                    localTuningStore.saveEnabledCommunityNetworks(updatedEnabled)
                    _communityNetworkTestStates.value = _communityNetworkTestStates.value +
                        (network to CommunityNetworkTestState.Success(count))
                    _bannerMessage.value = "${network.shortLabel} connected ($count nearby station${if (count == 1) "" else "s"})"
                    refreshWeather(forceRefresh = true)
                },
                onFailure = { err ->
                    _communityNetworkTestStates.value = _communityNetworkTestStates.value +
                        (network to CommunityNetworkTestState.Error(err.message ?: "Connection failed."))
                }
            )
        }
    }

    fun removeCommunityNetworkCredentials(network: CommunityNetworkId) {
        val (updatedEnabled, updatedConfigured) = communityNetworkHelper.removeCredentials(
            currentEnabled = _enabledCommunityNetworks.value,
            network = network
        )
        _configuredCommunityNetworks.value = updatedConfigured
        _enabledCommunityNetworks.value = updatedEnabled
        _communityNetworkTestStates.value = _communityNetworkTestStates.value - network
        _bannerMessage.value = "${network.shortLabel} removed and encrypted key wiped"
        refreshWeather(forceRefresh = true)
    }

    private fun recomputeCurrentWeatherWithPws() {
        val raw = rawWeatherBundle ?: return
        val resolved = applyForecastView(raw, _stationWeights.value, _forecastSource.value)
        _weatherState.value = WeatherUiState.Success(resolved)
        val prefs = preferencesState.value
        syncWidgetSnapshot(resolved, prefs.useFahrenheit, prefs.useMph)
    }

    private fun syncWidgetSnapshot(
        bundle: WeatherBundle,
        useFahrenheit: Boolean,
        useMph: Boolean = preferencesState.value.useMph
    ) {
        val snapshot = WidgetSnapshotBuilder.fromBundle(bundle, useFahrenheit, useMph)
        localTuningStore.saveWidgetSnapshot(snapshot)
        _latestWidgetSnapshot.value = snapshot
        syncAlertHistory(bundle.alerts)
        onWidgetSnapshotUpdated()
    }

    private fun syncAlertHistory(currentAlerts: List<com.example.data.weather.SevereAlert>) {
        _alertHistory.value = alertLifecycleHelper.mergeAndPersistHistory(
            existing = _alertHistory.value,
            currentAlerts = currentAlerts,
            acknowledgedAlerts = _acknowledgedAlerts.value
        )
    }

    fun clearAlertHistory() {
        _alertHistory.value = emptyList()
        localTuningStore.clearAlertHistory()
        _bannerMessage.value = "Alert history cleared"
    }

    fun selectForecastSource(source: ForecastSource) {
        _forecastSource.value = source
        localTuningStore.saveForecastSource(source)
        syncPortableProfileToCloudIfSignedIn()
        AppDebugLogger.info(DebugCategory.WEATHER, "Switched forecast source to ${source.label}")
        val raw = rawWeatherBundle ?: return
        val resolved = applyForecastView(raw, _stationWeights.value, source)
        _weatherState.value = WeatherUiState.Success(resolved)
        val prefs = preferencesState.value
        syncWidgetSnapshot(resolved, prefs.useFahrenheit, prefs.useMph)
    }

    fun setSummaryTone(tone: SummaryTone) {
        if (_summaryTone.value == tone) return
        _summaryTone.value = tone
        localTuningStore.saveSummaryTone(tone)
        syncPortableProfileToCloudIfSignedIn()
        AppDebugLogger.info(DebugCategory.AI, "Switched forecast summary tone to ${tone.label}")
        val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle
        if (bundle != null && _aiConfig.value.isDailySummaryActive) {
            refreshDailyAiSummary(bundle)
        }
    }

    fun updateAiConfig(config: AiFeatureConfig) {
        val prev = _aiConfig.value
        _aiConfig.value = config
        localTuningStore.saveAiFeatureConfig(config)
        AppDebugLogger.info(DebugCategory.AI, "Updated AI provider config: ${config.statusBadgeLabel()}")

        if (!config.isCopilotTabVisible && _selectedTab.value == SkyPulseTab.COPILOT) {
            _selectedTab.value = SkyPulseTab.FORECAST
        }
        if (!config.isDailySummaryActive) {
            dailySummaryJob?.cancel()
            _dailyAiSummary.value = DailyAiSummaryUi()
        } else if (!prev.isDailySummaryActive || prev.providerMode != config.providerMode) {
            (_weatherState.value as? WeatherUiState.Success)?.bundle?.let { bundle ->
                refreshDailyAiSummary(bundle)
            }
        }
        if (!config.isLiveStormSearchActive) {
            _liveSearchAlertReport.value = LiveSearchAlertReport()
        }
    }

    fun saveCustomApiKey(rawKey: String) {
        val ok = secureAiKeyStore.saveApiKey(rawKey)
        _hasCustomApiKey.value = secureAiKeyStore.hasApiKey()
        _bannerMessage.value = if (ok) {
            "API key encrypted and saved on this device"
        } else {
            "Could not encrypt API key on this device"
        }
    }

    fun clearCustomApiKey() {
        secureAiKeyStore.clearApiKey()
        _hasCustomApiKey.value = false
        _bannerMessage.value = "Removed saved custom AI key from device"
    }

    fun updateForecastLayoutConfig(config: ForecastLayoutConfig) {
        val normalized = config.normalized()
        _forecastLayoutConfig.value = normalized
        localTuningStore.saveForecastLayoutConfig(normalized)
        syncPortableProfileToCloudIfSignedIn()
    }

    fun updateSmartCardVisibilityConfig(config: com.example.data.weather.SmartCardVisibilityConfig) {
        val normalized = config.normalized()
        _smartCardVisibilityConfig.value = normalized
        localTuningStore.saveSmartCardVisibilityConfig(normalized)
        syncPortableProfileToCloudIfSignedIn()
    }

    fun acknowledgeAlert(alert: com.example.data.weather.SevereAlert) {
        _acknowledgedAlerts.value = alertLifecycleHelper.acknowledgeOne(_acknowledgedAlerts.value, alert)
        rawWeatherBundle?.let { syncAlertHistory(it.alerts) }
        _bannerMessage.value = "Acknowledged ${alert.event} — will reappear if updated"
    }

    fun acknowledgeAlerts(alerts: List<com.example.data.weather.SevereAlert>) {
        if (alerts.isEmpty()) return
        _acknowledgedAlerts.value = alertLifecycleHelper.acknowledgeAll(_acknowledgedAlerts.value, alerts)
        rawWeatherBundle?.let { syncAlertHistory(it.alerts) }
        _bannerMessage.value = "Acknowledged ${alerts.size} warning(s) — will reappear if updated"
    }

    fun unacknowledgeAlert(alert: com.example.data.weather.SevereAlert) {
        _acknowledgedAlerts.value = alertLifecycleHelper.unacknowledgeOne(_acknowledgedAlerts.value, alert)
        rawWeatherBundle?.let { syncAlertHistory(it.alerts) }
    }

    fun setShowHelpIcons(enabled: Boolean) {
        _showHelpIcons.value = enabled
        localTuningStore.setShowHelpIconsEnabled(enabled)
        syncPortableProfileToCloudIfSignedIn()
    }

    fun setOledTrueBlack(enabled: Boolean) {
        _oledTrueBlack.value = enabled
        localTuningStore.setOledTrueBlackEnabled(enabled)
        syncPortableProfileToCloudIfSignedIn()
    }

    fun setAutoDownweightOutliers(enabled: Boolean) {
        _autoDownweightOutliers.value = enabled
        localTuningStore.setAutoDownweightOutliersEnabled(enabled)
        recomputeCurrentWeatherWithPws()
        syncPortableProfileToCloudIfSignedIn()
    }

    fun toggleStormPrepItem(itemId: String) {
        val next = _stormPrepCheckedIds.value.toMutableSet()
        if (!next.add(itemId)) next.remove(itemId)
        _stormPrepCheckedIds.value = next
        localTuningStore.saveStormPrepCheckedIds(next)
    }

    fun resetStormPrepChecklist() {
        _stormPrepCheckedIds.value = emptySet()
        localTuningStore.saveStormPrepCheckedIds(emptySet())
    }

    fun buildPortableSettingsProfile(): com.example.data.security.PortableSettingsProfile {
        val layout = _forecastLayoutConfig.value.normalized()
        return com.example.data.security.PortableSettingsProfile(
            forecastSource = _forecastSource.value,
            summaryTone = _summaryTone.value,
            stationWeights = _stationWeights.value,
            autoDownweightOutliers = _autoDownweightOutliers.value,
            alertScheduleConfig = _alertScheduleConfig.value,
            showHelpIcons = _showHelpIcons.value,
            oledTrueBlack = _oledTrueBlack.value,
            layoutOrder = layout.order,
            hiddenCards = layout.hidden,
            smartCardsMasterEnabled = _smartCardVisibilityConfig.value.masterEnabled
        )
    }

    fun applyImportedSettingsProfile(
        profile: com.example.data.security.PortableSettingsProfile,
        strippedKeys: List<String> = emptyList()
    ) {
        applyRemoteCloudSettingsProfile(profile)
        syncPortableProfileToCloudIfSignedIn()
        _bannerMessage.value = if (strippedKeys.isNotEmpty()) {
            "Profile imported (${strippedKeys.size} sensitive field(s) ignored)"
        } else {
            "Non-PII settings profile restored"
        }
    }

    private fun applyRemoteCloudSettingsProfile(profile: com.example.data.security.PortableSettingsProfile) {
        isApplyingRemoteCloudProfile = true
        try {
            selectForecastSource(profile.forecastSource)
            setSummaryTone(profile.summaryTone)
            updateStationWeights(profile.stationWeights)
            setAutoDownweightOutliers(profile.autoDownweightOutliers)
            updateAlertScheduleConfig(profile.alertScheduleConfig)
            setShowHelpIcons(profile.showHelpIcons)
            setOledTrueBlack(profile.oledTrueBlack)
            updateForecastLayoutConfig(
                com.example.data.security.SettingsProfileEngine.applyToLayout(_forecastLayoutConfig.value, profile)
            )
            updateSmartCardVisibilityConfig(
                com.example.data.security.SettingsProfileEngine.applyToSmartCards(_smartCardVisibilityConfig.value, profile)
            )
        } finally {
            isApplyingRemoteCloudProfile = false
        }
    }

    private fun syncPortableProfileToCloudIfSignedIn() {
        if (currentUserId == com.example.data.firebase.LOCAL_PRIVATE_USER_ID || isApplyingRemoteCloudProfile) return
        val json = com.example.data.security.SettingsProfileEngine.exportJson(buildPortableSettingsProfile())
        if (json == lastSyncedCloudProfileJson) return
        lastSyncedCloudProfileJson = json
        viewModelScope.launch {
            dataRepository.savePortableSettingsProfile(currentUserId, json)
        }
    }

    fun updateAlertScheduleConfig(config: AlertScheduleConfig) {
        val clean = config.sanitized
        _alertScheduleConfig.value = clean
        localTuningStore.saveAlertScheduleConfig(clean)
        syncPortableProfileToCloudIfSignedIn()
    }

    fun sendTestMorningBriefing() {
        val prefs = preferencesState.value
        val posted = alertLifecycleHelper.sendTestMorningBriefing(
            rawBundle = rawWeatherBundle,
            useFahrenheit = prefs.useFahrenheit,
            useMph = prefs.useMph
        )
        _bannerMessage.value = if (posted) {
            "Test morning briefing sent"
        } else {
            "Enable notification permission to receive the morning briefing"
        }
    }

    fun updateSmartAlertRules(rules: SmartAlertRules) {
        _smartAlertRules.value = rules
        localTuningStore.saveSmartAlertRules(rules)
        val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle ?: return
        val prefs = preferencesState.value
        severeAlertNotifier.notifySmartRules(
            bundle = bundle,
            rules = rules,
            useFahrenheit = prefs.useFahrenheit,
            useMph = prefs.useMph,
            enabled = _localNotificationsEnabled.value
        )
    }

    fun updateStationWeights(config: StationWeightConfig) {
        _stationWeights.value = config
        localTuningStore.saveWeights(config)
        syncPortableProfileToCloudIfSignedIn()
        val raw = rawWeatherBundle ?: return
        val resolved = applyForecastView(raw, config, _forecastSource.value)
        _weatherState.value = WeatherUiState.Success(resolved)
        syncWidgetSnapshot(resolved, preferencesState.value.useFahrenheit)
    }

    fun setLocalNotificationsEnabled(enabled: Boolean) {
        _localNotificationsEnabled.value = enabled
        localTuningStore.setLocalNotificationsEnabled(enabled)
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "Local severe alert notifications ${if (enabled) "enabled" else "paused"}"
        )
        syncRealTimeMonitorLifecycle()
        if (enabled) {
            val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle
            if (bundle != null && bundle.alerts.isNotEmpty()) {
                val prefs = preferencesState.value
                val pushes = SevereAlertClassifier.evaluateRealTimeHazards(
                    alerts = bundle.alerts,
                    locationName = bundle.location.name,
                    windSpeedKmh = bundle.consensus.windSpeedKmh,
                    windGustKmh = bundle.consensus.windGustKmh,
                    precipRateMmPerHour = bundle.consensus.precipitationMm,
                    config = _realTimeMonitorConfig.value,
                    minAlertLevel = prefs.alertLevel,
                    useMph = prefs.useMph
                )
                val delivered = severeAlertNotifier.notifyRealTimeHazardPushes(
                    locationTitle = bundle.location.displayTitle,
                    pushes = pushes,
                    enabled = true
                )
                if (delivered.isNotEmpty()) {
                    _bannerMessage.value = "Pushed ${delivered.size} active severe weather warning(s)"
                } else {
                    _bannerMessage.value = "Real-time severe alerts armed for ${bundle.location.displayTitle}"
                }
            } else {
                _bannerMessage.value = "Real-time severe alert monitoring enabled"
            }
        }
    }

    fun updateRealTimeMonitorConfig(config: RealTimeSevereMonitorConfig) {
        val safe = config.normalized()
        _realTimeMonitorConfig.value = safe
        localTuningStore.saveRealTimeMonitorConfig(safe)
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "Updated real-time severe alert monitor: ${safe.activeHazardSummary()}",
            "bg=${safe.backgroundPollingEnabled} (${safe.backgroundPollMinutes}m) wind=${safe.highWindGustThresholdMph}mph"
        )
        syncRealTimeMonitorLifecycle()
    }

    fun selectBackgroundPowerMode(mode: BackgroundPowerMode) {
        val updatedUsage = _backgroundUsageConfig.value.withPowerMode(mode)
        _backgroundUsageConfig.value = updatedUsage
        localTuningStore.saveBackgroundUsageConfig(updatedUsage)

        val updatedMonitor = _realTimeMonitorConfig.value.copy(
            backgroundPollMinutes = mode.defaultAlertIntervalMinutes
        ).normalized()
        _realTimeMonitorConfig.value = updatedMonitor
        localTuningStore.saveRealTimeMonitorConfig(updatedMonitor)

        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "Switched background power profile to ${mode.label}",
            "alerts=${updatedMonitor.backgroundPollMinutes}m widgets=${updatedUsage.widgetSyncIntervalMinutes}m wifiOnly=${updatedUsage.wifiOnlyWidgetSync}"
        )
        syncRealTimeMonitorLifecycle()
        _bannerMessage.value = "Background profile set to ${mode.label} (${updatedMonitor.backgroundPollMinutes}m alerts • ${updatedUsage.widgetSyncIntervalMinutes}m widgets)"
    }

    fun updateBackgroundUsageConfig(config: BackgroundUsageConfig) {
        val safe = config.normalized()
        _backgroundUsageConfig.value = safe
        localTuningStore.saveBackgroundUsageConfig(safe)
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "Updated background usage policy (${safe.powerMode.label})",
            "widgetSync=${safe.widgetBackgroundSyncEnabled} (${safe.widgetSyncIntervalMinutes}m) wifiOnly=${safe.wifiOnlyWidgetSync} boot=${safe.autoRescheduleOnBoot}"
        )
        syncRealTimeMonitorLifecycle()
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) {
            // Pull latest background job timestamps, audit history, and widget snapshot written while backgrounded
            _lastRealtimeScanMillis.value = localTuningStore.loadLastRealtimeScanMillis()
            _lastWidgetBackgroundSyncMillis.value = localTuningStore.loadLastWidgetBackgroundSyncMillis()
            _backgroundRunHistory.value = localTuningStore.loadBackgroundRunHistory()
            _latestWidgetSnapshot.value = localTuningStore.loadWidgetSnapshot()
        }
        syncRealTimeMonitorLifecycle()
    }

    fun runBackgroundSyncNow() {
        val loc = _activeLocation.value
        val prefs = preferencesState.value
        val monitorCfg = _realTimeMonitorConfig.value
        val startedMs = System.currentTimeMillis()
        viewModelScope.launch {
            _isRunningBackgroundSyncNow.value = true
            val result = weatherClient.fetchCompleteWeather(
                location = loc,
                enabledCommunityNetworks = _enabledCommunityNetworks.value,
                communityCredentials = secureCommunityStore?.loadAllCredentials().orEmpty()
            )
            _isRunningBackgroundSyncNow.value = false
            result.fold(
                onSuccess = { bundle ->
                    val now = System.currentTimeMillis()
                    val durationMs = (now - startedMs).coerceAtLeast(1L)
                    rawWeatherBundle = bundle
                    recomputeCurrentWeatherWithPws()

                    val snapshot = WidgetSnapshotBuilder.fromBundle(
                        bundle = bundle,
                        useFahrenheit = prefs.useFahrenheit,
                        useMph = prefs.useMph
                    )
                    localTuningStore.saveWidgetSnapshot(snapshot)
                    localTuningStore.saveLastWidgetBackgroundSyncMillis(now)
                    localTuningStore.saveLastRealtimeScanMillis(now)
                    _latestWidgetSnapshot.value = snapshot
                    _lastWidgetBackgroundSyncMillis.value = now
                    _lastRealtimeScanMillis.value = now
                    onWidgetSnapshotUpdated()

                    val dayStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
                    val pushes = SevereAlertClassifier.evaluateRealTimeHazards(
                        alerts = bundle.alerts,
                        locationName = loc.name,
                        windSpeedKmh = bundle.consensus.windSpeedKmh,
                        windGustKmh = bundle.consensus.windGustKmh,
                        precipRateMmPerHour = bundle.consensus.precipitationMm,
                        config = monitorCfg,
                        minAlertLevel = prefs.alertLevel,
                        useMph = prefs.useMph,
                        dayStamp = dayStamp
                    )
                    val delivered = severeAlertNotifier.notifyRealTimeHazardPushes(
                        locationTitle = loc.displayTitle,
                        pushes = pushes,
                        enabled = _localNotificationsEnabled.value
                    )
                    triggerTornadoAudioIfNeeded(delivered)

                    val hasSevere = pushes.isNotEmpty() || bundle.alerts.isNotEmpty()
                    localTuningStore.saveActiveSevereAlertFlag(hasSevere)
                    localTuningStore.recordBackgroundRun(
                        BackgroundRunRecord(
                            timestampMillis = now,
                            jobType = BackgroundSyncJobType.COMBINED_SYNC,
                            outcome = BackgroundSyncOutcome.SUCCESS,
                            durationMs = durationMs,
                            summary = "Synced ${loc.name}: ${snapshot.tempDisplay} • ${bundle.alerts.size} alert(s) • 5 widgets refreshed",
                            alertsFound = maxOf(bundle.alerts.size, pushes.size)
                        )
                    )
                    _backgroundRunHistory.value = localTuningStore.loadBackgroundRunHistory()
                    syncRealTimeMonitorLifecycle()
                    _bannerMessage.value = "Background sync verified (${durationMs}ms) — alerts & all 5 widgets updated"
                },
                onFailure = {
                    val now = System.currentTimeMillis()
                    localTuningStore.recordBackgroundRun(
                        BackgroundRunRecord(
                            timestampMillis = now,
                            jobType = BackgroundSyncJobType.COMBINED_SYNC,
                            outcome = BackgroundSyncOutcome.FAILED,
                            durationMs = (now - startedMs).coerceAtLeast(1L),
                            summary = "Manual background sync could not reach weather stations"
                        )
                    )
                    _backgroundRunHistory.value = localTuningStore.loadBackgroundRunHistory()
                    _bannerMessage.value = "Background sync offline — OS JobScheduler will retry automatically"
                }
            )
        }
    }

    private fun syncRealTimeMonitorLifecycle() {
        val cfg = _realTimeMonitorConfig.value
        val notifOn = _localNotificationsEnabled.value
        onRealTimeMonitorScheduleChanged(cfg, notifOn)

        realtimeMonitorLoopJob?.cancel()
        // Never keep a coroutine polling loop alive when the app is backgrounded —
        // Android JobScheduler handles Doze-friendly background execution cleanly.
        if (!isAppInForeground || !cfg.enabled || !notifOn) return

        realtimeMonitorLoopJob = viewModelScope.launch {
            val pollDelayMs = cfg.foregroundPollMinutes.coerceAtLeast(1) * 60_000L
            while (true) {
                delay(pollDelayMs)
                scanRealTimeSevereAlertsNow(announceIfClear = false)
            }
        }
    }

    fun scanRealTimeSevereAlertsNow(announceIfClear: Boolean = true) {
        val loc = _activeLocation.value
        val cfg = _realTimeMonitorConfig.value
        viewModelScope.launch {
            _isScanningRealtimeHazards.value = true
            val result = weatherClient.fetchRealTimeAlertsAndWindSnapshot(loc)
            _isScanningRealtimeHazards.value = false
            result.fold(
                onSuccess = { telemetry ->
                    _lastRealtimeScanMillis.value = telemetry.scannedAtMillis
                    localTuningStore.saveLastRealtimeScanMillis(telemetry.scannedAtMillis)
                    val prefs = preferencesState.value
                    val dayStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(telemetry.scannedAtMillis))
                    val pushes = SevereAlertClassifier.evaluateRealTimeHazards(
                        alerts = telemetry.alerts,
                        locationName = loc.name,
                        windSpeedKmh = telemetry.windSpeedKmh,
                        windGustKmh = telemetry.windGustKmh,
                        precipRateMmPerHour = telemetry.precipRateMmPerHour,
                        config = cfg,
                        minAlertLevel = prefs.alertLevel,
                        useMph = prefs.useMph,
                        dayStamp = dayStamp
                    )

                    val delivered = severeAlertNotifier.notifyRealTimeHazardPushes(
                        locationTitle = loc.displayTitle,
                        pushes = pushes,
                        enabled = _localNotificationsEnabled.value
                    )
                    triggerTornadoAudioIfNeeded(delivered)

                    // Update active alerts in current UI bundle & widgets if changed
                    val currentRaw = rawWeatherBundle
                    if (currentRaw != null && telemetry.alerts.isNotEmpty()) {
                        val mergedAlerts = (telemetry.alerts + currentRaw.alerts)
                            .distinctBy { it.id }
                            .sortedByDescending { it.severity.rank }
                        rawWeatherBundle = currentRaw.copy(alerts = mergedAlerts)
                        recomputeCurrentWeatherWithPws()
                    }

                    if (delivered.isNotEmpty()) {
                        _bannerMessage.value = "Pushed ${delivered.size} severe warning(s): ${delivered.first().title}"
                    } else if (announceIfClear) {
                        _bannerMessage.value = if (telemetry.alerts.isEmpty() && pushes.isEmpty()) {
                            "Live scan complete — no active tornado, flood, or high wind warnings for ${loc.name}"
                        } else {
                            "Live scan complete — ${maxOf(telemetry.alerts.size, pushes.size)} active alert(s) up to date"
                        }
                    }
                },
                onFailure = {
                    if (announceIfClear) {
                        _bannerMessage.value = "Could not reach NWS alert feed — will retry automatically"
                    }
                }
            )
        }
    }

    fun sendTestSevereHazardNotification(category: SevereHazardCategory) {
        val loc = _activeLocation.value
        val prefs = preferencesState.value
        val testPush = SevereAlertClassifier.buildSampleTestPush(
            category = category,
            locationName = loc.name,
            useMph = prefs.useMph
        )
        val delivered = severeAlertNotifier.notifyRealTimeHazardPushes(
            locationTitle = loc.displayTitle,
            pushes = listOf(testPush),
            enabled = _localNotificationsEnabled.value
        )
        if (category == SevereHazardCategory.TORNADO && _realTimeMonitorConfig.value.playAudioSirenOnTornado) {
            stormAudioPlayer.playAlertFeedback(
                tone = StormAudioToneProfile.TORNADO_SIREN_PULSE,
                vibration = StormVibrationPattern.TORNADO_PULSE,
                volumePercent = _radarAlertAudioConfig.value.volumePercent
            )
        } else {
            val vib = when (category) {
                SevereHazardCategory.FLASH_FLOOD -> StormVibrationPattern.SOS_MORSE
                SevereHazardCategory.HIGH_WIND -> StormVibrationPattern.RADAR_HEARTBEAT
                else -> StormVibrationPattern.GENTLE_DOUBLE
            }
            stormAudioPlayer.triggerVibration(vib)
        }
        _bannerMessage.value = if (delivered.isNotEmpty()) {
            "Pushed ${category.shortBadge} test notification for ${loc.name}"
        } else {
            "Enable notifications above to receive ${category.shortBadge} system pushes"
        }
    }

    private fun triggerTornadoAudioIfNeeded(delivered: List<RealTimeHazardPush>) {
        if (!_realTimeMonitorConfig.value.playAudioSirenOnTornado) return
        val hasTornado = delivered.any { it.category == SevereHazardCategory.TORNADO }
        if (hasTornado) {
            stormAudioPlayer.playAlertFeedback(
                tone = StormAudioToneProfile.TORNADO_SIREN_PULSE,
                vibration = StormVibrationPattern.TORNADO_PULSE,
                volumePercent = _radarAlertAudioConfig.value.volumePercent
            )
        }
    }

    fun useDeviceGpsLocation() {
        viewModelScope.launch {
            _isLocatingGps.value = true
            val gpsLoc = locationProvider.getCurrentLocation()
            _isLocatingGps.value = false
            if (gpsLoc != null) {
                selectLocation(gpsLoc)
                _bannerMessage.value = "Synced to ${gpsLoc.displayTitle}"
            } else {
                _bannerMessage.value = "Could not lock GPS signal. Search any city to monitor its stations."
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            _isSearchingLocations.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _isSearchingLocations.value = true
            val result = weatherClient.searchLocations(query)
            _isSearchingLocations.value = false
            result.onSuccess { _searchResults.value = it }
        }
    }

    private fun isSameLocation(doc: SavedLocationDoc, loc: GeoLocation): Boolean {
        val closeCoords = abs(doc.latitude - loc.latitude) < 0.04 &&
            abs(doc.longitude - loc.longitude) < 0.04
        val sameName = doc.name.equals(loc.name, ignoreCase = true) &&
            doc.region.equals(loc.region, ignoreCase = true)
        return closeCoords || sameName
    }

    private fun findSavedMatch(location: GeoLocation): SavedLocationDoc? {
        val saved = (savedLocationsState.value as? FirestoreListState.Success)?.data.orEmpty()
        return saved.firstOrNull { isSameLocation(it, location) }
    }

    fun toggleSaveLocation(location: GeoLocation = _activeLocation.value) {
        val existing = findSavedMatch(location)
        if (existing != null) {
            deleteSavedLocation(existing.id, existing.name)
        } else {
            saveCurrentLocation(location = location, pinned = false)
        }
    }

    fun saveCurrentLocation(location: GeoLocation = _activeLocation.value, pinned: Boolean = false) {
        viewModelScope.launch {
            val existing = findSavedMatch(location)
            if (existing != null) {
                if (pinned && !existing.pinned) {
                    dataRepository.setLocationPinned(currentUserId, existing.id, true)
                    _bannerMessage.value = "Pinned ${location.displayTitle} as primary location"
                } else {
                    _bannerMessage.value = "${location.displayTitle} is already saved"
                }
                return@launch
            }
            val res = dataRepository.saveLocation(currentUserId, location, pinned)
            res.fold(
                onSuccess = {
                    AppDebugLogger.info(DebugCategory.FIRESTORE, "Saved location: ${location.displayTitle}")
                    _bannerMessage.value = "Saved ${location.displayTitle}"
                },
                onFailure = {
                    _bannerMessage.value = it.localizedMessage ?: "Failed to save location"
                }
            )
        }
    }

    fun toggleLocationPinned(doc: SavedLocationDoc) {
        viewModelScope.launch {
            val newPinned = !doc.pinned
            val res = dataRepository.setLocationPinned(currentUserId, doc.id, newPinned)
            res.onSuccess {
                AppDebugLogger.info(
                    DebugCategory.FIRESTORE,
                    "${if (newPinned) "Pinned" else "Unpinned"} saved location: ${doc.name}"
                )
                _bannerMessage.value = if (newPinned) "Pinned ${doc.name} to top" else "Unpinned ${doc.name}"
            }
        }
    }

    fun deleteSavedLocation(locationId: String, label: String? = null) {
        viewModelScope.launch {
            val res = dataRepository.deleteLocation(currentUserId, locationId)
            res.onSuccess {
                if (_homeLocationId.value == locationId) {
                    _homeLocationId.value = null
                    localTuningStore.saveHomeLocationId(null)
                }
                val nextOrder = _savedLocationOrder.value.filterNot { it == locationId }
                _savedLocationOrder.value = nextOrder
                localTuningStore.saveLocationOrder(nextOrder)
                AppDebugLogger.info(DebugCategory.FIRESTORE, "Removed saved location${label?.let { ": $it" }.orEmpty()}")
                _bannerMessage.value = if (label != null) "Removed $label from saved locations" else "Removed saved location"
            }
        }
    }

    fun setHomeLocation(doc: SavedLocationDoc) {
        val nextHome = if (_homeLocationId.value == doc.id) null else doc.id
        _homeLocationId.value = nextHome
        localTuningStore.saveHomeLocationId(nextHome)
        if (nextHome != null && !doc.pinned) {
            viewModelScope.launch {
                dataRepository.setLocationPinned(currentUserId, doc.id, true)
            }
        }
        _bannerMessage.value = if (nextHome != null) "${doc.name} set as default home city" else "Cleared default home city"
    }

    fun moveSavedLocation(locationId: String, moveUp: Boolean) {
        val currentIds = orderedSavedLocations.value.map { it.id }.toMutableList()
        val idx = currentIds.indexOf(locationId)
        if (idx == -1) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in currentIds.indices) return
        val moved = currentIds.removeAt(idx)
        currentIds.add(targetIdx, moved)
        _savedLocationOrder.value = currentIds
        localTuningStore.saveLocationOrder(currentIds)
    }

    fun swipeSavedLocation(delta: Int) {
        val saved = orderedSavedLocations.value
        if (saved.isEmpty()) return
        val currentIdx = saved.indexOfFirst { isSameLocation(it, _activeLocation.value) }
        val nextIdx = if (currentIdx == -1) {
            if (delta > 0) 0 else saved.lastIndex
        } else {
            (currentIdx + delta).coerceIn(0, saved.lastIndex)
        }
        if (nextIdx == currentIdx) return
        selectLocation(saved[nextIdx].toGeoLocation())
    }

    fun refreshSavedLocationPreviews(locations: List<SavedLocationDoc> = orderedSavedLocations.value) {
        if (locations.isEmpty()) return
        previewsJob?.cancel()
        previewsJob = viewModelScope.launch {
            // Fetch previews politely one-by-one to stay well within free weather API rate limits
            for (doc in locations.take(8)) {
                val preview = weatherClient.fetchLocationPreview(doc.toGeoLocation())
                if (preview != null) {
                    _savedLocationPreviews.value = _savedLocationPreviews.value + (doc.id to preview)
                }
            }
        }
    }

    fun refreshDailyAiSummary(overrideBundle: WeatherBundle? = null) {
        val config = _aiConfig.value
        if (!config.isDailySummaryActive) return
        val bundle = overrideBundle ?: (_weatherState.value as? WeatherUiState.Success)?.bundle ?: return
        val locKey = locationKeyFor(bundle.location)
        dailySummaryJob?.cancel()
        dailySummaryJob = viewModelScope.launch {
            _dailyAiSummary.value = DailyAiSummaryUi(
                isLoading = true,
                summaryText = if (_dailyAiSummary.value.forLocationKey == locKey) _dailyAiSummary.value.summaryText else "",
                forLocationKey = locKey
            )
            val prefs = preferencesState.value
            val result = aiService.generateDailyWeatherSummary(
                bundle = bundle,
                useFahrenheit = prefs.useFahrenheit,
                useMph = prefs.useMph,
                tone = _summaryTone.value,
                aiConfig = config,
                customApiKey = if (config.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) secureAiKeyStore.loadApiKey() else null
            )
            result.fold(
                onSuccess = { text ->
                    _dailyAiSummary.value = DailyAiSummaryUi(
                        isLoading = false,
                        summaryText = text,
                        errorMessage = null,
                        forLocationKey = locKey
                    )
                },
                onFailure = { err ->
                    _dailyAiSummary.value = DailyAiSummaryUi(
                        isLoading = false,
                        summaryText = "",
                        errorMessage = err.localizedMessage ?: "Tap refresh to generate AI summary.",
                        forLocationKey = locKey
                    )
                }
            )
        }
    }

    fun locationKeyFor(location: GeoLocation): String {
        return "${location.name.trim().lowercase()}_${(location.latitude * 10).toInt()}_${(location.longitude * 10).toInt()}"
    }

    fun setEncryptedMeshEnabled(enabled: Boolean) {
        _encryptedMeshEnabled.value = enabled
        localTuningStore.setEncryptedMeshEnabled(enabled)
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "Opt-in E2EE Weather Mesh ${if (enabled) "enabled" else "disabled"}"
        )
        restartRegionalMeshObserver()
        val cfg = _meshSharingConfig.value
        val activeMediums = cfg.activeMediumBadges(isSignedIn = encryptedMeshRepository != null)
        _bannerMessage.value = when {
            enabled && (cfg.hasAnyAccountFreeMedium() || encryptedMeshRepository != null) ->
                "Encrypted sharing active (${activeMediums.joinToString(" + ")} • ${cfg.zonePrecision.shortLabel})"
            enabled ->
                "Encrypted sharing armed — enable an account-free medium or use Share Packets"
            else ->
                "Switched back to private on-device weather reports only"
        }
    }

    fun updateMeshSharingConfig(config: MeshSharingConfig) {
        val safe = config.normalized()
        _meshSharingConfig.value = safe
        localTuningStore.saveMeshSharingConfig(safe)
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "Updated E2EE mesh config: ${safe.zonePrecision.shortLabel} • ${safe.sharedFieldsSummary()}",
            "relay=${safe.openRelayEnabled} lan=${safe.reticulumLanEnabled} rnsTcp=${safe.reticulumTcpEnabled} lora=${safe.meshtasticTcpEnabled} cloud=${safe.googleCloudRelayEnabled}"
        )
        restartRegionalMeshObserver()
    }

    fun saveCirclePassphrase(rawPassphrase: String) {
        val ok = secureMeshPassphraseStore.saveCirclePassphrase(rawPassphrase)
        _hasCirclePassphrase.value = secureMeshPassphraseStore.hasCirclePassphrase()
        _meshPassphraseVersion.value += 1
        restartRegionalMeshObserver()
        _bannerMessage.value = if (ok) {
            if (_hasCirclePassphrase.value) {
                "Private Circle Passphrase locked in Android Keystore"
            } else {
                "Switched to Public Regional E2EE Mesh"
            }
        } else {
            "Could not encrypt Circle Passphrase in Android Keystore"
        }
    }

    fun clearCirclePassphrase() {
        secureMeshPassphraseStore.clearCirclePassphrase()
        _hasCirclePassphrase.value = false
        _meshPassphraseVersion.value += 1
        restartRegionalMeshObserver()
        _bannerMessage.value = "Removed Private Circle Passphrase — using Public Regional Mesh"
    }

    /**
     * Generates a compact, account-free AES-256-GCM `SKYPULSE2.` packet ready for
     * LoRa/Meshtastic, Reticulum/Sideband, HTTPS relays, Signal, or SMS.
     */
    fun generatePortableEncryptedPacket(
        conditionLabel: String,
        tempFeelDelta: String,
        windEstimate: String? = null,
        visibilityEstimate: String? = null
    ): String {
        val loc = _activeLocation.value
        val config = _meshSharingConfig.value.normalized()
        val passphrase = secureMeshPassphraseStore.loadCirclePassphrase()
        return EncryptedWeatherMeshCrypto.exportPortablePacket(
            latitude = loc.latitude,
            longitude = loc.longitude,
            conditionLabel = conditionLabel,
            tempFeelDelta = tempFeelDelta,
            circlePassphrase = passphrase,
            config = config,
            windEstimate = windEstimate,
            visibilityEstimate = visibilityEstimate
        )
    }

    /**
     * Verifies and decrypts either compact `SKYPULSE2.` or legacy `SKYPULSE1.` packets.
     */
    fun importPortableEncryptedPacket(rawInput: String): Boolean {
        val loc = _activeLocation.value
        val config = _meshSharingConfig.value.normalized()
        val passphrase = secureMeshPassphraseStore.loadCirclePassphrase()
        val decrypted = EncryptedWeatherMeshCrypto.importPortablePacket(
            rawInput = rawInput,
            expectedLatitude = loc.latitude,
            expectedLongitude = loc.longitude,
            circlePassphrase = passphrase,
            expectedConfig = config,
            sourceTransport = "Share Packet"
        )
        if (decrypted == null) {
            _bannerMessage.value = "Decryption failed — wrong zone, expired, tampered, or mismatched Circle Passphrase"
            return false
        }
        mergeIncomingPeerReports(listOf(decrypted))
        val extras = buildList {
            if (decrypted.tempFeelDelta != "Hidden") add(decrypted.tempFeelDelta)
            decrypted.windEstimate?.let { add("Wind: $it") }
            decrypted.visibilityEstimate?.let { add("Vis: $it") }
        }.joinToString(" • ")
        _bannerMessage.value = "Verified (${decrypted.zonePrecision.shortLabel}): ${decrypted.conditionLabel}" +
            if (extras.isNotEmpty()) " ($extras)" else ""
        return true
    }

    /** 2-arg convenience overload used by Radar quick-report actions. */
    fun submitGroundTruthReport(conditionLabel: String, tempFeelDelta: String) {
        submitGroundTruthReport(conditionLabel, tempFeelDelta, null, null)
    }

    fun submitGroundTruthReport(
        conditionLabel: String,
        tempFeelDelta: String,
        windEstimate: String?,
        visibilityEstimate: String?
    ) {
        val cleanCondition = conditionLabel.trim().take(40)
        val cleanDelta = tempFeelDelta.trim().take(40)
        val cleanWind = windEstimate?.trim()?.take(24)?.takeIf { it.isNotEmpty() }
        val cleanVis = visibilityEstimate?.trim()?.take(24)?.takeIf { it.isNotEmpty() }
        if (cleanCondition.isEmpty()) return
        val loc = _activeLocation.value
        val key = locationKeyFor(loc)
        val report = GroundTruthReport(
            locationKey = key,
            conditionLabel = cleanCondition,
            tempFeelDelta = cleanDelta,
            recordedAtMillis = System.currentTimeMillis(),
            latitude = loc.latitude,
            longitude = loc.longitude,
            windEstimate = cleanWind,
            visibilityEstimate = cleanVis
        )
        val updated = _groundTruthReports.value + (key to report)
        _groundTruthReports.value = updated
        localTuningStore.saveGroundTruthReports(updated)
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "Logged ground-truth check-in for ${loc.name}",
            "$cleanCondition • $cleanDelta"
        )

        if (!_encryptedMeshEnabled.value) {
            _lastMeshDispatchSummary.value = null
            _bannerMessage.value = "Saved private on-device $cleanCondition report for ${loc.name}"
            return
        }

        val config = _meshSharingConfig.value.normalized()
        val transports = decentralizedTransports
        val repo = encryptedMeshRepository

        viewModelScope.launch {
            _isBroadcastingMeshReport.value = true
            val passphrase = secureMeshPassphraseStore.loadCirclePassphrase()
            val cell = EncryptedWeatherMeshCrypto.toRegionalGridCell(
                loc.latitude,
                loc.longitude,
                config.zonePrecision
            )
            val cellHash = EncryptedWeatherMeshCrypto.computeBlindCellHash(cell, passphrase)
            val topic = EncryptedWeatherMeshCrypto.computeOpenRelayTopic(cellHash)
            val compactPacket = EncryptedWeatherMeshCrypto.exportPortablePacket(
                latitude = loc.latitude,
                longitude = loc.longitude,
                conditionLabel = cleanCondition,
                tempFeelDelta = cleanDelta,
                circlePassphrase = passphrase,
                config = config,
                windEstimate = cleanWind,
                visibilityEstimate = cleanVis
            )
            // Store outbound packet in store-and-forward relay cache for offline-to-online bridging
            peerRelayCache?.storePacket(
                compactPacket = compactPacket,
                sourceTransport = "Local Outbound",
                topicHint = topic,
                maxAgeMillis = config.reportLifetime.durationMillis
            )
            _pendingRelayPacketCount.value =
                peerRelayCache?.countUnexpired(config.reportLifetime.durationMillis) ?: 0

            // Concurrent Reticulum-style fan-out across every enabled medium
            val outcomes = coroutineScope {
                val jobs = mutableListOf<kotlinx.coroutines.Deferred<MediumDispatchOutcome>>()
                if (transports != null && config.openRelayEnabled) {
                    jobs.add(async { transports.publishToOpenRelay(config.openRelayBaseUrl, topic, compactPacket) })
                }
                if (transports != null && config.reticulumLanEnabled) {
                    jobs.add(async { transports.broadcastReticulumLanUdp(compactPacket) })
                }
                if (transports != null && config.reticulumTcpEnabled && config.reticulumTcpHost.isNotBlank()) {
                    jobs.add(async {
                        transports.publishToReticulumTcpNode(
                            config.reticulumTcpHost,
                            config.reticulumTcpPort,
                            compactPacket
                        )
                    })
                }
                if (transports != null && config.meshtasticTcpEnabled && config.meshtasticTcpHost.isNotBlank()) {
                    jobs.add(async {
                        transports.publishToMeshtasticTcpNode(
                            config.meshtasticTcpHost,
                            config.meshtasticTcpPort,
                            compactPacket
                        )
                    })
                }
                if (config.googleCloudRelayEnabled && repo != null) {
                    jobs.add(
                        async {
                            val prevRef = localTuningStore.loadLastMeshReportRef()
                            val res = repo.broadcastEncryptedReport(
                                latitude = loc.latitude,
                                longitude = loc.longitude,
                                conditionLabel = cleanCondition,
                                tempFeelDelta = cleanDelta,
                                circlePassphrase = passphrase,
                                config = config,
                                windEstimate = cleanWind,
                                visibilityEstimate = cleanVis,
                                previousReportToRevoke = prevRef
                            )
                            res.fold(
                                onSuccess = { newRef ->
                                    localTuningStore.saveLastMeshReportRef(newRef)
                                    MediumDispatchOutcome("Cloud Mesh", true, "Synced")
                                },
                                onFailure = { err ->
                                    MediumDispatchOutcome(
                                        "Cloud Mesh",
                                        false,
                                        err.localizedMessage?.take(42) ?: "Failed"
                                    )
                                }
                            )
                        }
                    )
                }
                jobs.awaitAll()
            }

            _isBroadcastingMeshReport.value = false
            val summary = if (outcomes.isEmpty()) {
                "Packet ready (${compactPacket.length} B) — use Share Packets to send via Signal/LoRa/Sideband"
            } else {
                outcomes.joinToString(" • ") {
                    if (it.succeeded) "✓ ${it.mediumName}" else "✗ ${it.mediumName} (${it.detail})"
                }
            }
            _lastMeshDispatchSummary.value = summary
            val okCount = outcomes.count { it.succeeded }
            _bannerMessage.value = when {
                outcomes.isEmpty() ->
                    "Saved locally — ready to export compact encrypted packet (${compactPacket.length} B)"
                okCount > 0 ->
                    "Encrypted (${config.zonePrecision.shortLabel}) & sent via $okCount/${outcomes.size} medium(s)"
                else ->
                    "Saved locally — active relays unreachable right now"
            }
        }
    }

    fun clearGroundTruthReport() {
        val key = locationKeyFor(_activeLocation.value)
        val updated = _groundTruthReports.value - key
        _groundTruthReports.value = updated
        localTuningStore.saveGroundTruthReports(updated)

        val repo = encryptedMeshRepository
        val prevRef = localTuningStore.loadLastMeshReportRef()
        if (repo != null && prevRef != null) {
            viewModelScope.launch {
                repo.revokeEncryptedReport(prevRef.first, prevRef.second)
                localTuningStore.saveLastMeshReportRef(null)
            }
        }
    }

    fun updatePreferences(
        useFahrenheit: Boolean = preferencesState.value.useFahrenheit,
        useMph: Boolean = preferencesState.value.useMph,
        voiceAutoRead: Boolean = preferencesState.value.voiceAutoRead,
        alertLevel: String = preferencesState.value.alertLevel
    ) {
        viewModelScope.launch {
            val res = dataRepository.savePreferences(
                userId = currentUserId,
                useFahrenheit = useFahrenheit,
                useMph = useMph,
                voiceAutoRead = voiceAutoRead,
                alertLevel = alertLevel
            )
            res.onSuccess {
                (_weatherState.value as? WeatherUiState.Success)?.bundle?.let { bundle ->
                    syncWidgetSnapshot(bundle, useFahrenheit)
                }
            }
            res.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "Could not save preferences"
            }
        }
    }

    fun setAiMode(mode: AiChatMode) {
        _selectedAiMode.value = mode
    }

    fun readCurrentConditionsAloud() {
        val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle
        if (bundle == null) {
            _bannerMessage.value = "Weather data is still loading."
            return
        }
        val prefs = preferencesState.value
        val script = aiService.buildSpokenWeatherBriefing(bundle, prefs.useFahrenheit, prefs.useMph)
        speakWithGeminiOrFallback(script)
    }

    fun readTextAloud(text: String) {
        if (text.isBlank()) return
        speakWithGeminiOrFallback(text)
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
    }

    private fun speakWithGeminiOrFallback(script: String) {
        val config = _aiConfig.value
        // When AI is off or not using Gemini Voice, speak 100% privately on-device with zero cloud calls
        if (config.providerMode != AiProviderMode.GEMINI || !config.isVoiceCommandsActive) {
            voiceEngine.speakWithAndroidTts(script)
            return
        }
        viewModelScope.launch {
            _voiceStatus.value = _voiceStatus.value.copy(
                isProcessing = true,
                lastStatusLabel = "Synthesizing voice briefing...",
                errorMessage = null
            )
            val ttsResult = aiService.synthesizeSpeech(script, aiConfig = config)
            _voiceStatus.value = _voiceStatus.value.copy(isProcessing = false)
            ttsResult.fold(
                onSuccess = { audio ->
                    voiceEngine.playAudioBytes(
                        audioBytes = audio.bytes,
                        mimeType = audio.mimeType,
                        fallbackText = script
                    )
                },
                onFailure = {
                    voiceEngine.speakWithAndroidTts(script)
                }
            )
        }
    }

    fun startVoiceCapture(): Boolean {
        val started = voiceEngine.startRecording()
        if (!started) {
            _voiceStatus.value = _voiceStatus.value.copy(
                errorMessage = "Unable to open microphone. Please check audio permission."
            )
        } else {
            _voiceStatus.value = _voiceStatus.value.copy(
                errorMessage = null,
                lastStatusLabel = "Listening... tap again when done"
            )
        }
        return started
    }

    fun stopVoiceCaptureAndExecute() {
        viewModelScope.launch {
            _voiceStatus.value = _voiceStatus.value.copy(
                isListening = false,
                isProcessing = true,
                lastStatusLabel = "Transcribing audio with Gemini...",
                errorMessage = null
            )
            val wavBytes = voiceEngine.stopRecordingAndGetWav()
            if (wavBytes == null) {
                _voiceStatus.value = _voiceStatus.value.copy(
                    isProcessing = false,
                    lastStatusLabel = "No speech captured. Tap mic and speak clearly."
                )
                return@launch
            }

            val config = _aiConfig.value
            val transcriptionResult = aiService.transcribeAudio(wavBytes, aiConfig = config)
            val transcript = transcriptionResult.getOrElse { err ->
                _voiceStatus.value = _voiceStatus.value.copy(
                    isProcessing = false,
                    lastStatusLabel = "Transcription unavailable",
                    errorMessage = err.localizedMessage ?: "Audio transcription failed."
                )
                return@launch
            }

            _voiceStatus.value = _voiceStatus.value.copy(
                lastTranscript = transcript,
                lastStatusLabel = "Understanding command..."
            )

            val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle
            val prefs = preferencesState.value
            val intentResult = aiService.interpretVoiceCommand(
                transcript = transcript,
                weatherBundle = bundle,
                useFahrenheit = prefs.useFahrenheit,
                useMph = prefs.useMph,
                aiConfig = config,
                customApiKey = if (config.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) secureAiKeyStore.loadApiKey() else null
            )

            intentResult.fold(
                onSuccess = { intent ->
                    AppDebugLogger.info(
                        DebugCategory.VOICE,
                        "Voice intent routed: ${intent.action.name}"
                    )
                    _voiceStatus.value = _voiceStatus.value.copy(
                        isProcessing = false,
                        lastTranscript = intent.refinedQuery,
                        lastStatusLabel = "Executed: ${intent.action.name.replace('_', ' ')}"
                    )

                    when (intent.action) {
                        VoiceCommandAction.READ_CONDITIONS -> {
                            _selectedTab.value = SkyPulseTab.FORECAST
                            if (bundle != null) {
                                speakWithGeminiOrFallback(
                                    aiService.buildSpokenWeatherBriefing(
                                        bundle,
                                        prefs.useFahrenheit,
                                        prefs.useMph
                                    )
                                )
                            } else {
                                speakWithGeminiOrFallback(intent.spokenReply)
                            }
                        }
                        VoiceCommandAction.CHECK_ALERTS -> {
                            _selectedTab.value = SkyPulseTab.ALERTS
                            speakWithGeminiOrFallback(intent.spokenReply)
                        }
                        VoiceCommandAction.OPEN_RADAR -> {
                            _selectedTab.value = SkyPulseTab.RADAR
                            speakWithGeminiOrFallback(intent.spokenReply)
                        }
                        VoiceCommandAction.COMPARE_STATIONS -> {
                            _selectedTab.value = SkyPulseTab.FORECAST
                            speakWithGeminiOrFallback(intent.spokenReply)
                        }
                        VoiceCommandAction.OPEN_FORECAST -> {
                            _selectedTab.value = SkyPulseTab.FORECAST
                            speakWithGeminiOrFallback(intent.spokenReply)
                        }
                        VoiceCommandAction.CHECK_AIR_QUALITY -> {
                            _selectedTab.value = SkyPulseTab.FORECAST
                            val aqiScript = bundle?.let { aiService.buildAirQualitySpokenBriefing(it) }
                                ?: intent.spokenReply
                            speakWithGeminiOrFallback(aqiScript)
                        }
                        VoiceCommandAction.SWITCH_LOCATION -> {
                            val targetName = intent.targetLocationName.trim()
                            if (targetName.isNotEmpty()) {
                                val savedMatch = orderedSavedLocations.value.firstOrNull {
                                    val geo = it.toGeoLocation()
                                    it.name.contains(targetName, ignoreCase = true) ||
                                        geo.displayTitle.contains(targetName, ignoreCase = true)
                                }
                                if (savedMatch != null) {
                                    val geo = savedMatch.toGeoLocation()
                                    _selectedTab.value = SkyPulseTab.FORECAST
                                    selectLocation(geo)
                                    speakWithGeminiOrFallback("Switching to ${geo.displayTitle} and loading the latest station readings.")
                                } else {
                                    val searchRes = weatherClient.searchLocations(targetName).getOrNull().orEmpty()
                                    val found = searchRes.firstOrNull()
                                    if (found != null) {
                                        _selectedTab.value = SkyPulseTab.FORECAST
                                        selectLocation(found)
                                        speakWithGeminiOrFallback("Switching to ${found.displayTitle} and loading multi-station conditions.")
                                    } else {
                                        speakWithGeminiOrFallback("I could not find a city named $targetName. Try searching in the locations drawer.")
                                    }
                                }
                            } else {
                                speakWithGeminiOrFallback(intent.spokenReply)
                            }
                        }
                        VoiceCommandAction.CONVERSATIONAL_QUERY -> {
                            _selectedTab.value = SkyPulseTab.COPILOT
                            dataRepository.addChatMessage(
                                userId = currentUserId,
                                role = "user",
                                text = intent.refinedQuery,
                                mode = AiChatMode.FAST
                            )
                            dataRepository.addChatMessage(
                                userId = currentUserId,
                                role = "model",
                                text = intent.spokenReply,
                                mode = AiChatMode.FAST
                            )
                            if (prefs.voiceAutoRead) {
                                speakWithGeminiOrFallback(intent.spokenReply)
                            }
                        }
                    }
                },
                onFailure = { err ->
                    AppDebugLogger.error(DebugCategory.VOICE, "Voice command routing failed", err)
                    _voiceStatus.value = _voiceStatus.value.copy(
                        isProcessing = false,
                        lastStatusLabel = "Command routing failed",
                        errorMessage = err.localizedMessage ?: "Unable to process voice command."
                    )
                }
            )
        }
    }

    fun sendChatMessage(rawPrompt: String, overrideMode: AiChatMode? = null, speakResponse: Boolean = false) {
        val config = _aiConfig.value
        if (!config.isProviderEnabled) {
            _bannerMessage.value = "AI is currently off. Enable Gemini or Custom AI in Settings."
            return
        }
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _isAiGenerating.value) return
        val mode = overrideMode ?: _selectedAiMode.value
        if (overrideMode != null) {
            _selectedAiMode.value = overrideMode
        }

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _isAiGenerating.value = true
            _aiError.value = null
            _streamingReply.value = ""
            _streamingSources.value = emptyList()

            val existingHistory = (chatMessagesState.value as? FirestoreListState.Success)?.data
                ?.map { it.role to it.text }
                .orEmpty()

            dataRepository.addChatMessage(
                userId = currentUserId,
                role = "user",
                text = prompt,
                mode = mode
            )

            try {
                val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle
                val prefs = preferencesState.value
                var finalText = ""
                var finalSources = emptyList<GroundingSource>()

                aiService.streamMeteorologistChat(
                    userMessage = prompt,
                    historyPairs = existingHistory,
                    mode = mode,
                    weatherBundle = bundle,
                    useFahrenheit = prefs.useFahrenheit,
                    useMph = prefs.useMph,
                    aiConfig = config,
                    customApiKey = if (config.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) secureAiKeyStore.loadApiKey() else null
                ).collect { event ->
                    _streamingReply.value = event.accumulatedText
                    _streamingSources.value = event.sources
                    if (event.isComplete) {
                        finalText = event.accumulatedText
                        finalSources = event.sources
                    }
                }

                if (finalText.isNotBlank()) {
                    dataRepository.addChatMessage(
                        userId = currentUserId,
                        role = "model",
                        text = finalText,
                        mode = mode,
                        sources = finalSources
                    )
                    if (speakResponse || prefs.voiceAutoRead) {
                        speakWithGeminiOrFallback(finalText.take(600))
                    }
                } else {
                    _aiError.value = "Meteorologist model returned an empty response."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                AppDebugLogger.error(DebugCategory.AI, "Meteorologist chat timed out (${mode.label})", e)
                _aiError.value = "Analysis timed out. Please try again or switch to Fast Lite mode."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                AppDebugLogger.error(DebugCategory.AI, "Meteorologist chat failed (${mode.label})", e)
                _aiError.value = sanitizeAiError(e, "AI meteorologist is temporarily busy. Please try again shortly.")
            } finally {
                _isAiGenerating.value = false
                _streamingReply.value = ""
                _streamingSources.value = emptyList()
            }
        }
    }

    fun runDeepStormAnalysis() {
        if (!_aiConfig.value.isCopilotChatActive) return
        _selectedTab.value = SkyPulseTab.COPILOT
        val loc = _activeLocation.value.displayTitle
        sendChatMessage(
            rawPrompt = "Perform a deep meteorological analysis for $loc: compare our active METAR and global model stations (ECMWF, NOAA GFS, DWD ICON), explain any temperature or wind spread, assess severe storm or precipitation risk over the next 24 to 72 hours, and provide clear safety and planning recommendations.",
            overrideMode = AiChatMode.DEEP_THINKING,
            speakResponse = false
        )
    }

    fun runLiveStormSearchBriefing() {
        val config = _aiConfig.value
        if (!config.isLiveStormSearchActive) return
        val loc = _activeLocation.value.displayTitle
        viewModelScope.launch {
            _liveSearchAlertReport.value = LiveSearchAlertReport(isLoading = true)
            try {
                val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle
                val prefs = preferencesState.value
                var text = ""
                var sources = emptyList<GroundingSource>()

                aiService.streamMeteorologistChat(
                    userMessage = "Search for the latest real-time severe weather alerts, storm watches, flooding, air quality, or weather advisories currently affecting $loc right now. Summarize verified official advisories clearly in 4 concise bullet points.",
                    historyPairs = emptyList(),
                    mode = AiChatMode.SEARCH,
                    weatherBundle = bundle,
                    useFahrenheit = prefs.useFahrenheit,
                    useMph = prefs.useMph,
                    aiConfig = config,
                    customApiKey = if (config.providerMode == AiProviderMode.CUSTOM_OPENAI_COMPATIBLE) secureAiKeyStore.loadApiKey() else null
                ).collect { ev ->
                    text = ev.accumulatedText
                    sources = ev.sources
                    _liveSearchAlertReport.value = LiveSearchAlertReport(
                        isLoading = !ev.isComplete,
                        text = text,
                        sources = sources
                    )
                }
            } catch (e: TimeoutCancellationException) {
                AppDebugLogger.error(DebugCategory.AI, "Live Search Storm Watch timed out", e)
                _liveSearchAlertReport.value = LiveSearchAlertReport(
                    errorMessage = "Live weather search timed out. Please retry."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live search alert report failed", e)
                AppDebugLogger.error(DebugCategory.AI, "Live Search Storm Watch failed", e)
                _liveSearchAlertReport.value = LiveSearchAlertReport(
                    errorMessage = sanitizeAiError(
                        e,
                        "Live web search is temporarily busy — showing verified official NWS advisories below."
                    )
                )
            }
        }
    }

    private fun sanitizeAiError(error: Exception, fallback: String): String {
        val raw = error.localizedMessage.orEmpty()
        return when {
            raw.contains("quota", ignoreCase = true) ||
                raw.contains("rate-limit", ignoreCase = true) ||
                raw.contains("429", ignoreCase = true) ||
                raw.contains("billing", ignoreCase = true) -> fallback
            raw.contains("http://", ignoreCase = true) || raw.contains("https://", ignoreCase = true) -> fallback
            raw.isBlank() -> fallback
            else -> raw.take(160)
        }
    }

    fun updateRadarAlertAudioConfig(config: RadarStormAlertAudioConfig) {
        val safe = config.normalized()
        _radarAlertAudioConfig.value = safe
        localTuningStore.saveRadarAlertAudioConfig(safe)
        if (!safe.radarLoopAlertsEnabled) {
            stormAudioPlayer.stopAudio()
            _activeRadarLoopTrigger.value = null
        }
    }

    fun updateRadarPaletteConfig(config: RadarColorPaletteConfig) {
        _radarPaletteConfig.value = config
        localTuningStore.saveRadarPaletteConfig(config)
        AppDebugLogger.info(
            DebugCategory.RADAR,
            "Updated radar color palette: ${config.statusBadge()}",
            "patterns=${config.distinctSeverityPatterns} halos=${config.highContrastOutlines}"
        )
    }

    fun previewStormAudioTone(tone: StormAudioToneProfile, volumePercent: Int = _radarAlertAudioConfig.value.volumePercent) {
        stormAudioPlayer.playAlertFeedback(
            tone = tone,
            vibration = StormVibrationPattern.OFF,
            volumePercent = volumePercent
        )
    }

    fun previewStormVibration(pattern: StormVibrationPattern) {
        stormAudioPlayer.triggerVibration(pattern)
    }

    fun triggerTestRadarStormAlert(previewTornado: Boolean = false) {
        val config = _radarAlertAudioConfig.value
        val (tone, vibration) = RadarLoopStormDetector.resolveFeedback(config, isTornadoOrExtreme = previewTornado)
        val previewTrigger = RadarLoopStormTrigger(
            dedupeKey = "preview_${System.currentTimeMillis()}",
            title = if (previewTornado) {
                "TEST ALERT: Tornado Warning (Radar Loop)"
            } else {
                "TEST ALERT: Severe Storm Detected in Radar Loop"
            },
            detailLine = "Tone: ${tone.label} • Vibration: ${vibration.label} • Active radar alert test for ${_activeLocation.value.name}",
            isTornadoOrExtreme = previewTornado,
            severityRank = if (previewTornado) 4 else 3,
            resolvedTone = tone,
            resolvedVibration = vibration
        )
        stormAudioPlayer.playAlertFeedback(
            tone = tone,
            vibration = vibration,
            volumePercent = config.volumePercent
        )
        _activeRadarLoopTrigger.value = previewTrigger
        val posted = severeAlertNotifier.notifyRadarLoopStormWarning(
            locationTitle = _activeLocation.value.displayTitle,
            trigger = previewTrigger,
            enabled = _localNotificationsEnabled.value,
            forcePreview = true
        )
        _bannerMessage.value = if (posted) {
            "Test storm alert triggered (${tone.label} • ${vibration.label})"
        } else {
            "Playing storm alert preview (${tone.label} • ${vibration.label})"
        }
    }

    /**
     * Evaluates severe storm warnings & tracked severe/tornado cells when an active radar loop is playing.
     * Deduplicates per warning/cell key so alerts fire cleanly once per detected severe storm without spamming.
     */
    fun onRadarLoopFrameActive(isLoopPlaying: Boolean, isLiveOrNowcastFrame: Boolean) {
        val config = _radarAlertAudioConfig.value
        if (!config.radarLoopAlertsEnabled || !isLoopPlaying || !isLiveOrNowcastFrame) return
        val bundle = (_weatherState.value as? WeatherUiState.Success)?.bundle ?: return
        val trigger = RadarLoopStormDetector.detectHighestPriorityTrigger(
            alerts = bundle.alerts,
            trackedCells = bundle.trackedStormCells,
            config = config
        ) ?: return

        val locationScopedKey = "${locationKeyFor(bundle.location)}_${trigger.dedupeKey}"
        if (!triggeredRadarLoopKeys.add(locationScopedKey)) return

        _activeRadarLoopTrigger.value = trigger
        stormAudioPlayer.playAlertFeedback(
            tone = trigger.resolvedTone,
            vibration = trigger.resolvedVibration,
            volumePercent = config.volumePercent
        )
        severeAlertNotifier.notifyRadarLoopStormWarning(
            locationTitle = bundle.location.displayTitle,
            trigger = trigger,
            enabled = _localNotificationsEnabled.value
        )
    }

    fun dismissRadarLoopAlert() {
        stormAudioPlayer.stopAudio()
        _activeRadarLoopTrigger.value = null
    }

    fun clearChatHistory() {
        val messages = (chatMessagesState.value as? FirestoreListState.Success)?.data.orEmpty()
        if (messages.isEmpty()) return
        viewModelScope.launch {
            dataRepository.clearChatHistory(currentUserId, messages.map { it.id })
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        stormAudioPlayer.release()
    }
}
