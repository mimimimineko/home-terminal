package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.data.TrainState
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.trainWords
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

    @Test
    fun aMissingOrExpiredLineIsNotCalledNormal() = runTest {
        reply("""[{"odpt:railway":"${keihin.id}","dct:valid":"2027-01-05T06:00:00+09:00","odpt:trainInformationText":{"ja":"平常運転"}}]""")
        val status = odpt.status(TrainOperator.JR_EAST, listOf(keihin), "k", now)
        assertEquals(OdptTrains.UNKNOWN, status[keihin.id])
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
}
