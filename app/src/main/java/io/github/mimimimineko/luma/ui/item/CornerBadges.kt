package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.device.Battery
import io.github.mimimimineko.luma.device.NetworkKind
import io.github.mimimimineko.luma.device.NetworkState
import io.github.mimimimineko.luma.link.PhoneWords
import io.github.mimimimineko.luma.model.CornerSign

private fun CornerSign.shows(trouble: Boolean) = this == CornerSign.ALWAYS || (this == CornerSign.TROUBLE && trouble)

private val BoardData.phoneSign: PhoneWords? get() = phone?.takeIf { settings.phone.sign.shows(it.trouble) }
private val BoardData.networkSign: NetworkState? get() = device.network?.takeIf { settings.networkSign.shows(it.trouble) }
private val BoardData.batterySign: Battery? get() = device.battery?.takeIf { settings.batterySign.shows(it.low) }

/** 画面の端に出す札が1つでもあるか。 */
val BoardData.cornerBadges: Boolean get() = phoneSign != null || networkSign != null || batterySign != null

/** [CornerBadges] が項目に重ならないよう、画面の下に空けておく高さ。 */
val CORNER_BADGE_SPACE = 24.dp

private val GOOD = Color(0xFF6FD08C)
private val WAITING = Color(0xFFE2D38A)
private val TROUBLE = Color(0xFFFF8A4C)

/**
 * 画面の端に出す、スマホとのつながりと、この端末の通信と電池。どの配置でも見えるように、項目とは別に出す。
 * [compact] は幅の狭い画面で、絵で分かることばを省く。
 */
@Composable
fun CornerBadges(data: BoardData, compact: Boolean, onPhone: () -> Unit, onDevice: () -> Unit, modifier: Modifier = Modifier) = Row(modifier) {
    val network = data.networkSign
    val battery = data.batterySign
    if (network != null || battery != null) {
        val told = listOfNotNull("この端末", network?.detail, battery?.let { "電池 ${it.detail}" }).joinToString("、")
        Badge("この端末の状態を開く", onDevice, Modifier.semantics { contentDescription = told }) {
            // スマホの札と並んだときに、どちらの端末のことか分かるようにする。
            if (!compact) Label("Luma")
            if (network != null) {
                NetworkMark(network)
                if (!compact || network.trouble || network.kind != NetworkKind.WIFI) Label(if (compact && network.kind == NetworkKind.WIFI) "ネットなし" else network.short, network.trouble)
            }
            if (battery != null) {
                BatteryMark(battery)
                Label("${battery.percent}%", battery.low)
            }
        }
    }
    data.phoneSign?.let { p ->
        val linked = p.short == "接続中"
        // 狭い画面で2つ並ぶと、次に鳴る時刻が切れてしまう。ことばのほうを省く。
        val brief = compact && (network != null || battery != null)
        val words = when {
            p.trouble || (brief && !linked) -> "スマホ ${p.short}"
            brief -> "⏰ ${data.nextWords(p)}"
            else -> "スマホ ${p.short}　⏰ ${data.nextWords(p)}"
        }
        Badge("スマホとのつながりを開く", onPhone, Modifier.weight(1f, fill = false).semantics { if (brief) contentDescription = "スマホ ${p.short}、次のアラーム ${data.nextWords(p)}" }) {
            // 色だけに頼らず、ことばでも伝える。
            Box(Modifier.size(9.dp).background(if (p.trouble) TROUBLE else if (linked) GOOD else WAITING, CircleShape))
            Label(words)
        }
    }
}

@Composable
private fun Badge(opens: String, onClick: () -> Unit, modifier: Modifier, content: @Composable RowScope.() -> Unit) =
    Box(modifier.clickable(onClickLabel = opens, onClick = onClick).padding(4.dp), Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color(0xD9101C20)).padding(horizontal = 12.dp).heightIn(min = 28.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content,
        )
    }

@Composable
private fun Label(text: String, trouble: Boolean = false) =
    Text(text, color = if (trouble) TROUBLE else Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Wi-Fi は電波の強さを弧の数で描く。ほかの通信は、つながっているかを点の色で示す。 */
@Composable
private fun NetworkMark(network: NetworkState) {
    val color = if (network.trouble) TROUBLE else Color.White
    if (network.kind != NetworkKind.WIFI) return Box(Modifier.size(9.dp).background(if (network.trouble) TROUBLE else GOOD, CircleShape))
    val level = network.level ?: 4
    Canvas(Modifier.size(18.dp, 14.dp)) {
        val foot = Offset(size.width / 2, size.height - 2.dp.toPx())
        drawCircle(color.copy(alpha = if (level >= 1) 1f else 0.3f), 1.8.dp.toPx(), foot)
        for (ring in 1..3) {
            val r = ring * 3.8.dp.toPx()
            drawArc(
                color.copy(alpha = if (level > ring) 1f else 0.3f), 225f, 90f, false,
                foot - Offset(r, r), Size(r * 2, r * 2), style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

/** 残りを中身の長さで描く。充電しているあいだは稲妻を重ねる。 */
@Composable
private fun BatteryMark(battery: Battery) {
    val color = if (battery.low) TROUBLE else if (battery.charging) GOOD else Color.White
    Canvas(Modifier.size(25.dp, 13.dp)) {
        val line = 1.4.dp.toPx()
        val body = Size(size.width - 3.dp.toPx(), size.height)
        drawRoundRect(color, Offset(line / 2, line / 2), Size(body.width - line, body.height - line), CornerRadius(3.dp.toPx()), Stroke(line))
        drawRoundRect(color, Offset(body.width + 0.8.dp.toPx(), size.height * 0.32f), Size(2.dp.toPx(), size.height * 0.36f), CornerRadius(1.dp.toPx()))
        val gap = line * 2
        drawRoundRect(color, Offset(gap, gap), Size((body.width - gap * 2) * battery.percent / 100f, body.height - gap * 2), CornerRadius(1.2.dp.toPx()))
        if (battery.charging) {
            val bolt = Path().apply {
                listOf(0.58f to 0.08f, 0.34f to 0.56f, 0.49f to 0.56f, 0.42f to 0.92f, 0.66f to 0.44f, 0.51f to 0.44f)
                    .forEachIndexed { i, (x, y) -> if (i == 0) moveTo(body.width * x, body.height * y) else lineTo(body.width * x, body.height * y) }
                close()
            }
            // 中身の色に埋もれないよう、暗いふちを付ける。
            drawPath(bolt, Color(0xFF101C20), style = Stroke(2.4.dp.toPx()))
            drawPath(bolt, Color.White)
        }
    }
}
