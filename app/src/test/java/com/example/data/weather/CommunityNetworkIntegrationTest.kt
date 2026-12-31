package com.example.data.weather

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
class CommunityNetworkIntegrationTest {

    private lateinit var store: LocalTuningStore

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        store = LocalTuningStore(context)
        store.clearAll()
    }

    @Test
    fun parseSynoptic_parsesMetricCwopAndMesoWestAndFiltersOutliers() {
        val raw = """
            {
              "SUMMARY": { "RESPONSE_CODE": 1, "RESPONSE_MESSAGE": "OK" },
              "UNITS": { "air_temp": "Celsius", "wind_speed": "m/s", "altimeter": "Pascals" },
              "STATION": [
                {
                  "STID": "CW1234",
                  "NAME": "Backyard CWOP",
                  "LATITUDE": "37.77492",
                  "LONGITUDE": "-122.41944",
                  "OBSERVATIONS": {
                    "air_temp_set_1": { "value": 15.0 },
                    "wind_speed_set_1": { "value": 5.0 },
                    "wind_direction_set_1": { "value": 240.0 },
                    "relative_humidity_set_1": { "value": 70.0 },
                    "altimeter_set_1": { "value": 101500.0 }
                  }
                },
                {
                  "STID": "KSFO",
                  "NAME": "San Francisco Intl",
                  "LATITUDE": "37.62",
                  "LONGITUDE": "-122.38",
                  "OBSERVATIONS": {
                    "air_temp_set_1": { "value": 14.5 }
                  }
                },
                {
                  "STID": "C9999",
                  "NAME": "Hot Outlier",
                  "LATITUDE": "37.77",
                  "LONGITUDE": "-122.42",
                  "OBSERVATIONS": {
                    "air_temp_set_1": { "value": 30.0 }
                  }
                }
              ]
            }
        """.trimIndent()

        val result = CommunityNetworkParsers.parseSynopticJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 15.0,
            existingStationIds = setOf("ksfo")
        )

        assertEquals(1, result.size)
        val st = result.first()
        assertEquals("CW1234", st.stationId)
        assertEquals("CWOP Station CW1234", st.stationName)
        assertEquals(StationSourceType.COMMUNITY_PWS, st.sourceType)
        assertEquals(18.0, st.windSpeedKmh!!, 0.01) // 5 m/s -> 18 km/h
        assertEquals(1015.0, st.pressureHpa!!, 0.01)
        assertEquals(70, st.humidityPercent)
        // Citizen station coordinates rounded to 2 decimals for privacy
        assertEquals(37.77, st.latitude!!, 0.0001)
        assertEquals(-122.42, st.longitude!!, 0.0001)
    }

    @Test
    fun parseNetatmoPublic_mapsLonLatRoundsCoordsAndAnonymizesId() {
        val raw = """
            {
              "status": "ok",
              "body": [
                {
                  "_id": "70:ee:50:11:22:33",
                  "place": {
                    "location": [-122.41948, 37.77492],
                    "street": "123 Secret Private Rd"
                  },
                  "measures": {
                    "02:00:00:aa:bb:cc": {
                      "type": ["temperature", "humidity"],
                      "res": {
                        "1700000000": [10.0, 50],
                        "1700000600": [16.2, 64]
                      }
                    },
                    "70:ee:50:11:22:33": {
                      "type": ["pressure"],
                      "res": {
                        "1700000600": [1014.4]
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val result = CommunityNetworkParsers.parseNetatmoPublicJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 16.0
        )

        assertEquals(1, result.size)
        val st = result.first()
        assertEquals(StationSourceType.COMMUNITY_PWS, st.sourceType)
        assertTrue(st.stationId.startsWith("NA-"))
        // Must NEVER leak street address or raw MAC address
        assertFalse(st.stationName.contains("Secret"))
        assertFalse(st.stationName.contains("70:ee:50"))
        assertEquals(16.2, st.temperatureC, 0.01) // picks newest timestamp 1700000600
        assertEquals(64, st.humidityPercent)
        assertEquals(1014.4, st.pressureHpa!!, 0.01)
        assertEquals(37.77, st.latitude!!, 0.0001)
        assertEquals(-122.42, st.longitude!!, 0.0001)
    }

    @Test
    fun parseXweatherObservations_distinguishesPwsAndMetarAndSkipsDuplicates() {
        val raw = """
            {
              "success": true,
              "error": null,
              "response": [
                {
                  "id": "PWS_98765",
                  "dataSource": "pws",
                  "loc": { "lat": 37.7749, "long": -122.4194 },
                  "place": { "name": "Home Backyard" },
                  "relativeTo": { "distanceKM": 1.2 },
                  "ob": {
                    "tempC": 14.8,
                    "humidity": 72,
                    "windSpeedKPH": 12.5,
                    "windDirDEG": 280,
                    "pressureMB": 1016.0,
                    "weatherShort": "Cloudy"
                  }
                },
                {
                  "id": "KNYC",
                  "dataSource": "metar",
                  "loc": { "lat": 37.75, "long": -122.40 },
                  "place": { "name": "Existing Station" },
                  "relativeTo": { "distanceKM": 3.0 },
                  "ob": { "tempC": 15.0 }
                }
              ]
            }
        """.trimIndent()

        val result = CommunityNetworkParsers.parseXweatherObservationsJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 15.0,
            existingStationIds = setOf("KNYC")
        )

        assertEquals(1, result.size)
        val st = result.first()
        assertEquals(StationSourceType.COMMUNITY_PWS, st.sourceType)
        assertFalse(st.stationName.contains("Home Backyard"))
        assertEquals(14.8, st.temperatureC, 0.01)
        assertEquals(72, st.humidityPercent)
        assertEquals(12.5, st.windSpeedKmh!!, 0.01)
        assertEquals(37.77, st.latitude!!, 0.0001)
    }

    @Test
    fun parsePurpleAir_convertsFahrenheitRoundsCoordsAndHidesUserSensorName() {
        val raw = """
            {
              "fields": ["sensor_index", "name", "latitude", "longitude", "temperature", "humidity", "pressure", "pm2.5_10minute"],
              "data": [
                [424242, "Jane Doe Backyard 555 Main St", 37.7749, -122.4194, 59.0, 62.0, 1015.2, 6.4],
                [999999, "Too Hot Faulty", 37.78, -122.41, 105.0, 20.0, 1015.0, 2.0]
              ]
            }
        """.trimIndent()

        val result = CommunityNetworkParsers.parsePurpleAirJson(
            rawJson = raw,
            targetLat = 37.77,
            targetLon = -122.42,
            referenceTempC = 15.0
        )

        assertEquals(1, result.size)
        val st = result.first()
        assertEquals("PA-24242", st.stationId)
        assertEquals("PurpleAir #424242", st.stationName)
        assertFalse(st.stationName.contains("Jane"))
        assertEquals(15.0, st.temperatureC, 0.01) // 59°F -> 15°C
        assertEquals(62, st.humidityPercent)
        assertEquals(1015.2, st.pressureHpa!!, 0.01)
        assertTrue(st.conditionLabel.contains("PM2.5 6"))
        assertEquals(37.77, st.latitude!!, 0.0001)
    }

    @Test
    fun keyValidator_rejectsBadTokensAndAcceptsValidCredentials() {
        assertTrue(CommunityNetworkKeyValidator.validate("", "Token", required = true).isFailure)
        assertTrue(CommunityNetworkKeyValidator.validate("abc", "Token").isFailure)
        assertTrue(CommunityNetworkKeyValidator.validate("bad token with space", "Token").isFailure)
        assertTrue(CommunityNetworkKeyValidator.validate("token\nnewline", "Token").isFailure)
        assertTrue(CommunityNetworkKeyValidator.validate("a".repeat(513), "Token").isFailure)
        assertTrue(CommunityNetworkKeyValidator.validate("valid_Token-123.456", "Token").isSuccess)

        // Xweather requires both primary Client ID and secondary Client Secret
        assertTrue(
            CommunityNetworkKeyValidator.validateForNetwork(
                CommunityNetworkId.XWEATHER_PWSWEATHER,
                primaryRaw = "clientId12345",
                secondaryRaw = ""
            ).isFailure
        )
        assertTrue(
            CommunityNetworkKeyValidator.validateForNetwork(
                CommunityNetworkId.XWEATHER_PWSWEATHER,
                primaryRaw = "clientId12345",
                secondaryRaw = "clientSecret98765"
            ).isSuccess
        )
    }

    @Test
    fun networkMetadata_andLocalTuningStore_persistAndWipeEnabledNetworks() {
        // Every account-gated network must provide setup steps and a portal URL label
        CommunityNetworkId.entries.filter { it.requiresAccount }.forEach { net ->
            assertTrue("${net.name} missing setup steps", net.setupSteps.isNotEmpty())
            assertTrue("${net.name} missing portal label", net.portalUrlLabel.isNotBlank())
            assertTrue("${net.name} missing primary key label", net.primaryKeyLabel.isNotBlank())
        }
        assertNotNull(UNAVAILABLE_PUBLIC_NETWORKS.firstOrNull { it.name.contains("Weathercloud") })
        assertNotNull(UNAVAILABLE_PUBLIC_NETWORKS.firstOrNull { it.name.contains("AWEKAS") })

        assertEquals(CommunityNetworkId.defaultEnabledSet, store.loadEnabledCommunityNetworks())

        val updated = setOf(CommunityNetworkId.SENSOR_COMMUNITY, CommunityNetworkId.SYNOPTIC_CWOP)
        store.saveEnabledCommunityNetworks(updated)
        assertEquals(updated, store.loadEnabledCommunityNetworks())

        store.clearAll()
        assertEquals(CommunityNetworkId.defaultEnabledSet, store.loadEnabledCommunityNetworks())
    }
}
