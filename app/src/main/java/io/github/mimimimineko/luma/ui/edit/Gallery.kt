package io.github.mimimimineko.luma.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.model.Template
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.settings.Note
import io.github.mimimimineko.luma.ui.theme.Themes

/** 画面のひな形の一覧。いまのテーマと、いま届いている情報で描くので、選んだあとの姿がそのまま見える。 */
@Composable
internal fun Gallery(state: EditorState, data: BoardData, wide: Boolean, start: Template?, onClose: () -> Unit) = Surface(Modifier.fillMaxSize()) {
    val theme = Themes.of(state.board.theme)
    var group by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(start) }
    BackHandler { if (open != null) open = null else onClose() }
    Column(Modifier.fillMaxSize().padding(if (wide) 16.dp else 12.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(open?.name ?: "画面のひな形", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            if (open != null) OutlinedButton({ open = null }) { Text("一覧へ") }
            OutlinedButton(onClose) { Text("やめる") }
        }
        val chosen = open
        if (chosen != null) Chosen(state, chosen, data, wide, onClose) else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Chip("すべて", group == null) { group = null }
                for (g in Templates.groups) Chip(g, g == group) { group = g }
            }
            val all = Templates.all.filter { group == null || it.group == group }
            LazyVerticalGrid(GridCells.Adaptive(if (wide) 260.dp else 160.dp), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 何枚かの組は、並べて見せるために1段を使う。
                items(all, { it.name }, { GridItemSpan(if (it.screens.size > 1) maxLineSpan else 1) }) { t ->
                    MiniCard(t.name, false, { open = t }, note = t.note) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            t.screens.forEachIndexed { i, s -> ScreenMini(s, i, theme, data, Modifier.weight(1f)) }
                            if (wide) repeat((4 - t.screens.size).takeIf { t.screens.size > 1 } ?: 0) { Row(Modifier.weight(1f)) {} }
                        }
                    }
                }
            }
        }
    }
}

/** 選んだひな形を大きく見せ、どこに使うかを決める。 */
@Composable
private fun Chosen(state: EditorState, template: Template, data: BoardData, wide: Boolean, onDone: () -> Unit) {
    var page by remember(template) { mutableIntStateOf(0) }
    val theme = Themes.of(state.board.theme)
    val many = template.screens.size > 1
    fun done(action: () -> Unit) {
        action()
        onDone()
    }
    val picture = @Composable { modifier: Modifier ->
        Column(modifier, Arrangement.spacedBy(10.dp)) {
            ScreenMini(template.screens[page], page, theme, data)
            if (many) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                template.screens.forEachIndexed { i, s -> MiniCard("${i + 1}枚目", i == page, { page = i }, Modifier.width(if (wide) 150.dp else 80.dp)) { ScreenMini(s, i, theme, data) } }
            }
        }
    }
    val actions = @Composable { modifier: Modifier ->
        Column(modifier, Arrangement.spacedBy(10.dp)) {
            Text(template.note, style = MaterialTheme.typography.bodyLarge)
            if (many) {
                Note(template.screens.joinToString("、", "順に切り替わります（", "）") { stayWords(it.staySeconds) })
                Button({ done { state.addTemplate(template.screens) } }, Modifier.fillMaxWidth()) { Text("いまの画面のうしろに足す") }
                OutlinedButton({ done { state.replaceAll(template.screens) } }, Modifier.fillMaxWidth()) { Text(if (state.board.split) "「${state.scene.label}」の画面をぜんぶ入れ替える" else "いまの画面をぜんぶ入れ替える") }
            } else {
                Button({ done { state.useTemplate(template.screens.single()) } }, Modifier.fillMaxWidth()) { Text("いまの画面と置き換える") }
                OutlinedButton({ done { state.addTemplate(template.screens) } }, Modifier.fillMaxWidth()) { Text("新しい画面として足す") }
            }
            Note("あとから項目ごとに直せます。「元に戻す」で、選ぶ前に戻ります。")
        }
    }
    if (wide) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp)) {
        picture(Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = 900.dp))
        actions(Modifier.width(320.dp))
    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
        picture(Modifier.fillMaxWidth())
        actions(Modifier.fillMaxWidth())
    }
}
