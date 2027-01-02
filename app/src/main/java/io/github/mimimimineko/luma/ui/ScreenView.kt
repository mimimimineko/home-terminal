package io.github.mimimimineko.luma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.timeOfDay
import io.github.mimimimineko.luma.model.Face
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.ShowWhen
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemKinds
import io.github.mimimimineko.luma.ui.item.ItemScope
import io.github.mimimimineko.luma.ui.item.LocalPager
import io.github.mimimimineko.luma.ui.item.Pager
import io.github.mimimimineko.luma.ui.item.rememberSeconds
import io.github.mimimimineko.luma.ui.item.rememberTurn
import io.github.mimimimineko.luma.ui.motion.LocalSide
import io.github.mimimimineko.luma.ui.motion.MotionHost
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.motion.Placed
import io.github.mimimimineko.luma.ui.motion.Side
import io.github.mimimimineko.luma.ui.theme.Look
import io.github.mimimimineko.luma.ui.theme.LumaTheme
import io.github.mimimimineko.luma.ui.theme.Mood
import io.github.mimimimineko.luma.ui.theme.Tone
import kotlin.math.PI
import kotlin.math.abs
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

/** 「変化があるときだけ」の枠では、いま出すべきものだけが残る。 */
private fun Item.facesNow(data: BoardData): List<Face> =
    if (showWhen == ShowWhen.ALWAYS) faces else faces.filter { ItemKinds.of(it.kind)?.notable?.invoke(data, it.options) != false }

fun Item.shown(data: BoardData): Boolean = facesNow(data).isNotEmpty()

/** 枠の中に、いま見せるもの。 */
@Composable
private fun faceNow(item: Item, data: BoardData, seconds: State<Long>, pinned: Int?, pager: Pager): Face {
    val faces = item.facesNow(data)
    val turning = rememberTurn(faces.size, item.turnSeconds.toLong(), seconds)
    val turn by remember(turning) { derivedStateOf { turning.now } }
    SideEffect { pager.faces = turning.takeIf { faces.size > 1 } }
    return pinned?.let { item.faces.getOrNull(it) } ?: faces[turn.coerceIn(faces.indices)]
}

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
    /** 下の端に空けておく高さ。つながりの印が項目に重ならないようにする。 */
    foot: Dp = 0.dp,
    /** 入れ替わる枠で、時間によらず見せておくもの。配置画面で編集中のものを止めておくために使う。 */
    faceOf: (Item) -> Int? = { null },
    /** 枠を手で送れるようにするとき。見本や配置画面では null。 */
    hand: Hand? = null,
) {
    val look = theme.look(mood)
    val side = LocalSide.current
    val seconds = rememberSeconds(items.any { it.more.isNotEmpty() })
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (side?.entering == true) side.progress else 1f }.background(look.ground)) {
            theme.Backdrop(look, mood)
        }
        BoxWithConstraints(Modifier.offset(shift.first, shift.second).fillMaxSize().padding(edge).padding(bottom = foot)) {
            val cols = if (portrait) Grid.PORTRAIT_COLS else Grid.COLS
            val rows = if (portrait) Grid.PORTRAIT_ROWS else Grid.ROWS
            val cellW = maxWidth / cols
            val cellH = maxHeight / rows
            val placed = mutableListOf<Placed>()
            for (item in items) if (item.shown(data)) {
                val pager = remember(item.id) { Pager() }
                val now = item.showing(faceNow(item, data, seconds, faceOf(item), pager))
                val area = Rect(item.x / cols.toFloat(), item.y / rows.toFloat(), item.right / cols.toFloat(), item.bottom / rows.toFloat())
                val tone = theme.tone(look, mood, item, area)
                placed += Placed(now, area, tone.fill)
                val turns = hand != null && pager.turns
                Box(Modifier.offset(cellW * item.x, cellH * item.y).size(cellW * item.w, cellH * item.h).then(if (turns) Modifier.swipeToTurn(pager, hand) else Modifier)) {
                    CompositionLocalProvider(LocalPager provides pager) { Tile(now, look, tone, data, minOf(cellH, cellW * 1.15f), area, side, item.bleeds) }
                    // 画面の下には操作の札が出るので、下の端の枠では、それを避けて上に寄せる。
                    if (turns && hand.shown) TurnButtons(pager, hand, ItemKinds.of(now.kind)?.label.orEmpty(), if (item.bottom == rows) -0.6f else 0f)
                }
            }
            if (side != null) SideEffect { side.place(placed) }
        }
    }
}

/** 手で枠を送る操作。[shown] なら、送るボタンを見せる。[onUse] は、送るたびに呼ばれる。 */
class Hand(val shown: Boolean, val onUse: () -> Unit)

/** 上へ払うと次、下へ払うと前。横に払うのは画面の切り替え、押すのは操作の札に使っているので、縦だけを使う。 */
@Composable
private fun Modifier.swipeToTurn(pager: Pager, hand: Hand): Modifier {
    val use by rememberUpdatedState(hand.onUse)
    return pointerInput(pager) {
        var moved = 0f
        detectVerticalDragGestures(
            onDragStart = { moved = 0f },
            onDragEnd = {
                if (abs(moved) > TURN_DP.dp.toPx()) {
                    if (moved < 0) pager.next() else pager.back()
                    use()
                }
            },
        ) { _, dy -> moved += dy }
    }
}

@Composable
private fun BoxScope.TurnButtons(pager: Pager, hand: Hand, name: String, height: Float) {
    for (next in listOf(false, true)) Box(
        Modifier.align(BiasAlignment(if (next) 1f else -1f, height)).padding(2.dp).size(48.dp).clip(CircleShape).background(Color(0xF2FFFFFF)).border(1.dp, Color(0x3310262E), CircleShape)
            .clickable(role = Role.Button) {
                if (next) pager.next() else pager.back()
                hand.onUse()
            }
            .semantics { contentDescription = "${name}の${if (next) "次" else "前"}を見る" }
            .drawBehind {
                val x = size.width / 2
                val reach = size.width * 0.09f * if (next) 1 else -1
                val path = Path().apply {
                    moveTo(x - reach, size.height * 0.34f)
                    lineTo(x + reach, size.height / 2)
                    lineTo(x - reach, size.height * 0.66f)
                }
                drawPath(path, Color(0xFF10262E), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            },
    )
}

private const val TURN_DP = 24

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
private fun Tile(item: Item, look: Look, tone: Tone, data: BoardData, cell: Dp, area: Rect, side: Side?, bleeds: Boolean) {
    val filled = tone.fill != Color.Transparent
    val shape = RoundedCornerShape(cell * look.corner)
    val gap = cell * 0.05f
    // 縁取りと余白。写真を入れた枠では、写真のときだけ外せるよう、中身ごとに付ける。
    val margin = Modifier.then(tone.halo?.let { Modifier.halo(it, cell * 0.035f) } ?: Modifier)
        .padding(horizontal = cell * (if (filled) 0.22f else 0.12f), vertical = cell * (if (filled && item.h > 1) 0.14f else 0.04f))
    Box(
        Modifier.fillMaxSize()
            .then(if (side == null) Modifier else Modifier.flowing(side, side.partner(item), area, tone.fill, gap, cell * look.corner))
            .padding(gap).clip(shape)
            .background(if (side == null) tone.fill else Color.Transparent)
            .then(if (bleeds) Modifier else margin),
    ) {
        val face = Face(item.kind, item.view, item.options)
        @Composable
        fun content(shown: Face) {
            val scope = ItemScope(data, item.showing(shown), look, tone, cell)
            if (bleeds) Box(if (ItemKinds.of(shown.kind)?.bleed == true) Modifier.fillMaxSize() else margin.fillMaxSize()) { FaceContent(shown, scope) } else FaceContent(shown, scope)
        }
        if (item.more.isEmpty()) content(face)
        else MotionHost(face, item.turnMotion, Modifier.fillMaxSize(), Motions.forTile, bare = true) { content(it) }
    }
}

private val Item.bleeds get() = faces.any { ItemKinds.of(it.kind)?.bleed == true }

/** 1つの枠だけを、背景の絵なしで描く。配置画面の見本に使う。 */
@Composable
internal fun LoneTile(item: Item, theme: LumaTheme, mood: Mood, data: BoardData) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = theme.look(mood)
    val area = Rect(0f, 0f, item.w / Grid.COLS.toFloat(), item.h / Grid.ROWS.toFloat())
    val cell = minOf(maxHeight / item.h, maxWidth / item.w * 1.15f)
    Box(Modifier.fillMaxSize().background(look.ground)) {
        Tile(item, look, theme.tone(look, mood, item, area), data, cell, area, null, item.bleeds)
    }
}

@Composable
private fun FaceContent(face: Face, scope: ItemScope) {
    val kind = ItemKinds.of(face.kind) ?: return
    kind.view(face.view).content(scope)
}

/**
 * 切り替えの途中の場所と大きさで描く。地は場所いっぱいに伸ばし、中身は文字がゆがまないよう縦横同じ割合で大きさを変える。
 * 項目を測り直さずに済むので、文字の多い画面でもなめらかに動く。
 */
private fun Modifier.flowing(side: Side, partner: Placed?, own: Rect, fill: Color, gap: Dp, corner: Dp): Modifier {
    fun Size.now(): Rect {
        val r = side.area(own, partner)
        val unitW = width / own.width
        val unitH = height / own.height
        return Rect(Offset((r.left - own.left) * unitW, (r.top - own.top) * unitH), Size(r.width * unitW, r.height * unitH))
    }
    return drawBehind {
        val r = size.now().deflate(gap.toPx())
        drawRoundRect(side.fill(fill, partner), r.topLeft, r.size, CornerRadius(corner.toPx()), alpha = side.alpha(partner != null))
    }.graphicsLayer {
        val r = size.now()
        val alone = if (partner == null) 0.9f + 0.1f * side.alpha(false) else 1f
        val k = minOf(r.width / size.width, r.height / size.height) * alone
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = k
        scaleY = k
        translationX = r.left + if (partner == null) (r.width - size.width * k) / 2 else 0f
        translationY = r.top + (r.height - size.height * k) / 2
        alpha = side.alpha(partner != null)
    }
}
