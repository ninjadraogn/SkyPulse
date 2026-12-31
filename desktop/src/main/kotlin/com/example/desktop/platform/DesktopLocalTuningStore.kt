package com.example.desktop.platform

import com.example.data.alerts.AlertHistoryEntry
import com.example.data.alerts.AlertScheduleConfig
import com.example.data.alerts.RadarAlertMinSeverity
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.alerts.StormAudioToneProfile
import com.example.data.mesh.MeshReportLifetime
import com.example.data.mesh.MeshSharingConfig
import com.example.data.mesh.MeshTimeFuzzing
import com.example.data.mesh.MeshZonePrecision
import com.example.data.weather.AlertSeverity
import com.example.data.weather.CardAccentStyle
import com.example.data.weather.CardVisibilityMode
import com.example.data.weather.CommunityNetworkId
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastCardOptions
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.ForecastSource
import com.example.data.weather.GeoLocation
import com.example.data.weather.PersonalStationConfig
import com.example.data.weather.PersonalStationProvider
import com.example.data.weather.RadarPalettePreset
import com.example.data.weather.SmartCardThresholds
import com.example.data.weather.SmartCardVisibilityConfig
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.SummaryTone
import com.example.data.weather.WidgetWeatherSnapshot
import org.json.JSONArray
import org.json.JSONObject

/**
 * Windows Desktop local-only JSON store replacing Android SharedPreferences (`LocalTuningStore`).
 * Stores strictly non-personal preferences in `%APPDATA%\SkyPulse\skypulse_settings.json`.
 * All API keys and passphrases are stored separately in [WindowsDpapiSecretStore].
 */
class DesktopLocalTuningStore(private val store: WindowsJsonStore) {

    fun loadWeights(): StationWeightConfig = StationWeightConfig(
        metarWeight = store.getDouble("weight_metar", 1.6).coerceIn(0.0, 3.0),
        ecmwfWeight = store.getDouble("weight_ecmwf", 1.0).coerceIn(0.0, 3.0),
        gfsWeight = store.getDouble("weight_gfs", 1.0).coerceIn(0.0, 3.0),
        iconWeight = store.getDouble("weight_icon", 1.0).coerceIn(0.0, 3.0),
        personalStationWeight = store.getDouble("weight_pws", 2.5).coerceIn(0.0, 3.0),
        communityWeight = store.getDouble("weight_community", 0.85).coerceIn(0.0, 3.0)
    )

    fun saveWeights(config: StationWeightConfig) {
        store.putDouble("weight_metar", config.metarWeight.coerceIn(0.0, 3.0))
        store.putDouble("weight_ecmwf", config.ecmwfWeight.coerceIn(0.0, 3.0))
        store.putDouble("weight_gfs", config.gfsWeight.coerceIn(0.0, 3.0))
        store.putDouble("weight_icon", config.iconWeight.coerceIn(0.0, 3.0))
        store.putDouble("weight_pws", config.personalStationWeight.coerceIn(0.0, 3.0))
        store.putDouble("weight_community", config.communityWeight.coerceIn(0.0, 3.0))
    }

    fun loadUseFahrenheit(): Boolean = store.getBoolean("use_fahrenheit", true)
    fun saveUseFahrenheit(value: Boolean) = store.putBoolean("use_fahrenheit", value)

    fun loadUseMph(): Boolean = store.getBoolean("use_mph", true)
    fun saveUseMph(value: Boolean) = store.putBoolean("use_mph", value)

    fun loadDarkTheme(): Boolean = store.getBoolean("dark_theme", true)
    fun saveDarkTheme(value: Boolean) = store.putBoolean("dark_theme", value)

    fun loadVisualThemeName(): String? = store.getString("visual_theme")
    fun saveVisualThemeName(themeName: String) = store.putString("visual_theme", themeName)

    fun loadModularWorkspaceJson(): String? = store.getString("modular_workspace_v1")
    fun saveModularWorkspaceJson(rawJson: String) = store.putString("modular_workspace_v1", rawJson)

    fun loadAppIconStyle(): AppIconStyle {
        val raw = store.getString("app_icon_style", AppIconStyle.LIGHT.name)
        return AppIconStyle.entries.firstOrNull { it.name == raw } ?: AppIconStyle.LIGHT
    }

    fun saveAppIconStyle(style: AppIconStyle) = store.putString("app_icon_style", style.name)

    fun loadForecastSource(): ForecastSource {
        val raw = store.getString("forecast_source", ForecastSource.AUTO_CONSENSUS.name)
        return ForecastSource.entries.firstOrNull { it.name == raw } ?: ForecastSource.AUTO_CONSENSUS
    }

    fun saveForecastSource(source: ForecastSource) = store.putString("forecast_source", source.name)

    fun loadSummaryTone(): SummaryTone {
        val raw = store.getString("summary_tone", SummaryTone.FRIENDLY.name)
        return SummaryTone.entries.firstOrNull { it.name == raw } ?: SummaryTone.FRIENDLY
    }

    fun saveSummaryTone(tone: SummaryTone) = store.putString("summary_tone", tone.name)

    fun loadRadarPalette(): RadarPalettePreset {
        val raw = store.getString("radar_palette", RadarPalettePreset.CLASSIC_NWS.name)
        return RadarPalettePreset.entries.firstOrNull { it.name == raw } ?: RadarPalettePreset.CLASSIC_NWS
    }

    fun saveRadarPalette(palette: RadarPalettePreset) = store.putString("radar_palette", palette.name)

    fun loadEnabledCommunityNetworks(): Set<CommunityNetworkId> {
        val raw = store.getString("community_networks_enabled") ?: return CommunityNetworkId.defaultEnabledSet
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    CommunityNetworkId.entries.firstOrNull { it.name == arr.optString(i) }?.let(::add)
                }
            }
        }.getOrDefault(CommunityNetworkId.defaultEnabledSet)
    }

    fun saveEnabledCommunityNetworks(enabled: Set<CommunityNetworkId>) {
        val arr = JSONArray().apply { enabled.forEach { put(it.name) } }
        store.putString("community_networks_enabled", arr.toString())
    }

    fun loadAlertScheduleConfig(): AlertScheduleConfig {
        val raw = store.getString("alert_schedule_config") ?: return AlertScheduleConfig()
        return runCatching {
            val obj = JSONObject(raw)
            AlertScheduleConfig(
                dailyBriefingEnabled = obj.optBoolean("dailyBriefing", false),
                briefingHour = obj.optInt("briefingHour", 7),
                briefingMinute = obj.optInt("briefingMinute", 30),
                quietHoursEnabled = obj.optBoolean("quietEnabled", false),
                quietStartHour = obj.optInt("quietStart", 22),
                quietEndHour = obj.optInt("quietEnd", 7),
                bypassQuietForExtreme = obj.optBoolean("bypassExtreme", true)
            ).sanitized
        }.getOrDefault(AlertScheduleConfig())
    }

    fun saveAlertScheduleConfig(config: AlertScheduleConfig) {
        val safe = config.sanitized
        val obj = JSONObject()
            .put("dailyBriefing", safe.dailyBriefingEnabled)
            .put("briefingHour", safe.briefingHour)
            .put("briefingMinute", safe.briefingMinute)
            .put("quietEnabled", safe.quietHoursEnabled)
            .put("quietStart", safe.quietStartHour)
            .put("quietEnd", safe.quietEndHour)
            .put("bypassExtreme", safe.bypassQuietForExtreme)
        store.putString("alert_schedule_config", obj.toString())
    }

    fun loadLastBriefingDayKey(): String = store.getString("last_briefing_day_key", "").orEmpty()
    fun saveLastBriefingDayKey(dayKey: String) = store.putString("last_briefing_day_key", dayKey)

    fun loadStormAudioConfig(): RadarStormAlertAudioConfig {
        val raw = store.getString("storm_audio_config") ?: return RadarStormAlertAudioConfig()
        return runCatching {
            val obj = JSONObject(raw)
            RadarStormAlertAudioConfig(
                enabled = obj.optBoolean("enabled", false),
                toneProfile = StormAudioToneProfile.entries.firstOrNull {
                    it.name == obj.optString("tone")
                } ?: StormAudioToneProfile.DOPPLER_SONAR_PING,
                minSeverity = RadarAlertMinSeverity.entries.firstOrNull {
                    it.name == obj.optString("minSeverity")
                } ?: RadarAlertMinSeverity.SEVERE_AND_ABOVE,
                speakAlertsAloud = obj.optBoolean("speak", false)
            )
        }.getOrDefault(RadarStormAlertAudioConfig())
    }

    fun saveStormAudioConfig(config: RadarStormAlertAudioConfig) {
        val obj = JSONObject()
            .put("enabled", config.enabled)
            .put("tone", config.toneProfile.name)
            .put("minSeverity", config.minSeverity.name)
            .put("speak", config.speakAlertsAloud)
        store.putString("storm_audio_config", obj.toString())
    }

    fun loadAcknowledgedAlerts(): Map<String, String> {
        val raw = store.getString("acknowledged_alerts") ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { k -> put(k, obj.optString(k)) }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveAcknowledgedAlerts(map: Map<String, String>) {
        val obj = JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }
        store.putString("acknowledged_alerts", obj.toString())
    }

    fun loadAlertHistory(): List<AlertHistoryEntry> {
        val raw = store.getString("alert_history") ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sev = AlertSeverity.entries.firstOrNull { it.name == o.optString("severity") }
                        ?: AlertSeverity.MODERATE
                    add(
                        AlertHistoryEntry(
                            id = o.optString("id"),
                            event = o.optString("event"),
                            severity = sev,
                            headline = o.optString("headline"),
                            areaDesc = o.optString("areaDesc"),
                            senderName = o.optString("senderName"),
                            effectiveIso = o.optString("effectiveIso"),
                            expiresIso = o.optString("expiresIso"),
                            firstSeenMillis = o.optLong("firstSeen"),
                            lastSeenMillis = o.optLong("lastSeen"),
                            isActive = o.optBoolean("isActive"),
                            isAcknowledged = o.optBoolean("isAck")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAlertHistory(entries: List<AlertHistoryEntry>) {
        val arr = JSONArray().apply {
            entries.take(50).forEach { e ->
                put(
                    JSONObject()
                        .put("id", e.id)
                        .put("event", e.event)
                        .put("severity", e.severity.name)
                        .put("headline", e.headline)
                        .put("areaDesc", e.areaDesc)
                        .put("senderName", e.senderName)
                        .put("effectiveIso", e.effectiveIso)
                        .put("expiresIso", e.expiresIso)
                        .put("firstSeen", e.firstSeenMillis)
                        .put("lastSeen", e.lastSeenMillis)
                        .put("isActive", e.isActive)
                        .put("isAck", e.isAcknowledged)
                )
            }
        }
        store.putString("alert_history", arr.toString())
    }

    fun clearAlertHistory() {
        store.remove("alert_history")
    }

    fun saveWidgetSnapshot(snapshot: WidgetWeatherSnapshot) {
        val obj = JSONObject()
            .put("locationName", snapshot.locationName)
            .put("tempDisplay", snapshot.tempDisplay)
            .put("conditionTitle", snapshot.conditionTitle)
            .put("highLowDisplay", snapshot.highLowDisplay)
            .put("rainSummaryLine", snapshot.rainSummaryLine)
            .put("updatedLabel", snapshot.updatedLabel)
            .put("stationCount", snapshot.stationCount)
            .put("communityStationCount", snapshot.communityStationCount)
            .put("consensusPercent", snapshot.consensusPercent)
        store.putString("widget_snapshot", obj.toString())
    }

    fun loadWidgetSnapshot(): WidgetWeatherSnapshot? {
        val raw = store.getString("widget_snapshot") ?: return null
        return runCatching {
            val o = JSONObject(raw)
            WidgetWeatherSnapshot(
                locationName = o.optString("locationName"),
                tempDisplay = o.optString("tempDisplay"),
                conditionTitle = o.optString("conditionTitle"),
                highLowDisplay = o.optString("highLowDisplay"),
                rainSummaryLine = o.optString("rainSummaryLine"),
                updatedLabel = o.optString("updatedLabel"),
                stationCount = o.optInt("stationCount", 0),
                communityStationCount = o.optInt("communityStationCount", 0),
                consensusPercent = o.optInt("consensusPercent", 0)
            )
        }.getOrNull()
    }

    fun loadSmartCardVisibilityConfig(): SmartCardVisibilityConfig {
        val raw = store.getString("smart_card_visibility") ?: return SmartCardVisibilityConfig()
        return runCatching {
            val obj = JSONObject(raw)
            val modesObj = obj.optJSONObject("modes") ?: JSONObject()
            val modes = mutableMapOf<ForecastCardId, CardVisibilityMode>()
            modesObj.keys().forEach { key ->
                val cardId = ForecastCardId.entries.firstOrNull { it.name == key }
                val mode = CardVisibilityMode.entries.firstOrNull { it.name == modesObj.optString(key) }
                if (cardId != null && mode != null) modes[cardId] = mode
            }
            val tObj = obj.optJSONObject("thresholds") ?: JSONObject()
            val thresholds = SmartCardThresholds(
                rainChancePercent = tObj.optInt("rain", 25),
                windMph = tObj.optInt("wind", 12),
                gustMph = tObj.optInt("gust", 20),
                uvIndex = tObj.optInt("uv", 3),
                aqiThreshold = tObj.optInt("aqi", 51),
                visibilityMiles = tObj.optInt("vis", 6),
                humidityPercent = tObj.optInt("hum", 70),
                cloudCoverPercent = tObj.optInt("cloud", 60),
                pressureDeviationHpa = tObj.optInt("pres", 8),
                pollenLevel = tObj.optInt("pollen", 1),
                skyLabsScore = tObj.optInt("labs", 55)
            )
            SmartCardVisibilityConfig(
                masterEnabled = obj.optBoolean("masterEnabled", true),
                modes = modes,
                thresholds = thresholds
            ).normalized()
        }.getOrDefault(SmartCardVisibilityConfig())
    }

    fun saveSmartCardVisibilityConfig(config: SmartCardVisibilityConfig) {
        val norm = config.normalized()
        val modesObj = JSONObject().apply {
            norm.modes.forEach { (k, v) -> put(k.name, v.name) }
        }
        val t = norm.thresholds
        val tObj = JSONObject()
            .put("rain", t.rainChancePercent)
            .put("wind", t.windMph)
            .put("gust", t.gustMph)
            .put("uv", t.uvIndex)
            .put("aqi", t.aqiThreshold)
            .put("vis", t.visibilityMiles)
            .put("hum", t.humidityPercent)
            .put("cloud", t.cloudCoverPercent)
            .put("pres", t.pressureDeviationHpa)
            .put("pollen", t.pollenLevel)
            .put("labs", t.skyLabsScore)
        val obj = JSONObject()
            .put("masterEnabled", norm.masterEnabled)
            .put("modes", modesObj)
            .put("thresholds", tObj)
        store.putString("smart_card_visibility", obj.toString())
    }

    fun loadLayoutConfig(): ForecastLayoutConfig {
        val raw = store.getString("forecast_layout_config") ?: return ForecastLayoutConfig()
        return runCatching {
            val obj = JSONObject(raw)
            val orderArr = obj.optJSONArray("order")
            val order = if (orderArr != null) {
                buildList {
                    for (i in 0 until orderArr.length()) {
                        ForecastCardId.entries.firstOrNull { it.name == orderArr.optString(i) }?.let(::add)
                    }
                }
            } else {
                ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_ORDER
            }
            val hiddenArr = obj.optJSONArray("hidden")
            val hidden = if (hiddenArr != null) {
                buildSet {
                    for (i in 0 until hiddenArr.length()) {
                        ForecastCardId.entries.firstOrNull { it.name == hiddenArr.optString(i) }?.let(::add)
                    }
                }
            } else {
                ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_HIDDEN
            }
            val optionsRaw = obj.optString("cardOptions", "")
            val cardOptions = if (optionsRaw.isNotBlank()) parseCardOptionsJson(optionsRaw) else emptyMap()
            ForecastLayoutConfig(order = order, hidden = hidden, cardOptions = cardOptions).normalized()
        }.getOrDefault(ForecastLayoutConfig())
    }

    fun saveLayoutConfig(config: ForecastLayoutConfig) {
        val norm = config.normalized()
        val obj = JSONObject()
            .put("order", JSONArray().apply { norm.order.forEach { put(it.name) } })
            .put("hidden", JSONArray().apply { norm.hidden.forEach { put(it.name) } })
            .put("cardOptions", encodeCardOptionsJson(norm.cardOptions))
        store.putString("forecast_layout_config", obj.toString())
    }

    fun loadForecastLayoutConfig(): ForecastLayoutConfig = loadLayoutConfig()
    fun saveForecastLayoutConfig(config: ForecastLayoutConfig) = saveLayoutConfig(config)

    fun loadMeshSharingConfig(): MeshSharingConfig {
        val raw = store.getString("mesh_sharing_config") ?: return MeshSharingConfig()
        return runCatching {
            val obj = JSONObject(raw)
            MeshSharingConfig(
                zonePrecision = MeshZonePrecision.entries.firstOrNull { it.name == obj.optString("zone") }
                    ?: MeshZonePrecision.KM_11,
                timeFuzzing = MeshTimeFuzzing.entries.firstOrNull { it.name == obj.optString("fuzz") }
                    ?: MeshTimeFuzzing.MIN_15,
                reportLifetime = MeshReportLifetime.entries.firstOrNull { it.name == obj.optString("life") }
                    ?: MeshReportLifetime.HOURS_3,
                shareTempFeel = obj.optBoolean("incTemp", true),
                shareWindEstimate = obj.optBoolean("incWind", false),
                shareVisibilityEstimate = obj.optBoolean("incVis", false)
            )
        }.getOrDefault(MeshSharingConfig())
    }

    fun saveMeshSharingConfig(config: MeshSharingConfig) {
        val obj = JSONObject()
            .put("zone", config.zonePrecision.name)
            .put("fuzz", config.timeFuzzing.name)
            .put("life", config.reportLifetime.name)
            .put("incTemp", config.shareTempFeel)
            .put("incWind", config.shareWindEstimate)
            .put("incVis", config.shareVisibilityEstimate)
        store.putString("mesh_sharing_config", obj.toString())
    }

    fun loadPwsConfig(): PersonalStationConfig {
        val raw = store.getString("pws_config") ?: return PersonalStationConfig()
        return runCatching {
            val obj = JSONObject(raw)
            PersonalStationConfig(
                enabled = obj.optBoolean("enabled", false),
                provider = PersonalStationProvider.entries.firstOrNull { it.name == obj.optString("provider") }
                    ?: PersonalStationProvider.TEMPEST,
                nickname = obj.optString("label", "My Weather Station"),
                stationId = obj.optString("stationId", ""),
                macAddress = obj.optString("macAddress", ""),
                customEndpointUrl = obj.optString("customUrl", ""),
                useInConsensus = obj.optBoolean("blend", true)
            )
        }.getOrDefault(PersonalStationConfig())
    }

    fun savePwsConfig(config: PersonalStationConfig) {
        val obj = JSONObject()
            .put("enabled", config.enabled)
            .put("provider", config.provider.name)
            .put("label", config.nickname.take(48))
            .put("stationId", config.stationId.take(64))
            .put("macAddress", config.macAddress.take(32))
            .put("customUrl", config.customEndpointUrl.take(256))
            .put("blend", config.useInConsensus)
        store.putString("pws_config", obj.toString())
    }

    fun loadSavedLocations(): List<GeoLocation> {
        val raw = store.getString("saved_locations") ?: return listOf(
            WindowsLocationProvider.defaultFallbackCity,
            WindowsLocationProvider.presetCities[1],
            WindowsLocationProvider.presetCities[3]
        )
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        GeoLocation(
                            name = o.optString("name"),
                            region = o.optString("region"),
                            country = o.optString("country"),
                            latitude = o.optDouble("lat"),
                            longitude = o.optDouble("lon"),
                            timezone = o.optString("tz", "auto")
                        )
                    )
                }
            }.ifEmpty { listOf(WindowsLocationProvider.defaultFallbackCity) }
        }.getOrDefault(listOf(WindowsLocationProvider.defaultFallbackCity))
    }

    fun saveSavedLocations(locations: List<GeoLocation>) {
        val arr = JSONArray().apply {
            locations.take(12).forEach { loc ->
                put(
                    JSONObject()
                        .put("name", loc.name.take(64))
                        .put("region", loc.region.take(64))
                        .put("country", loc.country.take(64))
                        .put("lat", kotlin.math.round(loc.latitude * 100.0) / 100.0)
                        .put("lon", kotlin.math.round(loc.longitude * 100.0) / 100.0)
                        .put("tz", loc.timezone.take(48))
                )
            }
        }
        store.putString("saved_locations", arr.toString())
    }

    fun loadAiEnabled(): Boolean = store.getBoolean("ai_enabled", false)
    fun saveAiEnabled(enabled: Boolean) = store.putBoolean("ai_enabled", enabled)

    fun loadAutoCheckUpdates(): Boolean = store.getBoolean("auto_check_updates", true)
    fun saveAutoCheckUpdates(enabled: Boolean) = store.putBoolean("auto_check_updates", enabled)

    fun clearAll() = store.clearAll()

    companion object {
        fun parseSmartCardVisibilityJson(raw: String?): SmartCardVisibilityConfig {
            if (raw.isNullOrBlank()) return SmartCardVisibilityConfig()
            return runCatching {
                val obj = JSONObject(raw)
                val modesObj = obj.optJSONObject("modes") ?: JSONObject()
                val modes = mutableMapOf<ForecastCardId, CardVisibilityMode>()
                modesObj.keys().forEach { key ->
                    val cardId = ForecastCardId.entries.firstOrNull { it.name == key }
                    val mode = CardVisibilityMode.entries.firstOrNull { it.name == modesObj.optString(key) }
                    if (cardId != null && mode != null) modes[cardId] = mode
                }
                val tObj = obj.optJSONObject("thresholds") ?: JSONObject()
                SmartCardVisibilityConfig(
                    masterEnabled = obj.optBoolean("masterEnabled", true),
                    modes = modes,
                    thresholds = SmartCardThresholds(
                        rainChancePercent = tObj.optInt("rain", 25),
                        windMph = tObj.optInt("wind", 12),
                        gustMph = tObj.optInt("gust", 20),
                        uvIndex = tObj.optInt("uv", 3),
                        aqiThreshold = tObj.optInt("aqi", 51),
                        visibilityMiles = tObj.optInt("vis", 6),
                        humidityPercent = tObj.optInt("hum", 70),
                        cloudCoverPercent = tObj.optInt("cloud", 60),
                        pressureDeviationHpa = tObj.optInt("pres", 8),
                        pollenLevel = tObj.optInt("pollen", 1),
                        skyLabsScore = tObj.optInt("labs", 55)
                    )
                ).normalized()
            }.getOrDefault(SmartCardVisibilityConfig())
        }

        fun encodeCardOptionsJson(map: Map<ForecastCardId, ForecastCardOptions>): String {
            val obj = JSONObject()
            map.forEach { (id, opts) ->
                val norm = opts.normalized(id)
                if (!norm.isDefault()) {
                    obj.put(
                        id.name,
                        JSONObject()
                            .put("compact", norm.compact)
                            .put("showDetails", norm.showDetails)
                            .put("itemLimit", norm.itemLimit)
                            .put("accentStyle", norm.accentStyle.name)
                            .put("customLabel", norm.customLabel)
                    )
                }
            }
            return obj.toString()
        }

        fun parseCardOptionsJson(raw: String?): Map<ForecastCardId, ForecastCardOptions> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(raw)
                buildMap {
                    obj.keys().forEach { key ->
                        val id = ForecastCardId.entries.firstOrNull { it.name == key } ?: return@forEach
                        val o = obj.optJSONObject(key) ?: return@forEach
                        val accent = CardAccentStyle.entries.firstOrNull { it.name == o.optString("accentStyle") }
                            ?: CardAccentStyle.DEFAULT
                        val norm = ForecastCardOptions(
                            compact = o.optBoolean("compact", false),
                            showDetails = o.optBoolean("showDetails", true),
                            itemLimit = o.optInt("itemLimit", 0),
                            accentStyle = accent,
                            customLabel = o.optString("customLabel", "")
                        ).normalized(id)
                        if (!norm.isDefault()) put(id, norm)
                    }
                }
            }.getOrDefault(emptyMap())
        }
    }
}
