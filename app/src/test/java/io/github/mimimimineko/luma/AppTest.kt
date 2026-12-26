package io.github.mimimimineko.luma

import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.mimimimineko.luma.model.Board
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
    fun draggingAnItemMovesItAndIsSaved() {
        openControls()
        compose.onNodeWithText("配置を変える").performClick()
        val before = app.config.value!!.board
        compose.onNodeWithContentDescription("日付").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(width / 12f, height / 10f)) }
            up()
        }
        compose.onNodeWithText("元に戻す").performClick()
        compose.onNodeWithText("やり直す").performClick()
        compose.waitUntil(5_000) { app.config.value!!.board != before }
        val date = { b: Board -> b.scenes.flatMap { it.screens }.flatMap { it.items }.filter { it.kind == "date" } }
        assertNotEquals(date(before), date(app.config.value!!.board))
    }
}
