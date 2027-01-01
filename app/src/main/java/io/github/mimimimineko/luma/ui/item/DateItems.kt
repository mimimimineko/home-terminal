package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.github.mimimimineko.luma.data.Holidays
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 日付の書き方。何を出すか（見せ方）と、どう書くか（年、数字、曜日）を分けて、どの組み合わせでも出せるようにする。
 */
internal class DateStyle(private val options: Map<String, String>) {
    private val form = options["form"] ?: "kanji"

    /** 令和の年。端末の暦が古くても正しく出るよう、自分で数える。 */
    private val era = options["year"] == "era"

    fun year(d: LocalDate): String {
        val reiwa = d.year - 2018
        return if (era && reiwa >= 1) "令和${if (reiwa == 1) "元" else "$reiwa"}年" else if (form == "kanji" || era) "${d.year}年" else "${d.year}"
    }

    fun monthDay(d: LocalDate): String = when (form) {
        "slash" -> "${d.monthValue}/${d.dayOfMonth}"
        "dot" -> "%02d.%02d".format(d.monthValue, d.dayOfMonth)
        "english" -> "${d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${d.dayOfMonth}"
        else -> "${d.monthValue}月${d.dayOfMonth}日"
    }

    fun day(d: LocalDate): String = if (form == "kanji") "${d.dayOfMonth}日" else "${d.dayOfMonth}"

    fun yearMonthDay(d: LocalDate): String = when {
        form == "english" && !era -> "${monthDay(d)}, ${year(d)}"
        form == "slash" && !era -> "${year(d)}/${monthDay(d)}"
        form == "dot" && !era -> "${year(d)}.${monthDay(d)}"
        else -> year(d) + monthDay(d)
    }

    fun weekday(d: LocalDate): String = when (options["week"]) {
        "short" -> d.shortWeekday()
        "paren" -> "（${d.shortWeekday()}）"
        "english" -> d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        "en3" -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        else -> d.weekday()
    }

    fun join(date: String, d: LocalDate) = date + (if (options["week"] == "paren") "" else " ") + weekday(d)
}

/** 日付を1行で。祝日の名前を出す設定なら、祝日だけ下に添える。 */
@Composable
private fun ItemScope.DateLine(max: Float = 1f, text: DateStyle.(LocalDate) -> String) {
    val date = data.now.toLocalDate()
    val style = DateStyle(item.options)
    val holiday = Holidays.name(date)?.takeIf { option("holiday") == "yes" }
    // 1けたの日から2けたの日に変わっても、大きさを変えない。
    val widest = LocalDate.of(date.year, date.month, 28)
    val wide = style.text(widest)
    Column(Modifier.fillMaxSize(), Arrangement.Center) {
        Box(Modifier.weight(1f, fill = false)) { Big(style.text(date), numbers = false, max = cell * max, fit = if (date.dayOfWeek == widest.dayOfWeek) listOf(wide) else emptyList()) }
        if (holiday != null) Words(holiday, small, tone.muted, bold = false)
    }
}

@Composable
fun ItemScope.DateFull() = DateLine(0.62f) { join(monthDay(it), it) }

@Composable
fun ItemScope.DateMonthDay() = DateLine { monthDay(it) }

@Composable
fun ItemScope.DateWeekday() = DateLine { weekday(it) }

@Composable
fun ItemScope.DateYearFull() = DateLine(0.62f) { join(yearMonthDay(it), it) }

@Composable
fun ItemScope.DateYear() = DateLine(0.8f) { yearMonthDay(it) }

@Composable
fun ItemScope.DateYearOnly() = DateLine { year(it) }

@Composable
fun ItemScope.DateDay() = DateLine(3f) { day(it) }

/** 日めくり。月、大きな日、曜日を縦に置く。 */
@Composable
fun ItemScope.DateLeaf() {
    val date = data.now.toLocalDate()
    val style = DateStyle(item.options)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        val line = if (item.h >= 3) cell * 0.42f else small
        Words(if (option("form") == "english") date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) else "${date.monthValue}月", line, align = TextAlign.Center)
        Big("${date.dayOfMonth}", Modifier.weight(1f), align = TextAlign.Center, fit = listOf("00"))
        Words(listOfNotNull(style.weekday(date), Holidays.name(date)?.takeIf { option("holiday") == "yes" }).joinToString(" "), line, align = TextAlign.Center)
    }
}

/** 月のカレンダー。低い枠では今週だけにする。今日は塗り、休みの日は淡くする。 */
@Composable
fun ItemScope.DateCalendar() {
    val today = data.now.toLocalDate()
    val sunday = option("start") != "monday"
    fun head(d: LocalDate) = d.minusDays((if (sunday) d.dayOfWeek.value % 7 else d.dayOfWeek.value - 1).toLong())
    val whole = item.h >= 3
    val first = head(if (whole) today.withDayOfMonth(1) else today)
    val weeks = if (whole) (ChronoUnit.DAYS.between(first, today.withDayOfMonth(today.lengthOfMonth())) / 7 + 1).toInt() else 1
    val line = minOf(cell * ((item.h - 0.5f) / (weeks + 2) * 0.62f), cell * item.w / 7 * 0.5f)
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        if (whole) Words("${today.monthValue}月" + (Holidays.name(today)?.let { "　$it" } ?: ""), line * 1.15f)
        Row(Modifier.fillMaxWidth()) {
            for (i in 0L..6L) Words(first.plusDays(i).shortWeekday(), line * 0.8f, tone.muted, bold = false, align = TextAlign.Center, modifier = Modifier.weight(1f))
        }
        for (w in 0 until weeks) Row(Modifier.fillMaxWidth()) {
            for (i in 0..6) {
                val d = first.plusDays(w * 7L + i)
                val now = d == today
                Box(Modifier.weight(1f), Alignment.Center) {
                    Box(if (now) Modifier.background(tone.ink, RoundedCornerShape(line * 0.3f)) else Modifier, Alignment.Center) {
                        // 前後の月の日は、場所だけ空ける。
                        Words(
                            if (whole && d.month != today.month) "" else " ${d.dayOfMonth} ", line,
                            if (now) reverse else if (Holidays.isRest(d)) tone.ink.copy(alpha = 0.6f) else tone.ink, bold = now || !Holidays.isRest(d), align = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ItemScope.NextHoliday() {
    val today = data.now.toLocalDate()
    val (date, name) = Holidays.name(today)?.let { today to it } ?: Holidays.next(today)
    val days = ChronoUnit.DAYS.between(today, date)
    Titled(if (days == 0L) "今日は祝日" else "次の祝日まで${days}日") {
        Big(name, Modifier.weight(1f), numbers = false, max = cell * 0.7f)
        if (roomy) Words("${date.monthValue}月${date.dayOfMonth}日（${date.shortWeekday()}）", small, tone.muted, bold = false)
    }
}
