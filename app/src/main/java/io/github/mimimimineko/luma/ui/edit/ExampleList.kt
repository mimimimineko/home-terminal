package io.github.mimimimineko.luma.ui.edit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.theme.LumaTheme

/** [item] が、場面ごとにどう出るかの一覧。本物の表示に見本の情報を渡して描く。 */
@Composable
internal fun ExampleList(item: Item, screen: Screen, theme: LumaTheme, data: BoardData, columns: Int = 1, height: Dp = 130.dp) {
    val kind = ItemKinds.of(item.kind) ?: return
    val view = kind.view(item.view).id
    val fitting = kind.examples.filter { it.fits(view) }
    val shown = rememberShown(fitting.size, kind.id, view)
    CardGrid(fitting, columns) { i, example, modifier ->
        key(example.label) {
            Surface(modifier, MaterialTheme.shapes.medium, Color.White) {
                Column(Modifier.padding(10.dp), Arrangement.spacedBy(6.dp)) {
                    Text(example.label, style = MaterialTheme.typography.titleMedium)
                    if (i < shown) ItemMini(item, screen, theme, example.data(data, item), height, quiet = false) else Box(Modifier.fillMaxWidth().height(height))
                }
            }
        }
    }
}
