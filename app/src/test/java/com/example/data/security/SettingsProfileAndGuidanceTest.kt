package com.example.data.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.AppIconManager
import com.example.ui.components.AppIconVariant
import com.example.data.alerts.AlertScheduleConfig
import com.example.data.weather.AirQualityMetrics
import com.example.data.weather.AlertSeverity
import com.example.data.weather.ConsensusMetrics
import com.example.data.weather.DailyGuidanceEngine
import com.example.data.weather.ForecastCardId
import com.example.data.weather.ForecastSource
import com.example.data.weather.GeoLocation
import com.example.data.weather.HourlyForecastItem
import com.example.data.weather.LocalTuningStore
import com.example.data.weather.SevereAlert
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.SummaryTone
import com.example.data.weather.WeatherBundle
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsProfileAndGuidanceTest {

    private lateinit var store: LocalTuningStore

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        store = LocalTuningStore(context)
        store.clearAll()
    }

    @Test
    fun settingsProfileEngine_roundTripsAllNonPiiFields() {
        val profile = PortableSettingsProfile(
            forecastSource = ForecastSource.ECMWF,
            summaryTone = SummaryTone.MINIMAL,
            stationWeights = StationWeightConfig(
                metarWeight = 1.9,
                ecmwfWeight = 1.2,
                gfsWeight = 0.8,
                iconWeight = 1.1,
                personalStationWeight = 2.8,
                communityWeight = 1.4
            ),
            autoDownweightOutliers = false,
            alertScheduleConfig = AlertScheduleConfig(
                dailyBriefingEnabled = true,
                briefingHour = 6,
                briefingMinute = 45,
                quietHoursEnabled = true,
                quietStartHour = 23,
                quietEndHour = 6,
                bypassQuietForExtreme = true
            ),
            showHelpIcons = false,
            oledTrueBlack = true,
            layoutOrder = listOf(ForecastCardId.WEATHER_BRIEF, ForecastCardId.WHAT_TO_WEAR, ForecastCardId.HOURLY),
            hiddenCards = setOf(ForecastCardId.POLLEN_CARD),
            smartCardsMasterEnabled = false
        )

        val json = SettingsProfileEngine.exportJson(profile)
        assertFalse(json.contains("apiKey", ignoreCase = true))
        assertFalse(json.contains("passphrase", ignoreCase = true))
        assertFalse(json.contains("email", ignoreCase = true))
        assertFalse(json.contains("latitude", ignoreCase = true))

        val result = SettingsProfileEngine.importJson(json)
        assertTrue(result is SettingsImportResult.Success)
        val success = result as SettingsImportResult.Success
        assertTrue(success.strippedSensitiveKeys.isEmpty())
        assertEquals(ForecastSource.ECMWF, success.profile.forecastSource)
        assertEquals(SummaryTone.MINIMAL, success.profile.summaryTone)
        assertEquals(1.9, success.profile.stationWeights.metarWeight, 0.001)
        assertEquals(2.8, success.profile.stationWeights.personalStationWeight, 0.001)
        assertFalse(success.profile.autoDownweightOutliers)
        assertTrue(success.profile.alertScheduleConfig.dailyBriefingEnabled)
        assertEquals(6, success.profile.alertScheduleConfig.briefingHour)
        assertEquals(45, success.profile.alertScheduleConfig.briefingMinute)
        assertTrue(success.profile.alertScheduleConfig.quietHoursEnabled)
        assertFalse(success.profile.showHelpIcons)
        assertTrue(success.profile.oledTrueBlack)
        assertEquals(listOf(ForecastCardId.WEATHER_BRIEF, ForecastCardId.WHAT_TO_WEAR, ForecastCardId.HOURLY), success.profile.layoutOrder)
        assertEquals(setOf(ForecastCardId.POLLEN_CARD), success.profile.hiddenCards)
        assertFalse(success.profile.smartCardsMasterEnabled)
    }

    @Test
    fun settingsProfileEngine_stripsInjectedSensitiveKeys() {
        val baseJson = SettingsProfileEngine.exportJson(PortableSettingsProfile())
        val tampered = JSONObject(baseJson)
            .put("apiKey", "fake-test-value-not-real")
            .put("email", "redacted-placeholder")
            .put("passphrase", "redacted-phrase")
            .put("savedLocation", "Test City")
            .put("latitude", 0.0)
            .toString()

        val result = SettingsProfileEngine.importJson(tampered)
        assertTrue(result is SettingsImportResult.Success)
        val success = result as SettingsImportResult.Success
        assertTrue(success.strippedSensitiveKeys.containsAll(listOf("apiKey", "email", "passphrase", "savedLocation", "latitude")))

        val reExported = SettingsProfileEngine.exportJson(success.profile)
        assertFalse(reExported.contains("fake-test-value-not-real"))
        assertFalse(reExported.contains("redacted-placeholder"))
        assertFalse(reExported.contains("redacted-phrase"))
        assertFalse(reExported.contains("Test City"))
    }

    @Test
    fun settingsProfileEngine_rejectsInvalidPayloads() {
        assertTrue(SettingsProfileEngine.importJson("") is SettingsImportResult.Error)
        assertTrue(SettingsProfileEngine.importJson("{not valid json") is SettingsImportResult.Error)
        assertTrue(SettingsProfileEngine.importJson("""{"app":"OtherApp","schemaVersion":1}""") is SettingsImportResult.Error)
        assertTrue(SettingsProfileEngine.importJson("""{"app":"SkyPulse","schemaVersion":99}""") is SettingsImportResult.Error)
        val oversized = " ".repeat(PortableSettingsProfile.MAX_IMPORT_BYTES + 10) + "{}"
        assertTrue(SettingsProfileEngine.importJson(oversized) is SettingsImportResult.Error)
    }

    @Test
    fun dailyGuidanceEngine_generatesAppropriateClothingTips() {
        val coldRainyWindy = sampleBundle(
            feelsLikeC = 0.5,
            windGustKmh = 52.0,
            uvIndex = 1.0,
            precipProb = 80
        )
        val coldAdvice = DailyGuidanceEngine.buildClothingAdvice(coldRainyWindy, useFahrenheit = true, useMph = true)
        val coldIds = coldAdvice.tips.map { it.id }
        assertTrue(coldIds.contains("rain_heavy"))
        assertTrue(coldIds.contains("windbreaker"))
        assertTrue(coldIds.contains("ice_traction"))

        val hotHighUv = sampleBundle(
            feelsLikeC = 32.0,
            windGustKmh = 10.0,
            uvIndex = 9.0,
            precipProb = 0
        )
        val hotAdvice = DailyGuidanceEngine.buildClothingAdvice(hotHighUv, useFahrenheit = true, useMph = true)
        val hotIds = hotAdvice.tips.map { it.id }
        assertTrue(hotIds.contains("uv_high"))
        assertTrue(hotIds.contains("water"))

        val mildDry = sampleBundle(
            feelsLikeC = 20.0,
            windGustKmh = 8.0,
            uvIndex = 2.0,
            precipProb = 5
        )
        val mildAdvice = DailyGuidanceEngine.buildClothingAdvice(mildDry, useFahrenheit = true, useMph = true)
        assertEquals(listOf("easy_day"), mildAdvice.tips.map { it.id })
    }

    @Test
    fun dailyGuidanceEngine_buildsHazardAwareStormPrepChecklist() {
        val baseOnly = DailyGuidanceEngine.buildStormPrepChecklist(emptyList())
        assertEquals(4, baseOnly.size)

        val hazards = listOf(
            sampleAlert("Flash Flood Warning", "Heavy rain flooding roads"),
            sampleAlert("High Wind Warning", "Damaging thunderstorm gusts"),
            sampleAlert("Winter Storm Watch", "Heavy snow and ice possible"),
            sampleAlert("Excessive Heat Warning", "Dangerous heat index")
        )
        val expanded = DailyGuidanceEngine.buildStormPrepChecklist(hazards)
        val categories = expanded.map { it.category }.toSet()
        assertTrue(categories.containsAll(listOf("Basics", "Alerts", "Flood", "Wind", "Winter", "Heat")))
    }

    @Test
    fun localTuningStore_persistsAndWipesOutlierAndChecklistState() {
        assertTrue(store.isAutoDownweightOutliersEnabled())
        store.setAutoDownweightOutliersEnabled(false)
        assertFalse(store.isAutoDownweightOutliersEnabled())

        val checked = setOf("charge_devices", "water_supply")
        store.saveStormPrepCheckedIds(checked)
        assertEquals(checked, store.loadStormPrepCheckedIds())

        store.clearAll()
        assertTrue(store.isAutoDownweightOutliersEnabled())
        assertTrue(store.loadStormPrepCheckedIds().isEmpty())
    }

    @Test
    fun appIconManager_switchesBetweenDarkAndLightAliases() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val pm = context.packageManager
        val darkComponent = ComponentName(context.packageName, AppIconVariant.DARK.aliasClassName)
        val lightComponent = ComponentName(context.packageName, AppIconVariant.LIGHT.aliasClassName)

        assertEquals(AppIconVariant.DARK, AppIconManager.currentIcon(context))

        assertTrue(AppIconManager.switchIcon(context, AppIconVariant.LIGHT))
        assertEquals(AppIconVariant.LIGHT, AppIconManager.currentIcon(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(lightComponent))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(darkComponent))

        assertTrue(AppIconManager.switchIcon(context, AppIconVariant.DARK))
        assertEquals(AppIconVariant.DARK, AppIconManager.currentIcon(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(darkComponent))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(lightComponent))
    }

    private fun sampleBundle(
        feelsLikeC: Double,
        windGustKmh: Double,
        uvIndex: Double,
        precipProb: Int
    ): WeatherBundle = WeatherBundle(
        location = GeoLocation(name = "Sample Bay", region = "Test", country = "US", latitude = 0.0, longitude = 0.0),
        consensus = ConsensusMetrics(
            temperatureC = feelsLikeC,
            feelsLikeC = feelsLikeC,
            humidityPercent = 55,
            dewPointC = 8.0,
            windSpeedKmh = windGustKmh * 0.7,
            windGustKmh = windGustKmh,
            windDirectionDeg = 220,
            pressureHpa = 1013.0,
            uvIndex = uvIndex,
            cloudCoverPercent = 30,
            precipitationMm = 0.0,
            visibilityKm = 16.0,
            weatherCode = 2,
            conditionTitle = "Partly Cloudy",
            isDay = true,
            agreementScorePercent = 92,
            tempSpreadC = 0.6,
            activeStationCount = 4
        ),
        stations = emptyList(),
        hourly = listOf(
            HourlyForecastItem("2026-12-30T12:00", "12 PM", feelsLikeC, precipProb, 0.0, windGustKmh, weatherCode = 2, uvIndex = uvIndex)
        ),
        daily = emptyList(),
        alerts = emptyList(),
        radar = null,
        airQuality = AirQualityMetrics(
            usAqi = 32,
            pm25 = 6.0,
            pm10 = 12.0,
            ozone = 30.0,
            nitrogenDioxide = null,
            uvIndex = uvIndex,
            uvIndexClearSky = null
        ),
        daylight = null,
        fetchedAtMillis = 1_000L
    )

    private fun sampleAlert(event: String, headline: String): SevereAlert = SevereAlert(
        id = event.lowercase().replace(" ", "_"),
        event = event,
        severity = AlertSeverity.SEVERE,
        certainty = "Likely",
        urgency = "Immediate",
        headline = headline,
        description = "Take preparedness action.",
        instruction = "Follow local advisories.",
        areaDesc = "Test County",
        senderName = "NWS",
        effectiveIso = "2026-12-30T12:00:00Z",
        expiresIso = "2026-12-31T00:00:00Z"
    )
}
