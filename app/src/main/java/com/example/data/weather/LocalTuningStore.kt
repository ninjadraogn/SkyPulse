package com.example.data.weather

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

import com.example.data.ai.AiFeatureConfig
import com.example.data.ai.AiProviderMode
import com.example.data.alerts.AlertHistoryEntry
import com.example.data.alerts.AlertScheduleConfig
import com.example.data.alerts.BackgroundPowerMode
import com.example.data.alerts.BackgroundRunRecord
import com.example.data.alerts.BackgroundSyncJobType
import com.example.data.alerts.BackgroundSyncOutcome
import com.example.data.alerts.BackgroundUsageConfig
import com.example.data.alerts.RadarAlertMinSeverity
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.alerts.RealTimeSevereMonitorConfig
import com.example.data.alerts.StormAudioToneProfile
import com.example.data.alerts.StormVibrationPattern
import com.example.data.mesh.MeshReportLifetime
import com.example.data.mesh.MeshSharingConfig
import com.example.data.mesh.MeshTimeFuzzing
import com.example.data.mesh.MeshZonePrecision

private const val PREFS_NAME = "skypulse_local_tuning"
private const val KEY_METAR_WEIGHT = "weight_metar"
private const val KEY_ECMWF_WEIGHT = "weight_ecmwf"
private const val KEY_GFS_WEIGHT = "weight_gfs"
private const val KEY_ICON_WEIGHT = "weight_icon"
private const val KEY_COMMUNITY_WEIGHT = "weight_community"
private const val KEY_LOCAL_NOTIFICATIONS = "local_alert_notifications"
private const val KEY_HOME_LOCATION_ID = "default_home_location_id"
private const val KEY_SAVED_LOCATION_ORDER = "saved_location_order_json"
private const val KEY_GROUND_TRUTH_REPORTS = "ground_truth_reports_json"
private const val KEY_ALERT_HISTORY = "severe_alert_history_json"
private const val KEY_AUTO_DOWNWEIGHT_OUTLIERS = "auto_downweight_outliers"
private const val KEY_STORM_PREP_CHECKED = "storm_prep_checked_json"
private const val KEY_FORECAST_SOURCE = "forecast_source_mode"
private const val KEY_SUMMARY_TONE = "forecast_summary_tone"
private const val KEY_LAYOUT_ORDER = "forecast_layout_order_json"
private const val KEY_LAYOUT_HIDDEN = "forecast_layout_hidden_json"
private const val KEY_BENTO_ORDER = "forecast_bento_order_json"
private const val KEY_BENTO_HIDDEN = "forecast_bento_hidden_json"
private const val KEY_CARD_OPTIONS = "forecast_card_options_json"
private const val KEY_SMART_ALERT_RULES = "smart_alert_rules_json"
private const val KEY_WIDGET_SNAPSHOT = "widget_weather_snapshot_json"
private const val KEY_AI_FEATURE_CONFIG = "ai_feature_config_json"
private const val KEY_RADAR_ALERT_AUDIO_CONFIG = "radar_alert_audio_config_json"
private const val KEY_PWS_CONFIG = "personal_weather_station_config_json"
private const val KEY_RADAR_PALETTE_CONFIG = "radar_color_palette_config_json"
private const val KEY_REALTIME_MONITOR_CONFIG = "realtime_severe_monitor_config_json"
private const val KEY_MONITORED_LOCATION = "realtime_monitored_location_json"
private const val KEY_LAST_REALTIME_SCAN_MS = "realtime_last_scan_ms"
private const val KEY_DISPATCHED_HAZARD_KEYS = "realtime_dispatched_hazard_keys_json"
private const val KEY_PREF_USE_FAHRENHEIT = "widget_pref_use_fahrenheit"
private const val KEY_PREF_USE_MPH = "widget_pref_use_mph"
private const val KEY_PREF_MIN_ALERT_LEVEL = "widget_pref_min_alert_level"
private const val KEY_BG_USAGE_CONFIG = "background_usage_config_json"
private const val KEY_BG_ACTIVE_SEVERE_ALERT = "background_active_severe_alert"
private const val KEY_BG_LAST_WIDGET_SYNC_MS = "background_last_widget_sync_ms"
private const val KEY_BG_RUN_HISTORY = "background_run_history_json"
private const val KEY_SHOW_HELP_ICONS = "show_help_icons_enabled"
private const val KEY_OLED_TRUE_BLACK = "oled_true_black_enabled"
private const val KEY_ENCRYPTED_MESH_ENABLED = "encrypted_weather_mesh_enabled"
private const val KEY_LAST_MESH_REPORT_REF = "encrypted_mesh_last_report_ref"
private const val KEY_MESH_SHARING_CONFIG = "mesh_sharing_config_json"
private const val KEY_ONBOARDING_COMPLETED = "privacy_mesh_onboarding_completed"
private const val KEY_ACKNOWLEDGED_ALERTS = "acknowledged_alerts_json"
private const val KEY_SMART_CARD_VISIBILITY = "smart_card_visibility_json"
private const val KEY_COMMUNITY_NETWORKS_ENABLED = "community_networks_enabled_json"
private const val KEY_ALERT_SCHEDULE_CONFIG = "alert_schedule_config_json"
private const val KEY_LAST_BRIEFING_DAY_KEY = "last_morning_briefing_day_key"

/**
 * Stores strictly non-personal device-local app tuning:
 * - Numeric station consensus weights & preferred forecast model source
 * - Local alert notification opt-in, smart alert threshold rules & forecast summary tone
 * - Customizable Forecast card layout order & visibility
 * - Default home city ID & saved-city display ordering
 * - Personal weather check-in observations & home screen widget snapshot
 */
class LocalTuningStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadWeights(): StationWeightConfig {
        return StationWeightConfig(
            metarWeight = prefs.getFloat(KEY_METAR_WEIGHT, 1.6f).toDouble().coerceIn(0.0, 3.0),
            ecmwfWeight = prefs.getFloat(KEY_ECMWF_WEIGHT, 1.0f).toDouble().coerceIn(0.0, 3.0),
            gfsWeight = prefs.getFloat(KEY_GFS_WEIGHT, 1.0f).toDouble().coerceIn(0.0, 3.0),
            iconWeight = prefs.getFloat(KEY_ICON_WEIGHT, 1.0f).toDouble().coerceIn(0.0, 3.0),
            communityWeight = prefs.getFloat(KEY_COMMUNITY_WEIGHT, 0.85f).toDouble().coerceIn(0.0, 3.0)
        )
    }

    fun saveWeights(config: StationWeightConfig) {
        prefs.edit()
            .putFloat(KEY_METAR_WEIGHT, config.metarWeight.coerceIn(0.0, 3.0).toFloat())
            .putFloat(KEY_ECMWF_WEIGHT, config.ecmwfWeight.coerceIn(0.0, 3.0).toFloat())
            .putFloat(KEY_GFS_WEIGHT, config.gfsWeight.coerceIn(0.0, 3.0).toFloat())
            .putFloat(KEY_ICON_WEIGHT, config.iconWeight.coerceIn(0.0, 3.0).toFloat())
            .putFloat(KEY_COMMUNITY_WEIGHT, config.communityWeight.coerceIn(0.0, 3.0).toFloat())
            .apply()
    }

    fun loadEnabledCommunityNetworks(): Set<CommunityNetworkId> {
        val raw = prefs.getString(KEY_COMMUNITY_NETWORKS_ENABLED, null)
            ?: return CommunityNetworkId.defaultEnabledSet
        return try {
            val arr = JSONArray(raw)
            val result = mutableSetOf<CommunityNetworkId>()
            for (i in 0 until arr.length()) {
                val idName = arr.optString(i, "")
                CommunityNetworkId.entries.firstOrNull { it.name == idName }?.let { result.add(it) }
            }
            result
        } catch (_: Exception) {
            CommunityNetworkId.defaultEnabledSet
        }
    }

    fun saveEnabledCommunityNetworks(enabled: Set<CommunityNetworkId>) {
        val arr = JSONArray()
        enabled.forEach { arr.put(it.name) }
        prefs.edit().putString(KEY_COMMUNITY_NETWORKS_ENABLED, arr.toString()).apply()
    }

    fun loadAlertScheduleConfig(): AlertScheduleConfig {
        val raw = prefs.getString(KEY_ALERT_SCHEDULE_CONFIG, null) ?: return AlertScheduleConfig()
        return try {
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
        } catch (_: Exception) {
            AlertScheduleConfig()
        }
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
        prefs.edit().putString(KEY_ALERT_SCHEDULE_CONFIG, obj.toString()).apply()
    }

    fun loadLastBriefingDayKey(): String =
        prefs.getString(KEY_LAST_BRIEFING_DAY_KEY, "").orEmpty()

    fun saveLastBriefingDayKey(dayKey: String) {
        prefs.edit().putString(KEY_LAST_BRIEFING_DAY_KEY, dayKey.take(16)).apply()
    }

    fun isLocalNotificationsEnabled(): Boolean {
        return prefs.getBoolean(KEY_LOCAL_NOTIFICATIONS, true)
    }

    fun setLocalNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_NOTIFICATIONS, enabled).apply()
    }

    fun isShowHelpIconsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SHOW_HELP_ICONS, true)
    }

    fun setShowHelpIconsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HELP_ICONS, enabled).apply()
    }

    fun isOledTrueBlackEnabled(): Boolean {
        return prefs.getBoolean(KEY_OLED_TRUE_BLACK, false)
    }

    fun setOledTrueBlackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OLED_TRUE_BLACK, enabled).apply()
    }

    fun isOnboardingCompleted(): Boolean {
        return prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    /** Wipes all locally stored tuning, reports, and cached preferences. */
    fun clearAll() {
        prefs.edit().clear().apply()
    }

    /** Zero-PII alertId -> SHA-256 content fingerprint map for acknowledged severe weather alerts. */
    fun loadAcknowledgedAlerts(): Map<String, String> {
        val raw = prefs.getString(KEY_ACKNOWLEDGED_ALERTS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val fp = obj.optString(key, "")
                    if (key.isNotBlank() && fp.length in 12..64) {
                        put(key, fp)
                    }
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveAcknowledgedAlerts(map: Map<String, String>) {
        val obj = JSONObject()
        map.entries.toList().takeLast(80).forEach { (id, fp) ->
            if (id.isNotBlank() && fp.isNotBlank()) {
                obj.put(id.take(160), fp.take(64))
            }
        }
        prefs.edit().putString(KEY_ACKNOWLEDGED_ALERTS, obj.toString()).apply()
    }

    /** Strictly opt-in (default false): shares zero-PII AES-256-GCM regional weather reports. */
    fun isEncryptedMeshEnabled(): Boolean {
        return prefs.getBoolean(KEY_ENCRYPTED_MESH_ENABLED, false)
    }

    fun setEncryptedMeshEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENCRYPTED_MESH_ENABLED, enabled).apply()
    }

    fun loadLastMeshReportRef(): Pair<String, String>? {
        val raw = prefs.getString(KEY_LAST_MESH_REPORT_REF, null) ?: return null
        val parts = raw.split("|")
        return if (parts.size == 2 && parts[0].length == 64 && parts[1].isNotBlank()) {
            parts[0] to parts[1]
        } else {
            null
        }
    }

    fun saveLastMeshReportRef(ref: Pair<String, String>?) {
        if (ref == null) {
            prefs.edit().remove(KEY_LAST_MESH_REPORT_REF).apply()
        } else {
            prefs.edit().putString(KEY_LAST_MESH_REPORT_REF, "${ref.first}|${ref.second}").apply()
        }
    }

    fun loadMeshSharingConfig(): MeshSharingConfig {
        val raw = prefs.getString(KEY_MESH_SHARING_CONFIG, null) ?: return MeshSharingConfig()
        return try {
            val obj = JSONObject(raw)
            val precision = MeshZonePrecision.entries.firstOrNull {
                it.name == obj.optString("zonePrecision")
            } ?: MeshZonePrecision.KM_11
            val fuzz = MeshTimeFuzzing.entries.firstOrNull {
                it.name == obj.optString("timeFuzzing")
            } ?: MeshTimeFuzzing.MIN_5
            val lifetime = MeshReportLifetime.entries.firstOrNull {
                it.name == obj.optString("reportLifetime")
            } ?: MeshReportLifetime.HOURS_3
            MeshSharingConfig(
                zonePrecision = precision,
                timeFuzzing = fuzz,
                reportLifetime = lifetime,
                shareTempFeel = obj.optBoolean("shareTempFeel", true),
                shareWindEstimate = obj.optBoolean("shareWindEstimate", false),
                shareVisibilityEstimate = obj.optBoolean("shareVisibilityEstimate", false),
                openRelayEnabled = obj.optBoolean("openRelayEnabled", true),
                openRelayBaseUrl = obj.optString("openRelayBaseUrl", MeshSharingConfig.DEFAULT_OPEN_RELAY_URL),
                reticulumLanEnabled = obj.optBoolean("reticulumLanEnabled", true),
                reticulumTcpEnabled = obj.optBoolean("reticulumTcpEnabled", false),
                reticulumTcpHost = obj.optString("reticulumTcpHost", ""),
                reticulumTcpPort = obj.optInt("reticulumTcpPort", MeshSharingConfig.DEFAULT_RETICULUM_TCP_PORT),
                meshtasticTcpEnabled = obj.optBoolean("meshtasticTcpEnabled", false),
                meshtasticTcpHost = obj.optString("meshtasticTcpHost", ""),
                meshtasticTcpPort = obj.optInt("meshtasticTcpPort", MeshSharingConfig.DEFAULT_MESHTASTIC_TCP_PORT),
                googleCloudRelayEnabled = obj.optBoolean("googleCloudRelayEnabled", false)
            ).normalized()
        } catch (_: Exception) {
            MeshSharingConfig()
        }
    }

    fun saveMeshSharingConfig(config: MeshSharingConfig) {
        val safe = config.normalized()
        val obj = JSONObject()
            .put("zonePrecision", safe.zonePrecision.name)
            .put("timeFuzzing", safe.timeFuzzing.name)
            .put("reportLifetime", safe.reportLifetime.name)
            .put("shareTempFeel", safe.shareTempFeel)
            .put("shareWindEstimate", safe.shareWindEstimate)
            .put("shareVisibilityEstimate", safe.shareVisibilityEstimate)
            .put("openRelayEnabled", safe.openRelayEnabled)
            .put("openRelayBaseUrl", safe.openRelayBaseUrl)
            .put("reticulumLanEnabled", safe.reticulumLanEnabled)
            .put("reticulumTcpEnabled", safe.reticulumTcpEnabled)
            .put("reticulumTcpHost", safe.reticulumTcpHost)
            .put("reticulumTcpPort", safe.reticulumTcpPort)
            .put("meshtasticTcpEnabled", safe.meshtasticTcpEnabled)
            .put("meshtasticTcpHost", safe.meshtasticTcpHost)
            .put("meshtasticTcpPort", safe.meshtasticTcpPort)
            .put("googleCloudRelayEnabled", safe.googleCloudRelayEnabled)
        prefs.edit().putString(KEY_MESH_SHARING_CONFIG, obj.toString()).apply()
    }

    fun loadHomeLocationId(): String? {
        return prefs.getString(KEY_HOME_LOCATION_ID, null)?.takeIf { it.isNotBlank() }
    }

    fun saveHomeLocationId(locationId: String?) {
        prefs.edit().putString(KEY_HOME_LOCATION_ID, locationId.orEmpty()).apply()
    }

    fun loadLocationOrder(): List<String> {
        val raw = prefs.getString(KEY_SAVED_LOCATION_ORDER, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i)
                    if (id.isNotBlank()) add(id)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveLocationOrder(ids: List<String>) {
        val arr = JSONArray()
        ids.distinct().take(40).forEach { arr.put(it) }
        prefs.edit().putString(KEY_SAVED_LOCATION_ORDER, arr.toString()).apply()
    }

    fun loadForecastSource(): ForecastSource {
        val raw = prefs.getString(KEY_FORECAST_SOURCE, ForecastSource.AUTO_CONSENSUS.name)
        return ForecastSource.entries.firstOrNull { it.name == raw } ?: ForecastSource.AUTO_CONSENSUS
    }

    fun saveForecastSource(source: ForecastSource) {
        prefs.edit().putString(KEY_FORECAST_SOURCE, source.name).apply()
    }

    fun loadSummaryTone(): SummaryTone {
        val raw = prefs.getString(KEY_SUMMARY_TONE, SummaryTone.FRIENDLY.name)
        return SummaryTone.entries.firstOrNull { it.name == raw } ?: SummaryTone.FRIENDLY
    }

    fun saveSummaryTone(tone: SummaryTone) {
        prefs.edit().putString(KEY_SUMMARY_TONE, tone.name).apply()
    }

    fun loadForecastLayoutConfig(): ForecastLayoutConfig {
        val orderRaw = prefs.getString(KEY_LAYOUT_ORDER, null)
        val hiddenRaw = prefs.getString(KEY_LAYOUT_HIDDEN, null)
        if (orderRaw.isNullOrBlank() && hiddenRaw.isNullOrBlank()) {
            return ForecastLayoutConfig.forPreset(ForecastLayoutPreset.PIXEL_CLEAN).normalized()
        }
        val order = try {
            if (orderRaw.isNullOrBlank()) {
                ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_ORDER
            } else {
                val arr = JSONArray(orderRaw)
                buildList {
                    for (i in 0 until arr.length()) {
                        when (val name = arr.optString(i)) {
                            "PRECIP_CONSENSUS" -> {
                                add(ForecastCardId.PRECIP_TILE)
                                add(ForecastCardId.CONSENSUS_TILE)
                            }
                            "BENTO_METRICS" -> {
                                add(ForecastCardId.WIND_TILE)
                                add(ForecastCardId.SUN_MOON_TILE)
                                add(ForecastCardId.UV_TILE)
                                add(ForecastCardId.AIR_QUALITY_TILE)
                                add(ForecastCardId.VISIBILITY_TILE)
                                add(ForecastCardId.HUMIDITY_TILE)
                                add(ForecastCardId.PRESSURE_TILE)
                                add(ForecastCardId.CLOUD_GUSTS_TILE)
                                add(ForecastCardId.POLLEN_CARD)
                            }
                            else -> ForecastCardId.entries.firstOrNull { it.name == name }?.let { add(it) }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_ORDER
        }
        val hidden = try {
            if (hiddenRaw.isNullOrBlank()) {
                ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_HIDDEN
            } else {
                val arr = JSONArray(hiddenRaw)
                buildSet {
                    for (i in 0 until arr.length()) {
                        when (val name = arr.optString(i)) {
                            "PRECIP_CONSENSUS" -> {
                                add(ForecastCardId.PRECIP_TILE)
                                add(ForecastCardId.CONSENSUS_TILE)
                            }
                            "BENTO_METRICS" -> {
                                add(ForecastCardId.WIND_TILE)
                                add(ForecastCardId.SUN_MOON_TILE)
                                add(ForecastCardId.UV_TILE)
                                add(ForecastCardId.AIR_QUALITY_TILE)
                                add(ForecastCardId.VISIBILITY_TILE)
                                add(ForecastCardId.HUMIDITY_TILE)
                                add(ForecastCardId.PRESSURE_TILE)
                                add(ForecastCardId.CLOUD_GUSTS_TILE)
                                add(ForecastCardId.POLLEN_CARD)
                            }
                            else -> ForecastCardId.entries.firstOrNull { it.name == name }?.let { add(it) }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_HIDDEN
        }
        val bentoOrderRaw = prefs.getString(KEY_BENTO_ORDER, null)
        val bentoHiddenRaw = prefs.getString(KEY_BENTO_HIDDEN, null)
        val bentoOrder = try {
            if (bentoOrderRaw.isNullOrBlank()) {
                BentoTileId.entries.toList()
            } else {
                val arr = JSONArray(bentoOrderRaw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val name = arr.optString(i)
                        BentoTileId.entries.firstOrNull { it.name == name }?.let { add(it) }
                    }
                }
            }
        } catch (_: Exception) {
            BentoTileId.entries.toList()
        }
        val bentoHidden = try {
            if (bentoHiddenRaw.isNullOrBlank()) {
                emptySet()
            } else {
                val arr = JSONArray(bentoHiddenRaw)
                buildSet {
                    for (i in 0 until arr.length()) {
                        val name = arr.optString(i)
                        BentoTileId.entries.firstOrNull { it.name == name }?.let { add(it) }
                    }
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
        val cardOptionsRaw = prefs.getString(KEY_CARD_OPTIONS, null)
        val cardOptions = parseCardOptionsJson(cardOptionsRaw)
        return ForecastLayoutConfig(
            order = order,
            hidden = hidden,
            bentoOrder = bentoOrder,
            hiddenBentoTiles = bentoHidden,
            cardOptions = cardOptions
        ).normalized()
    }

    fun saveForecastLayoutConfig(config: ForecastLayoutConfig) {
        val normalized = config.normalized()
        val orderArr = JSONArray().apply { normalized.order.forEach { put(it.name) } }
        val hiddenArr = JSONArray().apply { normalized.hidden.forEach { put(it.name) } }
        val bentoOrderArr = JSONArray().apply { normalized.bentoOrder.forEach { put(it.name) } }
        val bentoHiddenArr = JSONArray().apply { normalized.hiddenBentoTiles.forEach { put(it.name) } }
        val cardOptionsJson = encodeCardOptionsJson(normalized.cardOptions)
        prefs.edit()
            .putString(KEY_LAYOUT_ORDER, orderArr.toString())
            .putString(KEY_LAYOUT_HIDDEN, hiddenArr.toString())
            .putString(KEY_BENTO_ORDER, bentoOrderArr.toString())
            .putString(KEY_BENTO_HIDDEN, bentoHiddenArr.toString())
            .putString(KEY_CARD_OPTIONS, cardOptionsJson)
            .apply()
    }

    companion object {
        fun encodeCardOptionsJson(options: Map<ForecastCardId, ForecastCardOptions>): String {
            val root = JSONObject()
            options.forEach { (id, rawOpts) ->
                val opts = rawOpts.normalized(id)
                if (!opts.isDefault()) {
                    val item = JSONObject()
                        .put("compact", opts.compact)
                        .put("showDetails", opts.showDetails)
                        .put("itemLimit", opts.itemLimit)
                        .put("accent", opts.accentStyle.name)
                        .put("label", opts.customLabel)
                    root.put(id.name, item)
                }
            }
            return root.toString()
        }

        fun parseCardOptionsJson(raw: String?): Map<ForecastCardId, ForecastCardOptions> {
            if (raw.isNullOrBlank()) return emptyMap()
            return try {
                val root = JSONObject(raw)
                buildMap {
                    val keys = root.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val id = ForecastCardId.entries.firstOrNull { it.name == key } ?: continue
                        val obj = root.optJSONObject(key) ?: continue
                        val accentName = obj.optString("accent", CardAccentStyle.DEFAULT.name)
                        val accent = CardAccentStyle.entries.firstOrNull { it.name == accentName }
                            ?: CardAccentStyle.DEFAULT
                        val parsed = ForecastCardOptions(
                            compact = obj.optBoolean("compact", false),
                            showDetails = obj.optBoolean("showDetails", true),
                            itemLimit = obj.optInt("itemLimit", 0),
                            accentStyle = accent,
                            customLabel = obj.optString("label", "")
                        ).normalized(id)
                        if (!parsed.isDefault()) {
                            put(id, parsed)
                        }
                    }
                }
            } catch (_: Exception) {
                emptyMap()
            }
        }

        fun encodeSmartCardVisibilityJson(config: SmartCardVisibilityConfig): String {
            val norm = config.normalized()
            val modesObj = JSONObject()
            norm.modes.forEach { (id, mode) -> modesObj.put(id.name, mode.name) }
            val t = norm.thresholds
            val thresholdsObj = JSONObject()
                .put("rainChance", t.rainChancePercent)
                .put("windMph", t.windMph)
                .put("gustMph", t.gustMph)
                .put("uvIndex", t.uvIndex)
                .put("aqi", t.aqiThreshold)
                .put("visibilityMi", t.visibilityMiles)
                .put("humidity", t.humidityPercent)
                .put("cloudCover", t.cloudCoverPercent)
                .put("pressureDelta", t.pressureDeviationHpa)
                .put("pollenLevel", t.pollenLevel)
                .put("skyLabsScore", t.skyLabsScore)
            return JSONObject()
                .put("masterEnabled", norm.masterEnabled)
                .put("modes", modesObj)
                .put("thresholds", thresholdsObj)
                .toString()
        }

        fun parseSmartCardVisibilityJson(raw: String?): SmartCardVisibilityConfig {
            if (raw.isNullOrBlank()) return SmartCardVisibilityConfig()
            return try {
                val root = JSONObject(raw)
                val masterEnabled = root.optBoolean("masterEnabled", true)
                val modesObj = root.optJSONObject("modes")
                val parsedModes = buildMap {
                    putAll(SmartCardVisibilityConfig.DEFAULT_BALANCED_MODES)
                    if (modesObj != null) {
                        val keys = modesObj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val cardId = ForecastCardId.entries.firstOrNull { it.name == key } ?: continue
                            if (cardId !in SmartCardVisibilityConfig.SMART_ELIGIBLE_CARDS) continue
                            val modeName = modesObj.optString(key, CardVisibilityMode.ALWAYS.name)
                            val mode = CardVisibilityMode.entries.firstOrNull { it.name == modeName } ?: continue
                            put(cardId, mode)
                        }
                    }
                }
                val tObj = root.optJSONObject("thresholds")
                val defaults = SmartCardThresholds()
                val thresholds = if (tObj != null) {
                    SmartCardThresholds(
                        rainChancePercent = tObj.optInt("rainChance", defaults.rainChancePercent),
                        windMph = tObj.optInt("windMph", defaults.windMph),
                        gustMph = tObj.optInt("gustMph", defaults.gustMph),
                        uvIndex = tObj.optInt("uvIndex", defaults.uvIndex),
                        aqiThreshold = tObj.optInt("aqi", defaults.aqiThreshold),
                        visibilityMiles = tObj.optInt("visibilityMi", defaults.visibilityMiles),
                        humidityPercent = tObj.optInt("humidity", defaults.humidityPercent),
                        cloudCoverPercent = tObj.optInt("cloudCover", defaults.cloudCoverPercent),
                        pressureDeviationHpa = tObj.optInt("pressureDelta", defaults.pressureDeviationHpa),
                        pollenLevel = tObj.optInt("pollenLevel", defaults.pollenLevel),
                        skyLabsScore = tObj.optInt("skyLabsScore", defaults.skyLabsScore)
                    )
                } else defaults
                SmartCardVisibilityConfig(
                    masterEnabled = masterEnabled,
                    modes = parsedModes,
                    thresholds = thresholds
                ).normalized()
            } catch (_: Exception) {
                SmartCardVisibilityConfig()
            }
        }
    }

    fun loadSmartCardVisibilityConfig(): SmartCardVisibilityConfig =
        parseSmartCardVisibilityJson(prefs.getString(KEY_SMART_CARD_VISIBILITY, null))

    fun saveSmartCardVisibilityConfig(config: SmartCardVisibilityConfig) {
        prefs.edit()
            .putString(KEY_SMART_CARD_VISIBILITY, encodeSmartCardVisibilityJson(config))
            .apply()
    }

    fun loadSmartAlertRules(): SmartAlertRules {
        val raw = prefs.getString(KEY_SMART_ALERT_RULES, null) ?: return SmartAlertRules()
        return try {
            val obj = JSONObject(raw)
            SmartAlertRules(
                rainStartingSoon = obj.optBoolean("rainSoon", true),
                highUvEnabled = obj.optBoolean("uvOn", true),
                highUvThreshold = obj.optInt("uvMin", 7).coerceIn(5, 10),
                freezeAlertEnabled = obj.optBoolean("freezeOn", true),
                highWindEnabled = obj.optBoolean("windOn", false),
                highWindMphThreshold = obj.optInt("windMph", 25).coerceIn(15, 55),
                greatSunsetEnabled = obj.optBoolean("sunsetOn", true),
                rainbowAlertEnabled = obj.optBoolean("rainbowOn", true)
            )
        } catch (_: Exception) {
            SmartAlertRules()
        }
    }

    fun saveSmartAlertRules(rules: SmartAlertRules) {
        val obj = JSONObject()
            .put("rainSoon", rules.rainStartingSoon)
            .put("uvOn", rules.highUvEnabled)
            .put("uvMin", rules.highUvThreshold.coerceIn(5, 10))
            .put("freezeOn", rules.freezeAlertEnabled)
            .put("windOn", rules.highWindEnabled)
            .put("windMph", rules.highWindMphThreshold.coerceIn(15, 55))
            .put("sunsetOn", rules.greatSunsetEnabled)
            .put("rainbowOn", rules.rainbowAlertEnabled)
        prefs.edit().putString(KEY_SMART_ALERT_RULES, obj.toString()).apply()
    }

    fun loadWidgetSnapshot(): WidgetWeatherSnapshot? {
        val raw = prefs.getString(KEY_WIDGET_SNAPSHOT, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val loc = obj.optString("loc", "").take(28)
            val temp = obj.optString("temp", "").take(10)
            if (loc.isBlank() || temp.isBlank()) return null

            val hourlyArr = obj.optJSONArray("hourly")
            val hourlySlots = buildList {
                if (hourlyArr != null) {
                    for (i in 0 until minOf(5, hourlyArr.length())) {
                        val h = hourlyArr.optJSONObject(i) ?: continue
                        add(
                            WidgetHourlySlot(
                                timeLabel = h.optString("t", "").take(6),
                                tempDisplay = h.optString("v", "--°").take(8),
                                precipBadge = h.optString("p", "0%").take(6)
                            )
                        )
                    }
                }
            }

            val dailyArr = obj.optJSONArray("daily")
            val dailySlots = buildList {
                if (dailyArr != null) {
                    for (i in 0 until minOf(4, dailyArr.length())) {
                        val d = dailyArr.optJSONObject(i) ?: continue
                        add(
                            WidgetDailySlot(
                                dayLabel = d.optString("d", "").take(6),
                                highDisplay = d.optString("hi", "--°").take(8),
                                lowDisplay = d.optString("lo", "--°").take(8),
                                precipBadge = d.optString("p", "0%").take(6)
                            )
                        )
                    }
                }
            }

            WidgetWeatherSnapshot(
                locationName = loc,
                tempDisplay = temp,
                conditionTitle = obj.optString("cond", "SkyPulse").take(32),
                highLowDisplay = obj.optString("hl", "").take(24),
                rainSummaryLine = obj.optString("rain", "").take(54),
                updatedLabel = obj.optString("updated", "Updated now").take(24),
                feelsLikeDisplay = obj.optString("feels", "").take(20),
                windDisplay = obj.optString("wind", "").take(24),
                humidityDisplay = obj.optString("hum", "").take(10),
                uvDisplay = obj.optString("uv", "").take(8),
                aqiDisplay = obj.optString("aqi", "").take(8),
                pressureDisplay = obj.optString("pres", "").take(16),
                activeAlertCount = obj.optInt("alertCount", 0).coerceAtLeast(0),
                topAlertBadge = obj.optString("alertBadge", "").take(16),
                topAlertTitle = obj.optString("alertTitle", "").take(48),
                topAlertDetail = obj.optString("alertDetail", "").take(96),
                hourlySlots = hourlySlots,
                dailySlots = dailySlots,
                stationCount = obj.optInt("stationCount", 0).coerceAtLeast(0),
                communityStationCount = obj.optInt("communityCount", 0).coerceAtLeast(0),
                consensusPercent = obj.optInt("consensusPct", 0).coerceIn(0, 100)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveWidgetSnapshot(snapshot: WidgetWeatherSnapshot) {
        val hourlyArr = JSONArray()
        snapshot.hourlySlots.take(5).forEach { slot ->
            hourlyArr.put(
                JSONObject()
                    .put("t", slot.timeLabel.take(6))
                    .put("v", slot.tempDisplay.take(8))
                    .put("p", slot.precipBadge.take(6))
            )
        }
        val dailyArr = JSONArray()
        snapshot.dailySlots.take(4).forEach { slot ->
            dailyArr.put(
                JSONObject()
                    .put("d", slot.dayLabel.take(6))
                    .put("hi", slot.highDisplay.take(8))
                    .put("lo", slot.lowDisplay.take(8))
                    .put("p", slot.precipBadge.take(6))
            )
        }
        val obj = JSONObject()
            .put("loc", snapshot.locationName.take(28))
            .put("temp", snapshot.tempDisplay.take(10))
            .put("cond", snapshot.conditionTitle.take(32))
            .put("hl", snapshot.highLowDisplay.take(24))
            .put("rain", snapshot.rainSummaryLine.take(54))
            .put("updated", snapshot.updatedLabel.take(24))
            .put("feels", snapshot.feelsLikeDisplay.take(20))
            .put("wind", snapshot.windDisplay.take(24))
            .put("hum", snapshot.humidityDisplay.take(10))
            .put("uv", snapshot.uvDisplay.take(8))
            .put("aqi", snapshot.aqiDisplay.take(8))
            .put("pres", snapshot.pressureDisplay.take(16))
            .put("alertCount", snapshot.activeAlertCount)
            .put("alertBadge", snapshot.topAlertBadge.take(16))
            .put("alertTitle", snapshot.topAlertTitle.take(48))
            .put("alertDetail", snapshot.topAlertDetail.take(96))
            .put("stationCount", snapshot.stationCount.coerceAtLeast(0))
            .put("communityCount", snapshot.communityStationCount.coerceAtLeast(0))
            .put("consensusPct", snapshot.consensusPercent.coerceIn(0, 100))
            .put("hourly", hourlyArr)
            .put("daily", dailyArr)
        prefs.edit().putString(KEY_WIDGET_SNAPSHOT, obj.toString()).apply()
    }

    fun loadAiFeatureConfig(): AiFeatureConfig {
        val raw = prefs.getString(KEY_AI_FEATURE_CONFIG, null) ?: return AiFeatureConfig()
        return try {
            val obj = JSONObject(raw)
            val modeName = obj.optString("provider", AiProviderMode.OFF.name)
            val provider = AiProviderMode.entries.firstOrNull { it.name == modeName } ?: AiProviderMode.OFF
            AiFeatureConfig(
                providerMode = provider,
                dailySummaryEnabled = obj.optBoolean("dailySummary", false),
                copilotChatEnabled = obj.optBoolean("copilotChat", false),
                voiceCommandsEnabled = obj.optBoolean("voiceCommands", false),
                radarAiAnalysisEnabled = obj.optBoolean("radarAi", false),
                liveStormSearchEnabled = obj.optBoolean("liveStormSearch", false),
                customBaseUrl = obj.optString("customBaseUrl", "https://api.openai.com/v1").take(250),
                customModelName = obj.optString("customModel", "gpt-4o-mini").take(120)
            )
        } catch (_: Exception) {
            AiFeatureConfig()
        }
    }

    fun saveAiFeatureConfig(config: AiFeatureConfig) {
        val obj = JSONObject()
            .put("provider", config.providerMode.name)
            .put("dailySummary", config.dailySummaryEnabled)
            .put("copilotChat", config.copilotChatEnabled)
            .put("voiceCommands", config.voiceCommandsEnabled)
            .put("radarAi", config.radarAiAnalysisEnabled)
            .put("liveStormSearch", config.liveStormSearchEnabled)
            .put("customBaseUrl", config.customBaseUrl.trim().take(250))
            .put("customModel", config.customModelName.trim().take(120))
        prefs.edit().putString(KEY_AI_FEATURE_CONFIG, obj.toString()).apply()
    }

    fun loadGroundTruthReports(): Map<String, GroundTruthReport> {
        val raw = prefs.getString(KEY_GROUND_TRUTH_REPORTS, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, GroundTruthReport>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val condition = obj.optString("condition", "").take(40)
                val delta = obj.optString("delta", "").take(40)
                val ts = obj.optLong("ts", 0L)
                val lat = obj.optDouble("lat", 0.0).takeUnless { it.isNaN() } ?: 0.0
                val lon = obj.optDouble("lon", 0.0).takeUnless { it.isNaN() } ?: 0.0
                if (condition.isNotBlank() && ts > 0L) {
                    val wind = obj.optString("wind", "").takeIf { it.isNotBlank() }?.take(24)
                    val vis = obj.optString("vis", "").takeIf { it.isNotBlank() }?.take(24)
                    result[key] = GroundTruthReport(
                        locationKey = key,
                        conditionLabel = condition,
                        tempFeelDelta = delta,
                        recordedAtMillis = ts,
                        latitude = lat,
                        longitude = lon,
                        windEstimate = wind,
                        visibilityEstimate = vis
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveGroundTruthReports(reports: Map<String, GroundTruthReport>) {
        val root = JSONObject()
        reports.entries.take(25).forEach { (key, report) ->
            val coarseLat = kotlin.math.round(report.latitude * 1000.0) / 1000.0
            val coarseLon = kotlin.math.round(report.longitude * 1000.0) / 1000.0
            val obj = JSONObject()
                .put("condition", report.conditionLabel.take(40))
                .put("delta", report.tempFeelDelta.take(40))
                .put("ts", report.recordedAtMillis)
                .put("lat", coarseLat)
                .put("lon", coarseLon)
            report.windEstimate?.takeIf { it.isNotBlank() }?.let { obj.put("wind", it.take(24)) }
            report.visibilityEstimate?.takeIf { it.isNotBlank() }?.let { obj.put("vis", it.take(24)) }
            root.put(key, obj)
        }
        prefs.edit().putString(KEY_GROUND_TRUTH_REPORTS, root.toString()).apply()
    }

    fun loadRadarAlertAudioConfig(): RadarStormAlertAudioConfig {
        val raw = prefs.getString(KEY_RADAR_ALERT_AUDIO_CONFIG, null) ?: return RadarStormAlertAudioConfig()
        return try {
            val obj = JSONObject(raw)
            val tone = StormAudioToneProfile.entries.firstOrNull {
                it.name == obj.optString("tone")
            } ?: StormAudioToneProfile.NOAA_SAME_ALERT
            val vibration = StormVibrationPattern.entries.firstOrNull {
                it.name == obj.optString("vibration")
            } ?: StormVibrationPattern.TORNADO_PULSE
            val minSev = RadarAlertMinSeverity.entries.firstOrNull {
                it.name == obj.optString("minSeverity")
            } ?: RadarAlertMinSeverity.SEVERE
            RadarStormAlertAudioConfig(
                radarLoopAlertsEnabled = obj.optBoolean("enabled", true),
                audioEnabled = obj.optBoolean("audioOn", true),
                vibrationEnabled = obj.optBoolean("vibOn", true),
                audioTone = tone,
                vibrationPattern = vibration,
                autoEscalateTornado = obj.optBoolean("autoEscalate", true),
                minSeverity = minSev,
                volumePercent = obj.optInt("volume", 80).coerceIn(20, 100)
            ).normalized()
        } catch (_: Exception) {
            RadarStormAlertAudioConfig()
        }
    }

    fun saveRadarAlertAudioConfig(config: RadarStormAlertAudioConfig) {
        val safe = config.normalized()
        val obj = JSONObject()
            .put("enabled", safe.radarLoopAlertsEnabled)
            .put("audioOn", safe.audioEnabled)
            .put("vibOn", safe.vibrationEnabled)
            .put("tone", safe.audioTone.name)
            .put("vibration", safe.vibrationPattern.name)
            .put("autoEscalate", safe.autoEscalateTornado)
            .put("minSeverity", safe.minSeverity.name)
            .put("volume", safe.volumePercent)
        prefs.edit().putString(KEY_RADAR_ALERT_AUDIO_CONFIG, obj.toString()).apply()
    }

    fun loadPersonalStationConfig(): PersonalStationConfig {
        val raw = prefs.getString(KEY_PWS_CONFIG, null) ?: return PersonalStationConfig()
        return try {
            val obj = JSONObject(raw)
            val provider = PersonalStationProvider.entries.firstOrNull {
                it.name == obj.optString("provider")
            } ?: PersonalStationProvider.WEATHER_UNDERGROUND
            PersonalStationConfig(
                enabled = obj.optBoolean("enabled", false),
                provider = provider,
                nickname = obj.optString("nickname", "").take(48),
                stationId = obj.optString("stationId", "").take(40),
                macAddress = obj.optString("macAddress", "").take(24),
                customEndpointUrl = obj.optString("customUrl", "").take(250),
                useInConsensus = obj.optBoolean("useInConsensus", true)
            )
        } catch (_: Exception) {
            PersonalStationConfig()
        }
    }

    fun savePersonalStationConfig(config: PersonalStationConfig) {
        val obj = JSONObject()
            .put("enabled", config.enabled)
            .put("provider", config.provider.name)
            .put("nickname", config.nickname.trim().take(48))
            .put("stationId", config.stationId.trim().take(40))
            .put("macAddress", config.macAddress.trim().take(24))
            .put("customUrl", config.customEndpointUrl.trim().take(250))
            .put("useInConsensus", config.useInConsensus)
        prefs.edit().putString(KEY_PWS_CONFIG, obj.toString()).apply()
    }

    fun clearPersonalStationConfig() {
        prefs.edit().remove(KEY_PWS_CONFIG).apply()
    }

    fun loadRadarPaletteConfig(): RadarColorPaletteConfig {
        val raw = prefs.getString(KEY_RADAR_PALETTE_CONFIG, null) ?: return RadarColorPaletteConfig()
        return try {
            val obj = JSONObject(raw)
            val preset = RadarPalettePreset.entries.firstOrNull {
                it.name == obj.optString("preset")
            } ?: RadarPalettePreset.CLASSIC_NWS
            val distinctPatterns = obj.optBoolean("distinctPatterns", true)
            val highContrast = obj.optBoolean("highContrast", true)
            val defaults = RadarColorPaletteConfig.forPreset(
                preset = preset,
                distinctSeverityPatterns = distinctPatterns,
                highContrastOutlines = highContrast
            )
            if (preset != RadarPalettePreset.CUSTOM) {
                defaults
            } else {
                defaults.copy(
                    radarLightArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("radarLight", defaults.radarLightArgb)
                    ),
                    radarModerateArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("radarMod", defaults.radarModerateArgb)
                    ),
                    radarHeavyArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("radarHeavy", defaults.radarHeavyArgb)
                    ),
                    radarExtremeArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("radarExtreme", defaults.radarExtremeArgb)
                    ),
                    velocityInboundArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("velIn", defaults.velocityInboundArgb)
                    ),
                    velocityOutboundArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("velOut", defaults.velocityOutboundArgb)
                    ),
                    stormTornadoArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("stormTornado", defaults.stormTornadoArgb)
                    ),
                    stormSevereArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("stormSevere", defaults.stormSevereArgb)
                    ),
                    stormConvectiveArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("stormConv", defaults.stormConvectiveArgb)
                    ),
                    stormPrecipCellArgb = RadarColorPaletteConfig.sanitizeOpaqueArgb(
                        obj.optLong("stormPrecip", defaults.stormPrecipCellArgb)
                    )
                )
            }
        } catch (_: Exception) {
            RadarColorPaletteConfig()
        }
    }

    fun saveRadarPaletteConfig(config: RadarColorPaletteConfig) {
        val obj = JSONObject()
            .put("preset", config.preset.name)
            .put("distinctPatterns", config.distinctSeverityPatterns)
            .put("highContrast", config.highContrastOutlines)
            .put("radarLight", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.radarLightArgb))
            .put("radarMod", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.radarModerateArgb))
            .put("radarHeavy", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.radarHeavyArgb))
            .put("radarExtreme", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.radarExtremeArgb))
            .put("velIn", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.velocityInboundArgb))
            .put("velOut", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.velocityOutboundArgb))
            .put("stormTornado", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.stormTornadoArgb))
            .put("stormSevere", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.stormSevereArgb))
            .put("stormConv", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.stormConvectiveArgb))
            .put("stormPrecip", RadarColorPaletteConfig.sanitizeOpaqueArgb(config.stormPrecipCellArgb))
        prefs.edit().putString(KEY_RADAR_PALETTE_CONFIG, obj.toString()).apply()
    }

    fun loadRealTimeMonitorConfig(): RealTimeSevereMonitorConfig {
        val raw = prefs.getString(KEY_REALTIME_MONITOR_CONFIG, null) ?: return RealTimeSevereMonitorConfig()
        return try {
            val obj = JSONObject(raw)
            RealTimeSevereMonitorConfig(
                enabled = obj.optBoolean("enabled", true),
                backgroundPollingEnabled = obj.optBoolean("bgPoll", true),
                tornadoEnabled = obj.optBoolean("tornado", true),
                flashFloodEnabled = obj.optBoolean("flashFlood", true),
                highWindEnabled = obj.optBoolean("highWind", true),
                otherSevereEnabled = obj.optBoolean("otherSevere", true),
                highWindGustThresholdMph = obj.optInt("windMph", 45),
                foregroundPollMinutes = obj.optInt("fgMin", 2),
                backgroundPollMinutes = obj.optInt("bgMin", 15),
                playAudioSirenOnTornado = obj.optBoolean("tornadoSiren", true)
            ).normalized()
        } catch (_: Exception) {
            RealTimeSevereMonitorConfig()
        }
    }

    fun saveRealTimeMonitorConfig(config: RealTimeSevereMonitorConfig) {
        val safe = config.normalized()
        val obj = JSONObject()
            .put("enabled", safe.enabled)
            .put("bgPoll", safe.backgroundPollingEnabled)
            .put("tornado", safe.tornadoEnabled)
            .put("flashFlood", safe.flashFloodEnabled)
            .put("highWind", safe.highWindEnabled)
            .put("otherSevere", safe.otherSevereEnabled)
            .put("windMph", safe.highWindGustThresholdMph)
            .put("fgMin", safe.foregroundPollMinutes)
            .put("bgMin", safe.backgroundPollMinutes)
            .put("tornadoSiren", safe.playAudioSirenOnTornado)
        prefs.edit().putString(KEY_REALTIME_MONITOR_CONFIG, obj.toString()).apply()
    }

    fun saveMonitoredLocation(
        location: GeoLocation,
        useFahrenheit: Boolean,
        useMph: Boolean,
        minAlertLevel: String
    ) {
        val coarseLat = kotlin.math.round(location.latitude * 1000.0) / 1000.0
        val coarseLon = kotlin.math.round(location.longitude * 1000.0) / 1000.0
        val obj = JSONObject()
            .put("name", location.name.take(40))
            .put("region", location.region.take(40))
            .put("country", location.country.take(40))
            .put("lat", coarseLat)
            .put("lon", coarseLon)
        prefs.edit()
            .putString(KEY_MONITORED_LOCATION, obj.toString())
            .putBoolean(KEY_PREF_USE_FAHRENHEIT, useFahrenheit)
            .putBoolean(KEY_PREF_USE_MPH, useMph)
            .putString(KEY_PREF_MIN_ALERT_LEVEL, minAlertLevel)
            .apply()
    }

    fun loadMonitoredLocation(): GeoLocation? {
        val raw = prefs.getString(KEY_MONITORED_LOCATION, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val name = obj.optString("name", "")
            val lat = obj.optDouble("lat", Double.NaN)
            val lon = obj.optDouble("lon", Double.NaN)
            if (name.isBlank() || lat.isNaN() || lon.isNaN()) return null
            GeoLocation(
                name = name,
                region = obj.optString("region", ""),
                country = obj.optString("country", ""),
                latitude = lat,
                longitude = lon
            )
        } catch (_: Exception) {
            null
        }
    }

    fun loadBackgroundUseFahrenheit(): Boolean = prefs.getBoolean(KEY_PREF_USE_FAHRENHEIT, true)
    fun loadBackgroundUseMph(): Boolean = prefs.getBoolean(KEY_PREF_USE_MPH, true)
    fun loadBackgroundMinAlertLevel(): String = prefs.getString(KEY_PREF_MIN_ALERT_LEVEL, "MODERATE") ?: "MODERATE"

    fun loadLastRealtimeScanMillis(): Long = prefs.getLong(KEY_LAST_REALTIME_SCAN_MS, 0L)
    fun saveLastRealtimeScanMillis(ts: Long) {
        prefs.edit().putLong(KEY_LAST_REALTIME_SCAN_MS, ts).apply()
    }

    fun wasHazardKeyDispatched(key: String): Boolean {
        return loadDispatchedHazardKeys().contains(key)
    }

    fun markHazardKeyDispatched(key: String) {
        val existing = loadDispatchedHazardKeys().toMutableList()
        if (!existing.contains(key)) {
            existing.add(key)
        }
        val trimmed = existing.takeLast(60)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        prefs.edit().putString(KEY_DISPATCHED_HAZARD_KEYS, arr.toString()).apply()
    }

    private fun loadDispatchedHazardKeys(): List<String> {
        val raw = prefs.getString(KEY_DISPATCHED_HAZARD_KEYS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) add(s)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadBackgroundUsageConfig(): BackgroundUsageConfig {
        val raw = prefs.getString(KEY_BG_USAGE_CONFIG, null) ?: return BackgroundUsageConfig()
        return try {
            val obj = JSONObject(raw)
            val modeName = obj.optString("powerMode", BackgroundPowerMode.BALANCED.name)
            val mode = BackgroundPowerMode.entries.firstOrNull { it.name == modeName }
                ?: BackgroundPowerMode.BALANCED
            BackgroundUsageConfig(
                powerMode = mode,
                widgetBackgroundSyncEnabled = obj.optBoolean("widgetBackgroundSyncEnabled", true),
                widgetSyncIntervalMinutes = obj.optInt("widgetSyncIntervalMinutes", mode.defaultWidgetIntervalMinutes),
                wifiOnlyWidgetSync = obj.optBoolean("wifiOnlyWidgetSync", mode.defaultWifiOnlyWidgets),
                pauseRoutineSyncOnPowerSaver = obj.optBoolean("pauseRoutineSyncOnPowerSaver", mode.defaultPauseOnPowerSaver),
                pauseRoutineSyncOnLowBattery = obj.optBoolean("pauseRoutineSyncOnLowBattery", mode.defaultPauseOnLowBattery),
                autoBoostDuringActiveSevereAlert = obj.optBoolean("autoBoostDuringActiveSevereAlert", true),
                autoRescheduleOnBoot = obj.optBoolean("autoRescheduleOnBoot", true)
            ).normalized()
        } catch (_: Exception) {
            BackgroundUsageConfig()
        }
    }

    fun saveBackgroundUsageConfig(config: BackgroundUsageConfig) {
        val safe = config.normalized()
        val obj = JSONObject()
            .put("powerMode", safe.powerMode.name)
            .put("widgetBackgroundSyncEnabled", safe.widgetBackgroundSyncEnabled)
            .put("widgetSyncIntervalMinutes", safe.widgetSyncIntervalMinutes)
            .put("wifiOnlyWidgetSync", safe.wifiOnlyWidgetSync)
            .put("pauseRoutineSyncOnPowerSaver", safe.pauseRoutineSyncOnPowerSaver)
            .put("pauseRoutineSyncOnLowBattery", safe.pauseRoutineSyncOnLowBattery)
            .put("autoBoostDuringActiveSevereAlert", safe.autoBoostDuringActiveSevereAlert)
            .put("autoRescheduleOnBoot", safe.autoRescheduleOnBoot)
        prefs.edit().putString(KEY_BG_USAGE_CONFIG, obj.toString()).apply()
    }

    fun loadActiveSevereAlertFlag(): Boolean = prefs.getBoolean(KEY_BG_ACTIVE_SEVERE_ALERT, false)

    fun saveActiveSevereAlertFlag(active: Boolean) {
        prefs.edit().putBoolean(KEY_BG_ACTIVE_SEVERE_ALERT, active).apply()
    }

    fun loadLastWidgetBackgroundSyncMillis(): Long = prefs.getLong(KEY_BG_LAST_WIDGET_SYNC_MS, 0L)

    fun saveLastWidgetBackgroundSyncMillis(ts: Long) {
        prefs.edit().putLong(KEY_BG_LAST_WIDGET_SYNC_MS, ts).apply()
    }

    fun loadBackgroundRunHistory(): List<BackgroundRunRecord> {
        val raw = prefs.getString(KEY_BG_RUN_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val jobType = BackgroundSyncJobType.entries.firstOrNull {
                        it.name == o.optString("jobType", "")
                    } ?: BackgroundSyncJobType.SEVERE_ALERTS
                    val outcome = BackgroundSyncOutcome.entries.firstOrNull {
                        it.name == o.optString("outcome", "")
                    } ?: BackgroundSyncOutcome.SUCCESS
                    add(
                        BackgroundRunRecord(
                            timestampMillis = o.optLong("ts", 0L),
                            jobType = jobType,
                            outcome = outcome,
                            durationMs = o.optLong("durationMs", 0L),
                            summary = o.optString("summary", ""),
                            alertsFound = o.optInt("alertsFound", 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordBackgroundRun(record: BackgroundRunRecord) {
        val existing = loadBackgroundRunHistory().toMutableList()
        existing.add(0, record)
        val trimmed = existing.take(12)
        val arr = JSONArray()
        trimmed.forEach { r ->
            arr.put(
                JSONObject()
                    .put("ts", r.timestampMillis)
                    .put("jobType", r.jobType.name)
                    .put("outcome", r.outcome.name)
                    .put("durationMs", r.durationMs)
                    .put("summary", r.summary.take(96))
                    .put("alertsFound", r.alertsFound)
            )
        }
        prefs.edit().putString(KEY_BG_RUN_HISTORY, arr.toString()).apply()
    }

    fun loadAlertHistory(): List<AlertHistoryEntry> {
        val raw = prefs.getString(KEY_ALERT_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val sev = AlertSeverity.entries.firstOrNull {
                        it.name == o.optString("sev", "")
                    } ?: AlertSeverity.MODERATE
                    add(
                        AlertHistoryEntry(
                            id = id,
                            event = o.optString("event", "Weather Alert").take(120),
                            severity = sev,
                            headline = o.optString("headline", "").take(240),
                            areaDesc = o.optString("area", "").take(200),
                            senderName = o.optString("sender", "").take(80),
                            effectiveIso = o.optString("eff", "").take(48),
                            expiresIso = o.optString("exp", "").take(48),
                            firstSeenMillis = o.optLong("first", 0L),
                            lastSeenMillis = o.optLong("last", 0L),
                            isActive = o.optBoolean("active", false),
                            isAcknowledged = o.optBoolean("acked", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAlertHistory(entries: List<AlertHistoryEntry>) {
        val arr = JSONArray()
        entries.take(com.example.data.alerts.AlertHistoryEngine.MAX_ENTRIES).forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id.take(120))
                    .put("event", e.event.take(120))
                    .put("sev", e.severity.name)
                    .put("headline", e.headline.take(240))
                    .put("area", e.areaDesc.take(200))
                    .put("sender", e.senderName.take(80))
                    .put("eff", e.effectiveIso.take(48))
                    .put("exp", e.expiresIso.take(48))
                    .put("first", e.firstSeenMillis)
                    .put("last", e.lastSeenMillis)
                    .put("active", e.isActive)
                    .put("acked", e.isAcknowledged)
            )
        }
        prefs.edit().putString(KEY_ALERT_HISTORY, arr.toString()).apply()
    }

    fun clearAlertHistory() {
        prefs.edit().remove(KEY_ALERT_HISTORY).apply()
    }

    fun isAutoDownweightOutliersEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_DOWNWEIGHT_OUTLIERS, true)

    fun setAutoDownweightOutliersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DOWNWEIGHT_OUTLIERS, enabled).apply()
    }

    fun loadStormPrepCheckedIds(): Set<String> {
        val raw = prefs.getString(KEY_STORM_PREP_CHECKED, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotBlank()) add(v.take(64))
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun saveStormPrepCheckedIds(ids: Set<String>) {
        val arr = JSONArray()
        ids.take(40).forEach { arr.put(it.take(64)) }
        prefs.edit().putString(KEY_STORM_PREP_CHECKED, arr.toString()).apply()
    }
}
