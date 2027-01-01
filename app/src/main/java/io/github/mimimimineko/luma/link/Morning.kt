package io.github.mimimimineko.luma.link

import io.github.mimimimineko.luma.model.PhoneSettings
import java.time.Instant
import java.time.ZoneId

/** いま朝の画面を出すなら、どれを出すか。 */
sealed interface Morning {
    val scene: String

    /** 鳴る前の朝焼け。[progress] は 0 から 1 へ進む。 */
    data class Dawn(val next: NextAlarm, val progress: Float) : Morning {
        override val scene get() = next.scene
    }

    /** [reachable] が false なら、スマホからの知らせが途切れている。 */
    data class Ringing(val ring: PhoneRing, val pressed: Boolean, val hushed: Boolean, val reachable: Boolean) : Morning {
        override val scene get() = ring.scene
    }

    data class Greeting(override val scene: String) : Morning

    companion object {
        private const val MINUTE = 60_000L
        private const val LIVE_MILLIS = 6_000L
        private const val GREETING_MILLIS = 3 * MINUTE
        private const val QUIET_MILLIS = 2 * 60 * MINUTE

        /** 合図が来なくても、この時間がたったら朝焼けを終える。 */
        private const val LATE_MILLIS = 2 * MINUTE

        private fun isMorning(at: Long, zone: ZoneId) = Instant.ofEpochMilli(at).atZone(zone).hour in 3..11

        /** [dismissed] は、本人が触って閉じた時刻。 */
        fun of(link: LinkState, settings: PhoneSettings, now: Long, dismissed: Long, zone: ZoneId): Morning? {
            if (!settings.paired) return null
            link.ring?.let {
                return Ringing(it, pressed = link.command.isNotEmpty(), hushed = link.hushed == it.id, reachable = now - link.seenAt < LIVE_MILLIS)
            }
            val ended = link.ended
            val sinceEnd = now - link.endedAt
            if (settings.greeting && ended != null && link.stopped && link.snoozeUntil == null && !ended.test &&
                dismissed < link.endedAt && sinceEnd in 0 until GREETING_MILLIS && isMorning(now, zone)
            ) return Greeting(ended.scene)
            val next = link.next ?: return null
            val start = next.at - settings.dawnMinutes * MINUTE
            // 二度寝のあいだや、くり返し鳴るアラームの合間には、朝焼けを始めない。
            val resting = link.snoozeUntil != null || (link.endedAt > 0 && start - link.endedAt < QUIET_MILLIS)
            if (settings.dawnMinutes <= 0 || resting || !isMorning(next.at, zone) || dismissed >= start) return null
            if (now < start || now >= next.at + LATE_MILLIS) return null
            return Dawn(next, ((now - start).toFloat() / (settings.dawnMinutes * MINUTE)).coerceIn(0f, 1f))
        }
    }
}

/** つながりを伝えることば。[trouble] なら目立たせる。 */
data class PhoneWords(val short: String, val detail: String, val trouble: Boolean, val next: NextAlarm?, val snoozeUntil: Long?) {
    companion object {
        private const val FRESH_MILLIS = 25 * 60_000L

        /** スマホは画面を消して置いておくと通信を休むので、夜のあいだ知らせがなくても、すぐには異常と言わない。 */
        private const val REST_MILLIS = 10 * 60 * 60_000L

        fun of(link: LinkState, settings: PhoneSettings, online: Boolean, now: Long, clock: (Long) -> String): PhoneWords? {
            if (!settings.paired) return null
            fun words(short: String, detail: String, trouble: Boolean) = PhoneWords(short, detail, trouble, link.next?.takeIf { it.at > now }, link.snoozeUntil?.takeIf { it > now })
            val seen = "最後の確認 ${clock(link.seenAt)}"
            val age = now - link.seenAt
            return when {
                !online -> words("未接続", "LumaがWi-Fiにつながっていません", true)
                link.seenAt == 0L || age > REST_MILLIS -> words("未接続", if (link.seenAt == 0L) "まだ知らせが届いていません" else "$seen から知らせがありません", true)
                // 予定の時刻を過ぎたのに、鳴ったとも変わったとも届いていない。
                link.ring == null && link.next != null && now > link.next.at + 90_000L -> words("未接続", "${clock(link.next.at)} の合図が届きませんでした", true)
                age <= FRESH_MILLIS -> words("接続中", "${settings.name}とつながっています", false)
                else -> words("待機中", "スマホは休止中。$seen", false)
            }
        }
    }
}
