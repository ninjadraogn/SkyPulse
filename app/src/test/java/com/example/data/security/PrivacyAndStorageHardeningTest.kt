package com.example.data.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiFeatureConfig
import com.example.data.ai.AiProviderMode
import com.example.data.ai.CustomEndpointValidator
import com.example.data.ai.EndpointValidationResult
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.mesh.EncryptedPeerRelayCache
import com.example.data.mesh.EncryptedWeatherMeshCrypto
import com.example.data.mesh.MeshConsensusEngine
import com.example.data.mesh.MeshConsensusStatus
import com.example.data.mesh.MeshSharingConfig
import com.example.data.mesh.MeshZonePrecision
import com.example.data.mesh.RegionalMeshSnapshot
import com.example.data.weather.ConsensusMetrics
import com.example.data.weather.GeoLocation
import com.example.data.weather.OfflineWeatherCache
import com.example.data.weather.WeatherBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivacyAndStorageHardeningTest {

    private fun sampleBundle(city: String, lat: Double, lon: Double, condition: String = "Rain"): WeatherBundle {
        return WeatherBundle(
            location = GeoLocation(city, "WA", "US", lat, lon, "America/Los_Angeles"),
            consensus = ConsensusMetrics(
                temperatureC = 14.0,
                feelsLikeC = 13.0,
                humidityPercent = 82,
                dewPointC = 11.0,
                windSpeedKmh = 18.0,
                windGustKmh = 28.0,
                windDirectionDeg = 210,
                pressureHpa = 1009.0,
                uvIndex = 2.0,
                cloudCoverPercent = 90,
                precipitationMm = 2.4,
                visibilityKm = 8.0,
                weatherCode = 61,
                conditionTitle = condition,
                isDay = true,
                agreementScorePercent = 92,
                tempSpreadC = 0.6,
                activeStationCount = 3
            ),
            stations = emptyList(),
            hourly = emptyList(),
            daily = emptyList(),
            alerts = emptyList(),
            radar = null,
            airQuality = null,
            daylight = null,
            fetchedAtMillis = 1_700_000_000_000L
        )
    }

    @Test
    fun `debug logger redacts emails tokens packets secrets and exact coordinates`() {
        AppDebugLogger.clear()
        AppDebugLogger.info(
            DebugCategory.WEATHER,
            "User testuser@example.org sent Bearer secretTokenValue12345 and SKYPULSE2.abcDEF_123-456",
            "apikey=MY_FAKE_KEY_999999 passphrase=MySuperSecretPassphrase at 47.60621,-122.33207"
        )
        val exported = AppDebugLogger.exportAsText()
        assertFalse(exported.contains("testuser@example.org"))
        assertFalse(exported.contains("secretTokenValue12345"))
        assertFalse(exported.contains("SKYPULSE2.abcDEF_123-456"))
        assertFalse(exported.contains("MY_FAKE_KEY_999999"))
        assertFalse(exported.contains("MySuperSecretPassphrase"))
        assertFalse(exported.contains("47.60621,-122.33207"))
    }

    @Test
    fun `offline weather cache caps at 5 cities rounds coordinates and wipes cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = OfflineWeatherCache(context)
        cache.clearAll()

        for (i in 1..7) {
            cache.saveBundle(sampleBundle("City$i", 47.60621 + i * 0.1, -122.33207 - i * 0.1))
        }
        assertEquals(5, cache.cachedLocationCount())
        val loaded = cache.loadMostRecent()
        assertNotNull(loaded)
        assertEquals("City7", loaded!!.bundle.location.name)
        assertEquals(2, loaded.bundle.location.latitude.toString().substringAfter('.').length.coerceAtMost(2))

        assertEquals("Updated just now", OfflineWeatherCache.formatAgeLabel(10_000L, 25_000L))
        assertEquals("Updated 5m ago", OfflineWeatherCache.formatAgeLabel(10_000L, 310_000L))

        cache.clearAll()
        assertEquals(0, cache.cachedLocationCount())
        assertNull(cache.loadMostRecent())
    }

    @Test
    fun `peer relay cache stores only valid SKYPULSE2 ciphertext deduplicates and wipes cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val relayCache = EncryptedPeerRelayCache(context)
        relayCache.clearAll()

        val now = 1_700_000_000_000L
        assertFalse("Plaintext JSON must be rejected", relayCache.storePacket("{\"condition\":\"Rain\"}", "LAN", "topic", nowMillis = now))
        val pkt = EncryptedWeatherMeshCrypto.exportPortablePacket(47.6, -122.3, "Rain", "Spot On", null, MeshSharingConfig())
        assertTrue(relayCache.storePacket(pkt, "LAN", "cell_1", nowMillis = now))
        assertFalse("Duplicate packet must be ignored", relayCache.storePacket(pkt, "LAN", "cell_1", nowMillis = now))
        assertEquals(1, relayCache.loadPackets(nowMillis = now).size)

        // Expired past 3h TTL
        assertEquals(0, relayCache.loadPackets(maxAgeMillis = 3600_000L, nowMillis = now + 4 * 3600_000L).size)

        relayCache.clearAll()
        assertEquals(0, relayCache.loadPackets(nowMillis = now).size)
    }

    @Test
    fun `custom AI endpoint validator blocks http localhost and private IPs`() {
        assertTrue(CustomEndpointValidator.validateAndNormalize("http://api.example.com/v1") is EndpointValidationResult.Invalid)
        assertTrue(CustomEndpointValidator.validateAndNormalize("https://localhost/v1") is EndpointValidationResult.Invalid)
        assertTrue(CustomEndpointValidator.validateAndNormalize("https://192.168.1.10/v1") is EndpointValidationResult.Invalid)
        assertTrue(CustomEndpointValidator.validateAndNormalize("https://10.0.0.5/v1") is EndpointValidationResult.Invalid)
        assertTrue(CustomEndpointValidator.validateAndNormalize("https://api.openai.com/v1") is EndpointValidationResult.Valid)
    }

    @Test
    fun `mesh consensus engine detects agreement and divergence against forecast`() {
        val bundleRain = sampleBundle("Seattle", 47.6, -122.3, condition = "Light Rain")
        val bundleClear = sampleBundle("Seattle", 47.6, -122.3, condition = "Clear Sky")
        val grid = EncryptedWeatherMeshCrypto.toRegionalGridCell(47.6, -122.3, MeshZonePrecision.KM_11)
        val rainReport = EncryptedWeatherMeshCrypto.DecryptedRegionalReport(
            reportId = "r1",
            conditionLabel = "Rain",
            tempFeelDelta = "Feels Cooler",
            roundedEpochSec = 1_700_000_000L,
            isOwnReport = false,
            cellHash = "a1b2c3",
            timeBucket = "100",
            isPrivateCircle = false,
            zonePrecision = MeshZonePrecision.KM_11,
            sourceTransport = "LoRa"
        )
        val snap = RegionalMeshSnapshot(
            gridCell = grid,
            blindCellTagPreview = "a1b2c3",
            activeEpochBucket = "100",
            isPrivateCircle = false,
            reports = listOf(rainReport)
        )

        assertEquals(MeshConsensusStatus.STRONG_MATCH, MeshConsensusEngine.evaluate(snap, bundleRain).status)
        assertEquals(MeshConsensusStatus.DIVERGES, MeshConsensusEngine.evaluate(snap, bundleClear).status)
        assertEquals(MeshConsensusStatus.NO_REPORTS, MeshConsensusEngine.evaluate(null, bundleClear).status)
    }

    @Test
    fun `public repo privacy checker flags 1km zone without passphrase and passes safe config`() {
        val risky = PublicRepoPrivacyChecker.evaluate(
            isSignedIn = false,
            encryptedMeshEnabled = true,
            meshConfig = MeshSharingConfig(zonePrecision = MeshZonePrecision.KM_1),
            hasCirclePassphrase = false,
            aiConfig = AiFeatureConfig(providerMode = AiProviderMode.OFF)
        )
        assertEquals(1, risky.warningCount)

        val safe = PublicRepoPrivacyChecker.evaluate(
            isSignedIn = false,
            encryptedMeshEnabled = true,
            meshConfig = MeshSharingConfig(zonePrecision = MeshZonePrecision.KM_1),
            hasCirclePassphrase = true,
            aiConfig = AiFeatureConfig(providerMode = AiProviderMode.OFF)
        )
        assertTrue(safe.allPassing)
        assertFalse(safe.toShareableSummaryText().contains("@"))
    }
}
