package io.github.mimimimineko.luma.display

import io.github.mimimimineko.luma.model.DisplaySettings
import kotlin.math.log10

/** 部屋の明るさから、画面の明るさと消灯を決める計算。端末の機能には触れない。 */
class LightPolicy {
    private var darkSince: Long? = null
    private var brightSince: Long? = null
    private var dark = false

    /** 消灯すべきなら true。境目でちらつかないよう、点け直しは消灯より明るい値で判断する。 */
    fun isDark(lux: Float?, nowMillis: Long, settings: DisplaySettings): Boolean {
        if (!settings.offWhenDark || lux == null) {
            reset()
            return false
        }
        if (!dark) {
            brightSince = null
            if (lux <= settings.offLux) {
                val since = darkSince ?: nowMillis.also { darkSince = it }
                if (nowMillis - since >= settings.offAfterSeconds * 1000L) dark = true
            } else {
                darkSince = null
            }
        } else {
            darkSince = null
            if (lux > settings.offLux * 2 + 1) {
                val since = brightSince ?: nowMillis.also { brightSince = it }
                if (nowMillis - since >= WAKE_AFTER_MILLIS) dark = false
            } else {
                brightSince = null
            }
        }
        return dark
    }

    private fun reset() {
        dark = false
        darkSince = null
        brightSince = null
    }

    companion object {
        const val WAKE_AFTER_MILLIS = 1_000L
        private const val FULL_LUX = 500.0

        /** 0..1。人の目の感じ方に合わせて対数で上げ、500ルクスで最大にする。 */
        fun brightness(lux: Float?, settings: DisplaySettings): Float {
            val low = settings.minBrightness / 100f
            val high = settings.maxBrightness / 100f
            if (!settings.autoBrightness || lux == null) return high
            val t = (log10(lux.coerceAtLeast(0f) + 1.0) / log10(FULL_LUX + 1)).coerceIn(0.0, 1.0).toFloat()
            return low + (high - low) * t
        }

        fun inWindow(minuteOfDay: Int, from: Int, until: Int): Boolean = when {
            from == until -> false
            from < until -> minuteOfDay in from until until
            else -> minuteOfDay >= from || minuteOfDay < until
        }
    }
}
