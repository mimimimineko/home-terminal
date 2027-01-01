package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.TrainDesk
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.trainWords
import java.io.IOException
import java.time.LocalTime

/** 運行状況を出す路線と、公共交通オープンデータセンターのトークン。 */
@Composable
fun TrainSection(app: LumaApp, data: BoardData) {
    // トークンを保存したら、一覧と注意書きを読み直す。
    var saves by remember { mutableIntStateOf(0) }
    val chosen = data.settings.trains
    fun change(f: (List<TrainLine>) -> List<TrainLine>) = app.updateSettings { it.copy(trains = f(it.trains)) }

    Title("電車の運行状況")
    for (t in data.trainWords()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${t.line.name}　${t.headline}", style = MaterialTheme.typography.bodyLarge)
            if (t.detail.isNotEmpty()) Note(t.detail)
        }
        OutlinedButton({ change { all -> all.filter { it.id != t.line.id } } }) { Text("消す") }
    }

    var operator by remember { mutableStateOf(TrainOperator.JR_EAST) }
    var filter by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(OdptTrains.common) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(operator, saves) {
        found = if (operator == TrainOperator.JR_EAST) OdptTrains.common else emptyList()
        val token = operator.desk.secret?.let(app.secrets::token)
        if (token == null && operator.desk.secret != null) {
            message = "路線を${if (found.isEmpty()) "出す" else "すべて出す"}には、下の「${operator.desk.label}」が必要です。"
            return@LaunchedEffect
        }
        message = "路線を読み込んでいます"
        message = try {
            val all = app.data.odpt.lines(operator, token)
            if (all.isNotEmpty()) found = all
            if (all.isEmpty()) "この会社の路線の一覧は届きませんでした" else "路線の一覧を ${LocalTime.now().let { "%d:%02d".format(it.hour, it.minute) }} に読み込みました"
        } catch (e: IOException) {
            "路線の一覧を読み込めません: ${e.message}"
        }
    }
    Choice("路線を選ぶ", TrainOperator.entries.map { it to it.label }, operator) {
        operator = it
        filter = ""
    }
    if (found.size > 20) OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth(), label = { Text("路線の名前で絞る") }, singleLine = true)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (line in found.filter { filter.trim() in it.name }) {
            val on = chosen.any { it.id == line.id }
            FilterChip(on, { change { all -> if (all.any { it.id == line.id }) all.filter { it.id != line.id } else all + line } }, { Text(line.name) })
        }
    }
    if (message.isNotEmpty()) Note(message)

    TokenForm(
        app, TrainDesk.CHALLENGE,
        "JR東日本、東急、京急、東武、西武、京王に使います。公共交通オープンデータセンターの開発者サイトで「公共交通オープンデータチャレンジ2026」にエントリーすると受け取れます。作品を応募する人だけが使えるデータです。データの提供は2027年3月ごろまでの予定です。",
    ) { saves++ }
    TokenForm(app, TrainDesk.STANDARD, "東京メトロ、横浜市営地下鉄、りんかい線などに使います。開発者サイトに登録すると受け取れます。都営の路線は、トークンなしで使えます。") { saves++ }
    Note(
        "この運行状況は、公共交通オープンデータセンターが提供するデータを使っています。各事業者のデータをもとにしていますが、正確さや完全さは保証されません。" +
            "表示の内容について、交通事業者へ直接問い合わせないでください。問い合わせ先は、下の「このアプリについて」にあります。\n" +
            "都営の運行状況: 東京都交通局のデータを、クリエイティブ・コモンズ・ライセンス 表示4.0国際（https://creativecommons.org/licenses/by/4.0/deed.ja）のもとで、見出しを付けて表示しています。",
    )
}

@Composable
private fun TokenForm(app: LumaApp, desk: TrainDesk, help: String, onSaved: () -> Unit) {
    val secret = desk.secret ?: return
    // 保存済みのトークンは画面に戻さない。
    var token by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(app.secrets.token(secret) != null) }
    fun save(value: String) {
        app.secrets.setToken(secret, value)
        saved = value.isNotEmpty()
        token = ""
        app.data.tokensChanged()
        onSaved()
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            token, { token = it }, Modifier.fillMaxWidth(),
            label = { Text(if (saved) "${desk.label}（保存済み）" else desk.label) },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
        )
        Note(help)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ save(token.trim()) }, enabled = token.isNotBlank()) { Text("保存する") }
            if (saved) OutlinedButton({ save("") }) { Text("トークンを消す") }
        }
    }
}
