package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.ConfigSerializer
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOptions
import io.github.mimimimineko.luma.data.sign
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Templates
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
    fun templatesReplaceOrAddWithoutLosingTheRest() {
        val set = Templates.all.first { it.screens.size == 3 }
        val before = state.scene.screens
        state.addTemplate(set.screens)
        assertEquals("いまの画面のうしろに入る", before.map { it.id }, state.scene.screens.map { it.id }.take(3))
        assertEquals(6, state.scene.screens.size)
        assertEquals("足した1枚目を開く", state.scene.screens[3].id, state.screen.id)
        state.undo()
        assertEquals(before, state.scene.screens)
        state.openScreen("day-3")
        val stay = state.screen.staySeconds
        state.useTemplate(Templates.all.first().screens.single())
        assertEquals("day-3" to stay, state.screen.let { it.id to it.staySeconds })
        state.replaceAll(set.screens)
        assertEquals(3, state.scene.screens.size)
        val ids = state.scene.screens.flatMap { s -> listOf(s.id) + s.items.map { it.id } }
        assertEquals("同じ番号が重ならない", ids.size, ids.toSet().size)
        assertEquals("ほかの時間帯はそのまま", Board().scenes.filter { it.id != "day" }, state.board.scenes.filter { it.id != "day" })
    }

    /** 空いているところを押してから足すと、そのマスを含む場所に入る。埋まっているマスには印が出ない。 */
    @Test
    fun anItemGoesWhereTheScreenWasPressed() {
        state.useTemplate(Screen("x", listOf(Item("a", "clock", 0, 0, 12, 4))))
        state.pickSpot(3, 2)
        assertEquals(null, state.room)
        state.pickSpot(10, 6)
        state.add(ItemKinds.of("weather")!!)
        val added = state.selected!!
        assertEquals("weather", added.kind)
        assertTrue("$added", 10 in added.x until added.right && 6 in added.y until added.bottom && added.w == 4)
        assertEquals(null, state.spot)
    }

    /** 路線の数に合わせたひな形には、いま使っている駅とリストの路線が入り、足りない分は見本の駅と路線になる。 */
    @Test
    fun templatesForSeveralLinesTakeTheLinesInUse() {
        val own = StationPick("odpt.Station:Keikyu.Main.X", "京急の駅", TrainLine("odpt.Railway:Keikyu.Main", "京急線", "Keikyu"))
        val lines = listOf(TrainLine.MITA, own.line)
        val used = Board().updateScreen("day", "day-1") { it.copy(items = listOf(Item("s", "station", 0, 0, 6, 3, options = mapOf(StationOptions.STATION to StationOptions.write(own))))) }
        val state = EditorState(used, "day", "day-3", lines, listOf("cpu", "disk")) {}
        fun names(name: String): List<String> {
            state.useTemplate(Templates.all.first { it.name == name }.screens.single())
            return state.screen.items.sortedWith(compareBy({ it.y }, { it.x })).mapNotNull { i ->
                when {
                    "place" in i.options -> "印が残っている"
                    i.kind == "station" -> StationOptions.station(i.options).name
                    i.kind == "train" -> TrainOptions.lines(i.options)?.single()?.name
                    i.kind == "metric" -> i.options.getValue("metric")
                    else -> null
                }
            }
        }
        assertEquals(listOf("三田線", "京急線", "大江戸線", "新宿線"), names("4路線用の運行状況"))
        assertEquals(listOf("京急の駅"), names("1路線用の発車標"))
        assertEquals(listOf("京急の駅", "大森", "新橋", "三田"), names("4路線用の発車標"))
        assertEquals(listOf("京急の駅", "大森"), names("2路線用の発車標"))
        assertEquals(listOf("cpu", "disk", "", ""), names("値を4つ並べて"))
    }

    @Test
    fun frameTemplatesKeepThePlaceOfTheChosenFrame() {
        val item = state.screen.items.first { it.kind == "weekly" }
        state.selectedId = item.id
        val frame = Templates.frames.first()
        state.fill(frame)
        assertEquals(frame.faces, state.selected!!.faces)
        assertEquals(listOf(item.x, item.y, item.w, item.h), state.selected!!.let { listOf(it.x, it.y, it.w, it.h) })
        state.moveFace(1)
        assertEquals(frame.faces[0], state.selected!!.faces[1])
        assertEquals(1, state.selectedFace)
        state.selectedId = null
        state.setOption(item.id, 0, "step", "1")
        assertEquals("選び直したあとに届いた文字も、元の枠に入る", "1", state.screen.items.first { it.id == item.id }.faces[0].options["step"])
        state.addScreen(copyCurrent = false)
        state.add(frame)
        assertEquals(frame.faces, state.selected!!.faces)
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
