package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.DayTable
import io.github.mimimimineko.luma.data.Departure
import io.github.mimimimineko.luma.data.FarStations
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.OdptStations
import io.github.mimimimineko.luma.data.Sign
import io.github.mimimimineko.luma.data.SourceException
import io.github.mimimimineko.luma.data.StationName
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.StationTables
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainSpot
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Screen
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StationsTest {
    private val server = MockWebServer()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    // ---------------- 時刻表から選ぶ ----------------

    private val up = "odpt.RailDirection:Northbound"
    private val down = "odpt.RailDirection:Southbound"
    private val names = listOf("品川", "大井町", "大森", "蒲田", "大船").map { StationName(it, it) }
    private fun train(time: String, id: String, last: Boolean = false) = Departure(OdptStations.minuteOf(time)!!, "普通", listOf(names.last()), id, last = last)
    private fun table(calendar: String, vararg departures: Departure, days: Set<LocalDate> = emptySet()) = DayTable(down, calendar, days, null, departures.toList())
    private fun tables(vararg all: DayTable) = StationTables(names[2], TrainLine.KEIHIN_TOHOKU, names, down, up, all.toList())
    private val weekday = LocalDate.of(2027, 1, 5)
    private val tokyo = ZoneId.of("Asia/Tokyo")

    private fun sign(tables: StationTables, now: LocalDateTime, vararg spots: TrainSpot): Sign {
        val instant = now.atZone(tokyo).toInstant()
        return Sign.of(tables, down, if (spots.isEmpty()) null else Feed(spots.toList(), instant), now, instant)
    }

    private fun spot(id: String, from: String, to: String?, delay: Int = 0, until: LocalDateTime? = null) = TrainSpot(id, down, from, to, delay, 10, null, until?.atZone(tokyo)?.toInstant())

    @Test
    fun theNightBelongsToTheDayBefore() {
        val all = tables(table("Weekday", train("23:50", "a"), train("00:30", "b", last = true), train("04:40", "c")), table("SaturdayHoliday", train("05:10", "h")))
        val late = sign(all, weekday.plusDays(1).atTime(0, 10))
        assertEquals("日付が変わっても、終電は前の日の続き", listOf("0:30"), late.rows.map { it.time })
        assertTrue(late.rows.single().departure.last)
        assertFalse(late.over)
        // 金曜の終電のあとは、土曜の始発。
        val over = sign(all, LocalDate.of(2027, 1, 9).atTime(0, 31))
        assertTrue(over.over)
        assertEquals(listOf("5:10"), over.rows.map { it.time })
        assertEquals("土休日", over.calendar)
    }

    @Test
    fun theDayDecidesTheTable() {
        val special = LocalDate.of(2027, 1, 6)
        val all = tables(table("Weekday", train("10:00", "w")), table("SaturdayHoliday", train("11:00", "h")), table("Specific.X", train("12:00", "s"), days = setOf(special)))
        fun first(day: LocalDate) = all.on(day, down).single().departures.single().train
        assertEquals("w", first(weekday))
        assertEquals("土曜", "h", first(LocalDate.of(2027, 1, 9)))
        assertEquals("祝日の月曜", "h", first(LocalDate.of(2027, 1, 11)))
        assertEquals("日付の決まった時刻表", "s", first(special))
        assertTrue(tables(table("Saturday", train("10:00", "x"))).on(weekday, down).isEmpty())
    }

    @Test
    fun aLateTrainStaysUntilItLeaves() {
        val all = tables(table("Weekday", train("10:00", "a"), train("10:06", "b")))
        val at = weekday.atTime(10, 4)
        assertEquals("時刻表だけなら、時刻を過ぎたら消える", listOf("10:06"), sign(all, at).rows.map { it.time })
        val late = sign(all, at, spot("a", "大井町", "大森", 240))
        assertEquals(listOf("10:00", "10:06"), late.rows.map { it.time })
        assertEquals(4, late.rows.first().delay)
        assertEquals("この駅に止まっている", listOf("10:00", "10:06"), sign(all, at, spot("a", "大森", null, 240)).rows.map { it.time })
        val gone = sign(all, at, spot("a", "大森", "蒲田", 240))
        assertEquals("もう出た", listOf("10:06"), gone.rows.map { it.time })
        // 位置のデータの期限が切れたら、時刻表の予定に戻る。
        val old = sign(all, at, spot("a", "大井町", "大森", 240, until = at.minusMinutes(1)))
        assertEquals(listOf("10:06"), old.rows.map { it.time })
    }

    @Test
    fun theMapShowsTheTrainsBeforeThisStation() {
        val all = tables(table("Weekday", train("10:00", "a"), train("10:06", "b")))
        val map = sign(all, weekday.atTime(9, 55), spot("a", "大井町", "大森"), spot("b", "品川", null, 120), spot("z", "蒲田", "大船")).approach!!
        assertEquals(listOf("品川", "大井町", "大森"), map.stations.map { it.name })
        assertEquals(listOf(0f to 2, 1.5f to 0), map.trains.map { it.position to it.delay })
        assertNull("位置が分からないとき", sign(all, weekday.atTime(9, 55)).approach)
        // 環状線では、並びの端をまたいで手前の駅を探す。
        val loop = listOf("A", "B", "C", "D", "A").map { StationName(it, it) }
        assertEquals(listOf("C", "D"), StationTables(loop[0], TrainLine.KEIHIN_TOHOKU, loop, down, up, emptyList()).before(down, 2).map { it.name })
        assertEquals(listOf("C", "B"), StationTables(loop[0], TrainLine.KEIHIN_TOHOKU, loop, down, up, emptyList()).before(up, 2).map { it.name })
    }

    /** 大森海岸では、時刻表は普通だけでも、位置のデータには快特や特急も入っている。 */
    @Test
    fun aTrainThatDoesNotStopIsMarked() {
        val types = mapOf("l" to "普通", "x" to "快特", "e" to "特急")
        val all = tables(table("Weekday", train("10:00", "a"))).copy(types = types)
        fun skips(tables: StationTables, type: String?, id: String = "z") = sign(tables, weekday.atTime(9, 55), spot(id, "大井町", null).copy(type = type)).approach!!.trains.single().skips
        assertEquals("快特", skips(all, "x"))
        assertNull("止まる種別", skips(all, "l"))
        assertNull("種別が分からない", skips(all, null))
        assertNull("知らない種別", skips(all, "other"))
        assertNull("時刻表に同じ列車がある", skips(all, "x", "a"))
        val some = all.copy(tables = listOf(table("Weekday", train("10:00", "a"), train("10:05", "b").copy(type = "快特"))))
        assertNull("止まる快特もある駅", skips(some, "x"))
        assertNull("種別のない時刻表では分からない", skips(all.copy(tables = listOf(table("Weekday", train("10:00", "a").copy(type = "")))), "x"))
        val chuo = all.copy(line = TrainLine("odpt.Railway:JR-East.ChuoRapid", "中央線快速", "JR-East"))
        assertNull("中央線の特急は、止まる駅でも時刻表に入っていない", skips(chuo, "e"))
    }

    /** 2027年1月2日の朝に、山手線と大江戸線の本物の位置で見つけた読み違い。 */
    @Test
    fun aTrainThatGoesRoundIsNotShownTwice() {
        val loop = listOf("A", "B", "C", "D", "E", "F", "A").map { StationName(it, it) }
        val rows = table("Weekday", train("9:00", "a"), train("10:00", "a"), train("10:10", "b"), train("11:00", "a"))
        val all = StationTables(loop[2], TrainLine.KEIHIN_TOHOKU, loop, down, up, listOf(rows))
        val next = sign(all, weekday.atTime(9, 58), spot("a", "A", "B"))
        assertEquals("前の周の時刻は出さない", listOf("10:00", "10:10", "11:00"), next.rows.map { it.time })
        assertEquals("位置は、いちばん近い1本だけに付く", listOf(true, false, false), next.rows.map { it.spot != null })
        assertEquals("通り過ぎて、次の周に向かっている", listOf("10:10", "11:00"), sign(all, weekday.atTime(10, 4), spot("a", "D", "E")).rows.map { it.time })
    }

    @Test
    fun aStationPassedTwiceIsNotMistaken() {
        // 都庁前のように、回ったあとでもう一度通り、その先へ抜ける。
        val six = listOf("T", "A", "B", "S", "T", "N", "H").map { StationName(it, it) }
        val all = StationTables(six[3], TrainLine.KEIHIN_TOHOKU, six, down, up, listOf(table("Weekday", train("10:00", "a"), train("10:10", "b"))))
        val at = weekday.atTime(10, 5)
        fun left(from: String, to: String?) = sign(all, at, spot("a", from, to)).rows.map { it.time }
        assertEquals("もう通り過ぎて、その先へ向かっている", listOf("10:10"), left("T", "N"))
        assertEquals("どちらの通過か分からない", listOf("10:10"), left("T", null))
        assertEquals("遅れて、まだ手前にいる", listOf("10:00", "10:10"), left("T", "A"))
        assertEquals("図にも描かない", 0, sign(all, at, spot("a", "T", "N")).approach!!.trains.size)
    }

    // ---------------- 届いたデータを読む ----------------

    private val omori = StationPick.OMORI
    private fun station(id: String) = "odpt.Station:JR-East.KeihinTohokuNegishi.$id"

    /** 種類ごとに決まった返事をする。一覧は、聞かれた名前のものだけを返す。 */
    private fun serve(replies: Map<String, String>) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val kind = request.url.pathSegments.last()
                val asked = request.url.queryParameter("owl:sameAs")?.split(',')
                if (kind == "odpt:Station" && asked != null) {
                    if (asked.size > 10) return MockResponse(code = 400, body = "too many OR condition")
                    return MockResponse(body = asked.filter { "Unknown" !in it }.joinToString(",", "[", "]") { """{"owl:sameAs":"$it","dc:title":"${it.substringAfterLast('.')}駅","odpt:stationCode":"JK01"}""" })
                }
                return replies[kind]?.let { MockResponse(body = it) } ?: MockResponse(code = 404)
            }
        }
    }

    private val odpt by lazy { OdptStations(Http()) { server.url("/api/v4/").toString() } }

    private val railway = """[{"owl:sameAs":"${omori.line.id}","odpt:lineCode":"JK","odpt:color":"#00A7E3","odpt:ascendingRailDirection":"$down","odpt:descendingRailDirection":"$up",
        "odpt:stationOrder":[{"odpt:index":2,"odpt:station":"${station("Omori")}","odpt:stationTitle":{"ja":"大森"}},{"odpt:index":1,"odpt:station":"${station("Oimachi")}","odpt:stationTitle":{"ja":"大井町","en":"Oimachi"}}]}]"""

    /** 普通しか止まらない駅から、両隣へたどる。 */
    @Test
    fun theNearestStationsWithFasterTrainsAreFound() = runTest {
        val line = TrainLine("odpt.Railway:Keikyu.Main", "京急本線", "Keikyu")
        fun id(name: String) = "odpt.Station:Keikyu.Main.$name"
        val order = listOf("A", "B", "C", "D", "E", "F").map { StationName(id(it), it) }
        fun row(type: String) = """{"odpt:departureTime":"10:00","odpt:trainType":"$type"}"""
        fun board(name: String, vararg types: String) = """{"odpt:station":"${id(name)}","odpt:stationTimetableObject":[${types.joinToString(",", transform = ::row)}]}"""
        serve(mapOf("odpt:StationTimetable" to "[${board("A", "l", "e")},${board("B", "l", "e", "x", "l")},${board("D", "l")},${board("E", *Array(20) { "l" }, "x")},${board("F", "l", "c", "e")}]"))
        val here = StationTables(order[2], line, order, down, up, listOf(table("Weekday", train("10:00", "a"))), mapOf("l" to "普通", "e" to "特急", "x" to "快特", "c" to "通勤特急"))
        assertTrue(here.localOnly)
        val near = odpt.near(StationPick(id("C"), "C", line), here, "t")
        assertEquals("並び順。1本しか止まらない駅は飛ばす", listOf("B", "C", "F"), near.map { it.pick.name })
        assertEquals(listOf(listOf("快特", "特急"), emptyList(), listOf("特急", "通勤特急")), near.map { it.types })
        serve(mapOf("odpt:StationTimetable" to "[${board("B", "l")}]"))
        assertTrue("普通しかない路線では、切り替え先がない", odpt.near(StationPick(id("C"), "C", line), here, "t").isEmpty())
        assertFalse(here.copy(tables = listOf(table("Weekday", train("10:00", "a").copy(type = "")))).localOnly)
    }

    @Test
    fun theTimetableIsRead() = runTest {
        val ends = (1..12).map { station("End$it") } + station("UnknownPlace")
        val rows = ends.mapIndexed { i, e -> """{"odpt:departureTime":"10:${10 + i}","odpt:destinationStation":["$e"],"odpt:trainType":"odpt.TrainType:JR-East.Local","odpt:train":"t$i"}""" } +
            """{"odpt:departureTime":"00:31","odpt:destinationStation":["${ends[0]}"],"odpt:trainType":"odpt.TrainType:JR-East.Local","odpt:isLast":true}""" +
            """{"odpt:arrivalTime":"00:40"}"""
        serve(
            mapOf(
                "odpt:Railway" to railway, "odpt:TrainType" to """[{"owl:sameAs":"odpt.TrainType:JR-East.Local","dc:title":"普通"}]""",
                "odpt:StationTimetable" to """[{"dc:date":"2026-07-17T11:00:00+09:00","odpt:railDirection":"$down","odpt:calendar":"odpt.Calendar:Weekday","odpt:stationTimetableObject":[${rows.joinToString(",")}]}]""",
            ),
        )
        val tables = odpt.tables(omori, " key ")
        assertEquals(listOf("大井町", "大森"), tables.order.map { it.name })
        assertEquals("JK", tables.line.code)
        val day = tables.tables.single()
        assertEquals("Weekday", day.calendar)
        assertEquals("終点に着くだけの列車は数えない", 14, day.departures.size)
        assertEquals("普通", day.departures.first().type)
        assertEquals("10件ずつに分けて聞いた名前", "End12駅", day.departures[11].to.single().name)
        assertEquals("名前の分からない駅は、データの英字のまま", "Unknown Place", day.departures[12].to.single().name)
        assertEquals(24 * 60 + 31, day.departures.last().minute)
        assertNull("番線のデータはない", day.departures.first().platform)
        assertEquals("key", server.takeRequest().url.queryParameter("acl:consumerKey"))
    }

    @Test
    fun theTrainsAreRead() = runTest {
        serve(mapOf("odpt:Train" to """[{"owl:sameAs":"t1","dc:date":"2027-01-05T10:00:00+09:00","dct:valid":"2027-01-05T10:05:00+09:00","odpt:railDirection":"$down","odpt:fromStation":"${station("Oimachi")}","odpt:toStation":null,"odpt:delay":120,"odpt:carComposition":10}]"""))
        val train = odpt.spots(omori.line, "k").single()
        assertEquals(120, train.delaySeconds)
        assertEquals(10, train.cars)
        assertNull(train.to)
    }

    @Test(expected = SourceException::class)
    fun aStationWithoutATimetableIsAnError() = runTest {
        serve(mapOf("odpt:Railway" to railway))
        odpt.tables(omori, "k")
    }

    private val yurakucho = TrainLine("odpt.Railway:TokyoMetro.Yurakucho", "有楽町線", "TokyoMetro")

    /** 有楽町線の、自社の終点、東武と西武への乗り入れ、控えにない駅。 */
    private fun through() = listOf("TokyoMetro.Yurakucho.ShinKiba", "Tobu.Tojo.Kawagoeshi", "Seibu.Ikebukuro.Hanno", "Tobu.Tojo.Unknown").map { "odpt.Station:$it" }.let { ends ->
        serve(
            mapOf(
                "odpt:StationTimetable" to ends.mapIndexed { i, e -> """{"odpt:departureTime":"10:1$i","odpt:destinationStation":["$e"]}""" }
                    .joinToString(",", """[{"odpt:railDirection":"$down","odpt:calendar":"odpt.Calendar:Weekday","odpt:stationTimetableObject":[""", "]}]"),
            ),
        )
    }

    @Test
    fun throughTrainsHaveTheNumberOfTheirLastStation() = runTest {
        through()
        val pick = StationPick("odpt.Station:TokyoMetro.Yurakucho.Ichigaya", "市ケ谷", yurakucho)
        val to = odpt.tables(pick, "metro").tables.single().departures.map { it.to.single() }
        assertEquals(listOf("JK01", "TJ22", "SI26", ""), to.map { it.code })
        assertEquals("川越市", to[1].name)
        assertEquals("行き先の会社の札で出す", "Tobu", to[1].line.operator)
        assertEquals("odpt.Railway:Tobu.Tojo", to[1].line.id)
        // トークンを入れていない窓口には、聞きに行かない。
        val asked = (1..server.requestCount).map { server.takeRequest().url }
        assertTrue(asked.none { "Tobu" in it.queryParameter("owl:sameAs").orEmpty() })
    }

    @Test
    fun theOtherDeskIsAskedWithItsOwnToken() = runTest {
        through()
        val pick = StationPick("odpt.Station:TokyoMetro.Yurakucho.Ichigaya", "市ケ谷", yurakucho)
        val to = odpt.tables(pick, "metro") { "private" }.tables.single().departures.map { it.to.single() }
        assertEquals("届いた名前を、控えより先に使う", "Kawagoeshi駅", to[1].name)
        val asked = (1..server.requestCount).map { server.takeRequest().url }.filter { it.queryParameter("owl:sameAs") != null && it.pathSegments.last() == "odpt:Station" }
        assertEquals(mapOf("private" to true, "metro" to false), asked.associate { it.queryParameter("acl:consumerKey") to ("Tobu" in it.queryParameter("owl:sameAs")!!) })
    }

    @Test
    fun farStationsAreFoundByTheirOwnLine() {
        fun of(id: String) = FarStations.of("odpt.Station:$id")?.let { it.name to it.code }
        assertEquals("日吉" to "TY13", of("Tokyu.Toyoko.Hiyoshi"))
        assertEquals("日吉" to "MG13", of("Tokyu.Meguro.Hiyoshi"))
        assertEquals("路線の書き方が違っても見つける", "我孫子" to "JL30", of("JR-East.Joban.Abiko"))
        assertEquals("番号のない駅", "川越" to "", of("JR-East.SaikyoKawagoe.Kawagoe"))
        assertNull(of("Nowhere.Line.Station"))
    }

    // ---------------- 設定 ----------------

    @Test
    fun omoriIsTheDefault() {
        assertEquals("大森", StationOptions.station(emptyMap()).name)
        assertEquals("読めない設定", "大森", StationOptions.station(mapOf(StationOptions.STATION to "{")).name)
        val other = StationPick("x", "蒲田", omori.line)
        assertEquals(other, StationOptions.station(mapOf(StationOptions.STATION to StationOptions.write(other))))
        val board = Board("nature", listOf(Scene("day", "日中", 360, listOf(Screen("a", listOf(Item("i", "station", 0, 0, 6, 3)))))))
        assertEquals(listOf(omori), LumaConfig(board = board).stations)
    }
}
