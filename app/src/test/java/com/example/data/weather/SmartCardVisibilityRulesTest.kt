package com.example.data.weather

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartCardVisibilityRulesTest {

    private fun calmBundle(): WeatherBundle = WeatherBundle(
        location = GeoLocation(name = "Sample City", latitude = 37.77, longitude = -122.42),
        consensus = ConsensusMetrics(
            temperatureC = 19.0,
            feelsLikeC = 19.0,
            humidityPercent = 50,
            dewPointC = 8.0,
            windSpeedKmh = 6.0, // ~3.7 mph (calm)
            windGustKmh = 10.0, // ~6.2 mph (calm)
            windDirectionDeg = 220,
            pressureHpa = 1014.0,
            uvIndex = 1.0,
            cloudCoverPercent = 15,
            precipitationMm = 0.0,
            visibilityKm = 18.0, // ~11.2 mi (clear)
            weatherCode = 0,
            conditionTitle = "Clear",
            isDay = true,
            agreementScorePercent = 95,
            tempSpreadC = 0.5,
            activeStationCount = 4
        ),
        stations = emptyList(),
        hourly = listOf(
            HourlyForecastItem(
                timeIso = "2026-12-30T16:00",
                hourLabel = "4 PM",
                temperatureC = 19.0,
                precipProbability = 5,
                precipitationMm = 0.0,
                windSpeedKmh = 6.0,
                weatherCode = 0,
                uvIndex = 1.0
            )
        ),
        daily = listOf(
            DailyForecastItem(
                dateIso = "2026-12-30",
                dayLabel = "Today",
                tempMaxC = 20.0,
                tempMinC = 10.0,
                precipProbability = 5,
                precipitationSumMm = 0.0,
                uvIndexMax = 2.0,
                windMaxKmh = 8.0,
                weatherCode = 0
            )
        ),
        alerts = emptyList(),
        radar = null,
        airQuality = AirQualityMetrics(
            usAqi = 28,
            pm25 = 5.0,
            pm10 = 10.0,
            ozone = 30.0,
            nitrogenDioxide = 10.0,
            uvIndex = 1.0,
            uvIndexClearSky = 2.0,
            treePollen = 0.0,
            grassPollen = 0.0,
            weedPollen = 0.0
        )
    )

    @Test
    fun `calm clear day auto hides weather sensitive smart cards`() {
        val bundle = calmBundle()
        val labs = SkyLabsEngine.compute(bundle)
        val config = SmartCardVisibilityConfig()

        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.MINUTECAST, bundle, labs, config))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.PRECIP_TILE, bundle, labs, config))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.WIND_TILE, bundle, labs, config))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.CLOUD_GUSTS_TILE, bundle, labs, config))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.UV_TILE, bundle, labs, config))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.AIR_QUALITY_TILE, bundle, labs, config))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.VISIBILITY_TILE, bundle, labs, config))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.POLLEN_CARD, bundle, labs, config))

        // Always-mode cards stay visible
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.HUMIDITY_TILE, bundle, labs, config))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.WEATHER_BRIEF, bundle, labs, config))
    }

    @Test
    fun `upcoming rain surfaces next hour rain and precipitation cards`() {
        val base = calmBundle()
        val rainySoon = base.copy(
            hourly = listOf(
                base.hourly.first().copy(precipProbability = 55, precipitationMm = 1.2)
            )
        )
        val labs = SkyLabsEngine.compute(rainySoon)
        val config = SmartCardVisibilityConfig()

        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.MINUTECAST, rainySoon, labs, config))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.PRECIP_TILE, rainySoon, labs, config))
        assertTrue(
            SmartCardVisibilityEngine.evaluate(ForecastCardId.MINUTECAST, rainySoon, labs, config)
                .reason.contains("55%")
        )
    }

    @Test
    fun `wind uv aqi fog pollen and model disagreement trigger matching cards`() {
        val base = calmBundle()
        val active = base.copy(
            consensus = base.consensus.copy(
                windSpeedKmh = 30.0, // ~18.6 mph
                windGustKmh = 45.0,  // ~28 mph
                uvIndex = 6.0,
                visibilityKm = 4.0,  // ~2.5 mi
                cloudCoverPercent = 82,
                humidityPercent = 85,
                pressureHpa = 998.0,
                agreementScorePercent = 76
            ),
            airQuality = base.airQuality?.copy(usAqi = 88, grassPollen = 35.0)
        )
        val labs = SkyLabsEngine.compute(active)
        val minimal = SmartCardVisibilityConfig.forPreset(SmartVisibilityPreset.MINIMAL)

        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.WIND_TILE, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.CLOUD_GUSTS_TILE, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.UV_TILE, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.AIR_QUALITY_TILE, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.VISIBILITY_TILE, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.HUMIDITY_TILE, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.PRESSURE_TILE, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.POLLEN_CARD, active, labs, minimal))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.CONSENSUS_TILE, active, labs, minimal))
    }

    @Test
    fun `user overrides and master toggle control visibility dynamically`() {
        val bundle = calmBundle()
        val labs = SkyLabsEngine.compute(bundle)

        // Override wind to ALWAYS -> visible even on calm day
        val forceWind = SmartCardVisibilityConfig().withMode(ForecastCardId.WIND_TILE, CardVisibilityMode.ALWAYS)
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.WIND_TILE, bundle, labs, forceWind))
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.MINUTECAST, bundle, labs, forceWind))

        // Master pause -> every card visible
        val paused = SmartCardVisibilityConfig().copy(masterEnabled = false)
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.MINUTECAST, bundle, labs, paused))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.WIND_TILE, bundle, labs, paused))
        assertTrue(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.POLLEN_CARD, bundle, labs, paused))

        // Custom high rain threshold hides 30% rain chance
        val slightlyWet = bundle.copy(hourly = listOf(bundle.hourly.first().copy(precipProbability = 30)))
        val strictRain = SmartCardVisibilityConfig().withThresholds { it.copy(rainChancePercent = 50) }
        assertFalse(SmartCardVisibilityEngine.shouldDisplayCard(ForecastCardId.MINUTECAST, slightlyWet, labs, strictRain))
    }

    @Test
    fun `local tuning store persists smart card visibility config clamps invalid values and clears on wipe`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalTuningStore(context)
        store.clearAll()

        val custom = SmartCardVisibilityConfig(
            masterEnabled = true,
            modes = SmartCardVisibilityConfig.DEFAULT_BALANCED_MODES + mapOf(
                ForecastCardId.HUMIDITY_TILE to CardVisibilityMode.SMART,
                ForecastCardId.WIND_TILE to CardVisibilityMode.ALWAYS
            ),
            thresholds = SmartCardThresholds(
                rainChancePercent = 999, // clamped to 80
                windMph = 1,             // clamped to 5
                uvIndex = 6
            )
        )

        store.saveSmartCardVisibilityConfig(custom)
        val loaded = store.loadSmartCardVisibilityConfig()
        assertEquals(CardVisibilityMode.SMART, loaded.modeFor(ForecastCardId.HUMIDITY_TILE))
        assertEquals(CardVisibilityMode.ALWAYS, loaded.modeFor(ForecastCardId.WIND_TILE))
        assertEquals(80, loaded.thresholds.rainChancePercent)
        assertEquals(5, loaded.thresholds.windMph)
        assertEquals(6, loaded.thresholds.uvIndex)

        // Corrupt payload safely falls back to default
        assertTrue(LocalTuningStore.parseSmartCardVisibilityJson("{broken-json").masterEnabled)

        store.clearAll()
        val afterWipe = store.loadSmartCardVisibilityConfig()
        assertEquals(SmartCardVisibilityConfig(), afterWipe)
    }
}
