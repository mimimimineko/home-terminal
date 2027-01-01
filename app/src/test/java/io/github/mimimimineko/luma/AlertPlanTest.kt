package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.AlertSign
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.ui.AlertPlan
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPlanTest {
    private val alerts = Samples.alerts(Instant.EPOCH)
    private val critical = alerts[0]
    private val warning = alerts[1]

    @Test
    fun olderSettingsKeepTheirMeaning() {
        val onlyCritical = LumaJson.decodeFromString<Settings>("""{"takeoverFrom":"CRITICAL"}""")
        assertEquals(listOf(critical), AlertPlan.of(alerts, onlyCritical).full)
        val both = LumaJson.decodeFromString<Settings>("""{"takeoverFrom":"WARNING"}""")
        assertEquals(alerts, AlertPlan.of(alerts, both).full)
        assertEquals(AlertShape.NONE, both.withSign(Severity.WARNING, AlertSign()).signOf(Severity.WARNING).shape)
    }

    @Test
    fun theRestFollowsOnceTheFullScreenIsAcknowledged() {
        val settings = Settings(warningSign = AlertSign(AlertShape.TICKER, blink = true))
        val first = AlertPlan.of(alerts, settings)
        assertEquals(listOf(critical), first.shown)
        assertTrue(first.band.isEmpty())
        assertNull(first.blink)
        val second = AlertPlan.of(alerts, settings, first.shown.map { it.mark }.toSet())
        assertEquals(listOf(warning), second.band)
        assertEquals(AlertShape.TICKER, second.shape)
        assertEquals(Severity.WARNING, second.blink)
        assertTrue(AlertPlan.of(alerts, settings, alerts.map { it.mark }.toSet()).shown.isEmpty())
    }

    @Test
    fun theHeaviestDecidesTheShapeAndBlinkCanStandAlone() {
        val plan = AlertPlan.of(alerts, Settings(criticalSign = AlertSign(AlertShape.BANNER), warningSign = AlertSign(AlertShape.TICKER)))
        assertEquals(AlertShape.BANNER, plan.shape)
        assertEquals(alerts, plan.band)
        val blink = AlertPlan.of(alerts, Settings(criticalSign = AlertSign(blink = true)))
        assertTrue(blink.blinkOnly)
        assertEquals(listOf(critical), blink.shown)
    }

    @Test
    fun anAcknowledgedAlertComesBackWhenItGetsWorse() {
        val settings = Settings(warningSign = AlertSign(AlertShape.BANNER))
        val known = setOf(warning.mark)
        assertTrue(AlertPlan.of(listOf(warning), settings, known).shown.isEmpty())
        assertEquals(1, AlertPlan.of(listOf(warning.copy(severity = Severity.CRITICAL)), settings, known).full.size)
    }
}
