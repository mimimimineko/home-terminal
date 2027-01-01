package io.github.mimimimineko.luma.ui.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.ui.edit.ExampleList
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.theme.Themes

/** どんなときに、どんなことばや絵が出るかの一覧。画面に置いていない項目も見られる。 */
@Composable
internal fun ExampleSection(config: LumaConfig, data: BoardData) {
    val kinds = ItemKinds.all.filter { it.examples.isNotEmpty() }
    var id by rememberSaveable { mutableStateOf("rain") }
    var view by rememberSaveable { mutableStateOf("words") }
    val kind = kinds.first { it.id == id }
    Card {
        Note("雨が降りそうなときや電車が遅れたときに、画面がどう変わるかを、見本の情報で見られます。")
        Choice("項目", kinds.map { it.id to it.label }, id) { picked ->
            id = picked
            view = kinds.first { it.id == picked }.views.first { v -> ItemKinds.of(picked)!!.examples.any { it.fits(v.id) } }.id
        }
        val views = kind.views.filter { v -> kind.examples.any { it.fits(v.id) } }
        if (views.size > 1) Choice("見せ方", views.map { it.id to it.label }, view) { view = it }
    }
    val item = Item("example", kind.id, 0, 0, kind.w, kind.h, view)
    // 置いてある枠があれば、路線や文字の設定もそれに合わせる。
    val placed = config.board.scenesInUse.flatMap { it.screens }.flatMap { it.items }.flatMap { it.faces }.firstOrNull { it.kind == kind.id }
    BoxWithConstraints { ExampleList(item.copy(options = placed?.options.orEmpty()), Screen("example", emptyList()), Themes.of(config.board.theme), data, if (maxWidth > 560.dp) 2 else 1, 150.dp) }
}
