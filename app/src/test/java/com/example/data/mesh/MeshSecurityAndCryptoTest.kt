package com.example.data.mesh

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
class MeshSecurityAndCryptoTest {

    private val testLat = 47.60621
    private val testLon = -122.33207

    @Test
    fun `compact SKYPULSE2 packet round-trips across all zone precisions under LoRa limit`() {
        for (precision in MeshZonePrecision.entries) {
            val cfg = MeshSharingConfig(
                zonePrecision = precision,
                shareTempFeel = true,
                shareWindEstimate = true,
                shareVisibilityEstimate = true
            )
            val packet = EncryptedWeatherMeshCrypto.exportPortablePacket(
                latitude = testLat,
                longitude = testLon,
                conditionLabel = "Rain",
                tempFeelDelta = "Feels Cooler",
                circlePassphrase = "strong-test-passphrase",
                config = cfg,
                windEstimate = "Gusty",
                visibilityEstimate = "Hazy"
            )
            assertTrue("Expected SKYPULSE2 prefix", packet.startsWith(EncryptedWeatherMeshCrypto.COMPACT_PREFIX))
            assertTrue(
                "Expected compact packet < 228 bytes for LoRa, got ${packet.toByteArray().size}",
                packet.toByteArray().size < 228
            )
            assertFalse("Exact latitude must never appear", packet.contains("47.606"))
            assertFalse("Exact longitude must never appear", packet.contains("122.332"))

            val decrypted = EncryptedWeatherMeshCrypto.importPortablePacket(
                rawInput = packet,
                expectedLatitude = testLat,
                expectedLongitude = testLon,
                circlePassphrase = "strong-test-passphrase",
                expectedConfig = cfg,
                sourceTransport = "Test"
            )
            assertNotNull("Expected successful decrypt for $precision", decrypted)
            assertEquals("Rain", decrypted!!.conditionLabel)
            assertEquals("Feels Cooler", decrypted.tempFeelDelta)
            assertEquals("Gusty", decrypted.windEstimate)
            assertEquals("Hazy", decrypted.visibilityEstimate)
            assertEquals(precision, decrypted.zonePrecision)
        }
    }

    @Test
    fun `wrong passphrase is rejected by AES-256-GCM authentication`() {
        val cfg = MeshSharingConfig(zonePrecision = MeshZonePrecision.KM_1)
        val packet = EncryptedWeatherMeshCrypto.exportPortablePacket(
            latitude = testLat,
            longitude = testLon,
            conditionLabel = "Lightning",
            tempFeelDelta = "Spot On",
            circlePassphrase = "correct-circle-passphrase",
            config = cfg
        )
        val wrong = EncryptedWeatherMeshCrypto.importPortablePacket(
            rawInput = packet,
            expectedLatitude = testLat,
            expectedLongitude = testLon,
            circlePassphrase = "wrong-circle-passphrase",
            expectedConfig = cfg
        )
        assertNull(wrong)
    }

    @Test
    fun `tampered SKYPULSE2 packet is rejected`() {
        val cfg = MeshSharingConfig(zonePrecision = MeshZonePrecision.KM_11)
        val packet = EncryptedWeatherMeshCrypto.exportPortablePacket(
            latitude = testLat,
            longitude = testLon,
            conditionLabel = "Clear",
            tempFeelDelta = "Spot On",
            circlePassphrase = null,
            config = cfg
        )
        val chars = packet.toCharArray()
        val idx = chars.lastIndex - 3
        chars[idx] = if (chars[idx] == 'A') 'B' else 'A'
        val tampered = String(chars)

        val result = EncryptedWeatherMeshCrypto.importPortablePacket(
            rawInput = tampered,
            expectedLatitude = testLat,
            expectedLongitude = testLon,
            circlePassphrase = null,
            expectedConfig = cfg
        )
        assertNull(result)
    }

    @Test
    fun `packet from distant zone is rejected`() {
        val cfg = MeshSharingConfig(zonePrecision = MeshZonePrecision.KM_11)
        val packet = EncryptedWeatherMeshCrypto.exportPortablePacket(
            latitude = 47.60621,
            longitude = -122.33207,
            conditionLabel = "Snow",
            tempFeelDelta = "Feels Cooler",
            circlePassphrase = null,
            config = cfg
        )
        val wrongZone = EncryptedWeatherMeshCrypto.importPortablePacket(
            rawInput = packet,
            expectedLatitude = 34.0522,
            expectedLongitude = -118.2437,
            circlePassphrase = null,
            expectedConfig = cfg
        )
        assertNull(wrongZone)
    }

    @Test
    fun `mesh config strictly rejects cleartext http public relay URLs`() {
        val unsafe = MeshSharingConfig(
            openRelayEnabled = true,
            openRelayBaseUrl = "http://insecure.example.com"
        ).normalized()
        assertTrue(
            "Expected sanitized relay URL to enforce HTTPS or fallback, got ${unsafe.openRelayBaseUrl}",
            unsafe.openRelayBaseUrl.startsWith("https://")
        )
    }

    @Test
    fun `offline QR encoder creates non-null bitmap for SKYPULSE2 packet`() {
        val cfg = MeshSharingConfig(zonePrecision = MeshZonePrecision.KM_5)
        val packet = EncryptedWeatherMeshCrypto.exportPortablePacket(
            latitude = testLat,
            longitude = testLon,
            conditionLabel = "Fog",
            tempFeelDelta = "Spot On",
            circlePassphrase = null,
            config = cfg
        )
        val bitmap = MeshQrCodeEncoder.encodeToBitmap(packet, sizePx = 256)
        assertNotNull(bitmap)
        assertEquals(256, bitmap!!.width)
        assertEquals(256, bitmap.height)
    }
}
