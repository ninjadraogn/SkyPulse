package com.example.data.mesh

import android.util.Base64
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.math.floor

/**
 * End-to-End Encrypted Anonymous Regional Weather Mesh Cryptography Engine.
 *
 * Security & Privacy Properties:
 * 1. Spatial Anonymization: Exact GPS coordinates are NEVER transmitted. Coordinates are
 *    snapped on-device to the user's chosen grid precision (~1 km / ~5 km / ~11 km / ~25 km)
 *    before key derivation or network use.
 * 2. Blind Area Routing (HMAC-SHA256): Relays and Firestore store only a keyed blind tag
 *    (`cellHash`) so raw city names and coordinates never appear in paths or pub-sub topics.
 * 3. Heavy Key Derivation (PBKDF2-HMAC-SHA256, 100,000 iterations + per-report HKDF-Expand):
 *    Derives a 256-bit rotating 6-hour epoch master key from the coarse grid cell, UTC 6-hour
 *    epoch, and either the Public Regional Mesh domain or an optional user-chosen Private
 *    Circle Passphrase. Each report derives a unique 256-bit AES key from a fresh 128-bit salt.
 * 4. Authenticated Encryption (AES-256-GCM, 96-bit SecureRandom IV, 128-bit auth tag):
 *    Associated Authenticated Data (AAD) binds version, `cellHash`, and `timeBucket` into the
 *    GCM tag so ciphertexts cannot be tampered with or transplanted across regions/epochs.
 * 5. Compact Radio-Ready Wire Format (`SKYPULSE2.`):
 *    Fits inside LoRa/Meshtastic's 228-byte packet limit while carrying identical E2EE guarantees
 *    across HTTPS pub-sub relays, Reticulum LAN/TCP nodes, LoRa radios, and share sheets.
 * 6. Zero-PII Payload & Temporal Fuzzing: Ciphertext contains ONLY strict allowlisted enums
 *    (Condition + optional Temp Feel / Wind / Visibility) and a fuzzed timestamp (5/15/30 min).
 */
object EncryptedWeatherMeshCrypto {
    const val PROTOCOL_VERSION = 1
    const val COMPACT_WIRE_VERSION = 2
    const val COMPACT_PREFIX = "SKYPULSE2."
    const val LEGACY_PREFIX = "SKYPULSE1."
    const val PBKDF2_ITERATIONS = 100_000
    const val EPOCH_DURATION_MS = 6L * 3600L * 1000L // 6-hour rotating key epochs
    const val REPORT_TTL_MS = 3L * 3600L * 1000L     // Default 3-hour visibility window
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12                  // 96-bit standard GCM nonce
    private const val REPORT_SALT_BYTES = 16         // 128-bit per-report salt
    private const val COMPACT_HASH_PREFIX_BYTES = 8  // 64-bit routing tag prefix inside SKYPULSE2
    private const val PUBLIC_MESH_DOMAIN = "SkyPulse-OpenRegionalMesh-v1-ZeroPII"

    val ALLOWED_CONDITIONS: Set<String> = setOf(
        "Clear", "Rain", "Snow", "Fog", "Wind", "Lightning", "Partly Cloudy", "Overcast"
    )
    val ALLOWED_TEMP_FEELS: Set<String> = setOf(
        "Feels Cooler", "Spot On", "Feels Warmer"
    )
    val ALLOWED_WIND_ESTIMATES: Set<String> = setOf(
        "Calm", "Breezy", "Gusty", "Strong"
    )
    val ALLOWED_VISIBILITY_ESTIMATES: Set<String> = setOf(
        "Clear", "Hazy", "Foggy", "Low"
    )

    private val secureRandom = SecureRandom()
    private val epochMasterKeyCache = ConcurrentHashMap<String, ByteArray>()

    data class RegionalGridCell(
        val latBucket: Double,
        val lonBucket: Double,
        val canonicalId: String,
        val displayLabel: String,
        val precision: MeshZonePrecision = MeshZonePrecision.KM_11
    )

    data class EncryptedReportEnvelope(
        val protocolVersion: Int = PROTOCOL_VERSION,
        val cellHash: String,
        val timeBucket: String,
        val ciphertextB64: String,
        val ivB64: String,
        val saltB64: String,
        val ephemeralAuthorHash: String,
        val zonePrecision: MeshZonePrecision = MeshZonePrecision.KM_11
    )

    data class DecryptedRegionalReport(
        val reportId: String,
        val conditionLabel: String,
        val tempFeelDelta: String,
        val roundedEpochSec: Long,
        val isOwnReport: Boolean,
        val cellHash: String,
        val timeBucket: String,
        val isPrivateCircle: Boolean,
        val windEstimate: String? = null,
        val visibilityEstimate: String? = null,
        val zonePrecision: MeshZonePrecision = MeshZonePrecision.KM_11,
        val sourceTransport: String = "Mesh"
    )

    fun clearDerivedKeyCache() {
        epochMasterKeyCache.values.forEach { it.fill(0) }
        epochMasterKeyCache.clear()
    }

    /**
     * Snaps exact coordinates to the configured regional grid precision so exact user location
     * is discarded on-device before any crypto or network step.
     * KM_11 retains legacy `%.1f,%.1f` canonical IDs for backwards compatibility.
     */
    fun toRegionalGridCell(
        latitude: Double,
        longitude: Double,
        precision: MeshZonePrecision = MeshZonePrecision.KM_11
    ): RegionalGridCell {
        val safeLat = latitude.coerceIn(-89.9, 89.9)
        val safeLon = longitude.coerceIn(-180.0, 179.9)
        val step = precision.gridStepDeg
        val latBucket = floor(safeLat / step) * step
        val lonBucket = floor(safeLon / step) * step

        val canonical = when (precision) {
            MeshZonePrecision.KM_1 -> String.format(Locale.US, "p1:%.2f,%.2f", latBucket, lonBucket)
            MeshZonePrecision.KM_5 -> String.format(Locale.US, "p5:%.2f,%.2f", latBucket, lonBucket)
            MeshZonePrecision.KM_11 -> String.format(Locale.US, "%.1f,%.1f", latBucket, lonBucket)
            MeshZonePrecision.KM_25 -> String.format(Locale.US, "p25:%.2f,%.2f", latBucket, lonBucket)
        }
        val coordFmt = if (precision == MeshZonePrecision.KM_11) "%.1f°%s, %.1f°%s (%s zone)"
        else "%.2f°%s, %.2f°%s (%s zone)"
        val latHem = if (latBucket >= 0) "N" else "S"
        val lonHem = if (lonBucket >= 0) "E" else "W"
        val label = String.format(
            Locale.US,
            coordFmt,
            abs(latBucket),
            latHem,
            abs(lonBucket),
            lonHem,
            precision.shortLabel
        )
        return RegionalGridCell(
            latBucket = latBucket,
            lonBucket = lonBucket,
            canonicalId = canonical,
            displayLabel = label,
            precision = precision
        )
    }

    fun currentTimeBucket(nowMillis: Long = System.currentTimeMillis()): String {
        return (nowMillis / EPOCH_DURATION_MS).toString()
    }

    fun previousTimeBucket(nowMillis: Long = System.currentTimeMillis()): String {
        return ((nowMillis / EPOCH_DURATION_MS) - 1L).coerceAtLeast(0L).toString()
    }

    fun computeBlindCellHash(cell: RegionalGridCell, circlePassphrase: String?): String {
        val secretDomain = resolveSecretDomain(circlePassphrase)
        val tagKey = sha256Bytes("SkyPulse-CellTag-v1:$secretDomain".toByteArray(Charsets.UTF_8))
        val hmac = hmacSha256(tagKey, cell.canonicalId.toByteArray(Charsets.UTF_8))
        return hmac.toLowerHex()
    }

    /**
     * Blind pub-sub topic name for Open HTTPS Relays (zero raw lat/lon or city names).
     */
    fun computeOpenRelayTopic(cellHash: String): String {
        return "sp2_${cellHash.take(36)}"
    }

    fun computeEphemeralAuthorHash(uid: String, cellHash: String, timeBucket: String): String {
        val input = "$uid:$cellHash:$timeBucket"
        return sha256Bytes(input.toByteArray(Charsets.UTF_8)).toLowerHex()
    }

    /**
     * Estimates the byte length of a `SKYPULSE2.` packet for current privacy/field settings
     * so users can verify LoRa/Meshtastic 228-byte radio budget compatibility live.
     */
    fun estimateCompactPacketByteLength(config: MeshSharingConfig): Int {
        // Binary header (1+1+8+4+16+12 = 42B) + GCM tag (16B) + JSON payload (~22-64B)
        var jsonBytes = 26 // {"v":2,"c":"Partly Cloudy","m":1700000000} -> shortened keys
        if (config.shareTempFeel) jsonBytes += 18
        if (config.shareWindEstimate) jsonBytes += 12
        if (config.shareVisibilityEstimate) jsonBytes += 12
        val rawBytes = 42 + 16 + jsonBytes
        val b64Bytes = ((rawBytes + 2) / 3) * 4
        return COMPACT_PREFIX.length + b64Bytes
    }

    /**
     * Encrypts a minimal, strictly allowlisted weather observation into an authenticated
     * AES-256-GCM envelope ready for Firestore or decentralized multi-medium relay.
     */
    fun encryptReport(
        uid: String,
        latitude: Double,
        longitude: Double,
        conditionLabel: String,
        tempFeelDelta: String,
        circlePassphrase: String?,
        config: MeshSharingConfig = MeshSharingConfig(),
        windEstimate: String? = null,
        visibilityEstimate: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): EncryptedReportEnvelope {
        require(uid.isNotBlank()) { "Authenticated UID required for ephemeral commitment." }
        val safeCondition = conditionLabel.trim().takeIf { it in ALLOWED_CONDITIONS } ?: "Overcast"
        val safeFeel = if (config.shareTempFeel) {
            tempFeelDelta.trim().takeIf { it in ALLOWED_TEMP_FEELS } ?: "Spot On"
        } else {
            null
        }
        val safeWind = if (config.shareWindEstimate) {
            windEstimate?.trim()?.takeIf { it in ALLOWED_WIND_ESTIMATES }
        } else null
        val safeVis = if (config.shareVisibilityEstimate) {
            visibilityEstimate?.trim()?.takeIf { it in ALLOWED_VISIBILITY_ESTIMATES }
        } else null

        val cell = toRegionalGridCell(latitude, longitude, config.zonePrecision)
        val timeBucket = currentTimeBucket(nowMillis)
        val cellHash = computeBlindCellHash(cell, circlePassphrase)
        val authorHash = computeEphemeralAuthorHash(uid, cellHash, timeBucket)

        val fuzzSec = config.timeFuzzing.intervalSeconds.coerceAtLeast(60L)
        val roundedEpochSec = ((nowMillis / 1000L) / fuzzSec) * fuzzSec

        val plaintextJson = JSONObject().apply {
            put("v", PROTOCOL_VERSION)
            put("c", safeCondition)
            if (safeFeel != null) put("t", safeFeel)
            if (safeWind != null) put("w", safeWind)
            if (safeVis != null) put("i", safeVis)
            put("m", roundedEpochSec)
        }.toString()

        val reportSalt = ByteArray(REPORT_SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }

        val epochMasterKey = deriveOrGetEpochMasterKey(cell, timeBucket, circlePassphrase)
        val reportKeyBytes = derivePerReportAesKey(epochMasterKey, reportSalt, cellHash, timeBucket)

        val aad = buildAad(cellHash, timeBucket)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(reportKeyBytes, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))
        reportKeyBytes.fill(0)

        return EncryptedReportEnvelope(
            protocolVersion = PROTOCOL_VERSION,
            cellHash = cellHash,
            timeBucket = timeBucket,
            ciphertextB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            saltB64 = Base64.encodeToString(reportSalt, Base64.NO_WRAP),
            ephemeralAuthorHash = authorHash,
            zonePrecision = config.zonePrecision
        )
    }

    /**
     * Attempts authenticated AES-256-GCM decryption and strict allowlist verification.
     * Returns null on ANY tampering, wrong passphrase, wrong region/AAD mismatch, or invalid schema.
     */
    fun decryptReport(
        reportId: String,
        envelope: EncryptedReportEnvelope,
        expectedCell: RegionalGridCell,
        circlePassphrase: String?,
        currentUid: String?,
        sourceTransport: String = "Cloud Mesh"
    ): DecryptedRegionalReport? {
        if (envelope.protocolVersion != PROTOCOL_VERSION) return null
        val expectedCellHash = computeBlindCellHash(expectedCell, circlePassphrase)
        if (!constantTimeEquals(envelope.cellHash, expectedCellHash)) return null

        return try {
            val ciphertext = Base64.decode(envelope.ciphertextB64, Base64.NO_WRAP)
            val iv = Base64.decode(envelope.ivB64, Base64.NO_WRAP)
            val reportSalt = Base64.decode(envelope.saltB64, Base64.NO_WRAP)
            if (iv.size != IV_BYTES || reportSalt.size != REPORT_SALT_BYTES || ciphertext.size < 17) {
                return null
            }

            val epochMasterKey = deriveOrGetEpochMasterKey(expectedCell, envelope.timeBucket, circlePassphrase)
            val reportKeyBytes = derivePerReportAesKey(epochMasterKey, reportSalt, envelope.cellHash, envelope.timeBucket)
            val aad = buildAad(envelope.cellHash, envelope.timeBucket)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(reportKeyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            cipher.updateAAD(aad)
            val plaintextBytes = cipher.doFinal(ciphertext)
            reportKeyBytes.fill(0)

            val json = JSONObject(String(plaintextBytes, Charsets.UTF_8))
            if (json.optInt("v", -1) != PROTOCOL_VERSION) return null
            val condition = json.optString("c", "").takeIf { it in ALLOWED_CONDITIONS } ?: return null
            val rawFeel = json.optString("t", "")
            val tempFeel = if (rawFeel.isNotEmpty()) {
                rawFeel.takeIf { it in ALLOWED_TEMP_FEELS } ?: return null
            } else {
                "Hidden"
            }
            val wind = json.optString("w", "").takeIf { it.isNotEmpty() }?.let {
                it.takeIf { w -> w in ALLOWED_WIND_ESTIMATES } ?: return null
            }
            val visibility = json.optString("i", "").takeIf { it.isNotEmpty() }?.let {
                it.takeIf { v -> v in ALLOWED_VISIBILITY_ESTIMATES } ?: return null
            }
            val roundedEpochSec = json.optLong("m", 0L)
            if (roundedEpochSec <= 0L) return null

            val isOwn = !currentUid.isNullOrBlank() &&
                constantTimeEquals(
                    envelope.ephemeralAuthorHash,
                    computeEphemeralAuthorHash(currentUid, envelope.cellHash, envelope.timeBucket)
                )

            DecryptedRegionalReport(
                reportId = reportId,
                conditionLabel = condition,
                tempFeelDelta = tempFeel,
                roundedEpochSec = roundedEpochSec,
                isOwnReport = isOwn,
                cellHash = envelope.cellHash,
                timeBucket = envelope.timeBucket,
                isPrivateCircle = !circlePassphrase.isNullOrBlank(),
                windEstimate = wind,
                visibilityEstimate = visibility,
                zonePrecision = expectedCell.precision,
                sourceTransport = sourceTransport
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Compact account-free wire format (`SKYPULSE2.<base64url>`).
     * Binary layout: [1B ver=2][1B precision][8B hashPrefix][4B epochInt][16B salt][12B IV][ciphertext+tag]
     * Small enough to ride natively inside Meshtastic LoRa packets (<228 B), Reticulum frames,
     * HTTPS pub-sub relays, SMS, or Signal.
     */
    fun exportPortablePacket(
        latitude: Double,
        longitude: Double,
        conditionLabel: String,
        tempFeelDelta: String,
        circlePassphrase: String?,
        config: MeshSharingConfig = MeshSharingConfig(),
        windEstimate: String? = null,
        visibilityEstimate: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val envelope = encryptReport(
            uid = "portable_account_free",
            latitude = latitude,
            longitude = longitude,
            conditionLabel = conditionLabel,
            tempFeelDelta = tempFeelDelta,
            circlePassphrase = circlePassphrase,
            config = config,
            windEstimate = windEstimate,
            visibilityEstimate = visibilityEstimate,
            nowMillis = nowMillis
        )
        val hashPrefix = envelope.cellHash.hexToBytes().copyOf(COMPACT_HASH_PREFIX_BYTES)
        val epochInt = envelope.timeBucket.toIntOrNull() ?: 0
        val salt = Base64.decode(envelope.saltB64, Base64.NO_WRAP)
        val iv = Base64.decode(envelope.ivB64, Base64.NO_WRAP)
        val ct = Base64.decode(envelope.ciphertextB64, Base64.NO_WRAP)

        val buf = ByteBuffer.allocate(1 + 1 + COMPACT_HASH_PREFIX_BYTES + 4 + salt.size + iv.size + ct.size)
        buf.put(COMPACT_WIRE_VERSION.toByte())
        buf.put(config.zonePrecision.wireCode)
        buf.put(hashPrefix)
        buf.putInt(epochInt)
        buf.put(salt)
        buf.put(iv)
        buf.put(ct)

        val encoded = Base64.encodeToString(
            buf.array(),
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
        )
        return "$COMPACT_PREFIX$encoded"
    }

    /**
     * Verifies and decrypts either compact `SKYPULSE2.` or legacy `SKYPULSE1.` packets.
     * Fails closed (returns null) if tampered, expired, wrong zone, or mismatched passphrase.
     */
    fun importPortablePacket(
        rawInput: String,
        expectedLatitude: Double,
        expectedLongitude: Double,
        circlePassphrase: String?,
        expectedConfig: MeshSharingConfig = MeshSharingConfig(),
        sourceTransport: String = "Share Packet",
        nowMillis: Long = System.currentTimeMillis()
    ): DecryptedRegionalReport? {
        val trimmed = rawInput.trim()
        val v2Match = Regex("SKYPULSE2\\.[A-Za-z0-9_\\-=]+").find(trimmed)?.value
        if (v2Match != null) {
            return importCompactV2Packet(
                token = v2Match,
                expectedLatitude = expectedLatitude,
                expectedLongitude = expectedLongitude,
                circlePassphrase = circlePassphrase,
                expectedConfig = expectedConfig,
                sourceTransport = sourceTransport,
                nowMillis = nowMillis
            )
        }
        val v1Match = Regex("SKYPULSE1\\.[A-Za-z0-9_\\-=]+").find(trimmed)?.value ?: return null
        return importLegacyV1Packet(
            token = v1Match,
            expectedLatitude = expectedLatitude,
            expectedLongitude = expectedLongitude,
            circlePassphrase = circlePassphrase,
            maxAgeMillis = expectedConfig.reportLifetime.durationMillis,
            sourceTransport = sourceTransport,
            nowMillis = nowMillis
        )
    }

    private fun importCompactV2Packet(
        token: String,
        expectedLatitude: Double,
        expectedLongitude: Double,
        circlePassphrase: String?,
        expectedConfig: MeshSharingConfig,
        sourceTransport: String,
        nowMillis: Long
    ): DecryptedRegionalReport? {
        return try {
            val b64 = token.removePrefix(COMPACT_PREFIX)
            val raw = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_PADDING)
            val minSize = 1 + 1 + COMPACT_HASH_PREFIX_BYTES + 4 + REPORT_SALT_BYTES + IV_BYTES + 17
            if (raw.size < minSize) return null

            val buf = ByteBuffer.wrap(raw)
            val ver = buf.get().toInt() and 0xFF
            if (ver != COMPACT_WIRE_VERSION) return null
            val precision = MeshZonePrecision.fromWireCode(buf.get())
            val hashPrefix = ByteArray(COMPACT_HASH_PREFIX_BYTES).also { buf.get(it) }
            val epochInt = buf.getInt()
            val salt = ByteArray(REPORT_SALT_BYTES).also { buf.get(it) }
            val iv = ByteArray(IV_BYTES).also { buf.get(it) }
            val ct = ByteArray(buf.remaining()).also { buf.get(it) }

            val timeBucket = epochInt.toString()
            val validBuckets = setOf(currentTimeBucket(nowMillis), previousTimeBucket(nowMillis))
            if (timeBucket !in validBuckets) return null

            val cell = toRegionalGridCell(expectedLatitude, expectedLongitude, precision)
            val expectedCellHash = computeBlindCellHash(cell, circlePassphrase)
            val expectedPrefix = expectedCellHash.hexToBytes().copyOf(COMPACT_HASH_PREFIX_BYTES)
            if (!MessageDigest.isEqual(hashPrefix, expectedPrefix)) return null

            val envelope = EncryptedReportEnvelope(
                protocolVersion = PROTOCOL_VERSION,
                cellHash = expectedCellHash,
                timeBucket = timeBucket,
                ciphertextB64 = Base64.encodeToString(ct, Base64.NO_WRAP),
                ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
                saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                ephemeralAuthorHash = "",
                zonePrecision = precision
            )

            val decrypted = decryptReport(
                reportId = "peer_${sha256Bytes(raw).toLowerHex().take(12)}",
                envelope = envelope,
                expectedCell = cell,
                circlePassphrase = circlePassphrase,
                currentUid = null,
                sourceTransport = sourceTransport
            ) ?: return null

            val minEpochSec = (nowMillis - expectedConfig.reportLifetime.durationMillis) / 1000L
            if (decrypted.roundedEpochSec < minEpochSec) null else decrypted
        } catch (_: Exception) {
            null
        }
    }

    private fun importLegacyV1Packet(
        token: String,
        expectedLatitude: Double,
        expectedLongitude: Double,
        circlePassphrase: String?,
        maxAgeMillis: Long,
        sourceTransport: String,
        nowMillis: Long
    ): DecryptedRegionalReport? {
        return try {
            val payloadB64 = token.removePrefix(LEGACY_PREFIX)
            val rawJson = String(Base64.decode(payloadB64, Base64.URL_SAFE), Charsets.UTF_8)
            val obj = JSONObject(rawJson)
            val cell = toRegionalGridCell(expectedLatitude, expectedLongitude, MeshZonePrecision.KM_11)
            val envelope = EncryptedReportEnvelope(
                protocolVersion = obj.optInt("v", -1),
                cellHash = obj.optString("h", ""),
                timeBucket = obj.optString("b", ""),
                ciphertextB64 = obj.optString("c", ""),
                ivB64 = obj.optString("i", ""),
                saltB64 = obj.optString("s", ""),
                ephemeralAuthorHash = "",
                zonePrecision = MeshZonePrecision.KM_11
            )
            val validBuckets = setOf(currentTimeBucket(nowMillis), previousTimeBucket(nowMillis))
            if (envelope.timeBucket !in validBuckets) return null

            val decrypted = decryptReport(
                reportId = "peer_${envelope.ivB64.take(10)}",
                envelope = envelope,
                expectedCell = cell,
                circlePassphrase = circlePassphrase,
                currentUid = null,
                sourceTransport = sourceTransport
            ) ?: return null

            val minEpochSec = (nowMillis - maxAgeMillis) / 1000L
            if (decrypted.roundedEpochSec < minEpochSec) null else decrypted
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveSecretDomain(circlePassphrase: String?): String {
        val trimmed = circlePassphrase?.trim().orEmpty()
        return if (trimmed.isNotEmpty()) {
            "SkyPulse-PrivateCircle-v1:$trimmed"
        } else {
            PUBLIC_MESH_DOMAIN
        }
    }

    private fun deriveOrGetEpochMasterKey(
        cell: RegionalGridCell,
        timeBucket: String,
        circlePassphrase: String?
    ): ByteArray {
        val secretDomain = resolveSecretDomain(circlePassphrase)
        val cacheKey = sha256Bytes("$secretDomain|${cell.canonicalId}|$timeBucket".toByteArray(Charsets.UTF_8)).toLowerHex()
        epochMasterKeyCache[cacheKey]?.let { return it }

        if (epochMasterKeyCache.size >= 24) {
            clearDerivedKeyCache()
        }

        val salt = sha256Bytes("SkyPulse-PBKDF2-v1:${cell.canonicalId}:$timeBucket".toByteArray(Charsets.UTF_8))
        val spec = PBEKeySpec(secretDomain.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        epochMasterKeyCache[cacheKey] = derived
        return derived
    }

    private fun derivePerReportAesKey(
        epochMasterKey: ByteArray,
        reportSalt: ByteArray,
        cellHash: String,
        timeBucket: String
    ): ByteArray {
        val info = "SkyPulse-ReportKey-v1:$cellHash:$timeBucket".toByteArray(Charsets.UTF_8)
        val combined = ByteArray(reportSalt.size + info.size)
        System.arraycopy(reportSalt, 0, combined, 0, reportSalt.size)
        System.arraycopy(info, 0, combined, reportSalt.size, info.size)
        return hmacSha256(epochMasterKey, combined)
    }

    private fun buildAad(cellHash: String, timeBucket: String): ByteArray {
        return "SkyPulse-AAD-v$PROTOCOL_VERSION:$cellHash:$timeBucket".toByteArray(Charsets.UTF_8)
    }

    private fun sha256Bytes(data: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(data)
    }

    private fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(message)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    private fun ByteArray.toLowerHex(): String {
        val hexChars = "0123456789abcdef"
        val out = StringBuilder(size * 2)
        for (byte in this) {
            val v = byte.toInt() and 0xFF
            out.append(hexChars[v ushr 4])
            out.append(hexChars[v and 0x0F])
        }
        return out.toString()
    }

    private fun String.hexToBytes(): ByteArray {
        val len = length / 2
        val out = ByteArray(len)
        for (i in 0 until len) {
            val hi = Character.digit(this[i * 2], 16).coerceAtLeast(0)
            val lo = Character.digit(this[i * 2 + 1], 16).coerceAtLeast(0)
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
