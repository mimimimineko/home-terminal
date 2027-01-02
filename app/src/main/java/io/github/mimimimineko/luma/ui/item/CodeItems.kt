package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.QrCode
import io.github.mimimimineko.luma.data.code
import io.github.mimimimineko.luma.model.WifiLock
import kotlin.math.roundToInt

/** これより細かいマスは、画面に近づけても読み取りにくい。 */
private val FINEST = 2.dp

/** QRコード。読み取れるように、テーマによらず白地に黒で描き、まわりの余白も白くする。 */
@Composable
fun QrImage(code: QrCode, label: String, modifier: Modifier = Modifier) = Canvas(modifier.semantics { contentDescription = label }) {
    val all = code.size + QrCode.MARGIN * 2
    val side = size.minDimension
    drawRoundRect(Color.White, size = Size(side, side), cornerRadius = CornerRadius(side / all * 2))
    // マスの境目を画素にそろえる。半端な位置で塗ると、マスのあいだに細い線が見える。
    fun edge(i: Int) = ((i + QrCode.MARGIN) * side / all).roundToInt().toFloat()
    for (y in 0 until code.size) {
        var x = 0
        while (x < code.size) {
            val from = x
            while (x < code.size && code.isBlack(x, y)) x++
            if (x > from) drawRect(Color.Black, Offset(edge(from), edge(y)), Size(edge(x) - edge(from), edge(y + 1) - edge(y))) else x++
        }
    }
}

/** QRコードと、あれば添えることば。横長の枠では横に、ほかでは上に添える。 */
@Composable
private fun ItemScope.Coded(text: String, title: String, label: String, words: (@Composable ColumnScope.(beside: Boolean) -> Unit)?) {
    val code = remember(text) { QrCode.of(text) } ?: return Notice(title, "文字が多すぎて、QRコードにできません")
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        val beside = words != null && maxWidth - maxHeight > cell * 1.6f
        val side: Dp = if (words == null || beside) minOf(maxWidth, maxHeight) else minOf(maxWidth, maxHeight * 0.78f)
        when {
            side / (code.size + QrCode.MARGIN * 2) < FINEST -> Notice(title, "枠を広げると、QRコードが出ます")
            words == null -> QrImage(code, label, Modifier.size(side))
            beside -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(cell * 0.2f), Alignment.CenterVertically) {
                QrImage(code, label, Modifier.size(side))
                Column(Modifier.weight(1f), Arrangement.spacedBy(cell * 0.08f)) { words(true) }
            }
            else -> Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().weight(1f), Arrangement.Center) { words(false) }
                Box(Modifier.align(Alignment.CenterHorizontally)) { QrImage(code, label, Modifier.size(side)) }
            }
        }
    }
}

private const val WIFI = "来客用Wi-Fi"
private const val LONG = 16

@Composable
private fun ItemScope.Wifi(words: (@Composable ColumnScope.(beside: Boolean) -> Unit)?) {
    val wifi = data.settings.guest
    val text = wifi.code(data.guestPassword) ?: return Notice(WIFI, if (wifi.name.isBlank()) "設定でWi-Fiを入れると出ます" else "設定でパスワードを入れ直してください")
    Coded(text, WIFI, "${WIFI}のQRコード", words)
}

@Composable
fun ItemScope.WifiCode() {
    val wifi = data.settings.guest
    val password = data.guestPassword.takeIf { option("password") == "yes" && wifi.lock != WifiLock.OPEN }
    Wifi { beside ->
        if (beside) {
            Words(WIFI, small, tone.muted, bold = false)
            // 名前の途中で折り返すと読みにくいので、長いときだけ折り返す。
            Words(wifi.name, cell * 0.5f, lines = if (wifi.name.length > LONG) 2 else 1)
            if (password != null) {
                Words("パスワード", small, tone.muted, bold = false)
                // 途中で切れると役に立たないので、全部が入るまで小さくする。
                Words(password, cell * 0.4f, lines = if (password.length > LONG) 4 else 1, least = 0.35f)
            }
            if (password == null || item.h >= 4) Words("カメラで読み取ると、つながります", small, tone.muted, bold = false, lines = 3)
        } else {
            Words("Wi-Fi  ${wifi.name}", normal)
            if (password != null) Words(password, small, lines = 2, least = 0.35f)
        }
    }
}

@Composable
fun ItemScope.WifiCodeOnly() = Wifi(null)

@Composable
private fun ItemScope.Text(words: (@Composable ColumnScope.(beside: Boolean) -> Unit)?) {
    val text = option("text").trim()
    if (text.isEmpty()) return Notice("QRコード", "文字を入れると出ます")
    Coded(text, "QRコード", option("title").ifBlank { text }.let { "${it}のQRコード" }, words)
}

@Composable
fun ItemScope.TextCode() {
    val title = option("title").trim()
    val said = title.ifEmpty { option("text").trim() }
    Text { beside -> Words(said, if (title.isEmpty()) normal else if (beside) cell * 0.5f else cell * 0.4f, lines = if (beside) item.h * 2 else 2) }
}

@Composable
fun ItemScope.TextCodeOnly() = Text(null)
