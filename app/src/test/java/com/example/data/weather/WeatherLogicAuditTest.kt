package com.example.data.weather

import com.example.data.ai.AiFeatureConfig
import com.example.data.ai.AiProviderMode
import com.example.data.ai.CustomEndpointValidator
import com.example.data.ai.EndpointValidationResult
import com.example.data.alerts.BackgroundPolicyPlanner
import com.example.data.alerts.BackgroundPowerMode
import com.example.data.alerts.BackgroundUsageConfig
import com.example.data.alerts.RadarAlertMinSeverity
import com.example.data.alerts.RadarLoopStormDetector
import com.example.data.alerts.RadarStormAlertAudioConfig
import com.example.data.alerts.RealTimeSevereMonitorConfig
import com.example.data.alerts.SevereAlertClassifier
import com.example.data.alerts.SevereHazardCategory
import com.example.data.alerts.StormAudioToneProfile
import com.example.data.alerts.StormAudioWaveformSynthesizer
import com.example.data.alerts.StormVibrationPattern
import com.example.ui.radar.RadarScrubberMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherLogicAuditTest {

    @Test
    fun overnightBriefRainDoesNotOverrideSunnyWakingHoursIcon() {
        val samples = (0..23).map { hour ->
            if (hour == 1) {
                RawHourlySample(
                    dateIso = "2026-05-10",
                    hour24 = hour,
                    weatherCode = 61,
                    precipProbability = 70,
                    precipitationMm = 0.8
                )
            } else {
                RawHourlySample(
                    dateIso = "2026-05-10",
                    hour24 = hour,
                    weatherCode = 0,
                    precipProbability = 5,
                    precipitationMm = 0.0
                )
            }
        }

        val summary = DailyWeatherSummaryEngine.resolveDay(
            isToday = false,
            currentHour24 = 0,
            daySamples = samples,
            fallbackCode = 61,
            fallbackPrecipProb = 70,
            fallbackPrecipSumMm = 0.8
        )

        assertEquals(0, summary.weatherCode)
        assertEquals("1h rain @ 1 AM", summary.secondaryPrecipBadge)
    }

    @Test
    fun todayExcludesAlreadyPassedOvernightRainHours() {
        val samples = (0..23).map { hour ->
            if (hour == 1) {
                RawHourlySample(
                    dateIso = "2026-05-10",
                    hour24 = hour,
                    weatherCode = 63,
                    precipProbability = 85,
                    precipitationMm = 2.4
                )
            } else {
                RawHourlySample(
                    dateIso = "2026-05-10",
                    hour24 = hour,
                    weatherCode = 1,
                    precipProbability = 0,
                    precipitationMm = 0.0
                )
            }
        }

        val summary = DailyWeatherSummaryEngine.resolveDay(
            isToday = true,
            currentHour24 = 14,
            daySamples = samples,
            fallbackCode = 63,
            fallbackPrecipProb = 85,
            fallbackPrecipSumMm = 2.4
        )

        assertEquals(1, summary.weatherCode)
        assertEquals(0, summary.precipProbability)
        assertEquals(0.0, summary.precipitationSumMm, 0.001)
        assertNull(summary.secondaryPrecipBadge)
        assertTrue(summary.isTimeAwareRemaining)
    }

    @Test
    fun sustainedDaytimeRainUsesRainPrimaryIconWithoutBadge() {
        val samples = (0..23).map { hour ->
            val wet = hour in 10..15
            RawHourlySample(
                dateIso = "2026-05-10",
                hour24 = hour,
                weatherCode = if (wet) 61 else 3,
                precipProbability = if (wet) 80 else 15,
                precipitationMm = if (wet) 1.2 else 0.0
            )
        }

        val summary = DailyWeatherSummaryEngine.resolveDay(
            isToday = false,
            currentHour24 = 0,
            daySamples = samples,
            fallbackCode = 61,
            fallbackPrecipProb = 80,
            fallbackPrecipSumMm = 7.2
        )

        assertEquals(61, summary.weatherCode)
        assertNull(summary.secondaryPrecipBadge)
    }

    @Test
    fun celsiusToFahrenheitRoundingUsesRawFloatAndDoesNotSkipIntegers() {
        // 18.333°C = 65.0°F, 19.444°C = 67.0°F, 20.556°C = 69.0°F
        assertEquals(65, WeatherFormatters.displayTempInt(18.333, useFahrenheit = true))
        assertEquals(66, WeatherFormatters.displayTempInt(18.889, useFahrenheit = true))
        assertEquals(67, WeatherFormatters.displayTempInt(19.444, useFahrenheit = true))
        assertEquals(68, WeatherFormatters.displayTempInt(20.0, useFahrenheit = true))
        assertEquals(69, WeatherFormatters.displayTempInt(20.556, useFahrenheit = true))
        assertEquals("65°", WeatherFormatters.formatTemp(18.333, useFahrenheit = true))
        assertEquals("67°F", WeatherFormatters.formatTempWithUnit(19.444, useFahrenheit = true))
    }

    private fun sampleBundle(
        cloudCover: Int,
        humidity: Int,
        visibilityKm: Double,
        precipMm: Double,
        isDay: Boolean,
        daylightProgress: Float = 0.8f,
        nowcastMmPerHour: Double = 0.0
    ): WeatherBundle {
        val consensus = ConsensusMetrics(
            temperatureC = 18.333,
            feelsLikeC = 18.0,
            humidityPercent = humidity,
            dewPointC = 10.0,
            windSpeedKmh = 12.0,
            windGustKmh = 20.0,
            windDirectionDeg = 270,
            pressureHpa = 1015.0,
            uvIndex = 4.0,
            cloudCoverPercent = cloudCover,
            precipitationMm = precipMm,
            visibilityKm = visibilityKm,
            weatherCode = if (precipMm > 0.0) 61 else 2,
            conditionTitle = if (precipMm > 0.0) "Light Rain" else "Partly Cloudy",
            isDay = isDay,
            agreementScorePercent = 91,
            tempSpreadC = 0.8,
            activeStationCount = 5
        )
        return WeatherBundle(
            location = GeoLocation(name = "Test City", region = "CA", latitude = 37.7, longitude = -122.4),
            consensus = consensus,
            stations = emptyList(),
            hourly = emptyList(),
            daily = listOf(
                DailyForecastItem(
                    dateIso = "2026-05-10",
                    dayLabel = "Today",
                    tempMaxC = 22.0,
                    tempMinC = 12.0,
                    precipProbability = if (precipMm > 0.0) 70 else 5,
                    precipitationSumMm = precipMm,
                    uvIndexMax = 6.0,
                    windMaxKmh = 22.0,
                    weatherCode = consensus.weatherCode
                )
            ),
            alerts = emptyList(),
            radar = null,
            daylight = DaylightTelemetry(
                sunriseIso = "2026-05-10T06:00",
                sunsetIso = "2026-05-10T20:00",
                sunriseLabel = "6:00 AM",
                sunsetLabel = "8:00 PM",
                daylightDurationSeconds = 50400.0,
                progressFraction = daylightProgress,
                isDaytime = isDay
            ),
            precipNowcast = if (nowcastMmPerHour > 0.0) {
                listOf(
                    PrecipNowcastPoint(
                        timeIso = "2026-05-10T18:15",
                        offsetMinutes = 15,
                        label = "+15m",
                        precipitationMmPerHour = nowcastMmPerHour
                    )
                )
            } else {
                emptyList()
            }
        )
    }

    @Test
    fun skyLabsPredictsHighSunsetScoreForSweetSpotCloudsAndLowForOvercastFog() {
        val vivid = SkyLabsEngine.compute(
            sampleBundle(cloudCover = 48, humidity = 45, visibilityKm = 16.0, precipMm = 0.0, isDay = true)
        )
        val overcast = SkyLabsEngine.compute(
            sampleBundle(cloudCover = 98, humidity = 95, visibilityKm = 2.0, precipMm = 3.2, isDay = true)
        )

        assertTrue("Expected vivid sunset >= 80, got ${vivid.sunset.scorePercent}", vivid.sunset.scorePercent >= 80)
        assertTrue("Expected overcast sunset <= 30, got ${overcast.sunset.scorePercent}", overcast.sunset.scorePercent <= 30)
    }

    @Test
    fun skyLabsPredictsHighRainbowOpportunityForSunBreaksWithShowers() {
        val rainbowPrime = SkyLabsEngine.compute(
            sampleBundle(
                cloudCover = 55,
                humidity = 72,
                visibilityKm = 12.0,
                precipMm = 0.5,
                isDay = true,
                daylightProgress = 0.82f,
                nowcastMmPerHour = 1.2
            )
        )
        val dryClear = SkyLabsEngine.compute(
            sampleBundle(cloudCover = 5, humidity = 30, visibilityKm = 16.0, precipMm = 0.0, isDay = true)
        )

        assertTrue("Expected prime rainbow >= 70%, got ${rainbowPrime.rainbow.probabilityPercent}", rainbowPrime.rainbow.probabilityPercent >= 70)
        assertTrue("Expected dry sky rainbow <= 14%, got ${dryClear.rainbow.probabilityPercent}", dryClear.rainbow.probabilityPercent <= 14)
    }

    @Test
    fun forecastLayoutConfigPresetsAndReorderingWorkSafely() {
        val pixelClean = ForecastLayoutConfig.forPreset(ForecastLayoutPreset.PIXEL_CLEAN)
        assertEquals(ForecastCardId.entries.size, pixelClean.normalized().order.size)

        val moved = ForecastLayoutConfig().moveCard(ForecastCardId.SKY_LABS, moveUp = true)
        assertEquals(ForecastCardId.SKY_LABS, moved.order[4])

        // Attempting to hide every card should keep at least one visible
        var config = ForecastLayoutConfig()
        ForecastCardId.entries.forEach { card ->
            config = config.toggleVisibility(card)
        }
        assertTrue(config.visibleCards().isNotEmpty())
    }

    @Test
    fun widgetSnapshotBuilderFormatsRawFloatTempAndRainArrival() {
        val bundle = sampleBundle(
            cloudCover = 60,
            humidity = 70,
            visibilityKm = 10.0,
            precipMm = 0.0,
            isDay = true,
            nowcastMmPerHour = 1.0
        )
        val snapshot = WidgetSnapshotBuilder.fromBundle(bundle, useFahrenheit = true)
        assertEquals("Test City", snapshot.locationName)
        assertEquals("65°", snapshot.tempDisplay)
        assertEquals("Rain starting in ~15 min", snapshot.rainSummaryLine)
    }

    @Test
    fun defaultAiConfigIsCompletelyOffAndHidesAllAiSurfaces() {
        val defaultConfig = AiFeatureConfig()
        assertEquals(AiProviderMode.OFF, defaultConfig.providerMode)
        assertFalse(defaultConfig.isProviderEnabled)
        assertFalse(defaultConfig.isDailySummaryActive)
        assertFalse(defaultConfig.isCopilotChatActive)
        assertFalse(defaultConfig.isVoiceCommandsActive)
        assertFalse(defaultConfig.isRadarAiActive)
        assertFalse(defaultConfig.isLiveStormSearchActive)
        assertFalse(defaultConfig.isCopilotTabVisible)

        // Enabling Gemini selectively turns on requested features
        val geminiPartial = defaultConfig.withProviderMode(AiProviderMode.GEMINI)
            .copy(
                dailySummaryEnabled = true,
                copilotChatEnabled = false,
                voiceCommandsEnabled = false,
                radarAiAnalysisEnabled = false,
                liveStormSearchEnabled = false
            )
        assertTrue(geminiPartial.isDailySummaryActive)
        assertFalse(geminiPartial.isCopilotTabVisible)
        assertFalse(geminiPartial.isLiveStormSearchActive)

        // Custom AI never activates Gemini-only Live Search Storm Watch
        val customConfig = defaultConfig.withProviderMode(AiProviderMode.CUSTOM_OPENAI_COMPATIBLE)
            .copy(liveStormSearchEnabled = true, copilotChatEnabled = true)
        assertTrue(customConfig.isCopilotChatActive)
        assertTrue(customConfig.isCopilotTabVisible)
        assertFalse(customConfig.isLiveStormSearchActive)
    }

    @Test
    fun customEndpointValidatorEnforcesHttpsAndBlocksInternalHosts() {
        val valid = CustomEndpointValidator.validateAndNormalize("https://api.openai.com/v1")
        assertTrue(valid is EndpointValidationResult.Valid)
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            (valid as EndpointValidationResult.Valid).chatCompletionsUrl
        )

        val validFull = CustomEndpointValidator.validateAndNormalize("https://openrouter.ai/api/v1/chat/completions")
        assertTrue(validFull is EndpointValidationResult.Valid)
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            (validFull as EndpointValidationResult.Valid).chatCompletionsUrl
        )

        val rejectedUrls = listOf(
            "http://api.openai.com/v1",
            "https://localhost/v1",
            "https://127.0.0.1/v1",
            "https://169.254.169.254/latest/meta-data",
            "https://10.0.0.1/v1",
            "https://192.168.1.10/v1",
            "https://172.16.0.5/v1",
            "https://100.64.0.1/v1",
            "https://user:pass@api.openai.com/v1",
            "https://internal.local/v1",
            "not-a-url"
        )
        rejectedUrls.forEach { badUrl ->
            assertTrue(
                "Expected endpoint to be rejected: $badUrl",
                CustomEndpointValidator.validateAndNormalize(badUrl) is EndpointValidationResult.Invalid
            )
        }
    }

    @Test
    fun radarStationLayerEngineNormalizesSiteCodesAndValidatesTileUrls() {
        // CONUS K-prefix stations map to 3-letter IEM RIDGE codes; non-CONUS keep 4-letter codes
        assertEquals("MUX", RadarStationLayerEngine.toIemRidgeSiteCode("KMUX"))
        assertEquals("BMX", RadarStationLayerEngine.toIemRidgeSiteCode("kbmx"))
        assertEquals("TJUA", RadarStationLayerEngine.toIemRidgeSiteCode("TJUA"))
        assertEquals("PHMO", RadarStationLayerEngine.toIemRidgeSiteCode("PHMO"))

        // Malicious or invalid site codes must be rejected
        assertNull(RadarStationLayerEngine.toIemRidgeSiteCode("../etc"))
        assertNull(RadarStationLayerEngine.toIemRidgeSiteCode("KMUX?foo=1"))
        assertNull(RadarStationLayerEngine.toIemRidgeSiteCode("AB"))
        assertNull(RadarStationLayerEngine.toIemRidgeSiteCode("TOOLONG"))

        val url = RadarStationLayerEngine.buildSingleStationTileUrl(
            stationId = "KMUX",
            product = RadarStationProduct.SUPER_RES_REFLECTIVITY,
            z = 7,
            x = 20,
            y = 49
        )
        assertEquals(
            "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/ridge::MUX-N0B-0/7/20/49.png",
            url
        )

        val velUrl = RadarStationLayerEngine.buildSingleStationTileUrl(
            stationId = "TJUA",
            product = RadarStationProduct.BASE_VELOCITY,
            z = 7,
            x = 40,
            y = 57
        )
        assertEquals(
            "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/ridge::TJUA-N0G-0/7/40/57.png",
            velUrl
        )

        // Out-of-bounds tile coordinates or invalid zoom rejected
        assertNull(
            RadarStationLayerEngine.buildSingleStationTileUrl("KMUX", RadarStationProduct.BASE_REFLECTIVITY, 20, 0, 0)
        )
        assertNull(
            RadarStationLayerEngine.buildSingleStationTileUrl("KMUX", RadarStationProduct.BASE_REFLECTIVITY, 3, 99, 0)
        )
    }

    @Test
    fun radarStationSelectionPrioritizesPrimaryAndCapsConcurrentLayers() {
        val catalog = listOf(
            RadarStationInfo("KMUX", "San Francisco, CA", "WSR-88D", 37.155, -121.898),
            RadarStationInfo("KDAX", "Sacramento, CA", "WSR-88D", 38.501, -121.678),
            RadarStationInfo("KHNX", "San Joaquin Valley, CA", "WSR-88D", 36.314, -119.632),
            RadarStationInfo("KBHX", "Eureka, CA", "WSR-88D", 40.498, -124.292),
            RadarStationInfo("KBBX", "Beale AFB, CA", "WSR-88D", 39.496, -121.632),
            RadarStationInfo("KDIX", "Philadelphia, PA", "WSR-88D", 39.947, -74.411)
        )

        val nearby = RadarStationLayerEngine.selectNearbyRadarStations(
            targetLat = 37.7749,
            targetLon = -122.4194,
            allStations = catalog,
            primaryStationId = "KMUX",
            maxRadiusKm = 450.0,
            limit = 8
        )

        assertTrue(nearby.first().isPrimary)
        assertEquals("KMUX", nearby.first().id)
        assertFalse(nearby.any { it.id == "KDIX" })

        var selected = emptyList<String>()
        listOf("KMUX", "KDAX", "KHNX", "KBHX", "KBBX").forEach { id ->
            selected = RadarStationLayerEngine.toggleStationSelection(selected, id)
        }
        assertEquals(RadarStationLayerEngine.MAX_SELECTED_RADAR_STATIONS, selected.size)
        assertEquals(listOf("KDAX", "KHNX", "KBHX", "KBBX"), selected)

        // Toggling an active station removes it cleanly
        selected = RadarStationLayerEngine.toggleStationSelection(selected, "KDAX")
        assertEquals(listOf("KHNX", "KBHX", "KBBX"), selected)
    }

    @Test
    fun stormTrackerParsesOfficialNwsEventMotionAndRejectsInvalidInputs() {
        val parsed = StormCellTrackerEngine.parseNwsEventMotion(
            "2026-05-10T21:15:00Z...storm...209DEG...35KT...31.60,-92.19"
        )
        assertTrue(parsed != null)
        assertEquals(209, parsed!!.movingFromDeg)
        assertEquals(29, parsed.headingTowardDeg)
        assertEquals(35.0 * 1.852, parsed.speedKmh, 0.05)
        assertEquals(31.60, parsed.latitude, 0.001)
        assertEquals(-92.19, parsed.longitude, 0.001)

        // Malformed, out-of-range, or injection strings must be safely rejected
        assertNull(StormCellTrackerEngine.parseNwsEventMotion(null))
        assertNull(StormCellTrackerEngine.parseNwsEventMotion(""))
        assertNull(StormCellTrackerEngine.parseNwsEventMotion("2026-05-10...storm...209DEG...35KT...99.5,-92.19"))
        assertNull(StormCellTrackerEngine.parseNwsEventMotion("2026-05-10...storm...209DEG...400KT...35.0,-92.19"))
        assertNull(StormCellTrackerEngine.parseNwsEventMotion("<script>alert(1)</script>"))
    }

    @Test
    fun stormTrackerProjectsGeodesicPathAndExpandingUncertaintyCone() {
        val waypoints = StormCellTrackerEngine.projectTrackWaypoints(
            originLat = 35.0,
            originLon = -97.5,
            headingTowardDeg = 0, // Due North
            speedKmh = 60.0
        )
        assertEquals(4, waypoints.size)
        assertEquals(listOf(15, 30, 45, 60), waypoints.map { it.offsetMinutes })

        // At 60 km/h due North, +60m should move ~60 km (~0.54 deg latitude) northward
        val dist60 = RadarStationLayerEngine.haversineKm(35.0, -97.5, waypoints.last().latitude, waypoints.last().longitude)
        assertEquals(60.0, dist60, 0.6)
        assertTrue(waypoints.last().latitude > 35.5)

        // Uncertainty cone radius must expand monotonically with forecast lead time
        for (i in 1 until waypoints.size) {
            assertTrue(waypoints[i].coneRadiusKm > waypoints[i - 1].coneRadiusKm)
        }
    }

    @Test
    fun stormTrackerPredictsAccurateArrivalEtaAndDistinguishesMisses() {
        // Cell ~30 km due South of target (35.27, -97.5), moving due North at 60 km/h -> ETA ~30 min
        val directHit = StormCellTrackerEngine.computeArrivalPrediction(
            cellLat = 35.0,
            cellLon = -97.5,
            headingTowardDeg = 0,
            speedKmh = 60.0,
            targetLat = 35.27,
            targetLon = -97.5
        )
        assertTrue(directHit.willImpactTarget)
        assertFalse(directHit.isOverhead)
        assertTrue(directHit.etaMinutes != null && directHit.etaMinutes in 28..32)
        assertTrue(directHit.closestApproachKm < 1.5)

        // Same cell moving due South (away from target) -> must NOT predict arrival
        val movingAway = StormCellTrackerEngine.computeArrivalPrediction(
            cellLat = 35.0,
            cellLon = -97.5,
            headingTowardDeg = 180,
            speedKmh = 60.0,
            targetLat = 35.27,
            targetLon = -97.5
        )
        assertFalse(movingAway.willImpactTarget)
        assertNull(movingAway.etaMinutes)

        // Cell passing 80 km East of target -> wide miss
        val wideMiss = StormCellTrackerEngine.computeArrivalPrediction(
            cellLat = 35.0,
            cellLon = -96.6,
            headingTowardDeg = 0,
            speedKmh = 60.0,
            targetLat = 35.27,
            targetLon = -97.5
        )
        assertFalse(wideMiss.willImpactTarget)
        assertNull(wideMiss.etaMinutes)
    }

    @Test
    fun stormTrackerRanksTornadoAndSevereCellsAheadOfRainAndBuildsCone() {
        val target = GeoLocation(name = "Norman", region = "OK", latitude = 35.22, longitude = -97.44)
        val tornadoMotion = StormCellTrackerEngine.parseNwsEventMotion(
            "2026-05-10T21:15:00Z...storm...225DEG...35KT...35.05,-97.62"
        )!!
        val tornadoAlert = SevereAlert(
            id = "urn:oid:tor1",
            event = "Tornado Warning",
            severity = AlertSeverity.EXTREME,
            certainty = "Observed",
            urgency = "Immediate",
            headline = "Tornado Warning",
            description = "Radar indicated tornado",
            instruction = "Take shelter",
            areaDesc = "Cleveland County",
            senderName = "NWS Norman",
            effectiveIso = "",
            expiresIso = "",
            stormMotion = tornadoMotion,
            maxHailInches = 1.75,
            maxWindGustKmh = 112.6,
            tornadoTag = "RADAR INDICATED"
        )
        val fieldPoints = listOf(
            // Duplicate close to tornado cell (should be deduplicated within 28 km)
            SpatialFieldPoint("SW", 35.08, -97.60, 22.0, 40.0, 225, 10.0, precipRateMmPerHour = 8.0, weatherCode = 95, windGustKmh = 65.0),
            // Separate rain cell farther north (should remain tracked)
            SpatialFieldPoint("North", 36.10, -97.44, 19.0, 30.0, 260, 5.0, precipRateMmPerHour = 3.2, weatherCode = 65, windGustKmh = 42.0)
        )

        val cells = StormCellTrackerEngine.buildTrackedStormCells(
            targetLocation = target,
            alerts = listOf(tornadoAlert),
            spatialField = fieldPoints,
            consensusWindFromDeg = 225,
            consensusWindSpeedKmh = 32.0
        )

        assertEquals(2, cells.size)
        assertEquals(StormCellSeverity.TORNADO, cells.first().severity)
        assertEquals("TOR1", cells.first().label)
        assertTrue(cells.first().arrival.willImpactTarget)
        assertEquals(1.75, cells.first().maxHailInches ?: 0.0, 0.001)
        assertEquals("RADAR INDICATED", cells.first().tornadoTag)

        // Cone polygon should have 2*(1 + 4) + 1 = 11 perimeter points
        val cone = StormCellTrackerEngine.buildForecastConePolygon(cells.first())
        assertEquals(11, cone.size)
    }

    @Test
    fun radarScrubberMathHandlesSteppingDragAndTapAccurately() {
        // Frame stepping clamps cleanly at bounds without unexpected wraparound
        assertEquals(0, RadarScrubberMath.stepFrame(0, -1, 11))
        assertEquals(1, RadarScrubberMath.stepFrame(0, +1, 11))
        assertEquals(9, RadarScrubberMath.stepFrame(10, -1, 11))
        assertEquals(10, RadarScrubberMath.stepFrame(10, +1, 11))
        assertEquals(0, RadarScrubberMath.stepFrame(0, +1, 0))

        // Dragging ruler left (negative dx) advances forward in time; dragging right rewinds
        val advanced = RadarScrubberMath.dragPosition(
            currentPosition = 4f,
            dragDeltaPx = -52f,
            tickSpacingPx = 26f,
            frameCount = 11
        )
        assertEquals(6f, advanced, 0.001f)

        val clampedMax = RadarScrubberMath.dragPosition(
            currentPosition = 9.5f,
            dragDeltaPx = -200f,
            tickSpacingPx = 26f,
            frameCount = 11
        )
        assertEquals(10f, clampedMax, 0.001f)

        val clampedMin = RadarScrubberMath.dragPosition(
            currentPosition = 0.5f,
            dragDeltaPx = 200f,
            tickSpacingPx = 26f,
            frameCount = 11
        )
        assertEquals(0f, clampedMin, 0.001f)

        // Direct tap 2 ticks to the right of center jumps forward by 2 frames
        val tappedIdx = RadarScrubberMath.frameIndexFromTap(
            tapX = 252f,
            trackWidthPx = 400f, // centerX = 200f -> +52px = +2 frames
            currentPosition = 5f,
            tickSpacingPx = 26f,
            frameCount = 11
        )
        assertEquals(7, tappedIdx)
    }

    @Test
    fun radarLoopStormDetectorHandlesSeverityFilteringTornadoEscalationAndMuteOverrides() {
        val severeAlert = SevereAlert(
            id = "urn:oid:svr1",
            event = "Severe Thunderstorm Warning",
            severity = AlertSeverity.SEVERE,
            certainty = "Observed",
            urgency = "Immediate",
            headline = "Severe Thunderstorm Warning",
            description = "60 mph gusts and quarter-size hail",
            instruction = "Move indoors",
            areaDesc = "Test County",
            senderName = "NWS",
            effectiveIso = "2026-05-10T21:00:00Z",
            expiresIso = ""
        )
        val tornadoCell = TrackedStormCell(
            id = "nws_tor_1",
            label = "TOR1",
            title = "Tornado Warning",
            severity = StormCellSeverity.TORNADO,
            latitude = 35.1,
            longitude = -97.5,
            headingTowardDeg = 45,
            movingFromDeg = 225,
            speedKmh = 60.0,
            sourceLabel = "NWS Doppler Motion",
            tornadoTag = "OBSERVED",
            waypoints = emptyList(),
            arrival = StormArrivalPrediction(
                isOverhead = false,
                willImpactTarget = true,
                etaMinutes = 14,
                closestApproachKm = 2.0,
                currentDistanceKm = 14.0
            )
        )

        val defaultConfig = RadarStormAlertAudioConfig(
            radarLoopAlertsEnabled = true,
            audioTone = StormAudioToneProfile.DOPPLER_SONAR_PING,
            vibrationPattern = StormVibrationPattern.RADAR_HEARTBEAT,
            autoEscalateTornado = true,
            minSeverity = RadarAlertMinSeverity.SEVERE
        )

        // Severe thunderstorm uses user's chosen tone & vibration
        val severeTrigger = RadarLoopStormDetector.detectHighestPriorityTrigger(
            alerts = listOf(severeAlert),
            trackedCells = emptyList(),
            config = defaultConfig
        )
        assertTrue(severeTrigger != null)
        assertFalse(severeTrigger!!.isTornadoOrExtreme)
        assertEquals(StormAudioToneProfile.DOPPLER_SONAR_PING, severeTrigger.resolvedTone)
        assertEquals(StormVibrationPattern.RADAR_HEARTBEAT, severeTrigger.resolvedVibration)

        // Tornado cell auto-escalates to Storm Siren + SOS Emergency vibration
        val tornadoTrigger = RadarLoopStormDetector.detectHighestPriorityTrigger(
            alerts = listOf(severeAlert),
            trackedCells = listOf(tornadoCell),
            config = defaultConfig
        )
        assertTrue(tornadoTrigger != null)
        assertTrue(tornadoTrigger!!.isTornadoOrExtreme)
        assertEquals(StormAudioToneProfile.TORNADO_SIREN_PULSE, tornadoTrigger.resolvedTone)
        assertEquals(StormVibrationPattern.SOS_MORSE, tornadoTrigger.resolvedVibration)

        // Explicit Mute & Vibration Off overrides must ALWAYS be respected even for Tornado alerts
        val silentConfig = defaultConfig.copy(
            audioEnabled = false,
            audioTone = StormAudioToneProfile.SILENT,
            vibrationEnabled = false,
            vibrationPattern = StormVibrationPattern.OFF
        )
        val silentTornado = RadarLoopStormDetector.detectHighestPriorityTrigger(
            alerts = emptyList(),
            trackedCells = listOf(tornadoCell),
            config = silentConfig
        )
        assertEquals(StormAudioToneProfile.SILENT, silentTornado?.resolvedTone)
        assertEquals(StormVibrationPattern.OFF, silentTornado?.resolvedVibration)

        // Disabled radar loop alerts produce null
        assertNull(
            RadarLoopStormDetector.detectHighestPriorityTrigger(
                alerts = listOf(severeAlert),
                trackedCells = listOf(tornadoCell),
                config = defaultConfig.copy(radarLoopAlertsEnabled = false)
            )
        )
    }

    @Test
    fun stormAudioSynthesizerAndVibrationPatternsAreValidAndBounded() {
        assertEquals(0, StormAudioWaveformSynthesizer.synthesizePcm(StormAudioToneProfile.SILENT, 80).size)

        StormAudioToneProfile.entries
            .filter { it != StormAudioToneProfile.SILENT }
            .forEach { profile ->
                val pcm = StormAudioWaveformSynthesizer.synthesizePcm(profile, volumePercent = 85)
                assertTrue("Expected non-empty PCM for ${profile.name}", pcm.size > 4000)
                assertTrue("Expected non-zero audible signal for ${profile.name}", pcm.any { it != 0.toShort() })
            }

        StormVibrationPattern.entries.forEach { pattern ->
            assertEquals(
                "Timings and amplitudes length mismatch for ${pattern.name}",
                pattern.timingsMs.size,
                pattern.amplitudes.size
            )
            pattern.amplitudes.forEach { amp ->
                assertTrue("Amplitude out of Android 0..255 bounds for ${pattern.name}", amp in 0..255)
            }
        }
    }

    @Test
    fun pwsParsersExtractCoreAndExtraSensorsForAllProviders() {
        // 1. Tempest (WeatherFlow)
        val tempestJson = """
            {
              "station_id": 54321,
              "station_name": "Backyard Tempest",
              "latitude": 37.77,
              "longitude": -122.41,
              "status": { "status_code": 0, "status_message": "SUCCESS" },
              "obs": [{
                "timestamp": 1700000000,
                "air_temperature": 21.5,
                "feels_like": 21.0,
                "dew_point": 11.2,
                "relative_humidity": 52,
                "wind_avg": 5.0,
                "wind_gust": 8.0,
                "wind_direction": 270,
                "sea_level_pressure": 1015.4,
                "uv": 6.2,
                "solar_radiation": 640.0,
                "brightness": 78000,
                "precip": 0.05,
                "precip_accum_local_day": 4.8,
                "lightning_strike_count_last_3hr": 3,
                "lightning_strike_last_distance": 12.0
              }]
            }
        """.trimIndent()
        val tempestObs = PwsPayloadParser.parseTempest(
            tempestJson,
            PersonalStationConfig(enabled = true, provider = PersonalStationProvider.TEMPEST, stationId = "54321")
        ).getOrThrow()
        assertEquals(21.5, tempestObs.temperatureC, 0.01)
        assertEquals(18.0, tempestObs.windSpeedKmh ?: 0.0, 0.01)
        assertEquals(640.0, tempestObs.solarRadiationWm2 ?: 0.0, 0.01)
        assertEquals(78000, tempestObs.illuminanceLux)
        assertEquals(3, tempestObs.lightningStrikeCount)
        assertEquals(3.0, tempestObs.rainRateMmPerHour ?: 0.0, 0.01)

        // 2. Ambient Weather (WS-2902 / WS-2000)
        val ambientJson = """
            [{
              "macAddress": "AA:BB:CC:DD:EE:FF",
              "info": { "name": "Roof WS-2902", "coords": { "coords": { "lat": 34.05, "lon": -118.24 } } },
              "lastData": {
                "dateutc": 1700000000000,
                "tempf": 77.0,
                "tempinf": 71.6,
                "humidity": 48,
                "humidityin": 44,
                "windspeedmph": 10.0,
                "windgustmph": 15.0,
                "winddir": 180,
                "baromrelin": 30.00,
                "uv": 5,
                "solarradiation": 520.5,
                "hourlyrainin": 0.20,
                "dailyrainin": 0.50,
                "lightning_day": 2,
                "lightning_distance": 5.0,
                "pm25": 9.4,
                "soilhum1": 62,
                "battout": 1
              }
            }]
        """.trimIndent()
        val ambientObs = PwsPayloadParser.parseAmbientWeather(
            ambientJson,
            PersonalStationConfig(
                enabled = true,
                provider = PersonalStationProvider.AMBIENT_WEATHER,
                macAddress = "AA:BB:CC:DD:EE:FF"
            )
        ).getOrThrow()
        assertEquals(25.0, ambientObs.temperatureC, 0.01)
        assertEquals(22.0, ambientObs.indoorTempC ?: 0.0, 0.01)
        assertEquals(44, ambientObs.indoorHumidityPercent)
        assertEquals(16.09, ambientObs.windSpeedKmh ?: 0.0, 0.05)
        assertEquals(1015.9, ambientObs.pressureHpa ?: 0.0, 0.2)
        assertEquals(9.4, ambientObs.pm25UgM3 ?: 0.0, 0.01)
        assertEquals(62, ambientObs.soilMoisturePercent)
        assertEquals("Good", ambientObs.batteryStatus)

        // 3. Ecowitt Cloud v3 (WS90)
        val ecowittJson = """
            {
              "code": 0,
              "msg": "success",
              "data": {
                "outdoor": {
                  "temperature": { "time": "1700000000", "unit": "℉", "value": "68.0" },
                  "humidity": { "time": "1700000000", "unit": "%", "value": "55" }
                },
                "indoor": {
                  "temperature": { "time": "1700000000", "unit": "℉", "value": "71.6" },
                  "humidity": { "time": "1700000000", "unit": "%", "value": "42" }
                },
                "wind": {
                  "wind_speed": { "unit": "mph", "value": "12.0" },
                  "wind_gust": { "unit": "mph", "value": "18.0" },
                  "wind_direction": { "unit": "º", "value": "90" }
                },
                "pressure": {
                  "relative": { "unit": "hPa", "value": "1012.8" }
                },
                "solar_and_uvi": {
                  "solar": { "unit": "W/m²", "value": "410.0" },
                  "uvi": { "unit": "", "value": "4" }
                },
                "rainfall_piezo": {
                  "rain_rate": { "unit": "mm/hr", "value": "2.4" },
                  "daily": { "unit": "mm", "value": "8.1" }
                },
                "soil_ch1": {
                  "soilmoisture": { "unit": "%", "value": "58" }
                },
                "battery": {
                  "ws90cap_volt": { "unit": "V", "value": "5.25" }
                }
              }
            }
        """.trimIndent()
        val ecowittObs = PwsPayloadParser.parseEcowitt(
            ecowittJson,
            PersonalStationConfig(enabled = true, provider = PersonalStationProvider.ECOWITT, macAddress = "11:22:33:44:55:66")
        ).getOrThrow()
        assertEquals(20.0, ecowittObs.temperatureC, 0.01)
        assertEquals(22.0, ecowittObs.indoorTempC ?: 0.0, 0.01)
        assertEquals(410.0, ecowittObs.solarRadiationWm2 ?: 0.0, 0.01)
        assertEquals(58, ecowittObs.soilMoisturePercent)
        assertEquals("5.25V", ecowittObs.batteryStatus)

        // 4. Weather Underground PWS (AcuRite / VEVOR / Logia)
        val wuJson = """
            {
              "observations": [{
                "stationID": "KCASANFR123",
                "neighborhood": "Sunset District",
                "epoch": 1700000000,
                "lat": 37.75,
                "lon": -122.49,
                "humidity": 65,
                "uv": 3.5,
                "solarRadiation": 310.0,
                "winddir": 290,
                "metric": {
                  "temp": 16.4,
                  "heatIndex": 16.4,
                  "dewpt": 9.8,
                  "windSpeed": 14.5,
                  "windGust": 22.0,
                  "pressure": 1018.2,
                  "precipRate": 0.0,
                  "precipTotal": 1.2
                }
              }]
            }
        """.trimIndent()
        val wuObs = PwsPayloadParser.parseWeatherUnderground(
            wuJson,
            PersonalStationConfig(enabled = true, provider = PersonalStationProvider.WEATHER_UNDERGROUND, stationId = "KCASANFR123")
        ).getOrThrow()
        assertEquals(16.4, wuObs.temperatureC, 0.01)
        assertEquals(65, wuObs.humidityPercent)
        assertEquals(310.0, wuObs.solarRadiationWm2 ?: 0.0, 0.01)
        assertEquals(1.2, wuObs.dailyRainMm ?: 0.0, 0.01)

        // 5. Custom HTTPS JSON Gateway
        val customJson = """
            {
              "temp_c": 19.2,
              "humidity": 50,
              "indoor_temp_c": 21.8,
              "indoor_humidity": 46,
              "pm25": 6.5,
              "soil_moisture": 70,
              "batteryStatus": "98%"
            }
        """.trimIndent()
        val customObs = PwsPayloadParser.parseCustomJson(
            customJson,
            PersonalStationConfig(enabled = true, provider = PersonalStationProvider.CUSTOM_HTTPS_JSON, nickname = "Garden Node")
        ).getOrThrow()
        assertEquals("Garden Node", customObs.stationName)
        assertEquals(19.2, customObs.temperatureC, 0.01)
        assertEquals(21.8, customObs.indoorTempC ?: 0.0, 0.01)
        assertEquals(6.5, customObs.pm25UgM3 ?: 0.0, 0.01)
        assertEquals(70, customObs.soilMoisturePercent)
        assertEquals("98%", customObs.batteryStatus)
    }

    @Test
    fun pwsValidatorEnforcesHttpsAndBlocksSsrfAndInvalidIds() {
        assertTrue(PwsInputValidator.validateStationId(PersonalStationProvider.TEMPEST, "54321").isSuccess)
        assertTrue(PwsInputValidator.validateStationId(PersonalStationProvider.TEMPEST, "abc123").isFailure)
        assertTrue(PwsInputValidator.validateStationId(PersonalStationProvider.WEATHER_UNDERGROUND, "KCASANFR123").isSuccess)
        assertTrue(PwsInputValidator.validateStationId(PersonalStationProvider.WEATHER_UNDERGROUND, "bad/path?x=1").isFailure)

        assertEquals("AA:BB:CC:DD:EE:FF", PwsInputValidator.normalizeMacAddress("aa-bb-cc-dd-ee-ff", required = true).getOrThrow())
        assertTrue(PwsInputValidator.normalizeMacAddress("not-a-mac", required = true).isFailure)

        // Strict HTTPS and internal-host blocking
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("https://weather.example.com/current.json").isSuccess)
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("http://weather.example.com/current.json").isFailure)
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("https://localhost/current.json").isFailure)
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("https://127.0.0.1/current.json").isFailure)
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("https://192.168.1.50/current.json").isFailure)
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("https://169.254.169.254/latest/meta-data").isFailure)
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("https://user:pass@weather.example.com/current.json").isFailure)
        assertTrue(PwsInputValidator.validateCustomHttpsUrl("https://weather.example.com:8443/current.json").isFailure)
    }

    @Test
    fun personalStationBlendsIntoConsensusWithHigherWeight() {
        val base = ConsensusMetrics(
            temperatureC = 20.0,
            feelsLikeC = 20.0,
            humidityPercent = 50,
            dewPointC = 9.0,
            windSpeedKmh = 10.0,
            windGustKmh = 15.0,
            windDirectionDeg = 180,
            pressureHpa = 1013.0,
            uvIndex = 3.0,
            cloudCoverPercent = 20,
            precipitationMm = 0.0,
            visibilityKm = 16.0,
            weatherCode = 1,
            conditionTitle = "Mainly Clear",
            isDay = true,
            agreementScorePercent = 90,
            tempSpreadC = 1.0,
            activeStationCount = 2
        )
        val pwsReading = PersonalStationObservation(
            stationId = "KCASANFR123",
            stationName = "Backyard Sensor",
            provider = PersonalStationProvider.WEATHER_UNDERGROUND,
            observedAtMillis = 1700000000000L,
            temperatureC = 24.0,
            humidityPercent = 60,
            windSpeedKmh = 6.0,
            pressureHpa = 1016.0
        ).toStationReading()

        val modelReading = StationReading(
            stationId = "ECMWF-1",
            stationName = "ECMWF",
            sourceType = StationSourceType.NUMERICAL_MODEL,
            temperatureC = 20.0,
            humidityPercent = 50,
            windSpeedKmh = 10.0,
            pressureHpa = 1012.0,
            conditionLabel = "Clear"
        )

        val blended = ConsensusCalculator.recompute(
            baseConsensus = base,
            stations = listOf(pwsReading, modelReading),
            weights = StationWeightConfig()
        )
        // Expected weighted temp: (24.0 * 2.5 + 20.0 * 1.0) / 3.5 = 80 / 3.5 = 22.857°C
        assertEquals(22.857, blended.temperatureC, 0.02)
        assertEquals(2, blended.activeStationCount)
    }

    @Test
    fun radarPaletteRemapperMapsReflectivityAndVelocityAccuratelyAndPreservesAlpha() {
        // Reflectivity intensity should increase monotonically across standard NEXRAD tiers
        val iCyan = RadarTileColorRemapper.estimateReflectivityIntensity(0x20, 0xD0, 0xF0)
        val iGreen = RadarTileColorRemapper.estimateReflectivityIntensity(0x22, 0xC5, 0x5E)
        val iYellow = RadarTileColorRemapper.estimateReflectivityIntensity(0xFA, 0xCC, 0x15)
        val iRed = RadarTileColorRemapper.estimateReflectivityIntensity(0xEF, 0x20, 0x20)
        val iMagenta = RadarTileColorRemapper.estimateReflectivityIntensity(0xD9, 0x46, 0xEF)
        assertTrue("Expected cyan ($iCyan) < green ($iGreen)", iCyan < iGreen)
        assertTrue("Expected green ($iGreen) < yellow ($iYellow)", iGreen < iYellow)
        assertTrue("Expected yellow ($iYellow) < red ($iRed)", iYellow < iRed)
        assertTrue("Expected red ($iRed) < magenta ($iMagenta)", iRed < iMagenta)

        val deutConfig = RadarColorPaletteConfig.forPreset(RadarPalettePreset.DEUTERANOPIA_SAFE)
        assertTrue(deutConfig.requiresTileRemapping)

        // Transparent pixel remains 0, semi-transparent pixel preserves exact alpha
        assertEquals(0, RadarTileColorRemapper.remapReflectivityPixel(0x0022C55E, deutConfig))
        val semiGreen = 0x8022C55E.toInt()
        val remappedLight = RadarTileColorRemapper.remapReflectivityPixel(semiGreen, deutConfig)
        assertEquals(0x80, (remappedLight ushr 24) and 0xFF)
        val lightBlueChannel = remappedLight and 0xFF
        val lightRedChannel = (remappedLight shr 16) and 0xFF
        assertTrue("Deuteranopia light rain should shift to blue/cyan (b=$lightBlueChannel > r=$lightRedChannel)", lightBlueChannel > lightRedChannel)

        // Extreme hail pixel shifts toward gold/yellow in Deuteranopia preset
        val opaqueMagenta = 0xFFD946EF.toInt()
        val remappedExtreme = RadarTileColorRemapper.remapReflectivityPixel(opaqueMagenta, deutConfig)
        assertEquals(0xFF, (remappedExtreme ushr 24) and 0xFF)
        val extR = (remappedExtreme shr 16) and 0xFF
        val extG = (remappedExtreme shr 8) and 0xFF
        assertTrue("Deuteranopia extreme should be high-luminance yellow/gold (r=$extR, g=$extG)", extR > 210 && extG > 190)

        // Velocity remapping converts green inbound -> blue/cyan and red outbound -> warm gold
        val inboundGreen = 0xE000E020.toInt()
        val outboundRed = 0xE0F01010.toInt()
        val pixels = intArrayOf(0x00000000, inboundGreen, outboundRed)
        RadarTileColorRemapper.remapArgbBuffer(pixels, RadarTileRemapMode.VELOCITY, deutConfig)
        assertEquals(0, pixels[0])
        assertEquals(0xE0, (pixels[1] ushr 24) and 0xFF)
        assertEquals(0xE0, (pixels[2] ushr 24) and 0xFF)
        val inB = pixels[1] and 0xFF
        val inR = (pixels[1] shr 16) and 0xFF
        val outR = (pixels[2] shr 16) and 0xFF
        val outB = pixels[2] and 0xFF
        assertTrue("Inbound velocity should shift blue-dominant (b=$inB > r=$inR)", inB > inR)
        assertTrue("Outbound velocity should shift gold/orange-dominant (r=$outR > b=$outB)", outR > outB)

        // Classic NWS skips remapping entirely to leave native tiles untouched
        val classic = RadarColorPaletteConfig.forPreset(RadarPalettePreset.CLASSIC_NWS)
        assertFalse(classic.requiresTileRemapping)
        val unchanged = intArrayOf(inboundGreen)
        RadarTileColorRemapper.remapArgbBuffer(unchanged, RadarTileRemapMode.REFLECTIVITY, classic)
        assertEquals(inboundGreen, unchanged[0])
    }

    @Test
    fun radarPaletteCustomSlotsSwitchToCustomAndSanitizeOpaqueArgb() {
        val start = RadarColorPaletteConfig.forPreset(RadarPalettePreset.CLASSIC_NWS)
        assertEquals("Standard NWS", start.statusBadge())

        // Passing translucent/partial ARGB should be sanitized to opaque 0xFFxxxxxx and switch preset to CUSTOM
        val customized = start
            .withCustomSlot(PaletteColorSlot.STORM_TORNADO, 0x00CC79A7L)
            .withCustomSlot(PaletteColorSlot.RADAR_LIGHT, 0x1256B4E9L)
        assertEquals(RadarPalettePreset.CUSTOM, customized.preset)
        assertTrue(customized.requiresTileRemapping)
        assertEquals(0xFFCC79A7L, customized.stormArgbFor(StormCellSeverity.TORNADO))
        assertEquals(0xFFCC79A7L, customized.alertArgbFor(AlertSeverity.EXTREME))
        assertEquals(0xFF56B4E9L, customized.valueForSlot(PaletteColorSlot.RADAR_LIGHT))
        assertEquals("Custom", customized.statusBadge())
        assertTrue(customized.paletteSignature() != start.paletteSignature())

        // Monochrome preset enforces distinct shapes and high contrast outlines
        val mono = RadarColorPaletteConfig.forPreset(
            RadarPalettePreset.HIGH_CONTRAST_MONO,
            distinctSeverityPatterns = false,
            highContrastOutlines = false
        )
        assertTrue(mono.distinctSeverityPatterns)
        assertTrue(mono.highContrastOutlines)
    }

    @Test
    fun severeAlertClassifierDetectsTornadoFlashFloodHighWindAndLiveTelemetrySpikes() {
        // Hazard classification from event titles and tags
        assertEquals(
            SevereHazardCategory.TORNADO,
            SevereAlertClassifier.classifyHazard("Tornado Warning")
        )
        assertEquals(
            SevereHazardCategory.TORNADO,
            SevereAlertClassifier.classifyHazard("Severe Thunderstorm Warning", tornadoTag = "POSSIBLE")
        )
        assertEquals(
            SevereHazardCategory.FLASH_FLOOD,
            SevereAlertClassifier.classifyHazard("Flash Flood Warning")
        )
        assertEquals(
            SevereHazardCategory.HIGH_WIND,
            SevereAlertClassifier.classifyHazard("High Wind Warning")
        )
        assertEquals(
            SevereHazardCategory.OTHER_SEVERE,
            SevereAlertClassifier.classifyHazard("Severe Thunderstorm Warning")
        )

        val baseAlerts = listOf(
            SevereAlert(
                id = "urn:wind1",
                event = "High Wind Warning",
                severity = AlertSeverity.SEVERE,
                certainty = "Observed",
                urgency = "Immediate",
                headline = "Damaging gusts to 65 mph",
                description = "High winds across ridge lines",
                instruction = "Secure outdoor objects",
                areaDesc = "Metro County",
                senderName = "NWS",
                effectiveIso = "2026-05-10T18:00:00Z",
                expiresIso = "2026-05-10T22:00:00Z"
            ),
            SevereAlert(
                id = "urn:flood1",
                event = "Flash Flood Warning",
                severity = AlertSeverity.SEVERE,
                certainty = "Observed",
                urgency = "Immediate",
                headline = "Flash flooding underway",
                description = "Heavy rainfall producing rapid runoff",
                instruction = "Move to higher ground",
                areaDesc = "Metro County",
                senderName = "NWS",
                effectiveIso = "2026-05-10T18:05:00Z",
                expiresIso = "2026-05-10T21:00:00Z"
            ),
            SevereAlert(
                id = "urn:tor1",
                event = "Tornado Warning",
                severity = AlertSeverity.EXTREME,
                certainty = "Observed",
                urgency = "Immediate",
                headline = "Tornado confirmed on radar",
                description = "Damaging tornado moving northeast",
                instruction = "Take shelter immediately",
                areaDesc = "Metro County",
                senderName = "NWS",
                effectiveIso = "2026-05-10T18:10:00Z",
                expiresIso = "2026-05-10T19:00:00Z"
            )
        )

        // Priority ordering must rank TORNADO > FLASH_FLOOD > HIGH_WIND
        val fullConfig = RealTimeSevereMonitorConfig()
        val ordered = SevereAlertClassifier.evaluateRealTimeHazards(
            alerts = baseAlerts,
            locationName = "Norman",
            windSpeedKmh = 30.0,
            windGustKmh = 40.0,
            precipRateMmPerHour = 10.0,
            config = fullConfig
        )
        assertEquals(
            listOf(
                SevereHazardCategory.TORNADO,
                SevereHazardCategory.FLASH_FLOOD,
                SevereHazardCategory.HIGH_WIND
            ),
            ordered.map { it.category }
        )

        // Disabling highWindEnabled suppresses HIGH_WIND pushes
        val noWind = SevereAlertClassifier.evaluateRealTimeHazards(
            alerts = baseAlerts,
            locationName = "Norman",
            windSpeedKmh = 95.0,
            windGustKmh = 110.0,
            precipRateMmPerHour = 10.0,
            config = fullConfig.copy(highWindEnabled = false)
        )
        assertFalse(noWind.any { it.category == SevereHazardCategory.HIGH_WIND })

        // Live station anemometer gust spike (>= 45 mph ~ 72.4 km/h) + torrential downpour (>= 35 mm/h)
        // synthesize immediate telemetry pushes when no official NWS wind/flood alert is active yet
        val telemetryPushes = SevereAlertClassifier.evaluateRealTimeHazards(
            alerts = emptyList(),
            locationName = "Norman",
            windSpeedKmh = 58.0,
            windGustKmh = 84.0,
            precipRateMmPerHour = 42.0,
            config = fullConfig.copy(highWindGustThresholdMph = 45),
            useMph = true,
            dayStamp = "2026-05-10"
        )
        assertEquals(2, telemetryPushes.size)
        assertEquals(SevereHazardCategory.FLASH_FLOOD, telemetryPushes[0].category)
        assertEquals(SevereHazardCategory.HIGH_WIND, telemetryPushes[1].category)
        assertTrue(telemetryPushes.all { it.isLiveTelemetryDerived })

        // Sample test pushes are tagged as test previews for each primary category
        listOf(
            SevereHazardCategory.TORNADO,
            SevereHazardCategory.FLASH_FLOOD,
            SevereHazardCategory.HIGH_WIND
        ).forEach { category ->
            val preview = SevereAlertClassifier.buildSampleTestPush(category, "Norman", useMph = true)
            assertEquals(category, preview.category)
            assertTrue(preview.isTestPreview)
            assertTrue(preview.title.contains("TEST"))
        }
    }

    @Test
    fun widgetSnapshotBuilderPopulatesHourlyDailyTelemetryAndSevereAlertBadge() {
        val base = sampleBundle(
            cloudCover = 85,
            humidity = 78,
            visibilityKm = 6.0,
            precipMm = 4.2,
            isDay = true
        )
        val tornadoAlert = SevereAlert(
            id = "urn:tor-widget",
            event = "Tornado Warning",
            severity = AlertSeverity.EXTREME,
            certainty = "Observed",
            urgency = "Immediate",
            headline = "Radar-indicated rotation approaching Test City",
            description = "Take shelter immediately",
            instruction = "Go to an interior room on the lowest floor",
            areaDesc = "Test County",
            senderName = "NWS",
            effectiveIso = "2026-05-10T18:00:00Z",
            expiresIso = "2026-05-10T19:00:00Z"
        )
        val hourlyItems = (1..6).map { idx ->
            HourlyForecastItem(
                timeIso = "2026-05-10T${12 + idx}:00",
                hourLabel = "${idx} PM",
                temperatureC = 18.0 + idx,
                precipProbability = idx * 15,
                precipitationMm = idx * 0.5,
                windSpeedKmh = 25.0,
                weatherCode = 61
            )
        }
        val dailyItems = listOf("Today", "Mon", "Tue", "Wed", "Thu").mapIndexed { idx, label ->
            DailyForecastItem(
                dateIso = "2026-05-${10 + idx}",
                dayLabel = label,
                tempMaxC = 22.0 + idx,
                tempMinC = 12.0 + idx,
                precipProbability = 20 + idx * 10,
                precipitationSumMm = 2.0,
                uvIndexMax = 6.0,
                windMaxKmh = 28.0,
                weatherCode = 61
            )
        }
        val richBundle = base.copy(
            consensus = base.consensus.copy(windSpeedKmh = 32.0, windGustKmh = 58.0, pressureHpa = 1004.0),
            hourly = hourlyItems,
            daily = dailyItems,
            alerts = listOf(tornadoAlert),
            airQuality = AirQualityMetrics(
                usAqi = 42,
                pm25 = 8.4,
                pm10 = 15.0,
                ozone = 34.0,
                nitrogenDioxide = 10.0,
                uvIndex = 4.0,
                uvIndexClearSky = 5.0
            )
        )

        val snapshot = WidgetSnapshotBuilder.fromBundle(richBundle, useFahrenheit = true, useMph = true)
        assertEquals(1, snapshot.activeAlertCount)
        assertEquals("TORNADO", snapshot.topAlertBadge)
        assertEquals("Tornado Warning", snapshot.topAlertTitle)
        assertEquals("Alert: Tornado Warning", snapshot.rainSummaryLine)
        assertEquals(5, snapshot.hourlySlots.size)
        assertEquals("1 PM", snapshot.hourlySlots.first().timeLabel)
        assertEquals("15%", snapshot.hourlySlots.first().precipBadge)
        assertEquals(4, snapshot.dailySlots.size)
        assertEquals("Today", snapshot.dailySlots.first().dayLabel)
        assertEquals("42", snapshot.aqiDisplay)
        assertEquals("78%", snapshot.humidityDisplay)
        assertEquals("1004 hPa", snapshot.pressureDisplay)
        assertTrue("Expected gust info in windDisplay, got ${snapshot.windDisplay}", snapshot.windDisplay.contains("G "))
    }

    @Test
    fun backgroundPolicyPlannerComputesPowerProfilesStormBoostAndDozeBatching() {
        val ecoConfig = BackgroundUsageConfig().withPowerMode(BackgroundPowerMode.ECO)
        assertEquals(180, ecoConfig.widgetSyncIntervalMinutes)
        assertTrue(ecoConfig.wifiOnlyWidgetSync)
        assertTrue(ecoConfig.pauseRoutineSyncOnLowBattery)

        val ecoMonitor = RealTimeSevereMonitorConfig(backgroundPollMinutes = 60)
        val calmEcoPlan = BackgroundPolicyPlanner.computePlan(
            usageConfig = ecoConfig,
            monitorConfig = ecoMonitor,
            notificationsEnabled = true,
            hasActiveSevereAlert = false
        )
        assertTrue(calmEcoPlan.scheduleAlertJob)
        assertEquals(60, calmEcoPlan.alertIntervalMinutes)
        assertFalse(calmEcoPlan.alertBoostedByActiveStorm)
        assertTrue(calmEcoPlan.alertRequiresBatteryNotLow)
        assertTrue(calmEcoPlan.alertFlexMinutes >= 5)
        assertTrue(calmEcoPlan.scheduleWidgetJob)
        assertEquals(180, calmEcoPlan.widgetIntervalMinutes)
        assertTrue(calmEcoPlan.widgetRequiresUnmeteredWifi)
        assertTrue(calmEcoPlan.persistAcrossReboot)

        // When an active severe warning is underway, auto-boost tightens alert checks to 15 min
        // and lifts the Eco low-battery gate so critical Tornado/Flood updates keep arriving
        val stormEcoPlan = BackgroundPolicyPlanner.computePlan(
            usageConfig = ecoConfig,
            monitorConfig = ecoMonitor,
            notificationsEnabled = true,
            hasActiveSevereAlert = true
        )
        assertTrue(stormEcoPlan.alertBoostedByActiveStorm)
        assertEquals(15, stormEcoPlan.alertIntervalMinutes)
        assertFalse(stormEcoPlan.alertRequiresBatteryNotLow)

        // Storm Guard profile runs on any network with 30m widget refresh and never pauses on low battery
        val guardConfig = BackgroundUsageConfig().withPowerMode(BackgroundPowerMode.STORM_GUARD)
        val guardPlan = BackgroundPolicyPlanner.computePlan(
            usageConfig = guardConfig,
            monitorConfig = RealTimeSevereMonitorConfig(backgroundPollMinutes = 15),
            notificationsEnabled = true,
            hasActiveSevereAlert = false
        )
        assertEquals(15, guardPlan.alertIntervalMinutes)
        assertEquals(30, guardPlan.widgetIntervalMinutes)
        assertFalse(guardPlan.widgetRequiresUnmeteredWifi)
        assertFalse(guardPlan.widgetRequiresBatteryNotLow)

        // Disabling notifications disables the alert job while still allowing widget sync
        val widgetsOnlyPlan = BackgroundPolicyPlanner.computePlan(
            usageConfig = BackgroundUsageConfig(),
            monitorConfig = RealTimeSevereMonitorConfig(backgroundPollMinutes = 30),
            notificationsEnabled = false,
            hasActiveSevereAlert = false
        )
        assertFalse(widgetsOnlyPlan.scheduleAlertJob)
        assertTrue(widgetsOnlyPlan.scheduleWidgetJob)
    }

    @Test
    fun historicalRadarEngineBuildsRollingAndQuantizedUtcArchiveFrames() {
        // 2026-07-15T18:37:42Z -> quantizes to 2026-07-15T18:35:00Z
        val fixedNowMs = 1784140662_000L
        val quantizedAnchorMs = HistoricalRadarEngine.quantizeToFiveMinutesUtc(fixedNowMs)
        assertEquals(0L, quantizedAnchorMs % (5 * 60_000L))
        assertEquals("202607151835", HistoricalRadarEngine.formatIemUtcStamp(fixedNowMs))

        // 1H window uses fast rolling layers (-50m .. -5m) plus live (0)
        val oneHourFrames = HistoricalRadarEngine.buildNexradHistoricalFrames(
            window = HistoricalLookbackWindow.PAST_1H,
            nowMillis = fixedNowMs
        )
        assertEquals(11, oneHourFrames.size)
        assertEquals(-50, oneHourFrames.first().offsetMinutes)
        assertEquals(0, oneHourFrames.last().offsetMinutes)
        assertEquals("nexrad-n0q-900913-m50m", oneHourFrames.first().iemLayerName)
        assertEquals("nexrad-n0q-900913-m05m", oneHourFrames[oneHourFrames.size - 2].iemLayerName)
        assertEquals("nexrad-n0q-900913", oneHourFrames.last().iemLayerName)
        assertTrue(
            oneHourFrames.first().buildTileUrl(6, 15, 24)
                .endsWith("/nexrad-n0q-900913-m50m/6/15/24.png")
        )

        // 6H window spans -360m..0 in 30m steps (13 frames), using quantized UTC archive layers for <= -60m
        val sixHourFrames = HistoricalRadarEngine.buildNexradHistoricalFrames(
            window = HistoricalLookbackWindow.PAST_6H,
            nowMillis = fixedNowMs
        )
        assertEquals(13, sixHourFrames.size)
        assertEquals(-360, sixHourFrames.first().offsetMinutes)
        assertEquals(0, sixHourFrames.last().offsetMinutes)
        assertEquals("nexrad-n0q-900913-m30m", sixHourFrames[sixHourFrames.size - 2].iemLayerName)
        assertEquals("nexrad-n0q-900913", sixHourFrames.last().iemLayerName)

        val archiveRegex = Regex("""^nexrad-n0q-900913-\d{12}$""")
        sixHourFrames.filter { it.offsetMinutes <= -60 }.forEach { spec ->
            assertTrue("Expected archive layer for ${spec.offsetMinutes}m, got ${spec.iemLayerName}",
                archiveRegex.matches(spec.iemLayerName))
            val minuteDigits = spec.iemLayerName.takeLast(2).toInt()
            assertEquals(0, minuteDigits % 5)
        }
        for (i in 1 until sixHourFrames.size) {
            assertTrue(sixHourFrames[i].epochMillis > sixHourFrames[i - 1].epochMillis)
        }

        // Relative offset labels
        assertEquals("LIVE", HistoricalRadarEngine.formatRelativeOffset(0))
        assertEquals("-45m", HistoricalRadarEngine.formatRelativeOffset(-45))
        assertEquals("-2h 30m", HistoricalRadarEngine.formatRelativeOffset(-150))
        assertEquals("-2h", HistoricalRadarEngine.formatRelativeOffset(-120))
        assertEquals("+20m", HistoricalRadarEngine.formatRelativeOffset(20))
    }

    @Test
    fun historicalLoopRangeAndStormBackProjectionTrackPastStormMotion() {
        val range = HistoricalLoopRange(startIndex = 2, endIndex = 5)
        assertTrue(range.isCustomRange(frameCount = 11))
        assertFalse(HistoricalLoopRange(0, 10).isCustomRange(frameCount = 11))

        // Forward A-B loop wraps 5 -> 2
        val (fwdNext, fwdDir) = range.advance(
            currentIndex = 5,
            frameCount = 11,
            direction = HistoricalLoopDirection.FORWARD,
            goingForward = true
        )
        assertEquals(2, fwdNext)
        assertTrue(fwdDir)

        // Ping-pong bounce sequence: 4 -> 5 -> 4 -> 3 -> 2 -> 3
        val bounceSteps = mutableListOf<Int>()
        var idx = 4
        var forward = true
        repeat(5) {
            val (nextIdx, nextForward) = range.advance(
                currentIndex = idx,
                frameCount = 11,
                direction = HistoricalLoopDirection.PING_PONG,
                goingForward = forward
            )
            bounceSteps += nextIdx
            idx = nextIdx
            forward = nextForward
        }
        assertEquals(listOf(5, 4, 3, 2, 3), bounceSteps)

        // Storm cell moving due North at 60 km/h: 60 minutes ago it should be ~60 km due South
        val cell = TrackedStormCell(
            id = "cell-north-1",
            label = "S1",
            title = "Severe Thunderstorm",
            severity = StormCellSeverity.SEVERE,
            latitude = 35.5,
            longitude = -97.5,
            headingTowardDeg = 0,
            movingFromDeg = 180,
            speedKmh = 60.0,
            sourceLabel = "NOAA NWS",
            waypoints = emptyList(),
            arrival = StormArrivalPrediction(
                isOverhead = true,
                willImpactTarget = true,
                etaMinutes = 0,
                closestApproachKm = 0.0,
                currentDistanceKm = 0.0
            )
        )

        val replay = HistoricalRadarEngine.computeHistoricalStormReplay(
            cell = cell,
            frameOffsetMinutes = -60,
            lookbackMinutes = 120,
            targetLat = 35.5,
            targetLon = -97.5
        )
        assertTrue("Expected past storm latitude south of 35.0, got ${replay.replayLatitude}", replay.replayLatitude < 35.0)
        assertEquals(-97.5, replay.replayLongitude, 0.01)
        assertEquals(60.0, replay.distanceTraveledSinceFrameKm, 0.6)
        assertEquals(60.0, replay.distanceToTargetAtFrameKm, 0.6)
        assertEquals(4, replay.breadcrumbs.size)
        for (i in 1 until replay.breadcrumbs.size) {
            assertTrue(
                "Breadcrumbs should progress northward from oldest to newest",
                replay.breadcrumbs[i].latitude > replay.breadcrumbs[i - 1].latitude
            )
        }
    }

    @Test
    fun radarInspectorEngineMatchesNwsWarningPolygonsAndComputesPinEta() {
        val warningPolygon = listOf(
            GeoPoint(35.0, -98.0),
            GeoPoint(35.0, -97.0),
            GeoPoint(36.0, -97.0),
            GeoPoint(36.0, -98.0)
        )
        assertTrue(RadarInspectorEngine.isPointInPolygon(35.5, -97.5, warningPolygon))
        assertFalse(RadarInspectorEngine.isPointInPolygon(34.5, -97.5, warningPolygon))
        assertFalse(RadarInspectorEngine.isPointInPolygon(35.5, -96.5, warningPolygon))

        val alert = SevereAlert(
            id = "nws-tor-box",
            event = "Tornado Warning",
            severity = AlertSeverity.EXTREME,
            certainty = "Observed",
            urgency = "Immediate",
            headline = "Tornado Warning issued until 6:30 PM",
            description = "Confirmed large tornado moving north.",
            instruction = "Take shelter immediately.",
            areaDesc = "Central County",
            senderName = "NWS",
            effectiveIso = "2026-07-15T18:00:00Z",
            expiresIso = "2026-07-15T18:30:00Z",
            polygons = listOf(warningPolygon)
        )
        val stormCell = TrackedStormCell(
            id = "tor-1",
            label = "TOR1",
            title = "Tornado Warning",
            severity = StormCellSeverity.TORNADO,
            latitude = 35.0,
            longitude = -97.5,
            headingTowardDeg = 0, // Moving due North toward pin at 35.5, -97.5 (~55.6 km away)
            movingFromDeg = 180,
            speedKmh = 55.6,
            sourceLabel = "NWS Doppler Motion",
            trend = StormCellTrend.INTENSIFYING,
            waypoints = emptyList(),
            arrival = StormArrivalPrediction(
                isOverhead = false,
                willImpactTarget = true,
                etaMinutes = 60,
                closestApproachKm = 0.0,
                currentDistanceKm = 55.6
            )
        )
        val spatialPoint = SpatialFieldPoint(
            label = "North Grid",
            latitude = 35.52,
            longitude = -97.48,
            temperatureC = 28.0,
            windSpeedKmh = 42.0,
            windDirectionDeg = 190,
            precipRateMmPerHour = 12.4
        )

        val inspection = RadarInspectorEngine.inspectLocation(
            pinLat = 35.5,
            pinLon = -97.5,
            userLat = 35.0,
            userLon = -97.5,
            alerts = listOf(alert),
            stormCells = listOf(stormCell),
            spatialField = listOf(spatialPoint)
        )
        assertEquals(1, inspection.containingAlerts.size)
        assertEquals("Tornado Warning", inspection.containingAlerts.first().event)
        assertEquals("N", inspection.bearingCardinal)
        assertEquals(55.6, inspection.distanceFromUserKm, 1.0)
        assertEquals("tor-1", inspection.nearestStormCell?.id)
        assertEquals(60, inspection.etaToPinMinutes)
        assertEquals("North Grid", inspection.nearestSpatialPoint?.label)
    }

    @Test
    fun stormCellTrendClassifierDetectsIntensifyingSteadyAndWeakeningCells() {
        val (torTrend, _) = StormCellTrackerEngine.classifyCellTrend(
            severity = StormCellSeverity.TORNADO,
            alert = null,
            precipRateMmPerHour = null,
            windGustKmh = null
        )
        assertEquals(StormCellTrend.INTENSIFYING, torTrend)

        val weakeningAlert = SevereAlert(
            id = "weak-1",
            event = "Severe Thunderstorm Warning",
            severity = AlertSeverity.SEVERE,
            certainty = "Observed",
            urgency = "Immediate",
            headline = "Storm weakening as it moves east",
            description = "The storm is gradually weakening and dissipating.",
            instruction = "Stay alert.",
            areaDesc = "County",
            senderName = "NWS",
            effectiveIso = "",
            expiresIso = ""
        )
        val (weakTrend, _) = StormCellTrackerEngine.classifyCellTrend(
            severity = StormCellSeverity.SEVERE,
            alert = weakeningAlert
        )
        assertEquals(StormCellTrend.WEAKENING, weakTrend)

        val (steadyTrend, _) = StormCellTrackerEngine.classifyCellTrend(
            severity = StormCellSeverity.HEAVY_CONVECTIVE,
            alert = null,
            precipRateMmPerHour = 3.2,
            windGustKmh = 48.0
        )
        assertEquals(StormCellTrend.STEADY, steadyTrend)

        val (lightTrailingTrend, _) = StormCellTrackerEngine.classifyCellTrend(
            severity = StormCellSeverity.PRECIP_CELL,
            alert = null,
            precipRateMmPerHour = 0.5,
            windGustKmh = 20.0
        )
        assertEquals(StormCellTrend.WEAKENING, lightTrailingTrend)
    }
}





