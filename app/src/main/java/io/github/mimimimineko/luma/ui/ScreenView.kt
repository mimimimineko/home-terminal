package io.github.mimimimineko.luma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.timeOfDay
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.ShowWhen
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.ItemScope
import io.github.mimimimineko.luma.ui.theme.Look
import io.github.mimimimineko.luma.ui.theme.LumaTheme
import io.github.mimimimineko.luma.ui.theme.Mood
import io.github.mimimimineko.luma.ui.theme.Tone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun moodOf(screen: Screen, index: Int, data: BoardData, portrait: Boolean = false): Mood {
    val clock = screen.items.firstOrNull { it.kind == "clock" }
    val wide = clock != null && (portrait || clock.w >= 9)
    return Mood(
        now = data.now,
        timeOfDay = data.sun.timeOfDay(data.now),
        sky = data.weather.value?.sky,
        ground = screen.ground,
        artwork = Mood.artwork(data.now, data.settings.artwork, index),
        clockOnRight = clock != null && !wide && clock.x + clock.w / 2f > Grid.COLS / 2f,
        clockIsWide = wide,
    )
}

fun Item.shown(data: BoardData): Boolean =
    showWhen == ShowWhen.ALWAYS || ItemKinds.of(kind)?.notable?.invoke(data) != false

/** 1つの画面。横長では 12x8、縦長では並べ直した 6x12 のマスに置く。 */
@Composable
fun ScreenView(
    items: List<Item>,
    theme: LumaTheme,
    mood: Mood,
    data: BoardData,
    modifier: Modifier = Modifier,
    portrait: Boolean = false,
    shift: Pair<Dp, Dp> = 0.dp to 0.dp,
    edge: Dp = 12.dp,
) {
    val look = theme.look(mood)
    Box(modifier.fillMaxSize().background(look.ground)) {
        theme.Backdrop(look, mood)
        BoxWithConstraints(Modifier.offset(shift.first, shift.second).fillMaxSize().padding(edge)) {
            val cols = if (portrait) Grid.PORTRAIT_COLS else Grid.COLS
            val rows = if (portrait) Grid.PORTRAIT_ROWS else Grid.ROWS
            val cellW = maxWidth / cols
            val cellH = maxHeight / rows
            for (item in items) if (item.shown(data)) {
                Box(Modifier.offset(cellW * item.x, cellH * item.y).size(cellW * item.w, cellH * item.h)) {
                    val area = Rect(item.x / cols.toFloat(), item.y / rows.toFloat(), item.right / cols.toFloat(), item.bottom / rows.toFloat())
                    Tile(item, look, theme.tone(look, mood, item, area), data, minOf(cellH, cellW * 1.15f))
                }
            }
        }
    }
}

/** 文字も記号もグラフも同じように縁取る。中身の形を [color] で塗り、少しずつずらして下に重ねる。 */
private fun Modifier.halo(color: Color, width: Dp): Modifier = drawWithCache {
    val content = obtainGraphicsLayer()
    val shape = obtainGraphicsLayer().apply {
        colorFilter = ColorFilter.tint(color)
        compositingStrategy = CompositingStrategy.Offscreen
    }
    val offsets = List(HALO_STEPS) { i ->
        val angle = 2 * PI * i / HALO_STEPS
        Offset(cos(angle).toFloat(), sin(angle).toFloat()) * width.toPx()
    }
    onDrawWithContent {
        content.record { this@onDrawWithContent.drawContent() }
        shape.record { drawLayer(content) }
        for (o in offsets) translate(o.x, o.y) { drawLayer(shape) }
        drawLayer(content)
    }
}

private const val HALO_STEPS = 12

@Composable
private fun Tile(item: Item, look: Look, tone: Tone, data: BoardData, cell: Dp) {
    val kind = ItemKinds.of(item.kind) ?: return
    val filled = tone.fill != Color.Transparent
    Box(
        Modifier.fillMaxSize().padding(cell * 0.05f)
            .clip(RoundedCornerShape(cell * look.corner))
            .background(tone.fill)
            .then(tone.halo?.let { Modifier.halo(it, cell * 0.035f) } ?: Modifier)
            .padding(horizontal = cell * (if (filled) 0.22f else 0.12f), vertical = cell * (if (filled && item.h > 1) 0.14f else 0.04f)),
    ) {
        kind.view(item.view).content(ItemScope(data, item, look, tone, cell))
    }
}
