package com.example.data.alerts

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.weather.AlertSeverity
import com.example.data.weather.ConsensusMetrics
import com.example.data.weather.DailyForecastItem
import com.example.data.weather.GeoLocation
import com.example.data.weather.LocalTuningStore
import com.example.data.weather.SevereAlert
import com.example.data.weather.StationReading
import com.example.data.weather.StationSourceType
import com.example.data.weather.WeatherBundle
import com.example.data.weather.WidgetSnapshotBuilder
import com.example.data.weather.WidgetWeatherSnapshot
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlertScheduleAndWidgetConsensusTest {

    private lateinit var store: LocalTuningStore

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        store = LocalTuningStore(context)
        store.clearAll()
    }

    @Test
    fun isInQuietHours_handlesOvernightDaytimeDisabledAndEqualBounds() {
        val overnight = AlertScheduleConfig(
            quietHoursEnabled = true,
            quietStartHour = 22,
            quietEndHour = 7
        )
        assertTrue(AlertScheduleEvaluator.isInQuietHours(22, overnight))
        assertTrue(AlertScheduleEvaluator.isInQuietHours(0, overnight))
        assertTrue(AlertScheduleEvaluator.isInQuietHours(6, overnight))
        assertFalse(AlertScheduleEvaluator.isInQuietHours(7, overnight))
        assertFalse(AlertScheduleEvaluator.isInQuietHours(14, overnight))

        val daytime = AlertScheduleConfig(
            quietHoursEnabled = true,
            quietStartHour = 9,
            quietEndHour = 17
        )
        assertFalse(AlertScheduleEvaluator.isInQuietHours(8, daytime))
        assertTrue(AlertScheduleEvaluator.isInQuietHours(9, daytime))
        assertTrue(AlertScheduleEvaluator.isInQuietHours(16, daytime))
        assertFalse(AlertScheduleEvaluator.isInQuietHours(17, daytime))

        val disabled = overnight.copy(quietHoursEnabled = false)
        assertFalse(AlertScheduleEvaluator.isInQuietHours(23, disabled))

        val equalBounds = AlertScheduleConfig(
            quietHoursEnabled = true,
            quietStartHour = 12,
            quietEndHour = 12
        )
        assertFalse(AlertScheduleEvaluator.isInQuietHours(12, equalBounds))
    }

    @Test
    fun shouldSuppressAlert_respectsExtremeBypassSetting() {
        val bypassOn = AlertScheduleConfig(
            quietHoursEnabled = true,
            quietStartHour = 22,
            quietEndHour = 7,
            bypassQuietForExtreme = true
        )
        assertFalse(AlertScheduleEvaluator.shouldSuppressAlert(AlertSeverity.EXTREME, 2, bypassOn))
        assertTrue(AlertScheduleEvaluator.shouldSuppressAlert(AlertSeverity.SEVERE, 2, bypassOn))
        assertTrue(AlertScheduleEvaluator.shouldSuppressAlert(AlertSeverity.MODERATE, 2, bypassOn))
        assertTrue(AlertScheduleEvaluator.shouldSuppressAlert(AlertSeverity.MINOR, 2, bypassOn))
        assertFalse(AlertScheduleEvaluator.shouldSuppressAlert(AlertSeverity.MODERATE, 12, bypassOn))

        val bypassOff = bypassOn.copy(bypassQuietForExtreme = false)
        assertTrue(AlertScheduleEvaluator.shouldSuppressAlert(AlertSeverity.EXTREME, 2, bypassOff))
    }

    @Test
    fun isBriefingDue_checksWindowAlreadySentAndEnabled() {
        val config = AlertScheduleConfig(
            dailyBriefingEnabled = true,
            briefingHour = 7,
            briefingMinute = 30
        )

        val before = calendarAt(2026, Calendar.DECEMBER, 30, 7, 15)
        assertFalse(AlertScheduleEvaluator.isBriefingDue(before, "", config))

        val exact = calendarAt(2026, Calendar.DECEMBER, 30, 7, 30)
        assertTrue(AlertScheduleEvaluator.isBriefingDue(exact, "", config))
        assertTrue(AlertScheduleEvaluator.isBriefingDue(exact, "2026-12-29", config))
        assertFalse(AlertScheduleEvaluator.isBriefingDue(exact, "2026-12-30", config))

        val lateInWindow = calendarAt(2026, Calendar.DECEMBER, 30, 10, 30)
        assertTrue(AlertScheduleEvaluator.isBriefingDue(lateInWindow, "", config))

        val afterWindow = calendarAt(2026, Calendar.DECEMBER, 30, 10, 31)
        assertFalse(AlertScheduleEvaluator.isBriefingDue(afterWindow, "", config))

        assertFalse(AlertScheduleEvaluator.isBriefingDue(exact, "", config.copy(dailyBriefingEnabled = false)))
    }

    @Test
    fun buildMorningBriefingMessage_andSnapshotSummary_formatConciseNonPiiText() {
        val bundle = sampleBundle()
        val (title, body) = AlertScheduleEvaluator.buildMorningBriefingMessage(
            bundle = bundle,
            useFahrenheit = true,
            useMph = true
        )
        assertTrue(title.contains("Test Harbor"))
        assertTrue(title.contains("Partly Cloudy"))
        assertTrue(body.contains("40% rain chance"))
        assertTrue(body.contains("Alert: Wind Advisory"))
        assertTrue(body.contains("3 stations (92% match)"))

        val (snapTitle, snapBody) = AlertScheduleEvaluator.buildSummaryFromSnapshot(
            locationName = "Test Harbor",
            tempDisplay = "61°",
            conditionTitle = "Breezy",
            highLowDisplay = "H:65° L:50°",
            rainSummaryLine = "Light rain at 3 PM",
            topAlertTitle = "Wind Advisory"
        )
        assertEquals("Test Harbor: 61° • Breezy", snapTitle)
        assertEquals("H:65° L:50° • Light rain at 3 PM • Active: Wind Advisory", snapBody)
    }

    @Test
    fun widgetSnapshot_consensusBadgeLabel_handlesCommunityAndZeroStations() {
        val empty = WidgetWeatherSnapshot(
            locationName = "City",
            tempDisplay = "60°",
            conditionTitle = "Clear",
            highLowDisplay = "H:65° L:50°",
            rainSummaryLine = "Dry",
            updatedLabel = "Now"
        )
        assertEquals("", empty.consensusBadgeLabel)

        val modelsOnly = empty.copy(stationCount = 3, communityStationCount = 0, consensusPercent = 88)
        assertEquals("88% • 3 stn", modelsOnly.consensusBadgeLabel)

        val withCommunity = empty.copy(stationCount = 5, communityStationCount = 2, consensusPercent = 94)
        assertEquals("94% • 5 stn (2 local)", withCommunity.consensusBadgeLabel)

        val built = WidgetSnapshotBuilder.fromBundle(sampleBundle(), useFahrenheit = true, useMph = true)
        assertEquals(3, built.stationCount)
        assertEquals(1, built.communityStationCount)
        assertEquals(92, built.consensusPercent)
        assertEquals("92% • 3 stn (1 local)", built.consensusBadgeLabel)
    }

    @Test
    fun localTuningStore_persistsBriefingScheduleAndWidgetConsensus_andClearsOnWipe() {
        val savedSchedule = AlertScheduleConfig(
            dailyBriefingEnabled = true,
            briefingHour = 6,
            briefingMinute = 45,
            quietHoursEnabled = true,
            quietStartHour = 23,
            quietEndHour = 6,
            bypassQuietForExtreme = false
        )
        store.saveAlertScheduleConfig(savedSchedule)
        store.saveLastBriefingDayKey("2026-12-30")

        val snapshot = WidgetSnapshotBuilder.fromBundle(sampleBundle(), useFahrenheit = true, useMph = true)
        store.saveWidgetSnapshot(snapshot)

        assertEquals(savedSchedule, store.loadAlertScheduleConfig())
        assertEquals("2026-12-30", store.loadLastBriefingDayKey())

        val reloaded = store.loadWidgetSnapshot()
        assertNotNull(reloaded)
        assertEquals(3, reloaded?.stationCount)
        assertEquals(1, reloaded?.communityStationCount)
        assertEquals(92, reloaded?.consensusPercent)
        assertEquals("92% • 3 stn (1 local)", reloaded?.consensusBadgeLabel)

        store.clearAll()

        assertEquals(AlertScheduleConfig(), store.loadAlertScheduleConfig())
        assertEquals("", store.loadLastBriefingDayKey())
        assertNull(store.loadWidgetSnapshot())
    }

    private fun calendarAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    private fun sampleBundle(): WeatherBundle {
        val loc = GeoLocation(
            name = "Test Harbor",
            region = "CA",
            country = "US",
            latitude = 37.77,
            longitude = -122.42
        )
        val stations = listOf(
            StationReading(
                stationId = "SC-101",
                stationName = "Citizen Sensor #101",
                sourceType = StationSourceType.COMMUNITY_PWS,
                temperatureC = 16.0,
                humidityPercent = 62,
                windSpeedKmh = 18.0,
                windDirectionDeg = 270,
                pressureHpa = 1014.0,
                conditionLabel = "Partly Cloudy",
                distanceKm = 1.2,
                observedAtLabel = "Live",
                weight = 1.0
            ),
            StationReading(
                stationId = "METAR-TST",
                stationName = "Airfield METAR",
                sourceType = StationSourceType.GROUND_METAR,
                temperatureC = 16.2,
                humidityPercent = 60,
                windSpeedKmh = 20.0,
                windDirectionDeg = 265,
                pressureHpa = 1013.8,
                conditionLabel = "Partly Cloudy",
                distanceKm = 6.5,
                observedAtLabel = "Live",
                weight = 1.2
            ),
            StationReading(
                stationId = "MODEL-GFS",
                stationName = "NOAA GFS",
                sourceType = StationSourceType.NUMERICAL_MODEL,
                temperatureC = 15.8,
                humidityPercent = 64,
                windSpeedKmh = 19.0,
                windDirectionDeg = 275,
                pressureHpa = 1014.1,
                conditionLabel = "Partly Cloudy",
                distanceKm = 0.0,
                observedAtLabel = "Live",
                weight = 1.0
            )
        )
        val consensus = ConsensusMetrics(
            temperatureC = 16.0,
            feelsLikeC = 15.5,
            humidityPercent = 62,
            dewPointC = 8.5,
            windSpeedKmh = 19.0,
            windGustKmh = 30.0,
            windDirectionDeg = 270,
            pressureHpa = 1014.0,
            uvIndex = 3.0,
            cloudCoverPercent = 40,
            precipitationMm = 0.0,
            visibilityKm = 16.0,
            weatherCode = 2,
            conditionTitle = "Partly Cloudy",
            isDay = true,
            agreementScorePercent = 92,
            tempSpreadC = 0.4,
            activeStationCount = 3
        )
        val today = DailyForecastItem(
            dateIso = "2026-12-30",
            dayLabel = "Today",
            tempMaxC = 18.5,
            tempMinC = 10.2,
            precipProbability = 40,
            precipitationSumMm = 2.0,
            uvIndexMax = 4.0,
            windMaxKmh = 28.0,
            weatherCode = 2
        )
        val alert = SevereAlert(
            id = "alert-1",
            event = "Wind Advisory",
            severity = AlertSeverity.MODERATE,
            certainty = "Likely",
            urgency = "Expected",
            headline = "Gusty winds through evening",
            description = "Gusts up to 35 mph possible.",
            instruction = "Secure loose outdoor items.",
            areaDesc = "Test County",
            senderName = "NWS",
            effectiveIso = "2026-12-30T12:00:00Z",
            expiresIso = "2026-12-30T23:00:00Z"
        )
        return WeatherBundle(
            location = loc,
            consensus = consensus,
            stations = stations,
            hourly = emptyList(),
            daily = listOf(today),
            alerts = listOf(alert),
            radar = null
        )
    }
}
