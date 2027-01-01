package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.CheckTarget
import io.github.mimimimineko.luma.data.TrainDesk
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.argb
import io.github.mimimimineko.luma.data.parseColor
import io.github.mimimimineko.luma.data.sign
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.TrainWords
import io.github.mimimimineko.luma.ui.item.trainWords
import kotlinx.coroutines.launch

/** 運行状況を出す路線のリストと、公共交通オープンデータセンターのトークン。 */
@Composable
fun TrainSection(app: LumaApp, data: BoardData) {
    // トークンを保存したら、一覧と注意書きを読み直す。
    var saves by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    val chosen = data.settings.trains
    fun change(f: (List<TrainLine>) -> List<TrainLine>) = app.updateSettings { it.copy(trains = f(it.trains)) }

    Card("路線のリスト") {
        Note("ここに並べた路線を、画面の枠に出せます。枠ごとの路線や見せ方は、配置画面で電車の枠を押して決めます。")
        val words = data.trainWords()
        words.forEachIndexed { i, t ->
            key(t.line.id) {
                if (i > 0) HorizontalDivider()
                ListedLine(
                    t, first = i == 0, last = i == words.lastIndex,
                    onMove = { by -> change { all -> all.moved(t.line.id, by) } },
                    onRemove = { change { all -> all.filter { it.id != t.line.id } } },
                    onEdit = { new -> change { all -> all.map { if (it.id == new.id) new else it } } },
                )
            }
        }
        if (words.isEmpty()) Note("まだ路線がありません。")
        if (adding) {
            HorizontalDivider()
            LineChooser(app.lines, chosen, saves) { line -> change { all -> if (all.any { it.id == line.id }) all.filter { it.id != line.id } else all + line } }
            OutlinedButton({ adding = false }) { Text("路線を選び終わる") }
        } else Button({ adding = true }) { Text("＋ 路線を足す") }
    }

    Card("都営のデータ") {
        Note("トークンなしで使えます。")
        CheckButton { app.data.check(CheckTarget.Trains(TrainDesk.OPEN), data.settings) }
    }
    TokenForm(
        app, TrainDesk.CHALLENGE,
        "JR東日本、東急、京急、東武、西武、京王に使います。公共交通オープンデータセンターの開発者サイトで「公共交通オープンデータチャレンジ2026」にエントリーすると受け取れます。作品を応募する人だけが使えるデータです。データの提供は2027年3月ごろまでの予定です。",
    ) { saves++ }
    TokenForm(app, TrainDesk.STANDARD, "東京メトロ、横浜市営地下鉄、りんかい線などに使います。開発者サイトに登録すると受け取れます。") { saves++ }
    Card("データについて") {
        Note(
            "この運行状況は、公共交通オープンデータセンターが提供するデータを使っています。各事業者のデータをもとにしていますが、正確さや完全さは保証されません。" +
                "表示の内容について、交通事業者へ直接問い合わせないでください。問い合わせ先は「このアプリについて」にあります。\n" +
                "都営の運行状況: 東京都交通局のデータを、クリエイティブ・コモンズ・ライセンス 表示4.0国際（https://creativecommons.org/licenses/by/4.0/deed.ja）のもとで、見出しを付けて表示しています。\n" +
                "路線カラーと路線記号は、路線を見分けるために色と文字だけで表しています。鉄道会社の公式の図柄ではありません。",
        )
    }
}

internal fun List<TrainLine>.moved(id: String, by: Int): List<TrainLine> {
    val at = indexOfFirst { it.id == id }
    if (at < 0 || at + by !in indices) return this
    return toMutableList().apply { add(at + by, removeAt(at)) }
}

@Composable
private fun ListedLine(t: TrainWords, first: Boolean, last: Boolean, onMove: (Int) -> Unit, onRemove: () -> Unit, onEdit: (TrainLine) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val line = t.line
    var editing by remember { mutableStateOf(false) }
    val moves: @Composable () -> Unit = {
        TextButton({ onMove(-1) }, Modifier.semantics { contentDescription = "${line.name}を上へ" }, enabled = !first) { Text("上へ") }
        TextButton({ onMove(1) }, Modifier.semantics { contentDescription = "${line.name}を下へ" }, enabled = !last) { Text("下へ") }
        TextButton({ editing = !editing }, Modifier.semantics { contentDescription = "${line.name}の色と記号を変える" }) { Text("色") }
        TextButton(onRemove, Modifier.semantics { contentDescription = "${line.name}をリストから外す" }) { Text("外す") }
    }
    // スマホの幅では、名前が読めるように、操作を下の段に分ける。
    BoxWithConstraints {
        val wide = maxWidth >= 520.dp
        Column {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                ColorBar(line, Modifier.size(8.dp, 40.dp))
                Column(Modifier.weight(1f)) {
                    Text(listOf(line.sign, line.name).filter { it.isNotEmpty() }.joinToString(" "), style = MaterialTheme.typography.titleMedium)
                    Note(t.headline + if (t.detail.isEmpty() || !t.trouble && t.headline == "平常運転") "" else "　${t.detail}")
                }
                if (wide) moves()
            }
            if (!wide) Row(Modifier.fillMaxWidth(), Arrangement.End) { moves() }
        }
    }
    if (editing) {
        Buttons { for (c in palette) PaletteDot(c, parseColor(c) == line.argb) { onEdit(line.copy(color = c)) } }
        var code by remember { mutableStateOf(line.sign) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            OutlinedTextField(code, { code = it.take(3) }, Modifier.weight(1f), label = { Text("路線記号（3文字まで）") }, singleLine = true)
            OutlinedButton({ onEdit(line.copy(code = code.trim())) }, enabled = code.trim() != line.sign) { Text("反映") }
            OutlinedButton({
                onEdit(line.copy(code = "", color = ""))
                editing = false
            }) { Text("初めに戻す") }
        }
    }
}

@Composable
private fun PaletteDot(color: String, selected: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier).clip(CircleShape)
        .clickable(onClick = onClick).semantics { contentDescription = "路線カラー $color" }.padding(7.dp)
        .background(Color(parseColor(color)!!), CircleShape),
)

private val palette = listOf(
    "#DC143C", "#FF4500", "#F68B1E", "#FFD400", "#9ACD32", "#2E8B57", "#00AC9B", "#00B2E5", "#0067C0", "#1D2088", "#8F76D6", "#E85298", "#9C5E31", "#808080",
)

/** トークンは、つながると確かめてから保存する。通信できないときのために、確かめずに保存する道も残す。 */
@Composable
private fun TokenForm(app: LumaApp, desk: TrainDesk, help: String, onSaved: () -> Unit) {
    val secret = desk.secret ?: return
    val scope = rememberCoroutineScope()
    // 保存済みのトークンは画面に戻さない。
    var token by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(app.secrets.token(secret) != null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Checked?>(null) }
    fun save(value: String) {
        app.secrets.setToken(secret, value)
        saved = value.isNotEmpty()
        token = ""
        app.data.tokensChanged()
        onSaved()
    }
    fun check(value: String, keep: Boolean) {
        busy = true
        result = null
        scope.launch {
            val r = checking { app.data.odpt.check(desk, value) }
            if (r.ok && keep) save(value)
            result = if (r.ok && keep) r.copy(words = "保存しました。${r.words}") else r
            busy = false
        }
    }
    Card(desk.label) {
        Note(if (saved) "保存済みです。変えるときだけ、新しいものを入れてください。" else "まだ入っていません。")
        OutlinedTextField(
            token, { token = it }, Modifier.fillMaxWidth(), label = { Text("アクセストークン") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
        )
        Buttons {
            Button({ check(token.trim(), keep = true) }, enabled = token.isNotBlank() && !busy) { Text(if (busy) "確かめています" else "確かめて保存する") }
            if (saved) OutlinedButton({ check(app.secrets.token(secret).orEmpty(), keep = false) }, enabled = !busy && token.isBlank()) { Text("保存済みの接続を確かめる") }
            if (saved) OutlinedButton({
                save("")
                result = null
            }, enabled = !busy) { Text("トークンを消す") }
        }
        result?.let { Note(it.words, error = !it.ok) }
        if (result?.ok == false && token.isNotBlank()) OutlinedButton({
            save(token.trim())
            result = null
        }) { Text("確かめずに保存する") }
        Note(help)
    }
}
