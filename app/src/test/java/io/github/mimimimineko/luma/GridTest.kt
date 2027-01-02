package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Defaults
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.ItemOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridTest {
    private fun item(id: String, x: Int, y: Int, w: Int, h: Int) = Item(id, "text", x, y, w, h)

    private fun assertTidy(items: List<Item>, cols: Int = Grid.COLS, rows: Int = Grid.ROWS) {
        items.forEachIndexed { i, a ->
            assertTrue("$a がはみ出している", a.x >= 0 && a.y >= 0 && a.right <= cols && a.bottom <= rows)
            items.drop(i + 1).forEach { assertTrue("$a と $it が重なっている", !a.overlaps(it)) }
        }
    }

    @Test
    fun movedItemStaysAndOthersStepAside() {
        val items = listOf(item("a", 0, 0, 4, 2), item("b", 4, 0, 4, 2))
        val result = Grid.put(items, items[0].copy(x = 4))!!
        assertEquals(4, result[0].x)
        assertEquals(listOf("a", "b"), result.map { it.id })
        assertEquals("空いた隣へ、同じ大きさのまま移る", 4 to 2, result[1].w to result[1].h)
        assertTidy(result)
    }

    @Test
    fun draggingOutsideIsClamped() {
        val moved = Grid.put(emptyList(), item("a", 11, -3, 4, 2))!!.single()
        assertEquals(8 to 0, moved.x to moved.y)
    }

    @Test
    fun displacedItemShrinksWhenItNoLongerFits() {
        val items = listOf(item("a", 0, 0, 6, 8), item("b", 6, 0, 6, 8))
        val result = Grid.put(items, items[0].copy(w = 8))!!
        assertEquals(4, result[1].w)
        assertTidy(result)
    }

    @Test
    fun fullScreenRefusesInsteadOfOverlapping() {
        val full = listOf(item("a", 0, 0, 12, 8))
        assertNull(Grid.add(full, item("b", 0, 0, 3, 2)))
        assertNull(Grid.put(listOf(item("a", 0, 0, 6, 8), item("b", 6, 0, 6, 8)), item("a", 0, 0, 12, 8)))
    }

    @Test
    fun portraitKeepsEveryItemAndSplitsIntoPages() {
        for (scene in Defaults.scenes) for (screen in scene.screens) {
            val pages = Grid.reflow(screen.items)
            pages.forEach { assertTidy(it, Grid.PORTRAIT_COLS, Grid.PORTRAIT_ROWS) }
            assertEquals(screen.items.map { it.id }.toSet(), pages.flatten().map { it.id }.toSet())
        }
        assertTrue(Grid.reflow(List(20) { item("$it", 0, 0, 12, 4) }).size > 1)
    }

    /** ひな形の一覧は名前で見分けるので、同じ名前を付けない。 */
    @Test
    fun templatesHaveTheirOwnNames() {
        assertEquals(Templates.all.size, Templates.all.map { it.name }.toSet().size)
        assertEquals(Templates.frames.size, Templates.frames.map { it.name }.toSet().size)
        assertTrue(Templates.frames.all { it.group in ItemKinds.categories })
        assertEquals("同じ並びのひな形", Templates.all.size, Templates.all.map { t -> t.screens.map { s -> s.items.map { it.copy(id = "") } } }.toSet().size)
    }

    @Test
    fun builtInScreensAreTidyAndUseKnownItems() {
        val frames = Templates.frames.map { listOf(it.fill(Item("f", "clock", 0, 0, it.w, it.h))) }
        val all = Defaults.scenes.flatMap { it.screens }.map { it.items } + Templates.all.flatMap { it.screens }.map { it.items } + frames
        for (items in all) {
            assertTidy(items)
            for (i in items) {
                val kind = ItemKinds.of(i.kind)
                assertNotNull(i.kind, kind)
                assertTrue(i.toString(), i.view.isEmpty() || kind!!.views.any { it.id == i.view })
                for (f in i.faces) {
                    assertTrue(f.toString(), ItemKinds.of(f.kind)!!.views.let { v -> f.view.isEmpty() || v.any { it.id == f.view } })
                    for (o in ItemKinds.of(f.kind)!!.options.filterIsInstance<ItemOption.Choice>()) f.options[o.key]?.let { v -> assertTrue("$f", o.choices.any { it.first == v }) }
                }
            }
        }
    }

    @Test
    fun everySceneShowsTheWeekAndTheSun() {
        for (scene in Defaults.scenes) {
            val kinds = scene.screens.first().items.map { it.kind }
            assertTrue(scene.label, "weekly" in kinds && "sun" in kinds)
        }
    }

    /** 0.1.0 の夜の画面。保存されていても、触っていなければ新しくなる。 */
    @Test
    fun untouchedScenesFromTheLastVersionAreRenewed() {
        val old = Scene(
            "night", "夜", 20 * 60,
            listOf(
                Screen(
                    "night-1", ground = 5, staySeconds = 0, items = listOf(
                        Item("a", "clock", 0, 0, 12, 6, tone = 5), Item("b", "date", 0, 6, 5, 2, tone = 5),
                        Item("c", "weather", 5, 6, 4, 2, "tomorrow", 5), Item("d", "monitor", 9, 6, 3, 2, tone = 5),
                    ),
                ),
            ),
        )
        val now = Defaults.scenes.last()
        assertEquals(now, Defaults.renew(Board(scenes = listOf(old))).scenes.single())
        val moved = old.copy(screens = old.screens.map { s -> s.copy(items = s.items.map { if (it.kind == "date") it.copy(w = 4) else it }) })
        assertEquals("自分で変えた画面はそのまま", moved, Defaults.renew(Board(scenes = listOf(moved))).scenes.single())
        assertEquals(Board(), Defaults.renew(Board()))
    }

    @Test
    fun sceneChangesAtItsStartAndWrapsPastMidnight() {
        val board = Board()
        assertEquals("night", board.sceneAt(4 * 60 + 59).id)
        assertEquals("morning", board.sceneAt(5 * 60).id)
        assertEquals("day", board.sceneAt(12 * 60).id)
        assertEquals("night", board.sceneAt(23 * 60).id)
    }

    /** 手を加えていない朝の画面は、電車の運行状況が入った新しいものに替わる。 */
    @Test
    fun anUntouchedMorningGetsTheTrains() {
        val old = Defaults.scenes.first().let { s ->
            s.copy(
                screens = s.screens.map { screen ->
                    screen.copy(
                        items = screen.items.filter { it.kind != "train" }.map {
                            when (it.kind) {
                                "sun" -> it.copy(w = 5)
                                "monitor" -> it.copy(x = 5, w = 3)
                                else -> it
                            }
                        },
                    )
                },
            )
        }
        val renewed = Defaults.renew(Board(scenes = listOf(old))).scenes.first()
        assertTrue(renewed.screens.first().items.any { it.kind == "train" })
    }

    /** 手を加えていない昼の画面にも、電車の運行状況が入る。 */
    @Test
    fun anUntouchedDayGetsTheTrains() {
        val old = Defaults.scenes[1].let { s -> s.copy(screens = s.screens.map { screen -> screen.copy(items = screen.items.filter { it.kind != "train" }) }) }
        assertTrue("${Defaults.signature(old)}", Defaults.renew(Board(scenes = listOf(old))).scenes.single().screens.first().items.any { it.kind == "train" })
    }

    @Test
    fun anyEdgeCanBeStretchedAndTheOtherSideStays() {
        val a = item("a", 4, 3, 4, 2)
        assertEquals("左上へ広げる", item("a", 2, 1, 6, 4), Grid.stretch(a, -1, -1, -2, -2))
        assertEquals("右下へ広げる", item("a", 4, 3, 6, 4), Grid.stretch(a, 1, 1, 2, 2))
        assertEquals("左の辺だけ", item("a", 1, 3, 7, 2), Grid.stretch(a, -1, 0, -3, 5))
        assertEquals("画面の外へは出ない", item("a", 0, 0, 8, 5), Grid.stretch(a, -1, -1, -9, -9))
        assertEquals("引きすぎても裏返らず、右下の端は動かない", item("a", 6, 4, 2, 1), Grid.stretch(a, -1, -1, 9, 9))
    }

    @Test
    fun oneLayoutCanBeUsedAllDay() {
        val board = Board(allDay = "morning")
        for (hour in 0..23) assertEquals("morning", board.sceneAt(hour * 60).id)
        assertEquals(listOf("morning"), board.scenesInUse.map { it.id })
        assertEquals("ほかの配置は残る", 3, board.scenes.size)
        assertTrue("なくなった時間帯を指していたら、分けて使う", Board(allDay = "gone").split)
    }

    @Test
    fun aSceneCanBeCopiedOverOthers() {
        val before = Board()
        val after = before.copyScene("morning", setOf("day", "night"))
        fun look(b: Board, id: String) = b.scenes.first { it.id == id }.screens.map { s -> s.items.map { it.copy(id = "") } to s.ground }
        assertEquals(look(before, "morning"), look(after, "day"))
        assertEquals(look(before, "morning"), look(after, "night"))
        assertEquals("元は変わらない", before.scenes.first(), after.scenes.first())
        assertEquals("始まる時刻は変わらない", before.scenes.map { it.startMinute }, after.scenes.map { it.startMinute })
        assertEquals("選んでいない時間帯は変わらない", before.scenes[1], before.copyScene("morning", setOf("night")).scenes[1])
    }
}
