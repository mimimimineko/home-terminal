package io.github.mimimimineko.luma.ui.settings

import android.provider.Settings as SystemSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.CheckTarget
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.TrainDesk
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.data.code
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.model.WeatherSource
import io.github.mimimimineko.luma.ui.edit.EditorStart
import io.github.mimimimineko.luma.ui.edit.EditorTool
import io.github.mimimimineko.luma.ui.edit.MiniCard
import io.github.mimimimineko.luma.ui.edit.ScreenMini
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.monitorWords
import io.github.mimimimineko.luma.ui.item.trainWords
import io.github.mimimimineko.luma.ui.theme.Themes
import kotlinx.coroutines.launch

/**
 * 設定のページ。見えるものは配置画面で直し、ここにはつながりと端末のことだけを置く。
 * [group] が空のページは一覧に出さず、[parent] のページから開く。探すときには出る。
 */
enum class SettingsPage(val label: String, val group: String, /** 探すときの手がかり。 */ val words: List<String>) {
    HOME("ホーム", "いま", listOf("配置", "テーマ", "白黒", "自然の風景", "時間帯", "朝昼夜", "ひな形", "絵柄", "背景")),
    WEATHER("天気と地域", "出す情報", listOf("場所", "市区町村", "予報", "日の出", "気象庁", "Open-Meteo", "Yahoo", "情報源", "雨")),
    TRAIN("電車", "出す情報", listOf("路線", "路線記号", "駅番号", "札の形", "路線カラー", "トークン", "都営", "運行状況", "発車標")),
    MONITOR("サーバーの監視", "出す情報", listOf("Zabbix", "Grafana", "証明書", "自己証明書", "グラフ", "トークン", "URL")),
    PHONE("スマホの目覚まし", "出す情報", listOf("WakeClock", "アラーム", "朝焼け", "音量", "スヌーズ")),
    GUEST("来客用Wi-Fi", "出す情報", listOf("QRコード", "Wi-Fi", "WiFi", "SSID", "パスワード", "ゲスト", "共有")),
    ALERT("アラートの知らせ方", "知らせと端末", listOf("全画面", "L字", "バナー", "テロップ", "点滅", "遅延", "運休", "通知")),
    LIGHT("明るさと消灯", "知らせと端末", listOf("輝度", "照度センサー", "暗い", "画面を消す", "夜")),
    DEVICE("つけっぱなしの備え", "知らせと端末", listOf("再起動", "自動で開く", "許可", "焼き付き", "電池", "バッテリー", "充電", "Wi-Fi", "ネットワーク")),
    ABOUT("このアプリについて", "知らせと端末", listOf("版", "バージョン", "問い合わせ", "出典", "書体", "ライセンス")),
    EXAMPLE("表示の例", "", listOf("傘", "雨のことば", "見本", "服装", "どう出るか")),
    CONNECT("接続の確認", "", listOf("通信", "つながらない", "更新"));

    val parent: SettingsPage? get() = HOME.takeIf { group.isEmpty() }
}

/** 一覧に添える、いまの値。[trouble] なら直すところがある。 */
private data class Summary(val words: String, val trouble: Boolean = false)

private fun summary(page: SettingsPage, config: LumaConfig, data: BoardData, overlay: Boolean, version: String): Summary {
    val s = config.settings
    return when (page) {
        SettingsPage.HOME -> Summary(Themes.of(config.board.theme).label + if (config.board.split) "、時間帯で分ける" else "、1日中同じ配置")
        SettingsPage.EXAMPLE -> Summary("傘がいるとき、遅れているときなど")
        SettingsPage.LIGHT -> Summary(
            listOf(
                if (s.display.autoBrightness) "明るさは自動" else "明るさは固定",
                if (s.display.offWhenDark) "暗くなったら消灯" else if (s.display.offBySchedule) "時刻で消灯" else "消灯しない",
            ).joinToString("、"),
        )
        SettingsPage.WEATHER -> Summary("${s.place.name}、${s.weather.source.label}" + if (data.weather.error != null) "、取得できません" else "", data.weather.error != null)
        SettingsPage.TRAIN -> data.trainWords().let { all ->
            val late = all.count { it.trouble }
            val lost = all.count { it.headline == "不明" }
            Summary(if (all.isEmpty()) "路線なし" else "${all.size}路線" + (if (late > 0) "、乱れ$late" else "") + (if (lost > 0) "、不明$lost" else ""), lost > 0)
        }
        SettingsPage.MONITOR -> if (!s.grafana.enabled && !s.zabbix.enabled) Summary("つないでいません") else Summary(
            listOfNotNull(Source.ZABBIX.label.takeIf { s.zabbix.enabled }, Source.GRAFANA.label.takeIf { s.grafana.enabled }).joinToString("と") + "、${data.monitorWords().first}",
            data.monitor.sources.values.any { it.error != null },
        )
        SettingsPage.PHONE -> data.phone?.let { Summary("${s.phone.name}、${it.short}", it.trouble) } ?: Summary("つないでいません")
        SettingsPage.GUEST -> when {
            s.guest.name.isBlank() -> Summary("決めていません")
            s.guest.code(data.guestPassword) == null -> Summary("${s.guest.name}、パスワードがありません", true)
            else -> Summary(s.guest.name)
        }
        SettingsPage.ALERT -> Summary("監視の重大は${s.signOf(Severity.CRITICAL).shape.label}、運休は${s.trainAlerts.stop.shape.label}")
        SettingsPage.CONNECT -> links(config, data).count { it.feeds.any { f -> f.error != null } }.let { Summary(if (it == 0) "まとめて確かめられます" else "${it}つがつながりません", it > 0) }
        SettingsPage.DEVICE -> if (s.startOnBoot && !overlay) Summary("自動で開く許可がありません", true) else Summary(if (s.startOnBoot) "再起動後に自動で開く" else "自動では開かない")
        SettingsPage.ABOUT -> Summary("Luma $version")
    }
}

/** 広い画面では左に一覧、右に中身。狭い画面では一覧から1ページずつ開く。 */
@Composable
fun SettingsScreen(
    app: LumaApp,
    config: LumaConfig,
    data: BoardData,
    onTrial: (Alert) -> Unit,
    onClose: () -> Unit,
    /** 配置画面を開く。 */
    onEdit: (EditorStart) -> Unit,
    page: SettingsPage?,
    onPage: (SettingsPage?) -> Unit,
    /** 配置画面から開いたときは、そこへ戻ると分かる言葉にする。 */
    closeLabel: String = "閉じる",
) = Surface(Modifier.fillMaxSize()) {
    val context = LocalContext.current
    val overlay = SystemSettings.canDrawOverlays(context)
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val wide = maxWidth > 700.dp
        val open = page ?: if (wide) SettingsPage.HOME else null
        BackHandler(page != null && (!wide || page.parent != null)) { onPage(page?.parent) }
        var search by rememberSaveable { mutableStateOf("") }
        val field = @Composable { modifier: Modifier ->
            OutlinedTextField(
                search, { search = it }, modifier, placeholder = { Text("設定を探す") }, singleLine = true,
                trailingIcon = if (search.isEmpty()) null else { { TextButton({ search = "" }) { Text("消す") } } },
            )
        }
        val menu = @Composable { modifier: Modifier ->
            Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(2.dp)) {
                if (!wide) field(Modifier.fillMaxWidth())
                val found = search.trim().let { word -> if (word.isEmpty()) null else SettingsPage.entries.associateWith { p -> (listOf(p.label) + p.words).filter { it.contains(word, ignoreCase = true) } }.filterValues { it.isNotEmpty() } }
                if (found != null) {
                    for ((p, words) in found) MenuRow(p, Summary(words.filter { it != p.label }.joinToString("、").ifEmpty { summary(p, config, data, overlay, version).words }), wide && p == open) { onPage(p) }
                    if (found.isEmpty()) Text("見つかりません。ほかのことばで探してください", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                } else {
                    // 広い画面では、ホームに同じものを直し方つきで出す。
                    val bad = troubles(config, data, overlay)
                    if (!wide && bad.isNotEmpty()) Surface({ onPage(bad.first()) }, Modifier.fillMaxWidth().padding(top = 10.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text("直すところが${bad.size}つあります", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text(bad.joinToString("、") { it.label }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
                if (found == null) for ((group, pages) in SettingsPage.entries.filter { it.parent == null }.groupBy { it.group }) {
                    Text(group, Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    for (p in pages) MenuRow(p, summary(p, config, data, overlay, version), wide && (p == open || p == open?.parent)) { onPage(p) }
                }
            }
        }
        val detail = @Composable { p: SettingsPage, modifier: Modifier ->
            key(p) {
                Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp).widthIn(max = 760.dp), Arrangement.spacedBy(12.dp)) {
                    if (wide && p.parent != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        OutlinedButton({ onPage(p.parent) }) { Text("戻る") }
                        Text(p.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    }
                    Page(p, app, config, data, onTrial, onEdit, onPage)
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 24.dp else 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (!wide && open != null) OutlinedButton({ onPage(open.parent) }) { Text(if (open.parent == null) "一覧へ" else "戻る") }
                Text(if (!wide && open != null) open.label else "Lumaの設定", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (wide) field(Modifier.width(300.dp))
                Button(onClose) { Text(closeLabel) }
            }
            if (wide) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(24.dp)) {
                menu(Modifier.width(300.dp).fillMaxHeight())
                detail(open!!, Modifier.weight(1f).fillMaxHeight())
            } else if (open == null) menu(Modifier.fillMaxSize()) else detail(open, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun MenuRow(page: SettingsPage, summary: Summary, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(if (selected) colors.primary else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 7.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(page.label, style = MaterialTheme.typography.titleMedium, color = if (selected) colors.onPrimary else colors.onSurface)
            Text(
                summary.words, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (selected) colors.onPrimary.copy(alpha = 0.85f) else if (summary.trouble) colors.error else colors.onSurfaceVariant,
            )
        }
        if (summary.trouble) TroubleMark()
    }
}

@Composable
private fun Page(page: SettingsPage, app: LumaApp, config: LumaConfig, data: BoardData, onTrial: (Alert) -> Unit, onEdit: (EditorStart) -> Unit, onPage: (SettingsPage?) -> Unit) = when (page) {
    SettingsPage.HOME -> HomeSection(config, data, onEdit, onPage)
    SettingsPage.EXAMPLE -> ExampleSection(config, data)
    SettingsPage.LIGHT -> LightSection(app, config.settings.display)
    SettingsPage.WEATHER -> WeatherSection(app, data)
    SettingsPage.TRAIN -> TrainSection(app, data) { onPage(SettingsPage.ALERT) }
    SettingsPage.MONITOR -> MonitorSection(app, config, data)
    SettingsPage.PHONE -> PhoneSection(app, config.settings.phone, data)
    SettingsPage.GUEST -> GuestSection(app, config.settings.guest, data.guestPassword)
    SettingsPage.ALERT -> AlertSection(app, config, data, onTrial)
    SettingsPage.CONNECT -> ConnectionSection(app, config, data, onPage)
    SettingsPage.DEVICE -> DeviceSection(app, config, data)
    SettingsPage.ABOUT -> AboutSection()
}

/** 直すところがあるページ。つながらない先は、それぞれの情報のページに出ている。 */
private fun troubles(config: LumaConfig, data: BoardData, overlay: Boolean) = SettingsPage.entries.filter { it != SettingsPage.CONNECT && summary(it, config, data, overlay, "").trouble }

/** 最初のページ。いま出ている画面と、直すところ。ここから、見た目は配置画面へ、つながりは各ページへ進む。 */
@Composable
private fun HomeSection(config: LumaConfig, data: BoardData, onEdit: (EditorStart) -> Unit, onPage: (SettingsPage?) -> Unit) {
    val board = config.board
    val scene = board.sceneAt(data.now.hour * 60 + data.now.minute)
    val theme = Themes.of(board.theme)
    val overlay = SystemSettings.canDrawOverlays(LocalContext.current)
    val edit = { tool: EditorTool? -> onEdit(EditorStart(scene.id, scene.screens.first().id, tool = tool)) }
    Card("いま出している画面" + if (board.split) "（${scene.label}）" else "") {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            // 1枚だけなら大きく、何枚かなら並べて見せる。押すと、その画面から直せる。
            scene.screens.forEachIndexed { i, s ->
                MiniCard("画面${i + 1}", false, { onEdit(EditorStart(scene.id, s.id)) }, Modifier.width(if (scene.screens.size == 1) 340.dp else 218.dp)) { ScreenMini(s, i, theme, data) }
            }
        }
        Note("画面を押すと、並べ方や見せ方を直せます。")
        Buttons {
            Button({ edit(null) }) { Text("配置を変える") }
            OutlinedButton({ edit(EditorTool.TEMPLATE) }) { Text("ひな形から選ぶ") }
            OutlinedButton({ edit(EditorTool.THEME) }) { Text("テーマ: ${theme.label}") }
            OutlinedButton({ edit(EditorTool.TIME) }) { Text(if (board.split) "時間帯: ${board.scenes.joinToString("、") { it.label }}" else "時間帯: 1日中同じ") }
        }
    }
    val bad = troubles(config, data, overlay)
    Card(if (bad.isEmpty()) "直すところはありません" else "直すところ") {
        for (p in bad) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            TroubleMark()
            Column(Modifier.weight(1f)) {
                Text(p.label, style = MaterialTheme.typography.titleMedium)
                Note(summary(p, config, data, overlay, "").words, error = true)
            }
            OutlinedButton({ onPage(p) }, Modifier.semantics { contentDescription = "${p.label}を直す" }) { Text("直す") }
        }
        OutlinedButton({ onPage(SettingsPage.CONNECT) }) { Text("すべての接続を確かめる") }
    }
    Card("どんなときに、どう出るか") {
        Note("雨が降りそうなとき、電車が遅れたとき、アラートが出たときの表示を、見本で見られます。")
        OutlinedButton({ onPage(SettingsPage.EXAMPLE) }) { Text("表示の例を見る") }
    }
}

/** 色が見分けにくくても気づけるように付ける印。 */
@Composable
private fun TroubleMark() = Box(Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.error).padding(horizontal = 9.dp, vertical = 1.dp)) {
    Text("!", color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.titleMedium)
}

/** 情報の取得先の1つ。[feeds] は、いつもの取得の様子。 */
private data class Link(val label: String, val target: CheckTarget, val feeds: List<Feed<*>>, val page: SettingsPage)

/** いま使っている取得先だけを並べる。 */
private fun links(config: LumaConfig, data: BoardData): List<Link> = buildList {
    add(Link(if (config.settings.weather.source == WeatherSource.JMA) "天気（気象庁とOpen-Meteo）" else "天気（Open-Meteo）", CheckTarget.Weather, listOf(data.weather), SettingsPage.WEATHER))
    if (config.settings.weather.yahoo) add(Link("これから1時間の雨（Yahoo! JAPAN）", CheckTarget.Rain, emptyList(), SettingsPage.WEATHER))
    val lines = config.trainLines.groupBy { TrainOperator.of(it.operator)?.desk }
    for (desk in TrainDesk.entries.reversed()) lines[desk]?.let { own ->
        add(Link(if (desk == TrainDesk.OPEN) "都営の運行状況（トークンなし）" else "電車: ${desk.label}", CheckTarget.Trains(desk), own.mapNotNull { data.trains.lines[it.id] }, SettingsPage.TRAIN))
    }
    for ((source, server) in listOf(Source.ZABBIX to config.settings.zabbix, Source.GRAFANA to config.settings.grafana)) {
        if (server.enabled) add(Link(source.label, CheckTarget.Monitor(source), listOfNotNull(data.monitor.sources[source]), SettingsPage.MONITOR))
    }
}

/** すべての取得先を1か所で確かめる。 */
@Composable
private fun ConnectionSection(app: LumaApp, config: LumaConfig, data: BoardData, onPage: (SettingsPage?) -> Unit) {
    val scope = rememberCoroutineScope()
    val results = remember { mutableStateMapOf<CheckTarget, Checked>() }
    var busy by remember { mutableStateOf(emptySet<CheckTarget>()) }
    fun check(target: CheckTarget) {
        busy = busy + target
        results.remove(target)
        scope.launch {
            results[target] = checking { app.data.check(target, config.settings) }
            busy = busy - target
        }
    }
    val all = links(config, data)
    Card("情報の取得先") {
        Note("押すとその場で本当に通信し、トークンやURLが正しいかを確かめます。")
        Button({
            all.forEach { check(it.target) }
            app.data.refreshNow()
        }, enabled = busy.isEmpty()) { Text(if (busy.isEmpty()) "すべて確かめる" else "確かめています") }
    }
    for (link in all) Card(link.label) {
        val error = link.feeds.firstNotNullOfOrNull { it.error }
        val at = link.feeds.mapNotNull { it.updatedAt }.minOrNull()
        val checked = results[link.target]
        when {
            link.target in busy -> Note("確かめています")
            checked != null -> Note(checked.words, error = !checked.ok)
            error != null -> Note("つながりません: $error", error = true)
            at != null -> Note("最後に届いた時刻 ${data.clockTime(at)}")
            else -> Note("まだ届いていません")
        }
        Buttons {
            OutlinedButton({ check(link.target) }, enabled = link.target !in busy) { Text("確かめる") }
            OutlinedButton({ onPage(link.page) }) { Text("設定を開く") }
        }
    }
}
