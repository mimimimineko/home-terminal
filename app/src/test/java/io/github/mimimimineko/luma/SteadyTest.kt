package io.github.mimimimineko.luma

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.ItemScope
import io.github.mimimimineko.luma.ui.item.LocalClock
import io.github.mimimimineko.luma.ui.theme.Fonts
import io.github.mimimimineko.luma.ui.theme.Look
import io.github.mimimimineko.luma.ui.theme.Tone
import java.time.Clock
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 表示が変わるたびに、文字の大きさや位置が揺れないか。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class SteadyTest {
    @get:Rule
    val compose = createComposeRule()

    private fun SemanticsNode.layout(): TextLayoutResult = mutableListOf<TextLayoutResult>().also { config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()

    /** [data] を順に見せ、出た文字の高さと、最後の文字の位置を集める。 */
    private fun sizes(item: Item, family: FontFamily, data: List<BoardData>, pick: Regex, settle: Long = 50): List<Pair<Float, Float>> {
        var shown by mutableStateOf(data.first())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalClock provides Clock.fixed(shown.now.toInstant(), shown.now.zone)) {
                val tone = Tone(Color.White, Color.Black)
                Box(Modifier.size((item.w * 103).dp, (item.h * 97).dp)) {
                    ItemKinds.of(item.kind)!!.view(item.view).content(ItemScope(shown, item, Look(Color.White, listOf(tone), family, family, 0f), tone, 97.dp))
                }
            }
        }
        return data.map { d ->
            shown = d
            compose.mainClock.advanceTimeBy(settle)
            val node = compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
                .single { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { pick.matches(it.text) } == true }
            node.layout().let { it.getLineBottom(0) - it.getLineTop(0) to it.getHorizontalPosition(it.layoutInput.text.length - 1, true) }
        }
    }

    private fun times(start: ZonedDateTime, count: Int, step: Long) = (0 until count).map { Samples.data().copy(now = start.plusSeconds(it * step)) }

    private val noon = Samples.data().now.withHour(12).withMinute(0).withSecond(0)

    private fun secondsAreSteady(family: FontFamily) {
        val all = sizes(Item("c", "clock", 0, 0, 7, 3, "seconds"), family, times(noon, 60, 1), Regex("""\d+:\d\d:\d\d"""))
        assertEquals("大きさは1通り", 1, all.map { it.first }.distinct().size)
        assertTrue("最後の数字の位置も変わらない: ${all.map { it.second }.distinct()}", all.maxOf { it.second } - all.minOf { it.second } < 1f)
    }

    @Test fun secondsInMaru() = secondsAreSteady(Fonts.maru)
    @Test fun secondsInMincho() = secondsAreSteady(Fonts.mincho)
    @Test fun secondsInBarlow() = secondsAreSteady(Fonts.barlow)

    @Test
    fun theClockKeepsItsSizeAllDay() {
        val all = sizes(Item("c", "clock", 0, 0, 7, 3, "digits"), Fonts.maru, times(noon.withHour(0), 48, 1817), Regex("""\d+:\d\d"""))
        assertEquals("9時台と10時台でも同じ", 1, all.map { it.first }.distinct().size)
    }

    @Test
    fun theTemperatureKeepsItsSize() {
        val data = listOf(-3.0, 1.0, 9.0, 11.0, 28.0).map { t -> Samples.data().let { it.copy(weather = it.weather.copy(value = it.weather.value!!.copy(temperature = t))) } }
        assertEquals(1, sizes(Item("w", "weather", 0, 0, 4, 2, "now"), Fonts.maru, data, Regex("""-?\d+°""")).map { it.first }.distinct().size)
    }

    /** 1路線ずつ見せるとき、名前の長さが違っても同じ大きさ。 */
    @Test
    fun linesShownInTurnShareOneSize() {
        val lines = listOf("三田線", "日暮里・舎人ライナー", "東京さくらトラム（都電荒川線）").map { TrainLine(it, it, "Toei") }
        val data = (0 until 3).map { i -> Samples.data().let { it.copy(now = noon.plusSeconds(i * 10L), settings = it.settings.copy(trains = lines)) } }
        // 切り替わる動きが終わってから比べる。
        val each = sizes(Item("t", "train", 0, 0, 5, 2, "one"), Fonts.maru, data, Regex(lines.joinToString("|") { Regex.escape(it.name) }), settle = 2_500)
        assertEquals("3つとも別の路線が出ている", 3, each.map { it.second }.distinct().size)
        assertEquals(1, each.map { it.first }.distinct().size)
    }
}
