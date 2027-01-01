package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.LineFinder
import io.github.mimimimineko.luma.data.StationName
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.ui.item.BoardData
import java.io.IOException

/** 発車標の駅と方面を選ぶ。会社、路線、駅の順に絞る。 */
@Composable
internal fun StationChooser(
    label: String, options: Map<String, String>, data: BoardData, finder: LineFinder, onSettings: () -> Unit, onChange: (Map<String, String>) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val pick = StationOptions.station(options)
    var choosing by remember { mutableStateOf(false) }
    Text(label, style = MaterialTheme.typography.titleMedium)
    Text("${pick.name}駅（${pick.line.name}）", style = MaterialTheme.typography.bodyLarge)
    OutlinedButton({ choosing = !choosing }) { Text(if (choosing) "駅を選ぶのをやめる" else "駅を変える") }
    if (choosing) Stations(pick, finder, onSettings) { new ->
        choosing = false
        // 方面、のりば、方面のことばは、前の駅のものなので外す。
        onChange(options - listOf(StationOptions.DIRECTION, StationOptions.PLATFORM, StationOptions.TOWARD) + (StationOptions.STATION to StationOptions.write(new)))
    }
    val feed = data.stations.tables[pick.id]
    val tables = feed?.value
    when {
        tables == null -> Note(feed?.error ?: "時刻表を読み込むと、方面を選べるようになります。", error = feed?.error != null)
        tables.directions.size > 1 -> Choice(
            "方面", listOf(StationOptions.BOTH to "両方") + tables.directions.map { it to tables.toward(it) },
            options[StationOptions.DIRECTION]?.takeIf { it in tables.directions } ?: StationOptions.BOTH,
        ) { onChange(options + (StationOptions.DIRECTION to it)) }
    }
}

@Composable
private fun Stations(pick: StationPick, finder: LineFinder, onSettings: () -> Unit, onPick: (StationPick) -> Unit) {
    var operator by remember { mutableStateOf(TrainOperator.of(pick.line.operator) ?: TrainOperator.JR_EAST) }
    var line by remember { mutableStateOf<TrainLine?>(pick.line) }
    var lines by remember { mutableStateOf(finder.ready(operator)) }
    var stations by remember { mutableStateOf<List<StationName>>(emptyList()) }
    var filter by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val missing = finder.missing(operator)
    Choice("会社", TrainOperator.entries.map { it to it.label }, operator) {
        operator = it
        line = null
        lines = finder.ready(it)
        stations = emptyList()
        filter = ""
    }
    if (missing != null) {
        Note("${operator.label}の時刻表を出すには、設定の「電車」で「${missing.label}」を入れてください。")
        return OutlinedButton(onSettings) { Text("設定を開く") }
    }
    LaunchedEffect(operator) {
        message = "路線を読み込んでいます"
        message = try {
            lines = finder.lines(operator)
            ""
        } catch (e: IOException) {
            "路線の一覧を読み込めません: ${e.message}"
        }
    }
    val chosen = line
    if (chosen == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (l in lines) LineChip(l, false) { line = l }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineChip(chosen, true) { line = null }
            OutlinedButton({
                line = null
                stations = emptyList()
            }) { Text("路線を変える") }
        }
        LaunchedEffect(chosen.id) {
            message = "駅を読み込んでいます"
            message = try {
                stations = finder.stations(chosen)
                if (stations.isEmpty()) "この路線の駅の一覧は提供されていません" else ""
            } catch (e: IOException) {
                "駅の一覧を読み込めません: ${e.message}"
            }
        }
        if (stations.size > 20) OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth(), label = { Text("駅の名前で絞る") }, singleLine = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in stations.filter { filter.trim() in it.name }) FilterChip(s.id == pick.id, { onPick(StationPick(s.id, s.name, chosen)) }, { Text(s.name) })
        }
    }
    if (message.isNotEmpty()) Note(message)
}
