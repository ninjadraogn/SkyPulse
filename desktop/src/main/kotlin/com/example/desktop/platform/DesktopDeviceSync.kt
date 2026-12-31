package com.example.desktop.platform

import com.example.data.alerts.AlertScheduleConfig
import com.example.data.weather.CommunityNetworkId
import com.example.data.weather.ForecastSource
import com.example.data.weather.GeoLocation
import com.example.data.weather.RadarPalettePreset
import com.example.data.weather.StationWeightConfig
import com.example.data.weather.SummaryTone
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Zero-account, zero-server, end-to-end encrypted cross-device sync payload
 * designed to work identically across Android, Windows, and Linux.
 *
 * Strictly omits personal info, API keys, and OAuth tokens.
 */
data class DeviceSyncBundle(
    val schemaVersion: Int = SCHEMA_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val savedLocations: List<GeoLocation>,
    val useFahrenheit: Boolean = true,
    val useMph: Boolean = true,
    val darkTheme: Boolean = true,
    val forecastSource: ForecastSource = ForecastSource.AUTO_CONSENSUS,
    val summaryTone: SummaryTone = SummaryTone.FRIENDLY,
    val radarPalette: RadarPalettePreset = RadarPalettePreset.CLASSIC_NWS,
    val weights: StationWeightConfig = StationWeightConfig(),
    val enabledCommunityNetworks: Set<CommunityNetworkId> = CommunityNetworkId.defaultEnabledSet,
    val alertScheduleConfig: AlertScheduleConfig = AlertScheduleConfig(),
    val autoCheckUpdates: Boolean = true
) {
    companion object {
        const val SCHEMA_VERSION = 1
    }
}

/**
 * Encrypts & decrypts portable SkyPulse cross-device sync codes (`SKYPULSE_SYNC1.<base64url>`)
 * and `.skypulse` backup files using AES-256-GCM + PBKDF2-HMAC-SHA256 (100,000 iterations).
 *
 * Works completely offline or over any sync method you already use (Syncthing, USB, email,
 * Nextcloud, Google Drive, OneDrive, or copy-paste) with zero Google Cloud / OAuth setup.
 */
object DesktopDeviceSync {
    const val SYNC_PREFIX = "SKYPULSE_SYNC1."
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private val AAD = "SkyPulse-CrossDeviceSync-v1".toByteArray(Charsets.UTF_8)
    private val secureRandom = SecureRandom()

    fun encryptToSyncCode(bundle: DeviceSyncBundle, passphrase: String): Result<String> {
        val cleanPass = passphrase.trim()
        if (cleanPass.length < 4) {
            return Result.failure(IllegalArgumentException("Choose a sync passphrase of at least 4 characters."))
        }
        return runCatching {
            val plaintext = encodeBundleJson(bundle).toString().toByteArray(Charsets.UTF_8)
            val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
            val key = deriveKey(cleanPass, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(AAD)
            val ct = cipher.doFinal(plaintext)
            plaintext.fill(0)

            val packed = ByteArray(salt.size + iv.size + ct.size)
            System.arraycopy(salt, 0, packed, 0, salt.size)
            System.arraycopy(iv, 0, packed, salt.size, iv.size)
            System.arraycopy(ct, 0, packed, salt.size + iv.size, ct.size)

            SYNC_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(packed)
        }
    }

    fun decryptFromSyncCode(syncCode: String, passphrase: String): Result<DeviceSyncBundle> {
        val cleanCode = syncCode.trim()
        val cleanPass = passphrase.trim()
        if (!cleanCode.startsWith(SYNC_PREFIX)) {
            return Result.failure(IllegalArgumentException("Invalid sync code (must start with SKYPULSE_SYNC1.)."))
        }
        if (cleanPass.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter the sync passphrase used to export this code."))
        }
        return runCatching {
            val b64 = cleanCode.removePrefix(SYNC_PREFIX).trim()
            val packed = Base64.getUrlDecoder().decode(b64)
            if (packed.size <= SALT_BYTES + IV_BYTES + 16) {
                throw IllegalArgumentException("Sync code is incomplete or corrupted.")
            }
            val salt = packed.copyOfRange(0, SALT_BYTES)
            val iv = packed.copyOfRange(SALT_BYTES, SALT_BYTES + IV_BYTES)
            val ct = packed.copyOfRange(SALT_BYTES + IV_BYTES, packed.size)
            val key = deriveKey(cleanPass, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(AAD)
            val plaintext = cipher.doFinal(ct)
            val json = JSONObject(String(plaintext, Charsets.UTF_8))
            plaintext.fill(0)
            decodeBundleJson(json)
        }.recoverCatching { err ->
            if (err is javax.crypto.AEADBadTagException) {
                throw SecurityException("Wrong passphrase or tampered sync code.")
            }
            throw err
        }
    }

    fun exportToFile(file: File, bundle: DeviceSyncBundle, passphrase: String): Result<File> {
        return encryptToSyncCode(bundle, passphrase).mapCatching { code ->
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            file.writeText(code, Charsets.UTF_8)
            file
        }
    }

    fun importFromFile(file: File, passphrase: String): Result<DeviceSyncBundle> {
        if (!file.exists()) {
            return Result.failure(IllegalArgumentException("Backup file not found."))
        }
        return runCatching { file.readText(Charsets.UTF_8) }
            .fold(
                onSuccess = { text -> decryptFromSyncCode(text, passphrase) },
                onFailure = { Result.failure(it) }
            )
    }

    fun mergeLocations(existing: List<GeoLocation>, incoming: List<GeoLocation>): List<GeoLocation> {
        val out = existing.toMutableList()
        incoming.forEach { loc ->
            val duplicate = out.any {
                it.name.equals(loc.name, ignoreCase = true) && it.region.equals(loc.region, ignoreCase = true)
            }
            if (!duplicate) out.add(loc)
        }
        return out.take(12)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun encodeBundleJson(b: DeviceSyncBundle): JSONObject {
        val locs = JSONArray().apply {
            b.savedLocations.take(12).forEach { loc ->
                put(
                    JSONObject()
                        .put("name", loc.name.take(64))
                        .put("region", loc.region.take(64))
                        .put("country", loc.country.take(64))
                        .put("lat", kotlin.math.round(loc.latitude * 100.0) / 100.0)
                        .put("lon", kotlin.math.round(loc.longitude * 100.0) / 100.0)
                        .put("tz", loc.timezone.take(48))
                )
            }
        }
        val nets = JSONArray().apply {
            b.enabledCommunityNetworks.forEach { put(it.name) }
        }
        val w = JSONObject()
            .put("metar", b.weights.metarWeight)
            .put("ecmwf", b.weights.ecmwfWeight)
            .put("gfs", b.weights.gfsWeight)
            .put("icon", b.weights.iconWeight)
            .put("pws", b.weights.personalStationWeight)
            .put("comm", b.weights.communityWeight)
        val s = b.alertScheduleConfig.sanitized
        val sched = JSONObject()
            .put("dailyBriefing", s.dailyBriefingEnabled)
            .put("briefingHour", s.briefingHour)
            .put("briefingMinute", s.briefingMinute)
            .put("quietEnabled", s.quietHoursEnabled)
            .put("quietStart", s.quietStartHour)
            .put("quietEnd", s.quietEndHour)
            .put("bypassExtreme", s.bypassQuietForExtreme)

        return JSONObject()
            .put("v", b.schemaVersion)
            .put("ts", b.exportedAtMillis)
            .put("locations", locs)
            .put("useF", b.useFahrenheit)
            .put("useMph", b.useMph)
            .put("dark", b.darkTheme)
            .put("source", b.forecastSource.name)
            .put("tone", b.summaryTone.name)
            .put("palette", b.radarPalette.name)
            .put("weights", w)
            .put("networks", nets)
            .put("schedule", sched)
            .put("autoUpdate", b.autoCheckUpdates)
    }

    private fun decodeBundleJson(json: JSONObject): DeviceSyncBundle {
        val locsArr = json.optJSONArray("locations") ?: JSONArray()
        val locs = buildList {
            for (i in 0 until locsArr.length()) {
                val o = locsArr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isNotEmpty()) {
                    add(
                        GeoLocation(
                            name = name,
                            region = o.optString("region", ""),
                            country = o.optString("country", ""),
                            latitude = o.optDouble("lat", 0.0).coerceIn(-90.0, 90.0),
                            longitude = o.optDouble("lon", 0.0).coerceIn(-180.0, 180.0),
                            timezone = o.optString("tz", "auto")
                        )
                    )
                }
            }
        }
        val netsArr = json.optJSONArray("networks")
        val nets = if (netsArr != null) {
            buildSet {
                for (i in 0 until netsArr.length()) {
                    CommunityNetworkId.entries.firstOrNull { it.name == netsArr.optString(i) }?.let(::add)
                }
            }
        } else {
            CommunityNetworkId.defaultEnabledSet
        }
        val wObj = json.optJSONObject("weights")
        val weights = if (wObj != null) {
            StationWeightConfig(
                metarWeight = wObj.optDouble("metar", 1.6).coerceIn(0.0, 3.0),
                ecmwfWeight = wObj.optDouble("ecmwf", 1.0).coerceIn(0.0, 3.0),
                gfsWeight = wObj.optDouble("gfs", 1.0).coerceIn(0.0, 3.0),
                iconWeight = wObj.optDouble("icon", 1.0).coerceIn(0.0, 3.0),
                personalStationWeight = wObj.optDouble("pws", 2.5).coerceIn(0.0, 3.0),
                communityWeight = wObj.optDouble("comm", 0.85).coerceIn(0.0, 3.0)
            )
        } else {
            StationWeightConfig()
        }
        val sObj = json.optJSONObject("schedule")
        val sched = if (sObj != null) {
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

        return DeviceSyncBundle(
            schemaVersion = json.optInt("v", DeviceSyncBundle.SCHEMA_VERSION),
            exportedAtMillis = json.optLong("ts", System.currentTimeMillis()),
            savedLocations = locs,
            useFahrenheit = json.optBoolean("useF", true),
            useMph = json.optBoolean("useMph", true),
            darkTheme = json.optBoolean("dark", true),
            forecastSource = ForecastSource.entries.firstOrNull { it.name == json.optString("source") } ?: ForecastSource.AUTO_CONSENSUS,
            summaryTone = SummaryTone.entries.firstOrNull { it.name == json.optString("tone") } ?: SummaryTone.FRIENDLY,
            radarPalette = RadarPalettePreset.entries.firstOrNull { it.name == json.optString("palette") } ?: RadarPalettePreset.CLASSIC_NWS,
            weights = weights,
            enabledCommunityNetworks = nets,
            alertScheduleConfig = sched,
            autoCheckUpdates = json.optBoolean("autoUpdate", true)
        )
    }
}
