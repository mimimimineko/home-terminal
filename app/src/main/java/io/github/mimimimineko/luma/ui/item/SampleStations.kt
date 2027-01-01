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

    enum class Scene { ONTIME, COMING, LATE, PLANNED }

    fun state(now: ZonedDateTime, scene: Scene = Scene.ONTIME): StationState {
        val minute = now.hour * 60 + now.minute
        val read = now.minusMinutes(1).toInstant()
        // 次の電車まで何分か。遅れている見本では、予定の時刻を過ぎている。
        val first = minute + when (scene) {
            Scene.COMING -> 1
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
            Scene.COMING -> listOf(train(SOUTH, first, at("Oimachi"), omori), train(SOUTH, first + 6, at("Shinagawa"), null))
            Scene.LATE -> listOf(train(SOUTH, first, at("Shinagawa"), at("Oimachi"), 4), train(SOUTH, first + 6, at("TakanawaGateway"), null, 2))
            else -> listOf(train(SOUTH, first, at("Oimachi"), null), train(SOUTH, first + 6, at("TakanawaGateway"), at("Shinagawa")))
        }
        val north = listOf(train(NORTH, first, at("Kamata"), null), train(NORTH, first + 6, at("Tsurumi"), at("Kawasaki")))
        val pick = StationPick.OMORI
        val tables = StationTables(omori, pick.line.copy(code = "JK"), order, SOUTH, NORTH, table(NORTH, listOf(at("Omiya"))) + table(SOUTH, listOf(at("Isogo"), at("Ofuna"), at("Sakuragicho"))))
        return StationState(mapOf(pick.id to Feed(tables, read)), if (scene == Scene.PLANNED) emptyMap() else mapOf(pick.line.id to Feed(south + north, read)))
    }
}
