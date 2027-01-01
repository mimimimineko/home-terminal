package io.github.mimimimineko.luma.ui.edit

import io.github.mimimimineko.luma.ui.theme.Themes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.model.FrameTemplate
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.ShowWhen
import io.github.mimimimineko.luma.ui.LoneTile
import io.github.mimimimineko.luma.ui.ScreenView
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.LocalClock
import io.github.mimimimineko.luma.ui.item.LocalStill
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.theme.LumaTheme
import java.time.Clock

/** 見本を描くときの、もとの画面の大きさとマスの大きさ。 */
private val FULL = DpSize(1280.dp, 800.dp)
private val CELL = DpSize(FULL.width / 12, FULL.height / 8)

internal val SCREEN_RATIO = FULL.width / FULL.height
internal fun frameRatio(frame: FrameTemplate) = CELL.width * frame.w / (CELL.height * frame.h)

/** 中身を [full] の大きさで描き、場所に入るまで縮めて見せる。文字の大きさや余白の割合は、本物の画面と同じになる。 */
@Composable
private fun Shrunk(full: DpSize, modifier: Modifier, data: BoardData, quiet: Boolean, rounded: Boolean, content: @Composable () -> Unit) = BoxWithConstraints(modifier, Alignment.Center) {
    val real = LocalDensity.current
    val scale = minOf(maxWidth / full.width, maxHeight / full.height)
    // 見本がいくつも並ぶので、秒ごとには動かさない。
    val still = remember(data.now) { Clock.fixed(data.now.toInstant(), data.now.zone) }
    Box(Modifier.size(full.width * scale, full.height * scale).then(if (rounded) Modifier.clip(MaterialTheme.shapes.small) else Modifier).then(if (quiet) Modifier.clearAndSetSemantics {} else Modifier)) {
        CompositionLocalProvider(LocalDensity provides Density(real.density * scale, 1f), LocalClock provides still, LocalStill provides true) {
            Box(Modifier.requiredSize(full).clipToBounds()) { content() }
        }
    }
}

/** 画面まるごとの縮小見本。 */
@Composable
internal fun ScreenMini(screen: Screen, index: Int, theme: LumaTheme, data: BoardData, modifier: Modifier = Modifier, rounded: Boolean = true) =
    Shrunk(FULL, modifier.fillMaxWidth().aspectRatio(FULL.width / FULL.height), data, quiet = true, rounded) {
        ScreenView(screen.items.map { it.copy(showWhen = ShowWhen.ALWAYS) }, theme, moodOf(screen, index, data), data, edge = 8.dp)
    }

/** 枠1つの縮小見本。[quiet] なら、中の文字を読み上げない。 */
@Composable
internal fun ItemMini(item: Item, screen: Screen, theme: LumaTheme, data: BoardData, height: Dp, modifier: Modifier = Modifier, quiet: Boolean = true, rounded: Boolean = true) =
    Shrunk(DpSize(CELL.width * item.w, CELL.height * item.h), modifier.fillMaxWidth().height(height), data, quiet, rounded) {
        LoneTile(item.copy(x = 0, y = 0, more = emptyList()), theme, moodOf(screen, 0, data), data)
    }

/** たくさんの見本を一度に作ると固まって見えるので、1こまに1つずつ増やす。いま作ってよい数を返す。 */
@Composable
internal fun rememberShown(count: Int, vararg keys: Any?): Int {
    var shown by remember(*keys) { mutableIntStateOf(0) }
    LaunchedEffect(count, *keys) {
        while (shown < count) {
            withFrameNanos {}
            shown++
        }
    }
    return shown
}

/** 見本と名前の札。押して選ぶ。 */
@Composable
internal fun MiniCard(
    label: String, chosen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null, picture: @Composable () -> Unit,
) = Surface(
    onClick, modifier.semantics { selected = chosen }, shape = MaterialTheme.shapes.medium, color = if (chosen) MaterialTheme.colorScheme.primary else Color.White,
    border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
) {
    Column(Modifier.padding(8.dp), Arrangement.spacedBy(6.dp)) {
        picture()
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** テーマの見本。設定と配置画面の両方で使う。 */
@Composable
internal fun ThemeCards(screen: Screen, index: Int, chosen: String, data: BoardData, columns: Int = 2, onPick: (String) -> Unit) {
    val shown = rememberShown(Themes.all.size)
    CardGrid(Themes.all, columns) { i, t, modifier ->
        MiniCard(t.label, t.id == chosen, { onPick(t.id) }, modifier) {
            if (i < shown) ScreenMini(screen, index, t, data) else Box(Modifier.fillMaxWidth().aspectRatio(SCREEN_RATIO))
        }
    }
}

/** 札を [columns] 列に並べる。 */
@Composable
internal fun <T> CardGrid(all: List<T>, columns: Int = 2, card: @Composable (index: Int, value: T, modifier: Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    all.chunked(columns).forEachIndexed { row, part ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            part.forEachIndexed { i, value -> card(row * columns + i, value, Modifier.weight(1f)) }
            repeat(columns - part.size) { Box(Modifier.weight(1f)) }
        }
    }
}
