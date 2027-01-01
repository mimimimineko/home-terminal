package io.github.mimimimineko.luma.link

import kotlinx.serialization.Serializable

/**
 * WakeClock と Luma のあいだのことば。WakeClock 側は luma/LumaLink.kt にある。
 *
 * スマホは、いまの状態を丸ごと送る。「鳴った」「止めた」を別々に送らないので、途中の1通が届かなくても次の1通でそろう。
 * 項目を足すときは初期値を付ける。知らない項目は読み飛ばすので、片方だけ新しくても動く。
 */
object Protocol {
    const val SERVICE = "_luma._tcp"
    const val PORT = 47800
    const val VERSION = 1
    const val PAIR = "/v1/pair"
    const val STATE = "/v1/state"
}

@Serializable
data class PairRequest(val code: String, val phoneId: String, val name: String)

@Serializable
data class PairReply(val token: String = "", val lumaId: String = "", val lumaName: String = "", val version: Int = Protocol.VERSION, val error: String = "")

@Serializable
data class PhoneState(
    /** 送るたびに増える番号。遅れて届いた古い状態を捨てるために使う。 */
    val seq: Long,
    val next: NextAlarm? = null,
    val ring: PhoneRing? = null,
    /** スヌーズのあと、もう一度鳴る時刻（ミリ秒）。 */
    val snoozeUntil: Long? = null,
    /** 最後に鳴っていたものを、本人が止めたなら true。鳴り終わっただけなら false。 */
    val stopped: Boolean = false,
    /** スマホで連携を外したとき true。 */
    val bye: Boolean = false,
)

/** [early] は、雨などで早めた分数。 */
@Serializable
data class NextAlarm(val at: Long, val label: String = "", val scene: String = "", val early: Int = 0)

@Serializable
data class PhoneRing(
    /** 1回の鳴動に1つ。スヌーズのあとの鳴動は別のものになる。 */
    val id: String,
    val label: String = "",
    val sound: String = "",
    val scene: String = "",
    /** だんだん大きくする秒数。 */
    val ramp: Int = 0,
    /** 鳴り始めてからのミリ秒。 */
    val elapsed: Long = 0,
    /** スヌーズできるなら、その分数。 */
    val snooze: Int? = null,
    /** Lumaのボタンで止めてよいか。計算問題などで止める設定のときは false。 */
    val canStop: Boolean = true,
    /** スマホが時刻などを読み上げているあいだ true。 */
    val speaking: Boolean = false,
    val test: Boolean = false,
)

/** [command] は、Lumaの画面で押されたボタン。[ring] に当てはまる鳴動にだけ効く。 */
@Serializable
data class StateReply(val command: String = "", val ring: String = "", val error: String = "") {
    companion object {
        const val STOP = "stop"
        const val SNOOZE = "snooze"
    }
}
