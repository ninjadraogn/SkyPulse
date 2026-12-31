package com.example.data.weather

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Historical lookback windows for looping past NEXRAD composite radar frames
 * to analyze storm evolution, intensification, and movement vectors.
 */
enum class HistoricalLookbackWindow(
    val shortLabel: String,
    val title: String,
    val totalMinutes: Int,
    val stepMinutes: Int
) {
    PAST_1H(
        shortLabel = "1H",
        title = "Past 1 Hour (5m step)",
        totalMinutes = 50,
        stepMinutes = 5
    ),
    PAST_2H(
        shortLabel = "2H",
        title = "Past 2 Hours (10m step)",
        totalMinutes = 120,
        stepMinutes = 10
    ),
    PAST_3H(
        shortLabel = "3H",
        title = "Past 3 Hours (15m step)",
        totalMinutes = 180,
        stepMinutes = 15
    ),
    PAST_6H(
        shortLabel = "6H",
        title = "Past 6 Hours (30m step)",
        totalMinutes = 360,
        stepMinutes = 30
    ),
    PAST_12H(
        shortLabel = "12H",
        title = "Past 12 Hours (1h step)",
        totalMinutes = 720,
        stepMinutes = 60
    ),
    PAST_24H(
        shortLabel = "24H",
        title = "Past 24 Hours (2h step)",
        totalMinutes = 1440,
        stepMinutes = 120
    )
}

enum class HistoricalLoopDirection(val label: String) {
    FORWARD("Loop"),
    PING_PONG("Bounce")
}

/**
 * Optional A-B loop bracket allowing users to isolate a specific historical time slice
 * (e.g., storm initiation or supercell hook formation) and continuously loop only those frames.
 */
data class HistoricalLoopRange(
    val startIndex: Int = 0,
    val endIndex: Int = Int.MAX_VALUE
) {
    fun normalized(frameCount: Int): HistoricalLoopRange {
        if (frameCount <= 0) return HistoricalLoopRange(0, 0)
        val last = frameCount - 1
        val safeStart = startIndex.coerceIn(0, last)
        val safeEnd = endIndex.coerceIn(safeStart, last)
        return HistoricalLoopRange(safeStart, safeEnd)
    }

    fun isCustomRange(frameCount: Int): Boolean {
        if (frameCount <= 1) return false
        val norm = normalized(frameCount)
        return norm.startIndex > 0 || norm.endIndex < frameCount - 1
    }

    /**
     * Advances to the next frame index within the active [startIndex..endIndex] bracket,
     * returning `(nextIndex, nextGoingForward)` for both Forward and Ping-Pong Bounce modes.
     */
    fun advance(
        currentIndex: Int,
        frameCount: Int,
        direction: HistoricalLoopDirection,
        goingForward: Boolean
    ): Pair<Int, Boolean> {
        val norm = normalized(frameCount)
        if (norm.startIndex >= norm.endIndex) return norm.startIndex to true

        val clamped = currentIndex.coerceIn(norm.startIndex, norm.endIndex)
        return when (direction) {
            HistoricalLoopDirection.FORWARD -> {
                val next = if (clamped >= norm.endIndex) norm.startIndex else clamped + 1
                next to true
            }
            HistoricalLoopDirection.PING_PONG -> {
                if (goingForward) {
                    if (clamped >= norm.endIndex) {
                        (norm.endIndex - 1).coerceAtLeast(norm.startIndex) to false
                    } else {
                        (clamped + 1) to true
                    }
                } else {
                    if (clamped <= norm.startIndex) {
                        (norm.startIndex + 1).coerceAtMost(norm.endIndex) to true
                    } else {
                        (clamped - 1) to false
                    }
                }
            }
        }
    }
}

data class HistoricalRadarFrameSpec(
    val offsetMinutes: Int,
    val epochMillis: Long,
    val iemLayerName: String
) {
    fun buildTileUrl(z: Int, x: Int, y: Int): String =
        "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/$iemLayerName/$z/$x/$y.png"
}

data class HistoricalStormBreadcrumb(
    val offsetMinutes: Int,
    val latitude: Double,
    val longitude: Double
)

/**
 * Geodesically back-projected storm position and past breadcrumb trail synchronized
 * with the active historical radar frame on the time-slider.
 */
data class HistoricalStormReplaySnapshot(
    val cellId: String,
    val frameOffsetMinutes: Int,
    val replayLatitude: Double,
    val replayLongitude: Double,
    val distanceTraveledSinceFrameKm: Double,
    val distanceToTargetAtFrameKm: Double,
    val breadcrumbs: List<HistoricalStormBreadcrumb>
)

/**
 * Pure Kotlin historical radar timeline builder and storm back-projection engine.
 * - Uses rolling IEM `nexrad-n0q-900913-mXXm` layers for offsets within 50 min.
 * - Uses quantized 5-minute UTC archive `nexrad-n0q-900913-YYYYMMDDHHMM` layers for deeper
 *   2h, 3h, 6h, 12h, and 24h historical storm analysis.
 * - Geodesically back-projects tracked storm cells to match any historical frame offset.
 */
object HistoricalRadarEngine {
    private const val FIVE_MIN_MS = 5 * 60_000L

    /**
     * Floors [epochMillis] to the nearest 5-minute UTC boundary used by IEM NEXRAD archives.
     */
    fun quantizeToFiveMinutesUtc(epochMillis: Long): Long {
        return (epochMillis / FIVE_MIN_MS) * FIVE_MIN_MS
    }

    /**
     * Formats an epoch timestamp into IEM's 12-digit UTC archive stamp `YYYYMMDDHHMM`.
     */
    fun formatIemUtcStamp(epochMillis: Long): String {
        val quantized = quantizeToFiveMinutesUtc(epochMillis)
        val fmt = SimpleDateFormat("yyyyMMddHHmm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(quantized))
    }

    /**
     * Builds an ordered (oldest -> newest) list of historical NEXRAD frames for [window].
     * Offsets 0..-50m use fast rolling cached layers; deeper offsets use UTC archive layers.
     */
    fun buildNexradHistoricalFrames(
        window: HistoricalLookbackWindow,
        nowMillis: Long = System.currentTimeMillis()
    ): List<HistoricalRadarFrameSpec> {
        val anchorMs = quantizeToFiveMinutesUtc(nowMillis)
        val offsetsDesc = mutableListOf<Int>()
        var minsAgo = window.totalMinutes
        while (minsAgo > 0) {
            offsetsDesc += minsAgo
            minsAgo -= window.stepMinutes
        }
        offsetsDesc += 0

        return offsetsDesc.map { ago ->
            val frameMs = anchorMs - ago * 60_000L
            val layer = when {
                ago == 0 -> "nexrad-n0q-900913"
                ago <= 50 && ago % 5 == 0 -> String.format(Locale.US, "nexrad-n0q-900913-m%02dm", ago)
                else -> "nexrad-n0q-900913-${formatIemUtcStamp(frameMs)}"
            }
            HistoricalRadarFrameSpec(
                offsetMinutes = -ago,
                epochMillis = frameMs,
                iemLayerName = layer
            )
        }
    }

    /**
     * Human-friendly relative timestamp badge for the historical time-slider HUD.
     */
    fun formatRelativeOffset(offsetMinutes: Int): String {
        if (offsetMinutes == 0) return "LIVE"
        val sign = if (offsetMinutes < 0) "-" else "+"
        val absMins = abs(offsetMinutes)
        val hours = absMins / 60
        val mins = absMins % 60
        return when {
            hours == 0 -> "${sign}${mins}m"
            mins == 0 -> "${sign}${hours}h"
            else -> "${sign}${hours}h ${mins}m"
        }
    }

    /**
     * Back-projects a tracked storm cell along its reverse motion vector to estimate its
     * historical location at [frameOffsetMinutes] (where negative values are in the past)
     * and generates a past breadcrumb trail spanning [lookbackMinutes].
     */
    fun computeHistoricalStormReplay(
        cell: TrackedStormCell,
        frameOffsetMinutes: Int,
        lookbackMinutes: Int,
        targetLat: Double,
        targetLon: Double
    ): HistoricalStormReplaySnapshot {
        val reverseHeadingDeg = ((cell.headingTowardDeg + 180) % 360).toDouble()
        val clampedSpeedKmh = cell.speedKmh.coerceIn(0.0, 180.0)
        // Clamp back-projection horizon to 360 min so 12h/24h windows don't project a convective cell across a continent
        val effectiveLookback = lookbackMinutes.coerceIn(30, 360)

        val (replayLat, replayLon, traveledKm) = if (frameOffsetMinutes < 0) {
            val minsBack = abs(frameOffsetMinutes).coerceAtMost(effectiveLookback)
            val distKm = clampedSpeedKmh * (minsBack / 60.0)
            val (pLat, pLon) = StormCellTrackerEngine.projectPoint(
                latDeg = cell.latitude,
                lonDeg = cell.longitude,
                bearingTowardDeg = reverseHeadingDeg,
                distanceKm = distKm
            )
            Triple(pLat, pLon, distKm)
        } else if (frameOffsetMinutes > 0) {
            val minsForward = frameOffsetMinutes.coerceAtMost(90)
            val distKm = clampedSpeedKmh * (minsForward / 60.0)
            val (pLat, pLon) = StormCellTrackerEngine.projectPoint(
                latDeg = cell.latitude,
                lonDeg = cell.longitude,
                bearingTowardDeg = cell.headingTowardDeg.toDouble(),
                distanceKm = distKm
            )
            Triple(pLat, pLon, distKm)
        } else {
            Triple(cell.latitude, cell.longitude, 0.0)
        }

        // 5 evenly spaced historical breadcrumb waypoints from -effectiveLookback up to -step
        val steps = 4
        val breadcrumbs = (steps downTo 1).map { step ->
            val minsAgo = ((effectiveLookback.toDouble() * step) / steps).toInt().coerceAtLeast(5)
            val distKm = clampedSpeedKmh * (minsAgo / 60.0)
            val (bLat, bLon) = StormCellTrackerEngine.projectPoint(
                latDeg = cell.latitude,
                lonDeg = cell.longitude,
                bearingTowardDeg = reverseHeadingDeg,
                distanceKm = distKm
            )
            HistoricalStormBreadcrumb(
                offsetMinutes = -minsAgo,
                latitude = bLat,
                longitude = bLon
            )
        }

        val distToTarget = RadarStationLayerEngine.haversineKm(replayLat, replayLon, targetLat, targetLon)

        return HistoricalStormReplaySnapshot(
            cellId = cell.id,
            frameOffsetMinutes = frameOffsetMinutes,
            replayLatitude = replayLat,
            replayLongitude = replayLon,
            distanceTraveledSinceFrameKm = traveledKm,
            distanceToTargetAtFrameKm = distToTarget,
            breadcrumbs = breadcrumbs
        )
    }
}
