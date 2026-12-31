package com.example.data.weather

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.alerts.AlertHistoryEngine
import com.example.data.alerts.AlertHistoryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StationQualityPlannerAndHistoryTest {

    private lateinit var store: LocalTuningStore

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        store = LocalTuningStore(context)
        store.clearAll()
    }

    @Test
    fun stationQualityEvaluator_flagsOutliersAndAutoDownweightsInConsensus() {
        val stations = listOf(
            StationReading("METAR-1", "Airport", StationSourceType.GROUND_METAR, 15.0, humidityPercent = 60, windSpeedKmh = 12.0, pressureHpa = 1013.0, conditionLabel = "Clear"),
            StationReading("PWS-MINE", "Backyard", StationSourceType.PERSONAL_STATION, 15.2, humidityPercent = 59, windSpeedKmh = 10.0, pressureHpa = 1013.2, conditionLabel = "Clear"),
            StationReading("SC-GOOD", "Neighbor Good", StationSourceType.COMMUNITY_PWS, 15.5, humidityPercent = 61, windSpeedKmh = 11.0, pressureHpa = 1013.1, conditionLabel = "Clear"),
            StationReading("SC-HOT", "Sun-Baked Sensor", StationSourceType.COMMUNITY_PWS, 22.0, humidityPercent = 40, windSpeedKmh = 8.0, pressureHpa = 1012.0, conditionLabel = "Sunny")
        )

        val assessed = StationQualityEvaluator.evaluateAll(stations)
        assertEquals(StationQualityLevel.TRUSTED, assessed["METAR-1"]?.qualityLevel)
        assertEquals(StationQualityLevel.TRUSTED, assessed["PWS-MINE"]?.qualityLevel)
        assertEquals(StationQualityLevel.GOOD, assessed["SC-GOOD"]?.qualityLevel)
        assertEquals(StationQualityLevel.OUTLIER, assessed["SC-HOT"]?.qualityLevel)
        assertTrue((assessed["SC-HOT"]?.weightMultiplier ?: 1.0) <= 0.35)

        val base = ConsensusMetrics(
            temperatureC = 15.0, feelsLikeC = 15.0, humidityPercent = 60, dewPointC = 8.0,
            windSpeedKmh = 11.0, windGustKmh = 15.0, windDirectionDeg = 270, pressureHpa = 1013.0,
            uvIndex = 3.0, cloudCoverPercent = 20, precipitationMm = 0.0, visibilityKm = 16.0,
            weatherCode = 0, conditionTitle = "Clear", isDay = true,
            agreementScorePercent = 90, tempSpreadC = 1.0, activeStationCount = 4
        )
        val rawAvg = ConsensusCalculator.recompute(base, stations, autoDownweightOutliers = false)
        val guarded = ConsensusCalculator.recompute(base, stations, autoDownweightOutliers = true)
        assertTrue(
            "Expected outlier-guarded temp (${guarded.temperatureC}) closer to 15.2 than raw (${rawAvg.temperatureC})",
            guarded.temperatureC < rawAvg.temperatureC
        )
    }

    @Test
    fun outdoorWindowPlanner_picksDryCalmWindowAndRatesCommutes() {
        val hourly = listOf(
            HourlyForecastItem("2026-12-30T07:00", "7 AM", 11.0, 80, 3.0, 35.0, weatherCode = 61, uvIndex = 0.5),
            HourlyForecastItem("2026-12-30T08:00", "8 AM", 12.0, 75, 2.5, 32.0, weatherCode = 61, uvIndex = 1.0),
            HourlyForecastItem("2026-12-30T11:00", "11 AM", 18.0, 5, 0.0, 8.0, weatherCode = 1, uvIndex = 3.0),
            HourlyForecastItem("2026-12-30T12:00", "12 PM", 19.5, 5, 0.0, 9.0, weatherCode = 1, uvIndex = 3.5),
            HourlyForecastItem("2026-12-30T16:00", "4 PM", 17.0, 10, 0.0, 12.0, weatherCode = 2, uvIndex = 1.5),
            HourlyForecastItem("2026-12-30T17:00", "5 PM", 16.0, 10, 0.0, 10.0, weatherCode = 2, uvIndex = 0.5)
        )

        val plan = OutdoorWindowPlannerEngine.evaluate(hourly, useFahrenheit = true, useMph = true)
        assertNotNull(plan)
        assertEquals("11 AM – 12 PM", plan?.bestWindowLabel)
        assertEquals(ComfortRating.GREAT, plan?.bestWindowRating)
        assertEquals(ComfortRating.POOR, plan?.morningCommute?.rating)
        assertEquals(ComfortRating.GREAT, plan?.eveningCommute?.rating)
        assertTrue(OutdoorWindowPlannerEngine.evaluate(emptyList()) == null)
    }

    @Test
    fun alertHistoryEngine_mergesFiltersCapsAndExportsCleanReport() {
        val a1 = SevereAlert(
            id = "a1", event = "Flood Watch", severity = AlertSeverity.SEVERE,
            certainty = "Possible", urgency = "Future", headline = "Heavy rain expected",
            description = "Avoid low crossings.", instruction = "Monitor updates.",
            areaDesc = "Coastal Valley", senderName = "NWS",
            effectiveIso = "2026-12-30T12:00:00Z", expiresIso = "2026-12-31T06:00:00Z"
        )
        val a2 = a1.copy(id = "a2", event = "Wind Advisory", severity = AlertSeverity.MODERATE, headline = "Gusts to 40 mph")

        val ackMap = mapOf(a1.id to AlertAcknowledgementHelper.fingerprintFor(a1))
        val firstPass = AlertHistoryEngine.merge(emptyList(), listOf(a1, a2), ackMap, nowMillis = 1_000L)
        assertEquals(2, firstPass.size)
        assertTrue(firstPass.first { it.id == "a1" }.isAcknowledged)
        assertFalse(firstPass.first { it.id == "a2" }.isAcknowledged)

        // Second pass: a1 expired, a2 still active
        val secondPass = AlertHistoryEngine.merge(firstPass, listOf(a2), ackMap, nowMillis = 2_000L)
        assertEquals(1, AlertHistoryEngine.filter(secondPass, AlertHistoryFilter.ACTIVE).size)
        assertEquals(1, AlertHistoryEngine.filter(secondPass, AlertHistoryFilter.EXPIRED).size)
        assertEquals(1, AlertHistoryEngine.filter(secondPass, AlertHistoryFilter.ACKNOWLEDGED).size)

        val report = AlertHistoryEngine.formatShareableReport(secondPass, "Sample Harbor", nowMillis = 2_000L)
        assertTrue(report.contains("SkyPulse Severe Alert History Report"))
        assertTrue(report.contains("Flood Watch"))
        assertTrue(report.contains("Wind Advisory"))
        assertFalse(report.contains("@"))

        // LocalTuningStore round-trip + clearAll wipe
        store.saveAlertHistory(secondPass)
        val loaded = store.loadAlertHistory()
        assertEquals(2, loaded.size)
        assertEquals("a2", loaded.first().id)
        store.clearAlertHistory()
        assertTrue(store.loadAlertHistory().isEmpty())

        store.saveAlertHistory(secondPass)
        store.clearAll()
        assertTrue(store.loadAlertHistory().isEmpty())
    }
}
