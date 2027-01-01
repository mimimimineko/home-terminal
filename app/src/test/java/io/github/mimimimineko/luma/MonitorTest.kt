package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.GrafanaSource
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.MonitorState
import io.github.mimimimineko.luma.data.Poller
import io.github.mimimimineko.luma.data.SourceException
import io.github.mimimimineko.luma.data.SourceStatus
import io.github.mimimimineko.luma.data.ZabbixSource
import io.github.mimimimineko.luma.data.failed
import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.formatValue
import io.github.mimimimineko.luma.ui.item.monitorWords
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class MonitorTest {
    private val server = MockWebServer()
    private val now: Instant = Instant.parse("2026-12-26T05:32:00Z")

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun reply(body: String, code: Int = 200) = server.enqueue(MockResponse(code = code, body = body))
    private fun sentBody() = server.takeRequest().body!!.utf8()

    private suspend fun failure(block: suspend () -> Unit): String {
        try {
            block()
        } catch (e: SourceException) {
            return e.message!!
        }
        fail("失敗するはずだった")
        error("")
    }

    @Test
    fun grafanaAlertsAreRead() = runTest {
        reply(
            """[{"labels":{"alertname":"DiskFull","severity":"critical","instance":"nas"},"annotations":{"summary":"NASの空きが少ない"},
            "startsAt":"2026-12-26T14:20:00.000+09:00","fingerprint":"f1","status":{"state":"active","silencedBy":[]}},
            {"labels":{"alertname":"CpuHigh"},"annotations":{},"startsAt":"2026-12-26T05:00:00Z","fingerprint":"f2","status":{"state":"active"}},
            {"labels":{"alertname":"Muted"},"annotations":{},"startsAt":"2026-12-26T05:00:00Z","fingerprint":"f3","status":{"state":"suppressed"}}]""",
        )
        reply("""{"status":"success","data":{"groups":[{"name":"g","rules":[{},{}]},{"name":"h","rules":[{}]}]}}""")
        val status = GrafanaSource(Http(), server.url("/grafana/").toString(), "secret").status()

        assertEquals(listOf("NASの空きが少ない", "CpuHigh"), status.alerts.map { it.title })
        assertEquals(listOf(Severity.CRITICAL, Severity.WARNING), status.alerts.map { it.severity })
        assertEquals(Instant.parse("2026-12-26T05:20:00Z"), status.alerts[0].since)
        assertEquals("nas", status.alerts[0].detail)
        assertEquals(3, status.watched)
        val request = server.takeRequest()
        assertEquals("サブパスに置いた Grafana でも届く", "/grafana/api/alertmanager/grafana/api/v2/alerts", request.url.encodedPath)
        assertEquals("Bearer secret", request.headers["Authorization"])
    }

    @Test
    fun grafanaKeepsAlertsWhenRuleCountIsForbidden() = runTest {
        reply("[]")
        reply("", 403)
        assertEquals(SourceStatus(emptyList(), null), GrafanaSource(Http(), server.url("/").toString(), "t").status())
    }

    @Test
    fun grafanaSeriesIsRead() = runTest {
        reply(
            """{"results":{"A":{"status":200,"frames":[{"schema":{"refId":"A","fields":[{"name":"Time","type":"time"},{"name":"Value","type":"number","labels":{}}]},
            "data":{"values":[[1798263000000,1798263060000,1798263120000],[18.5,null,19]]}}]}}}""",
        )
        val metric = Metric("m", "CPU", Source.GRAFANA, "up", "prom", "%")
        val series = GrafanaSource(Http(), server.url("/").toString(), "t").series(metric, now)
        assertEquals(listOf(18.5, 19.0), series.points.map { it.value })
        val body = sentBody()
        assertTrue(body, "\"uid\":\"prom\"" in body && "\"expr\":\"up\"" in body)
    }

    @Test
    fun zabbixUsesHeaderFrom64AndReadsProblems() = runTest {
        reply("""{"jsonrpc":"2.0","result":"7.4.2","id":1}""")
        reply("""{"jsonrpc":"2.0","result":[{"triggerid":"10","description":"NASが応答しません","priority":"5","lastchange":"1798263000","hosts":[{"hostid":"1","name":"nas"}]}],"id":1}""")
        reply("""{"jsonrpc":"2.0","result":"24","id":1}""")
        val status = ZabbixSource(Http(), server.url("/zabbix").toString(), "secret").status()

        assertEquals("NASが応答しません", status.alerts.single().title)
        assertEquals("nas", status.alerts.single().detail)
        assertEquals(Severity.CRITICAL, status.alerts.single().severity)
        assertEquals(24, status.watched)
        val version = server.takeRequest()
        assertEquals("/zabbix/api_jsonrpc.php", version.url.encodedPath)
        assertNull("版の確認には認証を付けない決まり", version.headers["Authorization"])
        val triggers = server.takeRequest()
        assertEquals("Bearer secret", triggers.headers["Authorization"])
        assertFalse("\"auth\"" in triggers.body!!.utf8())
    }

    @Test
    fun olderZabbixGetsTokenInBody() = runTest {
        reply("""{"jsonrpc":"2.0","result":"6.0.30","id":1}""")
        reply("""{"jsonrpc":"2.0","result":[],"id":1}""")
        reply("""{"jsonrpc":"2.0","result":"5","id":1}""")
        ZabbixSource(Http(), server.url("/").toString(), "secret").status()
        server.takeRequest()
        val request = server.takeRequest()
        assertNull(request.headers["Authorization"])
        assertTrue("\"auth\":\"secret\"" in request.body!!.utf8())
    }

    @Test
    fun zabbixHistoryIsInTimeOrder() = runTest {
        reply("""{"jsonrpc":"2.0","result":"7.0.0","id":1}""")
        reply("""{"jsonrpc":"2.0","result":[{"itemid":"42","value_type":"3","units":"B"}],"id":1}""")
        reply("""{"jsonrpc":"2.0","result":[{"itemid":"42","clock":"200","value":"2","ns":"0"},{"itemid":"42","clock":"100","value":"1","ns":"0"}],"id":1}""")
        val series = ZabbixSource(Http(), server.url("/").toString(), "t").series(Metric("m", "x", Source.ZABBIX, "42"), now)
        assertEquals(listOf(1.0, 2.0), series.points.map { it.value })
        assertEquals("単位を入れていなければ Zabbix のものを使う", "B", series.unit)
        repeat(2) { server.takeRequest() }
        assertTrue("\"history\":3" in sentBody())
    }

    @Test
    fun failuresExplainThemselves() = runTest {
        val grafana = GrafanaSource(Http(), server.url("/").toString(), "bad")
        reply("", 401)
        assertTrue("トークン" in failure { grafana.status() })
        reply("<html>login</html>")
        assertTrue("URL" in failure { grafana.status() })
        assertTrue("URL" in failure { GrafanaSource(Http(), "http://", "t").status() })

        reply("""{"jsonrpc":"2.0","result":"7.4.0","id":1}""")
        reply("""{"jsonrpc":"2.0","error":{"code":-32602,"message":"Invalid params.","data":"Not authorized."},"id":1}""")
        assertTrue("トークン" in failure { ZabbixSource(Http(), server.url("/").toString(), "bad").status() })
    }

    // ---- 画面に出すことば ----

    private val alert = Alert("a", "NASの空きが少ない", "nas", Severity.CRITICAL, now, Source.GRAFANA)

    private fun words(vararg feeds: Pair<Source, Feed<SourceStatus>>) =
        BoardData(now.atZone(ZoneId.of("Asia/Tokyo")), Settings(), monitor = MonitorState(feeds.toMap())).monitorWords()

    private fun fresh(vararg alerts: Alert) = Feed(SourceStatus(alerts.toList(), 12), now.minusSeconds(60))

    @Test
    fun healthyIsClaimedOnlyWhenConfirmedRecently() {
        assertEquals("正常" to "12項目、14:31更新", words(Source.GRAFANA to fresh()))
        assertEquals("1件の異常", words(Source.GRAFANA to fresh(alert)).first)
        assertEquals("未設定", words().first)
        assertEquals("確認中", words(Source.GRAFANA to Feed()).first)
        val old = Feed(SourceStatus(emptyList(), 12), now.minusSeconds(3600)).failed("サーバーにつながりません")
        assertEquals("不明" to "Grafana: サーバーにつながりません", words(Source.GRAFANA to old))
        assertEquals("片方でも古ければ正常と言わない", "不明", words(Source.GRAFANA to fresh(), Source.ZABBIX to old).first)
        assertEquals("不明", words(Source.GRAFANA to fresh(), Source.ZABBIX to Feed<SourceStatus>().failed("x")).first)
    }

    @Test
    fun retriesStartShortAndNeverExceedTheInterval() {
        val interval = Duration.ofSeconds(60)
        assertEquals(listOf(60_000L, 5_000L, 10_000L, 20_000L, 40_000L, 60_000L, 60_000L), (0..6).map { Poller.waitMillis(interval, it) })
        assertEquals(60_000L, Poller.waitMillis(interval, 1000))
    }

    @Test
    fun valuesAreShort() {
        assertEquals(listOf("18", "18.5", "148", "12k", "2.5M", "1.2G", "-3.2"), listOf(18.0, 18.54, 148.4, 12_345.0, 2.5e6, 1.2e9, -3.2).map(::formatValue))
    }

    @Test
    fun thePreferredMonitorLeads() {
        fun alert(id: String, from: Source, severity: Severity, minutes: Long) = Alert(id, id, "", severity, now.minusSeconds(minutes * 60), from)
        val both = mapOf(
            Source.GRAFANA to Feed(SourceStatus(listOf(alert("g", Source.GRAFANA, Severity.WARNING, 1), alert("G!", Source.GRAFANA, Severity.CRITICAL, 9)), 3), now),
            Source.ZABBIX to Feed(SourceStatus(listOf(alert("z", Source.ZABBIX, Severity.WARNING, 60)), 3), now),
        )
        assertEquals(listOf("G!", "g", "z"), MonitorState(both).alerts.map { it.id })
        assertEquals("重いものは、優先しないほうでも先に出す", listOf("G!", "z", "g"), MonitorState(both, first = Source.ZABBIX).alerts.map { it.id })
    }

    @Test
    fun aBrokenSecondMonitorDoesNotHideThePreferredOne() {
        val monitor = MonitorState(
            mapOf(Source.GRAFANA to Feed<SourceStatus>().failed("届かない"), Source.ZABBIX to Feed(SourceStatus(emptyList(), 3), now)),
        )
        fun words(first: Source?) = BoardData(now.atZone(ZoneId.of("Asia/Tokyo")), Settings(monitorFirst = first), monitor = monitor.copy(first = first)).monitorWords()
        assertTrue("不明" in words(null).toString())
        val preferred = words(Source.ZABBIX).toString()
        assertTrue(preferred, "正常" in preferred && "Grafana" in preferred)
    }
}
