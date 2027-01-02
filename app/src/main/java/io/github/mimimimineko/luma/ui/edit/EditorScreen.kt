package io.github.mimimimineko.luma.ui.edit

import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.Canvas as Drawing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.mimimimineko.luma.data.LineFinder
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.ShowWhen
import io.github.mimimimineko.luma.model.Template
import io.github.mimimimineko.luma.ui.ScreenView
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.LocalStill
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.motion.MotionHost
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.settings.SettingsPage
import io.github.mimimimineko.luma.ui.theme.LumaTheme
import io.github.mimimimineko.luma.ui.theme.Themes
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val accent = Color(0xFF1A659C)

/**
 * 配置画面。左に実物どおりの画面と、切り替わる順の画面一覧。右に、いま選んでいるものの設定。
 * 何も選んでいなければ「項目を足す」「この画面」「全体」、枠を選ぶと「見せ方」「枠」「順に見せる」になる。
 */
@Composable
fun EditorScreen(
    board: Board,
    data: BoardData,
    sceneId: String,
    screenId: String,
    onChange: (Board) -> Unit,
    onClose: () -> Unit,
    finder: LineFinder = LineFinder(),
    /** 設定のページを開く。戻ったときに続けられるよう、いま開いている時間帯と画面を渡す。 */
    onSettings: (page: SettingsPage, sceneId: String, screenId: String) -> Unit = { _, _, _ -> },
) {
    val change by rememberUpdatedState(onChange)
    val state = remember { EditorState(board, sceneId, screenId, data.settings.trains, data.settings.metrics.map { it.id }) { change(it) } }
    var gallery by remember { mutableStateOf<GalleryUse?>(null) }
    var tab by remember { mutableStateOf(BoardTab.ADD) }
    val scope = rememberCoroutineScope()
    // 枠の中身が入れ替わる動きの試し見。次の項目へ移り、少しして戻る。
    var peek by remember { mutableStateOf<Int?>(null) }
    var peeking by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(state.selectedId, state.selectedFace) {
        peeking?.cancel()
        peek = null
    }
    val tryTurn: () -> Unit = {
        val count = state.selected?.faces?.size ?: 1
        peeking?.cancel()
        peeking = scope.launch {
            peek = ((peek ?: state.selectedFace) + 1) % count
            delay(TURN_PREVIEW_MILLIS)
            peek = null
        }
    }
    val open = { page: SettingsPage -> onSettings(page, state.sceneId, state.screen.id) }
    val toAdd = {
        state.selectedId = null
        tab = BoardTab.ADD
    }
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // 横長なら、いま使っている端末と同じ形で見せる。
            val ratio = (maxWidth / maxHeight).let { if (it > 1f) it.coerceIn(1.3f, 2.2f) else 1.6f }
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth > 700.dp
                    val side = if (maxWidth > 1100.dp) 380.dp else 320.dp
                    gallery?.let { use -> Gallery(state, wide, use) { gallery = null } } ?: Column(Modifier.fillMaxSize().padding(if (wide) 16.dp else 12.dp), Arrangement.spacedBy(12.dp)) {
                        TopBar(state, wide, { gallery = GalleryUse.REPLACE }, onClose)
                        if (wide) Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(10.dp)) {
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                                    val width = minOf(maxWidth, maxHeight * ratio)
                                    CompositionLocalProvider(LocalStill provides true) { Canvas(state, data, peek, Modifier.size(width, width / ratio), { gallery = GalleryUse.REPLACE }, toAdd) }
                                }
                                Message(state)
                                Filmstrip(state, data, 128.dp) { gallery = GalleryUse.ADD }
                            }
                            Column(Modifier.width(side).fillMaxHeight(), Arrangement.spacedBy(10.dp)) {
                                SidePanel(state, data, tab, { tab = it }, tryTurn, finder, { gallery = GalleryUse.REPLACE }, open)
                            }
                        } else {
                            CompositionLocalProvider(LocalStill provides true) { Canvas(state, data, peek, Modifier.fillMaxWidth().aspectRatio(ratio), { gallery = GalleryUse.REPLACE }, toAdd) }
                            Message(state)
                            Filmstrip(state, data, 84.dp) { gallery = GalleryUse.ADD }
                            Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                                SidePanel(state, data, tab, { tab = it }, tryTurn, finder, { gallery = GalleryUse.REPLACE }, open)
                            }
                        }
                    }
                }
                Carried(state)
            }
        }
    }
}

/** 上の段。時間帯で分けているときだけ、どの時間帯を直しているかを選ぶ札が出る。 */
@Composable
private fun TopBar(state: EditorState, wide: Boolean, onTemplates: () -> Unit, onClose: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val scenes = @Composable { if (state.board.split) for (scene in state.board.scenes) Chip(scene.label, scene.id == state.sceneId) { state.openScene(scene.id) } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (wide) {
            Text("配置", style = MaterialTheme.typography.headlineSmall)
            scenes()
        }
        Spacer(Modifier.weight(1f))
        if (wide) OutlinedButton(onTemplates) { Text("ひな形") }
        OutlinedButton(state::undo, enabled = state.canUndo) { Text("元に戻す") }
        OutlinedButton(state::redo, enabled = state.canRedo) { Text("やり直す") }
        Button(onClose) { Text("完了") }
    }
    if (!wide && state.board.split) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { scenes() }
}

@Composable
private fun Message(state: EditorState) {
    if (state.message.isNotEmpty()) Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
}

/** 切り替わる順に並べた画面の縮小見本。長く押して横へ引くと、順番が変わる。 */
@Composable
private fun Filmstrip(state: EditorState, data: BoardData, width: Dp, onAdd: () -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(GAP), Alignment.CenterVertically) {
    val theme = Themes.of(state.board.theme)
    val colors = MaterialTheme.colorScheme
    state.scene.screens.forEachIndexed { i, s ->
        key(s.id) {
            val open = s.id == state.screen.id
            var pulled by remember { mutableFloatStateOf(0f) }
            Column(
                Modifier.zIndex(if (pulled != 0f) 1f else 0f).graphicsLayer { translationX = pulled }.width(width)
                    .semantics { selected = open }.clickable { state.openScreen(s.id) }.pullToReorder(s.id, state) { pulled = it },
                Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
            ) {
                Box(Modifier.border(3.dp, if (open) accent else Color.Transparent, MaterialTheme.shapes.medium).padding(4.dp)) { ScreenMini(s, i, theme, data) }
                Text("画面${i + 1}", style = MaterialTheme.typography.bodyMedium, color = if (open) accent else colors.onSurface, maxLines = 1)
            }
        }
    }
    OutlinedButton(onAdd) { Text("＋ 画面を足す") }
}

private val GAP = 8.dp

/** となりの画面の分だけ引いたら、順番を入れ替える。 */
private fun Modifier.pullToReorder(screenId: String, state: EditorState, onPull: (Float) -> Unit) = pointerInput(screenId) {
    var pulled = 0f
    val end = {
        pulled = 0f
        onPull(0f)
    }
    detectDragGesturesAfterLongPress(onDragStart = { state.openScreen(screenId) }, onDragEnd = end, onDragCancel = end) { change, by ->
        change.consume()
        pulled += by.x
        val step = size.width + GAP.toPx()
        if (abs(pulled) >= step * 0.6f) {
            val to = if (pulled > 0) 1 else -1
            if (state.canMoveScreen(to)) {
                state.moveScreen(to)
                pulled -= to * step
            }
        }
        onPull(pulled)
    }
}

/** 実際の表示そのままの上で、つかんで動かし、角を引いて大きさを変える。 */
@Composable
private fun Canvas(state: EditorState, data: BoardData, peek: Int?, modifier: Modifier, onTemplates: () -> Unit, onAdd: () -> Unit) {
    val screen = state.screen
    val theme = Themes.of(state.board.theme)
    var draft by remember(screen.id) { mutableStateOf<Item?>(null) }
    BoxWithConstraints(modifier.onGloballyPositioned { state.canvas = it.boundsInRoot() }.clip(MaterialTheme.shapes.medium)) {
        val cellW = maxWidth / Grid.COLS
        val cellH = maxHeight / Grid.ROWS
        val index = state.scene.screens.indexOfFirst { it.id == screen.id }
        // 条件つきの項目も、編集中は常に見えるようにする。
        val visible = screen.items.map { it.copy(showWhen = ShowWhen.ALWAYS) }
        ScreenView(visible, theme, moodOf(screen, index, data), data, edge = 0.dp, faceOf = { if (it.id == state.selectedId) peek ?: state.selectedFace else null })

        // 項目のないところを押すと、選ぶのをやめる。
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { state.selectedId = null } })

        val landing = state.landing
        if (draft != null || state.carry != null) Drawing(Modifier.fillMaxSize()) {
            for (i in 1 until Grid.COLS) drawLine(accent.copy(alpha = 0.4f), Offset(size.width * i / Grid.COLS, 0f), Offset(size.width * i / Grid.COLS, size.height))
            for (i in 1 until Grid.ROWS) drawLine(accent.copy(alpha = 0.4f), Offset(0f, size.height * i / Grid.ROWS), Offset(size.width, size.height * i / Grid.ROWS))
        }

        for (item in screen.items) {
            val isSelected = item.id == state.selectedId
            val name = (ItemKinds.of(item.kind)?.label ?: item.kind) + if (item.more.isEmpty()) "" else "、ほか${item.more.size}つ"
            val current by rememberUpdatedState(item)
            Box(
                Modifier.offset(cellW * item.x, cellH * item.y).size(cellW * item.w, cellH * item.h)
                    .then(if (isSelected) Modifier.border(3.dp, accent) else Modifier)
                    .semantics {
                        contentDescription = name
                        selected = isSelected
                    }
                    .clickable { state.selectedId = item.id }
                    .pointerInput(item.id) {
                        gridDrag(
                            onStart = { state.selectedId = current.id },
                            onMove = { dx, dy ->
                                draft = Grid.clamp(current.copy(x = current.x + (dx / cellW.toPx()).roundToInt(), y = current.y + (dy / cellH.toPx()).roundToInt()))
                            },
                            onEnd = { draft = null },
                            onDrop = { draft?.let(state::put) },
                        )
                    },
            )
        }

        (draft ?: landing)?.let { Box(Modifier.offset(cellW * it.x, cellH * it.y).size(cellW * it.w, cellH * it.h).background(accent.copy(alpha = 0.25f)).border(3.dp, accent)) }

        state.selected?.let { item -> if (draft == null || draft?.id == item.id) Handles(item, cellW, cellH, { draft = it }) { draft?.let(state::put) } }

        if (draft == null && state.carry == null && maxWidth > 560.dp) state.selected?.let { item -> Actions(state, item, cellW, cellH) }

        if (screen.items.isEmpty() && state.carry == null) Surface(Modifier.align(Alignment.Center).padding(16.dp), MaterialTheme.shapes.large) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                Text("この画面には、まだ何もありません", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onTemplates) { Text("ひな形から選ぶ") }
                    OutlinedButton(onAdd) { Text("項目を足す") }
                }
            }
        }

        state.rehearsal?.let { key(it.number) { Stage(it, state, theme, data) } }
    }
}

/** 選んだ枠のそばに出す操作。枠の下、上、中の順に、入るところへ出す。 */
@Composable
private fun BoxWithConstraintsScope.Actions(state: EditorState, item: Item, cellW: Dp, cellH: Dp) {
    val tall = 44.dp
    val gap = HANDLE / 2
    val below = cellH * item.bottom + gap
    val above = cellH * item.y - gap - tall
    val y = if (below + tall <= maxHeight) below else if (above >= 0.dp) above else cellH * item.y + gap
    val middle = cellW * item.x + cellW * item.w / 2
    val room = maxWidth
    Row(
        Modifier.layout { measurable, limits ->
            val bar = measurable.measure(limits.copy(minWidth = 0, minHeight = 0))
            val x = (middle.roundToPx() - bar.width / 2).coerceIn(0, (room.roundToPx() - bar.width).coerceAtLeast(0))
            layout(bar.width, bar.height) { bar.place(x, y.roundToPx()) }
        }.height(tall).shadow(6.dp, CircleShape).background(MaterialTheme.colorScheme.primary, CircleShape).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemActions(state, item) { label, onClick -> TextButton(onClick, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)) { Text(label) } }
    }
}

/** 一覧からつかんだ項目。指の下に、置いたときの大きさで出す。 */
@Composable
private fun Carried(state: EditorState) {
    val carry = state.carry ?: return
    val density = LocalDensity.current
    val w = with(density) { (state.canvas.width / Grid.COLS * carry.item.w).toDp() }
    val h = with(density) { (state.canvas.height / Grid.ROWS * carry.item.h).toDp() }
    var root by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInRoot() }) {
        Box(
            Modifier.offset { IntOffset((carry.at.x - root.x - w.toPx() / 2).roundToInt(), (carry.at.y - root.y - h.toPx() / 2).roundToInt()) }.size(w, h)
                .shadow(8.dp, MaterialTheme.shapes.medium).background(Color.White.copy(alpha = 0.92f), MaterialTheme.shapes.medium).border(2.dp, accent, MaterialTheme.shapes.medium).padding(8.dp),
            Alignment.Center,
        ) { Text(carry.label, style = MaterialTheme.typography.titleMedium, maxLines = 2) }
    }
}

/** 四つの角と、場所があれば四つの辺にも出す、大きさを変えるつまみ。 */
@Composable
private fun BoxWithConstraintsScope.Handles(item: Item, cellW: Dp, cellH: Dp, onDraft: (Item?) -> Unit, onDrop: () -> Unit) {
    val current by rememberUpdatedState(item)
    val dropped by rememberUpdatedState(onDrop)
    val w = cellW * item.w
    val h = cellH * item.h
    // 低い枠や狭い枠では、つまみどうしが重ならない大きさにする。
    val handle = minOf(HANDLE, w * 0.45f, h * 0.95f).coerceAtLeast(24.dp)
    for (sideY in -1..1) for (sideX in -1..1) {
        if (sideX == 0 && sideY == 0) continue
        if (sideX == 0 && w < handle * 3.2f || sideY == 0 && h < handle * 3.2f) continue
        val wantX = cellW * item.x + w * ((sideX + 1) / 2f) - handle / 2
        val wantY = cellH * item.y + h * ((sideY + 1) / 2f) - handle / 2
        // 画面の端では、触れるところを内側に収め、印だけを端に寄せる。
        val x = wantX.coerceIn(0.dp, maxWidth - handle)
        val y = wantY.coerceIn(0.dp, maxHeight - handle)
        key(sideX, sideY) {
            Box(
                Modifier.offset(x, y).size(handle)
                    .semantics { contentDescription = listOf("左", "", "右")[sideX + 1] + listOf("上", "", "下")[sideY + 1] + "へ大きさを変える" }
                    .pointerInput(item.id, cellW, cellH) {
                        gridDrag(
                            onMove = { dx, dy -> onDraft(Grid.stretch(current, sideX, sideY, (dx / cellW.toPx()).roundToInt(), (dy / cellH.toPx()).roundToInt())) },
                            onEnd = { onDraft(null) },
                            onDrop = { dropped() },
                        )
                    },
                Alignment.Center,
            ) {
                val mark = if (sideX != 0 && sideY != 0) DpSize(20.dp, 20.dp) else if (sideX == 0) DpSize(30.dp, 12.dp) else DpSize(12.dp, 30.dp)
                val roomX = (handle - mark.width).coerceAtLeast(0.dp) / 2
                val roomY = (handle - mark.height).coerceAtLeast(0.dp) / 2
                Box(Modifier.offset((wantX - x).coerceIn(-roomX, roomX), (wantY - y).coerceIn(-roomY, roomY)).size(mark).background(Color.White, CircleShape).border(4.dp, accent, CircleShape))
            }
        }
    }
}

private val HANDLE = 44.dp

/** 編集中の画面の上に重ねて、切り替わるところだけを見せる。 */
@Composable
private fun Stage(rehearsal: Rehearsal, state: EditorState, theme: LumaTheme, data: BoardData) {
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(BEFORE_MILLIS)
        arrived = true
        delay(AFTER_MILLIS)
        state.endRehearsal()
    }
    MotionHost(arrived, rehearsal.to.motion, Modifier.fillMaxSize().semantics { contentDescription = "動きの試し見" }) { after ->
        val screen = if (after) rehearsal.to else rehearsal.from
        ScreenView(screen.items, theme, moodOf(screen, state.scene.screens.indexOfFirst { it.id == screen.id }.coerceAtLeast(0), data), data, edge = 0.dp)
    }
}

private const val BEFORE_MILLIS = 400L

/** いちばん長い動きが終わって、少し見られるまで。 */
private const val AFTER_MILLIS = 1_700L

/** 指に触れてから離すまでの移動量を渡す。少し動くまでは、押しただけとして扱う。 */
private suspend fun PointerInputScope.gridDrag(
    onStart: () -> Unit = {},
    onMove: (Float, Float) -> Unit,
    onDrop: () -> Unit,
    onEnd: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    var total = Offset.Zero
    var moving = false
    val finished = drag(down.id) { change ->
        total = change.position - down.position
        if (!moving && total.getDistance() > viewConfiguration.touchSlop) {
            moving = true
            onStart()
        }
        if (moving) {
            change.consume()
            onMove(total.x, total.y)
        }
    }
    if (finished && moving) onDrop()
    onEnd()
}

private const val TURN_PREVIEW_MILLIS = 2_000L
