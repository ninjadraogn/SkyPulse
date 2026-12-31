package com.example.data.mesh

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

private const val RELAY_CACHE_PREFS = "skypulse_mesh_relay_cache"
private const val KEY_RELAY_PACKETS = "relay_packets_json"
private const val MAX_RELAY_PACKETS = 60

data class CachedRelayPacket(
    val packetHash: String,
    val compactPacket: String,
    val receivedAtMillis: Long,
    val sourceTransport: String,
    val topicHint: String
)

/**
 * Reticulum/Meshtastic-style Store-and-Forward Peer Packet Relay Cache.
 *
 * Stores ONLY opaque, already-encrypted `SKYPULSE2.` ciphertexts (zero plaintext weather
 * conditions, coordinates, or user identifiers). Excluded from Android backups.
 * Deduplicates by SHA-256 hash, caps at 60 packets, and prunes entries past the configured TTL.
 */
class EncryptedPeerRelayCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        RELAY_CACHE_PREFS,
        Context.MODE_PRIVATE
    )

    fun storePacket(
        compactPacket: String,
        sourceTransport: String,
        topicHint: String,
        maxAgeMillis: Long = EncryptedWeatherMeshCrypto.REPORT_TTL_MS,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val clean = compactPacket.trim()
        if (!clean.startsWith(EncryptedWeatherMeshCrypto.COMPACT_PREFIX) || clean.length > 512) {
            return false
        }
        val hash = sha256Hex(clean)
        val existing = loadPackets(maxAgeMillis, nowMillis)
        if (existing.any { it.packetHash == hash }) return false

        val updated = (listOf(
            CachedRelayPacket(
                packetHash = hash,
                compactPacket = clean,
                receivedAtMillis = nowMillis,
                sourceTransport = sourceTransport.take(24),
                topicHint = topicHint.filter { it.isLetterOrDigit() || it == '_' }.take(40)
            )
        ) + existing).take(MAX_RELAY_PACKETS)

        saveAll(updated)
        return true
    }

    fun loadPackets(
        maxAgeMillis: Long = EncryptedWeatherMeshCrypto.REPORT_TTL_MS,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CachedRelayPacket> {
        val raw = prefs.getString(KEY_RELAY_PACKETS, null) ?: return emptyList()
        val cutoff = nowMillis - maxAgeMillis.coerceIn(60_000L, 6L * 3600L * 1000L)
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val ts = o.optLong("ts", 0L)
                    val pkt = o.optString("pkt", "")
                    if (ts >= cutoff && pkt.startsWith(EncryptedWeatherMeshCrypto.COMPACT_PREFIX)) {
                        add(
                            CachedRelayPacket(
                                packetHash = o.optString("hash", sha256Hex(pkt)),
                                compactPacket = pkt,
                                receivedAtMillis = ts,
                                sourceTransport = o.optString("src", "Mesh"),
                                topicHint = o.optString("topic", "")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun countUnexpired(maxAgeMillis: Long = EncryptedWeatherMeshCrypto.REPORT_TTL_MS): Int {
        return loadPackets(maxAgeMillis).size
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun saveAll(packets: List<CachedRelayPacket>) {
        val arr = JSONArray()
        packets.forEach { p ->
            arr.put(
                JSONObject()
                    .put("hash", p.packetHash)
                    .put("pkt", p.compactPacket)
                    .put("ts", p.receivedAtMillis)
                    .put("src", p.sourceTransport)
                    .put("topic", p.topicHint)
            )
        }
        prefs.edit().putString(KEY_RELAY_PACKETS, arr.toString()).apply()
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        return buildString(bytes.size * 2) {
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                append(hex[v ushr 4])
                append(hex[v and 0x0F])
            }
        }
    }
}
