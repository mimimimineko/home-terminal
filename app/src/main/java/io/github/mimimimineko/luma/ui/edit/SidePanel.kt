package io.github.mimimimineko.luma.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.LineFinder
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.model.ArtworkPace
import io.github.mimimimineko.luma.model.Face
import io.github.mimimimineko.luma.model.FrameTemplate
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.ShowWhen
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKind
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.ItemOption
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.settings.Buttons
import io.github.mimimimineko.luma.ui.settings.Choice
import io.github.mimimimineko.luma.ui.settings.FrameLines
import io.github.mimimimineko.luma.ui.settings.Note
import io.github.mimimimineko.luma.ui.settings.SettingsPage
import io.github.mimimimineko.luma.ui.settings.StationChooser
import io.github.mimimimineko.luma.ui.theme.LumaTheme
import io.github.mimimimineko.luma.ui.theme.Themes
import kotlinx.coroutines.delay

/** 枠を選んでいるときの札。 */
private enum class ItemTab(val label: String) { CONTENT("中身"), FRAME("見た目"), TURN("順に見せる") }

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
    state: EditorState, data: BoardData, tool: EditorTool?, onTool: (EditorTool) -> Unit, onTry: () -> Unit, finder: LineFinder, onArtwork: (ArtworkPace) -> Unit,
    onReplace: () -> Unit, onSettings: (SettingsPage) -> Unit,
) {
    val item = state.selected
    if (item != null) return ItemPanel(state, item, data, onTry, finder, onSettings)
    if (tool == null) return
    val many = state.scene.screens.size
    PanelTitle(
        when (tool) {
            EditorTool.ADD -> if (state.spot == null) "項目を足す" else "ここに足す"
            EditorTool.SCREEN -> "画面${state.scene.screens.indexOf(state.screen) + 1}" + if (many > 1) "（${many}枚のうち）" else ""
            EditorTool.TIME -> "時間帯"
            else -> tool.label
        },
    ) { OutlinedButton({ onTool(tool) }) { Text("閉じる") } }
    Scrolling(tool, state.screen.id) {
        when (tool) {
            EditorTool.ADD -> {
                if (state.spot == null) Note("押すと、空いているところに入ります。長く押して画面の上まで引くと、好きなところに置けます。")
                Palette(state, data, state::add, state::add)
            }
            EditorTool.SCREEN -> ScreenPanel(state, onReplace)
            EditorTool.THEME -> {
                ThemeCards(state.screen, state.scene.screens.indexOf(state.screen), Themes.of(state.board.theme).id, data) { state.change(state.board.copy(theme = it)) }
                Choice("絵柄や書体が変わる間隔", ArtworkPace.entries.map { it to it.label }, data.settings.artwork, onArtwork)
                Note("テーマは、すべての画面に使われます。")
            }
            EditorTool.TIME -> ScenePlan(state.board, state.sceneId, state::change)
            EditorTool.TEMPLATE -> {}
        }
    }
}

@Composable
private fun PanelTitle(title: String, action: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2)
    action()
}

/** [keys] が変わったら先頭から見せる、縦に送れる場所。 */
@Composable
private fun Scrolling(vararg keys: Any?, content: @Composable () -> Unit) = key(keys.toList()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(16.dp)) { content() }
}

// ---------------- 何も選んでいないとき ----------------

/** 置ける項目の一覧。分類ごとに並べ、分類を選ぶとその分だけになる。[onFrame] があれば、順に見せる組も同じ分類の中に並べる。 */
@Composable
private fun Palette(state: EditorState, data: BoardData, onPick: (ItemKind) -> Unit, onFrame: ((FrameTemplate) -> Unit)? = null) {
    var category by remember { mutableStateOf<String?>(null) }
    val theme = Themes.of(state.board.theme)
    Group("") {
        Chip("すべて", category == null) { category = null }
        for (c in ItemKinds.categories) Chip(c, c == category) { category = c }
    }
    val shown = rememberShown(ItemKinds.all.size, category)
    for (c in ItemKinds.categories) if (category == null || c == category) key(c) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(c, style = MaterialTheme.typography.titleMedium)
            val first = ItemKinds.all.indexOfFirst { it.category == c }
            CardGrid(ItemKinds.all.filter { it.category == c }) { i, kind, modifier ->
                MiniCard(kind.label, false, { onPick(kind) }, if (onFrame == null) modifier else modifier.carried(state, kind.label) { state.fresh(kind) }) {
                    if (category != null || first + i < shown) ItemMini(ItemKinds.create(kind, "mini"), state.screen, theme, data, MINI) else Box(Modifier.fillMaxWidth().height(MINI))
                }
            }
            if (onFrame != null) for (frame in Templates.frames.filter { it.group == c }) FrameCard(frame, theme, Modifier.carried(state, frame.name) { state.fresh(frame) }) { onFrame(frame) }
        }
    }
}

/** 長く押してから引くと、一覧から画面の上まで運べる。 */
@Composable
private fun Modifier.carried(state: EditorState, label: String, make: () -> Item): Modifier {
    var corner by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { corner = it.positionInRoot() }.pointerInput(label) {
        detectDragGesturesAfterLongPress(onDragStart = { state.carry = Carry(make(), label, corner + it) }, onDragEnd = state::drop, onDragCancel = { state.carry = null }) { change, _ ->
            change.consume()
            state.carry = state.carry?.copy(at = corner + change.position)
        }
    }
}

private val MINI = 76.dp

/** 順に見せる組の札。中で入れ替わるものを、2つまで並べて見せる。 */
@Composable
private fun FrameCard(frame: FrameTemplate, theme: LumaTheme, modifier: Modifier = Modifier, onPick: () -> Unit) =
    MiniCard(frame.name, false, onPick, modifier.fillMaxWidth(), "順に見せる組: ${frame.note}（${stayWords(frame.turnSeconds)}ごと）") { FramePictures(frame, theme, MINI, 6.dp) }

@Composable
private fun ScreenPanel(state: EditorState, onReplace: () -> Unit) {
    val screen = state.screen
    val theme = Themes.of(state.board.theme)
    val many = state.scene.screens.size > 1
    Buttons {
        Button(onReplace) { Text("ひな形に替える") }
        OutlinedButton({ state.addScreen(copyCurrent = true) }) { Text("複製") }
        OutlinedButton(state::removeScreen, enabled = many) { Text("消す") }
    }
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
}

// ---------------- 枠を選んでいるとき ----------------

@Composable
private fun ItemPanel(state: EditorState, item: Item, data: BoardData, onTry: () -> Unit, finder: LineFinder, onSettings: (SettingsPage) -> Unit) {
    val at = state.selectedFace.coerceIn(item.faces.indices)
    val face = item.faces[at]
    val kind = ItemKinds.of(face.kind)
    var tab by remember { mutableStateOf(ItemTab.CONTENT) }
    val goal = state.picking
    PanelTitle(goal?.title ?: kind?.label ?: face.kind) {
        if (goal != null) TextButton({ state.picking = null }) { Text("やめる") } else OutlinedButton({ state.selectedId = null }) { Text("閉じる") }
    }
    if (goal != null) return Scrolling(goal) {
        Palette(state, data, { picked ->
            if (goal == Picking.MORE) state.addFace(picked) else state.changeFace { Face(picked.id, picked.views.first().id) }
            state.picking = null
        })
    }
    // いくつか入っている枠では、どれを直しているかが先に決まらないと、下の設定がどれのことか分からない。
    if (item.more.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        item.faces.forEachIndexed { i, f -> Chip("${i + 1} ${ItemKinds.of(f.kind)?.label ?: f.kind}", i == at) { state.selectedFace = i } }
    }
    Tabs(ItemTab.entries, tab, { it.label }) { tab = it }
    Scrolling(item.id, at, tab) {
        when (tab) {
            ItemTab.CONTENT -> if (kind != null) Content(state, item, at, kind, data, finder, onSettings) else Note("この版では出せない項目です。")
            ItemTab.FRAME -> Looks(state, item, data)
            ItemTab.TURN -> Turning(state, item, at, onTry)
        }
    }
}

/** 選んだ枠そのものへの操作。広い画面では枠のそばに、狭い画面では設定の中に出す。 */
@Composable
internal fun ItemActions(state: EditorState, item: Item, button: @Composable (label: String, onClick: () -> Unit) -> Unit) {
    button("項目を替える") { state.picking = Picking.OTHER }
    button("複製", state::duplicate)
    button(if (item.more.isEmpty()) "外す" else "枠ごと外す", state::remove)
}

@Composable
private fun Content(state: EditorState, item: Item, at: Int, kind: ItemKind, data: BoardData, finder: LineFinder, onSettings: (SettingsPage) -> Unit) {
    val face = item.faces[at]
    val view = kind.view(face.view).id
    val theme = Themes.of(state.board.theme)
    val look = theme.look(moodOf(state.screen, 0, data))
    val own = item.showing(face)
    fun set(key: String, value: String) = state.setOption(item.id, at, key, value)
    // どの駅か、何を書くかなど、決めないと役に立たないものを先に、見せ方をその次に、細かい選び方を最後に並べる。
    val options = @Composable { all: List<ItemOption> -> for (option in all) if (option.views?.contains(view) != false) key(option.key) {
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
            is ItemOption.Photos -> PhotoForm(face.options, data, ::set) { change -> state.changeFace { it.copy(options = change(it.options)) } }
            is ItemOption.Wifi -> Group("${option.label}: ${data.settings.guest.name.ifBlank { "まだ決めていません" }}") {
                OutlinedButton({ onSettings(SettingsPage.GUEST) }) { Text(if (data.settings.guest.name.isBlank()) "設定でWi-Fiを入れる" else "設定で変える") }
            }
            is ItemOption.Countdown -> CountdownForm(face.options, data.now.toLocalDate()) { options -> state.changeFace { it.copy(options = options) } }
        }
    } }
    val (first, rest) = kind.options.partition { it !is ItemOption.Choice && (it !is ItemOption.Text || kind.options.first() is ItemOption.Text) }
    options(first)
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
    options(rest)
    settingsOf(kind)?.let { page -> OutlinedButton({ onSettings(page) }) { Text("「${page.label}」の設定を開く") } }
    if (kind.examples.any { it.fits(view) }) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var open by remember { mutableStateOf(false) }
        Text("どんなときに、どう出るか", style = MaterialTheme.typography.titleMedium)
        OutlinedButton({ open = !open }) { Text(if (open) "例を閉じる" else "例を見る") }
        if (open) ExampleList(own, state.screen, theme, data)
    }
}

/** 枠の外で決める、場所やつなぎ先の設定。電車と監視の値は、選ぶところに行き先がある。 */
private fun settingsOf(kind: ItemKind): SettingsPage? = when {
    kind.id == "phone" -> SettingsPage.PHONE
    kind.category == "天気" || kind.id == "outing" -> SettingsPage.WEATHER
    kind.id == "monitor" || kind.id == "alerts" -> SettingsPage.MONITOR
    else -> null
}

/** 文字の入力。打つのを少し止めるか、ほかへ移ると保存する。1文字ごとに保存すると「元に戻す」が細かくなりすぎる。 */
@Composable
internal fun TextOption(option: ItemOption.Text, saved: String, onSave: (String) -> Unit) {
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("大きさと場所", style = MaterialTheme.typography.titleMedium)
        Note("枠の角を引くと大きさが、中を引くと場所が変わります。")
        // 広げる先は右と下。端まで来ていたら、左と上へ広げる。
        val wider = if (item.right < Grid.COLS) Grid.stretch(item, 1, 0, 1, 0) else Grid.stretch(item, -1, 0, -1, 0)
        val taller = if (item.bottom < Grid.ROWS) Grid.stretch(item, 0, 1, 0, 1) else Grid.stretch(item, 0, -1, 0, -1)
        Stepper("横の長さ", "${item.w}マス", "せまく", "広く", item, Grid.stretch(item, 1, 0, -1, 0), wider, state::put)
        Stepper("縦の長さ", "${item.h}マス", "低く", "高く", item, Grid.stretch(item, 0, 1, 0, -1), taller, state::put)
        Stepper("横の場所", "", "左へ", "右へ", item, Grid.clamp(item.copy(x = item.x - 1)), Grid.clamp(item.copy(x = item.x + 1)), state::put)
        Stepper("縦の場所", "", "上へ", "下へ", item, Grid.clamp(item.copy(y = item.y - 1)), Grid.clamp(item.copy(y = item.y + 1)), state::put)
    }
    val watched = item.faces.mapNotNull { ItemKinds.of(it.kind) }.filter { it.notable != null }.distinctBy { it.id }
    if (watched.isNotEmpty()) Column {
        Group("いつ出すか") { for (c in ShowWhen.entries) Chip(c.label, c == item.showWhen) { state.changeSelected { it.copy(showWhen = c) } } }
        for (k in watched) Note((if (watched.size > 1) "${k.label}: " else "「${ShowWhen.NOTABLE.label}」なら、") + k.notableWhen + "。")
    }
    Group("この枠を") { ItemActions(state, item) { label, onClick -> OutlinedButton(onClick) { Text(label) } } }
}

/** 1マスずつ変える。動かせないほうは押せない。 */
@Composable
private fun Stepper(label: String, value: String, less: String, more: String, now: Item, lower: Item, higher: Item, onPut: (Item) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    OutlinedButton({ onPut(lower) }, enabled = lower != now) { Text(less) }
    if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.titleMedium)
    OutlinedButton({ onPut(higher) }, enabled = higher != now) { Text(more) }
}

@Composable
private fun Turning(state: EditorState, item: Item, at: Int, onTry: () -> Unit) {
    Note(if (item.more.isEmpty()) "1つの枠で、いくつかの情報を順に見せられます。" else "${item.faces.size}つの項目を順に見せています。上の札で選んだものを、並べかえたり外したりできます。")
    Button({ state.picking = Picking.MORE }) { Text("＋ 項目を足す") }
    if (item.more.isNotEmpty()) {
        Group("${at + 1}番目の「${ItemKinds.of(item.faces[at].kind)?.label ?: item.faces[at].kind}」") {
            OutlinedButton({ state.moveFace(-1) }, enabled = at > 0) { Text("前へ") }
            OutlinedButton({ state.moveFace(1) }, enabled = at < item.faces.lastIndex) { Text("うしろへ") }
            OutlinedButton(state::removeFace) { Text("枠から外す") }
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("できあいの組に替える", style = MaterialTheme.typography.titleMedium)
        Note("場所と大きさはそのままで、中身だけが替わります。")
        // いまの項目と同じ分類の組を先に出す。
        val own = ItemKinds.of(item.kind)?.category
        for (frame in Templates.frames.sortedByDescending { it.group == own }) FrameCard(frame, Themes.of(state.board.theme)) { state.fill(frame) }
    }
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
