package io.github.mimimimineko.luma.ui.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Face
import io.github.mimimimineko.luma.model.FrameTemplate
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.ui.item.ItemKind
import io.github.mimimimineko.luma.ui.item.ItemKinds
import java.util.UUID
import kotlin.math.roundToInt

/** [number] は、続けて試したときに最初からやり直すための番号。 */
data class Rehearsal(val from: Screen, val to: Screen, val number: Int)

/** 一覧からつかんで運んでいる項目。[at] は、画面全体の中での指の場所。 */
data class Carry(val item: Item, val label: String, val at: Offset)

/** 一覧から項目を選ぶ目的。 */
internal enum class Picking(val title: String) { MORE("順に見せる項目を足す"), OTHER("ほかの項目に替える") }

/** 配置画面で開ける道具。何も開いていなければ、画面だけを大きく見せる。 */
enum class EditorTool(val label: String) { ADD("足す"), TEMPLATE("ひな形"), SCREEN("この画面"), THEME("テーマ"), TIME("時間帯") }

/** 配置画面の開き方。どの画面の、どの枠や道具から始めるか。 */
data class EditorStart(val sceneId: String = "", val screenId: String = "", val itemId: String? = null, val tool: EditorTool? = null) : java.io.Serializable

/** 配置画面の操作。変えるたびに保存し、元に戻せるように前の状態を覚えておく。 */
class EditorState(board: Board, sceneId: String, screenId: String, private val lines: List<TrainLine> = emptyList(), private val metrics: List<String> = emptyList(), private val onChange: (Board) -> Unit) {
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
            if (value != selection) {
                selectedFace = 0
                picking = null
            }
            selection = value
            if (value != null) spot = null
        }

    /** 空いているところを押して選んだマス。次に足す項目は、ここに入る。 */
    var spot by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** 選んだマスのまわりの、項目が入る場所の目安。 */
    val room: Item? get() = spot?.let { (x, y) -> Grid.around(screen.items, Item("spot", "", 0, 0, 3, 2), x, y) }

    fun pickSpot(x: Int, y: Int) {
        spot = (x to y).takeIf { it != spot }
    }

    fun leaveSpot() {
        spot = null
    }

    /** 枠に入れる項目を、一覧から選んでいるあいだの目的。 */
    internal var picking by mutableStateOf<Picking?>(null)

    var carry by mutableStateOf<Carry?>(null)

    /** 編集中の画面が、画面全体の中のどこにあるか。運んできた項目を落とすマスを決めるのに使う。 */
    var canvas by mutableStateOf(Rect.Zero)

    /** 運んでいる項目が入る場所。画面の外にあるときは null。 */
    val landing: Item? get() = carry?.let { c ->
        if (!canvas.contains(c.at)) return@let null
        val w = canvas.width / Grid.COLS
        val h = canvas.height / Grid.ROWS
        Grid.clamp(c.item.copy(x = ((c.at.x - canvas.left) / w - c.item.w / 2f).roundToInt(), y = ((c.at.y - canvas.top) / h - c.item.h / 2f).roundToInt()))
    }

    fun drop() {
        val item = landing
        carry = null
        if (item == null) return
        val items = Grid.put(screen.items, item)
        arrange(items)
        if (items != null) selectedId = item.id
    }

    fun fresh(kind: ItemKind) = ItemKinds.create(kind, newId())
    fun fresh(frame: FrameTemplate) = frame.fill(Item(newId(), frame.faces.first().kind, 0, 0, frame.w, frame.h))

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
        spot = null
    }

    fun openScreen(id: String) {
        screenId = id
        selectedId = null
        spot = null
        message = ""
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

    /** 枠の中身の設定を1つ変える。文字の入力は遅れて届くので、選び直していても元の枠に入れる。 */
    fun setOption(itemId: String, face: Int, key: String, value: String) {
        fun Item.set() = withFaces(faces.mapIndexed { i, f -> if (i == face) f.copy(options = f.options + (key to value)) else f })
        change(board.copy(scenes = board.scenes.map { scene -> scene.copy(screens = scene.screens.map { s -> s.copy(items = s.items.map { if (it.id == itemId) it.set() else it }) }) }))
    }

    /** 選んだ枠に、順に見せる項目を足す。 */
    fun addFace(kind: ItemKind) {
        val item = selected ?: return
        changeSelected { it.withFaces(it.faces + Face(kind.id, kind.views.first().id)) }
        selectedFace = item.faces.size
    }

    /** 順に見せる項目の順番を変える。 */
    fun moveFace(by: Int) {
        val faces = selected?.faces ?: return
        val to = selectedFace + by
        if (to !in faces.indices) return
        changeSelected { it.withFaces(faces.toMutableList().apply { add(to, removeAt(selectedFace)) }) }
        selectedFace = to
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

    fun add(kind: ItemKind) = place(fresh(kind))

    /** 枠のひな形を、空いている場所に足す。 */
    fun add(frame: FrameTemplate) = place(fresh(frame))

    private fun place(item: Item) {
        val items = spot?.let { (x, y) -> Grid.around(screen.items, item, x, y) }?.let { screen.items + it } ?: Grid.add(screen.items, item)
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

    /** 選んだ枠の中身を、場所と大きさはそのままで、ひな形に替える。 */
    fun fill(frame: FrameTemplate) {
        changeSelected(frame::fill)
        selectedFace = 0
    }

    /** いまの画面の並びを、ひな形に替える。出す長さと動きはそのまま残す。 */
    fun useTemplate(template: Screen) {
        selectedId = null
        changeScreen { s -> s.copy(items = template.fresh().items, ground = template.ground) }
    }

    /** ひな形の画面を、いまの画面のうしろに足す。 */
    fun addTemplate(screens: List<Screen>) = insert(screens.map { it.fresh() })

    /** この配置の画面をすべて、ひな形の画面に入れ替える。 */
    fun replaceAll(screens: List<Screen>) {
        val fresh = screens.map { it.fresh() }
        change(board.updateScene(sceneId) { it.copy(screens = fresh) })
        openScreen(fresh.first().id)
    }

    /** 何路線か並べるひな形には、いまの配置で使っている駅と、リストの路線を、値を並べるひな形には登録した値を入れる。 */
    private fun Screen.fresh() = Templates.fitted(this, LumaConfig(board).stations, lines, metrics).let { s -> s.copy(id = newId(), items = s.items.map { it.copy(id = newId()) }) }

    private fun insert(added: List<Screen>) {
        val current = screen.id
        change(
            board.updateScene(sceneId) { s ->
                val at = s.screens.indexOfFirst { it.id == current } + 1
                // 1枚だけだった画面は「切り替えない」になっていることがあるので、増やしたら回るようにする。
                val before = s.screens.map { if (it.staySeconds == 0) it.copy(staySeconds = 60) else it }
                s.copy(screens = before.take(at) + added.map { if (it.staySeconds == 0) it.copy(staySeconds = 60) else it } + before.drop(at))
            },
        )
        openScreen(added.first().id)
    }

    fun addScreen(copyCurrent: Boolean) = insert(listOf(if (copyCurrent) screen.fresh() else Screen(newId(), emptyList(), ground = screen.ground, staySeconds = 60)))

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
