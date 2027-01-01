package io.github.mimimimineko.luma.ui.motion

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import io.github.mimimimineko.luma.model.Screen
import kotlin.math.hypot

/**
 * 画面が切り替わるときの動き。p は 0 から 1 へ進む。
 * 増やすときは [Motions.all] に1つ足せば、設定画面と「おまかせ」にも入る。
 */
class ScreenMotion(
    val id: String,
    val label: String,
    val millis: Int = 900,
    /** 前の画面を上に重ねるなら true。 */
    val leavingOnTop: Boolean = false,
    /** 画面ごとではなく、項目ごとに動かすなら true。項目の動きは [Passage] で決まる。 */
    val byItem: Boolean = false,
    /** 前後の画面が透けて重なる動きなら true。文字が二重に見えないよう、前の項目が消えてから次の項目を出す。 */
    val seeThrough: Boolean = false,
    val enter: Modifier.(p: () -> Float) -> Modifier = { this },
    val leave: Modifier.(p: () -> Float) -> Modifier = { this },
    /** 枠の中身を入れ替えるときの動き。中身には地がなく、重ねると前の文字が透けるので、同じ場所に両方を出さない。 */
    val enterTile: Modifier.(p: () -> Float) -> Modifier = enter,
    val leaveTile: Modifier.(p: () -> Float) -> Modifier = leave,
)

object Motions {
    val all: List<ScreenMotion> = listOf(
        ScreenMotion("flow", "流れて並び替わる", millis = 1300, byItem = true),
        ScreenMotion(
            "fade", "とけこむ", seeThrough = true,
            enterTile = { p -> layer { alpha = appearing(p()) } },
            leaveTile = { p -> layer { alpha = vanishing(p()) } },
        ),
        ScreenMotion(
            "slide", "横に流れる",
            enter = { p -> layer { translationX = (1 - p()) * size.width } },
            leave = { p -> layer { translationX = -p() * size.width } },
        ),
        ScreenMotion(
            "depth", "奥へ進む", seeThrough = true,
            enter = { p -> layer { zoom(0.7f + 0.3f * p()) } },
            leave = { p -> layer { zoom(1f + 0.6f * p()) } },
            enterTile = { p -> layer { zoom(0.7f + 0.3f * p()); alpha = appearing(p()) } },
            leaveTile = { p -> layer { zoom(1f + 0.6f * p()); alpha = vanishing(p()) } },
        ),
        ScreenMotion(
            "flip", "めくれる", millis = 1000, leavingOnTop = true,
            leave = { p ->
                layer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    cameraDistance = 24f
                    rotationY = -100f * p()
                    alpha = if (rotationY <= -90f) 0f else 1f
                }
            },
            enterTile = { p -> layer { alpha = appearing(p()) } },
            leaveTile = { p ->
                layer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    cameraDistance = 24f
                    rotationY = -100f * p()
                    alpha = vanishing(p())
                }
            },
        ),
        ScreenMotion(
            "circle", "円で開く",
            enter = { p -> revealed(p) { t -> circle(t) } },
            leaveTile = { p -> hidden(p) { t -> circle(t) } },
        ),
        ScreenMotion(
            "slats", "短冊",
            enter = { p -> revealed(p) { t -> slats(t) } },
            leaveTile = { p -> hidden(p) { t -> slats(t) } },
        ),
        ScreenMotion(
            "curtain", "幕が上がる", leavingOnTop = true,
            leave = { p -> layer { translationY = -p() * size.height } },
            enterTile = { p -> revealed(p) { t -> below(t) } },
        ),
        ScreenMotion(
            "focus", "ピントが合う", millis = 1100, seeThrough = true,
            enter = { p -> layer { blurred(1 - p()) } },
            leave = { p -> layer { blurred(p()) } },
            enterTile = { p -> layer { alpha = appearing(p()); blurred(1 - p()) } },
            leaveTile = { p -> layer { alpha = vanishing(p()); blurred(p()) } },
        ),
    )

    /** 1つの枠の中身を入れ替えるときに使える動き。 */
    val forTile = all.filter { !it.byItem }

    /** 「おまかせ」は、直前と同じ動きを続けて選ばない。 */
    fun pick(id: String, previous: ScreenMotion?, from: List<ScreenMotion> = all): ScreenMotion =
        from.firstOrNull { it.id == id } ?: from.filter { it != previous }.random()

    /** 前のものが消えきってから次のものが出る。2つの濃さが同時に 0 を超えることはない。 */
    internal fun vanishing(p: Float) = (1 - p / 0.45f).coerceIn(0f, 1f)
    internal fun appearing(p: Float) = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)

    private fun Modifier.layer(block: GraphicsLayerScope.() -> Unit) = graphicsLayer(block)

    private fun GraphicsLayerScope.zoom(k: Float) {
        scaleX = k
        scaleY = k
    }

    private fun GraphicsLayerScope.blurred(amount: Float) {
        // ぼかしは Android 12 以降だけ。それより前は、とけこむ動きになる。
        if (Build.VERSION.SDK_INT >= 31 && amount > 0.01f) renderEffect = BlurEffect(60f * amount, 60f * amount)
    }

    private fun Modifier.revealed(p: () -> Float, shape: Size.(Float) -> Path) = drawWithContent {
        val t = p()
        if (t >= 1f) drawContent() else clipPath(size.shape(t)) { this@drawWithContent.drawContent() }
    }

    /** [revealed] の裏返し。次のものが見えているところには描かない。 */
    private fun Modifier.hidden(p: () -> Float, shape: Size.(Float) -> Path) = drawWithContent {
        val t = p()
        if (t < 1f) clipPath(size.shape(t), ClipOp.Difference) { this@drawWithContent.drawContent() }
    }

    private fun Size.below(t: Float) = Path().apply { addRect(Rect(0f, height * (1 - t), width, height)) }

    private fun Size.circle(t: Float) = Path().apply {
        val center = Offset(width * 0.14f, height * 0.2f)
        addOval(Rect(center, hypot(width - center.x, height - center.y) * t))
    }

    private fun Size.slats(t: Float) = Path().apply {
        val w = width / SLATS
        repeat(SLATS) { addRect(Rect(it * w, 0f, it * w + w * t + 0.5f, height)) }
    }

    private const val SLATS = 8
}

private const val RETURN_MILLIS = 250

/** [target] が変わったら [Screen.motion] で選ばれた動きで切り替える。 */
@Composable
fun <T : Any> MotionHost(
    target: T,
    motionId: String,
    modifier: Modifier = Modifier,
    motions: List<ScreenMotion> = Motions.all,
    /** 中身に地がなく、下のものが透けるなら true。 */
    bare: Boolean = false,
    content: @Composable (T) -> Unit,
) {
    var shown by remember { mutableStateOf(target) }
    var leaving by remember { mutableStateOf<T?>(null) }
    var motion by remember { mutableStateOf<ScreenMotion?>(null) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(target) {
        if (target == shown) {
            // 動いている途中で、出しかけのものへ戻されたとき。途中で止まった前の画面を残さない。
            if (leaving != null) progress.animateTo(1f, tween(RETURN_MILLIS))
            leaving = null
            return@LaunchedEffect
        }
        val next = Motions.pick(motionId, motion, motions)
        progress.snapTo(0f)
        motion = next
        leaving = shown
        shown = target
        // 端末の「アニメーションを減らす」設定では、時間の倍率が 0 になり一瞬で切り替わる。
        progress.animateTo(1f, tween(next.millis, easing = FastOutSlowInEasing))
        leaving = null
    }

    Box(modifier) {
        val current = motion
        val old = leaving
        val passage = remember(old, shown, current) { Passage(paired = current?.byItem == true) { progress.value } }
            .takeIf { !bare && old != null && current != null && (current.byItem || current.seeThrough) }
        if (old != null && current != null) key(old) {
            Box(Modifier.fillMaxSize().zIndex(if (current.leavingOnTop) 1f else 0f).run { (if (bare) current.leaveTile else current.leave)(this) { progress.value } }) {
                CompositionLocalProvider(LocalSide provides passage?.let { Side(it, entering = false) }) { content(old) }
            }
        }
        key(shown) {
            Box(Modifier.fillMaxSize().run { if (old != null && current != null) (if (bare) current.enterTile else current.enter)(this) { progress.value } else this }) {
                CompositionLocalProvider(LocalSide provides passage?.let { Side(it, entering = true) }) { content(shown) }
            }
        }
    }
}
