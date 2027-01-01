package io.github.mimimimineko.luma.ui.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Face
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.ui.item.ItemKind
import io.github.mimimimineko.luma.ui.item.ItemKinds
import java.util.UUID

/** [number] は、続けて試したときに最初からやり直すための番号。 */
data class Rehearsal(val from: Screen, val to: Screen, val number: Int)

/** 配置画面の操作。変えるたびに保存し、元に戻せるように前の状態を覚えておく。 */
class EditorState(board: Board, sceneId: String, screenId: String, private val onChange: (Board) -> Unit) {
    var board by mutableStateOf(board)
        private set
    var sceneId by mutableStateOf(board.scenesInUse.let { all -> all.firstOrNull { it.id == sceneId } ?: all.first() }.id)
        private set
    var screenId by mutableStateOf(screenId)
        private set
    private var selection by mutableStateOf<String?>(null)
    var selectedId: String?
        get() = selection
        set(value) {
            if (value != selection) selectedFace = 0
            selection = value
        }

    /** 選んだ枠の中で、いま編集しているもの。 */
    var selectedFace by mutableStateOf(0)
    var message by mutableStateOf("")
        private set

    private var past by mutableStateOf(emptyList<Board>())
    private var future by mutableStateOf(emptyList<Board>())
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    val scene: Scene get() = board.scenes.first { it.id == sceneId }
    val screen: Screen get() = scene.screens.firstOrNull { it.id == screenId } ?: scene.screens.first()
    val selected: Item? get() = screen.items.firstOrNull { it.id == selectedId }

    fun openScene(id: String) {
        sceneId = id
        screenId = scene.screens.first().id
        selectedId = null
    }

    fun openScreen(id: String) {
        screenId = id
        selectedId = null
    }

    fun undo() {
        val previous = past.lastOrNull() ?: return
        past = past.dropLast(1)
        future = future + board
        show(previous)
    }

    fun redo() {
        val next = future.lastOrNull() ?: return
        future = future.dropLast(1)
        past = past + board
        show(next)
    }

    private fun show(next: Board) {
        board = next
        // 時間帯で分けないときは、使っていない時間帯を開いたままにしない。
        if (scene !in next.scenesInUse) openScene(next.scenesInUse.first().id)
        if (selectedFace !in (selected?.faces?.indices ?: 0..0)) selectedFace = 0
        message = ""
        onChange(next)
    }

    fun change(next: Board) {
        if (next == board) return
        past = (past + board).takeLast(50)
        future = emptyList()
        show(next)
    }

    fun changeScreen(change: (Screen) -> Screen) = change(board.updateScreen(sceneId, screen.id, change))

    fun changeSelected(change: (Item) -> Item) {
        val id = selectedId ?: return
        changeScreen { s -> s.copy(items = s.items.map { if (it.id == id) change(it) else it }) }
    }

    fun changeFace(change: (Face) -> Face) = changeSelected { item ->
        item.withFaces(item.faces.mapIndexed { i, face -> if (i == selectedFace) change(face) else face })
    }

    /** 選んだ枠に、順に見せる項目を足す。 */
    fun addFace(kind: ItemKind) {
        val item = selected ?: return
        changeSelected { it.withFaces(it.faces + Face(kind.id, kind.views.first().id)) }
        selectedFace = item.faces.size
    }

    fun removeFace() {
        val faces = selected?.faces ?: return
        if (faces.size <= 1) return
        val gone = selectedFace
        changeSelected { it.withFaces(faces.filterIndexed { i, _ -> i != gone }) }
        selectedFace = 0
    }

    private fun arrange(items: List<Item>?) {
        if (items == null) message = "空きがありません。項目を小さくするか、画面を追加してください" else changeScreen { it.copy(items = items) }
    }

    /** 動かした、または大きさを変えた項目を置く。重なった項目はよける。 */
    fun put(item: Item) = arrange(Grid.put(screen.items, item))

    fun add(kind: ItemKind) {
        val item = ItemKinds.create(kind, newId())
        val items = Grid.add(screen.items, item)
        arrange(items)
        if (items != null) selectedId = item.id
    }

    fun duplicate() {
        val copy = selected?.copy(id = newId()) ?: return
        val items = Grid.add(screen.items, copy)
        arrange(items)
        if (items != null) selectedId = copy.id
    }

    fun remove() {
        val id = selectedId ?: return
        changeScreen { s -> s.copy(items = s.items.filter { it.id != id }) }
        selectedId = null
    }

    fun useTemplate(items: List<Item>) {
        selectedId = null
        changeScreen { s -> s.copy(items = items.map { it.copy(id = newId()) }) }
    }

    fun addScreen(copyCurrent: Boolean) {
        val source = screen
        val next = if (copyCurrent) source.copy(id = newId(), items = source.items.map { it.copy(id = newId()) })
        else Screen(newId(), emptyList(), ground = source.ground, staySeconds = 60)
        change(
            board.updateScene(sceneId) { s ->
                val at = s.screens.indexOfFirst { it.id == source.id } + 1
                // 1枚だけだった画面は「切り替えない」になっていることがあるので、増やしたら回るようにする。
                val before = s.screens.map { if (it.staySeconds == 0) it.copy(staySeconds = 60) else it }
                s.copy(screens = before.take(at) + next.copy(staySeconds = next.staySeconds.coerceAtLeast(30)) + before.drop(at))
            },
        )
        openScreen(next.id)
    }

    fun canMoveScreen(by: Int) = scene.screens.indexOf(screen) + by in scene.screens.indices

    /** いま開いている画面を、出てくる順番の中で前後に動かす。 */
    fun moveScreen(by: Int) {
        if (!canMoveScreen(by)) return
        val moved = screen
        change(
            board.updateScene(sceneId) { s ->
                val at = s.screens.indexOf(moved)
                s.copy(screens = (s.screens - moved).toMutableList().apply { add(at + by, moved) })
            },
        )
    }

    /** 切り替わる動きの試し見。終わったら null に戻す。 */
    var rehearsal by mutableStateOf<Rehearsal?>(null)
        private set

    /** 1つ前に出る画面から、いまの画面へ切り替わるところを見せる。 */
    fun rehearse() {
        val screens = scene.screens
        val before = if (screens.size > 1) screens[(screens.indexOf(screen) - 1).mod(screens.size)] else {
            val scenes = board.scenesInUse.sortedBy { it.startMinute }
            scenes[(scenes.indexOf(scene) - 1).mod(scenes.size)].screens.last()
        }
        rehearsal = Rehearsal(before, screen, (rehearsal?.number ?: 0) + 1)
    }

    fun endRehearsal() {
        rehearsal = null
    }

    fun removeScreen() {
        if (scene.screens.size <= 1) {
            message = "最後の1枚は消せません"
            return
        }
        val id = screen.id
        change(board.updateScene(sceneId) { s -> s.copy(screens = s.screens.filter { it.id != id }) })
        openScreen(scene.screens.first().id)
    }

    private fun newId() = UUID.randomUUID().toString()
}
