package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import io.github.mimimimineko.luma.data.CountdownPlan
import io.github.mimimimineko.luma.data.Repeat
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

/** 時刻の書き方。[half] なら12時間で、午前と午後を別に出す。[zero] なら1けたの時に0を付ける。 */
private class ClockStyle(val half: Boolean, val zero: Boolean) {
    fun text(t: ZonedDateTime) = (if (half) t.hour % 12 else t.hour).let { (if (zero) "%02d" else "%d").format(it) } + ":%02d".format(t.minute)
    fun side(t: ZonedDateTime) = if (!half) null else if (t.hour < 12) "午前" else "午後"
}

private val ItemScope.clockStyle get() = ClockStyle(option("hours") == "12", option("zero") == "yes")

internal fun LocalDate.weekday(): String = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.JAPANESE)
internal fun LocalDate.shortWeekday(): String = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.JAPANESE)

@Composable
fun ItemScope.ClockDigits() = Digits(data.now, listOf(WIDEST_TIME)) { it }

/** 時計。12時間のときは、左に午前か午後を添える。 */
@Composable
private fun ItemScope.Digits(time: ZonedDateTime, fit: List<String>, modifier: Modifier = Modifier.fillMaxSize(), decorate: (String) -> String) {
    val side = clockStyle.side(time)
    Row(modifier, Arrangement.spacedBy(cell * 0.2f), Alignment.CenterVertically) {
        if (side != null) Words(side, cell * (item.h * 0.22f).coerceIn(0.3f, 0.7f))
        // 画面の幅いっぱいに置いた時計は、中央にそろえる。
        Big(decorate(clockStyle.text(time)), Modifier.weight(1f), align = if (item.w >= 10 && side == null) TextAlign.Center else TextAlign.Start, fit = fit)
    }
}

@Composable
fun ItemScope.ClockSeconds() {
    val time = rememberSecond()
    Box(Modifier.fillMaxSize(), Alignment.CenterStart) { Digits(time, listOf("$WIDEST_TIME:00"), Modifier.fillMaxWidth()) { "$it:%02d".format(time.second) } }
}

@Composable
private fun ItemScope.rememberSecond(): ZonedDateTime {
    val clock = LocalClock.current
    val time by produceState(clock.instant().atZone(data.now.zone), clock) {
        while (true) {
            value = clock.instant().atZone(data.now.zone)
            delay(1000L - clock.millis() % 1000)
        }
    }
    return time
}

/** 時刻の下に日付を添える。 */
@Composable
fun ItemScope.ClockWithDate() = Column(Modifier.fillMaxSize()) {
    Digits(data.now, listOf(WIDEST_TIME), Modifier.weight(1f).fillMaxWidth()) { it }
    val date = data.now.toLocalDate()
    Words("${date.monthValue}月${date.dayOfMonth}日 ${date.weekday()}", cell * (item.h * 0.13f).coerceIn(0.27f, 0.62f), fit = listOf("00月00日 ${date.weekday()}"))
}

@Composable
fun ItemScope.ClockHandsSeconds() = rememberSecond().let { Hands(it, it.second) }

@Composable
fun ItemScope.ClockHands() = Hands(data.now, null)

@Composable
private fun ItemScope.Hands(now: ZonedDateTime, second: Int?) = Canvas(Modifier.fillMaxSize()) {
    val r = size.minDimension / 2
    val line = r * 0.05f
    drawCircle(tone.ink, r - line, style = Stroke(line))
    repeat(12) {
        rotate(it * 30f) { drawLine(tone.ink, Offset(center.x, center.y - r * 0.86f), Offset(center.x, center.y - r * (if (it % 3 == 0) 0.72f else 0.79f)), line) }
    }
    rotate((now.hour % 12 + now.minute / 60f) * 30f) { drawLine(tone.ink, center, Offset(center.x, center.y - r * 0.48f), line * 2f, StrokeCap.Round) }
    rotate(now.minute * 6f) { drawLine(tone.ink, center, Offset(center.x, center.y - r * 0.68f), line * 1.3f, StrokeCap.Round) }
    if (second != null) rotate(second * 6f) { drawLine(tone.ink, Offset(center.x, center.y + r * 0.14f), Offset(center.x, center.y - r * 0.76f), line * 0.5f, StrokeCap.Round) }
}

/** よく使う都市。ほかの都市は、タイムゾーンの名前で入れられる。 */
val CITIES = listOf(
    "Europe/London" to "ロンドン", "Europe/Paris" to "パリ", "Europe/Berlin" to "ベルリン", "America/New_York" to "ニューヨーク", "America/Los_Angeles" to "ロサンゼルス",
    "America/Chicago" to "シカゴ", "Pacific/Honolulu" to "ホノルル", "Asia/Seoul" to "ソウル", "Asia/Shanghai" to "上海", "Asia/Taipei" to "台北",
    "Asia/Bangkok" to "バンコク", "Asia/Singapore" to "シンガポール", "Asia/Kolkata" to "デリー", "Asia/Dubai" to "ドバイ", "Australia/Sydney" to "シドニー", "Asia/Tokyo" to "東京",
)

@Composable
private fun ItemScope.World(content: @Composable ItemScope.(ZonedDateTime, String) -> Unit) {
    val id = option("zone").trim().ifEmpty { "Europe/London" }
    val zone = try {
        ZoneId.of(id)
    } catch (e: DateTimeException) {
        return Notice("世界時計", "都市の名前が違います")
    }
    content(data.now.withZoneSameInstant(zone), CITIES.firstOrNull { it.first == id }?.second ?: zone.id.substringAfterLast('/').replace('_', ' '))
}

@Composable
fun ItemScope.WorldClock() = World { time, city -> Titled(city) { Digits(time, listOf(WIDEST_TIME), Modifier.weight(1f).fillMaxWidth()) { it } } }

@Composable
fun ItemScope.WorldDate() = World { time, city ->
    val ahead = (time.offset.totalSeconds - data.now.offset.totalSeconds) / 60
    val hours = kotlin.math.abs(ahead).let { "${it / 60}時間" + if (it % 60 == 0) "" else "${it % 60}分" }
    Titled(city) {
        Digits(time, listOf(WIDEST_TIME), Modifier.weight(1f).fillMaxWidth()) { it }
        Words("${time.monthValue}/${time.dayOfMonth}（${time.toLocalDate().shortWeekday()}）　" + if (ahead == 0) "時差なし" else hours + if (ahead > 0) "進み" else "遅れ", small, tone.muted, bold = false)
    }
}

/** 今日から見た日数。過ぎた日は「から」で数える。 */
@Composable
private fun ItemScope.Counting(content: @Composable ItemScope.(title: String, days: String, target: LocalDate) -> Unit) {
    val plan = CountdownPlan.read(item.options)
    val name = option("name").ifBlank { if (plan == null || plan.repeat == Repeat.ONCE && plan.date == null) "お正月" else plan.words.substringBefore('（') }
    if (plan == null) return Notice(name, "日付を選び直してください")
    val today = data.now.toLocalDate()
    val days = plan.days(today)
    content(if (days >= 0) "${name}まで" else "${name}から", if (days == 0L) "今日" else "${kotlin.math.abs(days)}日", plan.target(today))
}

@Composable
fun ItemScope.Countdown() = Counting { title, days, _ -> Titled(title) { Big(days, Modifier.weight(1f), numbers = false, max = cell * 1.1f) } }

@Composable
fun ItemScope.CountdownWithDate() = Counting { title, days, target ->
    Titled(title) {
        Big(days, Modifier.weight(1f), numbers = false, max = cell * 1.1f)
        val year = if (target.year == data.now.year) "" else "${target.year}年"
        Words("$year${target.monthValue}月${target.dayOfMonth}日（${target.shortWeekday()}）", small, tone.muted, bold = false)
    }
}
