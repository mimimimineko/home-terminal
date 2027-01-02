package io.github.mimimimineko.luma

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.mimimimineko.luma.data.FarStations
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.LineShape
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.StationName
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.StationState
import io.github.mimimimineko.luma.data.TrainLevel
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainState
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.TimeOfDay
import io.github.mimimimineko.luma.device.Battery
import io.github.mimimimineko.luma.device.DeviceState
import io.github.mimimimineko.luma.device.NetworkKind
import io.github.mimimimineko.luma.device.NetworkState
import io.github.mimimimineko.luma.display.Panel
import io.github.mimimimineko.luma.link.Morning
import io.github.mimimimineko.luma.link.NextAlarm
import io.github.mimimimineko.luma.link.PhoneRing
import io.github.mimimimineko.luma.link.PhoneWords
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.AlertSign
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Defaults
import io.github.mimimimineko.luma.model.Face
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.model.TrainAlerts
import io.github.mimimimineko.luma.ui.AlertPlan
import io.github.mimimimineko.luma.ui.Home
import io.github.mimimimineko.luma.ui.ScreenView
import io.github.mimimimineko.luma.ui.edit.EditorScreen
import io.github.mimimimineko.luma.ui.edit.EditorStart
import io.github.mimimimineko.luma.ui.edit.ScreenMini
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.LineBadge
import io.github.mimimimineko.luma.ui.item.LocalClock
import io.github.mimimimineko.luma.ui.item.SampleStations
import io.github.mimimimineko.luma.ui.item.StationMark
import io.github.mimimimineko.luma.ui.item.trainAlerts
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.morning.MorningScreen
import io.github.mimimimineko.luma.ui.morning.Scene
import io.github.mimimimineko.luma.ui.morning.SceneView
import io.github.mimimimineko.luma.ui.motion.MotionHost
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.theme.AppChrome
import io.github.mimimimineko.luma.ui.theme.LumaTheme
import io.github.mimimimineko.luma.ui.theme.Mood
import io.github.mimimimineko.luma.ui.theme.NatureTheme
import io.github.mimimimineko.luma.ui.theme.StandardTheme
import io.github.mimimimineko.luma.ui.theme.Themes
import java.time.Clock
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import io.github.mimimimineko.luma.data.NearStation
import io.github.mimimimineko.luma.data.TrainSpot

/** 主な画面を絵にして build/screens に残す。落ちずに描けることの確認も兼ねる。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, data: BoardData, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalClock provides Clock.fixed(data.now.toInstant(), data.now.zone)) { AppChrome(content) }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun home(name: String, data: BoardData, theme: String = "standard", panel: Panel = Panel.ON, day: String? = null, takeover: Boolean = false) {
        val board = Board(theme).let { b -> if (day == null) b else b.updateScene("day") { s -> s.copy(screens = s.screens.filter { it.id == day }) } }
        shoot(name, data) {
            Home(board, data, panel, if (takeover) AlertPlan.of(data.monitor.alerts, data.settings) else AlertPlan(), data.monitor.alerts, {}, {}, {})
        }
    }

    private fun at(h: Int, m: Int, month: Int = 12, day: Int = 26) = LocalDateTime.of(2026, month, day, h, m)

    @Test fun day() = home("day", Samples.data(), day = "day-2")
    @Test fun daySecond() = home("day-2", Samples.data(alerts = true), day = "day-3")
    @Test fun morning() = home("morning", Samples.data(at(7, 52), Sky.SUNNY))
    @Test fun night() = home("night", Samples.data(at(22, 48), Sky.SUNNY))
    @Test fun stale() = home("stale", Samples.data(staleMinutes = 80), day = "day-2")
    @Test fun white() = home("white", Samples.data(), "white")
    @Test fun black() = home("black", Samples.data(at(14, 32, day = 27)), "black")
    @Test fun natureDay() = home("nature-day", Samples.data(sky = Sky.SUNNY), "nature")
    @Test fun natureMorning() = home("nature-morning", Samples.data(at(6, 40, 4, 11), Sky.SUNNY), "nature")
    @Test fun natureEvening() = home("nature-evening", Samples.data(at(17, 0, 10, 14), Sky.PARTLY), "nature")
    @Test fun natureNight() = home("nature-night", Samples.data(at(22, 48, 7, 7), Sky.SUNNY), "nature")
    @Test fun natureRain() = home("nature-rain", Samples.data(at(13, 0, 6, 15), Sky.RAIN), "nature", day = "day-3")
    @Test fun natureDashboard() = home("nature-dashboard", Samples.data(sky = Sky.SNOW), "nature", day = "day-2")
    @Test fun takeover() = home("takeover", Samples.data(alerts = true), takeover = true)
    @Test fun nightAlert() = home("night-alert", Samples.data(at(2, 14), alerts = true), panel = Panel.NIGHT_ALERT)

    /** いつもの画面に、アラートを添える形。 */
    private fun sign(name: String, shape: AlertShape, blink: Boolean = false, theme: String = "nature") {
        val sign = AlertSign(shape, blink)
        val data = Samples.data(sky = Sky.SUNNY, alerts = true).let { it.copy(settings = it.settings.copy(criticalSign = sign, warningSign = sign)) }
        home(name, data, theme, takeover = true)
        // テロップが流れてくるまで進める。
        repeat(if (shape == AlertShape.TICKER) 160 else 1) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun alertFrame() = sign("alert-frame", AlertShape.FRAME)
    @Test fun alertBanner() = sign("alert-banner", AlertShape.BANNER, theme = "standard")
    @Test fun alertTicker() = sign("alert-ticker", AlertShape.TICKER)
    @Test fun alertFullBlink() = sign("alert-full-blink", AlertShape.FULL, blink = true)
    @Test fun alertBlink() = sign("alert-blink", AlertShape.NONE, blink = true)

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun alertFramePhone() = sign("alert-frame-phone", AlertShape.FRAME)

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun alertBannerPhone() = sign("alert-banner-phone", AlertShape.BANNER)

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun alertTickerPhone() = sign("alert-ticker-phone", AlertShape.TICKER)

    @Test
    fun editor() = Samples.data(sky = Sky.SUNNY).let { shoot("editor", it) { EditorScreen(Board("nature"), it, EditorStart("day", "day-2"), {}, {}) } }

    @Test
    fun editorItem() = Samples.data(sky = Sky.SUNNY).let {
        shoot("editor-item", it) { EditorScreen(Board("nature"), it, EditorStart("day", "day-2"), {}, {}) }
        compose.onNodeWithContentDescription("雨の予報").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("build/screens/editor-item.png")
    }

    /** すべての項目を透明にして、景色のいろいろな場所に置く。 */
    private fun clear(name: String, at: LocalDateTime, sky: Sky, kinds: List<String>) {
        val items = kinds.mapIndexed { i, kind -> Item("$i", kind, i % 3 * 4, i / 3 * 2, 4, 2, tone = Item.TONE_CLEAR) }
        val data = Samples.data(at, sky, alerts = true)
        val screen = Screen("clear", items)
        for (item in items) for (theme in Themes.all) {
            val mood = moodOf(screen, 0, data)
            val area = Rect(item.x / 12f, item.y / 8f, item.right / 12f, item.bottom / 8f)
            assertEquals("${theme.label}の${item.kind}", Color.Transparent, theme.tone(theme.look(mood), mood, item, area).fill)
        }
        shoot(name, data) { ScreenView(items, NatureTheme, moodOf(screen, 0, data), data) }
    }

    private val some = ItemKinds.all.map { it.id }

    @Test fun clearDay() = clear("clear-day", at(14, 32), Sky.SUNNY, some.take(12))
    @Test fun clearDayRest() = clear("clear-day-rest", at(11, 0, 5, 3), Sky.CLOUDY, some.reversed().take(12))
    @Test fun clearNight() = clear("clear-night", at(22, 48), Sky.SUNNY, some.take(12))
    @Test fun clearEvening() = clear("clear-evening", at(17, 0, 10, 14), Sky.PARTLY, some.reversed().take(12))

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun phone() = home("phone", Samples.data())

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun phoneNature() = home("phone-nature", Samples.data(sky = Sky.SUNNY), "nature")

    /** 続けて出る項目が流れていく途中を、順に撮る。 */
    private fun flow(name: String, theme: LumaTheme, sky: Sky) {
        val data = Samples.data(sky = sky)
        val screens = Defaults.scenes.first { it.id == "day" }.screens
        var target by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalClock provides Clock.fixed(data.now.toInstant(), data.now.zone)) {
                MotionHost(target, "flow", Modifier.fillMaxSize()) { i -> ScreenView(screens[i].items, theme, moodOf(screens[i], i, data), data) }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { target = 1 }
        for (shot in 1..4) {
            repeat(if (shot == 1) 18 else 12) {
                compose.waitForIdle()
                compose.mainClock.advanceTimeByFrame()
            }
            compose.onRoot().captureRoboImage("build/screens/flow-$name-$shot.png")
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage("build/screens/flow-$name-end.png")
    }

    @Test fun flowNature() = flow("nature", NatureTheme, Sky.SUNNY)
    @Test fun flowStandard() = flow("standard", StandardTheme, Sky.CLOUDY)

    private val turningItems = Templates.all.first { it.name == "まわりの枠が順に変わる" }.screens.single().items

    /** 枠の中身だけが、時間で入れ替わる。 */
    @Test
    fun framesTurnInPlace() {
        val data = Samples.data(sky = Sky.SUNNY)
        val screen = Screen("t", turningItems.map { it.copy(turnMotion = "slide") })
        var now by mutableStateOf(data.now.toInstant())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalClock provides Clock.fixed(now, data.now.zone)) {
                ScreenView(screen.items, NatureTheme, moodOf(screen, 0, data), data)
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val first = now.epochSecond / 30 % 4
        compose.onRoot().captureRoboImage("build/screens/turn-1.png")
        now = now.plusSeconds(30)
        repeat(28) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().captureRoboImage("build/screens/turn-2.png")
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage("build/screens/turn-3.png")
        // 見本の時刻では、雨の棒グラフか太陽の位置から次へ移る。文字で確かめられるものだけを見る。
        val texts = listOf("湿度 58%、風 3m", "28日 月", "15時ごろから雨", "日の出 6:48")
        val next = ((first + 1) % 4).toInt()
        compose.onNodeWithText(texts[next]).assertExists()
        compose.onNodeWithText(texts[first.toInt()]).assertDoesNotExist()
    }

    @Test
    fun editorFrame() = Samples.data(sky = Sky.SUNNY).let {
        val board = Board("nature").updateScreen("day", "day-2") { s -> s.copy(items = turningItems) }
        shoot("editor-frame", it) { EditorScreen(board, it, EditorStart("day", "day-2"), {}, {}) }
        compose.onNodeWithContentDescription("いまの天気、ほか3つ").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("2 週間天気").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage("build/screens/editor-frame.png")
    }

    /** 切り替えの動きを、ちょうど途中で止めて並べる。 */
    @Test
    fun motions() {
        var target by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column {
                Motions.all.chunked(4).forEach { row ->
                    Row {
                        for (m in row) MotionHost(target, m.id, Modifier.size(320.dp, 200.dp).padding(4.dp).clipToBounds(), bare = true) {
                            Box(Modifier.fillMaxSize().background(if (it == 0) Color(0xFF1A659C) else Color(0xFFF6B548))) { Text(m.label, fontSize = 40.sp) }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { target = 1 }
        repeat(30) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().captureRoboImage("build/screens/motions.png")
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage("build/screens/motions-end.png")
    }

    /** 枠の中身には背景がない。前の文字と次の文字が重なって見えないことを、途中で止めて確かめる。 */
    @Test
    fun tilesDoNotGhost() {
        var target by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column(Modifier.background(Color.White)) {
                Motions.forTile.chunked(4).forEach { row ->
                    Row {
                        for (m in row) MotionHost(target, m.id, Modifier.size(320.dp, 200.dp).padding(4.dp).clipToBounds(), bare = true) {
                            Box(Modifier.fillMaxSize()) { Text("${m.label}\n" + if (it == 0) "前の表示" else "次の表示", fontSize = 48.sp, lineHeight = 60.sp, color = if (it == 0) Color.Red else Color.Blue) }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { target = 1 }
        for (shot in 1..4) {
            repeat(10) {
                compose.waitForIdle()
                compose.mainClock.advanceTimeByFrame()
            }
            compose.onRoot().captureRoboImage("build/screens/ghost-$shot.png")
        }
    }

    /** 画面全体の切り替えでも、途中で前の文字が残らない。 */
    private fun turning(motion: String) {
        val data = Samples.data(sky = Sky.SUNNY)
        val screens = Defaults.scenes.first { it.id == "day" }.screens
        var target by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalClock provides Clock.fixed(data.now.toInstant(), data.now.zone)) {
                MotionHost(target, motion, Modifier.fillMaxSize()) { i -> ScreenView(screens[i].items, StandardTheme, moodOf(screens[i], i, data), data) }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { target = 1 }
        for (shot in 1..3) {
            repeat(12) {
                compose.waitForIdle()
                compose.mainClock.advanceTimeByFrame()
            }
            compose.onRoot().captureRoboImage("build/screens/page-$motion-$shot.png")
        }
    }

    @Test fun turningFade() = turning("fade")
    @Test fun turningDepth() = turning("depth")
    @Test fun turningFocus() = turning("focus")

    // ---------------- 朝の画面、電車、スマホ ----------------

    private fun trains(data: BoardData, vararg lines: Pair<String, TrainStatus>) = data.copy(
        settings = data.settings.copy(trains = lines.map { TrainLine(it.first, it.first, "JR-East") }),
        trains = TrainState(lines.associate { it.first to Feed(it.second.copy(at = data.now.minusMinutes(1).toInstant()), data.now.toInstant()) }),
    )

    private val fine = TrainStatus(true, "平常運転", "", null)
    private val late = TrainStatus(false, "遅延", "大井町駅での人身事故の影響で、上下線に20分程度の遅れが出ています。", null)
    private val ring = PhoneRing("r1", "起きる", "smart_1", "HATSUHI", snooze = 5)

    private fun rise(name: String, morning: Morning, data: BoardData = trains(Samples.data(at(6, 30), Sky.PARTLY), "京浜東北線" to late)) =
        shoot(name, data) { MorningScreen(morning, data, {}, {}, {}, moving = false) }

    @Test fun ringing() = rise("rise-ring", Morning.Ringing(ring, pressed = false, hushed = false, reachable = true))
    @Test fun ringingTask() = rise("rise-task", Morning.Ringing(ring.copy(canStop = false, scene = "SAKURA"), pressed = false, hushed = true, reachable = true))
    @Test fun ringingLost() = rise("rise-lost", Morning.Ringing(ring.copy(scene = "RAIN"), pressed = false, hushed = false, reachable = false))
    @Test fun dawn() = at(6, 30).let { rise("rise-dawn", Morning.Dawn(NextAlarm(it.plusMinutes(4).atZone(Samples.tokyo).toInstant().toEpochMilli(), scene = "ASAYAKE", early = 10), 0.6f)) }
    @Test fun greeting() = rise("rise-greeting", Morning.Greeting("SEA"))

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun ringingPortrait() = rise("rise-ring-port", Morning.Ringing(ring, pressed = false, hushed = false, reachable = true))

    private val phone = PhoneWords("接続中", "スマホとつながっています", false, NextAlarm(LocalDateTime.of(2026, 12, 27, 6, 30).atZone(Samples.tokyo).toInstant().toEpochMilli()), null)

    @Test fun morningWithTrains() = home("morning-trains", trains(Samples.data(at(7, 52), Sky.SUNNY), "京浜東北線" to late, "山手線" to fine, "りんかい線" to fine).copy(phone = phone))

    private fun BoardData.on(device: DeviceState) = copy(phone = this@ScreenshotTest.phone, device = device)

    @Test fun cornerBadges() = home("corner", Samples.data(sky = Sky.SUNNY).on(DeviceState(Battery(82, plugged = true), NetworkState(NetworkKind.WIFI, level = 3))), "nature")
    @Test fun cornerTrouble() = home("corner-trouble", Samples.data().on(DeviceState(Battery(14, plugged = false), NetworkState(NetworkKind.WIFI, online = false))))

    @Test
    @Config(qualifiers = "w360dp-h800dp-port-xhdpi")
    fun cornerPhone() = home("corner-phone", Samples.data().on(DeviceState(Battery(100, plugged = true), NetworkState(NetworkKind.WIFI, level = 1))))

    @Test
    @Config(qualifiers = "w360dp-h800dp-port-xhdpi")
    fun cornerPhoneTrouble() = home("corner-phone-trouble", Samples.data().on(DeviceState(Battery(14, plugged = false), NetworkState(NetworkKind.WIFI, online = false))))

    @Test
    fun trainAndPhoneItems() {
        val one = trains(Samples.data(), "京浜東北線" to late).copy(phone = phone.copy(short = "未接続", detail = "最後の確認 1:20 から知らせがありません", trouble = true))
        val items = listOf(
            Item("a", "train", 0, 0, 5, 2), Item("b", "train", 5, 0, 5, 1), Item("c", "train", 0, 2, 6, 4, tone = 2),
            Item("d", "phone", 6, 2, 4, 2), Item("e", "phone", 6, 4, 4, 1, tone = 1),
        )
        shoot("items-new", one) { ScreenView(items, StandardTheme, moodOf(Screen("x", items), 0, one), one) }
    }

    @Test
    fun trainBoardShowsItsTime() {
        val data = trains(Samples.data(), "大江戸線" to fine, "新宿線" to late)
        val items = listOf(Item("a", "train", 0, 0, 3, 2), Item("b", "train", 3, 0, 6, 1), Item("c", "train", 0, 2, 5, 3))
        shoot("items-train", data) { ScreenView(items, StandardTheme, moodOf(Screen("x", items), 0, data), data) }
        compose.onAllNodesWithText("14:31時点", substring = true).assertCountEquals(3)
    }

    /** 路線の見せ方のいろいろ。 */
    private fun lineStyles(name: String, theme: LumaTheme, tone: Int) {
        val lines = listOf(
            TrainLine("odpt.Railway:JR-East.KeihinTohokuNegishi", "京浜東北線", "JR-East") to late, TrainLine("odpt.Railway:JR-East.Yamanote", "山手線", "JR-East") to fine,
            TrainLine("odpt.Railway:JR-East.ChuoSobuLocal", "中央・総武線各駅停車", "JR-East") to fine, TrainLine("odpt.Railway:Toei.Oedo", "大江戸線", "Toei") to fine,
            TrainLine("odpt.Railway:Toei.Arakawa", "東京さくらトラム", "Toei") to fine, TrainLine("odpt.Railway:TokyoMetro.Hibiya", "日比谷線", "TokyoMetro") to fine,
        )
        val base = Samples.data(sky = Sky.SUNNY)
        val data = base.copy(
            settings = base.settings.copy(trains = lines.map { it.first }),
            trains = TrainState(lines.associate { (l, s) -> l.id to Feed(s.copy(at = base.now.minusMinutes(1).toInstant()), base.now.toInstant()) }),
        )
        fun item(x: Int, y: Int, w: Int, h: Int, view: String, mark: String, paint: String) = Item("$x-$y", "train", x, y, w, h, view, tone, options = mapOf("mark" to mark, "paint" to paint))
        val items = listOf(
            item(0, 0, 5, 4, "board", "both", "none"), item(5, 0, 4, 4, "pages", "bar", "text"), item(9, 0, 3, 4, "board", "badge", "fill"),
            item(0, 4, 4, 2, "one", "bar", "none"), item(4, 4, 5, 3, "one", "both", "fill"), item(9, 4, 3, 2, "one", "badge", "text"),
            item(0, 6, 4, 1, "one", "bar", "none"), item(9, 6, 2, 1, "one", "bar", "none"), item(0, 7, 6, 1, "pages", "both", "fill"), item(6, 7, 2, 1, "board", "none", "none"), item(8, 7, 3, 1, "one", "both", "none"),
        )
        shoot(name, data) { ScreenView(items, theme, moodOf(Screen("x", items), 0, data), data) }
        // どの大きさでも、情報が作られた時刻が出る。
        compose.onAllNodesWithText("14:31時点", substring = true).assertCountEquals(items.size)
    }

    @Test fun lineStylesStandard() = lineStyles("lines-standard", StandardTheme, 0)
    @Test fun lineStylesNature() = lineStyles("lines-nature", NatureTheme, 5)
    @Test fun lineStylesBlack() = lineStyles("lines-black", Themes.of("black"), 0)

    /** 会社ごとの札の形。 */
    @Test
    fun lineBadges() {
        val lines = listOf(
            "JR-East.Keiyo", "JR-East.Yamanote", "JR-East.ChuoSobuLocal", "TokyoMetro.Ginza", "Toei.Oedo", "Keikyu.Main", "Tokyu.Toyoko", "Tokyu.Setagaya", "Keio.Keio", "Seibu.Ikebukuro", "Seibu.Shinjuku", "TWR.Rinkai", "Odakyu.Odawara",
        ).map { TrainLine("odpt.Railway:$it", it.substringAfter('.'), it.substringBefore('.')) }
        compose.setContent {
            Column {
                for (ground in listOf(Color.White, Color.Black)) Column(Modifier.background(ground)) {
                    for (shape in listOf(null) + LineShape.entries) Row { for (l in lines) LineBadge(l, shape, 60.dp, Modifier.padding(6.dp)) }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screens/line-badges.png")
    }

    /** 駅番号の札。乗り入れ先の会社のものも、その会社の形と色で出る。 */
    @Test
    fun stationMarks() {
        val stations = listOf(
            "JR-East.KeihinTohokuNegishi.Omori", "JR-East.ChuoSobuLocal.Mitaka", "TokyoMetro.Yurakucho.ShinKiba", "TokyoMetro.Hanzomon.Oshiage", "Toei.Asakusa.NishiMagome", "Toei.Oedo.Hikarigaoka", "Tokyu.Toyoko.Kikuna", "Tokyu.DenEnToshi.ChuoRinkan",
            "Keikyu.Kurihama.Misakiguchi", "Keio.Sagamihara.Hashimoto", "Seibu.Ikebukuro.Hanno", "TWR.Rinkai.ShinKiba", "Odakyu.Odawara.HonAtsugi", "Tobu.Tojo.ShinrinKoen", "Tobu.TobuSkytree.TobuDobutsuKoen", "Keisei.Main.KeiseiNarita",
            "Hokuso.Hokuso.ImbaNihonIdai", "Shibayama.Shibayama.ShibayamaChiyoda", "SaitamaRailway.SaitamaRailway.UrawaMisono", "ToyoRapid.ToyoRapid.ToyoKatsutadai", "Sotetsu.Main.Ebina", "Minatomirai.Minatomirai.MotomachiChukagai",
        ).map { id -> StationName("odpt.Station:$id", "", mapOf("Omori" to "JK18", "NishiMagome" to "A-01", "Hikarigaoka" to "E-38")[id.substringAfterLast('.')] ?: FarStations.of("odpt.Station:$id")!!.code) }
        compose.setContent {
            Column {
                for (ground in listOf(Color.White, Color(0xFF0C0D0F))) Column(Modifier.background(ground)) {
                    for (some in stations.chunked(11)) Row { for (s in some) Box(Modifier.padding(8.dp)) { StationMark(s.code, s.line, null, 88.dp) } }
                    Row { for (s in stations) Box(Modifier.padding(4.dp)) { StationMark(s.code, s.line, null, 36.dp) } }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screens/station-marks.png")
    }

    /** スマホから届く景色を、ぜんぶ描けるか。 */
    @Test
    fun morningScenes() {
        compose.setContent {
            Column { Scene.entries.chunked(6).forEach { row -> Row { for (s in row) SceneView(s, Modifier.size(212.dp, 150.dp).padding(2.dp), moving = false) } } }
        }
        compose.onRoot().captureRoboImage("build/screens/scenes.png")
    }

    /** 12か所の風景を、季節と時間帯を変えながら一覧にする。 */
    @Test
    fun landscapes() {
        compose.setContent {
            Column {
                repeat(4) { row ->
                    Row {
                        repeat(4) { col ->
                            val i = row * 4 + col
                            val now = LocalDateTime.of(2026, 1 + i * 3 % 12, 10, 12, 0).atZone(Samples.tokyo)
                            val mood = Mood(now, TimeOfDay.entries[(i + row) % 4], listOf(Sky.SUNNY, Sky.SUNNY, Sky.CLOUDY, Sky.RAIN, Sky.SNOW)[i % 5], 0, i)
                            Box(Modifier.size(320.dp, 200.dp).padding(2.dp)) { NatureTheme.Backdrop(NatureTheme.look(mood), mood) }
                        }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screens/landscapes.png")
    }

    // ---------------- ひな形と、表示の選び方 ----------------

    /** ひな形を、縮めた一覧にする。 */
    private fun templates(name: String, from: Int, theme: LumaTheme) {
        val data = trains(Samples.data(sky = Sky.SUNNY, alerts = true), "大江戸線" to late, "新宿線" to fine).let { it.copy(stations = SampleStations.several(it.now)) }
        val screens = Templates.all.flatMap { it.screens }.drop(from).take(9)
        shoot(name, data) {
            Column { screens.chunked(3).forEach { row -> Row { for (s in row) ScreenMini(s, 0, theme, data, Modifier.weight(1f).padding(3.dp)) } } }
        }
    }

    @Test fun templatesA() = templates("templates-a", 0, NatureTheme)
    @Test fun templatesB() = templates("templates-b", 9, StandardTheme)
    @Test fun templatesC() = templates("templates-c", 18, NatureTheme)
    @Test fun templatesD() = templates("templates-d", 27, StandardTheme)
    @Test fun templatesE() = templates("templates-e", Templates.all.takeWhile { it.group != "季節と行事" }.sumOf { it.screens.size }, NatureTheme)

    /** 項目1つの見せ方を、ぜんぶ並べる。 */
    private fun views(name: String, vararg kinds: String) {
        val data = trains(Samples.data(sky = Sky.SUNNY), "大江戸線" to late)
        val items = kinds.flatMap { id -> ItemKinds.of(id)!!.let { k -> k.views.map { Item("${k.id}-${it.id}", k.id, 0, 0, 4, 2, it.id) } } }
        shoot(name, data) {
            ScreenView(items.take(12).mapIndexed { i, item -> item.copy(x = i % 3 * 4, y = i / 3 * 2) }, StandardTheme, moodOf(Screen("x", items), 0, data), data)
        }
    }

    @Test fun viewsDate() = views("views-date", "date", "countdown")
    @Test fun viewsWeather() = views("views-weather", "weather", "world")
    @Test fun viewsRain() = views("views-rain", "rain", "sun")
    @Test fun viewsOuting() = views("views-outing", "outing", "text", "monitor")

    // ---------------- 駅の発車標 ----------------

    private fun signs(name: String, scene: SampleStations.Scene, theme: LumaTheme = StandardTheme, tone: Int = 0, sky: Sky = Sky.SUNNY) {
        val data = trains(Samples.data(at(8, 43), sky)).let { it.copy(stations = SampleStations.state(it.now, scene)) }
        val south = mapOf("direction" to "odpt.RailDirection:Southbound", "platform" to "1")
        val items = listOf(
            Item("a", "station", 0, 0, 6, 3, "platform", tone, options = south), Item("b", "station", 6, 0, 6, 3, "approach", tone, options = south),
            Item("c", "station", 0, 3, 6, 3, "led", tone, options = south), Item("d", "station", 6, 3, 6, 5, "table", tone, options = south),
            Item("e", "station", 0, 6, 3, 2, "next", tone, options = south), Item("f", "station", 3, 6, 3, 2, "platform", tone),
        )
        shoot(name, data) { ScreenView(items, theme, moodOf(Screen("x", items), 0, data), data) }
    }

    @Test fun stationOnTime() = signs("station-ontime", SampleStations.Scene.ONTIME)
    @Test fun stationNature() = signs("station-nature", SampleStations.Scene.ONTIME, NatureTheme)
    @Test fun stationLate() = signs("station-late", SampleStations.Scene.LATE)
    @Test fun stationClear() = signs("station-clear", SampleStations.Scene.LATE, NatureTheme, Item.TONE_CLEAR)
    @Test fun stationWhite() = signs("station-white", SampleStations.Scene.ONTIME, Themes.of("white"))
    @Test fun stationPlanned() = signs("station-planned", SampleStations.Scene.PLANNED, Themes.of("black"))

    /** 止まっているとき、終電のあと、トークンを入れていないとき。 */
    @Test
    fun stationTrouble() {
        val stop = TrainStatus(false, "運転見合わせ", "強風の影響で、上下線で運転を見合わせています。", null)
        val data = Samples.data(at(8, 43), Sky.SUNNY).let { it.copy(stations = SampleStations.state(it.now, SampleStations.Scene.PLANNED), trains = TrainState(mapOf(TrainLine.KEIHIN_TOHOKU.id to Feed(stop, it.now.toInstant())))) }
        val none = mapOf("station" to StationOptions.write(StationPick("x", "渋谷", TrainLine("odpt.Railway:Tokyu.Toyoko", "東横線", "Tokyu"))))
        val error = StationState(data.stations.tables + ("x" to Feed(error = "設定の「電車」で「チャレンジ2026のアクセストークン」を入れると出ます")))
        val items = listOf("platform", "approach", "led", "next").mapIndexed { i, v -> Item(v, "station", i % 2 * 6, i / 2 * 3, 6, 3, v) } +
            Item("none", "station", 0, 6, 6, 2, "platform", options = none) + Item("small", "station", 6, 6, 3, 1, "next", options = none) + Item("thin", "station", 9, 6, 3, 1, "platform")
        shoot("station-trouble", data) { ScreenView(items, StandardTheme, moodOf(Screen("x", items), 0, data), data.copy(stations = error)) }
    }

    /** 電光掲示板の下の文は、少し待ってから左へ流れる。 */
    @Test
    fun stationLedScrolls() {
        val data = Samples.data(at(8, 43), Sky.SUNNY).let { it.copy(stations = SampleStations.state(it.now)) }
        val items = listOf(Item("a", "station", 0, 0, 12, 4, "led", options = mapOf("direction" to "odpt.RailDirection:Southbound")))
        shoot("station-led-0", data) { ScreenView(items, StandardTheme, moodOf(Screen("x", items), 0, data), data) }
        compose.mainClock.advanceTimeBy(6000)
        compose.onRoot().captureRoboImage("build/screens/station-led-1.png")
    }

    /** 止まらない電車は薄く描き、同じ駅にいる電車とは並べる。 */
    private fun skips(name: String, theme: LumaTheme) {
        val base = Samples.data(at(8, 43), Sky.SUNNY)
        val south = "odpt.RailDirection:Southbound"
        fun at(id: String) = "odpt.Station:JR-East.KeihinTohokuNegishi.$id"
        fun fast(id: String, from: String, to: String?) = TrainSpot(id, south, at(from), to?.let(::at), null, null, base.now.toInstant(), null, "x")
        val data = base.copy(
            stations = SampleStations.state(base.now).let { s ->
                StationState(
                    s.tables.mapValues { (_, f) -> f.copy(value = f.value!!.copy(types = mapOf("x" to "エアポート快特"))) },
                    s.spots.mapValues { (_, f) -> f.copy(value = f.value!! + fast("f", "Oimachi", null) + fast("g", "Oimachi", "Omori")) },
                )
            },
        )
        val one = mapOf("direction" to south)
        val items = listOf(Item("a", "station", 0, 0, 7, 4, "approach", options = one), Item("b", "station", 7, 0, 5, 4, "approach", options = one), Item("c", "station", 0, 4, 4, 3, "approach", options = one))
        shoot(name, data) { ScreenView(items, theme, moodOf(Screen("x", items), 0, data), data) }
    }

    /** 普通しか止まらない駅では、押すと特急などが止まる駅に替わり、しばらくすると戻る。 */
    @Test
    fun stationNear() {
        val base = Samples.data(at(8, 43), Sky.SUNNY)
        val omori = StationPick.OMORI
        val other = StationPick("odpt.Station:JR-East.KeihinTohokuNegishi.Kamata", "蒲田", omori.line)
        val state = SampleStations.state(base.now)
        val tables = state.tables.getValue(omori.id)
        val near = listOf(NearStation(StationPick("odpt.Station:JR-East.KeihinTohokuNegishi.Shinagawa", "品川", omori.line), listOf("快特", "特急")), NearStation(omori, emptyList()), NearStation(other, listOf("特急", "急行")))
        val data = base.copy(stations = state.copy(tables = state.tables + (other.id to tables.copy(value = tables.value!!.copy(station = tables.value!!.order.first { it.id == other.id }))), near = mapOf(omori.id to near)))
        val items = listOf(Item("near-a", "station", 0, 0, 7, 8, "approach"), Item("near-b", "station", 7, 0, 5, 4, "led"), Item("near-c", "station", 7, 4, 3, 3, "next"), Item("near-d", "station", 10, 4, 2, 3, "platform"))
        var now by mutableStateOf(data)
        shoot("station-near", data) { ScreenView(items, StandardTheme, moodOf(Screen("x", items), 0, now), now) }
        compose.onAllNodesWithText("蒲田　特急・急行")[0].performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("build/screens/station-near-other.png")
        compose.onAllNodes(hasText("蒲田駅", substring = true)).assertCountEquals(2)
        compose.runOnUiThread { now = data.copy(now = data.now.plusMinutes(11)) }
        repeat(3) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onAllNodes(hasText("蒲田駅", substring = true)).assertCountEquals(0)
    }

    @Test fun stationSkips() = skips("station-skips", StandardTheme)
    @Test fun stationSkipsWhite() = skips("station-skips-white", Themes.of("white"))

    /** 大きな枠では、両方の方面を上下に並べる。 */
    @Test
    fun stationBoth() {
        val data = Samples.data(at(8, 43), Sky.SUNNY).let { it.copy(stations = SampleStations.state(it.now, SampleStations.Scene.ONTIME)) }
        val items = listOf(Item("a", "station", 0, 0, 7, 8, "approach"), Item("b", "station", 7, 0, 5, 8, "led"))
        shoot("station-both", data) { ScreenView(items, StandardTheme, moodOf(Screen("x", items), 0, data), data) }
    }

    private fun scrollTo(text: String, all: Int = 0) {
        compose.mainClock.autoAdvance = true
        compose.onAllNodesWithText(text)[all].performScrollTo()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun tap(text: String, all: Int = 0) {
        val node = compose.onAllNodesWithText(text)[all]
        if (compose.onAllNodes(hasText(text) and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isNotEmpty()) scrollTo(text, all)
        node.performClick()
        repeat(40) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
    }

    /** ひな形の一覧を、分類で絞る。札には数も書いてある。 */
    private fun group(name: String) = tap("$name ${Templates.all.count { it.group == name }}")

    private fun edit(name: String, screen: String = "day-2", data: BoardData = Samples.data(sky = Sky.SUNNY), steps: () -> Unit) {
        shoot(name, data) { EditorScreen(Board("nature"), data, EditorStart("day", screen), {}, {}) }
        steps()
        // ひな形の絵は裏で読み込むので、届くのを待つ。
        repeat(5) {
            compose.mainClock.advanceTimeBy(160)
            compose.waitForIdle()
            Thread.sleep(60)
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun editorAdd() = edit("editor-add") { tap("足す"); tap("電車") }

    /** 空いているところを押すと、そこに入る項目の一覧が開く。 */
    @Test
    fun editorSpot() = edit("editor-spot", "day-1") {
        compose.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.45f)) }
        repeat(20) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.onNodeWithText("＋ ここに足す").assertExists()
    }
    @Test fun editorGallery() = edit("editor-gallery") { tap("ひな形") }
    @Test fun editorGalleryTrains() = edit("editor-gallery-trains") { tap("ひな形"); group("電車 1〜4路線用") }
    @Test fun editorGallerySets() = edit("editor-gallery-sets") { tap("ひな形"); group("画面の組"); tap("朝の支度の3枚") }
    @Test fun editorScreenTab() = edit("editor-screen") { tap("この画面") }
    @Test fun editorTheme() = edit("editor-theme") { tap("テーマ") }
    @Test fun editorTime() = edit("editor-time") { tap("時間帯") }
    @Test fun editorLooks() = edit("editor-looks") { press("雨の予報"); tap("見た目") }
    @Test fun editorAddScreen() = edit("editor-add-screen") { tap("＋ 画面を足す") }
    @Test fun editorEmpty() = edit("editor-empty") { empty() }

    private fun empty() {
        tap("＋ 画面を足す")
        tap("何もない画面から")
    }

    private fun press(item: String) {
        compose.onNodeWithContentDescription(item).performClick()
        repeat(40) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
    }

    @Test fun editorExamples() = edit("editor-examples") { press("雨の予報"); tap("ことば"); tap("例を見る"); scrollTo("いま降っていて、やむとき") }
    @Test fun editorCountdown() = edit("editor-countdown") { empty(); tap("カウントダウン"); tap("給料日"); scrollTo("毎月の何日") }
    @Test fun editorTrain() = edit("edit-trains", "day-1", Samples.data(sky = Sky.SUNNY).let { d -> d.copy(trains = TrainState(mapOf(TrainLine.OPEN[0].id to late, TrainLine.OPEN[1].id to fine).mapValues { Feed(it.value.copy(at = d.now.minusMinutes(1).toInstant()), d.now.toInstant()) })) }) { press("電車の運行状況") }
    @Test fun editorStation() = edit("editor-station") { empty(); tap("駅の発車標"); scrollTo("駅を変える"); tap("駅を変える") }
    @Test fun editorPhrase() = edit("editor-phrase") { empty(); tap("文字とことば"); tap("おまかせ・長い文") }
    @Test fun editorTurning() = edit("editor-turning") { press("いまの天気"); tap("順に見せる"); tap("天気ひとまわり") }

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun editorPhone() = edit("editor-phone") { }

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun editorPhoneItem() = edit("editor-phone-item") { press("いまの天気") }

    /** 電車の乱れの知らせ。 */
    private fun trainSign(name: String, level: TrainLevel) {
        val base = Samples.data(sky = Sky.SUNNY)
        val bad = if (level == TrainLevel.STOP) TrainStatus(false, "運転見合わせ", "強風の影響で、光が丘と都庁前の間で運転を見合わせています。", null) else late
        val data = base.copy(trains = TrainState(TrainLine.OPEN.zip(listOf(bad, fine)).associate { (line, status) -> line.id to Feed(status.copy(at = base.now.minusMinutes(1).toInstant()), base.now.toInstant()) }))
        val plan = AlertPlan.of(emptyList(), data.trainAlerts(data.settings.trains), data.settings, emptySet())
        shoot(name, data) { Home(Board("nature"), data, Panel.ON, plan, emptyList(), {}, {}, {}) }
        repeat(if (level == TrainLevel.DELAY) 160 else 1) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().captureRoboImage("build/screens/$name.png")
        compose.onAllNodesWithText("14:31時点", substring = true).onFirst().assertExists()
    }

    @Test fun trainStop() = trainSign("train-stop", TrainLevel.STOP)
    @Test fun trainDelay() = trainSign("train-delay", TrainLevel.DELAY)

    /** 何路線も乱れているときの、札の並び方。 */
    private fun manyTrains(name: String, shape: AlertShape, count: Int, theme: String = "nature") {
        val metro = TrainLine("odpt.Railway:TokyoMetro.Ginza", "銀座線", "TokyoMetro", "G", "#FF9500")
        val rinkai = TrainLine("odpt.Railway:TWR.Rinkai", "りんかい線", "TWR", "R", "#00418E")
        val lines = (TrainLine.OPEN + metro + rinkai + OdptTrains.common).take(count)
        val sign = AlertSign(shape)
        val base = Samples.data(sky = Sky.SUNNY)
        val data = base.copy(
            settings = base.settings.copy(trains = lines, trainAlerts = TrainAlerts(stop = sign, delay = sign)),
            trains = TrainState(lines.associate { it.id to Feed(late.copy(at = base.now.minusMinutes(1).toInstant()), base.now.toInstant()) }),
        )
        shoot(name, data) { Home(Board(theme), data, Panel.ON, AlertPlan.of(emptyList(), data.trainAlerts(lines), data.settings, emptySet()), emptyList(), {}, {}, {}) }
        repeat(if (shape == AlertShape.TICKER) 400 else 1) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun trainTickerMany() = manyTrains("train-ticker-many", AlertShape.TICKER, 7)
    @Test fun trainBannerMany() = manyTrains("train-banner-many", AlertShape.BANNER, 3, "standard")
    @Test fun trainFrameMany() = manyTrains("train-frame-many", AlertShape.FRAME, 3)
    @Test fun trainFullMany() = manyTrains("train-full-many", AlertShape.FULL, 3)

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun trainTickerPhone() = manyTrains("train-ticker-phone", AlertShape.TICKER, 3)

    /** 何ページかに分かれる枠と、中身が入れ替わる枠を、手で送る。画面の切り替えと操作の札は、そのまま使える。 */
    @Test
    fun tilesAreTurnedByHand() {
        val base = Samples.data(sky = Sky.SUNNY)
        val data = base.copy(settings = base.settings.copy(trains = OdptTrains.common.take(6)))
        val items = listOf(
            Item("t", "train", 0, 0, 6, 2, "pages"),
            Item("w", "weather", 6, 0, 6, 4, "now", more = listOf(Face("rain"))),
            Item("c", "clock", 0, 2, 6, 6),
            Item("b", "train", 6, 4, 6, 4, "one"),
        )
        val screens = listOf(Screen("a", items), Screen("b", items.take(1)))
        val board = Board("standard").let { b -> b.copy(scenes = b.scenes.map { it.copy(screens = screens) }) }
        shoot("turn-before", data) { Home(board, data, Panel.ON, AlertPlan(), emptyList(), {}, {}, {}) }
        fun settle() = repeat(3) {
            compose.mainClock.advanceTimeBy(700)
            compose.waitForIdle()
        }
        fun page() = Regex("(\\d)/(\\d)").find(compose.onAllNodesWithText("運行状況", substring = true).onFirst().fetchSemanticsNode().config[SemanticsProperties.Text].joinToString())!!.groupValues[1].toInt()
        val first = page()
        compose.onNodeWithContentDescription("電車の運行状況の次を見る").assertDoesNotExist()
        compose.onRoot().performTouchInput { swipe(Offset(300f, 170f), Offset(300f, 60f)) }
        settle()
        assertEquals("上へ払うと次", first % 3 + 1, page())
        compose.onRoot().performTouchInput { swipe(Offset(300f, 60f), Offset(300f, 170f)) }
        settle()
        assertEquals("下へ払うと前", first, page())
        compose.onRoot().performTouchInput { click(Offset(300f, 100f)) }
        settle()
        compose.onNodeWithText("設定").assertExists()
        compose.onRoot().captureRoboImage("build/screens/turn-buttons.png")
        compose.onAllNodesWithContentDescription("電車の運行状況の次を見る").onFirst().performClick()
        settle()
        assertEquals("ボタンでも次", first % 3 + 1, page())
        compose.onNodeWithText("設定").assertExists()
        compose.onNodeWithContentDescription("いまの天気の次を見る").performClick()
        settle()
        compose.onNodeWithContentDescription("いまの天気の次を見る").assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/screens/turn-after.png")
    }

    /** 「確認した」で閉じた知らせは、画面を触ると出るボタンで呼び戻せる。 */
    @Test
    fun closedAlertsAreCalledBack() {
        val data = Samples.data(alerts = true)
        var called = 0
        val plan = AlertPlan.of(data.monitor.alerts, data.settings, data.monitor.alerts.map { it.mark }.toSet())
        shoot("recall", data) { Home(Board("nature"), data, Panel.ON, plan, emptyList(), {}, {}, {}, onRecall = { called++ }) }
        compose.onRoot().performTouchInput { click(Offset(300f, 100f)) }
        repeat(3) {
            compose.mainClock.advanceTimeBy(300)
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage("build/screens/recall.png")
        compose.onNodeWithText("閉じた知らせをもう一度出す").performClick()
        compose.waitForIdle()
        assertEquals(1, called)
    }

    /** マニュアルに載せる、路線記号の札の画面。 */
    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun trainsWithBadges() {
        val base = Samples.data(LocalDateTime.of(2027, 4, 20, 14, 32), Sky.SUNNY)
        val lines = TrainLine.OPEN + TrainLine("odpt.Railway:Toei.Asakusa", "浅草線", "Toei") + TrainLine("odpt.Railway:Toei.Mita", "三田線", "Toei")
        val data = base.copy(
            settings = base.settings.copy(trains = lines),
            trains = TrainState(lines.associate { it.id to Feed(fine.copy(at = base.now.minusMinutes(1).toInstant()), base.now.toInstant()) }),
        )
        val board = Board("nature").updateScene("day") { s ->
            s.copy(screens = s.screens.take(1).map { it.copy(items = it.items.filter { i -> i.kind != "train" && i.kind != "monitor" } + Item("t", "train", 7, 0, 5, 4, options = mapOf("mark" to "badge"))) })
        }
        shoot("trains", data) { Home(board, data, Panel.ON, AlertPlan(), emptyList(), {}, {}, {}) }
    }
}
