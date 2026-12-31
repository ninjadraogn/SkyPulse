package com.example.data.mesh

import com.example.data.weather.WeatherBundle

enum class MeshConsensusStatus(val label: String) {
    NO_REPORTS("No Nearby Reports"),
    STRONG_MATCH("Matches METAR / Model"),
    PARTIAL_MATCH("Partially Matches"),
    DIVERGES("Diverges from Model")
}

data class MeshConsensusResult(
    val status: MeshConsensusStatus,
    val agreementPercent: Int,
    val matchingReports: Int,
    val totalReports: Int,
    val dominantPeerCondition: String?,
    val headline: String,
    val detail: String
)

/**
 * Compares decrypted anonymous E2EE weather reports against the active forecast / METAR
 * baseline to highlight hyperlocal microclimate agreement or early divergence.
 */
object MeshConsensusEngine {
    fun evaluate(
        snapshot: RegionalMeshSnapshot?,
        bundle: WeatherBundle?
    ): MeshConsensusResult {
        if (snapshot == null || snapshot.totalRecentCount == 0 || snapshot.reports.isEmpty()) {
            return MeshConsensusResult(
                status = MeshConsensusStatus.NO_REPORTS,
                agreementPercent = 0,
                matchingReports = 0,
                totalReports = 0,
                dominantPeerCondition = null,
                headline = "Waiting for nearby encrypted check-ins",
                detail = "Once peer reports arrive over relay, Reticulum, LoRa, or QR, SkyPulse compares them with station telemetry."
            )
        }

        val stationGroup = conditionGroup(bundle?.consensus?.conditionTitle.orEmpty())
        val total = snapshot.reports.size
        val matching = snapshot.reports.count { report ->
            val peerGroup = conditionGroup(report.conditionLabel)
            peerGroup == stationGroup || (peerGroup == "CLOUDY" && stationGroup == "CLEAR") ||
                (peerGroup == "CLEAR" && stationGroup == "CLOUDY")
        }
        val pct = ((matching * 100.0) / total).toInt().coerceIn(0, 100)
        val dominant = snapshot.conditionBreakdown.maxByOrNull { it.second }?.first
        val status = when {
            pct >= 70 -> MeshConsensusStatus.STRONG_MATCH
            pct >= 40 -> MeshConsensusStatus.PARTIAL_MATCH
            else -> MeshConsensusStatus.DIVERGES
        }
        val modelTitle = bundle?.consensus?.conditionTitle ?: "station model"
        val headline = when (status) {
            MeshConsensusStatus.STRONG_MATCH -> "Local peers confirm $modelTitle ($matching/$total)"
            MeshConsensusStatus.PARTIAL_MATCH -> "Mixed sky reports near you ($matching/$total match)"
            MeshConsensusStatus.DIVERGES -> "Heads up: Peers report ${dominant ?: "different conditions"} vs. $modelTitle"
            MeshConsensusStatus.NO_REPORTS -> "No nearby reports"
        }
        val detail = when (status) {
            MeshConsensusStatus.STRONG_MATCH -> "Anonymized ${snapshot.gridCell.precision.shortLabel} reports align with nearby station telemetry."
            MeshConsensusStatus.PARTIAL_MATCH -> "Fast-changing local microclimate or patchy precipitation across your coarse zone."
            MeshConsensusStatus.DIVERGES -> "Ground-truth observations differ from the forecast model — useful early warning for sudden rain, fog, or storms."
            MeshConsensusStatus.NO_REPORTS -> ""
        }
        return MeshConsensusResult(
            status = status,
            agreementPercent = pct,
            matchingReports = matching,
            totalReports = total,
            dominantPeerCondition = dominant,
            headline = headline,
            detail = detail
        )
    }

    private fun conditionGroup(raw: String): String {
        val text = raw.trim().lowercase()
        return when {
            "thunder" in text || "lightning" in text || "storm" in text -> "STORM"
            "snow" in text || "sleet" in text || "blizzard" in text || "flurr" in text || "hail" in text -> "SNOW"
            "rain" in text || "shower" in text || "drizzle" in text || "precip" in text -> "RAIN"
            "fog" in text || "mist" in text || "haze" in text -> "FOG"
            "wind" in text || "gust" in text || "breez" in text -> "WIND"
            "overcast" in text || "cloud" in text -> "CLOUDY"
            else -> "CLEAR"
        }
    }
}
