package io.github.mimimimineko.luma.ui.item

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.mimimimineko.luma.link.PhoneWords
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
