package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.ConfigSerializer
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.ui.edit.EditorState
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.motion.Motions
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
}
