package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.display.LightPolicy
import io.github.mimimimineko.luma.model.DisplaySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayTest {
    private val settings = DisplaySettings(offLux = 5, offAfterSeconds = 60, minBrightness = 2, maxBrightness = 80)

    @Test
    fun turnsOffOnlyAfterStayingDark() {
        val policy = LightPolicy()
        assertFalse(policy.isDark(3f, 0, settings))
        assertFalse(policy.isDark(3f, 59_000, settings))
        assertFalse("途中で明るくなったら数え直す", policy.isDark(50f, 59_500, settings))
        assertFalse(policy.isDark(3f, 60_000, settings))
        assertTrue(policy.isDark(3f, 120_000, settings))
    }

    @Test
    fun doesNotFlickerAroundTheThreshold() {
        val policy = LightPolicy()
        policy.isDark(3f, 0, settings)
        assertTrue(policy.isDark(3f, 60_000, settings))
        assertTrue("消灯の境目を少し超えただけでは点けない", policy.isDark(8f, 100_000, settings))
        assertTrue(policy.isDark(100f, 101_000, settings))
        assertTrue("一瞬の光では点けない", policy.isDark(2f, 101_500, settings))
        policy.isDark(100f, 102_000, settings)
        assertFalse(policy.isDark(100f, 103_000, settings))
    }

    @Test
    fun staysOnWithoutASensorOrWhenDisabled() {
        val policy = LightPolicy()
        for (t in 0L..600_000L step 60_000) {
            assertFalse(policy.isDark(null, t, settings))
            assertFalse(LightPolicy().isDark(0f, t, settings.copy(offWhenDark = false)))
        }
    }

    @Test
    fun brightnessRisesWithTheRoomWithinLimits() {
        val steps = listOf(0f, 5f, 50f, 200f, 500f, 10_000f).map { LightPolicy.brightness(it, settings) }
        assertEquals(steps.sorted(), steps)
        assertEquals(0.02f, steps.first(), 0.001f)
        assertEquals(0.8f, steps.last(), 0.001f)
        assertEquals(0.8f, LightPolicy.brightness(null, settings), 0.001f)
    }

    @Test
    fun scheduleCanCrossMidnight() {
        val from = 23 * 60
        val until = 6 * 60
        assertTrue(LightPolicy.inWindow(23 * 60 + 30, from, until))
        assertTrue(LightPolicy.inWindow(0, from, until))
        assertFalse(LightPolicy.inWindow(until, from, until))
        assertFalse(LightPolicy.inWindow(12 * 60, from, until))
        assertFalse(LightPolicy.inWindow(12 * 60, 60, 60))
    }
}
