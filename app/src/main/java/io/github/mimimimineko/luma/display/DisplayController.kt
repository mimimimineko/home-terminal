package io.github.mimimimineko.luma.display

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import io.github.mimimimineko.luma.model.DisplaySettings
import io.github.mimimimineko.luma.model.OffMode
import io.github.mimimimineko.luma.model.Settings
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first

enum class Panel {
    /** ふだんの表示。 */
    ON,

    /** 真っ黒な画面。端末は起きたまま。 */
    BLACK,

    /** 端末の画面そのものを消す。 */
    OFF,

    /** 消灯中に届いた重大アラートだけを暗く出す。 */
    NIGHT_ALERT,
}

data class DisplayState(val panel: Panel = Panel.ON, val brightness: Float = 1f)

/** 照度センサーを読み、いま画面をどうするかを決める。実行は MainActivity と ScreenOffService が行う。 */
class DisplayController(
    context: Context,
    private val scope: CoroutineScope,
    private val settings: StateFlow<Settings>,
    /** 朝の画面を出すあいだの明るさ。部屋が暗くても、消灯の時刻でも、こちらを優先する。 */
    private val glow: StateFlow<Float?> = MutableStateFlow(null),
    private val canTurnOff: () -> Boolean,
) {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val lightSensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_LIGHT)
    val hasLightSensor = lightSensor != null

    private val policy = LightPolicy()
    private val _lux = MutableStateFlow<Float?>(null)
    val lux: StateFlow<Float?> = _lux
    private val readings = MutableStateFlow(0L)

    private val _state = MutableStateFlow(DisplayState())
    val state: StateFlow<DisplayState> = _state

    private var smoothed: Float? = null
    private var peekUntil = 0L
    private var alertUntil = 0L

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            _lux.value = event.values[0]
            readings.value++
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }

    fun start() {
        listen()
        scope.launch { glow.collect { evaluate() } }
        scope.launch {
            while (true) {
                evaluate()
                delay(TICK_MILLIS)
            }
        }
    }

    /** 消灯中に触られたとき、少しのあいだ点ける。 */
    fun peek(millis: Long = PEEK_MILLIS) {
        peekUntil = maxOf(peekUntil, SystemClock.elapsedRealtime() + millis)
        evaluate()
    }

    /** 重大アラートが新しく届いた。消灯中だけ意味を持つ。 */
    fun criticalAlert() {
        if (!settings.value.display.wakeOnCritical) return
        alertUntil = SystemClock.elapsedRealtime() + PEEK_MILLIS
        evaluate()
    }

    /**
     * 画面オフ中もセンサーが動くかを確かめる。登録し直すと、動いていれば今の値がすぐ届く。
     */
    suspend fun sensorAlive(): Boolean {
        if (lightSensor == null) return false
        val before = readings.value
        sensors.unregisterListener(listener)
        listen()
        return withTimeoutOrNull(PROBE_MILLIS) { readings.first { it > before } } != null
    }

    private fun listen() {
        lightSensor?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    private fun evaluate() {
        val now = SystemClock.elapsedRealtime()
        val display = settings.value.display
        // 消灯の判断は止めずに続けておく。朝の画面が終わったとき、暗ければすぐ消灯へ戻れる。
        val dark = policy.isDark(_lux.value, now, display)
        val scheduled = display.offBySchedule &&
            LocalTime.now().let { LightPolicy.inWindow(it.hour * 60 + it.minute, display.offFromMinute, display.offUntilMinute) }
        glow.value?.let {
            _state.value = DisplayState(Panel.ON, it)
            return
        }
        val panel = when {
            !dark && !scheduled -> Panel.ON
            now < peekUntil -> Panel.ON
            now < alertUntil -> Panel.NIGHT_ALERT
            canUseScreenOff(display, scheduled) -> Panel.OFF
            else -> Panel.BLACK
        }
        _state.value = DisplayState(panel, if (panel == Panel.ON) smooth(display) else NIGHT_BRIGHTNESS)
    }

    private fun canUseScreenOff(display: DisplaySettings, scheduled: Boolean) =
        display.offMode == OffMode.SCREEN_OFF && canTurnOff() && !display.wakeFails && (scheduled || !display.sensorSleepsWithScreen)

    /** 手をかざした程度でちらつかないよう、少しずつ寄せて、小さな差は無視する。 */
    private fun smooth(display: DisplaySettings): Float {
        val target = LightPolicy.brightness(_lux.value, display)
        val current = smoothed ?: target.also { smoothed = it }
        if (abs(target - current) < DEAD_BAND) return current
        return (current + (target - current) * 0.35f).also { smoothed = it }
    }

    private companion object {
        const val TICK_MILLIS = 500L
        const val PEEK_MILLIS = 30_000L
        const val PROBE_MILLIS = 3_000L
        const val DEAD_BAND = 0.02f
        const val NIGHT_BRIGHTNESS = 0.01f
    }
}
