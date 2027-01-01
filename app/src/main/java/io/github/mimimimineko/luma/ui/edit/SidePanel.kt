package io.github.mimimimineko.luma.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.LineFinder
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.model.Face
import io.github.mimimimineko.luma.model.FrameTemplate
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.ShowWhen
import io.github.mimimimineko.luma.model.Template
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKind
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.ItemOption
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.settings.FrameLines
import io.github.mimimimineko.luma.ui.settings.Note
import io.github.mimimimineko.luma.ui.settings.SettingsPage
import io.github.mimimimineko.luma.ui.settings.StationChooser
import io.github.mimimimineko.luma.ui.theme.Themes
import kotlinx.coroutines.delay

/** 何も選んでいないときの札。 */
internal enum class BoardTab(val label: String) { ADD("足す"), TEMPLATE("ひな形"), SCREEN("画面"), WHOLE("全体") }

/** 枠を選んでいるときの札。 */
private enum class ItemTab(val label: String) { CONTENT("中身"), LOOK("見た目"), MOTION("動き") }

/** 一覧から項目を選ぶ目的。 */
private enum class Picking(val title: String) { MORE("順に見せる項目を足す"), OTHER("ほかの項目に替える") }

@Composable
internal fun Chip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(selected, onClick, { Text(label) })

@Composable
internal fun Group(title: String, content: @Composable FlowRowScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun <T : Enum<T>> Tabs(all: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit) = PrimaryTabRow(chosen.ordinal, containerColor = Color.Transparent) {
    for (t in all) Tab(t == chosen, { onChoose(t) }, text = { Text(label(t), maxLines = 1) })
}

@Composable
internal fun SidePanel(
    state: EditorState, data: BoardData, tab: BoardTab, onTab: (BoardTab) -> Unit, onTry: () -> Unit, finder: LineFinder,
    onGallery: (Template?) -> Unit, onSettings: (SettingsPage) -> Unit,
) {
    val item = state.selected
    if (item != null) return ItemPanel(state, item, data, onTry, finder, onSettings)
    Tabs(BoardTab.entries, tab, { it.label }, onTab)
    Scrolling(tab, state.screen.id) {
        when (tab) {
            BoardTab.ADD -> {
                Note("押すと、空いているところに入ります。画面の中の項目を押すと、中身や大きさを変えられます。")
                Palette(state, data, state::add)
            }
            BoardTab.TEMPLATE -> TemplatePanel(state, onGallery)
            BoardTab.SCREEN -> ScreenPanel(state)
            BoardTab.WHOLE -> WholePanel(state, data, onSettings)
        }
    }
}

/** [keys] が変わったら先頭から見せる、縦に送れる場所。 */
@Composable
private fun Scrolling(vararg keys: Any?, content: @Composable () -> Unit) = key(keys.toList()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(16.dp)) { content() }
}

// ---------------- 何も選んでいないとき ----------------

/** 置ける項目の一覧。分類を選ぶと、その分だけになる。 */
@Composable
private fun Palette(state: EditorState, data: BoardData, onPick: (ItemKind) -> Unit) {
    var category by remember { mutableStateOf<String?>(null) }
    val theme = Themes.of(state.board.theme)
    Group("") {
        Chip("すべて", category == null) { category = null }
        for (c in ItemKinds.categories) Chip(c, c == category) { category = c }
    }
    val kinds = ItemKinds.all.filter { category == null || it.category == category }.sortedBy { ItemKinds.categories.indexOf(it.category) }
    val shown = rememberShown(kinds.size, category)
    CardGrid(kinds) { i, kind, modifier ->
        MiniCard(kind.label, false, { onPick(kind) }, modifier) {
            if (i < shown) ItemMini(ItemKinds.create(kind, "mini"), state.screen, theme, data, MINI) else Box(Modifier.fillMaxWidth().height(MINI))
        }
    }
}

private val MINI = 76.dp

@Composable
private fun TemplatePanel(state: EditorState, onGallery: (Template?) -> Unit) {
    val theme = Themes.of(state.board.theme)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("画面のひな形", style = MaterialTheme.typography.titleMedium)
        Note("1枚の画面と、順に切り替わる組があわせて${Templates.all.size}種類あります。")
        Button({ onGallery(null) }, Modifier.fillMaxWidth()) { Text("一覧から選ぶ") }
        val some: List<Template> = remember { Templates.groups.take(4).map { g -> Templates.all.first { it.group == g } } }
        CardGrid(some) { _, t, modifier ->
            MiniCard(t.name, false, { onGallery(t) }, modifier) { TemplatePicture(t, 0, theme) }
        }
    }
    FrameCards("枠のひな形", "1つの枠で、いくつかの情報を順に見せます。押すと、空いているところに入ります。", state, state::add)
}

/** 枠のひな形の一覧。中で入れ替わるものを、2つまで並べて見せる。 */
@Composable
private fun FrameCards(title: String, note: String, state: EditorState, onPick: (FrameTemplate) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val theme = Themes.of(state.board.theme)
    Text(title, style = MaterialTheme.typography.titleMedium)
    Note(note)
    for (frame in Templates.frames) {
        MiniCard(frame.name, false, { onPick(frame) }, Modifier.fillMaxWidth(), "${frame.note}（${stayWords(frame.turnSeconds)}ごと）") {
            FramePictures(frame, theme, MINI, 6.dp)
        }
    }
}

@Composable
private fun ScreenPanel(state: EditorState) {
    val screen = state.screen
    val theme = Themes.of(state.board.theme)
    val many = state.scene.screens.size > 1
    Text("画面${state.scene.screens.indexOf(screen) + 1}", style = MaterialTheme.typography.titleLarge)
    if (theme.grounds.isNotEmpty()) Group("背景") {
        theme.grounds.forEachIndexed { i, (name, color) -> Swatch(name, color, i == screen.ground) { state.changeScreen { it.copy(ground = i) } } }
    }
    Group("この画面を出す長さ") {
        for (seconds in stays(screen.staySeconds)) Chip(stayWords(seconds), seconds == screen.staySeconds) { state.changeScreen { it.copy(staySeconds = seconds) } }
    }
    Group("この画面へ切り替わる動き") {
        fun choose(id: String) {
            state.changeScreen { it.copy(motion = id) }
            state.rehearse()
        }
        Chip("おまかせ", screen.motion == Screen.MOTION_AUTO) { choose(Screen.MOTION_AUTO) }
        for (m in Motions.all) Chip(m.label, m.id == screen.motion) { choose(m.id) }
        OutlinedButton(state::rehearse) { Text("もう一度見る") }
    }
    Note("選ぶと、左の画面でその動きを試せます。")
    if (many) Column {
        Group("出てくる順番") {
            OutlinedButton({ state.moveScreen(-1) }, enabled = state.canMoveScreen(-1)) { Text("前へ") }
            OutlinedButton({ state.moveScreen(1) }, enabled = state.canMoveScreen(1)) { Text("うしろへ") }
        }
        Note("下に並んだ画面を長く押して、横へ引いても変えられます。")
    }
    Group("この画面") {
        OutlinedButton({ state.addScreen(copyCurrent = true) }) { Text("複製") }
        OutlinedButton(state::removeScreen, enabled = many) { Text("消す") }
    }
}

@Composable
private fun WholePanel(state: EditorState, data: BoardData, onSettings: (SettingsPage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("テーマ", style = MaterialTheme.typography.titleMedium)
        val shown = rememberShown(Themes.all.size)
        CardGrid(Themes.all) { i, t, modifier ->
            MiniCard(t.label, t.id == Themes.of(state.board.theme).id, { state.change(state.board.copy(theme = t.id)) }, modifier) {
                if (i < shown) ScreenMini(state.screen, state.scene.screens.indexOf(state.screen), t, data) else Box(Modifier.height(MINI))
            }
        }
    }
    ScenePlan(state.board, state.sceneId, state::change)
    OutlinedButton({ onSettings(SettingsPage.BOARD) }) { Text("ほかの設定を開く") }
}

// ---------------- 枠を選んでいるとき ----------------

@Composable
private fun ItemPanel(state: EditorState, item: Item, data: BoardData, onTry: () -> Unit, finder: LineFinder, onSettings: (SettingsPage) -> Unit) {
    val at = state.selectedFace.coerceIn(item.faces.indices)
    val face = item.faces[at]
    val kind = ItemKinds.of(face.kind)
    var tab by remember { mutableStateOf(ItemTab.CONTENT) }
    var picking by remember(item.id) { mutableStateOf<Picking?>(null) }
    val goal = picking
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(goal?.title ?: kind?.label ?: face.kind, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        if (goal != null) TextButton({ picking = null }) { Text("やめる") } else {
            TextButton(state::duplicate) { Text("複製") }
            TextButton(state::remove) { Text(if (item.more.isEmpty()) "外す" else "枠ごと外す") }
            TextButton({ state.selectedId = null }) { Text("閉じる") }
        }
    }
    if (goal != null) return Scrolling(goal) {
        Palette(state, data) { picked ->
            if (goal == Picking.MORE) state.addFace(picked) else state.changeFace { Face(picked.id, picked.views.first().id) }
            picking = null
        }
    }
    // 1つの枠に何を入れているかが先に決まらないと、下の設定がどれのことか分からない。
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (item.more.isNotEmpty()) item.faces.forEachIndexed { i, f -> Chip("${i + 1} ${ItemKinds.of(f.kind)?.label ?: f.kind}", i == at) { state.selectedFace = i } }
        OutlinedButton({ picking = Picking.MORE }) { Text("＋ 順に見せる") }
    }
    Tabs(ItemTab.entries, tab, { it.label }) { tab = it }
    Scrolling(item.id, at, tab) {
        when (tab) {
            ItemTab.CONTENT -> {
                if (kind != null) Content(state, item, at, kind, data, finder, onSettings) else Note("この版では出せない項目です。")
                Group("") {
                    OutlinedButton({ picking = Picking.OTHER }) { Text("ほかの項目に替える") }
                    if (item.more.isNotEmpty()) OutlinedButton(state::removeFace) { Text("この項目を枠から外す") }
                }
            }
            ItemTab.LOOK -> Looks(state, item, data)
            ItemTab.MOTION -> Turning(state, item, at, data, onTry)
        }
    }
}

@Composable
private fun Content(state: EditorState, item: Item, at: Int, kind: ItemKind, data: BoardData, finder: LineFinder, onSettings: (SettingsPage) -> Unit) {
    val face = item.faces[at]
    val view = kind.view(face.view).id
    val theme = Themes.of(state.board.theme)
    val look = theme.look(moodOf(state.screen, 0, data))
    val own = item.showing(face)
    fun set(key: String, value: String) = state.setOption(item.id, at, key, value)
    if (kind.views.size > 1) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("見せ方", style = MaterialTheme.typography.titleMedium)
        val shown = rememberShown(kind.views.size, kind.id)
        // 置いたばかりの発車標には、まだ時刻表がない。見せ方の違いが分かるよう、見本の時刻で描く。
        val sampled = kind.id == "station" && data.stations.tables[StationOptions.station(face.options).id]?.value == null
        val seen = if (sampled) kind.examples.first().data(data, own) else data
        if (sampled) Note("この一覧の時刻は見本です。")
        CardGrid(kind.views) { i, v, modifier ->
            MiniCard(v.label, v.id == view, { state.changeFace { it.copy(view = v.id) } }, modifier) {
                if (i < shown) ItemMini(own.copy(view = v.id), state.screen, theme, seen, MINI) else Box(Modifier.fillMaxWidth().height(MINI))
            }
        }
    }
    for (option in kind.options) if (option.views?.contains(view) != false) key(option.key) {
        when (option) {
            is ItemOption.Text -> TextOption(option, face.options[option.key].orEmpty()) { set(option.key, it) }
            is ItemOption.MetricChoice -> Group(option.label) {
                val metrics = data.settings.metrics
                val chosen = face.options[option.key] ?: (metrics.firstOrNull { it.source == data.settings.monitorFirst } ?: metrics.firstOrNull())?.id
                for (m in metrics) Chip(m.label, m.id == chosen) { set(option.key, m.id) }
                OutlinedButton({ onSettings(SettingsPage.MONITOR) }) { Text(if (metrics.isEmpty()) "設定で値を登録する" else "値を足す") }
            }
            is ItemOption.Choice -> Column {
                val value = face.options[option.key]
                val chosen = value?.takeIf { v -> option.free != null && v.isNotBlank() || option.choices.any { it.first == v } } ?: option.default(look)
                Group(option.label) { for ((v, label) in option.choices) Chip(label, v == chosen) { set(option.key, v) } }
                option.free?.let { hint -> TextOption(ItemOption.Text(option.key, hint), value.orEmpty().takeIf { v -> option.choices.none { it.first == v } }.orEmpty()) { if (it.isNotBlank()) set(option.key, it.trim()) } }
            }
            is ItemOption.Lines -> FrameLines(option.label, data.settings.trains, face.options, finder, { onSettings(SettingsPage.TRAIN) }) { options -> state.changeFace { it.copy(options = options) } }
            is ItemOption.Station -> StationChooser(option.label, face.options, data, finder, { onSettings(SettingsPage.TRAIN) }) { options -> state.changeFace { it.copy(options = options) } }
            is ItemOption.Countdown -> CountdownForm(face.options, data.now.toLocalDate()) { options -> state.changeFace { it.copy(options = options) } }
        }
    }
    if (kind.examples.any { it.fits(view) }) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var open by remember { mutableStateOf(false) }
        Text("どんなときに、どう出るか", style = MaterialTheme.typography.titleMedium)
        OutlinedButton({ open = !open }) { Text(if (open) "例を閉じる" else "例を見る") }
        if (open) ExampleList(own, state.screen, theme, data)
    }
}

/** 文字の入力。打つのを少し止めるか、ほかへ移ると保存する。1文字ごとに保存すると「元に戻す」が細かくなりすぎる。 */
@Composable
private fun TextOption(option: ItemOption.Text, saved: String, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(saved) }
    var sent by remember { mutableStateOf(saved) }
    fun send() {
        if (text == sent) return
        sent = text
        onSave(text)
    }
    // 「元に戻す」などで外から変わったら、入力欄も合わせる。
    LaunchedEffect(saved) {
        if (saved != sent) {
            text = saved
            sent = saved
        }
    }
    LaunchedEffect(text) {
        delay(700)
        send()
    }
    DisposableEffect(Unit) { onDispose { send() } }
    OutlinedTextField(
        text, { text = it }, Modifier.fillMaxWidth(), label = { Text(option.label) }, placeholder = { Text(option.hint) },
        singleLine = option.lines == 1, minLines = if (option.lines > 1) 2 else 1, maxLines = option.lines,
    )
}

@Composable
private fun Looks(state: EditorState, item: Item, data: BoardData) {
    val look = Themes.of(state.board.theme).look(moodOf(state.screen, 0, data))
    if (look.tones.distinct().size > 1) Group("背景の色: ${toneNames[item.tone.coerceIn(toneNames.indices)]}") {
        look.tones.forEachIndexed { i, tone -> Swatch(toneNames[i], tone.fill, i == item.tone) { state.changeSelected { it.copy(tone = i) } } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("大きさ", style = MaterialTheme.typography.titleMedium)
        Note("枠の角か辺を引いても変えられます。")
        for ((name, x, y) in listOf(Triple("左の端", -1, 0), Triple("右の端", 1, 0), Triple("上の端", 0, -1), Triple("下の端", 0, 1))) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                for ((label, by) in listOf("縮める" to -1, "広げる" to 1)) {
                    val next = Grid.stretch(item, x, y, x * by, y * by)
                    OutlinedButton({ state.put(next) }, enabled = next != item) { Text(label) }
                }
            }
        }
    }
}

@Composable
private fun Turning(state: EditorState, item: Item, at: Int, data: BoardData, onTry: () -> Unit) {
    val watched = item.faces.mapNotNull { ItemKinds.of(it.kind) }.filter { it.notable != null }.distinctBy { it.id }
    if (watched.isNotEmpty()) Column {
        Group("出す条件") { for (c in ShowWhen.entries) Chip(c.label, c == item.showWhen) { state.changeSelected { it.copy(showWhen = c) } } }
        for (k in watched) Note((if (watched.size > 1) "${k.label}: " else "「${ShowWhen.NOTABLE.label}」なら、") + k.notableWhen + "。")
    }
    if (item.more.isNotEmpty()) {
        Group("順番") {
            OutlinedButton({ state.moveFace(-1) }, enabled = at > 0) { Text("${at + 1}番目を前へ") }
            OutlinedButton({ state.moveFace(1) }, enabled = at < item.faces.lastIndex) { Text("うしろへ") }
        }
        Group("入れ替わる間隔") {
            for (seconds in turns(item.turnSeconds)) Chip(stayWords(seconds), seconds == item.turnSeconds) { state.changeSelected { it.copy(turnSeconds = seconds) } }
        }
        Group("入れ替わる動き") {
            fun choose(id: String) {
                state.changeSelected { it.copy(turnMotion = id) }
                onTry()
            }
            Chip("おまかせ", item.turnMotion == Screen.MOTION_AUTO) { choose(Screen.MOTION_AUTO) }
            for (m in Motions.forTile) Chip(m.label, m.id == item.turnMotion) { choose(m.id) }
        }
    }
    FrameCards("枠のひな形を入れる", "場所と大きさはそのままで、この枠の中身を、順に見せる組に替えます。", state, state::fill)
}

@Composable
private fun Swatch(name: String, color: Color, isSelected: Boolean, onClick: () -> Unit) = Box(
    Modifier.padding(vertical = 4.dp).size(44.dp)
        .then(if (isSelected) Modifier.border(4.dp, accent, CircleShape) else Modifier)
        .padding(6.dp).clip(CircleShape).background(color).then(if (color == Color.Transparent) Modifier.slash(MaterialTheme.colorScheme.outline) else Modifier).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
        .semantics {
            contentDescription = name
            selected = isSelected
        }
        .clickable(onClick = onClick),
)

/** 「色なし」を表す斜めの線。 */
private fun Modifier.slash(color: Color) = drawBehind { drawLine(color, Offset(0f, size.height), Offset(size.width, 0f), 2.dp.toPx()) }

private val toneNames = listOf("標準", "濃い色", "青", "緑", "橙", "透明")

/** 選べる長さ。ひな形などで入ったほかの長さも、いまの値として並べる。 */
private fun turns(now: Int) = (listOf(5, 10, 15, 20, 30, 60, 300) + now).distinct().sorted()
private fun stays(now: Int) = (listOf(15, 30, 60, 120, 300, 600, 1800) + now).filter { it > 0 }.distinct().sorted() + 0

internal fun stayWords(seconds: Int) = when {
    seconds == 0 -> "切り替えない"
    seconds % 60 == 0 -> "${seconds / 60}分"
    else -> "${seconds}秒"
}
