package io.github.mimimimineko.luma.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.absoluteValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** 発車標に出す駅。[id] は公共交通オープンデータセンターの駅の名前。1つの駅でも路線ごとに違う。 */
@Serializable
data class StationPick(val id: String, val name: String, val line: TrainLine) {
    companion object {
        /** 本人の希望で、最初は大森駅。 */
        val OMORI = StationPick("odpt.Station:JR-East.KeihinTohokuNegishi.Omori", "大森", TrainLine.KEIHIN_TOHOKU)

        /** 何路線か並べるひな形に、初めに入れる駅。大森のほかは、トークンがなくても出る都営の駅。 */
        val SPARE = listOf(
            OMORI, StationPick("odpt.Station:Toei.Asakusa.Shimbashi", "新橋", TrainLine.ASAKUSA),
            StationPick("odpt.Station:Toei.Mita.Mita", "三田", TrainLine.MITA), StationPick("odpt.Station:Toei.Shinjuku.Jimbocho", "神保町", TrainLine.OPEN[1]),
        )
    }
}

/** 発車標の枠ごとの設定を [io.github.mimimimineko.luma.model.Item.options] に読み書きする。 */
object StationOptions {
    const val STATION = "station"

    /** 出す方面。[BOTH] か、進行方向の名前。 */
    const val DIRECTION = "direction"
    const val PLATFORM = "platform"
    const val TOWARD = "toward"
    const val BOTH = "both"

    fun station(options: Map<String, String>): StationPick = options[STATION]?.let {
        try {
            LumaJson.decodeFromString<StationPick>(it)
        } catch (e: SerializationException) {
            // 読めないものは、選んでいないのと同じに扱う。
            null
        }
    } ?: StationPick.OMORI

    fun write(station: StationPick): String = LumaJson.encodeToString(station)
}

data class StationName(val id: String, val name: String, val code: String = "") {
    /** この駅がある路線。乗り入れ先の駅なら、乗った路線とは会社も色も違う。 */
    val line: TrainLine get() = id.substringAfter(':').substringBeforeLast('.').let { TrainLine("odpt.Railway:$it", "", it.substringBefore('.')) }
}

/** 時刻表の1本。[minute] は、その日の0時からの分。夜中の0時台から2時台は前の日の続きなので、24時以降として数える。 */
data class Departure(
    val minute: Int,
    val type: String,
    val to: List<StationName>,
    /** 列車の位置と突き合わせるための名前。出していない会社もある。 */
    val train: String? = null,
    val cars: Int? = null,
    val platform: String? = null,
    val last: Boolean = false,
    val origin: Boolean = false,
)

/** ある方面の、ある曜日の時刻表。[days] は、決まった日だけの時刻表の日付。[made] はデータが作られた時刻。 */
data class DayTable(val direction: String, val calendar: String, val days: Set<LocalDate>, val made: Instant?, val departures: List<Departure>)

data class StationTables(
    val station: StationName,
    val line: TrainLine,
    /** 路線の駅の並び。環状線では、同じ駅が2度出ることがある。 */
    val order: List<StationName>,
    /** [order] の順に進む方向と、逆の方向。 */
    val ascending: String?,
    val descending: String?,
    val tables: List<DayTable>,
    /** 種別の名前。列車の位置に付いている種別を、時刻表の種別と比べるために使う。 */
    val types: Map<String, String> = emptyMap(),
) {
    val directions: List<String> get() = tables.map { it.direction }.distinct().sortedBy { d -> if (d == descending) 0 else if (d == ascending) 1 else 2 }

    /** その日に使う時刻表。日付が決まっているもの、曜日のものの順に探す。 */
    fun on(date: LocalDate, direction: String): List<DayTable> {
        val own = tables.filter { it.direction == direction }
        own.filter { date in it.days }.ifEmpty { null }?.let { return it }
        for (name in calendars(date)) own.filter { it.calendar == name }.ifEmpty { null }?.let { return it }
        return emptyList()
    }

    /** 「蒲田・磯子・大船」のような、この方面の主な行き先。時刻表に出てくるものだけから選ぶ。 */
    fun toward(direction: String): String {
        LOOPS[direction.substringAfter(':')]?.let { return it }
        val all = tables.filter { it.direction == direction }.flatMap { it.departures }.flatMap { it.to }
        val count = all.groupingBy { it.name }.eachCount()
        val names = count.entries.filter { it.value * 50 >= all.size }.sortedByDescending { it.value }.take(4).map { it.key }
        val places = order.map { it.name }
        val along = names.sortedBy { n -> places.indexOf(n).let { if (it < 0) Int.MAX_VALUE else if (direction == descending) places.size - it else it } }
        return if (along.isEmpty()) "" else along.joinToString("・") + "方面"
    }

    /** 普通だけが止まる駅。種別の分からない時刻表では、そうとは言えない。 */
    val localOnly: Boolean get() = tables.flatMap { it.departures }.let { all -> all.isNotEmpty() && all.all { it.type in EVERY_STOP } }

    /** 並びの端と端が同じ駅の、ぐるりと回る路線。 */
    private val round: Boolean get() = order.size > 2 && order.first().id == order.last().id

    /** 並びに2度出る駅。回る路線の端の駅は、同じ場所なので数えない。 */
    val twice: Set<String> get() = (if (round) order.drop(1) else order).groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys

    /** まだこの駅に着いていない列車がいる駅。回る路線では、通り過ぎた列車も先の駅にいるように見えるので、半周だけを見る。 */
    fun waiting(direction: String): List<StationName> = before(direction, if (round) order.size / 2 else order.size)

    /** この駅の手前の駅。遠い順。 */
    fun before(direction: String, count: Int): List<StationName> {
        val way = when (direction) {
            ascending -> order
            descending -> order.reversed()
            else -> return emptyList()
        }
        val path = if (round) way.drop(1) else way
        // 2度出る駅では、手前の駅が多いほうを使う。
        val at = path.indexOfLast { it.id == station.id }
        if (at < 0) return emptyList()
        return (count downTo 1).mapNotNull { back -> if (round) path[(at - back).mod(path.size)] else path.getOrNull(at - back) }
    }

    /** この駅に止まらない列車なら、その種別。通過するものと、手前で別の路線へ分かれるものがある。確かめられないときは null。 */
    fun skips(spot: TrainSpot): String? {
        val type = types[spot.type] ?: return null
        if (type in EVERY_STOP || type == "特急" && line.id in UNLISTED) return null
        val rows = tables.filter { it.direction == spot.direction }.flatMap { it.departures }
        return type.takeIf { rows.isNotEmpty() && rows.none { it.type.isEmpty() || it.type == type || it.train == spot.train } }
    }

    companion object {
        internal val EVERY_STOP = setOf("普通", "各駅停車", "各停")

        private val RANKS = listOf("快特", "特急", "特快|特別快速", "急行", "快速", "準急").map(::Regex)

        /** 普通より上の種別を、よく止まるものに限って、速そうな順に。朝の数本だけの駅は数えない。 */
        internal fun upper(types: List<String>): List<String> {
            val above = types.filter { it.isNotEmpty() && it !in EVERY_STOP }
            if (above.size * 10 < types.size) return emptyList()
            return above.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
                .sortedBy { t -> RANKS.indexOfFirst { it.containsMatchIn(t) }.let { if (it < 0) RANKS.size else it } * 2 + if (Regex("通勤|区間").containsMatchIn(t)) 1 else 0 }
        }

        /** 特急が時刻表に入っていない路線（2027年1月2日に確認）。止まる駅でも時刻表に出てこないので、止まらないとは言えない。 */
        private val UNLISTED = listOf("Chuo", "ChuoRapid", "Ome").map { "odpt.Railway:JR-East.$it" }

        /** 環状に走る電車には行き先がないので、回る向きで呼ぶ。 */
        val LOOPS = mapOf("InnerLoop" to "内回り", "OuterLoop" to "外回り")

        /** この日に当てはまる曜日の区分。細かいものから順に。 */
        fun calendars(date: LocalDate): List<String> {
            val day = date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
            val holiday = Holidays.name(date) != null
            return when {
                holiday || date.dayOfWeek == DayOfWeek.SUNDAY -> listOf("Holiday", "Sunday", "SaturdayHoliday")
                date.dayOfWeek == DayOfWeek.SATURDAY -> listOf("Saturday", "SaturdayHoliday")
                else -> listOf(day, "Weekday")
            } + "Everyday"
        }

        fun label(calendar: String): String = when {
            calendar == "Weekday" -> "平日"
            calendar == "SaturdayHoliday" -> "土休日"
            calendar == "Saturday" -> "土曜"
            calendar == "Holiday" || calendar == "Sunday" -> "休日"
            calendar.startsWith("Specific") -> "特別な日"
            else -> ""
        }
    }
}

/** いま走っている列車。[from] を出て [to] に向かっている。[to] が null なら [from] の駅のあたりにいる。 */
data class TrainSpot(
    val train: String, val direction: String?, val from: String?, val to: String?,
    val delaySeconds: Int?, val cars: Int?, val at: Instant?, val until: Instant?,
    /** 種別の id。 */
    val type: String? = null,
)

data class StationState(
    val tables: Map<String, Feed<StationTables>> = emptyMap(),
    /** 路線ごとの、走っている列車。位置を出していない会社の路線は入らない。 */
    val spots: Map<String, Feed<List<TrainSpot>>> = emptyMap(),
    /** 普通しか止まらない駅ごとの、切り替え先。自分も含めて、路線の並び順。 */
    val near: Map<String, List<NearStation>> = emptyMap(),
)

/** 近くの駅と、そこに止まる普通より上の種別。自分の駅では [types] が空。 */
data class NearStation(val pick: StationPick, val types: List<String>)

/** 発車標の1行。[spot] があれば、時刻表だけでなく実際の動きも分かっている。 */
data class SignRow(val departure: Departure, val date: LocalDate, val spot: TrainSpot?) {
    val delay: Int get() = ((spot?.delaySeconds ?: 0) + 30) / 60
    val scheduled: LocalDateTime get() = date.atStartOfDay().plusMinutes(departure.minute.toLong())
    val expected: LocalDateTime get() = scheduled.plusMinutes(delay.toLong())
    val cars: Int? get() = departure.cars ?: spot?.cars
    val time: String get() = scheduled.let { "%d:%02d".format(it.hour, it.minute) }
}

/** 手前の駅からこの駅までの図。[position] は、手前の駅を 0 とした列車の場所で、駅と駅の間なら .5 が付く。 */
data class Approach(val stations: List<StationName>, val trains: List<Mark>) {
    /** [skips] は、この駅に止まらない列車の種別。 */
    data class Mark(val position: Float, val delay: Int, val skips: String? = null)
}

/** ある方面の発車標に出すもののすべて。 */
data class Sign(
    val rows: List<SignRow>,
    val calendar: String,
    val made: Instant?,
    /** 列車の位置の時刻。null なら、時刻表の予定しか分からない。 */
    val seenAt: Instant?,
    val approach: Approach?,
    /** 今日の電車はもうなく、[rows] は次の日のもの。 */
    val over: Boolean,
) {
    companion object {
        /** 夜中の3時までは、前の日の時刻表が続く。 */
        const val DAY_START = 3
        const val WAY = 3

        fun of(tables: StationTables, direction: String, spots: Feed<List<TrainSpot>>?, now: LocalDateTime, instant: Instant): Sign {
            val today = now.minusHours(DAY_START.toLong()).toLocalDate()
            val minute = now.truncatedTo(ChronoUnit.MINUTES)
            val live = spots?.takeIf { !it.isStale(instant, SPOT_STALE) }?.value.orEmpty().filter { it.until?.isBefore(instant) != true }
            val byTrain = live.associateBy { it.train }
            val ahead = (tables.waiting(direction) + tables.station).map { it.id }
            // 大江戸線の都庁前のように、並びに2度出る駅では、止まっている列車がどちらにいるのか分からない。
            val twice = tables.twice
            fun coming(s: TrainSpot): Boolean {
                val at = ahead.indexOf(s.from)
                return at in 0 until ahead.lastIndex && if (s.to == null || s.to == s.from) s.from !in twice else ahead.lastIndexOf(s.to) > at
            }
            fun rows(date: LocalDate): List<SignRow> {
                val plain = tables.on(date, direction).flatMap { it.departures }.sortedBy { it.minute }.map { SignRow(it, date, null) }
                // 山手線では同じ番号の列車が何周もし、朝と晩に走ることもある。時刻がいちばん近い1本だけを、いまの列車とみなす。
                fun away(row: SignRow) = ChronoUnit.MINUTES.between(row.scheduled, now).absoluteValue
                val nearest = plain.filter { it.departure.train in byTrain && away(it) <= NEAR }.groupBy { it.departure.train }.values.mapNotNull { same -> same.minByOrNull(::away) }.toSet()
                return plain.map { if (it in nearest) it.copy(spot = byTrain[it.departure.train]) else it }
            }
            val left = rows(today).filter { r ->
                val s = r.spot
                val here = s != null && s.from == tables.station.id
                // 位置が分かるなら、遅れの数字より、まだ手前にいるかどうかを信じる。時刻を大きく過ぎたものは信じない。
                val waiting = s != null && (here && s.to == null || coming(s)) && !r.expected.isBefore(minute.minusMinutes(LATE))
                val gone = here && s.to != null
                !gone && (waiting || !r.expected.isBefore(minute))
            }.sortedBy { it.expected }
            val shown = left.ifEmpty { rows(today.plusDays(1)) }
            val table = tables.on(if (left.isEmpty()) today.plusDays(1) else today, direction)
            val way = tables.before(direction, WAY)
            val path = (way + tables.station).map { it.id }
            val marks = live.filter { it.direction == direction }.mapNotNull { s ->
                val at = path.indexOf(s.from)
                // この駅へ向かっていない列車は、図に描かない。
                if (at < 0 || s.to != null && s.to != s.from && path.lastIndexOf(s.to) <= at) return@mapNotNull null
                Approach.Mark(if (s.to == null || s.to == s.from) at.toFloat() else at + 0.5f, ((s.delaySeconds ?: 0) + 30) / 60, tables.skips(s))
            }
            // 1本も届かないのは、走っていないのか、位置が出ていないのか区別できない。分からないものとして扱う。
            val seen = if (live.isEmpty()) null else live.mapNotNull { it.at }.minOrNull() ?: spots?.updatedAt
            return Sign(
                shown, StationTables.label(table.firstOrNull()?.calendar.orEmpty()), table.mapNotNull { it.made }.minOrNull(), seen,
                if (way.isEmpty() || seen == null) null else Approach(way + tables.station, marks.sortedBy { it.position }),
                over = left.isEmpty(),
            )
        }

        private const val NEAR = 180L

        /** 遅れの数字が追いつかずに、予定を過ぎても手前にいる列車を待つ分。 */
        private const val LATE = 10L
        val SPOT_STALE: java.time.Duration = java.time.Duration.ofMinutes(3)
    }
}
