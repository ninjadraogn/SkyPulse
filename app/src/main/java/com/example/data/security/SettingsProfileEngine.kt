package com.example.data.security

import com.example.data.alerts.AlertScheduleConfig
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastLayoutConfig
import com.example.data.weather.ForecastSource
import com.example.data.weather.SmartCardVisibilityConfig
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.SummaryTone
import org.json.JSONArray
import org.json.JSONObject

/**
 * Strictly non-PII portable SkyPulse settings profile.
 * Never includes API keys, passphrases, auth tokens, emails, coordinates, or saved locations.
 */
data class PortableSettingsProfile(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val forecastSource: ForecastSource = ForecastSource.AUTO_CONSENSUS,
    val summaryTone: SummaryTone = SummaryTone.FRIENDLY,
    val stationWeights: StationWeightConfig = StationWeightConfig(),
    val autoDownweightOutliers: Boolean = true,
    val alertScheduleConfig: AlertScheduleConfig = AlertScheduleConfig(),
    val showHelpIcons: Boolean = true,
    val oledTrueBlack: Boolean = false,
    val layoutOrder: List<ForecastCardId> = ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_ORDER,
    val hiddenCards: Set<ForecastCardId> = ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_HIDDEN,
    val smartCardsMasterEnabled: Boolean = true
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAX_IMPORT_BYTES = 65_536
    }
}

sealed interface SettingsImportResult {
    data class Success(
        val profile: PortableSettingsProfile,
        val strippedSensitiveKeys: List<String>
    ) : SettingsImportResult

    data class Error(val message: String) : SettingsImportResult
}

object SettingsProfileEngine {

    private val FORBIDDEN_KEY_FRAGMENTS = listOf(
        "key", "token", "secret", "passphrase", "password", "auth",
        "email", "location", "lat", "lon", "coord", "address", "user", "uid"
    )

    fun exportJson(profile: PortableSettingsProfile): String {
        val weights = JSONObject()
            .put("metar", profile.stationWeights.metarWeight.coerceIn(0.0, 3.0))
            .put("ecmwf", profile.stationWeights.ecmwfWeight.coerceIn(0.0, 3.0))
            .put("gfs", profile.stationWeights.gfsWeight.coerceIn(0.0, 3.0))
            .put("icon", profile.stationWeights.iconWeight.coerceIn(0.0, 3.0))
            .put("personal", profile.stationWeights.personalStationWeight.coerceIn(0.0, 3.0))
            .put("community", profile.stationWeights.communityWeight.coerceIn(0.0, 3.0))

        val safeSchedule = profile.alertScheduleConfig.sanitized
        val schedule = JSONObject()
            .put("dailyBriefing", safeSchedule.dailyBriefingEnabled)
            .put("briefingHour", safeSchedule.briefingHour)
            .put("briefingMinute", safeSchedule.briefingMinute)
            .put("quietEnabled", safeSchedule.quietHoursEnabled)
            .put("quietStart", safeSchedule.quietStartHour)
            .put("quietEnd", safeSchedule.quietEndHour)
            .put("bypassExtreme", safeSchedule.bypassQuietForExtreme)

        val orderArr = JSONArray()
        profile.layoutOrder.distinct().forEach { orderArr.put(it.name) }

        val hiddenArr = JSONArray()
        profile.hiddenCards.forEach { hiddenArr.put(it.name) }

        val root = JSONObject()
            .put("app", "SkyPulse")
            .put("schemaVersion", PortableSettingsProfile.CURRENT_SCHEMA_VERSION)
            .put("forecastSource", profile.forecastSource.name)
            .put("summaryTone", profile.summaryTone.name)
            .put("stationWeights", weights)
            .put("autoDownweightOutliers", profile.autoDownweightOutliers)
            .put("alertSchedule", schedule)
            .put("showHelpIcons", profile.showHelpIcons)
            .put("oledTrueBlack", profile.oledTrueBlack)
            .put("layoutOrder", orderArr)
            .put("hiddenCards", hiddenArr)
            .put("smartCardsMasterEnabled", profile.smartCardsMasterEnabled)

        return root.toString(2)
    }

    fun importJson(rawJson: String): SettingsImportResult {
        if (rawJson.toByteArray(Charsets.UTF_8).size > PortableSettingsProfile.MAX_IMPORT_BYTES) {
            return SettingsImportResult.Error("Settings profile is too large (max 64 KB).")
        }
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return SettingsImportResult.Error("Paste a SkyPulse settings JSON profile first.")
        }

        return try {
            val root = JSONObject(trimmed)
            val app = root.optString("app", "")
            if (app.isNotBlank() && !app.equals("SkyPulse", ignoreCase = true)) {
                return SettingsImportResult.Error("Unsupported profile format (expected SkyPulse).")
            }

            // Track and ignore any sensitive/PII keys injected into the JSON payload
            val stripped = mutableListOf<String>()
            val keyIter = root.keys()
            while (keyIter.hasNext()) {
                val key = keyIter.next()
                val lower = key.lowercase()
                if (FORBIDDEN_KEY_FRAGMENTS.any { frag -> lower.contains(frag) }) {
                    stripped.add(key)
                }
            }

            val version = root.optInt("schemaVersion", 1)
            if (version !in 1..PortableSettingsProfile.CURRENT_SCHEMA_VERSION) {
                return SettingsImportResult.Error("Unsupported settings schema version: $version.")
            }

            val source = ForecastSource.entries.firstOrNull {
                it.name == root.optString("forecastSource", "")
            } ?: ForecastSource.AUTO_CONSENSUS

            val tone = SummaryTone.entries.firstOrNull {
                it.name == root.optString("summaryTone", "")
            } ?: SummaryTone.FRIENDLY

            val wObj = root.optJSONObject("stationWeights")
            val weights = if (wObj != null) {
                StationWeightConfig(
                    metarWeight = wObj.optDouble("metar", 1.6).coerceIn(0.0, 3.0),
                    ecmwfWeight = wObj.optDouble("ecmwf", 1.0).coerceIn(0.0, 3.0),
                    gfsWeight = wObj.optDouble("gfs", 1.0).coerceIn(0.0, 3.0),
                    iconWeight = wObj.optDouble("icon", 1.0).coerceIn(0.0, 3.0),
                    personalStationWeight = wObj.optDouble("personal", 2.5).coerceIn(0.0, 3.0),
                    communityWeight = wObj.optDouble("community", 0.85).coerceIn(0.0, 3.0)
                )
            } else {
                StationWeightConfig()
            }

            val sObj = root.optJSONObject("alertSchedule")
            val schedule = if (sObj != null) {
                AlertScheduleConfig(
                    dailyBriefingEnabled = sObj.optBoolean("dailyBriefing", false),
                    briefingHour = sObj.optInt("briefingHour", 7),
                    briefingMinute = sObj.optInt("briefingMinute", 30),
                    quietHoursEnabled = sObj.optBoolean("quietEnabled", false),
                    quietStartHour = sObj.optInt("quietStart", 22),
                    quietEndHour = sObj.optInt("quietEnd", 7),
                    bypassQuietForExtreme = sObj.optBoolean("bypassExtreme", true)
                ).sanitized
            } else {
                AlertScheduleConfig()
            }

            val validCardNames = ForecastCardId.entries.associateBy { it.name }
            val orderArr = root.optJSONArray("layoutOrder")
            val order = buildList {
                if (orderArr != null) {
                    for (i in 0 until orderArr.length()) {
                        validCardNames[orderArr.optString(i)]?.let { add(it) }
                    }
                }
            }.ifEmpty { ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_ORDER }

            val hiddenArr = root.optJSONArray("hiddenCards")
            val hidden = buildSet {
                if (hiddenArr != null) {
                    for (i in 0 until hiddenArr.length()) {
                        validCardNames[hiddenArr.optString(i)]?.let { add(it) }
                    }
                } else {
                    addAll(ForecastLayoutConfig.DEFAULT_PIXEL_CLEAN_HIDDEN)
                }
            }

            val profile = PortableSettingsProfile(
                schemaVersion = version,
                forecastSource = source,
                summaryTone = tone,
                stationWeights = weights,
                autoDownweightOutliers = root.optBoolean("autoDownweightOutliers", true),
                alertScheduleConfig = schedule,
                showHelpIcons = root.optBoolean("showHelpIcons", true),
                oledTrueBlack = root.optBoolean("oledTrueBlack", false),
                layoutOrder = order,
                hiddenCards = hidden,
                smartCardsMasterEnabled = root.optBoolean("smartCardsMasterEnabled", true)
            )
            SettingsImportResult.Success(profile = profile, strippedSensitiveKeys = stripped)
        } catch (_: Exception) {
            SettingsImportResult.Error("Invalid JSON format. Please paste an exported SkyPulse profile.")
        }
    }

    fun applyToLayout(current: ForecastLayoutConfig, profile: PortableSettingsProfile): ForecastLayoutConfig =
        current.copy(
            order = profile.layoutOrder,
            hidden = profile.hiddenCards
        ).normalized()

    fun applyToSmartCards(
        current: SmartCardVisibilityConfig,
        profile: PortableSettingsProfile
    ): SmartCardVisibilityConfig =
        current.copy(masterEnabled = profile.smartCardsMasterEnabled).normalized()
}
