package io.github.mimimimineko.luma.ui.settings

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.launch

/** 関係のある設定のまとまり。 */
@Composable
internal fun Card(title: String? = null, content: @Composable () -> Unit) = Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, Color.White) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(10.dp)) {
        if (title != null) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

/**
 * たまにしか変えない設定のまとまり。閉じているときも、いまの値が [summary] に見える。
 * [trouble] なら直すところがあるので、初めから開いておく。
 */
@Composable
internal fun Fold(title: String, summary: String, trouble: Boolean = false, open: Boolean = trouble, lead: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    var shown by rememberSaveable(title) { mutableStateOf(open) }
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, Color.White) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = if (shown) "閉じる" else "開く", role = Role.Button) { shown = !shown }.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 10.dp)
                    .semantics { stateDescription = if (shown) "開いています" else "閉じています" },
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                lead?.invoke()
                Column(Modifier.weight(1f)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = if (trouble) colors.error else colors.onSurfaceVariant)
                }
                Canvas(Modifier.size(16.dp)) {
                    val tip = if (shown) size.height * 0.28f else size.height * 0.72f
                    val ends = size.height - tip
                    for (x in listOf(0f, size.width)) drawLine(colors.onSurfaceVariant, Offset(x, ends), Offset(size.width / 2, tip), 2.5.dp.toPx(), StrokeCap.Round)
                }
            }
            if (shown) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp), Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

@Composable
internal fun Note(text: String, error: Boolean = false) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun Buttons(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
internal fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) = Column {
    Text(label, style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, name) in options) FilterChip(value == selected, { onSelect(value) }, { Text(name) })
    }
}

/** いくつでも選べる [Choice]。 */
@Composable
internal fun <T> Choices(label: String, options: List<Pair<T, String>>, selected: Set<T>, onSelect: (Set<T>) -> Unit) = Column {
    Text(label, style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, name) in options) (value in selected).let { on -> FilterChip(on, { onSelect(if (on) selected - value else selected + value) }, { Text(name) }) }
    }
}

@Composable
internal fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
    Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Switch(checked, onCheckedChange = null)
}

@Composable
internal fun TimeRow(label: String, minute: Int, onChange: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    OutlinedButton({ onChange((minute - 30).mod(24 * 60)) }) { Text("早く") }
    Text("%d:%02d".format(minute / 60, minute % 60), style = MaterialTheme.typography.titleMedium)
    OutlinedButton({ onChange((minute + 30).mod(24 * 60)) }) { Text("遅く") }
}

/** 接続を確かめた結果。 */
internal data class Checked(val ok: Boolean, val words: String)

/** [check] を走らせ、結果を時刻つきのことばにする。 */
internal suspend fun checking(check: suspend () -> String): Checked {
    val at = { LocalTime.now().let { "%d:%02d".format(it.hour, it.minute) } }
    return try {
        check().let { Checked(true, "つながりました（${at()}）: $it") }
    } catch (e: IOException) {
        Checked(false, "つながりません（${at()}）: ${e.message ?: "通信に失敗しました"}")
    }
}

/** 押すとその場で本当に通信して、結果を下に出すボタン。 */
@Composable
internal fun CheckButton(label: String = "接続を確かめる", check: suspend () -> String) = Column {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Checked?>(null) }
    OutlinedButton({
        busy = true
        result = null
        scope.launch {
            result = checking(check)
            busy = false
        }
    }, enabled = !busy) { Text(if (busy) "確かめています" else label) }
    result?.let { Note(it.words, error = !it.ok) }
}
