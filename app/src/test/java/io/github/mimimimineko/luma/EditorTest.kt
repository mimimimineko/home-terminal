package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.ConfigSerializer
import io.github.mimimimineko.luma.data.sign
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.ui.edit.EditorState
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.motion.Passage
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorTest {
    private val saved = mutableListOf<Board>()
    private val state = EditorState(Board(), "day", "day-3") { saved += it }

    @Test
    fun undoAndRedoRestoreTheBoardAndSaveEachTime() {
        val before = state.board
        state.selectedId = state.screen.items.first().id
        state.remove()
        val after = state.board
        assertNotEquals(before, after)
        state.undo()
        assertEquals(before, state.board)
        state.redo()
        assertEquals(after, state.board)
        assertEquals(listOf(after, before, after), saved)
    }

    @Test
    fun addingToAFullScreenExplainsAndChangesNothing() {
        val before = state.board
        state.add(ItemKinds.of("text")!!)
        assertEquals(before, state.board)
        assertTrue(state.message.isNotEmpty())
        state.addScreen(copyCurrent = false)
        state.add(ItemKinds.of("text")!!)
        assertEquals("text", state.selected?.kind)
        assertTrue(state.message.isEmpty())
    }

    @Test
    fun screensCanBeReordered() {
        fun order() = state.scene.screens.map { it.id }
        assertFalse("最後の画面はそれより後ろへ行けない", state.canMoveScreen(1))
        state.moveScreen(-1)
        assertEquals(listOf("day-1", "day-3", "day-2"), order())
        assertEquals("動かした画面を開いたまま", "day-3", state.screen.id)
        state.moveScreen(-1)
        state.moveScreen(-1)
        assertEquals(listOf("day-3", "day-1", "day-2"), order())
        state.undo()
        assertEquals(listOf("day-1", "day-3", "day-2"), order())
    }

    @Test
    fun rehearsalStartsFromTheScreenBefore() {
        state.rehearse()
        assertEquals("day-2" to "day-3", state.rehearsal!!.let { it.from.id to it.to.id })
        state.openScene("night")
        state.rehearse()
        assertEquals("1枚だけなら前の時間帯から", "day-3" to "night-1", state.rehearsal!!.let { it.from.id to it.to.id })
    }

    @Test
    fun aFrameCanTurnThroughSeveralItems() {
        val item = state.screen.items.first { it.kind == "weekly" }
        state.selectedId = item.id
        state.addFace(ItemKinds.of("sun")!!)
        state.addFace(ItemKinds.of("text")!!)
        state.changeFace { it.copy(options = mapOf("text" to "おかえり")) }
        assertEquals(listOf("weekly", "sun", "text"), state.selected!!.faces.map { it.kind })
        assertEquals("おかえり", state.selected!!.more.last().options["text"])
        assertEquals("枠の場所はそのまま", item.copy(more = emptyList()), state.selected!!.copy(more = emptyList(), view = item.view))
        state.selectedFace = 0
        state.removeFace()
        assertEquals("1つ目を外すと次が繰り上がる", "sun", state.selected!!.kind)
        state.removeFace()
        state.removeFace()
        assertEquals("最後の1つは残る", listOf("text"), state.selected!!.faces.map { it.kind })
    }

    @Test
    fun sharedItemsArePairedOnce() {
        fun item(id: String, kind: String, options: Map<String, String> = emptyMap()) = Item(id, kind, 0, 0, 2, 2, options = options)
        val from = listOf(item("a", "clock"), item("b", "world", mapOf("zone" to "Asia/Seoul")), item("c", "clock"), item("d", "text"))
        val to = listOf(item("x", "world", mapOf("zone" to "Europe/Paris")), item("y", "clock"), item("z", "sun"))
        assertEquals("都市の違う世界時計は別のもの", mapOf("a" to "y"), Passage.pair(from, to))
    }

    @Test
    fun undoingANewScreenStillShowsAnExistingOne() {
        state.addScreen(copyCurrent = true)
        state.undo()
        assertTrue(state.screen in state.scene.screens)
    }

    @Test
    fun secondScreenMakesASingleSceneRotate() {
        state.openScene("night")
        state.removeScreen()
        assertEquals("最後の1枚は残す", 1, state.scene.screens.size)
        state.addScreen(copyCurrent = false)
        assertTrue(state.scene.screens.all { it.staySeconds > 0 })
    }

    @Test
    fun configSurvivesSavingAndUnknownFields() = runTest {
        val config = LumaConfig(board = state.board.copy(theme = "white"))
        val out = ByteArrayOutputStream()
        ConfigSerializer.writeTo(config, out)
        assertEquals(config, ConfigSerializer.readFrom(out.toByteArray().inputStream()))
        val newer = """{"future":1,"board":{"theme":"black"}}"""
        assertEquals("black", ConfigSerializer.readFrom(newer.byteInputStream()).board.theme)
    }

    @Test
    fun automaticMotionNeverRepeats() {
        var last = Motions.pick("auto", null)
        repeat(200) {
            val next = Motions.pick("auto", last)
            assertFalse(next == last)
            last = next
        }
        assertEquals("flip", Motions.pick("flip", null).id)
    }

    @Test
    fun whenTheDayIsNotSplitOnlyTheUsedLayoutIsOpen() {
        state.change(state.board.copy(allDay = "night"))
        assertEquals("night", state.scene.id)
        state.undo()
        assertTrue(state.board.split)
        assertEquals("day", EditorState(Board(allDay = "day"), "morning", "") {}.scene.id)
    }

    /** 0.5.0 までの保存データ。時間帯で分けたまま、配置も路線も変わらない。 */
    @Test
    fun olderSettingsKeepTheirLayoutsAndLines() = runTest {
        val old = """{"board":{"theme":"white","scenes":[{"id":"day","label":"昼","startMinute":540,"screens":[{"id":"s","items":[{"id":"a","kind":"train","x":1,"y":1,"w":5,"h":2}]}]}]},
            "settings":{"trains":[{"id":"odpt.Railway:Toei.Mita","name":"三田線","operator":"Toei"}]}}"""
        val config = ConfigSerializer.readFrom(old.byteInputStream())
        assertTrue(config.board.split)
        assertEquals(Item("a", "train", 1, 1, 5, 2), config.board.scenes.single().screens.single().items.single())
        assertEquals(listOf("三田線"), config.trainLines.map { it.name })
        assertEquals("I", config.settings.trains.single().sign)
        assertFalse("初めて入れたときは分けない", LumaConfig().board.split)
    }
}
