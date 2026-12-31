package com.example.data.weather

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
class CommunityStationNetworkEngineTest {

    private lateinit var store: LocalTuningStore

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        store = LocalTuningStore(context)
        store.clearAll()
    }

    @Test
    fun parseSensorCommunity_acceptsOutdoorRoundsCoordsAndConvertsPressure() {
        val raw = """
            [
              {
                "sensor": { "id": 123456 },
                "location": {
                  "latitude": "37.774929",
                  "longitude": "-122.419416",
                  "indoor": 0
                },
                "sensordatavalues": [
                  { "value_type": "temperature", "value": "15.4" },
                  { "value_type": "humidity", "value": "68.2" },
                  { "value_type": "pressure", "value": "101325.0" },
                  { "value_type": "P2", "value": "7.8" }
                ]
              }
            ]
        """.trimIndent()

        val result = CommunityStationNetworkEngine.parseSensorCommunityJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 16.0
        )

        assertEquals(1, result.size)
        val station = result.first()
        assertEquals("SC-23456", station.stationId)
        assertEquals("Citizen Sensor #123456", station.stationName)
        assertEquals(StationSourceType.COMMUNITY_PWS, station.sourceType)
        assertEquals(15.4, station.temperatureC, 0.01)
        assertEquals(68, station.humidityPercent)
        assertNotNull(station.pressureHpa)
        assertEquals(1013.25, station.pressureHpa!!, 0.01)
        assertTrue(station.conditionLabel.contains("PM2.5 8"))
        // Coordinates must be rounded to 2 decimal places (~1.1 km) for privacy
        assertEquals(37.77, station.latitude!!, 0.0001)
        assertEquals(-122.42, station.longitude!!, 0.0001)
    }

    @Test
    fun parseSensorCommunity_filtersIndoorOutliersBadBoundsAndFarStations() {
        val raw = """
            [
              {
                "sensor": { "id": 1 },
                "location": { "latitude": "37.774", "longitude": "-122.419", "indoor": 1 },
                "sensordatavalues": [ { "value_type": "temperature", "value": "21.0" } ]
              },
              {
                "sensor": { "id": 2 },
                "location": { "latitude": "37.775", "longitude": "-122.418", "indoor": 0 },
                "sensordatavalues": [ { "value_type": "temperature", "value": "29.0" } ]
              },
              {
                "sensor": { "id": 3 },
                "location": { "latitude": "37.776", "longitude": "-122.417", "indoor": 0 },
                "sensordatavalues": [
                  { "value_type": "temperature", "value": "16.0" },
                  { "value_type": "humidity", "value": "140.0" },
                  { "value_type": "pressure", "value": "500.0" }
                ]
              },
              {
                "sensor": { "id": 4 },
                "location": { "latitude": "39.000", "longitude": "-122.420", "indoor": 0 },
                "sensordatavalues": [ { "value_type": "temperature", "value": "16.0" } ]
              },
              {
                "sensor": { "id": 5 },
                "location": { "latitude": "37.780", "longitude": "-122.410", "indoor": 0 },
                "sensordatavalues": [ { "value_type": "temperature", "value": "99.0" } ]
              }
            ]
        """.trimIndent()

        val result = CommunityStationNetworkEngine.parseSensorCommunityJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 16.0
        )

        // Only sensor #3 survives; out-of-range humidity & pressure are dropped while valid temp stays
        assertEquals(1, result.size)
        assertEquals("SC-3", result.first().stationId)
        assertNull(result.first().humidityPercent)
        assertNull(result.first().pressureHpa)
    }

    @Test
    fun parseSensorCommunity_deduplicatesBucketAndCapsAtFourClosest() {
        val raw = buildString {
            append("[")
            // Two sensors rounding to the same bucket (37.77, -122.42)
            append("""{"sensor":{"id":10},"location":{"latitude":"37.771","longitude":"-122.421","indoor":0},"sensordatavalues":[{"value_type":"temperature","value":"15.0"}]},""")
            append("""{"sensor":{"id":11},"location":{"latitude":"37.772","longitude":"-122.422","indoor":0},"sensordatavalues":[{"value_type":"temperature","value":"15.2"}]},""")
            // Five additional distinct buckets
            for (idx in 1..5) {
                val lat = 37.77 + (idx * 0.02)
                append("""{"sensor":{"id":${20 + idx}},"location":{"latitude":"$lat","longitude":"-122.42","indoor":0},"sensordatavalues":[{"value_type":"temperature","value":"15.5"}]}""")
                if (idx < 5) append(",")
            }
            append("]")
        }

        val result = CommunityStationNetworkEngine.parseSensorCommunityJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 15.5
        )

        assertEquals(4, result.size)
        assertEquals("SC-10", result.first().stationId)
        assertFalse(result.any { it.stationId == "SC-11" })
        assertFalse(result.any { it.stationId == "SC-25" })
    }

    @Test
    fun parseAviationWeatherMetar_skipsDuplicatesOutliersFarAndConvertsWind() {
        val raw = """
            [
              { "icaoId": "KSFO", "lat": 37.62, "lon": -122.38, "temp": 14.0, "wspd": 10.0, "wdir": 270, "altim": 1015.0, "name": "San Francisco Intl" },
              { "icaoId": "KOAK", "lat": 37.72, "lon": -122.22, "temp": 15.0, "wspd": 10.0, "wdir": 260, "altim": 1016.2, "name": "Oakland Intl", "wxString": "-RA" },
              { "icaoId": "KHOT", "lat": 37.74, "lon": -122.25, "temp": 30.0, "wspd": 5.0, "name": "Bad Outlier" },
              { "icaoId": "KFAR", "lat": 39.20, "lon": -122.20, "temp": 15.0, "wspd": 5.0, "name": "Too Far" },
              { "icaoId": "KSQL", "lat": 37.51, "lon": -122.25, "temp": 14.5, "wspd": 6.0, "wdir": 280, "altim": 1015.5, "name": "San Carlos" },
              { "icaoId": "KPAO", "lat": 37.46, "lon": -122.11, "temp": 14.2, "wspd": 4.0, "wdir": 290, "altim": 1015.1, "name": "Palo Alto" },
              { "icaoId": "KNUQ", "lat": 37.41, "lon": -122.05, "temp": 14.1, "wspd": 3.0, "wdir": 300, "altim": 1015.0, "name": "Moffett" },
              { "icaoId": "KHWD", "lat": 37.66, "lon": -122.12, "temp": 14.8, "wspd": 8.0, "wdir": 250, "altim": 1015.8, "name": "Hayward" }
            ]
        """.trimIndent()

        val result = CommunityStationNetworkEngine.parseAviationWeatherMetarJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 15.0,
            existingStationIds = setOf("ksfo")
        )

        // KSFO skipped (case-insensitive dedup), KHOT outlier skipped, KFAR >60km skipped, capped at 4
        assertEquals(4, result.size)
        assertFalse(result.any { it.stationId == "KSFO" })
        assertFalse(result.any { it.stationId == "KHOT" })
        assertFalse(result.any { it.stationId == "KFAR" })
        val koak = result.first { it.stationId == "KOAK" }
        assertEquals(StationSourceType.GROUND_METAR, koak.sourceType)
        assertEquals(18.52, koak.windSpeedKmh!!, 0.01)
        assertTrue(koak.conditionLabel.contains("-RA"))
    }

    @Test
    fun parseInvalidJson_returnsEmptySafely() {
        assertTrue(CommunityStationNetworkEngine.parseSensorCommunityJson("{bad", 0.0, 0.0, 10.0).isEmpty())
        assertTrue(CommunityStationNetworkEngine.parseAviationWeatherMetarJson("{bad", 0.0, 0.0, 10.0, emptySet()).isEmpty())
    }

    @Test
    fun stationWeightConfig_andLocalTuningStore_persistClampAndWipeCommunityWeight() {
        val defaultConfig = StationWeightConfig()
        assertTrue(defaultConfig.isDefault)
        val communityStation = StationReading(
            stationId = "SC-99",
            stationName = "Citizen Sensor #99",
            sourceType = StationSourceType.COMMUNITY_PWS,
            temperatureC = 15.0,
            conditionLabel = "Citizen PWS"
        )
        assertEquals(0.85, defaultConfig.weightFor(communityStation), 0.001)

        val custom = defaultConfig.copy(communityWeight = 1.9)
        assertFalse(custom.isDefault)
        store.saveWeights(custom)
        assertEquals(1.9, store.loadWeights().communityWeight, 0.01)

        // Clamping beyond 3.0
        store.saveWeights(defaultConfig.copy(communityWeight = 9.9))
        assertEquals(3.0, store.loadWeights().communityWeight, 0.01)

        // Clamping below 0.0
        store.saveWeights(defaultConfig.copy(communityWeight = -2.0))
        assertEquals(0.0, store.loadWeights().communityWeight, 0.01)

        // One-tap wipe resets to default 0.85
        store.clearAll()
        assertEquals(0.85, store.loadWeights().communityWeight, 0.01)
    }
}
