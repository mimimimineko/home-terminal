package io.github.mimimimineko.luma.ui.settings

import io.github.mimimimineko.luma.ui.edit.ThemeCards
import io.github.mimimimineko.luma.ui.edit.ScreenMini
import io.github.mimimimineko.luma.model.WeatherSource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalConfiguration
import android.provider.Settings as SystemSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.CheckTarget
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.TrainDesk
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.data.code
import io.github.mimimimineko.luma.model.ArtworkPace
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.ui.edit.ScenePlan
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.monitorWords
import io.github.mimimimineko.luma.ui.item.trainWords
import io.github.mimimimineko.luma.ui.theme.Themes
import kotlinx.coroutines.launch

/** 設定のページ。「画面」「出す情報」「知らせ」「端末」の順に分け、左の一覧でいまの値まで見えるようにする。 */
enum class SettingsPage(val label: String, val group: String, /** 探すときの手がかり。 */ val words: List<String>) {
    BOARD("画面と配置", "画面", listOf("配置", "テーマ", "白黒", "自然の風景", "時間帯", "朝昼夜", "ひな形", "絵柄", "書体", "背景")),
    LIGHT("明るさと消灯", "画面", listOf("輝度", "照度センサー", "暗い", "画面を消す", "夜")),
    EXAMPLE("表示の例", "画面", listOf("傘", "雨のことば", "見本", "服装", "どう出るか")),
    WEATHER("天気と地域", "出す情報", listOf("場所", "市区町村", "予報", "日の出", "気象庁", "Open-Meteo", "Yahoo", "情報源", "雨")),
    TRAIN("電車", "出す情報", listOf("路線", "路線記号", "駅番号", "札の形", "路線カラー", "トークン", "都営", "運行状況", "発車標")),
    MONITOR("サーバーの監視", "出す情報", listOf("Zabbix", "Grafana", "証明書", "自己証明書", "グラフ", "トークン", "URL")),
    PHONE("スマホの目覚まし", "出す情報", listOf("WakeClock", "アラーム", "朝焼け", "音量", "スヌーズ")),
    GUEST("来客用Wi-Fi", "出す情報", listOf("QRコード", "Wi-Fi", "WiFi", "SSID", "パスワード", "ゲスト", "共有")),
    ALERT("アラートの知らせ方", "知らせ", listOf("全画面", "L字", "バナー", "テロップ", "点滅", "遅延", "運休", "通知")),
    CONNECT("接続の確認", "端末", listOf("通信", "つながらない", "更新")),
    DEVICE("つけっぱなしの備え", "端末", listOf("再起動", "自動で開く", "許可", "焼き付き", "電池", "バッテリー", "充電", "Wi-Fi", "ネットワーク")),
    ABOUT("このアプリについて", "端末", listOf("版", "バージョン", "問い合わせ", "出典", "書体", "ライセンス")),
}

/** 一覧に添える、いまの値。[trouble] なら直すところがある。 */
private data class Summary(val words: String, val trouble: Boolean = false)

private fun summary(page: SettingsPage, config: LumaConfig, data: BoardData, overlay: Boolean, version: String): Summary {
    val s = config.settings
    return when (page) {
        SettingsPage.BOARD -> Summary(Themes.of(config.board.theme).label + if (config.board.split) "、時間帯で分ける" else "、1日中同じ配置")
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
    onEdit: () -> Unit,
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
        val open = page ?: if (wide) SettingsPage.BOARD else null
        BackHandler(!wide && page != null) { onPage(null) }
        var search by rememberSaveable { mutableStateOf("") }
        val menu = @Composable { modifier: Modifier ->
            Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(2.dp)) {
                OutlinedTextField(
                    search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("設定を探す") }, singleLine = true,
                    trailingIcon = if (search.isEmpty()) null else { { TextButton({ search = "" }) { Text("消す") } } },
                )
                val found = search.trim().let { word -> if (word.isEmpty()) null else SettingsPage.entries.associateWith { p -> (listOf(p.label) + p.words).filter { it.contains(word, ignoreCase = true) } }.filterValues { it.isNotEmpty() } }
                if (found != null) {
                    for ((p, words) in found) MenuRow(p, Summary(words.filter { it != p.label }.joinToString("、").ifEmpty { summary(p, config, data, overlay, version).words }), wide && p == open) { onPage(p) }
                    if (found.isEmpty()) Text("見つかりません。ほかのことばで探してください", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                } else {
                    val bad = SettingsPage.entries.filter { it != SettingsPage.CONNECT && summary(it, config, data, overlay, version).trouble }
                    if (bad.isNotEmpty()) Surface({ onPage(bad.first()) }, Modifier.fillMaxWidth().padding(top = 10.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text("直すところが${bad.size}つあります", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text(bad.joinToString("、") { it.label }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
                if (found == null) for ((group, pages) in SettingsPage.entries.groupBy { it.group }) {
                    Text(group, Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    for (p in pages) MenuRow(p, summary(p, config, data, overlay, version), wide && p == open) { onPage(p) }
                }
            }
        }
        val detail = @Composable { p: SettingsPage, modifier: Modifier ->
            key(p) {
                Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp).widthIn(max = 760.dp), Arrangement.spacedBy(12.dp)) {
                    Page(p, app, config, data, onTrial, onEdit, onPage)
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 24.dp else 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (!wide && open != null) OutlinedButton({ onPage(null) }) { Text("一覧へ") }
                Text(if (!wide && open != null) open.label else "Lumaの設定", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        // 色が見分けにくくても気づけるよう、印も付ける。
        if (summary.trouble) Box(Modifier.clip(MaterialTheme.shapes.small).background(colors.error).padding(horizontal = 9.dp, vertical = 1.dp)) {
            Text("!", color = colors.onError, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Page(page: SettingsPage, app: LumaApp, config: LumaConfig, data: BoardData, onTrial: (Alert) -> Unit, onEdit: () -> Unit, onPage: (SettingsPage?) -> Unit) = when (page) {
    SettingsPage.BOARD -> BoardSection(app, config, data, onEdit)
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

@Composable
private fun BoardSection(app: LumaApp, config: LumaConfig, data: BoardData, onEdit: () -> Unit) {
    val board = config.board
    val scene = board.sceneAt(data.now.hour * 60 + data.now.minute)
    val theme = Themes.of(board.theme)
    Card {
        BoxWithConstraints {
            val words = @Composable {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("いまの配置" + if (board.split) "（${scene.label}）" else "", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    Note("画面は${scene.screens.size}枚です。項目を足す、動かす、大きさや見せ方を変えるのは、配置画面で行います。")
                    Button(onEdit) { Text("配置を変える") }
                }
            }
            val picture = @Composable { modifier: Modifier -> ScreenMini(scene.screens.first(), 0, theme, data, modifier) }
            if (maxWidth > 480.dp) Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                picture(Modifier.weight(1f))
                Box(Modifier.weight(1f)) { words() }
            } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                picture(Modifier)
                words()
            }
        }
    }
    Card("テーマ") {
        ThemeCards(scene.screens.first(), 0, theme.id, data, if (LocalConfiguration.current.screenWidthDp > 700) 4 else 2) { id -> app.updateBoard { it.copy(theme = id) } }
        Choice("絵柄や書体が変わる間隔", ArtworkPace.entries.map { it to it.label }, config.settings.artwork) { v -> app.updateSettings { it.copy(artwork = v) } }
    }
    Card("時間帯") {
        ScenePlan(board, scene.id) { next -> app.updateBoard { it.copy(scenes = next.scenes, allDay = next.allDay) } }
    }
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
