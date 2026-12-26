package io.github.mimimimineko.luma

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.mimimimineko.luma.display.DisplayController
import io.github.mimimimineko.luma.display.Panel
import io.github.mimimimineko.luma.model.DisplaySettings
import io.github.mimimimineko.luma.model.OffMode
import io.github.mimimimineko.luma.model.Settings
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

/** 部屋の明るさが変わったときに、画面が実際にどの状態になるか。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class ScreenOffTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val light: Sensor = ShadowSensor.newInstance(Sensor.TYPE_LIGHT)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val settings = MutableStateFlow(Settings(display = DisplaySettings(offLux = 5, offAfterSeconds = 10)))
    private var allowed = true
    private lateinit var display: DisplayController

    @Before
    fun start() {
        shadowOf(sensors).addSensor(light)
        display = DisplayController(context, scope, settings) { allowed }
        display.start()
    }

    @After
    fun stop() = scope.cancel()

    private fun room(lux: Float, seconds: Long) {
        shadowOf(sensors).sendSensorEventToListeners(SensorEventBuilder.newBuilder().setSensor(light).setValues(floatArrayOf(lux)).build())
        pass(seconds)
    }

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    private val panel get() = display.state.value.panel

    @Test
    fun blackensWhenDarkAndReturnsWhenBright() {
        room(200f, 5)
        assertEquals(Panel.ON, panel)
        room(1f, 5)
        assertEquals(Panel.ON, panel)
        pass(8)
        assertEquals(Panel.BLACK, panel)
        assertTrue(display.state.value.brightness <= 0.01f)
        room(200f, 3)
        assertEquals(Panel.ON, panel)
    }

    @Test
    fun touchShowsTheScreenForAWhile() {
        room(1f, 15)
        display.peek()
        assertEquals(Panel.ON, panel)
        pass(31)
        assertEquals(Panel.BLACK, panel)
    }

    @Test
    fun criticalAlertLightsUpOnlyWhenAllowed() {
        room(1f, 15)
        display.criticalAlert()
        assertEquals(Panel.NIGHT_ALERT, panel)
        pass(31)
        assertEquals(Panel.BLACK, panel)
        settings.value = settings.value.copy(display = settings.value.display.copy(wakeOnCritical = false))
        display.criticalAlert()
        assertEquals(Panel.BLACK, panel)
    }

    @Test
    fun fallsBackToBlackWhenTheScreenCannotBeTurnedOff() {
        settings.value = settings.value.copy(display = settings.value.display.copy(offMode = OffMode.SCREEN_OFF))
        room(1f, 15)
        assertEquals(Panel.OFF, panel)
        allowed = false
        pass(1)
        assertEquals("許可がない", Panel.BLACK, panel)
        allowed = true
        settings.value = settings.value.copy(display = settings.value.display.copy(sensorSleepsWithScreen = true))
        pass(1)
        assertEquals("センサーが止まる端末", Panel.BLACK, panel)
    }

    @Test
    fun silentSensorIsNoticed() {
        val silent = scope.async { display.sensorAlive() }
        pass(4)
        assertFalse(silent.getCompleted())
        val working = scope.async { display.sensorAlive() }
        room(1f, 1)
        assertTrue(working.getCompleted())
    }
}
