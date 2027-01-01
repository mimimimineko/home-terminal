package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.LineFinder
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.data.TrainOptions
import io.github.mimimimineko.luma.data.argb
import io.github.mimimimineko.luma.data.sign
import java.io.IOException

/** 路線の名前に、路線カラーの帯と記号を添えたボタン。 */
@Composable
internal fun LineChip(line: TrainLine, selected: Boolean, onClick: () -> Unit) = FilterChip(
    selected, onClick, { Text(line.sign.let { if (it.isEmpty()) line.name else "$it ${line.name}" }) },
    leadingIcon = { ColorBar(line) },
)

@Composable
internal fun ColorBar(line: TrainLine, modifier: Modifier = Modifier.size(7.dp, 22.dp)) =
    Box(modifier.background(line.argb?.let { Color(it) } ?: MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)))

/** 会社を選んでから、その路線を選ぶ。[saves] は、トークンを入れ直したときに読み直すための番号。 */
@Composable
internal fun LineChooser(finder: LineFinder, chosen: List<TrainLine>, saves: Int = 0, onToggle: (TrainLine) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    var operator by remember { mutableStateOf(chosen.lastOrNull()?.let { TrainOperator.of(it.operator) } ?: TrainOperator.TOEI) }
    var filter by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    Choice("会社", TrainOperator.entries.filter { it.status != null }.map { it to it.label }, operator) {
        operator = it
        filter = ""
    }
    key(operator) {
        var found by remember { mutableStateOf(finder.ready(operator)) }
        LaunchedEffect(saves) {
            val missing = finder.missing(operator)
            if (missing != null) {
                message = "${operator.label}の路線を${if (found.isEmpty()) "出す" else "すべて出し、運行状況を見る"}には、設定の「電車」で「${missing.label}」を入れてください。"
                return@LaunchedEffect
            }
            message = "路線を読み込んでいます"
            message = try {
                found = finder.lines(operator)
                if (found.isEmpty()) "この会社の路線の一覧は届きませんでした" else ""
            } catch (e: IOException) {
                "路線の一覧を読み込めません: ${e.message}"
            }
        }
        if (found.size > 20) OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth(), label = { Text("路線の名前で絞る") }, singleLine = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (line in found.filter { filter.trim() in it.name }) LineChip(line, chosen.any { it.id == line.id }) { onToggle(line) }
        }
    }
    if (message.isNotEmpty()) Note(message)
}

/** 配置画面で、選んだ枠だけの路線を決める。 */
@Composable
internal fun FrameLines(
    label: String, list: List<TrainLine>, options: Map<String, String>, finder: LineFinder,
    onEditList: () -> Unit, onChange: (Map<String, String>) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val own = TrainOptions.lines(options)
    var adding by remember { mutableStateOf(false) }
    fun save(lines: List<TrainLine>) {
        // リストの並びに合わせ、リストにない路線はうしろに置く。
        val order = list.map { it.id }
        onChange(options + (TrainOptions.LINES to TrainOptions.write(lines.sortedBy { l -> order.indexOf(l.id).let { if (it < 0) order.size else it } })))
    }
    fun toggle(line: TrainLine) = own.orEmpty().let { all -> save(if (all.any { it.id == line.id }) all.filter { it.id != line.id } else all + line) }

    Text(label, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(own == null, {
            adding = false
            onChange(options - TrainOptions.LINES)
        }, { Text("リストの全部") })
        FilterChip(own != null, { if (own == null) save(list) }, { Text("この枠で選ぶ") })
    }
    if (own != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (line in (list + own).distinctBy { it.id }) LineChip(line, own.any { it.id == line.id }) { toggle(line) }
        }
        OutlinedButton({ adding = !adding }) { Text(if (adding) "リストにない路線を閉じる" else "＋ リストにない路線を足す") }
        if (adding) LineChooser(finder, own, onToggle = ::toggle)
    }
    OutlinedButton(onEditList) { Text("路線のリストを編集") }
}
