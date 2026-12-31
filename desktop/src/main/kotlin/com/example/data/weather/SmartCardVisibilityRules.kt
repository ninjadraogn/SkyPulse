package com.example.data.weather

import kotlin.math.abs
import kotlin.math.roundToInt

enum class CardVisibilityMode(val label: String, val shortLabel: String) {
    ALWAYS("Always show", "Always"),
    SMART("Smart (auto)", "Smart")
}

enum class SmartVisibilityPreset(val label: String, val description: String) {
    BALANCED("Balanced", "Auto-hides rain, wind, UV, AQI, pollen & fog when calm"),
    MINIMAL("Minimal", "Shows only essentials until weather conditions stand out"),
    SHOW_ALL("Show All", "Turns off auto-hiding so every enabled card stays visible")
}

data class SmartCardThresholds(
    val rainChancePercent: Int = 25,
    val windMph: Int = 12,
    val gustMph: Int = 20,
    val uvIndex: Int = 3,
    val aqiThreshold: Int = 51,
    val visibilityMiles: Int = 6,
    val humidityPercent: Int = 70,
    val cloudCoverPercent: Int = 60,
    val pressureDeviationHpa: Int = 8,
    val pollenLevel: Int = 1,
    val skyLabsScore: Int = 55
) {
    fun normalized(): SmartCardThresholds = copy(
        rainChancePercent = rainChancePercent.coerceIn(10, 80),
        windMph = windMph.coerceIn(5, 35),
        gustMph = gustMph.coerceIn(10, 55),
        uvIndex = uvIndex.coerceIn(1, 8),
        aqiThreshold = aqiThreshold.coerceIn(25, 150),
        visibilityMiles = visibilityMiles.coerceIn(1, 12),
        humidityPercent = humidityPercent.coerceIn(45, 95),
        cloudCoverPercent = cloudCoverPercent.coerceIn(20, 95),
        pressureDeviationHpa = pressureDeviationHpa.coerceIn(3, 25),
        pollenLevel = pollenLevel.coerceIn(0, 4),
        skyLabsScore = skyLabsScore.coerceIn(30, 90)
    )
}

data class SmartCardVisibilityConfig(
    val masterEnabled: Boolean = true,
    val modes: Map<ForecastCardId, CardVisibilityMode> = DEFAULT_BALANCED_MODES,
    val thresholds: SmartCardThresholds = SmartCardThresholds()
) {
    fun normalized(): SmartCardVisibilityConfig {
        val cleanModes = modes.filterKeys { it in SMART_ELIGIBLE_CARDS }
        return copy(
            modes = DEFAULT_BALANCED_MODES + cleanModes,
            thresholds = thresholds.normalized()
        )
    }

    fun modeFor(cardId: ForecastCardId): CardVisibilityMode {
        if (cardId !in SMART_ELIGIBLE_CARDS) return CardVisibilityMode.ALWAYS
        return modes[cardId] ?: DEFAULT_BALANCED_MODES[cardId] ?: CardVisibilityMode.ALWAYS
    }

    fun effectiveModeFor(cardId: ForecastCardId): CardVisibilityMode {
        if (!masterEnabled) return CardVisibilityMode.ALWAYS
        return modeFor(cardId)
    }

    fun withMode(cardId: ForecastCardId, mode: CardVisibilityMode): SmartCardVisibilityConfig {
        if (cardId !in SMART_ELIGIBLE_CARDS) return this
        val next = modes.toMutableMap()
        next[cardId] = mode
        return copy(modes = next).normalized()
    }

    fun withThresholds(update: (SmartCardThresholds) -> SmartCardThresholds): SmartCardVisibilityConfig =
        copy(thresholds = update(thresholds).normalized())

    companion object {
        /** Cards that have live weather condition triggers users can switch between Always and Smart. */
        val SMART_ELIGIBLE_CARDS: List<ForecastCardId> = listOf(
            ForecastCardId.MINUTECAST,
            ForecastCardId.PRECIP_TILE,
            ForecastCardId.WEATHER_MAP,
            ForecastCardId.WIND_TILE,
            ForecastCardId.CLOUD_GUSTS_TILE,
            ForecastCardId.UV_TILE,
            ForecastCardId.AIR_QUALITY_TILE,
            ForecastCardId.VISIBILITY_TILE,
            ForecastCardId.HUMIDITY_TILE,
            ForecastCardId.PRESSURE_TILE,
            ForecastCardId.POLLEN_CARD,
            ForecastCardId.SKY_LABS,
            ForecastCardId.SUN_MOON_TILE,
            ForecastCardId.MOON_ASTRONOMY,
            ForecastCardId.CONSENSUS_TILE
        )

        val DEFAULT_BALANCED_MODES: Map<ForecastCardId, CardVisibilityMode> = mapOf(
            ForecastCardId.MINUTECAST to CardVisibilityMode.SMART,
            ForecastCardId.PRECIP_TILE to CardVisibilityMode.SMART,
            ForecastCardId.WEATHER_MAP to CardVisibilityMode.ALWAYS,
            ForecastCardId.WIND_TILE to CardVisibilityMode.SMART,
            ForecastCardId.CLOUD_GUSTS_TILE to CardVisibilityMode.SMART,
            ForecastCardId.UV_TILE to CardVisibilityMode.SMART,
            ForecastCardId.AIR_QUALITY_TILE to CardVisibilityMode.SMART,
            ForecastCardId.VISIBILITY_TILE to CardVisibilityMode.SMART,
            ForecastCardId.HUMIDITY_TILE to CardVisibilityMode.ALWAYS,
            ForecastCardId.PRESSURE_TILE to CardVisibilityMode.ALWAYS,
            ForecastCardId.POLLEN_CARD to CardVisibilityMode.SMART,
            ForecastCardId.SKY_LABS to CardVisibilityMode.ALWAYS,
            ForecastCardId.SUN_MOON_TILE to CardVisibilityMode.ALWAYS,
            ForecastCardId.MOON_ASTRONOMY to CardVisibilityMode.ALWAYS,
            ForecastCardId.CONSENSUS_TILE to CardVisibilityMode.ALWAYS
        )

        fun forPreset(preset: SmartVisibilityPreset): SmartCardVisibilityConfig = when (preset) {
            SmartVisibilityPreset.BALANCED -> SmartCardVisibilityConfig(
                masterEnabled = true,
                modes = DEFAULT_BALANCED_MODES,
                thresholds = SmartCardThresholds()
            )

            SmartVisibilityPreset.MINIMAL -> SmartCardVisibilityConfig(
                masterEnabled = true,
                modes = SMART_ELIGIBLE_CARDS.associateWith { CardVisibilityMode.SMART },
                thresholds = SmartCardThresholds(
                    rainChancePercent = 30,
                    windMph = 15,
                    gustMph = 24,
                    uvIndex = 4,
                    aqiThreshold = 60,
                    visibilityMiles = 5,
                    humidityPercent = 75,
                    cloudCoverPercent = 70,
                    pressureDeviationHpa = 10,
                    pollenLevel = 1,
                    skyLabsScore = 65
                )
            )

            SmartVisibilityPreset.SHOW_ALL -> SmartCardVisibilityConfig(
                masterEnabled = false,
                modes = SMART_ELIGIBLE_CARDS.associateWith { CardVisibilityMode.ALWAYS },
                thresholds = SmartCardThresholds()
            )
        }
    }
}

data class SmartCardEvaluation(
    val isRelevant: Boolean,
    val reason: String
)

/**
 * Evaluates live weather telemetry to decide whether a Smart card should appear on the Forecast screen.
 * Pure, deterministic, and side-effect free.
 */
object SmartCardVisibilityEngine {
    private const val KMH_TO_MPH = 0.621371
    private const val KM_TO_MILES = 0.621371
    private const val STANDARD_PRESSURE_HPA = 1013.25
    private const val DISAGREEMENT_AGREEMENT_THRESHOLD = 88

    fun isEligible(cardId: ForecastCardId): Boolean =
        cardId in SmartCardVisibilityConfig.SMART_ELIGIBLE_CARDS

    fun shouldDisplayCard(
        cardId: ForecastCardId,
        bundle: WeatherBundle,
        skyLabs: SkyLabsForecast,
        config: SmartCardVisibilityConfig
    ): Boolean {
        if (config.effectiveModeFor(cardId) == CardVisibilityMode.ALWAYS) return true
        return evaluate(cardId, bundle, skyLabs, config).isRelevant
    }

    fun evaluateAll(
        bundle: WeatherBundle,
        skyLabs: SkyLabsForecast,
        config: SmartCardVisibilityConfig
    ): Map<ForecastCardId, SmartCardEvaluation> =
        SmartCardVisibilityConfig.SMART_ELIGIBLE_CARDS.associateWith { cardId ->
            evaluate(cardId, bundle, skyLabs, config)
        }

    fun evaluate(
        cardId: ForecastCardId,
        bundle: WeatherBundle,
        skyLabs: SkyLabsForecast,
        config: SmartCardVisibilityConfig
    ): SmartCardEvaluation {
        val c = bundle.consensus
        val t = config.thresholds.normalized()
        val upcomingHours = bundle.hourly.take(12)
        val today = bundle.daily.firstOrNull()

        val hasImmediateRain = bundle.precipNowcast.any { it.precipitationMmPerHour >= 0.1 } ||
            c.precipitationMm >= 0.1
        val maxHourlyRainChance = upcomingHours.maxOfOrNull { it.precipProbability } ?: 0
        val maxHourlyRainMm = upcomingHours.maxOfOrNull { it.precipitationMm } ?: 0.0
        val todayRainChance = today?.precipProbability ?: 0
        val todayRainMm = today?.precipitationSumMm ?: 0.0
        val hasPrecipAlert = bundle.alerts.any { alert ->
            val evt = alert.event.lowercase()
            evt.contains("rain") || evt.contains("flood") || evt.contains("storm") ||
                evt.contains("snow") || evt.contains("winter") || evt.contains("blizzard") ||
                evt.contains("thunder") || evt.contains("drizzle")
        }

        val rainComingSoon = hasImmediateRain ||
            maxHourlyRainChance >= t.rainChancePercent ||
            maxHourlyRainMm >= 0.15 ||
            todayRainChance >= t.rainChancePercent ||
            todayRainMm >= 0.25 ||
            hasPrecipAlert

        val peakRainChance = maxOf(maxHourlyRainChance, todayRainChance)

        return when (cardId) {
            ForecastCardId.MINUTECAST -> when {
                hasImmediateRain -> SmartCardEvaluation(true, "Rain nearby now")
                maxHourlyRainChance >= t.rainChancePercent || maxHourlyRainMm >= 0.15 ->
                    SmartCardEvaluation(true, "${maxHourlyRainChance}% chance in next 12h")
                todayRainChance >= t.rainChancePercent || todayRainMm >= 0.25 ->
                    SmartCardEvaluation(true, "Rain expected today (${todayRainChance}%)")
                hasPrecipAlert -> SmartCardEvaluation(true, "Active precipitation alert")
                else -> SmartCardEvaluation(false, "Dry — auto-hidden (≤${peakRainChance}%)")
            }

            ForecastCardId.PRECIP_TILE -> when {
                rainComingSoon && todayRainMm >= 0.25 -> SmartCardEvaluation(true, "Precip expected today")
                rainComingSoon && hasImmediateRain -> SmartCardEvaluation(true, "Active precip now")
                rainComingSoon -> SmartCardEvaluation(true, "${peakRainChance}% precip chance")
                else -> SmartCardEvaluation(false, "Dry today — auto-hidden")
            }

            ForecastCardId.WEATHER_MAP -> when {
                rainComingSoon -> SmartCardEvaluation(true, "Radar active (${peakRainChance}% chance)")
                bundle.alerts.isNotEmpty() -> SmartCardEvaluation(true, "${bundle.alerts.size} active weather alert(s)")
                else -> SmartCardEvaluation(false, "Clear radar — auto-hidden")
            }

            ForecastCardId.WIND_TILE -> {
                val windMph = (c.windSpeedKmh * KMH_TO_MPH).roundToInt()
                val gustMph = (c.windGustKmh * KMH_TO_MPH).roundToInt()
                val peakHourlyWindMph = upcomingHours.maxOfOrNull { (it.windSpeedKmh * KMH_TO_MPH).roundToInt() } ?: windMph
                val hasWindAlert = bundle.alerts.any { it.event.lowercase().contains("wind") }
                when {
                    windMph >= t.windMph -> SmartCardEvaluation(true, "Breezy (${windMph} mph)")
                    gustMph >= t.gustMph -> SmartCardEvaluation(true, "Gusts ${gustMph} mph")
                    peakHourlyWindMph >= t.windMph -> SmartCardEvaluation(true, "Winds up to ${peakHourlyWindMph} mph")
                    hasWindAlert -> SmartCardEvaluation(true, "Active wind advisory")
                    else -> SmartCardEvaluation(false, "Calm wind (${windMph} mph)")
                }
            }

            ForecastCardId.CLOUD_GUSTS_TILE -> {
                val gustMph = (c.windGustKmh * KMH_TO_MPH).roundToInt()
                val cloudy = c.cloudCoverPercent >= t.cloudCoverPercent
                val gusty = gustMph >= t.gustMph
                when {
                    cloudy && gusty -> SmartCardEvaluation(true, "${c.cloudCoverPercent}% cloud · ${gustMph} mph gusts")
                    gusty -> SmartCardEvaluation(true, "Gusts ${gustMph} mph")
                    cloudy -> SmartCardEvaluation(true, "Cloudy (${c.cloudCoverPercent}%)")
                    else -> SmartCardEvaluation(false, "Clear & calm — auto-hidden")
                }
            }

            ForecastCardId.UV_TILE -> {
                val currentUv = c.uvIndex
                val peakUv = maxOf(
                    currentUv,
                    bundle.hourly.take(6).maxOfOrNull { it.uvIndex } ?: 0.0
                )
                when {
                    currentUv >= t.uvIndex -> SmartCardEvaluation(true, "UV ${currentUv.roundToInt()} right now")
                    c.isDay && peakUv >= t.uvIndex -> SmartCardEvaluation(true, "Peak UV ${peakUv.roundToInt()} ahead")
                    !c.isDay -> SmartCardEvaluation(false, "Nighttime (low UV)")
                    else -> SmartCardEvaluation(false, "Low UV (${peakUv.roundToInt()})")
                }
            }

            ForecastCardId.AIR_QUALITY_TILE -> {
                val aqi = bundle.airQuality?.usAqi
                when {
                    aqi == null -> SmartCardEvaluation(false, "No AQI data right now")
                    aqi >= t.aqiThreshold -> SmartCardEvaluation(true, "AQI $aqi (${bundle.airQuality.categoryLabel})")
                    else -> SmartCardEvaluation(false, "Good air (AQI $aqi)")
                }
            }

            ForecastCardId.VISIBILITY_TILE -> {
                val visMiles = c.visibilityKm * KM_TO_MILES
                val visLabel = String.format(java.util.Locale.US, "%.1f", visMiles)
                if (visMiles <= t.visibilityMiles) {
                    SmartCardEvaluation(true, "Reduced visibility ($visLabel mi)")
                } else {
                    SmartCardEvaluation(false, "Clear view ($visLabel mi)")
                }
            }

            ForecastCardId.HUMIDITY_TILE -> {
                val hum = c.humidityPercent
                when {
                    hum >= t.humidityPercent -> SmartCardEvaluation(true, "Humid ($hum%)")
                    hum <= 25 -> SmartCardEvaluation(true, "Very dry air ($hum%)")
                    else -> SmartCardEvaluation(false, "Comfortable ($hum%)")
                }
            }

            ForecastCardId.PRESSURE_TILE -> {
                val delta = abs(c.pressureHpa - STANDARD_PRESSURE_HPA).roundToInt()
                if (delta >= t.pressureDeviationHpa) {
                    val trend = if (c.pressureHpa < STANDARD_PRESSURE_HPA) "Low" else "High"
                    SmartCardEvaluation(true, "$trend pressure (${c.pressureHpa.roundToInt()} hPa)")
                } else {
                    SmartCardEvaluation(false, "Steady (${c.pressureHpa.roundToInt()} hPa)")
                }
            }

            ForecastCardId.POLLEN_CARD -> {
                val aq = bundle.airQuality
                val maxPollen = listOfNotNull(aq?.grassPollen, aq?.treePollen, aq?.weedPollen).maxOrNull() ?: 0.0
                val normalizedScale = when {
                    maxPollen <= 0.5 -> 0
                    maxPollen < 15.0 -> 1
                    maxPollen < 50.0 -> 2
                    maxPollen < 150.0 -> 3
                    else -> 4
                }
                when {
                    aq == null || !aq.hasPollenData -> SmartCardEvaluation(false, "No pollen reported")
                    normalizedScale >= t.pollenLevel -> SmartCardEvaluation(true, "Pollen active (level $normalizedScale/4)")
                    else -> SmartCardEvaluation(false, "Low pollen — auto-hidden")
                }
            }

            ForecastCardId.SKY_LABS -> {
                val sunsetScore = skyLabs.sunset.scorePercent
                val rainbowPct = skyLabs.rainbow.probabilityPercent
                when {
                    rainbowPct >= 30 -> SmartCardEvaluation(true, "Rainbow chance ${rainbowPct}%")
                    sunsetScore >= t.skyLabsScore -> SmartCardEvaluation(true, "Great sunset (${sunsetScore}%)")
                    else -> SmartCardEvaluation(false, "Average sky glow — auto-hidden")
                }
            }

            ForecastCardId.SUN_MOON_TILE,
            ForecastCardId.MOON_ASTRONOMY -> {
                val progress = bundle.daylight?.progressFraction ?: 0.5f
                val nearHorizon = progress in 0f..0.15f || progress in 0.82f..1.0f
                val clearNight = !c.isDay && c.cloudCoverPercent < 55
                when {
                    nearHorizon -> SmartCardEvaluation(true, "Near sunrise/sunset")
                    clearNight -> SmartCardEvaluation(true, "Clear moonlit sky")
                    else -> SmartCardEvaluation(false, "Midday — auto-hidden")
                }
            }

            ForecastCardId.CONSENSUS_TILE -> {
                if (c.agreementScorePercent < DISAGREEMENT_AGREEMENT_THRESHOLD) {
                    SmartCardEvaluation(true, "Models differ (${c.agreementScorePercent}% match)")
                } else {
                    SmartCardEvaluation(false, "High agreement (${c.agreementScorePercent}%)")
                }
            }

            else -> SmartCardEvaluation(true, "Always shown")
        }
    }
}
