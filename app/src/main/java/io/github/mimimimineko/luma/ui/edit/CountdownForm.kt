package io.github.mimimimineko.luma.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.CountdownPlan
import io.github.mimimimineko.luma.data.Holidays
import io.github.mimimimineko.luma.data.Repeat
import io.github.mimimimineko.luma.data.Shift
import io.github.mimimimineko.luma.data.jp
import io.github.mimimimineko.luma.ui.settings.Choice
import io.github.mimimimineko.luma.ui.settings.Note
import io.github.mimimimineko.luma.ui.settings.Toggle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

/** カウントダウンする日の決め方。よく使うものから選ぶか、くり返し方を選んで作る。 */
@Composable
internal fun CountdownForm(options: Map<String, String>, today: LocalDate, onChange: (Map<String, String>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val plan = CountdownPlan.read(options) ?: CountdownPlan()
    fun change(next: CountdownPlan) = onChange(options + next.write())

    Text(plan.words, style = MaterialTheme.typography.titleLarge)
    val target = plan.target(today)
    val rest = Holidays.name(target)?.let { "、$it" }.orEmpty()
    Note("次は${target.year}年${target.monthValue}月${target.dayOfMonth}日（${target.dayOfWeek.jp}$rest）" + plan.days(today).let { if (it > 0) "、あと${it}日" else if (it == 0L) "、今日" else "、もう過ぎました" })

    Group("よく使うもの") {
        for ((name, preset) in CountdownPlan.presets) OutlinedButton({ onChange(options + preset.write() + ("name" to name)) }) { Text(name) }
    }
    Choice("くり返し", Repeat.entries.map { it to it.label }, plan.repeat) { change(plan.copy(repeat = it)) }
    when (plan.repeat) {
        Repeat.ONCE, Repeat.YEARLY -> DateButton(plan.date ?: LocalDate.of(today.year + 1, 1, 1), withYear = plan.repeat == Repeat.ONCE) { change(plan.copy(date = it)) }
        Repeat.MONTHLY -> DayStepper(plan.day) { change(plan.copy(day = it)) }
        Repeat.NTH -> {
            Choice("何週目", (1..5).map { it to "第$it" }, plan.nth) { change(plan.copy(nth = it)) }
            Weekdays(plan) { change(it) }
        }
        Repeat.WEEKLY -> Weekdays(plan) { change(it) }
    }
    Choice("土日や祝日に当たったら", Shift.entries.map { it to it.label }, plan.shift) { change(plan.copy(shift = it)) }
    if (plan.shift != Shift.NONE) Toggle("年末年始（12月31日から1月3日）も休みとして数える", plan.yearEnd) { change(plan.copy(yearEnd = it)) }
}

@Composable
private fun Weekdays(plan: CountdownPlan, onChange: (CountdownPlan) -> Unit) =
    Choice("曜日", DayOfWeek.entries.map { it to it.jp }, plan.weekday) { onChange(plan.copy(weekday = it)) }

/** 1日から月末まで。押すたびに1日ずつ動き、よく使う日はすぐ選べる。 */
@Composable
private fun DayStepper(day: Int, onChange: (Int) -> Unit) = Column {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text("毎月の何日", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton({ onChange(day - 1) }, Modifier.semantics { contentDescription = "1日前へ" }, enabled = day > 1) { Text("−") }
        Text(if (day >= CountdownPlan.LAST) "月末" else "${day}日", Modifier.weight(0.6f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 1)
        OutlinedButton({ onChange(day + 1) }, Modifier.semantics { contentDescription = "1日後へ" }, enabled = day < CountdownPlan.LAST) { Text("＋") }
    }
    Group("") { for (d in listOf(5, 10, 15, 20, 25, CountdownPlan.LAST)) Chip(if (d == CountdownPlan.LAST) "月末" else "${d}日", d == day) { onChange(d) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateButton(date: LocalDate, withYear: Boolean, onChange: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text("日付", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton({ open = true }) { Text((if (withYear) "${date.year}年" else "") + "${date.monthValue}月${date.dayOfMonth}日") }
    }
    if (!open) return
    // DatePicker は協定世界時の0時で日付を表す。
    val picker = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        { open = false },
        confirmButton = {
            TextButton({
                picker.selectedDateMillis?.let { onChange(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                open = false
            }) { Text("決める") }
        },
        dismissButton = { TextButton({ open = false }) { Text("やめる") } },
    ) { DatePicker(picker, title = null) }
}
