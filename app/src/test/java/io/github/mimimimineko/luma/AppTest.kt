package io.github.mimimimineko.luma

import android.content.Intent
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Looper
import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.device.DeviceWatch
import io.github.mimimimineko.luma.link.Morning
import io.github.mimimimineko.luma.link.PairReply
import io.github.mimimimineko.luma.link.PairRequest
import io.github.mimimimineko.luma.link.PhoneRing
import io.github.mimimimineko.luma.link.PhoneState
import io.github.mimimimineko.luma.link.Protocol
import io.github.mimimimineko.luma.link.Request
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.CornerSign
import io.github.mimimimineko.luma.model.Server
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.model.WeatherSource
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetwork

/** 本物の画面を起動して、触ってたどる。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = OfflineLumaApp::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class AppTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as LumaApp

    /** 設定の左の一覧から、ページを開く。 */
    private fun page(name: String) {
        compose.onAllNodesWithText(name)[0].performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openControls() {
        compose.waitUntil(5_000) { app.config.value != null }
        compose.waitForIdle()
        compose.onRoot().performClick()
    }

    @Test
    fun keepsTheScreenOnAndOpensSettings() {
        assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        openControls()
        compose.onNodeWithText("設定").performClick()
        compose.onNodeWithText("Lumaの設定").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/settings.png")
        // 見た目は配置画面で直す。ホームのボタンから、その道具が開いたところへ進む。
        compose.onNodeWithText("テーマ: ", substring = true).performClick()
        compose.onNodeWithText("白地に黒").performClick()
        compose.waitUntil(5_000) { app.config.value?.board?.theme == "white" }
        compose.onNodeWithText("完了").performClick()
        compose.onNodeWithText("Lumaの設定").assertDoesNotExist()
    }

    /** 電池と通信の変化が画面の右下に出て、押すと設定が開き、出し方を変えられる。 */
    @Test
    fun theDeviceShowsItsBatteryAndNetwork() {
        fun battery(level: Int, plugged: Int) = app.sendBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, level).putExtra(BatteryManager.EXTRA_SCALE, 200).putExtra(BatteryManager.EXTRA_PLUGGED, plugged)
                .putExtra(BatteryManager.EXTRA_STATUS, if (plugged != 0) BatteryManager.BATTERY_STATUS_CHARGING else BatteryManager.BATTERY_STATUS_DISCHARGING),
        )
        battery(164, BatteryManager.BATTERY_PLUGGED_AC)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("82%").fetchSemanticsNodes().isNotEmpty() }
        val network = shadowOf(app.getSystemService(ConnectivityManager::class.java))
        network.networkCallbacks.forEach { it.onLost(ShadowNetwork.newInstance(1)) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(DeviceWatch.SETTLE_MILLIS))
        compose.waitUntil(10_000) { compose.onAllNodesWithText("未接続").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("82%").performClick()
        compose.onNodeWithText("電池: 82%、充電中").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/settings-device.png")

        compose.onAllNodesWithText("問題があるときだけ")[1].performClick()
        compose.waitUntil(5_000) { app.settings.value.batterySign == CornerSign.TROUBLE }
        compose.onNodeWithText("閉じる").performClick()
        compose.onNodeWithText("未接続").assertIsDisplayed()
        compose.onNodeWithText("82%").assertDoesNotExist()
        battery(30, 0)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("15%").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun screensAreReorderedByDraggingAndMotionsArePreviewed() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        compose.onNodeWithText("この画面").performClick()
        val order = { app.config.value!!.board.scenes.first { it.id == "day" }.screens }
        val before = order().map { it.id }
        compose.onAllNodesWithText("画面1")[0].performTouchInput {
            down(center)
            advanceEventTime(800)
            repeat(12) { moveBy(Offset(width / 12f, 0f)) }
            up()
        }
        compose.waitUntil(5_000) { order().map { it.id } == listOf(before[1], before[0], before[2]) }

        compose.onNodeWithText("円で開く").performScrollTo()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("円で開く").performClick()
        compose.mainClock.advanceTimeBy(850)
        compose.onNodeWithContentDescription("動きの試し見").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/rehearsal.png")
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { order()[1].motion == "circle" }
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("動きの試し見").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun draggingAnItemMovesItAndIsSaved() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        val before = app.config.value!!.board
        compose.onNodeWithContentDescription("日付").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(width / 12f, height / 10f)) }
            up()
        }
        // 保存は少し遅れて届くので、1つずつ届くのを待ってから次を押す。
        compose.waitUntil(5_000) { app.config.value!!.board != before }
        compose.onNodeWithText("元に戻す").performClick()
        compose.waitUntil(5_000) { app.config.value!!.board == before }
        compose.onNodeWithText("やり直す").performClick()
        compose.waitUntil(5_000) { app.config.value!!.board != before }
        val date = { b: Board -> b.scenes.flatMap { it.screens }.flatMap { it.items }.filter { it.kind == "date" } }
        assertNotEquals(date(before), date(app.config.value!!.board))
    }

    /** スマホとつなぎ、鳴って、Lumaのボタンで止め、あいさつが出るまで。 */
    @Test
    fun thePhoneRingsAndLumaFollows() {
        // 朝の景色は動き続けるので、端末の設定で動きを止めておく。
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        openControls()
        compose.onNodeWithText("設定").performClick()
        page("スマホの目覚まし")
        compose.onNodeWithText("スマホとつなぐ").performClick()
        compose.waitUntil(5_000) { app.link.link.state.value.code != null }
        compose.onRoot().captureRoboImage("build/screens/settings-pair.png")
        val link = app.link.link
        fun send(path: String, token: String?, body: String) = link.handle(Request(path, token, body)).also { compose.waitForIdle() }
        val reply = send(Protocol.PAIR, null, LumaJson.encodeToString(PairRequest(link.state.value.code!!, "p", "Pixel")))
        val token = LumaJson.decodeFromString<PairReply>(reply.body).token
        compose.waitUntil(5_000) { app.settings.value.phone.paired }
        compose.onNodeWithText("スマホとの連携を外す").assertExists()
        compose.onRoot().captureRoboImage("build/screens/settings-paired.png")

        // 設定を開いていても、鳴ったら朝の画面が前に出る。
        fun state(ring: PhoneRing?, stopped: Boolean = false) = send(Protocol.STATE, token, LumaJson.encodeToString(PhoneState(System.nanoTime(), ring = ring, stopped = stopped))).body
        val ring = PhoneRing("r1", "起きる", snooze = 5)
        state(ring)
        compose.waitUntil(5_000) { app.link.morning.value is Morning.Ringing }
        compose.waitForIdle()
        assertTrue(app.display.state.value.brightness == 1f)
        compose.onNodeWithText("止める").performClick()
        assertTrue("stop" in state(ring))
        state(null, stopped = true)
        compose.waitUntil(5_000) { app.link.morning.value !is Morning.Ringing }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("止める").assertDoesNotExist()
        compose.onNodeWithText("Lumaの設定").assertExists()
    }

    @Test
    fun zabbixCanBePreferredAndLinesCanBeAdded() {
        openControls()
        compose.onNodeWithText("設定").performClick()
        page("サーバーの監視")
        app.updateSettings { it.copy(zabbix = Server("http://zabbix.test"), grafana = Server("http://grafana.test")) }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("2つの監視の優先").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Zabbix")[0].performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.monitorFirst == Source.ZABBIX }
        compose.onRoot().captureRoboImage("build/screens/settings-monitor.png")
        page("電車")
        compose.onNodeWithText("＋ 路線を足す").performClick()
        compose.onNodeWithText("JR東日本").performScrollTo().performClick()
        compose.onNodeWithText("JY 山手線").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.trains.map { it.name } == listOf("大江戸線", "新宿線", "山手線") }
        compose.onRoot().captureRoboImage("build/screens/settings-trains.png")
        compose.onNodeWithContentDescription("山手線を上へ").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.trains.map { it.name } == listOf("大江戸線", "山手線", "新宿線") }
        compose.onNodeWithContentDescription("新宿線をリストから外す").performClick()
        compose.waitUntil(5_000) { app.settings.value.trains.size == 2 }
        page("ホーム")
        page("すべての接続を確かめる")
        compose.onNodeWithText("すべて確かめる").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("つながりません（", substring = true).fetchSemanticsNodes().size >= 3 }
        compose.onRoot().captureRoboImage("build/screens/settings-connect.png")
        page("このアプリについて")
        compose.onNodeWithText("問い合わせ先を開く").performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/settings-about.png")
    }

    /** 設定で形を選び、見本で試し、本物が届いたら出て、確認したら閉じる。 */
    @Test
    fun alertShapeIsChosenTriedAndAcknowledged() {
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        openControls()
        compose.onNodeWithText("設定").performClick()
        page("アラートの知らせ方")
        compose.onNodeWithText("監視: 重大").performScrollTo().performClick()
        compose.onAllNodesWithText("L字")[0].performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.criticalSign.shape == AlertShape.FRAME }
        compose.onNodeWithText("重大で画面のふちを点滅させる").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.criticalSign.blink }
        compose.onRoot().captureRoboImage("build/screens/settings-alert.png")
        compose.onNodeWithText("重大を試しに出す").performScrollTo().performClick()
        compose.onNodeWithText("本物のアラートは、ここに名前と場所が出ます").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/alert-trial.png")
        compose.onNodeWithText("確認した").performClick()
        compose.onNodeWithText("本物のアラートは、ここに名前と場所が出ます").assertDoesNotExist()
        compose.onNodeWithText("Lumaの設定").assertExists()
    }

    /** 一覧の項目を長く押してつかみ、画面の右下まで運ぶと、そこに入る。 */
    @Test
    fun anItemIsCarriedFromTheListToTheScreen() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        compose.onNodeWithText("＋ 画面を足す").performClick()
        compose.onNodeWithText("何もない画面から").performClick()
        fun items() = app.config.value!!.board.scenes.first { it.id == "day" }.screens.flatMap { s -> s.items.filter { it.kind == "world" }.map { it } }
        compose.onNodeWithText("世界時計").performTouchInput {
            down(center)
            advanceEventTime(800)
            repeat(10) { moveBy(Offset(-40f, -6f)) }
        }
        compose.onRoot().captureRoboImage("build/screens/editor-carry.png")
        compose.onAllNodesWithText("世界時計")[0].performTouchInput { up() }
        compose.waitUntil(5_000) { items().isNotEmpty() }
        assertTrue("${items()}", items().single().let { it.x > 0 && it.y > 0 })
    }

    /** 気象庁を選ぶと保存され、あとから戻せる。 */
    @Test
    fun theWeatherSourceIsChosen() {
        openControls()
        compose.onNodeWithText("設定").performClick()
        page("天気と地域")
        compose.onNodeWithText("気象庁").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.weather.source == WeatherSource.JMA }
        compose.onRoot().captureRoboImage("build/screens/settings-weather.png")
        compose.onNodeWithText("Yahoo!", substring = true).performScrollTo().performClick()
        compose.onRoot().captureRoboImage("build/screens/settings-yahoo.png")
        compose.onNodeWithText("Open-Meteo").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.weather.source == WeatherSource.OPEN_METEO }
    }

    /** 左上の角を引くと、右下はそのままで左上へ広がる。 */
    @Test
    fun theUpperLeftCornerCanBeDragged() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        fun weekly() = app.config.value!!.board.scenes.first { it.id == "day" }.screens.first().items.first { it.kind == "weekly" }
        val before = weekly()
        compose.onNodeWithContentDescription("週間天気").performClick()
        compose.onRoot().captureRoboImage("build/screens/editor-handles.png")
        compose.onNodeWithContentDescription("左上へ大きさを変える").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -9f)) }
            up()
        }
        compose.waitUntil(5_000) { weekly() != before }
        assertTrue("${weekly()}", weekly().y < before.y && weekly().bottom == before.bottom && weekly().right == before.right)
    }

    /** 電車の枠で路線を選び、そこから設定へ行って、配置に戻る。 */
    @Test
    fun aTrainFrameChoosesItsLines() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        compose.onNodeWithContentDescription("電車の運行状況").performClick()
        compose.onNodeWithText("この枠で選ぶ").performClick()
        compose.onNodeWithText("S 新宿線").performScrollTo().performClick()
        fun names() = app.config.value!!.board.scenes.first { it.id == "day" }.screens.first().items.first { it.kind == "train" }.options["lines"].orEmpty()
        compose.waitUntil(5_000) { "大江戸線" in names() && "新宿線" !in names() }
        compose.onNodeWithText("1路線ずつ順に").performScrollTo().performClick()
        compose.onNodeWithText("順に送る間隔").assertExists()
        compose.onRoot().captureRoboImage("build/screens/editor-train.png")
        compose.onNodeWithText("路線のリストを編集").performScrollTo().performClick()
        compose.onNodeWithText("路線のリスト").assertIsDisplayed()
        compose.onNodeWithText("配置に戻る").performClick()
        compose.onNodeWithText("やり直す").assertIsDisplayed()
    }

    @Test
    fun layoutsCanBeSplitAndCopiedFromSettings() {
        openControls()
        compose.onNodeWithText("設定").performClick()
        fun board() = app.config.value!!.board
        assertEquals("day", board().allDay)
        compose.onNodeWithText("時間帯: 1日中同じ").performClick()
        compose.onNodeWithText("時間帯で配置を分ける").performClick()
        compose.waitUntil(5_000) { board().split }
        val before = board()
        compose.onAllNodesWithText("朝")[1].performScrollTo().performClick()
        compose.onAllNodesWithText("夜")[2].performScrollTo().performClick()
        compose.onRoot().captureRoboImage("build/screens/settings-board.png")
        compose.onNodeWithText("「朝」の配置を「夜」へ上書き").performScrollTo().performClick()
        compose.waitUntil(5_000) { board().scenes.last().screens.first().items.any { it.kind == "train" } }
        compose.onNodeWithText("上書きする前に戻す").performScrollTo().performClick()
        compose.waitUntil(5_000) { board() == before }
    }

    /** 通信できないとき、トークンは保存されず、理由が出る。 */
    @Test
    fun aTokenIsSavedOnlyAfterItWorks() {
        openControls()
        compose.onNodeWithText("設定").performClick()
        page("電車")
        compose.onNodeWithText("チャレンジ2026のアクセストークン").performScrollTo().performClick()
        compose.onAllNodesWithText("アクセストークン")[0].performScrollTo().performTextInput("abc")
        compose.onAllNodesWithText("確かめて保存する")[0].performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("つながりません（", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertNull(app.secrets.token("ODPT_CHALLENGE"))
        compose.onRoot().captureRoboImage("build/screens/settings-token.png")
        compose.onNodeWithText("確かめずに保存する").performScrollTo().performClick()
        assertEquals("abc", app.secrets.token("ODPT_CHALLENGE"))
    }

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun settingsOnAPhoneOpenOnePageAtATime() {
        openControls()
        compose.onNodeWithText("設定").performClick()
        compose.onRoot().captureRoboImage("build/screens/settings-phone.png")
        page("電車")
        compose.onNodeWithText("路線のリスト").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/settings-phone-train.png")
        compose.onNodeWithText("一覧へ").performClick()
        compose.onNodeWithText("天気と地域").assertIsDisplayed()
    }

    /** 電車の知らせ方を変え、見本で試し、路線ごとに止める。 */
    @Test
    fun trainAlertsAreChosenAndTried() {
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        openControls()
        compose.onNodeWithText("設定").performClick()
        page("電車")
        compose.onNodeWithText("知らせ方を変える").performScrollTo().performClick()
        compose.onNodeWithText("電車: 運休・見合わせ").performScrollTo().performClick()
        compose.onRoot().captureRoboImage("build/screens/settings-alert-train.png")
        compose.onNodeWithText("運休・見合わせを試しに出す").performScrollTo().performClick()
        compose.onNodeWithText("見本線 運転見合わせ", substring = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/train-trial.png")
        compose.onNodeWithText("確認した").performClick()
        compose.onNodeWithText("知らせる路線").performScrollTo().performClick()
        compose.onAllNodesWithText("大江戸線")[0].performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.trainAlerts.muted == setOf("odpt.Railway:Toei.Oedo") }
        compose.onNodeWithText("電車を知らせる時間").performScrollTo().performClick()
        compose.onNodeWithText("決めた時間だけ知らせる").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.trainAlerts.timed }
        compose.onRoot().captureRoboImage("build/screens/settings-alert-time.png")
    }

    @Test
    fun settingsCanBeSearchedAndExamplesSeen() {
        openControls()
        compose.onNodeWithText("設定").performClick()
        compose.onNodeWithText("設定を探す").performTextInput("傘")
        compose.onNodeWithText("明るさと消灯").assertDoesNotExist()
        compose.onNodeWithText("表示の例").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screens/settings-examples.png")
        compose.onNodeWithText("雪になるとき").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("電車の運行状況").performScrollTo().performClick()
        compose.onNodeWithText("止まっているとき").performScrollTo().assertIsDisplayed()
    }

    /** いつもの画面で枠を長く押すと、その枠の設定が開いた配置画面になる。 */
    @Test
    fun aLongPressOpensTheFrame() {
        compose.waitUntil(5_000) { app.config.value != null }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { longClick(Offset(width * 0.3f, height * 0.2f)) }
        compose.onNodeWithText("見た目").assertIsDisplayed()
        compose.onNodeWithText("秒まで").assertExists()
    }

    /** ひな形を選ぶと置き換わって保存され、元に戻せる。 */
    @Test
    fun aTemplateIsChosenFromTheGallery() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        val before = app.config.value!!.board
        compose.onNodeWithText("ひな形").performClick()
        compose.onNodeWithText("お出かけ ${Templates.all.count { it.group == "お出かけ" }}").performClick()
        compose.onNodeWithText("お出かけ前の確認").performClick()
        compose.onNodeWithText("いまの画面と置き換える").performClick()
        compose.waitUntil(5_000) { app.config.value!!.board != before }
        compose.onNodeWithContentDescription("お出かけ前の確認").assertIsDisplayed()
        compose.onNodeWithText("元に戻す").performClick()
        compose.waitUntil(5_000) { app.config.value!!.board == before }
    }

    /** 配置画面で枠を足し、そこから設定へ行ってWi-Fiを入れると、枠にQRコードが出る。 */
    @Test
    fun guestWifiIsSetFromTheFrame() {
        compose.waitUntil(5_000) { app.config.value != null }
        app.updateBoard { b -> b.updateScene("day") { s -> s.copy(screens = s.screens.take(1).map { it.copy(items = emptyList()) }) } }
        fun items() = app.config.value!!.board.scenes.first { it.id == "day" }.screens.first().items
        compose.waitUntil(5_000) { items().isEmpty() }
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        compose.onNodeWithText("来客用Wi-Fi").performScrollTo().performClick()
        compose.waitUntil(5_000) { items().singleOrNull()?.kind == "wifi" }
        compose.onNodeWithText("設定でWi-Fiを入れる").performScrollTo().performClick()
        compose.onNodeWithText("Wi-Fiの名前（SSID）").performTextInput("Guest")
        compose.onNodeWithText("パスワード").performTextInput("short")
        compose.onNodeWithText("WPAのパスワードは8文字以上です。").assertExists()
        compose.onNodeWithText("保存する").assertIsNotEnabled()
        compose.onNodeWithText("パスワード").performTextInput("-no-more")
        compose.onNodeWithText("保存する").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.guest.name == "Guest" }
        assertEquals("short-no-more", app.guestPassword.value)
        assertTrue("パスワードは設定のファイルに入れない", "no-more" !in LumaJson.encodeToString(app.config.value!!))
        compose.onNodeWithContentDescription("来客用Wi-FiのQRコード").performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/settings-guest.png")
        compose.onNodeWithText("配置に戻る").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screens/editor-guest.png")
    }
}
