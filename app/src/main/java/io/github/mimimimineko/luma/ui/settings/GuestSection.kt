package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.LumaApp
import io.github.mimimimineko.luma.data.QrCode
import io.github.mimimimineko.luma.data.code
import io.github.mimimimineko.luma.model.GuestWifi
import io.github.mimimimineko.luma.model.WifiLock
import io.github.mimimimineko.luma.ui.item.QrImage

/** 来客に教えるWi-Fi。ここで決めたものが、どの「来客用Wi-Fi」の枠にも出る。 */
@Composable
internal fun GuestSection(app: LumaApp, wifi: GuestWifi, saved: String) {
    Card("共有するWi-Fi") {
        var name by remember(wifi) { mutableStateOf(wifi.name) }
        var lock by remember(wifi) { mutableStateOf(wifi.lock) }
        var hidden by remember(wifi) { mutableStateOf(wifi.hidden) }
        var password by remember { mutableStateOf("") }
        // 別のWi-Fiに変えたときは、前のパスワードを引き継がない。
        val keep = saved.isNotEmpty() && name == wifi.name
        Note("QRコードは、画面を見られる人ならだれでも読み取れます。ルーターに来客用（ゲスト）のWi-Fiがあれば、そちらを入れるのが安心です。")
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Wi-Fiの名前（SSID）") }, singleLine = true)
        Choice("暗号化", WifiLock.entries.map { it to it.label }, lock) { lock = it }
        if (lock != WifiLock.OPEN) OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth(), label = { Text(if (keep) "パスワード（保存済み。変えるときだけ入力）" else "パスワード") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
        Toggle("名前を電波に出していない（ステルス）", hidden) { hidden = it }
        val typed = password.trim()
        val wrong = lock == WifiLock.WPA && typed.isNotEmpty() && typed.length !in 8..64
        if (wrong) Note("WPAのパスワードは8文字以上です。", error = true)
        Buttons {
            Button({
                app.saveGuestWifi(GuestWifi(name, lock, hidden), if (lock == WifiLock.OPEN) "" else typed.ifEmpty { if (keep) null else "" })
                password = ""
            }, enabled = name.isNotBlank() && !wrong && (lock == WifiLock.OPEN || typed.isNotEmpty() || keep)) { Text("保存する") }
            if (wifi.name.isNotBlank()) OutlinedButton({
                app.saveGuestWifi(GuestWifi(), "")
                password = ""
            }) { Text("このWi-Fiを消す") }
        }
    }
    if (wifi.name.isNotBlank()) Card("できたQRコード") {
        val text = wifi.code(saved)
        val code = remember(text) { text?.let(QrCode::of) }
        if (code == null) Note("パスワードを読み出せません。もう一度入れて保存してください。", error = true)
        else {
            QrImage(code, "来客用Wi-FiのQRコード", Modifier.size(220.dp))
            Note("スマホのカメラで読み取って、つながるか確かめてください。画面に出すには、「配置を変える」で「来客用Wi-Fi」の項目を足します。")
        }
    }
}
