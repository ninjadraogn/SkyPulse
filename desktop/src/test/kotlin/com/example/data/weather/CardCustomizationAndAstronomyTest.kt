package com.example.data.weather

import com.example.desktop.platform.DesktopLocalTuningStore
import com.example.desktop.platform.WindowsAppDataPaths
import com.example.desktop.platform.WindowsJsonStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardCustomizationAndAstronomyTest {

    @Test
    fun `pixel clean default folds standalone moon card into sunrise sunset`() {
        val clean = ForecastLayoutConfig.forPreset(ForecastLayoutPreset.PIXEL_CLEAN)
        assertTrue(ForecastCardId.MOON_ASTRONOMY in clean.hidden)
        assertEquals("Sunrise, sunset & moon", BentoTileId.SUNRISE_SUNSET.label)

        val nerd = ForecastLayoutConfig.forPreset(ForecastLayoutPreset.DATA_NERD)
        assertFalse(ForecastCardId.MOON_ASTRONOMY in nerd.hidden)
    }

    @Test
    fun `card options sanitize custom labels and validate item limits`() {
        val dirty = ForecastCardOptions(
            compact = true,
            showDetails = false,
            itemLimit = 999,
            accentStyle = CardAccentStyle.WARM_PEACH,
            customLabel = "Line1\nLine2\tSuperLongCustomLabelValueExceedingThirtyTwoChars"
        )

        val hourlyNorm = dirty.normalized(ForecastCardId.HOURLY)
        assertEquals(0, hourlyNorm.itemLimit)
        assertFalse(hourlyNorm.customLabel.contains("\n"))
        assertFalse(hourlyNorm.customLabel.contains("\t"))
        assertTrue(hourlyNorm.customLabel.length <= 32)

        val validHourly = dirty.copy(itemLimit = 12).normalized(ForecastCardId.HOURLY)
        assertEquals(12, validHourly.itemLimit)

        val unsupportedLimit = dirty.copy(itemLimit = 12).normalized(ForecastCardId.WEATHER_BRIEF)
        assertEquals(0, unsupportedLimit.itemLimit)
    }

    @Test
    fun `card options json round trips and handles legacy corrupt payloads`() {
        val source = mapOf(
            ForecastCardId.HOURLY to ForecastCardOptions(
                compact = true,
                showDetails = false,
                itemLimit = 12,
                accentStyle = CardAccentStyle.RAIN_BLUE,
                customLabel = "Commute Hours"
            ),
            ForecastCardId.WEATHER_BRIEF to ForecastCardOptions() // default should be omitted
        )

        val encoded = DesktopLocalTuningStore.encodeCardOptionsJson(source)
        val decoded = DesktopLocalTuningStore.parseCardOptionsJson(encoded)
        assertEquals(1, decoded.size)
        val hourly = decoded[ForecastCardId.HOURLY]!!
        assertTrue(hourly.compact)
        assertFalse(hourly.showDetails)
        assertEquals(12, hourly.itemLimit)
        assertEquals(CardAccentStyle.RAIN_BLUE, hourly.accentStyle)
        assertEquals("Commute Hours", hourly.customLabel)

        assertTrue(DesktopLocalTuningStore.parseCardOptionsJson(null).isEmpty())
        assertTrue(DesktopLocalTuningStore.parseCardOptionsJson("{not-json").isEmpty())
        assertTrue(DesktopLocalTuningStore.parseCardOptionsJson("{\"UNKNOWN_CARD\":{\"compact\":true}}").isEmpty())
    }

    @Test
    fun `local tuning store persists per card options and clearAll wipes them`() {
        val store = DesktopLocalTuningStore(WindowsJsonStore(WindowsAppDataPaths.createTempForTest().settingsFile))
        store.clearAll()

        val customized = ForecastLayoutConfig()
            .updateCardOptions(
                ForecastCardId.TEN_DAY,
                ForecastCardOptions(
                    compact = true,
                    showDetails = true,
                    itemLimit = 5,
                    accentStyle = CardAccentStyle.MINIMAL_OUTLINE,
                    customLabel = "Trip Week"
                )
            )
            .showCard(ForecastCardId.MOON_ASTRONOMY)

        store.saveForecastLayoutConfig(customized)
        val loaded = store.loadForecastLayoutConfig()
        assertFalse(ForecastCardId.MOON_ASTRONOMY in loaded.hidden)
        assertEquals(5, loaded.optionsFor(ForecastCardId.TEN_DAY).itemLimit)
        assertEquals("Trip Week", loaded.optionsFor(ForecastCardId.TEN_DAY).customLabel)

        store.clearAll()
        val afterWipe = store.loadForecastLayoutConfig()
        assertTrue(ForecastCardId.MOON_ASTRONOMY in afterWipe.hidden)
        assertTrue(afterWipe.optionsFor(ForecastCardId.TEN_DAY).isDefault())
    }

    @Test
    fun `moon astronomy calculator computes bounded illumination and valid phase name`() {
        // Known New Moon epoch: 2000-01-06T18:14:00Z
        val newMoon = MoonAstronomyCalculator.compute(947182440000L)
        assertEquals("New Moon", newMoon.phaseName)
        assertTrue(newMoon.illuminationPercent in 0..5)

        // Half a synodic month later -> Full Moon
        val fullMoon = MoonAstronomyCalculator.compute(947182440000L + (14.7653 * 86_400_000.0).toLong())
        assertEquals("Full Moon", fullMoon.phaseName)
        assertTrue(fullMoon.illuminationPercent in 95..100)
    }

    @Test
    fun `alert acknowledgement hides unchanged alerts and resurfaces updated alerts`() {
        val original = SevereAlert(
            id = "nws-flood-watch-01",
            event = "Flood Watch",
            severity = AlertSeverity.MODERATE,
            headline = "Flood Watch until Friday night",
            areaDesc = "Bay Area",
            description = "Heavy rain possible.",
            instruction = "Monitor local forecasts.",
            effectiveIso = "2026-12-30T13:16:00-08:00",
            expiresIso = "2027-01-02T04:00:00-08:00",
            senderName = "NWS San Francisco CA",
            certainty = "Possible",
            urgency = "Future"
        )

        val fp = AlertAcknowledgementHelper.fingerprintFor(original)
        assertEquals(24, fp.length)
        assertTrue(fp.all { it in '0'..'9' || it in 'a'..'f' })

        val ackMap = mapOf(original.id to fp)
        assertTrue(AlertAcknowledgementHelper.isAcknowledged(original, ackMap))
        assertFalse(AlertAcknowledgementHelper.wasUpdatedSinceAcknowledge(original, ackMap))

        // Issuing agency upgrades severity / headline / expiration -> must reappear as Updated
        val updated = original.copy(
            severity = AlertSeverity.SEVERE,
            headline = "Flood Watch upgraded — heavy runoff imminent",
            expiresIso = "2027-01-02T10:00:00-08:00"
        )
        assertFalse(AlertAcknowledgementHelper.isAcknowledged(updated, ackMap))
        assertTrue(AlertAcknowledgementHelper.wasUpdatedSinceAcknowledge(updated, ackMap))

        // Unrelated alert stays unacknowledged and not marked Updated
        val other = original.copy(id = "nws-wind-adv-02", event = "Wind Advisory")
        assertFalse(AlertAcknowledgementHelper.isAcknowledged(other, ackMap))
        assertFalse(AlertAcknowledgementHelper.wasUpdatedSinceAcknowledge(other, ackMap))
    }

    @Test
    fun `local tuning store persists acknowledged alerts and wipes them on clearAll`() {
        val store = DesktopLocalTuningStore(WindowsJsonStore(WindowsAppDataPaths.createTempForTest().settingsFile))
        store.clearAll()

        val sample = mapOf("nws-flood-01" to "a1b2c3d4e5f6a1b2c3d4e5f6")
        store.saveAcknowledgedAlerts(sample)
        assertEquals(sample, store.loadAcknowledgedAlerts())

        store.clearAll()
        assertTrue(store.loadAcknowledgedAlerts().isEmpty())
    }

    @Test
    fun `standalone tiles can move freely to any slot via moveCardToTarget`() {
        val config = ForecastLayoutConfig()
        val movedToTop = config.moveCardToTarget(ForecastCardId.HUMIDITY_TILE, ForecastCardId.WEATHER_BRIEF)
        assertEquals(ForecastCardId.HUMIDITY_TILE, movedToTop.order.first())

        val targetIndexBefore = movedToTop.order.indexOf(ForecastCardId.TEN_DAY)
        val movedNearBottom = movedToTop.moveCardToTarget(ForecastCardId.WIND_TILE, ForecastCardId.TEN_DAY)
        val windIdx = movedNearBottom.order.indexOf(ForecastCardId.WIND_TILE)
        assertEquals(targetIndexBefore, windIdx)
        assertEquals(movedToTop.order.size, movedNearBottom.order.size)

        // Moving onto itself is a safe no-op
        assertEquals(movedNearBottom.order, movedNearBottom.moveCardToTarget(ForecastCardId.UV_TILE, ForecastCardId.UV_TILE).order)
    }
}

