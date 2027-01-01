package io.github.mimimimineko.luma.link

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import io.github.mimimimineko.luma.R
import java.io.IOException
import kotlin.math.roundToInt

/** スマホと同じ音を、Lumaからも鳴らす。毎秒呼ばれても、変わったところだけを直す。 */
class RingPlayer(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var player: MediaPlayer? = null
    private var playing = ""
    private var before = -1
    private var volume = -1

    fun play(ring: PhoneRing, from: Long, percent: Int) {
        if (ring.sound == "none") return stop()
        setDeviceVolume(percent)
        if (playing != ring.sound) {
            release()
            playing = ring.sound
            player = open(sounds[ring.sound] ?: R.raw.alarm_smart_1)
        }
        val level = level(System.currentTimeMillis() - from, ring.ramp, ring.speaking)
        player?.setVolume(level, level)
    }

    fun stop() {
        release()
        if (before >= 0) audio.setStreamVolume(AudioManager.STREAM_ALARM, before, 0)
        before = -1
        volume = -1
    }

    private fun release() {
        player?.release()
        player = null
        playing = ""
    }

    private fun setDeviceVolume(percent: Int) {
        if (percent == volume) return
        volume = percent
        if (before < 0) before = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, (max * percent / 100f).roundToInt().coerceIn(1, max), 0)
    }

    private fun open(sound: Int): MediaPlayer? {
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            p.setDataSource(context, Uri.parse("android.resource://${context.packageName}/$sound"))
            p.isLooping = true
            p.setVolume(0f, 0f)
            p.prepare()
            p.start()
            p
        } catch (e: IOException) {
            Log.w("Luma", "sound", e)
            p.release()
            null
        }
    }

    companion object {
        private val sounds = mapOf(
            "cute_1" to R.raw.alarm_cute_1, "cute_2" to R.raw.alarm_cute_2,
            "smart_1" to R.raw.alarm_smart_1, "smart_2" to R.raw.alarm_smart_2,
            "cool_1" to R.raw.alarm_cool_1, "cool_2" to R.raw.alarm_cool_2,
            "modern_1" to R.raw.alarm_modern_1, "modern_2" to R.raw.alarm_modern_2,
            "nature_1" to R.raw.alarm_nature_1, "nature_2" to R.raw.alarm_nature_2, "nature_3" to R.raw.alarm_nature_3,
            "nature_4" to R.raw.alarm_nature_4, "nature_5" to R.raw.alarm_nature_5,
            "elec_1" to R.raw.alarm_elec_1, "elec_2" to R.raw.alarm_elec_2,
            "island_1" to R.raw.alarm_island_1, "gift_1" to R.raw.alarm_gift_1, "gift_2" to R.raw.alarm_gift_2, "gift_3" to R.raw.alarm_gift_3,
        )

        /** だんだん大きく。スマホが時刻を読んでいるあいだは、声が聞こえるよう小さくする。 */
        fun level(elapsed: Long, rampSeconds: Int, speaking: Boolean): Float {
            val t = if (rampSeconds <= 0) 1f else (elapsed / (rampSeconds * 1000f)).coerceIn(0f, 1f)
            return (0.03f + 0.97f * t * t) * if (speaking) 0.12f else 1f
        }
    }
}
