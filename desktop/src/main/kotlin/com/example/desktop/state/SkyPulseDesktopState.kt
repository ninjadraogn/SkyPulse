package com.example.desktop.state

import com.example.data.alerts.AlertHistoryEngine
import com.example.data.alerts.AlertHistoryEntry
import com.example.data.alerts.AlertHistoryFilter
import com.example.data.alerts.AlertScheduleConfig
import com.example.data.alerts.AlertScheduleEvaluator
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.mesh.DesktopPeerRelayCache
import com.example.data.mesh.EncryptedWeatherMeshCrypto
import com.example.data.mesh.MeshConsensusEngine
import com.example.data.mesh.MeshConsensusResult
import com.example.data.mesh.MeshSharingConfig
import com.example.data.mesh.RegionalMeshSnapshot
import com.example.data.weather.AlertAcknowledgementHelper
import com.example.data.weather.AlertSeverity
import com.example.data.weather.CommunityNetworkCredentials
import com.example.data.weather.CommunityNetworkId
import com.example.data.weather.CommunityNetworkKeyValidator
import com.example.data.weather.ConsensusCalculator
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.ForecastSource
import com.example.data.weather.GeoLocation
import com.example.data.weather.OutdoorWindowPlan
import com.example.data.weather.OutdoorWindowPlannerEngine
import com.example.data.weather.PersonalStationConfig
import com.example.data.weather.PersonalWeatherStationClient
import com.example.data.weather.RadarPalettePreset
import com.example.data.weather.SavedLocationPreview
import com.example.data.weather.SecureAiKeyStore
import com.example.data.weather.SecureCommunityCredentialStore
import com.example.data.weather.SecureMeshPassphraseStore
import com.example.data.weather.SecurePwsCredentialStore
import com.example.data.weather.SevereAlert
import com.example.data.weather.SkyLabsEngine
import com.example.data.weather.SmartCardVisibilityConfig
import com.example.data.weather.SmartCardVisibilityEngine
import com.example.data.weather.StationQualityAssessment
import com.example.data.weather.StationQualityEvaluator
import com.example.data.weather.StationReading
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.SummaryTone
import com.example.data.weather.WeatherApiClient
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WidgetSnapshotBuilder
import com.example.data.weather.WidgetWeatherSnapshot
import com.example.desktop.platform.AppIconStyle
import com.example.desktop.platform.AppUpdateInfo
import com.example.desktop.platform.DesktopDeviceSync
import com.example.desktop.platform.DesktopLocalTuningStore
import com.example.desktop.platform.DesktopOfflineWeatherCache
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.platform.DeviceSyncBundle
import com.example.desktop.platform.GitHubUpdateChecker
import com.example.desktop.platform.SKYPULSE_DESKTOP_VERSION
import com.example.desktop.platform.UpdateCheckResult
import com.example.desktop.platform.WindowsAppDataPaths
import com.example.desktop.platform.WindowsAudioAndSpeechEngine
import com.example.desktop.platform.WindowsDpapiSecretStore
import com.example.desktop.platform.WindowsJsonStore
import com.example.desktop.platform.WindowsLocationProvider
import com.example.desktop.platform.WindowsToastNotifier
import com.example.desktop.ui.theme.DesktopVisualTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.awt.TrayIcon
import java.util.Calendar

enum class DesktopNavDestination(val label: String) {
    FORECAST("Forecast"),
    RADAR("Radar"),
    ALERTS("Alerts"),
    CITIES("Cities"),
    MESH("Mesh"),
    SETTINGS("Settings")
}

data class SkyPulseDesktopUiState(
    val activeNav: DesktopNavDestination = DesktopNavDestination.FORECAST,
    val savedLocations: List<GeoLocation> = listOf(WindowsLocationProvider.defaultFallbackCity),
    val selectedLocation: GeoLocation = WindowsLocationProvider.defaultFallbackCity,
    val bundle: WeatherBundle? = null,
    val isOfflineFallback: Boolean = false,
    val offlineCachedAtMillis: Long? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusBanner: String? = null,

    // Search & Multi-city comparison
    val searchQuery: String = "",
    val searchResults: List<GeoLocation> = emptyList(),
    val isSearching: Boolean = false,
    val cityPreviews: Map<String, SavedLocationPreview> = emptyMap(),

    // Consensus, Quality, Outdoor Planner & Smart Cards
    val weights: StationWeightConfig = StationWeightConfig(),
    val forecastSource: ForecastSource = ForecastSource.AUTO_CONSENSUS,
    val summaryTone: SummaryTone = SummaryTone.FRIENDLY,
    val stationQualityMap: Map<String, StationQualityAssessment> = emptyMap(),
    val outdoorPlan: OutdoorWindowPlan? = null,
    val layoutConfig: ForecastLayoutConfig = ForecastLayoutConfig(),
    val modularWorkspace: ModularWorkspaceConfig = ModularWorkspaceConfig(),
    val smartCardConfig: SmartCardVisibilityConfig = SmartCardVisibilityConfig(),

    // Community Networks & PWS
    val enabledCommunityNetworks: Set<CommunityNetworkId> = CommunityNetworkId.defaultEnabledSet,
    val configuredCommunityNetworks: Set<CommunityNetworkId> = emptySet(),
    val pwsConfig: PersonalStationConfig = PersonalStationConfig(),
    val pwsHasCredentials: Boolean = false,

    // Radar
    val radarPalette: RadarPalettePreset = RadarPalettePreset.CLASSIC_NWS,
    val selectedRadarStationId: String? = null,
    val stormAudioConfig: RadarStormAlertAudioConfig = RadarStormAlertAudioConfig(),

    // Alerts, History & Quiet Hours
    val acknowledgedAlerts: Map<String, String> = emptyMap(),
    val alertHistory: List<AlertHistoryEntry> = emptyList(),
    val alertHistoryFilter: AlertHistoryFilter = AlertHistoryFilter.ALL,
    val alertScheduleConfig: AlertScheduleConfig = AlertScheduleConfig(),

    // Encrypted Mesh
    val meshSharingConfig: MeshSharingConfig = MeshSharingConfig(),
    val meshHasPassphrase: Boolean = false,
    val lastGeneratedMeshPacket: String? = null,
    val meshSnapshot: RegionalMeshSnapshot? = null,
    val meshConsensus: MeshConsensusResult? = null,

    // Display, Widget & Optional AI
    val useFahrenheit: Boolean = true,
    val useMph: Boolean = true,
    val visualTheme: DesktopVisualTheme = DesktopVisualTheme.ATMOSPHERIC_GLASS,
    val darkTheme: Boolean = true,
    val appIconStyle: AppIconStyle = AppIconStyle.LIGHT,
    val showMiniWidget: Boolean = false,
    val aiEnabled: Boolean = false,
    val aiHasApiKey: Boolean = false,
    val openNetworksSection: Boolean = false,

    // Software Updates (GitHub Releases)
    val currentVersion: String = SKYPULSE_DESKTOP_VERSION,
    val autoCheckUpdates: Boolean = true,
    val isCheckingForUpdates: Boolean = false,
    val isInstallingUpdate: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val updateStatusMessage: String? = null,
    val updateBannerDismissed: Boolean = false,

    // Cross-Device Encrypted Sync (Sync Code & .skypulse Backup File — Android / Windows / Linux)
    val lastGeneratedSyncCode: String? = null,
    val deviceSyncStatusMessage: String? = null
) {
    val activeUnacknowledgedAlerts: List<SevereAlert>
        get() = bundle?.alerts?.filterNot {
            AlertAcknowledgementHelper.isAcknowledged(it, acknowledgedAlerts)
        }.orEmpty()

    val widgetSnapshot: WidgetWeatherSnapshot?
        get() = bundle?.let { WidgetSnapshotBuilder.fromBundle(it, useFahrenheit, useMph) }

    val visibleSmartCardsCount: Int
        get() {
            val b = bundle ?: return 0
            val labs = SkyLabsEngine.compute(b)
            return SmartCardVisibilityConfig.SMART_ELIGIBLE_CARDS.count { cardId ->
                SmartCardVisibilityEngine.shouldDisplayCard(cardId, b, labs, smartCardConfig)
            }
        }
}

class SkyPulseDesktopController(
    val paths: WindowsAppDataPaths = WindowsAppDataPaths(),
    trayIconProvider: () -> TrayIcon? = { null },
    private val onExitForUpdate: () -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val secretStore = WindowsDpapiSecretStore(paths)
    val tuningStore = DesktopLocalTuningStore(WindowsJsonStore(paths.settingsFile))
    val offlineCache = DesktopOfflineWeatherCache(WindowsJsonStore(paths.offlineCacheFile))
    val peerRelayCache = DesktopPeerRelayCache(WindowsJsonStore(paths.peerRelayCacheFile))

    val communityCredentialStore = SecureCommunityCredentialStore(secretStore)
    val pwsCredentialStore = SecurePwsCredentialStore(secretStore)
    val aiKeyStore = SecureAiKeyStore(secretStore)
    val meshPassphraseStore = SecureMeshPassphraseStore(secretStore)

    val apiClient = WeatherApiClient()
    val pwsClient = PersonalWeatherStationClient()
    val toastNotifier = WindowsToastNotifier(trayIconProvider)

    private var monitorJob: Job? = null

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<SkyPulseDesktopUiState> = _state.asStateFlow()

    init {
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "SkyPulse Desktop initialized (${DesktopPlatform.osDisplayName} • ${DesktopPlatform.secretBackendLabel})"
        )
        refreshWeather(forceRefresh = false)
        startBackgroundMonitor()
        if (_state.value.autoCheckUpdates) {
            checkForUpdates(manual = false)
        }
    }

    private fun loadInitialState(): SkyPulseDesktopUiState {
        val saved = tuningStore.loadSavedLocations()
        val selected = saved.firstOrNull() ?: WindowsLocationProvider.defaultFallbackCity
        val cached = offlineCache.loadBundleFor(selected) ?: offlineCache.loadMostRecent()
        val savedDark = tuningStore.loadDarkTheme()
        val savedVisual = tuningStore.loadVisualThemeName()
            ?.let { raw -> DesktopVisualTheme.entries.firstOrNull { it.name == raw } }
            ?: if (savedDark) DesktopVisualTheme.ATMOSPHERIC_GLASS else DesktopVisualTheme.DAYLIGHT_NORDIC
        return SkyPulseDesktopUiState(
            savedLocations = saved,
            selectedLocation = selected,
            bundle = cached?.bundle,
            isOfflineFallback = cached != null,
            offlineCachedAtMillis = cached?.cachedAtMillis,
            weights = tuningStore.loadWeights(),
            forecastSource = tuningStore.loadForecastSource(),
            summaryTone = tuningStore.loadSummaryTone(),
            layoutConfig = tuningStore.loadLayoutConfig(),
            modularWorkspace = ModularWorkspaceConfig.fromJsonString(tuningStore.loadModularWorkspaceJson()),
            smartCardConfig = tuningStore.loadSmartCardVisibilityConfig(),
            enabledCommunityNetworks = tuningStore.loadEnabledCommunityNetworks(),
            configuredCommunityNetworks = communityCredentialStore.configuredNetworkIds(),
            pwsConfig = tuningStore.loadPwsConfig(),
            pwsHasCredentials = pwsCredentialStore.hasCredentials(),
            radarPalette = tuningStore.loadRadarPalette(),
            stormAudioConfig = tuningStore.loadStormAudioConfig(),
            acknowledgedAlerts = tuningStore.loadAcknowledgedAlerts(),
            alertHistory = tuningStore.loadAlertHistory(),
            alertScheduleConfig = tuningStore.loadAlertScheduleConfig(),
            meshSharingConfig = tuningStore.loadMeshSharingConfig(),
            meshHasPassphrase = meshPassphraseStore.hasPassphrase(),
            useFahrenheit = tuningStore.loadUseFahrenheit(),
            useMph = tuningStore.loadUseMph(),
            visualTheme = savedVisual,
            darkTheme = savedVisual.isDark,
            appIconStyle = tuningStore.loadAppIconStyle(),
            aiEnabled = tuningStore.loadAiEnabled(),
            aiHasApiKey = aiKeyStore.hasApiKey(),
            autoCheckUpdates = tuningStore.loadAutoCheckUpdates()
        )
    }

    private fun startBackgroundMonitor() {
        monitorJob?.cancel()
        monitorJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(15 * 60 * 1000L) // Check every 15 minutes
                refreshWeather(forceRefresh = true)
            }
        }
    }

    fun shutdown() {
        monitorJob?.cancel()
        EncryptedWeatherMeshCrypto.clearDerivedKeyCache()
    }

    fun selectNav(dest: DesktopNavDestination) {
        _state.update { it.copy(activeNav = dest, openNetworksSection = false) }
        if (dest == DesktopNavDestination.CITIES) {
            refreshCityPreviews()
        } else if (dest == DesktopNavDestination.MESH) {
            rebuildMeshSnapshot()
        }
    }

    fun openCommunityNetworksSettings() {
        _state.update {
            it.copy(
                activeNav = DesktopNavDestination.SETTINGS,
                openNetworksSection = true
            )
        }
    }

    fun toggleMiniWidget() {
        _state.update { it.copy(showMiniWidget = !it.showMiniWidget) }
    }

    fun clearBanner() {
        _state.update { it.copy(statusBanner = null, errorMessage = null) }
    }

    fun refreshWeather(forceRefresh: Boolean = true) {
        val current = _state.value
        val location = current.selectedLocation
        scope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val result = apiClient.fetchCompleteWeather(
                location = location,
                forceRefresh = forceRefresh,
                enabledCommunityNetworks = current.enabledCommunityNetworks,
                communityCredentials = communityCredentialStore.loadAllCredentials()
            )
            result.onSuccess { fetched ->
                var mergedBundle = fetched

                // Optional Personal Weather Station blending
                val pwsCfg = _state.value.pwsConfig
                if (pwsCfg.enabled) {
                    val creds = pwsCredentialStore.loadCredentials()
                    val pwsResult = pwsClient.fetchLiveObservation(pwsCfg, creds)
                    pwsResult.getOrNull()?.let { pwsObs ->
                        val allStations = listOf(pwsObs.toStationReading()) + mergedBundle.stations
                        mergedBundle = recomputeConsensus(mergedBundle.copy(stations = allStations), _state.value.weights)
                    }
                } else {
                    mergedBundle = recomputeConsensus(mergedBundle, _state.value.weights)
                }

                offlineCache.saveBundle(mergedBundle)
                val qualityMap = StationQualityEvaluator.evaluateAll(mergedBundle.stations)
                val plan = OutdoorWindowPlannerEngine.evaluate(
                    mergedBundle.hourly,
                    useFahrenheit = _state.value.useFahrenheit,
                    useMph = _state.value.useMph
                )

                val activeIds = mergedBundle.alerts.map { it.id }.toSet()
                val prunedAcks = _state.value.acknowledgedAlerts.filterKeys { it in activeIds }
                tuningStore.saveAcknowledgedAlerts(prunedAcks)

                val mergedHistory = AlertHistoryEngine.merge(
                    existing = _state.value.alertHistory,
                    currentAlerts = mergedBundle.alerts,
                    acknowledgedAlerts = prunedAcks
                )
                tuningStore.saveAlertHistory(mergedHistory)

                _state.update {
                    it.copy(
                        bundle = mergedBundle,
                        isOfflineFallback = false,
                        offlineCachedAtMillis = null,
                        isLoading = false,
                        errorMessage = null,
                        stationQualityMap = qualityMap,
                        outdoorPlan = plan,
                        acknowledgedAlerts = prunedAcks,
                        alertHistory = mergedHistory
                    )
                }
                evaluateScheduledBriefingAndAlerts(mergedBundle)
            }.onFailure { err ->
                val cached = offlineCache.loadBundleFor(location) ?: offlineCache.loadMostRecent()
                _state.update {
                    it.copy(
                        bundle = cached?.bundle ?: it.bundle,
                        isOfflineFallback = cached != null,
                        offlineCachedAtMillis = cached?.cachedAtMillis,
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to fetch live weather — showing cached data if available."
                    )
                }
            }
        }
    }

    private fun recomputeConsensus(bundle: WeatherBundle, weights: StationWeightConfig): WeatherBundle {
        val recomputed = ConsensusCalculator.recompute(
            baseConsensus = bundle.consensus,
            stations = bundle.stations,
            weights = weights,
            autoDownweightOutliers = true
        )
        return bundle.copy(consensus = recomputed, stations = bundle.stations)
    }

    private fun evaluateScheduledBriefingAndAlerts(bundle: WeatherBundle) {
        val st = _state.value
        val now = Calendar.getInstance()
        val lastDay = tuningStore.loadLastBriefingDayKey()
        if (AlertScheduleEvaluator.isBriefingDue(now, lastDay, st.alertScheduleConfig)) {
            val (title, body) = AlertScheduleEvaluator.buildMorningBriefingMessage(
                bundle,
                st.useFahrenheit,
                st.useMph
            )
            if (toastNotifier.notifyMorningBriefing(title, body, st.alertScheduleConfig, now)) {
                tuningStore.saveLastBriefingDayKey(AlertScheduleEvaluator.dayKey(now))
            }
        }

        val urgent = bundle.alerts.firstOrNull {
            !AlertAcknowledgementHelper.isAcknowledged(it, st.acknowledgedAlerts) &&
                it.severity.rank >= AlertSeverity.SEVERE.rank
        }
        if (urgent != null) {
            toastNotifier.notifySevereAlert(
                title = "${urgent.severity.label.uppercase()}: ${urgent.event}",
                body = urgent.headline.ifBlank { urgent.areaDesc },
                severity = urgent.severity,
                scheduleConfig = st.alertScheduleConfig,
                now = now
            )
            if (st.stormAudioConfig.enabled) {
                scope.launch {
                    WindowsAudioAndSpeechEngine.playStormTone(st.stormAudioConfig.toneProfile)
                    if (st.stormAudioConfig.speakAlertsAloud) {
                        WindowsAudioAndSpeechEngine.speakBriefing(
                            "${urgent.event}. ${urgent.headline}",
                            muted = false
                        )
                    }
                }
            }
        }
    }

    // --- Location & Multi-City ---

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
        if (query.trim().length < 2) {
            _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        scope.launch {
            _state.update { it.copy(isSearching = true) }
            val results = apiClient.searchLocations(query.trim()).getOrDefault(emptyList())
            _state.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    fun selectLocation(location: GeoLocation) {
        val updatedSaved = if (_state.value.savedLocations.any {
                it.name.equals(location.name, ignoreCase = true) && it.region.equals(location.region, ignoreCase = true)
            }
        ) {
            _state.value.savedLocations
        } else {
            (_state.value.savedLocations + location).take(12)
        }
        tuningStore.saveSavedLocations(updatedSaved)
        _state.update {
            it.copy(
                savedLocations = updatedSaved,
                selectedLocation = location,
                searchQuery = "",
                searchResults = emptyList()
            )
        }
        refreshWeather(forceRefresh = true)
    }

    fun removeSavedLocation(location: GeoLocation) {
        val remaining = _state.value.savedLocations.filterNot {
            it.name == location.name && it.region == location.region
        }.ifEmpty { listOf(WindowsLocationProvider.defaultFallbackCity) }
        tuningStore.saveSavedLocations(remaining)
        val nextSelected = if (_state.value.selectedLocation == location) remaining.first() else _state.value.selectedLocation
        _state.update { it.copy(savedLocations = remaining, selectedLocation = nextSelected) }
        if (nextSelected != _state.value.selectedLocation) refreshWeather(forceRefresh = false)
    }

    fun requestWindowsGeolocation() {
        scope.launch {
            _state.update { it.copy(statusBanner = "Checking ${DesktopPlatform.locationBackendLabel}...") }
            val coords = WindowsLocationProvider.tryQueryOsLocation()
            if (coords == null) {
                _state.update {
                    it.copy(statusBanner = "${DesktopPlatform.locationBackendLabel} unavailable or disabled — use manual city search.")
                }
            } else {
                val loc = GeoLocation(
                    name = "Current Area",
                    region = String.format(java.util.Locale.US, "%.2f°, %.2f°", coords.first, coords.second),
                    latitude = coords.first,
                    longitude = coords.second
                )
                selectLocation(loc)
                _state.update { it.copy(statusBanner = "Updated to ${DesktopPlatform.locationBackendLabel}.") }
            }
        }
    }

    fun refreshCityPreviews() {
        val cities = _state.value.savedLocations
        scope.launch {
            val map = mutableMapOf<String, SavedLocationPreview>()
            cities.forEach { city ->
                apiClient.fetchLocationPreview(city)?.let { preview ->
                    map["${city.name}_${city.region}"] = preview
                }
            }
            _state.update { it.copy(cityPreviews = map) }
        }
    }

    // --- Weights, Forecast Source & Cards ---

    fun updateWeights(weights: StationWeightConfig) {
        tuningStore.saveWeights(weights)
        _state.update { st ->
            val updatedBundle = st.bundle?.let { recomputeConsensus(it, weights) }
            st.copy(weights = weights, bundle = updatedBundle)
        }
    }

    fun selectForecastSource(source: ForecastSource) {
        tuningStore.saveForecastSource(source)
        _state.update { it.copy(forecastSource = source) }
    }

    fun selectSummaryTone(tone: SummaryTone) {
        tuningStore.saveSummaryTone(tone)
        _state.update { it.copy(summaryTone = tone) }
    }

    fun updateSmartCardConfig(config: SmartCardVisibilityConfig) {
        val norm = config.normalized()
        tuningStore.saveSmartCardVisibilityConfig(norm)
        _state.update { it.copy(smartCardConfig = norm) }
    }

    fun moveCard(cardId: ForecastCardId, direction: Int) {
        val current = _state.value.layoutConfig.normalized()
        val list = current.order.toMutableList()
        val idx = list.indexOf(cardId)
        val target = idx + direction
        if (idx in list.indices && target in list.indices) {
            list.removeAt(idx)
            list.add(target, cardId)
            val updated = current.copy(order = list).normalized()
            tuningStore.saveLayoutConfig(updated)
            _state.update { it.copy(layoutConfig = updated) }
        }
    }

    fun toggleCardHidden(cardId: ForecastCardId) {
        val current = _state.value.layoutConfig.normalized()
        val nextHidden = if (cardId in current.hidden) current.hidden - cardId else current.hidden + cardId
        val updated = current.copy(hidden = nextHidden).normalized()
        tuningStore.saveLayoutConfig(updated)
        _state.update { it.copy(layoutConfig = updated) }
    }

    fun resetCardLayout() {
        val defaults = ForecastLayoutConfig()
        tuningStore.saveLayoutConfig(defaults)
        _state.update { it.copy(layoutConfig = defaults) }
    }

    // --- Modular Drag-and-Drop Dashboard Workspace ---

    private fun saveWorkspace(updated: ModularWorkspaceConfig) {
        tuningStore.saveModularWorkspaceJson(updated.toJsonString())
        _state.update { it.copy(modularWorkspace = updated) }
    }

    fun selectWorkspacePreset(preset: DashboardWorkspacePreset) {
        saveWorkspace(_state.value.modularWorkspace.copy(activePreset = preset))
    }

    fun reorderDashboardModule(fromId: DashboardModuleId, toId: DashboardModuleId) {
        saveWorkspace(_state.value.modularWorkspace.moveSlot(fromId, toId))
    }

    fun removeDashboardModule(id: DashboardModuleId) {
        saveWorkspace(_state.value.modularWorkspace.removeModule(id))
    }

    fun addDashboardModule(id: DashboardModuleId) {
        saveWorkspace(_state.value.modularWorkspace.addModule(id))
    }

    fun cycleDashboardModuleSpan(id: DashboardModuleId) {
        saveWorkspace(_state.value.modularWorkspace.cycleSpan(id))
    }

    fun resetActiveWorkspacePreset() {
        saveWorkspace(_state.value.modularWorkspace.resetActivePreset())
    }

    // --- Community Networks & PWS ---

    fun toggleCommunityNetwork(network: CommunityNetworkId, enabled: Boolean) {
        val next = if (enabled) _state.value.enabledCommunityNetworks + network
        else _state.value.enabledCommunityNetworks - network
        tuningStore.saveEnabledCommunityNetworks(next)
        _state.update { it.copy(enabledCommunityNetworks = next) }
        refreshWeather(forceRefresh = true)
    }

    fun saveCommunityNetworkCredentials(
        network: CommunityNetworkId,
        primaryRaw: String,
        secondaryRaw: String = ""
    ): Result<Unit> {
        val validated = CommunityNetworkKeyValidator.validateForNetwork(network, primaryRaw, secondaryRaw)
            .getOrElse { return Result.failure(it) }
        val ok = communityCredentialStore.saveCredentials(network, validated)
        if (!ok) return Result.failure(IllegalStateException("Local secret encryption failed (${DesktopPlatform.secretBackendLabel})."))
        val nextEnabled = _state.value.enabledCommunityNetworks + network
        tuningStore.saveEnabledCommunityNetworks(nextEnabled)
        _state.update {
            it.copy(
                enabledCommunityNetworks = nextEnabled,
                configuredCommunityNetworks = communityCredentialStore.configuredNetworkIds(),
                statusBanner = "${network.displayName} credentials encrypted with ${DesktopPlatform.secretBackendLabel}."
            )
        }
        refreshWeather(forceRefresh = true)
        return Result.success(Unit)
    }

    fun clearCommunityNetworkCredentials(network: CommunityNetworkId) {
        communityCredentialStore.clearNetwork(network)
        _state.update {
            it.copy(
                configuredCommunityNetworks = communityCredentialStore.configuredNetworkIds(),
                statusBanner = "Cleared ${network.displayName} credentials."
            )
        }
    }

    fun savePwsConfig(config: PersonalStationConfig, apiKey: String, appKey: String) {
        tuningStore.savePwsConfig(config)
        if (apiKey.isNotBlank() || appKey.isNotBlank()) {
            pwsCredentialStore.saveCredentials(apiKey, appKey)
        }
        _state.update {
            it.copy(
                pwsConfig = config,
                pwsHasCredentials = pwsCredentialStore.hasCredentials(),
                statusBanner = "Personal Weather Station settings saved (keys encrypted via ${DesktopPlatform.secretBackendShortLabel})."
            )
        }
        if (config.enabled) refreshWeather(forceRefresh = true)
    }

    // --- Radar & Alerts ---

    fun selectRadarPalette(palette: RadarPalettePreset) {
        tuningStore.saveRadarPalette(palette)
        _state.update { it.copy(radarPalette = palette) }
    }

    fun selectRadarStation(stationId: String?) {
        _state.update { it.copy(selectedRadarStationId = stationId) }
    }

    fun acknowledgeAlert(alert: SevereAlert) {
        val updated = _state.value.acknowledgedAlerts + (alert.id to AlertAcknowledgementHelper.fingerprintFor(alert))
        tuningStore.saveAcknowledgedAlerts(updated)
        val mergedHistory = AlertHistoryEngine.merge(
            existing = _state.value.alertHistory,
            currentAlerts = _state.value.bundle?.alerts.orEmpty(),
            acknowledgedAlerts = updated
        )
        tuningStore.saveAlertHistory(mergedHistory)
        _state.update {
            it.copy(
                acknowledgedAlerts = updated,
                alertHistory = mergedHistory,
                statusBanner = "Acknowledged ${alert.event}. It stays hidden unless updated."
            )
        }
    }

    fun setAlertHistoryFilter(filter: AlertHistoryFilter) {
        _state.update { it.copy(alertHistoryFilter = filter) }
    }

    fun clearAlertHistory() {
        tuningStore.saveAlertHistory(emptyList())
        _state.update { it.copy(alertHistory = emptyList(), statusBanner = "Alert history cleared.") }
    }

    fun exportAlertHistoryReport(): String {
        val st = _state.value
        val filtered = AlertHistoryEngine.filter(st.alertHistory, st.alertHistoryFilter)
        return AlertHistoryEngine.formatShareableReport(
            entries = filtered,
            locationLabel = st.selectedLocation.displayTitle
        )
    }

    fun updateAlertSchedule(config: AlertScheduleConfig) {
        val safe = config.sanitized
        tuningStore.saveAlertScheduleConfig(safe)
        _state.update { it.copy(alertScheduleConfig = safe) }
    }

    fun updateStormAudioConfig(config: RadarStormAlertAudioConfig) {
        tuningStore.saveStormAudioConfig(config)
        _state.update { it.copy(stormAudioConfig = config) }
    }

    fun testStormAudioAndToast() {
        val st = _state.value
        toastNotifier.dispatch(
            title = "SkyPulse Test Alert",
            body = "${DesktopPlatform.notificationBackendLabel}s are active for ${st.selectedLocation.name}."
        )
        scope.launch {
            WindowsAudioAndSpeechEngine.playStormTone(st.stormAudioConfig.toneProfile)
        }
    }

    // --- Encrypted Mesh ---

    fun updateMeshSharingConfig(config: MeshSharingConfig) {
        tuningStore.saveMeshSharingConfig(config)
        _state.update { it.copy(meshSharingConfig = config) }
        rebuildMeshSnapshot()
    }

    fun saveMeshPassphrase(passphrase: String) {
        if (passphrase.isBlank()) {
            meshPassphraseStore.clearAll()
        } else {
            meshPassphraseStore.savePassphrase(passphrase)
        }
        EncryptedWeatherMeshCrypto.clearDerivedKeyCache()
        _state.update {
            it.copy(
                meshHasPassphrase = meshPassphraseStore.hasPassphrase(),
                statusBanner = if (passphrase.isBlank()) "Switched to Public Regional Mesh."
                else "Private Circle passphrase encrypted with ${DesktopPlatform.secretBackendLabel}."
            )
        }
        rebuildMeshSnapshot()
    }

    fun createMeshCheckIn(
        conditionLabel: String,
        tempFeelDelta: String = "Spot On",
        windEstimate: String? = null,
        visibilityEstimate: String? = null
    ) {
        val st = _state.value
        val passphrase = meshPassphraseStore.loadPassphrase()
        val packet = EncryptedWeatherMeshCrypto.exportPortablePacket(
            latitude = st.selectedLocation.latitude,
            longitude = st.selectedLocation.longitude,
            conditionLabel = conditionLabel,
            tempFeelDelta = tempFeelDelta,
            circlePassphrase = passphrase,
            config = st.meshSharingConfig,
            windEstimate = windEstimate,
            visibilityEstimate = visibilityEstimate
        )
        peerRelayCache.savePacket(packet)
        _state.update {
            it.copy(
                lastGeneratedMeshPacket = packet,
                statusBanner = "Encrypted E2EE check-in created (${packet.length} chars, coarse zone ${st.meshSharingConfig.zonePrecision.shortLabel})."
            )
        }
        rebuildMeshSnapshot()
    }

    fun importMeshPacket(rawPacket: String): Boolean {
        val st = _state.value
        val decrypted = EncryptedWeatherMeshCrypto.importPortablePacket(
            rawInput = rawPacket,
            expectedLatitude = st.selectedLocation.latitude,
            expectedLongitude = st.selectedLocation.longitude,
            circlePassphrase = meshPassphraseStore.loadPassphrase()
        ) ?: return false
        peerRelayCache.savePacket(rawPacket.trim())
        rebuildMeshSnapshot()
        _state.update {
            it.copy(statusBanner = "Verified & decrypted E2EE check-in: ${decrypted.conditionLabel} (${decrypted.tempFeelDelta}).")
        }
        return true
    }

    fun rebuildMeshSnapshot() {
        val st = _state.value
        val loc = st.selectedLocation
        val passphrase = meshPassphraseStore.loadPassphrase()
        val cell = EncryptedWeatherMeshCrypto.toRegionalGridCell(
            loc.latitude,
            loc.longitude,
            st.meshSharingConfig.zonePrecision
        )
        val packets = peerRelayCache.loadRecentPackets(st.meshSharingConfig.reportLifetime.durationMillis)
        val decrypted = mutableListOf<EncryptedWeatherMeshCrypto.DecryptedRegionalReport>()
        var rejected = 0
        packets.forEach { pkt ->
            val res = EncryptedWeatherMeshCrypto.importPortablePacket(
                rawInput = pkt,
                expectedLatitude = loc.latitude,
                expectedLongitude = loc.longitude,
                circlePassphrase = passphrase
            )
            if (res != null) decrypted.add(res) else rejected++
        }
        val snapshot = RegionalMeshSnapshot(
            gridCell = cell,
            blindCellTagPreview = EncryptedWeatherMeshCrypto.computeBlindCellHash(cell, passphrase).take(12),
            activeEpochBucket = EncryptedWeatherMeshCrypto.currentTimeBucket(),
            isPrivateCircle = !passphrase.isNullOrBlank(),
            reports = decrypted,
            rejectedCiphertextCount = rejected
        )
        val consensus = MeshConsensusEngine.evaluate(snapshot, st.bundle)
        _state.update { it.copy(meshSnapshot = snapshot, meshConsensus = consensus) }
    }

    // --- Display, Optional AI & One-Tap Wipe ---

    fun setUseFahrenheit(value: Boolean) {
        tuningStore.saveUseFahrenheit(value)
        _state.update { st ->
            val plan = st.bundle?.let { OutdoorWindowPlannerEngine.evaluate(it.hourly, value, st.useMph) }
            st.copy(useFahrenheit = value, outdoorPlan = plan)
        }
    }

    fun setUseMph(value: Boolean) {
        tuningStore.saveUseMph(value)
        _state.update { st ->
            val plan = st.bundle?.let { OutdoorWindowPlannerEngine.evaluate(it.hourly, st.useFahrenheit, value) }
            st.copy(useMph = value, outdoorPlan = plan)
        }
    }

    fun setVisualTheme(theme: DesktopVisualTheme) {
        tuningStore.saveVisualThemeName(theme.name)
        tuningStore.saveDarkTheme(theme.isDark)
        _state.update { it.copy(visualTheme = theme, darkTheme = theme.isDark) }
        val style = _state.value.appIconStyle
        if (style == AppIconStyle.MATCH_THEME) {
            DesktopPlatform.syncLinuxUserLauncherIcon(style, theme.isDark)
        }
    }

    fun setDarkTheme(value: Boolean) {
        val nextTheme = if (value) {
            if (_state.value.visualTheme.isDark) _state.value.visualTheme else DesktopVisualTheme.ATMOSPHERIC_GLASS
        } else {
            DesktopVisualTheme.DAYLIGHT_NORDIC
        }
        setVisualTheme(nextTheme)
    }

    fun setAppIconStyle(style: AppIconStyle) {
        tuningStore.saveAppIconStyle(style)
        _state.update { it.copy(appIconStyle = style) }
        DesktopPlatform.syncLinuxUserLauncherIcon(style, _state.value.darkTheme)
    }

    fun setAiEnabled(enabled: Boolean) {
        tuningStore.saveAiEnabled(enabled)
        _state.update { it.copy(aiEnabled = enabled) }
    }

    fun saveAiApiKey(apiKey: String) {
        aiKeyStore.saveApiKey(apiKey)
        _state.update {
            it.copy(
                aiHasApiKey = aiKeyStore.hasApiKey(),
                statusBanner = if (apiKey.isBlank()) "AI API key removed." else "AI API key encrypted with ${DesktopPlatform.secretBackendLabel}."
            )
        }
    }

    // --- Software Updates (GitHub Releases) ---

    fun setAutoCheckUpdates(enabled: Boolean) {
        tuningStore.saveAutoCheckUpdates(enabled)
        _state.update { it.copy(autoCheckUpdates = enabled) }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_state.value.isCheckingForUpdates) return
        scope.launch {
            _state.update {
                it.copy(
                    isCheckingForUpdates = true,
                    updateStatusMessage = if (manual) "Checking GitHub releases..." else it.updateStatusMessage
                )
            }
            when (val result = GitHubUpdateChecker.checkForUpdates(SKYPULSE_DESKTOP_VERSION)) {
                is UpdateCheckResult.Available -> {
                    _state.update {
                        it.copy(
                            isCheckingForUpdates = false,
                            availableUpdate = result.info,
                            updateBannerDismissed = false,
                            updateStatusMessage = "Update available: v${result.info.latestVersion} (installed: v${result.info.currentVersion})"
                        )
                    }
                    if (!manual) {
                        toastNotifier.dispatch(
                            title = "SkyPulse Update Available (v${result.info.latestVersion})",
                            body = "Open Settings → Software Updates to download the latest ${DesktopPlatform.osDisplayName} release."
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _state.update {
                        it.copy(
                            isCheckingForUpdates = false,
                            availableUpdate = null,
                            updateStatusMessage = if (manual) "You're up to date (v${result.currentVersion})." else null
                        )
                    }
                }
                is UpdateCheckResult.NoReleasesYet -> {
                    _state.update {
                        it.copy(
                            isCheckingForUpdates = false,
                            availableUpdate = null,
                            updateStatusMessage = if (manual) "No published GitHub releases yet (running v${result.currentVersion})." else null
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _state.update {
                        it.copy(
                            isCheckingForUpdates = false,
                            updateStatusMessage = if (manual) result.message else null
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateBanner() {
        _state.update { it.copy(updateBannerDismissed = true) }
    }

    fun openUpdatePage(preferInstallerAsset: Boolean = true) {
        val url = if (preferInstallerAsset) {
            _state.value.availableUpdate?.preferredOpenUrl ?: GitHubUpdateChecker.RELEASES_PAGE_URL
        } else {
            _state.value.availableUpdate?.releasePageUrl ?: GitHubUpdateChecker.RELEASES_PAGE_URL
        }
        val opened = GitHubUpdateChecker.openInBrowser(url)
        if (!opened) {
            _state.update { it.copy(statusBanner = "Open in browser: $url") }
        }
    }

    /**
     * Downloads the latest Windows (.msi/.exe) or Linux (.deb/.AppImage) installer from
     * validated GitHub HTTPS URLs, launches it detached after a 2s delay, and closes this
     * app window automatically so the installer can replace the old version cleanly.
     */
    fun installAvailableUpdate() {
        val info = _state.value.availableUpdate ?: return
        if (_state.value.isInstallingUpdate) return
        scope.launch {
            _state.update { it.copy(isInstallingUpdate = true, updateStatusMessage = "Preparing update v${info.latestVersion}...") }
            val result = GitHubUpdateChecker.downloadAndScheduleInstall(info) { progressMsg ->
                _state.update { it.copy(updateStatusMessage = progressMsg) }
            }
            result.onSuccess {
                _state.update { it.copy(updateStatusMessage = "Closing SkyPulse to install v${info.latestVersion}...") }
                delay(400L)
                shutdown()
                onExitForUpdate()
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isInstallingUpdate = false,
                        updateStatusMessage = err.message ?: "Could not install update automatically."
                    )
                }
            }
        }
    }

    // --- Cross-Device Encrypted Sync (Zero-Account Sync Code & .skypulse Backup File) ---

    private fun buildDeviceSyncBundle(): DeviceSyncBundle {
        val st = _state.value
        return DeviceSyncBundle(
            savedLocations = st.savedLocations,
            useFahrenheit = st.useFahrenheit,
            useMph = st.useMph,
            darkTheme = st.darkTheme,
            forecastSource = st.forecastSource,
            summaryTone = st.summaryTone,
            radarPalette = st.radarPalette,
            weights = st.weights,
            enabledCommunityNetworks = st.enabledCommunityNetworks,
            alertScheduleConfig = st.alertScheduleConfig,
            autoCheckUpdates = st.autoCheckUpdates
        )
    }

    private fun applyDeviceSyncBundle(bundle: DeviceSyncBundle): Int {
        val mergedCities = DesktopDeviceSync.mergeLocations(_state.value.savedLocations, bundle.savedLocations)
        val addedCount = mergedCities.size - _state.value.savedLocations.size
        tuningStore.saveSavedLocations(mergedCities)
        tuningStore.saveUseFahrenheit(bundle.useFahrenheit)
        tuningStore.saveUseMph(bundle.useMph)
        tuningStore.saveDarkTheme(bundle.darkTheme)
        tuningStore.saveForecastSource(bundle.forecastSource)
        tuningStore.saveSummaryTone(bundle.summaryTone)
        tuningStore.saveRadarPalette(bundle.radarPalette)
        tuningStore.saveWeights(bundle.weights)
        tuningStore.saveEnabledCommunityNetworks(bundle.enabledCommunityNetworks)
        tuningStore.saveAlertScheduleConfig(bundle.alertScheduleConfig)
        tuningStore.saveAutoCheckUpdates(bundle.autoCheckUpdates)

        val syncedVisual = if (bundle.darkTheme) {
            if (_state.value.visualTheme.isDark) _state.value.visualTheme else DesktopVisualTheme.ATMOSPHERIC_GLASS
        } else {
            DesktopVisualTheme.DAYLIGHT_NORDIC
        }
        tuningStore.saveVisualThemeName(syncedVisual.name)
        _state.update { st ->
            val updatedBundle = st.bundle?.let { recomputeConsensus(it, bundle.weights) }
            val updatedPlan = updatedBundle?.let {
                OutdoorWindowPlannerEngine.evaluate(it.hourly, bundle.useFahrenheit, bundle.useMph)
            }
            st.copy(
                savedLocations = mergedCities,
                useFahrenheit = bundle.useFahrenheit,
                useMph = bundle.useMph,
                visualTheme = syncedVisual,
                darkTheme = bundle.darkTheme,
                forecastSource = bundle.forecastSource,
                summaryTone = bundle.summaryTone,
                radarPalette = bundle.radarPalette,
                weights = bundle.weights,
                enabledCommunityNetworks = bundle.enabledCommunityNetworks,
                alertScheduleConfig = bundle.alertScheduleConfig,
                autoCheckUpdates = bundle.autoCheckUpdates,
                bundle = updatedBundle,
                outdoorPlan = updatedPlan
            )
        }
        return addedCount
    }

    fun generateSyncCode(passphrase: String): String? {
        return DesktopDeviceSync.encryptToSyncCode(buildDeviceSyncBundle(), passphrase).fold(
            onSuccess = { code ->
                AppDebugLogger.info(DebugCategory.WEATHER, "Generated encrypted cross-device sync code (${code.length} chars)")
                _state.update {
                    it.copy(
                        lastGeneratedSyncCode = code,
                        deviceSyncStatusMessage = "Sync code generated (${code.length} chars). Copy or paste it on another Windows, Linux, or Android device."
                    )
                }
                code
            },
            onFailure = { err ->
                _state.update { it.copy(deviceSyncStatusMessage = err.message ?: "Could not generate sync code.") }
                null
            }
        )
    }

    fun importSyncCode(syncCode: String, passphrase: String): Boolean {
        return DesktopDeviceSync.decryptFromSyncCode(syncCode, passphrase).fold(
            onSuccess = { bundle ->
                val added = applyDeviceSyncBundle(bundle)
                AppDebugLogger.info(DebugCategory.WEATHER, "Imported encrypted sync code (+$added new cities)")
                _state.update {
                    it.copy(deviceSyncStatusMessage = "Synced successfully! Merged ${bundle.savedLocations.size} cities (+$added new) and updated settings.")
                }
                true
            },
            onFailure = { err ->
                _state.update { it.copy(deviceSyncStatusMessage = err.message ?: "Invalid sync code or wrong passphrase.") }
                false
            }
        )
    }

    fun exportSyncBackupToFile(file: java.io.File, passphrase: String): Boolean {
        return DesktopDeviceSync.exportToFile(file, buildDeviceSyncBundle(), passphrase).fold(
            onSuccess = {
                AppDebugLogger.info(DebugCategory.WEATHER, "Exported encrypted sync backup file")
                _state.update { it.copy(deviceSyncStatusMessage = "Saved encrypted backup to ${file.name}.") }
                true
            },
            onFailure = { err ->
                _state.update { it.copy(deviceSyncStatusMessage = err.message ?: "Could not export backup file.") }
                false
            }
        )
    }

    fun importSyncBackupFromFile(file: java.io.File, passphrase: String): Boolean {
        return DesktopDeviceSync.importFromFile(file, passphrase).fold(
            onSuccess = { bundle ->
                val added = applyDeviceSyncBundle(bundle)
                AppDebugLogger.info(DebugCategory.WEATHER, "Imported encrypted sync backup (+$added new cities)")
                _state.update {
                    it.copy(deviceSyncStatusMessage = "Restored ${bundle.savedLocations.size} cities (+$added new) and settings from ${file.name}.")
                }
                true
            },
            onFailure = { err ->
                _state.update { it.copy(deviceSyncStatusMessage = err.message ?: "Could not decrypt backup file.") }
                false
            }
        )
    }

    /**
     * Mandatory Section 4 one-tap wipe: deletes all caches, alert history, preferences,
     * diagnostic logs, peer relay cache, derived crypto keys, and DPAPI encrypted secrets.
     */
    fun wipeAllLocalData() {
        tuningStore.clearAll()
        offlineCache.clearAll()
        peerRelayCache.clearAll()
        communityCredentialStore.clearAll()
        pwsCredentialStore.clearAll()
        aiKeyStore.clearAll()
        meshPassphraseStore.clearAll()
        secretStore.clearAll()
        paths.wipeAllFiles()
        AppDebugLogger.clear()
        EncryptedWeatherMeshCrypto.clearDerivedKeyCache()
        _state.value = SkyPulseDesktopUiState(
            statusBanner = "All local caches, preferences, history, logs, and encrypted secrets wiped."
        )
    }
}
