package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.link.PhoneWords
import io.github.mimimimineko.luma.model.PhoneSign
import java.time.Instant
import java.time.temporal.ChronoUnit

/** 次に鳴る時刻。明日より先なら日も付ける。 */
fun BoardData.nextWords(p: PhoneWords): String {
    val at = p.snoozeUntil ?: p.next?.at ?: return "予定なし"
    val day = Instant.ofEpochMilli(at).atZone(now.zone).toLocalDate()
    val ahead = when (val days = ChronoUnit.DAYS.between(now.toLocalDate(), day)) {
        0L -> ""
        1L -> "明日 "
        else -> if (days < 7) "${"月火水木金土日"[day.dayOfWeek.value - 1]}曜 " else "${day.monthValue}/${day.dayOfMonth} "
    }
    return ahead + clockTime(Instant.ofEpochMilli(at))
}

@Composable
fun ItemScope.PhoneNext() {
    val p = data.phone ?: return Notice("スマホの目覚まし", "設定でつなげます")
    Titled(if (p.trouble) "スマホ ${p.short}" else if (p.snoozeUntil != null) "スヌーズ中" else p.next?.label?.ifBlank { null } ?: "次のアラーム") {
        Big(data.nextWords(p), Modifier.weight(1f), numbers = false, max = cell * 0.9f, fit = listOf("明日 $WIDEST_TIME"))
        if (roomy) Words(p.detail, small, if (p.trouble) tone.ink else tone.muted, bold = p.trouble)
    }
}

/** スマホとつながっているかだけを出す。 */
@Composable
fun ItemScope.PhoneLinkOnly() {
    val p = data.phone ?: return Notice("スマホの目覚まし", "設定でつなげます")
    Titled("スマホ") { Big(p.short, Modifier.weight(1f), numbers = false, max = cell * 0.7f) }
}

val BoardData.phoneBadge: Boolean
    get() = phone != null && when (settings.phone.sign) {
        PhoneSign.ALWAYS -> true
        PhoneSign.TROUBLE -> phone.trouble
        PhoneSign.NEVER -> false
    }

/** [PhoneBadge] が項目に重ならないよう、画面の下に空けておく高さ。 */
val PHONE_BADGE_SPACE = 24.dp

/** 画面の端に出す、つながりの印。どの配置でも見えるように、項目とは別に出す。 */
@Composable
fun PhoneBadge(data: BoardData, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = data.phone?.takeIf { data.phoneBadge } ?: return
    // 色だけに頼らず、ことばでも伝える。
    val light = if (p.trouble) Color(0xFFFF8A4C) else if (p.short == "接続中") Color(0xFF6FD08C) else Color(0xFFE2D38A)
    Box(modifier.clickable(onClickLabel = "スマホとのつながりを開く", onClick = onClick).padding(4.dp), Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color(0xA6101C20)).padding(horizontal = 12.dp).heightIn(min = 28.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).background(light, CircleShape))
            Text("スマホ ${p.short}" + if (p.trouble) "" else "　⏰ ${data.nextWords(p)}", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}
