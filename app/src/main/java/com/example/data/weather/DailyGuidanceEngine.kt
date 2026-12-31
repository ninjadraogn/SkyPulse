package com.example.data.weather

import kotlin.math.roundToInt

data class GearTip(
    val id: String,
    val label: String,
    val detail: String,
    val isUrgent: Boolean = false
)

data class ClothingAndGearAdvice(
    val headline: String,
    val layerSummary: String,
    val tips: List<GearTip>
)

data class StormPrepItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String
)

/**
 * Pure, unit-testable engine generating practical What-to-Wear gear tips
 * and hazard-aware Severe Storm Prep checklists from live forecast data.
 */
object DailyGuidanceEngine {

    fun buildClothingAdvice(
        bundle: WeatherBundle,
        useFahrenheit: Boolean = true,
        useMph: Boolean = true
    ): ClothingAndGearAdvice {
        val c = bundle.consensus
        val tempC = c.feelsLikeC
        val maxRainProb = maxOf(
            bundle.hourly.take(8).maxOfOrNull { it.precipProbability } ?: 0,
            bundle.daily.firstOrNull()?.precipProbability ?: 0
        )
        val maxWindKmh = maxOf(
            c.windGustKmh,
            bundle.hourly.take(8).maxOfOrNull { it.windSpeedKmh } ?: c.windSpeedKmh
        )
        val maxUv = maxOf(
            c.uvIndex,
            bundle.hourly.take(8).maxOfOrNull { it.uvIndex } ?: c.uvIndex
        )
        val tempText = WeatherFormatters.formatTempWithUnit(tempC, useFahrenheit)

        val (headline, layerSummary) = when {
            tempC < 0.0 -> "Bundle up ($tempText feels)" to "Heavy coat, insulated gloves, hat & warm boots"
            tempC < 8.0 -> "Chilly day ($tempText feels)" to "Warm jacket over a sweater or mid-layer"
            tempC < 15.0 -> "Cool & crisp ($tempText feels)" to "Light jacket, hoodie, or long-sleeve layers"
            tempC < 23.0 -> "Comfortable ($tempText feels)" to "T-shirt or light breathable top; optional light layer"
            tempC < 29.0 -> "Warm out ($tempText feels)" to "Light, breathable clothing and hydration"
            else -> "Heat advisory vibe ($tempText feels)" to "Loose light fabrics, shade breaks & extra water"
        }

        val tips = mutableListOf<GearTip>()

        when {
            maxRainProb >= 60 -> tips.add(
                GearTip("rain_heavy", "Waterproof Jacket & Umbrella", "$maxRainProb% rain chance ahead", isUrgent = true)
            )
            maxRainProb >= 30 -> tips.add(
                GearTip("rain_light", "Pack an Umbrella", "Passing showers possible ($maxRainProb%)")
            )
        }

        if (maxWindKmh >= 32.0) {
            tips.add(
                GearTip(
                    "windbreaker",
                    "Wind-Resistant Layer",
                    "Gusts near ${WeatherFormatters.formatWind(maxWindKmh, useMph)}",
                    isUrgent = maxWindKmh >= 48.0
                )
            )
        }

        when {
            maxUv >= 7.0 -> tips.add(
                GearTip("uv_high", "Sunscreen & Sunglasses", "High UV peak (${maxUv.roundToInt()})", isUrgent = true)
            )
            maxUv >= 4.0 -> tips.add(
                GearTip("uv_mod", "Sunglasses", "Moderate UV peak (${maxUv.roundToInt()})")
            )
        }

        if (tempC <= 1.0 && maxRainProb >= 25) {
            tips.add(
                GearTip("ice_traction", "Watch for Slick Spots", "Freezing temps + wet surfaces", isUrgent = true)
            )
        }

        val aqi = bundle.airQuality?.usAqi ?: 0
        if (aqi >= 101) {
            tips.add(
                GearTip("air_mask", "Limit Heavy Cardio", "Elevated AQI ($aqi) — consider a mask outdoors", isUrgent = aqi >= 151)
            )
        }

        if (tempC >= 26.0) {
            tips.add(
                GearTip("water", "Bring Water", "Stay hydrated in warmer air")
            )
        }

        if (tips.isEmpty()) {
            tips.add(
                GearTip("easy_day", "No Special Gear Needed", "Dry, mild conditions for the next several hours")
            )
        }

        return ClothingAndGearAdvice(
            headline = headline,
            layerSummary = layerSummary,
            tips = tips
        )
    }

    fun buildStormPrepChecklist(alerts: List<SevereAlert>): List<StormPrepItem> {
        val items = mutableListOf(
            StormPrepItem("charge_devices", "Charge phones & power banks", "Keep backup battery ready before outages", "Basics"),
            StormPrepItem("flashlights", "Check flashlights & spare batteries", "Avoid candles during wind or outage events", "Basics"),
            StormPrepItem("water_supply", "Set aside drinking water", "Aim for 1 gallon per person per day", "Basics"),
            StormPrepItem("weather_radio", "Verify local emergency alerts", "Keep Severe Alert notifications unmuted", "Alerts")
        )

        val eventText = alerts.joinToString(" ") { "${it.event} ${it.headline}".lowercase() }

        if (eventText.contains("flood") || eventText.contains("rain")) {
            items.add(StormPrepItem("flood_drain", "Clear gutters & storm drains", "Move valuables off basement floors", "Flood"))
            items.add(StormPrepItem("flood_route", "Plan high-ground route", "Never drive through flooded roadways", "Flood"))
        }
        if (eventText.contains("wind") || eventText.contains("tornado") || eventText.contains("thunderstorm")) {
            items.add(StormPrepItem("wind_secure", "Secure loose outdoor items", "Bring in chairs, bins & patio gear", "Wind"))
            items.add(StormPrepItem("wind_shelter", "Identify interior shelter spot", "Lowest floor, away from windows", "Wind"))
        }
        if (eventText.contains("snow") || eventText.contains("ice") || eventText.contains("freeze") || eventText.contains("blizzard")) {
            items.add(StormPrepItem("winter_pipes", "Insulate exposed pipes & check heat", "Keep extra blankets in home & car", "Winter"))
        }
        if (eventText.contains("heat")) {
            items.add(StormPrepItem("heat_cool", "Prep cooling space & extra water", "Check on pets and vulnerable neighbors", "Heat"))
        }

        return items
    }
}
