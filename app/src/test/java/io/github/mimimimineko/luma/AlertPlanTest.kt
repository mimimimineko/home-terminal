package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.TrainLevel
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainState
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.stillAcknowledged
import io.github.mimimimineko.luma.data.stillClosed
import io.github.mimimimineko.luma.data.trainAlert
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.AlertSign
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.TrainAlerts
import io.github.mimimimineko.luma.ui.item.trainAlerts
import io.github.mimimimineko.luma.ui.AlertPlan
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPlanTest {
    private val alerts = Samples.alerts(Instant.EPOCH)
    private val critical = alerts[0]
    private val warning = alerts[1]

    @Test
    fun olderSettingsKeepTheirMeaning() {
        val onlyCritical = LumaJson.decodeFromString<Settings>("""{"takeoverFrom":"CRITICAL"}""")
        assertEquals(listOf(critical), AlertPlan.of(alerts, onlyCritical).full)
        val both = LumaJson.decodeFromString<Settings>("""{"takeoverFrom":"WARNING"}""")
        assertEquals(alerts, AlertPlan.of(alerts, both).full)
        assertEquals(AlertShape.NONE, both.withSign(Severity.WARNING, AlertSign()).signOf(Severity.WARNING).shape)
    }

    @Test
    fun theRestFollowsOnceTheFullScreenIsAcknowledged() {
        val settings = Settings(warningSign = AlertSign(AlertShape.TICKER, blink = true))
        val first = AlertPlan.of(alerts, settings)
        assertEquals(listOf(critical), first.shown)
        assertTrue(first.band.isEmpty())
        assertNull(first.blink)
        val second = AlertPlan.of(alerts, settings, first.shown.map { it.mark }.toSet())
        assertEquals(listOf(warning), second.band)
        assertEquals(AlertShape.TICKER, second.shape)
        assertEquals(Severity.WARNING, second.blink)
        assertTrue(AlertPlan.of(alerts, settings, alerts.map { it.mark }.toSet()).shown.isEmpty())
    }

    @Test
    fun theHeaviestDecidesTheShapeAndBlinkCanStandAlone() {
        val plan = AlertPlan.of(alerts, Settings(criticalSign = AlertSign(AlertShape.BANNER), warningSign = AlertSign(AlertShape.TICKER)))
        assertEquals(AlertShape.BANNER, plan.shape)
        assertEquals(alerts, plan.band)
        val blink = AlertPlan.of(alerts, Settings(criticalSign = AlertSign(blink = true)))
        assertTrue(blink.blinkOnly)
        assertEquals(listOf(critical), blink.shown)
    }

    @Test
    fun anAcknowledgedAlertComesBackWhenItGetsWorse() {
        val settings = Settings(warningSign = AlertSign(AlertShape.BANNER))
        val known = setOf(warning.mark)
        assertTrue(AlertPlan.of(listOf(warning), settings, known).shown.isEmpty())
        assertEquals(1, AlertPlan.of(listOf(warning.copy(severity = Severity.CRITICAL)), settings, known).full.size)
    }

    // ---------------- 電車の遅れと運休 ----------------

    private val line = TrainLine("odpt.Railway:Toei.Oedo", "大江戸線", "Toei")
    private fun status(headline: String, detail: String = "", normal: Boolean = false) = TrainStatus(normal, headline, detail, Instant.EPOCH)
    private fun alert(headline: String, detail: String = "") = trainAlert(line, status(headline, detail))!!

    @Test
    fun theWeightIsReadFromTheOperatorsWords() {
        fun level(headline: String, detail: String = "") = TrainLevel.of(status(headline, detail))
        assertNull(TrainLevel.of(status("平常運転", normal = true)))
        assertNull("情報が古くて不明なときは、乱れとして扱わない", TrainLevel.of(OdptTrains.UNKNOWN))
        assertEquals(TrainLevel.DELAY, level("遅延"))
        assertEquals(TrainLevel.STOP, level("運転見合わせ"))
        assertEquals(TrainLevel.STOP, level("運行情報あり", "強風の影響で、一部の列車が運休となっています。"))
        assertEquals(TrainLevel.DELAY, level("運行情報あり", "人身事故の影響で運転を見合わせていましたが、運転を再開し、遅れが出ています。"))
        assertEquals(TrainLevel.DELAY, level("遅延", "直通運転を中止し、遅れが出ています。"))
        assertEquals(TrainLevel.NOTICE, level("お知らせ", "直通運転を中止しています。"))
        // ここからは、2027年1月2日にJR東日本から届いた書き方。
        assertEquals("まだ起きていない", TrainLevel.NOTICE, level("お知らせ", "強風が見込まれるため、終日、遅れや運休が発生する場合があります。代行輸送は行いません。"))
        assertEquals(TrainLevel.STOP, level("お知らせ", "終日、遅れや運休が発生する場合があります。大雪が見込まれるため、村山〜新庄駅間の上下線で終日運転を見合わせます。"))
        assertEquals(TrainLevel.STOP, level("運転再開見込", "架線に支障物の影響で、上下線で運転を見合わせています。運転再開は０時３０分頃を見込んでいます。"))
    }

    @Test
    fun trainsAreToldInTheirOwnShapeWithTheTimeOfTheNews() {
        val s = Settings()
        assertEquals("初めの設定では、運休はバナー", AlertShape.BANNER, AlertPlan.of(emptyList(), listOf(alert("運転見合わせ")), s, emptySet()).shape)
        assertEquals("遅延はテロップ", AlertShape.TICKER, AlertPlan.of(emptyList(), listOf(alert("遅延")), s, emptySet()).shape)
        assertTrue("お知らせは出さない", AlertPlan.of(emptyList(), listOf(alert("お知らせ")), s, emptySet()).shown.isEmpty())
        val both = AlertPlan.of(listOf(critical), listOf(alert("運転見合わせ")), s, emptySet())
        assertEquals("監視の重大は全画面で、先に出る", listOf(critical), both.full)
        assertEquals("確認したら電車が残る", "大江戸線", AlertPlan.of(listOf(critical), listOf(alert("運転見合わせ")), s, setOf(critical.mark)).band.single().title.take(4))
    }

    @Test
    fun acknowledgedTrainsComeBackOnlyWhenWorseOrAfterRecovering() {
        val late = alert("遅延")
        val known = late.marks.toSet()
        fun shown(a: io.github.mimimimineko.luma.data.Alert) = AlertPlan.of(emptyList(), listOf(a), Settings(), known).shown.isNotEmpty()
        assertTrue("同じ遅れは、本文が変わっても出し直さない", !shown(alert("遅延", "20分の遅れ")))
        assertTrue("止まったら出し直す", shown(alert("運転見合わせ")))
        fun state(s: TrainStatus?) = TrainState(mapOf(line.id to Feed(s, Instant.EPOCH)))
        assertEquals("遅れているあいだは覚えている", known, stillAcknowledged(known, emptyList(), listOf(line), state(status("遅延"))))
        assertEquals("情報が届かないあいだも覚えている", known, stillAcknowledged(known, emptyList(), listOf(line), state(null)))
        assertTrue("乱れたときだけ情報を出す路線では、情報がなくなったら忘れる", stillAcknowledged(known, emptyList(), listOf(line), state(OdptTrains.UNKNOWN)).isEmpty())
        assertEquals("期限が切れただけなら覚えている", known, stillAcknowledged(known, emptyList(), listOf(line), state(OdptTrains.UNKNOWN.copy(until = Instant.EPOCH))))
        assertTrue("もどったら忘れる", stillAcknowledged(known, emptyList(), listOf(line), state(status("平常運転", normal = true))).isEmpty())
    }

    @Test
    fun trainsAreToldOnlyAtTheChosenTimes() {
        fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0)
        assertTrue(TrainAlerts().active(at(26, 3)))
        val commute = TrainAlerts(timed = true, workdaysOnly = true)
        assertTrue(commute.active(at(25, 7)))
        assertTrue("時間の外", !commute.active(at(25, 12)))
        assertTrue("土曜", !commute.active(at(26, 7)))
        assertTrue("日をまたぐ時間", TrainAlerts(timed = true, fromMinute = 22 * 60, untilMinute = 2 * 60).active(at(25, 1)))
        val data = Samples.data().let { it.copy(settings = it.settings.copy(trainAlerts = TrainAlerts(muted = setOf(line.id))), trains = TrainState(mapOf(line.id to Feed(status("遅延").copy(at = it.now.toInstant()), it.now.toInstant())))) }
        assertTrue("知らせないことにした路線", data.trainAlerts(listOf(line)).isEmpty())
        assertEquals(1, data.copy(settings = Settings()).trainAlerts(listOf(line)).size)
    }

    @Test
    fun closedTrainsComeBackWhileTheTroubleGoesOn() {
        val at = Instant.parse("2027-01-04T00:00:00Z")
        val train = "DELAY train a"
        val closed = mapOf(train to at, "WARNING 2" to at)
        assertEquals("すぐには出し直さない", closed.keys, stillClosed(closed, at.plusSeconds(29 * 60), 30))
        assertEquals("電車だけを出し直す", setOf("WARNING 2"), stillClosed(closed, at.plusSeconds(30 * 60), 30))
        assertEquals("出し直さない設定", closed.keys, stillClosed(closed, at.plusSeconds(86_400), 0))
    }

    @Test
    fun whatWasClosedCanBeCalledBack() {
        val settings = Settings(warningSign = AlertSign(AlertShape.TICKER))
        val plan = AlertPlan.of(alerts, settings, setOf(critical.mark))
        assertEquals(listOf(critical), plan.closed)
        assertEquals(listOf(warning), plan.shown)
        assertTrue("出さない設定のものは、呼び戻す対象にしない", AlertPlan.of(alerts, settings.copy(warningSign = AlertSign()), setOf(warning.mark)).closed.isEmpty())
    }
}
