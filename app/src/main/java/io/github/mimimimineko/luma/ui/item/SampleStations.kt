package io.github.mimimimineko.luma.ui.item

import io.github.mimimimineko.luma.data.DayTable
import io.github.mimimimineko.luma.data.Departure
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.StationName
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.StationState
import io.github.mimimimineko.luma.data.StationTables
import io.github.mimimimineko.luma.data.TrainSpot
import java.time.Instant
import java.time.ZonedDateTime

/** 見本の発車標。時刻も列車の動きも作ったもので、本物の時刻表ではない。 */
internal object SampleStations {
    private const val SOUTH = "odpt.RailDirection:Southbound"
    private const val NORTH = "odpt.RailDirection:Northbound"
    private fun name(id: String, name: String, code: String) = StationName("odpt.Station:JR-East.KeihinTohokuNegishi.$id", name, code)
    private val omori = name("Omori", "大森", "JK18")
    private val order = listOf(
        name("Omiya", "大宮", "JK47"), name("Tamachi", "田町", "JK22"), name("TakanawaGateway", "高輪ゲートウェイ", "JK21"), name("Shinagawa", "品川", "JK20"),
        name("Oimachi", "大井町", "JK19"), omori, name("Kamata", "蒲田", "JK17"), name("Kawasaki", "川崎", "JK16"), name("Tsurumi", "鶴見", "JK15"), name("Sakuragicho", "桜木町", "JK11"), name("Isogo", "磯子", "JK06"), name("Ofuna", "大船", "JK01"),
    )
    private fun at(id: String) = order.first { it.id.endsWith(".$id") }

    enum class Scene { ONTIME, LATE, PLANNED }

    fun state(now: ZonedDateTime, scene: Scene = Scene.ONTIME): StationState {
        val minute = now.hour * 60 + now.minute
        val read = now.minusMinutes(1).toInstant()
        // 次の電車まで何分か。遅れている見本では、予定の時刻を過ぎている。
        val first = minute + when (scene) {
            Scene.LATE -> -1
            else -> 4
        }
        fun table(direction: String, ends: List<StationName>) = listOf("Weekday", "SaturdayHoliday").map { calendar ->
            DayTable(
                direction, calendar, emptySet(), Instant.parse("2026-07-17T02:00:00Z"),
                (0 until 200).map { i ->
                    val m = first.mod(6) + 300 + i * 6
                    Departure(m, "普通", listOf(ends[i % ends.size]), "$direction-$m", last = i == 199)
                },
            )
        }
        fun train(direction: String, m: Int, from: StationName, to: StationName?, delay: Int = 0) = TrainSpot("$direction-$m", direction, from.id, to?.id, delay * 60, 10, read, null)
        val south = when (scene) {
            Scene.LATE -> listOf(train(SOUTH, first, at("Shinagawa"), at("Oimachi"), 4), train(SOUTH, first + 6, at("TakanawaGateway"), null, 2))
            else -> listOf(train(SOUTH, first, at("Oimachi"), null), train(SOUTH, first + 6, at("TakanawaGateway"), at("Shinagawa")))
        }
        val north = listOf(train(NORTH, first, at("Kamata"), null), train(NORTH, first + 6, at("Tsurumi"), at("Kawasaki")))
        val pick = StationPick.OMORI
        val tables = StationTables(omori, pick.line.copy(code = "JK"), order, SOUTH, NORTH, table(NORTH, listOf(at("Omiya"))) + table(SOUTH, listOf(at("Isogo"), at("Ofuna"), at("Sakuragicho"))))
        return StationState(mapOf(pick.id to Feed(tables, read)), if (scene == Scene.PLANNED) emptyMap() else mapOf(pick.line.id to Feed(south + north, read)))
    }

    /** ひな形の見本で、大森といっしょに並べる都営の駅。[order] は上りの端から下りの端へ、間の駅を省いた並び。 */
    private class Other(val pick: StationPick, val code: String, val order: List<StationName>)

    private fun other(pick: StationPick, code: String, vararg order: Pair<String, String>) =
        Other(pick, code, order.map { (number, name) -> StationName("odpt.Station:${pick.line.id.substringAfter(':')}.$number", name, code + number) })

    private val others = StationPick.SPARE.drop(1).zip(
        listOf<(StationPick) -> Other>(
            { other(it, "A", "20" to "押上", "13" to "日本橋", "12" to "宝町", "11" to "東銀座", "10" to "新橋", "09" to "大門", "08" to "三田", "07" to "泉岳寺", "01" to "西馬込") },
            { other(it, "I", "27" to "西高島平", "07" to "内幸町", "06" to "御成門", "05" to "芝公園", "04" to "三田", "03" to "白金高輪", "02" to "白金台", "01" to "目黒") },
            { other(it, "S", "21" to "本八幡", "09" to "馬喰横山", "08" to "岩本町", "07" to "小川町", "06" to "神保町", "05" to "九段下", "04" to "市ヶ谷", "03" to "曙橋", "01" to "新宿") },
        ),
    ) { pick, make -> make(pick) }

    /** 何路線か並べるひな形の見本。 */
    fun several(now: ZonedDateTime): StationState {
        val own = state(now)
        val read = now.minusMinutes(1).toInstant()
        val minute = now.hour * 60 + now.minute
        val made = others.mapIndexed { i, o ->
            val here = o.order.first { it.name == o.pick.name }
            val at = o.order.indexOf(here)
            val first = minute + 2 + i
            fun table(direction: String, end: StationName) = listOf("Weekday", "SaturdayHoliday").map { calendar ->
                DayTable(direction, calendar, emptySet(), Instant.parse("2026-07-17T02:00:00Z"), (0 until 200).map { n -> (first.mod(5) + 300 + n * 5).let { Departure(it, "普通", listOf(end), "$direction-$it") } })
            }
            fun train(direction: String, m: Int, from: Int, to: Int?) = TrainSpot("$direction-$m", direction, o.order[from].id, to?.let { o.order[it].id }, 0, 8, read, null)
            val spots = listOf(train(SOUTH, first, at - 1, null), train(SOUTH, first + 5, at - 3, at - 2), train(NORTH, first, at + 1, null), train(NORTH, first + 5, at + 3, at + 2))
            Triple(o.pick, StationTables(here, o.pick.line.copy(code = o.code), o.order, SOUTH, NORTH, table(NORTH, o.order.first()) + table(SOUTH, o.order.last())), spots)
        }
        return StationState(own.tables + made.associate { (pick, tables) -> pick.id to Feed(tables, read) }, own.spots + made.associate { (pick, _, spots) -> pick.line.id to Feed(spots, read) })
    }
}
