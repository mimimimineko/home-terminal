package io.github.mimimimineko.luma.ui.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.display.LightPolicy
import io.github.mimimimineko.luma.display.ScreenOffAdmin
import io.github.mimimimineko.luma.display.WakePermission
import io.github.mimimimineko.luma.model.CornerSign
import io.github.mimimimineko.luma.model.DisplaySettings
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.OffMode
import io.github.mimimimineko.luma.ui.item.BoardData
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun LightSection(app: LumaApp, display: DisplaySettings) {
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

    Card("明るさ") {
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
    }

    Card("消灯") {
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
}

@Composable
internal fun DeviceSection(app: LumaApp, config: LumaConfig, data: BoardData) {
    val context = LocalContext.current
    val address by app.link.address.collectAsStateWithLifecycle()
    var overlay by remember { mutableStateOf(SystemSettings.canDrawOverlays(context)) }
    LifecycleResumeEffect(Unit) {
        overlay = SystemSettings.canDrawOverlays(context)
        onPauseOrDispose { }
    }
    Card("電池とネットワーク") {
    val (battery, network) = data.device
    Note("ネットワーク: " + (network?.detail ?: "確かめています") + (address?.let { "\nアドレス: ${it.substringBefore(':')}" } ?: ""), error = network?.trouble == true)
    Note("電池: " + (battery?.detail ?: "この端末では分かりません"), error = battery?.low == true)
    val signs = CornerSign.entries.map { it to it.label }
    Choice("ネットワークを画面の右下に出す", signs, config.settings.networkSign) { v -> app.updateSettings { it.copy(networkSign = v) } }
    Choice("電池の残りを画面の右下に出す", signs, config.settings.batterySign) { v -> app.updateSettings { it.copy(batterySign = v) } }
    }
    Card {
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
}

/** 版と問い合わせ先。公共交通オープンデータのガイドラインで、問い合わせ先を示すことが求められている。 */
@Composable
internal fun AboutSection() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Card {
    Text("Luma $version", style = MaterialTheme.typography.bodyLarge)
    Note("問い合わせ先: $CONTACT\n表示の内容やアプリの動きについては、交通事業者や公共交通オープンデータセンターではなく、こちらへお知らせください。")
    OutlinedButton({
        // ブラウザのない端末では開けない。上にアドレスを書いてあるので、何もしない。
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, CONTACT.toUri()))
        } catch (e: ActivityNotFoundException) {
            Log.i("Luma", "ブラウザがありません", e)
        }
    }) { Text("問い合わせ先を開く") }
    }
    Fold("書体のライセンス", "SIL Open Font License 1.1") {
        Note(
            "表示: Barlow、Zen Kaku Gothic New、Zen Maru Gothic、Zen Old Mincho\n" +
                "路線記号と駅番号: Hind、Mukta、League Spartan、Jost、Play、Roboto Condensed、Maven Pro、Barlow から、英大文字と数字だけを抜き出し、高さをそろえて名前を変えたもの\n" +
                "鉄道会社の標識の書体そのものではなく、形の近い書体です。ライセンスの全文は、問い合わせ先と同じ場所の third_party/fonts にあります。",
        )
    }
    Fold("QRコードの部品のライセンス", "Apache License 2.0") {
        Note("QRコードは ZXing（https://github.com/zxing/zxing）で作っています。ライセンスの全文: https://www.apache.org/licenses/LICENSE-2.0\nQRコードは株式会社デンソーウェーブの登録商標です。")
    }
}

private const val CONTACT = "https://github.com/mimimimineko/home-terminal/issues"
