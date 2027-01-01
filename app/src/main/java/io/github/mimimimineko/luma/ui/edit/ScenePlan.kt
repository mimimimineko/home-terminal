package io.github.mimimimineko.luma.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.ui.settings.Choice
import io.github.mimimimineko.luma.ui.settings.Choices
import io.github.mimimimineko.luma.ui.settings.Note
import io.github.mimimimineko.luma.ui.settings.TimeRow
import io.github.mimimimineko.luma.ui.settings.Toggle

/** 時間帯で配置を分けるか。分けるなら、始まる時刻と、ほかの時間帯への上書き。設定と配置画面の両方で使う。 */
@Composable
fun ScenePlan(board: Board, sceneId: String, onChange: (Board) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val names = board.scenes.map { it.id to it.label }
    Toggle("時間帯で配置を分ける", board.split) { split -> onChange(board.copy(allDay = if (split) null else sceneId)) }
    if (!board.split) {
        Choice("1日中使う配置", names, board.allDay) { onChange(board.copy(allDay = it)) }
        return@Column Note("いまは1日中同じ配置です。選んでいない配置も消えずに残り、分ける設定に戻すとまた使えます。")
    }
    for (scene in board.scenes) TimeRow("「${scene.label}」の始まり", scene.startMinute) { v -> onChange(board.updateScene(scene.id) { it.copy(startMinute = v) }) }

    var from by remember(sceneId) { mutableStateOf(sceneId) }
    var to by remember(sceneId) { mutableStateOf(emptySet<String>()) }
    // 上書きの直前と直後。ほかの変更をしたあとは、それごと消してしまうので戻せないようにする。
    var copied by remember { mutableStateOf<Pair<Board, Board>?>(null) }
    fun label(id: String) = names.first { it.first == id }.second
    Choice("この時間帯の配置を", names, from) {
        from = it
        to = to - it
    }
    Choices("この時間帯へ上書きする", names.filter { it.first != from }, to) { to = it }
    Button({
        val next = board.copyScene(from, to)
        copied = board to next
        onChange(next)
        to = emptySet()
    }, enabled = to.isNotEmpty()) {
        Text(if (to.isEmpty()) "上書きする先を選んでください" else "「${label(from)}」の配置を${names.filter { it.first in to }.joinToString("と") { "「${it.second}」" }}へ上書き")
    }
    copied?.takeIf { it.second == board }?.let { (before, _) ->
        Note("上書きしました。")
        OutlinedButton({ onChange(before) }) { Text("上書きする前に戻す") }
    }
}
