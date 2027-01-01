package io.github.mimimimineko.luma.ui.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.ServerCertificate
import io.github.mimimimineko.luma.display.LightPolicy
import io.github.mimimimineko.luma.display.ScreenOffAdmin
import io.github.mimimimineko.luma.display.WakePermission
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.AlertSign
import io.github.mimimimineko.luma.model.ArtworkPace
import io.github.mimimimineko.luma.model.DisplaySettings
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.OffMode
import io.github.mimimimineko.luma.model.Place
import io.github.mimimimineko.luma.model.Server
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.theme.Themes
import java.io.IOException
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(app: LumaApp, config: LumaConfig, data: BoardData, onTrial: (Severity) -> Unit, onClose: () -> Unit) = Surface(Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val wide = maxWidth > 840.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Lumaの設定", style = MaterialTheme.typography.headlineSmall)
                Button(onClose) { Text("閉じる") }
            }
            val left = @Composable {
                PhoneSection(app, config.settings.phone, data)
                HorizontalDivider()
                LookSection(app, config)
                HorizontalDivider()
                LightSection(app, config.settings.display)
                HorizontalDivider()
                AlwaysOnSection(app, config)
            }
            val right = @Composable {
                WeatherSection(app, data)
                HorizontalDivider()
                TrainSection(app, data)
                HorizontalDivider()
                MonitorSection(app, config, data)
                HorizontalDivider()
                AlertSection(app, config, onTrial)
                HorizontalDivider()
                AboutSection()
            }
            if (wide) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(40.dp)) {
                Section(Modifier.weight(1f), left)
                Section(Modifier.weight(1f), right)
            } else Section(Modifier.fillMaxSize()) {
                left()
                HorizontalDivider()
                right()
            }
        }
    }
}

/** 版と問い合わせ先。公共交通オープンデータのガイドラインで、問い合わせ先を示すことが求められている。 */
@Composable
private fun AboutSection() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Title("このアプリについて")
    Text("Luma $version", style = MaterialTheme.typography.bodyLarge)
    Note("使い方と問い合わせ先: $CONTACT\n表示の内容やアプリの動きについては、交通事業者や公共交通オープンデータセンターではなく、こちらへお知らせください。")
    OutlinedButton({
        // ブラウザのない端末では開けない。上にアドレスを書いてあるので、何もしない。
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, CONTACT.toUri()))
        } catch (e: ActivityNotFoundException) {
            Log.i("Luma", "ブラウザがありません", e)
        }
    }) { Text("問い合わせ先を開く") }
}

private const val CONTACT = "https://github.com/mimimimineko/home-terminal/issues"

@Composable
private fun Section(modifier: Modifier, content: @Composable () -> Unit) =
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp), Arrangement.spacedBy(12.dp)) { content() }

@Composable
internal fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
internal fun Note(text: String, error: Boolean = false) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) = Column {
    Text(label, style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, name) in options) FilterChip(value == selected, { onSelect(value) }, { Text(name) })
    }
}

@Composable
internal fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
    Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Switch(checked, onCheckedChange = null)
}

@Composable
private fun LookSection(app: LumaApp, config: LumaConfig) {
    Title("見た目")
    Choice("テーマ", Themes.all.map { it.id to it.label }, Themes.of(config.board.theme).id) { id -> app.updateBoard { it.copy(theme = id) } }
    Choice("絵柄や書体が変わる間隔", ArtworkPace.entries.map { it to it.label }, config.settings.artwork) { v -> app.updateSettings { it.copy(artwork = v) } }
}

@Composable
private fun LightSection(app: LumaApp, display: DisplaySettings) {
    val context = LocalContext.current
    val lux by app.display.lux.collectAsStateWithLifecycle()
    var admin by remember { mutableStateOf(ScreenOffAdmin.isActive(context)) }
    var canWake by remember { mutableStateOf(WakePermission.isGranted(context)) }
    LifecycleResumeEffect(Unit) {
        admin = ScreenOffAdmin.isActive(context)
        canWake = WakePermission.isGranted(context)
        onPauseOrDispose { }
    }
    val askAdmin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { admin = ScreenOffAdmin.isActive(context) }
    val askNotice = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun change(f: (DisplaySettings) -> DisplaySettings) = app.updateSettings { it.copy(display = f(it.display)) }

    Title("明るさと消灯")
    if (app.display.hasLightSensor) {
        Note("いまの部屋の明るさ: ${lux?.let { "${it.roundToInt()}ルクス" } ?: "測定中"}、画面 ${(LightPolicy.brightness(lux, display) * 100).roundToInt()}%")
        Toggle("部屋の明るさに合わせる", display.autoBrightness) { v -> change { it.copy(autoBrightness = v) } }
    } else {
        Note("この端末には照度センサーがありません。明るさは固定になり、消灯は下の時刻指定で行います。")
    }
    var range by remember(display.minBrightness, display.maxBrightness) { mutableStateOf(display.minBrightness.toFloat()..display.maxBrightness.toFloat()) }
    if (app.display.hasLightSensor && display.autoBrightness) {
        Text("画面の明るさ: 暗い部屋 ${range.start.roundToInt()}%、明るい部屋 ${range.endInclusive.roundToInt()}%", style = MaterialTheme.typography.bodyLarge)
        RangeSlider(range, { range = it }, valueRange = 1f..100f, onValueChangeFinished = {
            change { it.copy(minBrightness = range.start.roundToInt(), maxBrightness = range.endInclusive.roundToInt()) }
        })
    } else {
        Text("画面の明るさ: ${range.endInclusive.roundToInt()}%", style = MaterialTheme.typography.bodyLarge)
        Slider(range.endInclusive, { range = minOf(range.start, it)..it }, valueRange = 1f..100f, onValueChangeFinished = {
            change { it.copy(minBrightness = range.start.roundToInt(), maxBrightness = range.endInclusive.roundToInt()) }
        })
    }

    if (app.display.hasLightSensor) {
        Toggle("部屋が暗くなったら消灯", display.offWhenDark) { v -> change { it.copy(offWhenDark = v) } }
        if (display.offWhenDark) {
            Choice("消灯する暗さ", listOf(2, 5, 10, 20).map { it to "${it}ルクス以下" }, display.offLux) { v -> change { it.copy(offLux = v) } }
            Choice("暗さが続く時間", listOf(10 to "10秒", 60 to "1分", 180 to "3分", 600 to "10分"), display.offAfterSeconds) { v -> change { it.copy(offAfterSeconds = v) } }
        }
    }
    Toggle("決まった時刻に消灯", display.offBySchedule) { v -> change { it.copy(offBySchedule = v) } }
    if (display.offBySchedule) {
        TimeRow("消す時刻", display.offFromMinute) { v -> change { it.copy(offFromMinute = v) } }
        TimeRow("点ける時刻", display.offUntilMinute) { v -> change { it.copy(offUntilMinute = v) } }
    }
    Choice("消灯の方法", OffMode.entries.map { it to it.label }, display.offMode) { v ->
        change { it.copy(offMode = v) }
        if (v == OffMode.SCREEN_OFF) {
            if (Build.VERSION.SDK_INT >= 33) askNotice.launch(Manifest.permission.POST_NOTIFICATIONS)
            if (!admin) askAdmin.launch(ScreenOffAdmin.requestIntent(context))
        }
    }
    if (display.offMode == OffMode.SCREEN_OFF && !admin) {
        Note("画面を消す許可がまだないため、真っ黒な画面で代わりにしています。", error = true)
        OutlinedButton({ askAdmin.launch(ScreenOffAdmin.requestIntent(context)) }) { Text("画面を消すのを許可する") }
    }
    if (display.offMode == OffMode.SCREEN_OFF && !canWake) {
        Note("消した画面を点け直す許可がまだないため、真っ黒な画面で代わりにしています。", error = true)
        OutlinedButton({ WakePermission.openSettings(context) }) { Text("「画面をオンにする」を許可する") }
    }
    if (display.offMode == OffMode.SCREEN_OFF && display.wakeFails) {
        Note("この端末では消した画面を点け直せなかったため、真っ黒な画面で代わりにしています。", error = true)
        OutlinedButton({ change { it.copy(wakeFails = false) } }) { Text("もう一度試す") }
    }
    if (display.offMode == OffMode.SCREEN_OFF && display.sensorSleepsWithScreen) {
        Note("この端末は画面を消すと照度センサーが止まるため、暗さでの消灯は真っ黒な画面で代わりにしています。", error = true)
        OutlinedButton({ change { it.copy(sensorSleepsWithScreen = false) } }) { Text("もう一度試す") }
    }
    Toggle("消灯中も重大アラートで点灯", display.wakeOnCritical) { v -> change { it.copy(wakeOnCritical = v) } }
}

@Composable
private fun TimeRow(label: String, minute: Int, onChange: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    OutlinedButton({ onChange((minute - 30).mod(24 * 60)) }) { Text("早く") }
    Text("%d:%02d".format(minute / 60, minute % 60), style = MaterialTheme.typography.titleMedium)
    OutlinedButton({ onChange((minute + 30).mod(24 * 60)) }) { Text("遅く") }
}

@Composable
private fun AlwaysOnSection(app: LumaApp, config: LumaConfig) {
    val context = LocalContext.current
    var overlay by remember { mutableStateOf(SystemSettings.canDrawOverlays(context)) }
    LifecycleResumeEffect(Unit) {
        overlay = SystemSettings.canDrawOverlays(context)
        onPauseOrDispose { }
    }
    Title("つけっぱなしの備え")
    Toggle("焼き付きを防ぐため表示位置をずらす", config.settings.shiftPixels) { v -> app.updateSettings { it.copy(shiftPixels = v) } }
    Toggle("端末の再起動後に自動で開く", config.settings.startOnBoot) { v -> app.updateSettings { it.copy(startOnBoot = v) } }
    if (config.settings.startOnBoot && !overlay) {
        Note("自動で開くには「他のアプリの上に重ねて表示」の許可が必要です。", error = true)
        OutlinedButton({
            try {
                context.startActivity(Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri()))
            } catch (e: ActivityNotFoundException) {
                context.startActivity(Intent(SystemSettings.ACTION_SETTINGS))
            }
        }) { Text("許可の画面を開く") }
    }
}

@Composable
private fun WeatherSection(app: LumaApp, data: BoardData) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var message by remember { mutableStateOf("") }
    Title("天気と日の出")
    Note("場所: ${data.settings.place.name}")
    data.weather.error?.let { Note("天気を取得できません: $it", error = true) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        OutlinedTextField(query, { query = it }, Modifier.weight(1f), label = { Text("市区町村の名前") }, singleLine = true)
        Button({
            message = "探しています"
            scope.launch {
                try {
                    results = app.places.search(query)
                    message = if (results.isEmpty()) "見つかりません。「横浜市」のように短い名前で試してください" else ""
                } catch (e: IOException) {
                    message = e.message.orEmpty()
                }
            }
        }, enabled = query.isNotBlank()) { Text("探す") }
    }
    if (message.isNotEmpty()) Note(message)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (place in results) OutlinedButton({
            app.updateSettings { it.copy(place = place) }
            results = emptyList()
            query = ""
        }) { Text(place.name) }
    }
    Note("天気データ: Open-Meteo.com（CC BY 4.0）。市区町村の位置: Geolonia 住所データ（CC BY 4.0）を加工")
}

@Composable
private fun MonitorSection(app: LumaApp, config: LumaConfig, data: BoardData) {
    Title("監視")
    val first = config.settings.monitorFirst
    Choice("優先する監視", listOf(null to "同じに扱う", Source.ZABBIX to "Zabbix", Source.GRAFANA to "Grafana"), first) { v ->
        app.updateSettings { it.copy(monitorFirst = v) }
    }
    Note(if (first == null) "両方のアラートを、重い順、新しい順に並べます。" else "同じ重さのアラートは${first.label}を先に出し、監視の状態も${first.label}を中心に伝えます。もう片方の重いアラートは隠しません。")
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
    MetricForm(app, config)
    Choice("確かめる間隔", listOf(30 to "30秒", 60 to "1分", 300 to "5分"), config.settings.pollSeconds) { v -> app.updateSettings { it.copy(pollSeconds = v) } }
}

@Composable
private fun AlertSection(app: LumaApp, config: LumaConfig, onTrial: (Severity) -> Unit) {
    Title("アラートの知らせ方")
    Note("L字、バナー、テロップは、いつもの画面を少し縮めて出します。点滅は画面のふちが光り、どの形とも組み合わせられます。")
    for (severity in listOf(Severity.CRITICAL, Severity.WARNING)) key(severity) {
        val sign = config.settings.signOf(severity)
        fun change(f: (AlertSign) -> AlertSign) = app.updateSettings { it.withSign(severity, f(it.signOf(severity))) }
        Choice("${severity.label}のアラート", AlertShape.entries.map { it to it.label }, sign.shape) { v -> change { it.copy(shape = v) } }
        Toggle("${severity.label}で画面のふちを点滅させる", sign.blink) { v -> change { it.copy(blink = v) } }
        OutlinedButton({ onTrial(severity) }, enabled = sign.visible) { Text("${severity.label}を試しに出す") }
    }
}

@Composable
private fun ServerForm(app: LumaApp, source: Source, server: Server, data: BoardData, hint: String, help: String, onSave: (Server) -> Unit) {
    var url by remember(server.url) { mutableStateOf(server.url) }
    // 保存済みのトークンは画面に戻さない。空のまま保存したら、前のものを使い続ける。
    var token by remember { mutableStateOf("") }
    val saved = remember(server, data.monitor) { app.secrets.token(source) != null }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(source.label, style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("URL") }, placeholder = { Text(hint) }, singleLine = true)
        OutlinedTextField(
            token, { token = it }, Modifier.fillMaxWidth(),
            label = { Text(if (saved) "トークン（保存済み。変えるときだけ入力）" else "トークン") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
        )
        Note(help)
        if (url.trim().startsWith("http://") && "://" in url) Note("httpではトークンが暗号化されずに流れます。家の中のネットワークだけで使ってください。")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                if (token.isNotBlank()) app.secrets.setToken(source, token)
                token = ""
                // 別のサーバーに変えたら、前のサーバーの証明書への信頼は引き継がない。
                onSave(if (url.trim() == server.url) server else Server(url.trim()))
                app.data.tokensChanged()
            }, enabled = url.isNotBlank()) { Text("保存してつなぐ") }
            if (server.enabled) OutlinedButton({
                app.secrets.setToken(source, "")
                onSave(Server())
            }) { Text("外す") }
        }
        if (server.enabled) {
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("グラフにする値", style = MaterialTheme.typography.titleMedium)
        for (m in config.settings.metrics) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("${m.label}（${m.source.label}）", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            OutlinedButton({ app.updateSettings { s -> s.copy(metrics = s.metrics.filter { it.id != m.id }) } }) { Text("消す") }
        }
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
        }, enabled = label.isNotBlank() && query.isNotBlank() && (source == Source.ZABBIX || datasource.isNotBlank())) { Text("値を足す") }
    }
}
