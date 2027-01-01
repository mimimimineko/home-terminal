package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.CheckTarget
import io.github.mimimimineko.luma.data.ServerCertificate
import io.github.mimimimineko.luma.data.TrainLevel
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.AlertSign
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Server
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.model.TrainAlerts
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.trainAlerts
import io.github.mimimimineko.luma.ui.sampleAlert
import io.github.mimimimineko.luma.ui.sampleTrain
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@Composable
internal fun MonitorSection(app: LumaApp, config: LumaConfig, data: BoardData) {
    val first = config.settings.monitorFirst
    if (config.settings.grafana.enabled && config.settings.zabbix.enabled) Card("2つの監視の優先") {
    Choice("優先する監視", listOf(null to "同じに扱う", Source.ZABBIX to "Zabbix", Source.GRAFANA to "Grafana"), first) { v ->
        app.updateSettings { it.copy(monitorFirst = v) }
    }
    Note(if (first == null) "両方のアラートを、重い順、新しい順に並べます。" else "同じ重さのアラートは${first.label}を先に出し、監視の状態も${first.label}を中心に伝えます。もう片方の重いアラートは隠しません。")
    }
    // 優先するほうを上に置く。
    for (source in Source.entries.sortedByDescending { it == first }) key(source) {
        when (source) {
            Source.GRAFANA -> ServerForm(
                app, Source.GRAFANA, config.settings.grafana, data, "http://192.168.1.10:3000",
                "Grafanaの「サービスアカウント」で、権限をViewerにして作ったトークンを入れます。",
            ) { server -> app.updateSettings { it.copy(grafana = server) } }
            Source.ZABBIX -> ServerForm(
                app, Source.ZABBIX, config.settings.zabbix, data, "http://192.168.1.10/zabbix",
                "Zabbixの「APIトークン」で、読み取りだけのユーザーに作ったトークンを入れます。",
            ) { server -> app.updateSettings { it.copy(zabbix = server) } }
        }
    }
    Card("グラフにする値") { MetricForm(app, config) }
    Card { Choice("アラートを見に行く間隔", listOf(30 to "30秒", 60 to "1分", 300 to "5分"), config.settings.pollSeconds) { v -> app.updateSettings { it.copy(pollSeconds = v) } } }
}


@Composable
private fun ServerForm(app: LumaApp, source: Source, server: Server, data: BoardData, hint: String, help: String, onSave: (Server) -> Unit) {
    var url by remember(server.url) { mutableStateOf(server.url) }
    // 保存済みのトークンは画面に戻さない。空のまま保存したら、前のものを使い続ける。
    var token by remember { mutableStateOf("") }
    val saved = remember(server, data.monitor) { app.secrets.token(source) != null }
    var editing by remember { mutableStateOf(false) }
    Card(source.label) {
        if (server.enabled) {
            Note(server.url)
            val feed = data.monitor.sources[source]
            when {
                feed?.error != null -> Note("つながりません: ${feed.error}", error = true)
                feed?.value != null -> Note("つながっています。アラート ${feed.value.alerts.size}件" + (feed.value.watched?.let { "、見張っている項目 $it" } ?: ""))
                else -> Note("確認中")
            }
            val rejected = data.monitor.rejected[source]
            if (rejected != null) CertificateQuestion(rejected, changed = server.certificate.isNotEmpty()) {
                onSave(server.copy(certificate = rejected.fingerprint))
            } else if (server.certificate.isNotEmpty()) {
                Note("この端末で信頼した証明書を使っています。")
                OutlinedButton({ onSave(server.copy(certificate = "")) }) { Text("証明書の信頼をやめる") }
            }
            key(server) { CheckButton { app.data.check(CheckTarget.Monitor(source), data.settings) } }
            Buttons {
                OutlinedButton({ editing = !editing }) { Text(if (editing) "変えるのをやめる" else "URLやトークンを変える") }
                OutlinedButton({
                    editing = false
                    app.secrets.setToken(source, "")
                    onSave(Server())
                }) { Text("${source.label}を外す") }
            }
        } else if (!editing) {
            Note("つないでいません。")
            Button({ editing = true }) { Text("${source.label}をつなぐ") }
        }
        if (editing) {
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("URL") }, placeholder = { Text(hint) }, singleLine = true)
            OutlinedTextField(
                token, { token = it }, Modifier.fillMaxWidth(),
                label = { Text(if (saved) "トークン（保存済み。変えるときだけ入力）" else "トークン") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
            )
            Note(help)
            if (url.trim().startsWith("http://") && "://" in url) Note("httpではトークンが暗号化されずに流れます。家の中のネットワークだけで使ってください。")
            Button({
                if (token.isNotBlank()) app.secrets.setToken(source, token)
                token = ""
                editing = false
                // 別のサーバーに変えたら、前のサーバーの証明書への信頼は引き継がない。
                onSave(if (url.trim() == server.url) server else Server(url.trim()))
                app.data.tokensChanged()
            }, enabled = url.isNotBlank()) { Text("保存してつなぐ") }
        }
    }
}

@Composable
private fun CertificateQuestion(certificate: ServerCertificate, changed: Boolean, onTrust: () -> Unit) {
    Note(
        if (changed) "証明書が、前に信頼したものから変わっています。サーバーの証明書を作り直した覚えがなければ、信頼しないでください。"
        else "自己証明書のようです。自分のサーバーで間違いなければ、この証明書を信頼するとつながります。",
        error = changed,
    )
    Note("名前: ${certificate.name}\n期限: ${certificate.expires.atZone(ZoneId.systemDefault()).toLocalDate()}\nSHA-256: ${certificate.readable}")
    Button(onTrust) { Text("この証明書を信頼する") }
}

@Composable
private fun MetricForm(app: LumaApp, config: LumaConfig) {
    var source by remember { mutableStateOf(config.settings.monitorFirst ?: if (config.settings.zabbix.enabled) Source.ZABBIX else Source.GRAFANA) }
    var label by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var datasource by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (config.settings.metrics.isEmpty()) Note("登録した値を、配置画面の「監視のグラフ」で選べます。")
        for (m in config.settings.metrics) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("${m.label}（${m.source.label}）", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            OutlinedButton({ app.updateSettings { s -> s.copy(metrics = s.metrics.filter { it.id != m.id }) } }) { Text("消す") }
        }
        if (!adding) return@Column OutlinedButton({ adding = true }) { Text("＋ 値を足す") }
        Choice("取ってくる先", Source.entries.map { it to it.label }, source) { source = it }
        OutlinedTextField(label, { label = it }, Modifier.fillMaxWidth(), label = { Text("名前") }, placeholder = { Text("サーバーCPU") }, singleLine = true)
        if (source == Source.GRAFANA) {
            OutlinedTextField(datasource, { datasource = it }, Modifier.fillMaxWidth(), label = { Text("データソースのUID（Prometheus）") }, singleLine = true)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("PromQLの式") }, singleLine = true)
        } else {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("アイテムID") }, singleLine = true)
        }
        OutlinedTextField(unit, { unit = it }, Modifier.fillMaxWidth(), label = { Text("単位（なくてもよい）") }, placeholder = { Text("%") }, singleLine = true)
        Button({
            val metric = Metric(UUID.randomUUID().toString(), label.trim(), source, query.trim(), datasource.trim(), unit.trim())
            app.updateSettings { it.copy(metrics = it.metrics + metric) }
            label = ""
            query = ""
            unit = ""
            adding = false
        }, enabled = label.isNotBlank() && query.isNotBlank() && (source == Source.ZABBIX || datasource.isNotBlank())) { Text("この値を足す") }
    }
}

/** アラートごとの知らせ方。サーバーの監視と電車で、形を別々に選べる。 */
@Composable
internal fun AlertSection(app: LumaApp, config: LumaConfig, data: BoardData, onTrial: (Alert) -> Unit) {
    Note("L字、バナー、テロップは、いつもの画面を少し縮めて出します。点滅は画面のふちが光り、どの形とも組み合わせられます。")
    val now = { Instant.now() }
    for (severity in listOf(Severity.CRITICAL, Severity.WARNING)) SignCard("監視", severity.label, null, config.settings.signOf(severity), { onTrial(sampleAlert(severity, now())) }) { sign ->
        app.updateSettings { it.withSign(severity, sign) }
    }
    val trains = config.settings.trainAlerts
    fun change(f: (TrainAlerts) -> TrainAlerts) = app.updateSettings { it.copy(trainAlerts = f(it.trainAlerts)) }
    for (level in TrainLevel.entries.reversed()) SignCard(
        "電車", level.label, if (level == TrainLevel.NOTICE) "遅れや運休とは読み取れない、そのほかの知らせです。" else null, trains.signOf(level), { onTrial(sampleTrain(level, now())) },
    ) { sign -> change { it.withSign(level, sign) } }
    Card("電車を知らせるとき") {
        Toggle("決めた時間だけ知らせる", trains.timed) { v -> change { it.copy(timed = v) } }
        if (trains.timed) {
            TimeRow("始まり", trains.fromMinute) { v -> change { it.copy(fromMinute = v) } }
            TimeRow("終わり", trains.untilMinute) { v -> change { it.copy(untilMinute = v) } }
        }
        Toggle("平日だけ知らせる（土日と祝日は出さない）", trains.workdaysOnly) { v -> change { it.copy(workdaysOnly = v) } }
        Choice("「確認した」のあとも続いているとき", listOf(0 to "出し直さない", 10 to "10分後", 30 to "30分後", 60 to "1時間後"), trains.againMinutes) { v -> change { it.copy(againMinutes = v) } }
        Note("すぐに見直したいときは、画面を触って「閉じた知らせをもう一度出す」を押します。")
        Note("消灯しているあいだは、電車の知らせで画面を点けません。")
    }
    val lines = config.trainLines
    Card("知らせる路線") {
        if (lines.isEmpty()) Note("まだ路線がありません。「電車」で足すと、ここで選べます。") else {
            Choices("押すと、知らせるかどうかが変わります", lines.map { it.id to it.name }, lines.map { it.id }.toSet() - trains.muted) { on -> change { it.copy(muted = lines.map { l -> l.id }.toSet() - on) } }
            val told = data.trainAlerts(lines)
            Note(if (told.isEmpty()) "いま知らせることはありません。" else told.joinToString("\n", "いま知らせること\n") { it.title })
        }
    }
}

@Composable
private fun SignCard(group: String, name: String, note: String?, sign: AlertSign, onTrial: () -> Unit, onChange: (AlertSign) -> Unit) = key(group, name) {
    Card("$group: $name") {
        if (note != null) Note(note)
        Choice("出し方", AlertShape.entries.map { it to it.label }, sign.shape) { onChange(sign.copy(shape = it)) }
        Toggle("${name}で画面のふちを点滅させる", sign.blink) { onChange(sign.copy(blink = it)) }
        OutlinedButton(onTrial, enabled = sign.visible) { Text("${name}を試しに出す") }
    }
}
