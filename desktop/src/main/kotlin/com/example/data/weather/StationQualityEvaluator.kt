package com.example.data.weather

import kotlin.math.abs
import kotlin.math.roundToInt

enum class StationQualityLevel(val label: String) {
    TRUSTED("Trusted"),
    GOOD("Good"),
    OUTLIER("Outlier"),
    LIMITED("Limited")
}

data class StationQualityAssessment(
    val stationId: String,
    val qualityLevel: StationQualityLevel,
    val tempDeltaC: Double,
    val weightMultiplier: Double,
    val reason: String
)

/**
 * Pure, unit-testable evaluator that detects temperature outlier stations against the
 * robust median reading and assigns automatic downweight multipliers for consensus blending.
 */
object StationQualityEvaluator {

    private const val STRONG_OUTLIER_DELTA_C = 4.5
    private const val COMMUNITY_OUTLIER_DELTA_C = 3.0
    private const val MIN_STATIONS_FOR_OUTLIER = 3

    fun evaluateAll(stations: List<StationReading>): Map<String, StationQualityAssessment> {
        if (stations.isEmpty()) return emptyMap()
        val medianTemp = median(stations.map { it.temperatureC })

        return stations.associate { station ->
            val delta = station.temperatureC - medianTemp
            val absDelta = abs(delta)
            val missingSensors = listOfNotNull(
                station.humidityPercent,
                station.windSpeedKmh,
                station.pressureHpa
            ).size < 2

            val assessment = when {
                stations.size >= MIN_STATIONS_FOR_OUTLIER && absDelta >= STRONG_OUTLIER_DELTA_C -> {
                    StationQualityAssessment(
                        stationId = station.stationId,
                        qualityLevel = StationQualityLevel.OUTLIER,
                        tempDeltaC = delta,
                        weightMultiplier = 0.25,
                        reason = "Differs by ${formatDelta(delta)} from nearby median — auto-downweighted"
                    )
                }
                stations.size >= MIN_STATIONS_FOR_OUTLIER &&
                    station.sourceType == StationSourceType.COMMUNITY_PWS &&
                    absDelta >= COMMUNITY_OUTLIER_DELTA_C -> {
                    StationQualityAssessment(
                        stationId = station.stationId,
                        qualityLevel = StationQualityLevel.OUTLIER,
                        tempDeltaC = delta,
                        weightMultiplier = 0.35,
                        reason = "Possible microclimate or sun-shield bias (${formatDelta(delta)}) — auto-downweighted"
                    )
                }
                station.sourceType == StationSourceType.PERSONAL_STATION && absDelta < 2.5 -> {
                    StationQualityAssessment(
                        stationId = station.stationId,
                        qualityLevel = StationQualityLevel.TRUSTED,
                        tempDeltaC = delta,
                        weightMultiplier = 1.0,
                        reason = "Your local sensor closely matches nearby observations"
                    )
                }
                station.sourceType == StationSourceType.GROUND_METAR && absDelta < 2.5 -> {
                    StationQualityAssessment(
                        stationId = station.stationId,
                        qualityLevel = StationQualityLevel.TRUSTED,
                        tempDeltaC = delta,
                        weightMultiplier = 1.0,
                        reason = "Calibrated airport surface station within expected range"
                    )
                }
                missingSensors -> {
                    StationQualityAssessment(
                        stationId = station.stationId,
                        qualityLevel = StationQualityLevel.LIMITED,
                        tempDeltaC = delta,
                        weightMultiplier = 0.80,
                        reason = "Partial telemetry reported (missing humidity, wind, or pressure)"
                    )
                }
                else -> {
                    StationQualityAssessment(
                        stationId = station.stationId,
                        qualityLevel = StationQualityLevel.GOOD,
                        tempDeltaC = delta,
                        weightMultiplier = 1.0,
                        reason = "Consistent with nearby stations (${formatDelta(delta)})"
                    )
                }
            }
            station.stationId to assessment
        }
    }

    fun evaluateSingle(
        station: StationReading,
        allStations: List<StationReading>
    ): StationQualityAssessment {
        val list = if (allStations.any { it.stationId == station.stationId }) {
            allStations
        } else {
            allStations + station
        }
        return evaluateAll(list)[station.stationId] ?: StationQualityAssessment(
            stationId = station.stationId,
            qualityLevel = StationQualityLevel.GOOD,
            tempDeltaC = 0.0,
            weightMultiplier = 1.0,
            reason = "Insufficient nearby stations for comparison"
        )
    }

    fun effectiveWeight(
        station: StationReading,
        weights: StationWeightConfig,
        assessments: Map<String, StationQualityAssessment>,
        autoDownweightOutliers: Boolean = true
    ): Double {
        val base = weights.weightFor(station)
        if (!autoDownweightOutliers) return base
        val mult = assessments[station.stationId]?.weightMultiplier ?: 1.0
        return base * mult
    }

    fun formatDelta(deltaC: Double, useFahrenheit: Boolean = false): String {
        val value = if (useFahrenheit) deltaC * 9.0 / 5.0 else deltaC
        val unit = if (useFahrenheit) "°F" else "°C"
        val rounded = (value * 10.0).roundToInt() / 10.0
        val sign = if (rounded > 0) "+" else ""
        return "$sign$rounded$unit"
    }

    internal fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }
}
