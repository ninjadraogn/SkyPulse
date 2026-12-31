package com.example.data.weather

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.forecast.StargazingEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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

        val encoded = LocalTuningStore.encodeCardOptionsJson(source)
        val decoded = LocalTuningStore.parseCardOptionsJson(encoded)
        assertEquals(1, decoded.size)
        val hourly = decoded[ForecastCardId.HOURLY]!!
        assertTrue(hourly.compact)
        assertFalse(hourly.showDetails)
        assertEquals(12, hourly.itemLimit)
        assertEquals(CardAccentStyle.RAIN_BLUE, hourly.accentStyle)
        assertEquals("Commute Hours", hourly.customLabel)

        assertTrue(LocalTuningStore.parseCardOptionsJson(null).isEmpty())
        assertTrue(LocalTuningStore.parseCardOptionsJson("{not-json").isEmpty())
        assertTrue(LocalTuningStore.parseCardOptionsJson("{\"UNKNOWN_CARD\":{\"compact\":true}}").isEmpty())
    }

    @Test
    fun `local tuning store persists per card options and clearAll wipes them`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalTuningStore(context)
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
    fun `stargazing evaluator reflects clouds visibility and moonlight`() {
        val clearDark = StargazingEvaluator.evaluate(cloudCoverPercent = 5, visibilityKm = 18.0, moonIlluminationPercent = 5)
        assertEquals("Excellent", clearDark.rating)

        val brightFullMoon = StargazingEvaluator.evaluate(cloudCoverPercent = 10, visibilityKm = 16.0, moonIlluminationPercent = 96)
        assertTrue(brightFullMoon.summary.contains("bright moon"))

        val overcast = StargazingEvaluator.evaluate(cloudCoverPercent = 92, visibilityKm = 4.0, moonIlluminationPercent = 20)
        assertEquals("Obscured", overcast.rating)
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
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalTuningStore(context)
        store.clearAll()

        val sample = mapOf("nws-flood-01" to "a1b2c3d4e5f6a1b2c3d4e5f6")
        store.saveAcknowledgedAlerts(sample)
        assertEquals(sample, store.loadAcknowledgedAlerts())

        store.clearAll()
        assertTrue(store.loadAcknowledgedAlerts().isEmpty())
    }

    @Test
    fun `legacy bundled layout strings migrate cleanly to standalone tiles`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("skypulse_local_tuning", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("forecast_layout_order_json", """["WEATHER_BRIEF","PRECIP_CONSENSUS","BENTO_METRICS","TEN_DAY"]""")
            .putString("forecast_layout_hidden_json", """["PRECIP_CONSENSUS"]""")
            .commit()

        val migrated = LocalTuningStore(context).loadForecastLayoutConfig()
        assertTrue(ForecastCardId.PRECIP_TILE in migrated.order)
        assertTrue(ForecastCardId.CONSENSUS_TILE in migrated.order)
        assertTrue(ForecastCardId.WIND_TILE in migrated.order)
        assertTrue(ForecastCardId.SUN_MOON_TILE in migrated.order)
        assertTrue(ForecastCardId.UV_TILE in migrated.order)
        assertTrue(ForecastCardId.AIR_QUALITY_TILE in migrated.order)
        assertTrue(ForecastCardId.VISIBILITY_TILE in migrated.order)
        assertTrue(ForecastCardId.HUMIDITY_TILE in migrated.order)
        assertTrue(ForecastCardId.PRESSURE_TILE in migrated.order)
        assertTrue(ForecastCardId.CLOUD_GUSTS_TILE in migrated.order)
        assertTrue(ForecastCardId.POLLEN_CARD in migrated.order)

        // Legacy hidden PRECIP_CONSENSUS expands to both PRECIP_TILE and CONSENSUS_TILE
        assertTrue(ForecastCardId.PRECIP_TILE in migrated.hidden)
        assertTrue(ForecastCardId.CONSENSUS_TILE in migrated.hidden)

        LocalTuningStore(context).clearAll()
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
