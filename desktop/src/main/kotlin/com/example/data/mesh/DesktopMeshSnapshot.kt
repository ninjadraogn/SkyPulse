package com.example.data.mesh

import com.example.desktop.platform.WindowsJsonStore
import org.json.JSONArray
import org.json.JSONObject

data class RegionalMeshSnapshot(
    val gridCell: EncryptedWeatherMeshCrypto.RegionalGridCell,
    val blindCellTagPreview: String,
    val activeEpochBucket: String,
    val isPrivateCircle: Boolean,
    val reports: List<EncryptedWeatherMeshCrypto.DecryptedRegionalReport>,
    val rejectedCiphertextCount: Int = 0
) {
    val totalRecentCount: Int get() = reports.size
    val otherUsersCount: Int get() = reports.count { !it.isOwnReport }
    val ownActiveReport: EncryptedWeatherMeshCrypto.DecryptedRegionalReport?
        get() = reports.firstOrNull { it.isOwnReport }

    val conditionBreakdown: List<Pair<String, Int>>
        get() = reports
            .groupingBy { it.conditionLabel }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
}

/**
 * Local store-and-forward cache for compact `SKYPULSE2.` encrypted weather mesh packets.
 * Stores strictly encrypted, expiring packets (no plaintext PII) in `%APPDATA%\SkyPulse\`.
 */
class DesktopPeerRelayCache(private val store: WindowsJsonStore) {
    private companion object {
        const val KEY_PACKETS = "relay_packets_json"
        const val MAX_PACKETS = 64
    }

    fun savePacket(packet: String, nowMillis: Long = System.currentTimeMillis()) {
        val clean = packet.trim()
        if (clean.isEmpty()) return
        val existing = loadPacketsWithTimestamps().filterNot { it.first == clean }.toMutableList()
        existing.add(0, clean to nowMillis)
        val arr = JSONArray().apply {
            existing.take(MAX_PACKETS).forEach { (pkt, ts) ->
                put(JSONObject().put("p", pkt).put("t", ts))
            }
        }
        store.putString(KEY_PACKETS, arr.toString())
    }

    fun loadRecentPackets(
        ttlMillis: Long = EncryptedWeatherMeshCrypto.REPORT_TTL_MS,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        return loadPacketsWithTimestamps()
            .filter { nowMillis - it.second in 0..ttlMillis }
            .map { it.first }
    }

    fun clearAll() = store.clearAll()

    private fun loadPacketsWithTimestamps(): List<Pair<String, Long>> {
        val raw = store.getString(KEY_PACKETS) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val p = o.optString("p")
                    val t = o.optLong("t")
                    if (p.isNotBlank()) add(p to t)
                }
            }
        }.getOrDefault(emptyList())
    }
}
