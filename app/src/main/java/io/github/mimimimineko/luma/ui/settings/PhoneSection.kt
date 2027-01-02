package io.github.mimimimineko.luma.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings as SystemSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.model.PhoneSettings
import io.github.mimimimineko.luma.model.CornerSign
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.nextWords
import kotlin.math.roundToInt

/** スマホの目覚まし（WakeClock）とつなぎ、鳴ったときの動きを決める。 */
@Composable
fun PhoneSection(app: LumaApp, phone: PhoneSettings, data: BoardData) {
    val state by app.link.link.state.collectAsStateWithLifecycle()
    val address by app.link.address.collectAsStateWithLifecycle()
    fun change(f: (PhoneSettings) -> PhoneSettings) = app.updateSettings { it.copy(phone = f(it.phone)) }
    // 番号は、設定を開いているあいだだけ有効にする。
    DisposableEffect(Unit) { onDispose { app.link.link.closePairing() } }

    Card {
    val words = data.phone
    if (words == null) Note("スマホのWakeClockとつなぐと、目覚ましが鳴ったときにLumaも鳴り、朝の画面が出ます。つながっていなくても、スマホは必ず鳴ります。")
    else {
        Text("${phone.name}　${words.short}", style = MaterialTheme.typography.titleMedium)
        Note(words.detail, error = words.trouble)
        Note("次のアラーム: ${data.nextWords(words)}")
    }

    val code = state.code
    when {
        code != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${code.take(3)} ${code.drop(3)}", Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 4.sp))
            Note("スマホを同じWi-Fiにつなぎ、WakeClockの設定「Lumaとつなぐ」でこの番号を入れてください。番号は10分間使えます。")
            if (address != null) Note("スマホにLumaが出てこないときは、アドレスに $address と入れてください。")
            else Note("LumaがWi-Fiにつながっていません。先にこの端末のWi-Fiをつないでください。", error = true)
            OutlinedButton(app.link.link::closePairing) { Text("やめる") }
        }
        phone.paired -> {
            var asking by remember { mutableStateOf(false) }
            if (asking) {
                Note("外すと、目覚ましが鳴ってもLumaは動かなくなります。スマホの目覚ましはそのまま鳴ります。")
                Button({ app.link.link.forget(); asking = false }) { Text("外す") }
                OutlinedButton({ asking = false }) { Text("やめる") }
            } else OutlinedButton({ asking = true }) { Text("スマホとの連携を外す") }
        }
        else -> Button(app.link.link::openPairing) { Text("スマホとつなぐ") }
    }
    }
    if (!phone.paired) return

    Card("鳴るとき") {
    Toggle("Lumaからも音を鳴らす", phone.sound) { v -> change { it.copy(sound = v) } }
    if (phone.sound) {
        var volume by remember(phone.volume) { mutableStateOf(phone.volume.toFloat()) }
        Text("音の大きさ: ${volume.roundToInt()}%", style = MaterialTheme.typography.bodyLarge)
        Slider(volume, { volume = it }, valueRange = 10f..100f, onValueChangeFinished = { change { it.copy(volume = volume.roundToInt()) } })
        Note("スマホのWakeClockの「いっしょに鳴らしてみる」で確かめられます。")
    }
    Choice("鳴る前に少しずつ明るくする", listOf(0 to "しない", 5 to "5分前", 10 to "10分前", 20 to "20分前", 30 to "30分前"), phone.dawnMinutes) { v -> change { it.copy(dawnMinutes = v) } }
    Toggle("止めたあとに「おはようございます」と今日の天気を出す", phone.greeting) { v -> change { it.copy(greeting = v) } }
    Choice("つながりを画面の端に出す", CornerSign.entries.map { it to it.label }, phone.sign) { v -> change { it.copy(sign = v) } }
    ComeForward()
    }
}

/** ほかのアプリを使っているときにも朝の画面を出すための許可。 */
@Composable
private fun ComeForward() {
    val context = LocalContext.current
    var overlay by remember { mutableStateOf(SystemSettings.canDrawOverlays(context)) }
    LifecycleResumeEffect(Unit) {
        overlay = SystemSettings.canDrawOverlays(context)
        onPauseOrDispose { }
    }
    if (overlay) return
    Note("この端末でほかのアプリを開いているときにも朝の画面を出すには、「他のアプリの上に重ねて表示」の許可が必要です。")
    OutlinedButton({
        try {
            context.startActivity(Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri()))
        } catch (e: ActivityNotFoundException) {
            context.startActivity(Intent(SystemSettings.ACTION_SETTINGS))
        }
    }) { Text("許可の画面を開く") }
}
