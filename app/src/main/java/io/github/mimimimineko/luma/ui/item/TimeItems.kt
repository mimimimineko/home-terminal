package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.delay

private fun ZonedDateTime.clockText() = "%d:%02d".format(hour, minute)
internal fun LocalDate.weekday(): String = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.JAPANESE)
internal fun LocalDate.shortWeekday(): String = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.JAPANESE)

@Composable
fun ItemScope.ClockDigits() = Box(Modifier.fillMaxSize(), Alignment.CenterStart) {
    // 画面の幅いっぱいに置いた時計は、中央にそろえる。
    Big(data.now.clockText(), align = if (item.w >= 10) TextAlign.Center else TextAlign.Start, fit = listOf(WIDEST_TIME))
}

@Composable
fun ItemScope.ClockSeconds() {
    val clock = LocalClock.current
    val time by produceState(clock.instant().atZone(data.now.zone), clock) {
        while (true) {
            value = clock.instant().atZone(data.now.zone)
            delay(1000L - clock.millis() % 1000)
        }
    }
    Box(Modifier.fillMaxSize(), Alignment.CenterStart) { Big("%s:%02d".format(time.clockText(), time.second), fit = listOf("$WIDEST_TIME:00")) }
}

@Composable
fun ItemScope.ClockHands() = Canvas(Modifier.fillMaxSize()) {
    val r = size.minDimension / 2
    val line = r * 0.05f
    drawCircle(tone.ink, r - line, style = Stroke(line))
    repeat(12) {
        rotate(it * 30f) { drawLine(tone.ink, Offset(center.x, center.y - r * 0.86f), Offset(center.x, center.y - r * (if (it % 3 == 0) 0.72f else 0.79f)), line) }
    }
    val now = data.now
    rotate((now.hour % 12 + now.minute / 60f) * 30f) { drawLine(tone.ink, center, Offset(center.x, center.y - r * 0.48f), line * 2f, StrokeCap.Round) }
    rotate(now.minute * 6f) { drawLine(tone.ink, center, Offset(center.x, center.y - r * 0.68f), line * 1.3f, StrokeCap.Round) }
}

@Composable
fun ItemScope.DateFull() {
    val date = data.now.toLocalDate()
    Box(Modifier.fillMaxSize(), Alignment.CenterStart) {
        Big("${date.monthValue}月${date.dayOfMonth}日 ${date.weekday()}", numbers = false, max = cell * 0.62f, fit = listOf("00月00日 ${date.weekday()}"))
    }
}

@Composable
fun ItemScope.DateWeekday() = Box(Modifier.fillMaxSize(), Alignment.CenterStart) {
    Big(data.now.toLocalDate().weekday(), numbers = false, max = cell)
}

@Composable
fun ItemScope.WorldClock() {
    val id = item.options["zone"].orEmpty().ifBlank { "Europe/London" }
    val zone = try {
        ZoneId.of(id.trim())
    } catch (e: DateTimeException) {
        return Notice("世界時計", "都市の名前が違います")
    }
    val city = zone.id.substringAfterLast('/').replace('_', ' ')
    Titled(city) { Big(data.now.withZoneSameInstant(zone).clockText(), Modifier.weight(1f), max = cell * 1.4f, fit = listOf(WIDEST_TIME)) }
}

@Composable
fun ItemScope.Countdown() {
    val name = item.options["name"].orEmpty().ifBlank { "お正月" }
    val today = data.now.toLocalDate()
    val target = try {
        item.options["date"]?.ifBlank { null }?.let { LocalDate.parse(it.trim()) } ?: LocalDate.of(today.year + 1, 1, 1)
    } catch (e: DateTimeException) {
        return Notice(name, "日付は 2027-05-01 の形で")
    }
    val days = ChronoUnit.DAYS.between(today, target)
    Titled(if (days >= 0) "${name}まで" else "${name}から") {
        Big(if (days == 0L) "今日" else "${kotlin.math.abs(days)}日", Modifier.weight(1f), numbers = false, max = cell * 1.1f)
    }
}

@Composable
fun ItemScope.FreeText() = Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
    Big(item.options["text"].orEmpty().ifBlank { "おかえり" }, numbers = false, max = cell * 1.2f)
}
