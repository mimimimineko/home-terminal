package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.LineShape
import io.github.mimimimineko.luma.data.SignLook
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.SourceException
import io.github.mimimimineko.luma.data.TrainDesk
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.data.TrainOptions
import io.github.mimimimineko.luma.data.TrainState
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.argb
import io.github.mimimimineko.luma.data.parseColor
import io.github.mimimimineko.luma.data.sign
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.contrast
import io.github.mimimimineko.luma.ui.item.linesFor
import io.github.mimimimineko.luma.ui.item.readable
import io.github.mimimimineko.luma.ui.item.trainWords
import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TrainsTest {
    private val server = MockWebServer()
    private val now: Instant = Instant.parse("2027-01-04T22:00:00Z")
    private val keihin = TrainLine.KEIHIN_TOHOKU
    private val yamanote = TrainLine("odpt.Railway:JR-East.Yamanote", "山手線", "JR-East")

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private val odpt by lazy { OdptTrains(Http()) { server.url("/api/v4/").toString() } }
    private fun reply(body: String) = server.enqueue(MockResponse(code = 200, body = body))

    @Test
    fun readsTheStatusOfEachLine() = runTest {
        reply(
            """[{"@type":"odpt:TrainInformation","dc:date":"2027-01-05T06:55:00+09:00","odpt:operator":"odpt.Operator:jre-is","odpt:railway":"${keihin.id}",
            "odpt:trainInformationStatus":{"ja":"遅延"},"odpt:trainInformationText":{"ja":"大井町駅での人身事故の影響で、遅れがでています。"}},
            {"dc:date":"2027-01-05T06:55:00+09:00","odpt:railway":"${yamanote.id}","odpt:trainInformationText":{"ja":"平常運転"}}]""",
        )
        val status = odpt.status(TrainOperator.JR_EAST, listOf(keihin, yamanote), " key ", now)
        assertEquals("遅延", status[keihin.id]!!.headline)
        assertFalse(status[keihin.id]!!.normal)
        assertEquals("平常運転", status[yamanote.id]!!.headline)
        val url = server.takeRequest().url
        assertEquals("/api/v4/odpt:TrainInformation", url.encodedPath)
        assertEquals("odpt.Operator:jre-is", url.queryParameter("odpt:operator"))
        assertEquals("key", url.queryParameter("acl:consumerKey"))
    }

    /** 東京メトロは、終電のあとに知らせが変わる（2027年1月2日に確認）。 */
    @Test
    fun theEndOfTheDayIsNotATrouble() = runTest {
        val ginza = TrainLine("odpt.Railway:TokyoMetro.Ginza", "銀座線", "TokyoMetro")
        reply("""[{"odpt:railway":"${ginza.id}","odpt:trainInformationText":{"ja":"ただいまの時間は運行を終了しております。"}}]""")
        val status = odpt.status(TrainOperator.TOKYO_METRO, listOf(ginza), "k", now)[ginza.id]!!
        assertEquals("運行終了", status.headline)
        assertTrue(status.normal)
    }

    @Test
    fun aMissingOrExpiredLineIsNotCalledNormal() = runTest {
        reply("""[{"odpt:railway":"${keihin.id}","dct:valid":"2027-01-05T06:00:00+09:00","odpt:trainInformationText":{"ja":"平常運転"}}]""")
        val status = odpt.status(TrainOperator.JR_EAST, listOf(keihin, yamanote), "k", now)
        assertEquals("届いた中にない路線", OdptTrains.UNKNOWN, status[yamanote.id])
        val base = Samples.data().let { it.copy(now = now.atZone(Samples.tokyo), settings = it.settings.copy(trains = listOf(keihin)), trains = TrainState(mapOf(keihin.id to Feed(status[keihin.id], now)))) }
        assertEquals("期限が切れたもの", "不明", base.trainWords().single().headline)
    }

    /** API仕様 4.16。平常のときは見出しを省く。方向ごとに分かれることも、乱れたときだけ届くこともある。 */
    @Test
    fun theSpecificationIsFollowed() = runTest {
        val ginza = TrainLine("odpt.Railway:TokyoMetro.Ginza", "銀座線", "TokyoMetro")
        suspend fun ginza() = odpt.status(TrainOperator.TOKYO_METRO, listOf(ginza), "k", now)[ginza.id]!!
        fun info(minute: Int, words: String, direction: String = "", status: String = "") = """{"dc:date":"2027-01-05T06:$minute:00+09:00","owl:sameAs":"odpt.TrainInformation:TokyoMetro.Ginza","dct:valid":"2027-01-05T07:30:00+09:00",
            "odpt:operator":"odpt.Operator:TokyoMetro","odpt:railway":"${ginza.id}"${if (direction.isEmpty()) "" else ",\"odpt:railDirection\":\"odpt.RailDirection:$direction\""}${if (status.isEmpty()) "" else ",\"odpt:trainInformationStatus\":{\"ja\":\"$status\",\"en\":\"x\"}"},
            "odpt:trainInformationText":{"ja":"$words","en":"Running on schedule."}}"""
        reply("[${info(50, "現在、平常どおり運転しています。")}]")
        assertTrue("見出しがなくても平常と分かる", ginza().normal)
        reply("[${info(55, "現在、平常どおり運転しています。", "Inbound")},${info(50, "車両点検の影響で、渋谷方面に遅れが出ています。", "Outbound", "遅延")}]")
        assertEquals("片方だけの遅れも見落とさない", "遅延", ginza().headline)
        reply("[${info(55, "現在、平常どおり運転しています。")},${info(50, "遅れが出ています。", status = "遅延")}]")
        assertTrue("同じものの古いほうは使わない", ginza().normal)
        reply("[]")
        assertEquals(OdptTrains.UNKNOWN, ginza())
        server.enqueue(MockResponse(code = 404))
        assertEquals("当てはまるデータがないときの404は、つながらないのとは違う", OdptTrains.UNKNOWN, ginza())
    }

    @Test
    fun aCompanyWideNoticeCoversItsLines() = runTest {
        reply("""[{"odpt:operator":"odpt.Operator:Keikyu","odpt:trainInformationText":{"ja":"現在、平常通り運転しています。"}}]""")
        val line = TrainLine("odpt.Railway:Keikyu.Main", "京急本線", "Keikyu")
        assertTrue(odpt.status(TrainOperator.KEIKYU, listOf(line), "k", now)[line.id]!!.normal)
    }

    /** 2027年1月1日に、実際の窓口から届いたものの写し。 */
    @Test
    fun toeiWorksWithoutAToken() = runTest {
        reply(
            """[{"@id":"urn:uuid:9979ed3b-e9c7-477b-9b83-9e2fc8f90784","@type":"odpt:TrainInformation","dc:date":"2027-01-01T22:32:00+09:00",
            "@context":"http://vocab.odpt.org/context_odpt_TrainInformation.jsonld","dct:valid":"2027-01-01T22:37:00+09:00",
            "owl:sameAs":"odpt.TrainInformation:Toei.Oedo","odpt:railway":"odpt.Railway:Toei.Oedo","odpt:operator":"odpt.Operator:Toei",
            "odpt:timeOfOrigin":"2026-12-31T09:08:00+09:00","odpt:trainInformationText":{"ja":"現在、１５分以上の遅延はありません。"}}]""",
        )
        val line = TrainLine.OPEN.first()
        val status = odpt.status(TrainOperator.TOEI, listOf(line), null, Instant.parse("2027-01-01T13:33:00Z"))[line.id]!!
        assertTrue(status.normal)
        assertEquals("情報が作られた時刻を出す。遅れが始まった時刻ではない", Instant.parse("2027-01-01T13:32:00Z"), status.at)
        assertEquals(Instant.parse("2027-01-01T13:37:00Z"), status.until)
        assertNull(server.takeRequest().url.queryParameter("acl:consumerKey"))
    }

    @Test
    fun newsIsNotUsedAfterItsLimit() {
        val base = Samples.data(LocalDateTime.of(2027, 1, 5, 7, 0))
        val line = TrainLine.OPEN.first()
        fun until(minutes: Long) = base.copy(
            settings = base.settings.copy(trains = listOf(line)),
            trains = TrainState(mapOf(line.id to Feed(TrainStatus(true, "平常運転", "", null, base.now.plusMinutes(minutes).toInstant()), base.now.toInstant()))),
        ).trainWords().single().headline
        assertEquals("平常運転", until(1))
        assertEquals("不明", until(-1))
    }

    @Test
    fun wordsAreJudgedCarefully() {
        fun judge(text: String, status: String = "") = OdptTrains.judge(status, text, null)
        assertTrue(judge("現在、15分以上の遅延はありません。").normal)
        for (text in listOf("現在、遅延に関する情報はありません。", "現在、遅延・運休の情報はありません。", "15分以上の遅れは出ておりません。", "遅延等は発生していません。")) assertTrue("遅れがないという知らせを、遅れと読まない: $text", judge(text).normal)
        assertFalse("平常と書いてあっても、遅れが残るなら平常ではない", judge("平常運転に戻りましたが、一部列車に遅れが出ています。").normal)
        assertEquals("運転見合わせ", judge("強風の影響で、運転を見合わせています。").headline)
        assertEquals("直通運転中止", judge("東海道線との直通運転を中止しています。").headline)
        assertEquals("運行情報あり", judge("影響で、遅れがでています。", "運行情報あり").headline)
        assertEquals(OdptTrains.UNKNOWN, judge(""))
    }

    @Test
    fun oldNewsIsNotShownAsCurrent() {
        val base = Samples.data(LocalDateTime.of(2027, 1, 5, 7, 0))
        fun at(minutes: Long): BoardData = base.copy(
            settings = base.settings.copy(trains = listOf(keihin)),
            trains = TrainState(mapOf(keihin.id to Feed(TrainStatus(true, "平常運転", "", null), base.now.minusMinutes(minutes).toInstant()))),
        )
        assertEquals("平常運転", at(3).trainWords().single().headline)
        assertEquals("不明", at(30).trainWords().single().headline)
        assertEquals("確認中", base.trainWords().first().headline)
    }

    /** 2027年1月1日の都営の一覧にあった値。荒川線には色がない。 */
    @Test
    fun linesBringTheirSignsAndColors() = runTest {
        reply(
            """[{"owl:sameAs":"odpt.Railway:Toei.Oedo","dc:title":"大江戸線","odpt:lineCode":"E","odpt:color":"#CF3366"},
            {"owl:sameAs":"odpt.Railway:Toei.Arakawa","dc:title":"東京さくらトラム（都電荒川線）","odpt:lineCode":"SA"}]""",
        )
        val (oedo, arakawa) = odpt.lines(TrainOperator.TOEI, null)
        assertEquals("E" to 0xFFCF3366.toInt(), oedo.sign to oedo.argb)
        assertEquals("SA" to null, arakawa.sign to arakawa.argb)
        assertEquals("前の版で選んだ路線にも色が付く", 0xFFCF3366.toInt(), TrainLine.OPEN.first().argb)
        assertEquals("自分で選んだ色が勝つ", 0xFF123456.toInt(), oedo.copy(color = "#123456").argb)
    }

    @Test
    fun aTokenIsCheckedBeforeUse() = runTest {
        reply("""[{"owl:sameAs":"odpt.Railway:JR-East.Yamanote","dc:title":"山手線"}]""")
        reply("""[{"odpt:railway":"${yamanote.id}"}]""")
        assertEquals("JR東日本の路線 1、運行情報 1件", odpt.check(TrainDesk.CHALLENGE, "good"))
        assertEquals("good", server.takeRequest().url.queryParameter("acl:consumerKey"))
        server.enqueue(MockResponse(code = 403))
        val error = try {
            odpt.check(TrainDesk.CHALLENGE, "bad")
        } catch (e: SourceException) {
            e.message!!
        }
        assertTrue(error, "トークンが正しくない" in error)
    }

    /** 枠ごとの路線。リストにない路線も、取りに行く先に入る。 */
    @Test
    fun aFrameHasItsOwnLines() {
        val options = mapOf(TrainOptions.LINES to TrainOptions.write(listOf(keihin, TrainLine.OPEN.first())))
        val base = Samples.data()
        assertEquals("選ばなければリストの全部", TrainLine.OPEN, base.linesFor(emptyMap()))
        val painted = TrainLine.OPEN.first().copy(color = "#000001")
        val data = base.copy(settings = base.settings.copy(trains = listOf(painted)))
        assertEquals("リストで変えた色は枠にも届く", listOf(keihin, painted), data.linesFor(options))
        assertEquals("壊れた値ならリストの全部", listOf(painted), data.linesFor(mapOf(TrainOptions.LINES to "?")))
        val board = Board(scenes = listOf(Scene("day", "昼", 0, listOf(Screen("s", listOf(Item("a", "train", 0, 0, 3, 2, options = options)))))))
        assertEquals(listOf("大江戸線", "新宿線", "京浜東北線"), LumaConfig(board, Settings()).trainLines.map { it.name })
    }

    @Test
    fun lineColorsStayReadableAsText() {
        for (ground in listOf(Color.White, Color.Black, Color(0xFF1A659C), Color(0xFFF6B548))) for (hex in listOf("#FFD700", "#9ACD32", "#0070B9", "#808080", "#CF3366")) {
            assertTrue("$hex", contrast(readable(Color(parseColor(hex)!!), ground), ground) >= 3.2f)
        }
    }

    @Test
    fun badgesFollowTheCompanyUnlessChosen() {
        assertEquals(LineShape.FRAME, SignLook.of("JR-East").shape)
        assertEquals(LineShape.RING, SignLook.of("TokyoMetro").shape)
        assertEquals(LineShape.DOUBLE, SignLook.of("TWR").shape)
        assertEquals(LineShape.TRAIN, SignLook.of("Seibu").shape)
        assertEquals(LineShape.PLATE, SignLook.of("TokyoMetro", LineShape.PLATE).shape)
        assertEquals("知らない会社でも出せる", LineShape.PLATE, SignLook.of("Unknown").shape)
    }
}
