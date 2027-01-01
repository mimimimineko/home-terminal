package io.github.mimimimineko.luma

import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.link.Morning
import io.github.mimimimineko.luma.link.PairReply
import io.github.mimimimineko.luma.link.PairRequest
import io.github.mimimimineko.luma.link.PhoneRing
import io.github.mimimimineko.luma.link.PhoneState
import io.github.mimimimineko.luma.link.Protocol
import io.github.mimimimineko.luma.link.Request
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Source
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 本物の画面を起動して、触ってたどる。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = OfflineLumaApp::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class AppTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as LumaApp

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
        compose.onNodeWithText("白地に黒").performClick()
        compose.waitUntil(5_000) { app.config.value?.board?.theme == "white" }
        compose.onNodeWithText("閉じる").performClick()
        compose.onNodeWithText("Lumaの設定").assertDoesNotExist()
    }

    @Test
    fun screensAreReorderedByDraggingAndMotionsArePreviewed() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        compose.onNodeWithText("昼").performClick()
        val order = { app.config.value!!.board.scenes.first { it.id == "day" }.screens }
        val before = order().map { it.id }
        compose.onNodeWithText("画面1").performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(width / 8f, 0f)) }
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
        compose.onAllNodesWithText("Zabbix")[0].performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.monitorFirst == Source.ZABBIX }
        compose.onRoot().captureRoboImage("build/screens/settings-monitor.png")
        compose.onNodeWithText("山手線").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.settings.value.trains.map { it.name } == listOf("大江戸線", "新宿線", "山手線") }
        compose.onRoot().captureRoboImage("build/screens/settings-trains.png")
        compose.onNodeWithText("このアプリについて").performScrollTo()
        compose.onNodeWithText("問い合わせ先を開く").performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/screens/settings-about.png")
    }

    /** 設定で形を選び、見本で試し、本物が届いたら出て、確認したら閉じる。 */
    @Test
    fun alertShapeIsChosenTriedAndAcknowledged() {
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        openControls()
        compose.onNodeWithText("設定").performClick()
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
}
