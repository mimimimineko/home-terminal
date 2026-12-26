package io.github.mimimimineko.luma.ui.edit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Defaults
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.ShowWhen
import io.github.mimimimineko.luma.ui.ScreenView
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.ItemOption
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.theme.Themes
import kotlin.math.roundToInt

private val accent = Color(0xFF1A659C)

@Composable
fun EditorScreen(board: Board, data: BoardData, sceneId: String, screenId: String, onChange: (Board) -> Unit, onClose: () -> Unit) {
    val change by rememberUpdatedState(onChange)
    val state = remember { EditorState(board, sceneId, screenId) { change(it) } }
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth > 700.dp
            if (wide) Row(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    Header(state, onClose)
                    Preview(state, data)
                    Screens(state)
                    Palette(state)
                }
                Column(Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) { Inspector(state, data) }
            } else Column(Modifier.fillMaxSize().padding(12.dp), Arrangement.spacedBy(12.dp)) {
                Header(state, onClose)
                Preview(state, data)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                    Screens(state)
                    Inspector(state, data)
                    Palette(state)
                }
            }
        }
    }
}

@Composable
private fun Header(state: EditorState, onClose: () -> Unit) = FlowRow(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.Center,
) {
    for (scene in state.board.scenes) Chip(scene.label, scene.id == state.sceneId) { state.openScene(scene.id) }
    OutlinedButton(state::undo, enabled = state.canUndo) { Text("元に戻す") }
    OutlinedButton(state::redo, enabled = state.canRedo) { Text("やり直す") }
    Button(onClose) { Text("完了") }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(selected, onClick, { Text(label) })

@Composable
private fun Group(title: String, content: @Composable FlowRowScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Screens(state: EditorState) = Column {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.scene.screens.forEachIndexed { i, s -> Chip("画面${i + 1}", s.id == state.screen.id) { state.openScreen(s.id) } }
        OutlinedButton({ state.addScreen(copyCurrent = false) }) { Text("画面を追加") }
    }
    if (state.message.isNotEmpty()) Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Palette(state: EditorState) {
    var category by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("項目を足す", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("すべて", category == null) { category = null }
            for (c in ItemKinds.categories) Chip(c, c == category) { category = c }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (kind in ItemKinds.all) if (category == null || kind.category == category) OutlinedButton({ state.add(kind) }) { Text(kind.label) }
        }
    }
}

/** 実際の表示そのままの上で、つかんで動かし、角を引いて大きさを変える。 */
@Composable
private fun Preview(state: EditorState, data: BoardData) {
    val screen = state.screen
    val theme = Themes.of(state.board.theme)
    var draft by remember(screen.id) { mutableStateOf<Item?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(MaterialTheme.shapes.medium)) {
        val cellW = maxWidth / Grid.COLS
        val cellH = maxHeight / Grid.ROWS
        val index = state.scene.screens.indexOfFirst { it.id == screen.id }
        // 条件つきの項目も、編集中は常に見えるようにする。
        val visible = screen.items.map { it.copy(showWhen = ShowWhen.ALWAYS) }
        ScreenView(visible, theme, moodOf(screen, index, data), data, edge = 0.dp)

        if (draft != null) Canvas(Modifier.fillMaxSize()) {
            for (i in 1 until Grid.COLS) drawLine(accent.copy(alpha = 0.4f), Offset(size.width * i / Grid.COLS, 0f), Offset(size.width * i / Grid.COLS, size.height))
            for (i in 1 until Grid.ROWS) drawLine(accent.copy(alpha = 0.4f), Offset(0f, size.height * i / Grid.ROWS), Offset(size.width, size.height * i / Grid.ROWS))
        }

        for (item in screen.items) {
            val isSelected = item.id == state.selectedId
            val name = ItemKinds.of(item.kind)?.label ?: item.kind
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

        draft?.let { Box(Modifier.offset(cellW * it.x, cellH * it.y).size(cellW * it.w, cellH * it.h).background(accent.copy(alpha = 0.25f)).border(3.dp, accent)) }

        state.selected?.let { item ->
            val current by rememberUpdatedState(item)
            val handle = 44.dp
            Box(
                Modifier.offset(minOf(cellW * item.right - handle / 2, maxWidth - handle), minOf(cellH * item.bottom - handle / 2, maxHeight - handle)).size(handle)
                    .semantics { contentDescription = "大きさを変える" }
                    .pointerInput(item.id) {
                        gridDrag(
                            onMove = { dx, dy ->
                                val w = (current.w + (dx / cellW.toPx()).roundToInt()).coerceIn(Grid.MIN_W, Grid.COLS - current.x)
                                val h = (current.h + (dy / cellH.toPx()).roundToInt()).coerceIn(Grid.MIN_H, Grid.ROWS - current.y)
                                draft = current.copy(w = w, h = h)
                            },
                            onEnd = { draft = null },
                            onDrop = { draft?.let(state::put) },
                        )
                    },
                Alignment.Center,
            ) { Box(Modifier.size(22.dp).background(Color.White, CircleShape).border(4.dp, accent, CircleShape)) }
        }
    }
}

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

@Composable
private fun Inspector(state: EditorState, data: BoardData) {
    val item = state.selected
    if (item == null) ScreenInspector(state) else ItemInspector(state, item, data)
}

@Composable
private fun ItemInspector(state: EditorState, item: Item, data: BoardData) {
    val kind = ItemKinds.of(item.kind) ?: return
    Text(kind.label, style = MaterialTheme.typography.headlineSmall)
    if (kind.views.size > 1) Group("見せ方") {
        for (view in kind.views) Chip(view.label, view.id == kind.view(item.view).id) { state.changeSelected { it.copy(view = view.id) } }
    }
    for (option in kind.options) when (option) {
        is ItemOption.Text -> {
            // 1文字ごとに保存すると「元に戻す」が細かくなりすぎるので、確定で保存する。
            var text by remember(item.id, option.key) { mutableStateOf(item.options[option.key].orEmpty()) }
            Column {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(option.label) }, placeholder = { Text(option.hint) }, singleLine = true)
                OutlinedButton({ state.changeSelected { it.copy(options = it.options + (option.key to text)) } }, enabled = text != item.options[option.key].orEmpty()) { Text("反映") }
            }
        }
        is ItemOption.MetricChoice -> Group(option.label) {
            val metrics = data.settings.metrics
            if (metrics.isEmpty()) Text("設定の「グラフにする値」で登録すると選べます", style = MaterialTheme.typography.bodyMedium)
            val chosen = item.options[option.key] ?: metrics.firstOrNull()?.id
            for (m in metrics) Chip(m.label, m.id == chosen) { state.changeSelected { it.copy(options = it.options + (option.key to m.id)) } }
        }
    }
    val look = Themes.of(state.board.theme).look(moodOf(state.screen, 0, data))
    if (look.tones.distinct().size > 1) Group("色") {
        look.tones.forEachIndexed { i, tone -> Swatch(toneNames[i], if (i == Item.TONE_CLEAR) look.ground else tone.fill, i == item.tone) { state.changeSelected { it.copy(tone = i) } } }
    }
    Group("大きさ") {
        OutlinedButton({ state.put(item.copy(w = item.w - 1)) }, enabled = item.w > Grid.MIN_W) { Text("狭く") }
        OutlinedButton({ state.put(item.copy(w = item.w + 1)) }, enabled = item.w < Grid.COLS) { Text("広く") }
        OutlinedButton({ state.put(item.copy(h = item.h - 1)) }, enabled = item.h > Grid.MIN_H) { Text("低く") }
        OutlinedButton({ state.put(item.copy(h = item.h + 1)) }, enabled = item.h < Grid.ROWS) { Text("高く") }
    }
    if (kind.notable != null) Group("出す条件") {
        for (c in ShowWhen.entries) Chip(c.label, c == item.showWhen) { state.changeSelected { it.copy(showWhen = c) } }
    }
    Group("この項目") {
        OutlinedButton(state::duplicate) { Text("複製") }
        OutlinedButton(state::remove) { Text("外す") }
    }
    OutlinedButton({ state.selectedId = null }) { Text("画面全体の設定に戻る") }
}

@Composable
private fun ScreenInspector(state: EditorState) {
    val screen = state.screen
    val theme = Themes.of(state.board.theme)
    Text("この画面の設定", style = MaterialTheme.typography.headlineSmall)
    Text("項目はつかんで動かし、角の丸を引いて大きさを変えます", style = MaterialTheme.typography.bodyMedium)
    Group("テーマ（すべての画面に使います）") {
        for (t in Themes.all) Chip(t.label, t.id == theme.id) { state.change(state.board.copy(theme = t.id)) }
    }
    if (theme.grounds.isNotEmpty()) Group("背景") {
        theme.grounds.forEachIndexed { i, (name, color) -> Swatch(name, color, i == screen.ground) { state.changeScreen { it.copy(ground = i) } } }
    }
    Group("ひな形から作る") {
        for ((name, items) in Defaults.templates) OutlinedButton({ state.useTemplate(items) }) { Text(name) }
    }
    Group("この画面を出す長さ") {
        for ((seconds, label) in stays) Chip(label, seconds == screen.staySeconds) { state.changeScreen { it.copy(staySeconds = seconds) } }
    }
    Group("この画面へ切り替わる動き") {
        Chip("おまかせ", screen.motion == Screen.MOTION_AUTO) { state.changeScreen { it.copy(motion = Screen.MOTION_AUTO) } }
        for (m in Motions.all) Chip(m.label, m.id == screen.motion) { state.changeScreen { it.copy(motion = m.id) } }
    }
    Group("「${state.scene.label}」が始まる時刻") {
        val start = state.scene.startMinute
        fun shift(by: Int) = state.change(state.board.updateScene(state.sceneId) { it.copy(startMinute = (start + by).mod(24 * 60)) })
        OutlinedButton({ shift(-30) }) { Text("早く") }
        Text("%d:%02d".format(start / 60, start % 60), Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleLarge)
        OutlinedButton({ shift(30) }) { Text("遅く") }
    }
    Group("この画面") {
        OutlinedButton({ state.addScreen(copyCurrent = true) }) { Text("複製") }
        OutlinedButton(state::removeScreen) { Text("消す") }
    }
}

@Composable
private fun Swatch(name: String, color: Color, isSelected: Boolean, onClick: () -> Unit) = Box(
    Modifier.padding(vertical = 4.dp).size(44.dp)
        .then(if (isSelected) Modifier.border(4.dp, accent, CircleShape) else Modifier)
        .padding(6.dp).clip(CircleShape).background(color).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
        .semantics {
            contentDescription = name
            selected = isSelected
        }
        .clickable(onClick = onClick),
)

private val toneNames = listOf("標準", "濃い色", "青", "緑", "橙", "背景と同じ")
private val stays = listOf(30 to "30秒", 60 to "1分", 300 to "5分", 0 to "切り替えない")
