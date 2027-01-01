package io.github.mimimimineko.luma.ui.morning

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 朝の画面の景色。スマホと同じ絵になるよう、WakeClock の ui/Scenes.kt と data/Backgrounds.kt から写している。
 * 名前はスマホから届くものと同じにしておく。
 */
enum class Scene {
    ASAYAKE, HATSUHI, SAKURA, FRESH, RAINBOW, SEA, FIREWORKS, MOON, MOMIJI, SNOW, CHRISTMAS,
    MILKYWAY, AURORA, SPACE, BALLOONS, LANTERNS, CONFETTI, SUNNY, CLOUDY, RAIN, THUNDER,
    ISLAND, HOTARU, HIMAWARI, UNKAI, KUJIRA,
    ;

    companion object {
        /** 知らない名前や、スマホの写真を使う設定のときは朝焼けにする。 */
        fun of(name: String) = entries.firstOrNull { it.name == name } ?: ASAYAKE
    }
}

/** [moving] が false なら止まった絵。 */
@Composable
fun SceneView(scene: Scene, modifier: Modifier = Modifier, moving: Boolean = true) {
    val context = LocalContext.current
    var t by remember { mutableFloatStateOf(4.2f) }
    // 端末の設定で動きを止めている人には、止まった絵を出す。
    val move = moving && remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    if (move) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = 4.2f + (it - start) / 1e9f }
    }
    Canvas(modifier.clipToBounds()) { drawScene(scene, t) }
}

// ---------------- 部品 ----------------

private fun h(i: Int, k: Int): Float = (sin(i * 12.9898 + k * 78.233) * 43758.5453).let { (it - floor(it)).toFloat() }
private fun fract(x: Float) = x - floor(x)
private const val TAU = (2 * PI).toFloat()
private val DrawScope.w get() = size.width
private val DrawScope.hh get() = size.height
/** 画面の向きによらない、大きさの基準 */
private val DrawScope.u get() = min(size.width, size.height) / 100f

private fun DrawScope.sky(vararg c: Long) = drawRect(Brush.verticalGradient(c.map { Color(it) }))

private fun DrawScope.glow(x: Float, y: Float, r: Float, c: Color, a: Float = 0.7f) =
    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), c.copy(alpha = 0f)), Offset(x, y), r), r, Offset(x, y))

private fun DrawScope.stars(n: Int, t: Float, bottom: Float = 1f) {
    for (i in 0 until n) {
        val tw = 0.45f + 0.55f * (0.5f + 0.5f * sin(t * (0.6f + h(i, 3) * 1.6f) + h(i, 4) * TAU))
        drawCircle(Color.White.copy(alpha = tw * (0.35f + 0.65f * h(i, 5))), u * (0.15f + 0.4f * h(i, 6).pow(3)), Offset(h(i, 1) * w, h(i, 2) * hh * bottom))
    }
}

private fun DrawScope.hills(y: Float, amp: Float, c: Color, seed: Int, step: Float = 1f) {
    val p = Path().apply {
        moveTo(0f, hh)
        for (k in 0..48) {
            val x = k / 48f
            val v = sin(x * 5f * step + seed) * 0.6f + sin(x * 11f * step + seed * 2.3f) * 0.3f + sin(x * 23f * step + seed * 5.1f) * 0.1f
            lineTo(x * w, (y - amp * v) * hh)
        }
        lineTo(w, hh)
        close()
    }
    drawPath(p, c)
}

private fun DrawScope.cloud(x: Float, y: Float, s: Float, c: Color) {
    // 1つの形にまとめて塗る（半透明でも重なりの筋が出ない）
    drawPath(Path().apply {
        addRoundRect(RoundRect(Rect(Offset(x - 13 * s, y - 2 * s), Size(26 * s, 7 * s)), CornerRadius(3.5f * s)))
        addOval(Rect(Offset(x - 9.5f * s, y - 6.5f * s), Size(11 * s, 11 * s)))
        addOval(Rect(Offset(x - 2.5f * s, y - 9 * s), Size(13 * s, 13 * s)))
    }, c)
}

private fun DrawScope.clouds(n: Int, t: Float, c: Color, top: Float, bottom: Float, scale: Float = 1f) {
    for (i in 0 until n) {
        val s = u * (0.7f + 0.9f * h(i, 21)) * scale
        val span = w + 34 * s
        cloud(fract(h(i, 22) + t * (0.004f + 0.006f * h(i, 23))) * span - 17 * s, (top + (bottom - top) * (i + 0.5f) / n) * hh, s, c.copy(alpha = c.alpha * (0.6f + 0.4f * h(i, 24))))
    }
}

/** 揺れながら落ちる（speed が負なら昇る）ものを、位置と向きを決めて描く */
private fun DrawScope.falling(n: Int, t: Float, speed: Float, sway: Float, seed: Int = 0, draw: DrawScope.(i: Int, x: Float, y: Float, angle: Float) -> Unit) {
    for (j in 0 until n) {
        val i = j + seed
        val v = speed * (0.6f + 0.8f * h(i, 31))
        val y = (fract(h(i, 32) + t * v) * 1.16f - 0.08f) * hh
        val x = h(i, 33) * w + sin(t * (0.5f + h(i, 34)) + h(i, 35) * TAU) * sway * u
        draw(i, x, y, h(i, 36) * 360f + t * (h(i, 37) - 0.5f) * 120f)
    }
}

private fun DrawScope.leafMaple(x: Float, y: Float, r: Float, angle: Float, c: Color) = translate(x, y) {
    rotate(angle, Offset.Zero) {
        val p = Path()
        for (k in 0..14) {
            val a = -PI / 2 + (k - 7) * PI / 8.4
            val d = if (k % 2 == 1) r * (1f - 0.045f * (k - 7) * (k - 7) / 4f) else r * 0.42f
            if (k == 0) p.moveTo((cos(a) * d).toFloat(), (sin(a) * d).toFloat()) else p.lineTo((cos(a) * d).toFloat(), (sin(a) * d).toFloat())
        }
        p.close()
        drawPath(p, c)
        drawLine(c, Offset.Zero, Offset(0f, r * 0.9f), r * 0.08f)
    }
}

private fun DrawScope.petal(x: Float, y: Float, r: Float, angle: Float, c: Color) = translate(x, y) {
    rotate(angle, Offset.Zero) {
        drawPath(Path().apply {
            moveTo(0f, r)
            cubicTo(-r * 0.95f, r * 0.2f, -r * 0.6f, -r, -r * 0.12f, -r * 0.85f)
            lineTo(0f, -r * 0.62f)
            lineTo(r * 0.12f, -r * 0.85f)
            cubicTo(r * 0.6f, -r, r * 0.95f, r * 0.2f, 0f, r)
            close()
        }, c)
    }
}

private fun DrawScope.fuji(top: Float, base: Float) {
    val x = w * 0.5f
    val half = (base - top) * hh * 1.55f
    fun side(k: Float, dir: Int) = Offset(x + dir * (u * 4 + half * k.pow(1.5f)), (top + (base - top) * k) * hh)
    fun body(to: Float) = Path().apply {
        moveTo(side(0f, -1).x, side(0f, -1).y)
        for (k in 1..48) side(k / 48f * to, 1).let { if (k == 1) lineTo(side(0f, 1).x, side(0f, 1).y); lineTo(it.x, it.y) }
        if (to < 1f) for (k in 1..6) {
            val a = side(to, 1).x + (side(to, -1).x - side(to, 1).x) * k / 6f
            lineTo(a, side(if (k % 2 == 1) to * 0.62f else to, 1).y)
        }
        for (k in 48 downTo 1) side(k / 48f * to, -1).let { lineTo(it.x, it.y) }
        close()
    }
    drawPath(body(1f), Color(0xFF3A2E52))
    drawPath(body(0.34f), Color(0xFFF3E8EC))
}

private fun DrawScope.firework(cx: Float, cy: Float, r: Float, life: Float, c: Color) {
    if (life < 0.18f) { // 昇っていく光
        val k = life / 0.18f
        val y = hh + (cy - hh) * k
        drawLine(Brush.verticalGradient(listOf(c, c.copy(alpha = 0f)), y, y + u * 9), Offset(cx, y), Offset(cx, y + u * 9), u * 0.5f, StrokeCap.Round)
        return
    }
    val k = (life - 0.18f) / 0.82f
    val e = 1 - (1 - k).pow(3)
    val fade = (1 - k).pow(0.8f)
    glow(cx, cy, r * 1.1f, c, 0.16f * fade)
    for (ring in 1..3) for (j in 0 until 9 * ring) {
        val a = (j + ring * 0.4f) / (9f * ring) * TAU
        val d = r * ring / 3f * e
        val at = Offset(cx + cos(a) * d, cy + sin(a) * d + r * 0.22f * k * k)
        drawCircle(if (ring == 2) Color.White.copy(alpha = fade * 0.9f) else c.copy(alpha = fade), u * (0.75f - 0.35f * k), at)
    }
}

private fun DrawScope.fish(x: Float, y: Float, s: Float, dir: Int, c: Color, t: Float) {
    val tail = sin(t * 7) * s * 0.35f
    drawPath(Path().apply {
        moveTo(x - dir * s * 1.4f, y)
        lineTo(x - dir * s * 2.5f, y - s * 0.8f + tail)
        lineTo(x - dir * s * 2.5f, y + s * 0.8f + tail)
        close()
    }, c)
    drawOval(c, Offset(x - s * 1.7f, y - s * 0.85f), Size(s * 3.4f, s * 1.7f))
    drawCircle(Color(0xFF10243A), s * 0.16f, Offset(x + dir * s * 1.05f, y - s * 0.2f))
}

private fun DrawScope.balloon(x: Float, y: Float, r: Float, a: Color, b: Color) {
    val body = Rect(x - r, y - r, x + r, y + r)
    val p = Path().apply {
        arcTo(body, 160f, 220f, true)
        quadraticTo(x + r * 0.7f, y + r * 0.95f, x + r * 0.26f, y + r * 1.4f)
        lineTo(x - r * 0.26f, y + r * 1.4f)
        quadraticTo(x - r * 0.7f, y + r * 0.95f, x - r * 0.94f, y + r * 0.34f)
        close()
    }
    drawPath(p, a)
    drawOval(b, Offset(x - r * 0.58f, y - r), Size(r * 1.16f, r * 2.1f))
    drawOval(a, Offset(x - r * 0.22f, y - r), Size(r * 0.44f, r * 2.1f))
    for (d in listOf(-0.24f, 0.24f)) drawLine(Color(0xFF5B4032), Offset(x + r * d, y + r * 1.38f), Offset(x + r * d * 0.8f, y + r * 1.75f), r * 0.04f)
    drawRoundRect(Color(0xFF7A5233), Offset(x - r * 0.24f, y + r * 1.72f), Size(r * 0.48f, r * 0.34f), CornerRadius(r * 0.07f))
}

private fun DrawScope.rain(n: Int, t: Float) {
    for (i in 0 until n) {
        val z = 0.5f + 0.5f * h(i, 41)
        val y = fract(h(i, 42) + t * (0.9f + 0.7f * z)) * hh * 1.1f - hh * 0.05f
        val x = h(i, 43) * w * 1.1f - (y / hh) * u * 5
        drawLine(Color(0xFFDCECF8).copy(alpha = 0.3f + 0.4f * z), Offset(x, y), Offset(x - u * 0.45f * z, y + u * 6 * z), u * 0.3f * z, StrokeCap.Round)
    }
}

private fun DrawScope.snow(n: Int, t: Float) = falling(n, t, 0.05f, 4f) { i, x, y, _ ->
    drawCircle(Color.White.copy(alpha = 0.45f + 0.5f * h(i, 51)), u * (0.35f + 1.0f * h(i, 52)), Offset(x, y))
}

private fun DrawScope.pine(x: Float, base: Float, s: Float, c: Color) {
    for (k in 0..2) drawPath(Path().apply {
        val top = base - s * (3.2f - k * 0.85f)
        moveTo(x, top)
        lineTo(x + s * (0.62f + k * 0.26f), top + s * 1.35f)
        lineTo(x - s * (0.62f + k * 0.26f), top + s * 1.35f)
        close()
    }, c)
    drawRect(Color(0xFF3A2A22), Offset(x - s * 0.12f, base - s * 0.2f), Size(s * 0.24f, s * 0.35f))
}

// ---------------- 景色 ----------------

private fun DrawScope.drawScene(s: Scene, t: Float) {
    when (s) {
        Scene.ASAYAKE -> {
            sky(0xFF2B1A3A, 0xFF7A3426, 0xFFE08A3C)
            val y = hh * (0.7f - 0.02f * sin(t * 0.1f))
            glow(w * 0.5f, y, u * 62, Color(0xFFFFC27A), 0.6f)
            drawCircle(Color(0xFFFFE2B0), u * 9, Offset(w * 0.5f, y))
            clouds(5, t, Color(0x55FFB08A), 0.08f, 0.5f)
            hills(0.76f, 0.05f, Color(0xFF6A2E30), 2)
            hills(0.86f, 0.05f, Color(0xFF3B1B2B), 5)
            for (i in 0..4) { // 鳥
                val x = (fract(h(i, 61) + t * 0.02f) * 1.2f - 0.1f) * w
                val yy = hh * (0.42f + 0.1f * h(i, 62)) + sin(t + i) * u
                val f = u * (0.8f + 0.7f * sin(t * 6 + i))
                drawPath(Path().apply { moveTo(x - u * 2.4f, yy - f); quadraticTo(x - u, yy - f * 0.6f, x, yy); quadraticTo(x + u, yy - f * 0.6f, x + u * 2.4f, yy - f) }, Color(0xFF2B1A2A), style = Stroke(u * 0.4f, cap = StrokeCap.Round))
            }
        }
        Scene.HATSUHI -> {
            sky(0xFF3A1430, 0xFFA82E2E, 0xFFF0A24A)
            val y = hh * 0.52f
            glow(w / 2, y, u * (88 + 4 * sin(t * 0.6f)), Color(0xFFFFB45A), 0.55f)
            glow(w / 2, y, u * 55, Color(0xFFFFD98A))
            drawCircle(Color(0xFFFFF0C8), u * 13, Offset(w / 2, y))
            clouds(4, t, Color(0x66FFD9B0), 0.3f, 0.6f)
            fuji(0.55f, 0.99f)
            hills(0.9f, 0.02f, Color(0xFF241A38), 3)
            falling(26, t, 0.035f, 5f) { i, x, yy, a -> translate(x, yy) { rotate(a, Offset.Zero) { drawRect(Color(0xFFFFD66B).copy(alpha = 0.75f), Offset(-u * 0.7f, -u * 0.45f), Size(u * (0.8f + h(i, 5)), u * 0.9f)) } } }
        }
        Scene.SAKURA -> {
            sky(0xFF5D6FA8, 0xFFB184B4, 0xFFE9A6BC)
            hills(0.84f, 0.04f, Color(0xFF8E6A97), 1)
            drawPath(Path().apply {
                moveTo(w, hh * 0.02f); quadraticTo(w * 0.6f, hh * 0.05f, w * 0.18f, hh * 0.17f); quadraticTo(w * 0.62f, hh * 0.09f, w, hh * 0.08f); close()
            }, Color(0xFF5B3B45))
            for (i in 0 until 46) {
                val k = h(i, 71)
                val x = w * (0.16f + 0.86f * k)
                val y = hh * (0.17f - 0.13f * k) + (h(i, 72) - 0.5f) * u * 22
                val r = u * (1.5f + 1.2f * h(i, 73))
                for (j in 0 until 5) petal(x + cos(j * TAU / 5) * r * 0.75f, y + sin(j * TAU / 5) * r * 0.75f, r * 0.72f, j * 72f - 90f, lerp(Color(0xFFFFD3E0), Color(0xFFFFF1F5), h(i, 74)))
                drawCircle(Color(0xFFE77F9E), r * 0.2f, Offset(x, y))
            }
            falling(42, t, 0.045f, 9f) { i, x, y, a -> petal(x, y, u * (1.0f + 1.1f * h(i, 6)), a, lerp(Color(0xFFFFC4D6), Color(0xFFFFEEF3), h(i, 7)).copy(alpha = 0.92f)) }
        }
        Scene.FRESH -> {
            sky(0xFF2E7F9E, 0xFF69B3A6, 0xFFB9D98A)
            glow(w * 0.8f, hh * 0.1f, u * 60, Color(0xFFFFF6C8), 0.6f)
            clouds(4, t, Color(0x88FFFFFF), 0.08f, 0.4f)
            hills(0.68f, 0.05f, Color(0xFF5E9E63), 1)
            hills(0.78f, 0.05f, Color(0xFF3F8250), 4)
            hills(0.9f, 0.03f, Color(0xFF25603F), 7)
            falling(24, t, 0.03f, 10f) { i, x, y, a -> translate(x, y) { rotate(a, Offset.Zero) { drawOval(lerp(Color(0xFFA9DB6A), Color(0xFFE6F3A0), h(i, 7)), Offset(-u * 1.6f, -u * 0.7f), Size(u * 3.2f, u * 1.4f)) } } }
        }
        Scene.RAINBOW -> {
            sky(0xFF3B6EA8, 0xFF6FA6CF, 0xFFB9D7D9)
            val r = maxOf(w * 0.62f, hh * 0.42f)
            listOf(0xFFE8604C, 0xFFF2A03D, 0xFFF5DB55, 0xFF6CC071, 0xFF4E9BDB, 0xFF7A6BC9).forEachIndexed { i, c ->
                val rr = r - i * u * 3
                drawCircle(Color(c).copy(alpha = 0.62f + 0.12f * sin(t * 0.7f)), rr, Offset(w / 2, hh * 0.74f), style = Stroke(u * 3.1f))
            }
            clouds(5, t, Color(0xCCFFFFFF), 0.06f, 0.62f)
            hills(0.76f, 0.035f, Color(0xFF4C8C6B), 2)
            hills(0.87f, 0.03f, Color(0xFF2C6652), 6)
            for (i in 0 until 26) { // 雨上がりの光る粒
                val a = 0.5f + 0.5f * sin(t * 2 + h(i, 8) * TAU)
                drawCircle(Color.White.copy(alpha = a * 0.8f), u * 0.5f, Offset(h(i, 9) * w, hh * (0.78f + 0.2f * h(i, 10))))
            }
        }
        Scene.SEA -> {
            sky(0xFF1FA0B8, 0xFF10618E, 0xFF0A2C57)
            for (i in 0 until 6) {
                val x = w * (i + 0.5f + 0.3f * sin(t * 0.3f + i)) / 6f
                drawPath(Path().apply { moveTo(x, -u); lineTo(x + u * 9, -u); lineTo(x + u * 26 - w * 0.15f, hh * 0.8f); lineTo(x - u * 6 - w * 0.15f, hh * 0.8f); close() }, Brush.verticalGradient(listOf(Color(0x3AFFFFFF), Color.Transparent), 0f, hh * 0.8f))
            }
            val cs = listOf(0xFFFFB347, 0xFFFF7F6B, 0xFFFFE27A, 0xFF9BE3E0)
            for (i in 0 until 11) {
                val dir = if (h(i, 11) > 0.5f) 1 else -1
                val k = fract(h(i, 12) + t * (0.02f + 0.03f * h(i, 13)))
                fish((if (dir > 0) k else 1 - k) * w * 1.3f - w * 0.15f, hh * (0.1f + 0.76f * (i + h(i, 14)) / 11f) + sin(t + i) * u * 1.5f, u * (1.6f + 2.2f * h(i, 15)), dir, Color(cs[i % 4]), t + i)
            }
            falling(26, t, -0.06f, 2.5f) { i, x, y, _ -> drawCircle(Color.White.copy(alpha = 0.5f), u * (0.5f + 1.2f * h(i, 16)), Offset(x, y), style = Stroke(u * 0.22f)) }
            for (i in 0 until 16) { // 海草
                val x = w * (i + h(i, 17)) / 16f
                val l = hh * (0.05f + 0.09f * h(i, 18))
                drawPath(Path().apply { moveTo(x, hh); quadraticTo(x + sin(t + i) * u * 3, hh - l * 0.5f, x + sin(t * 0.8f + i) * u * 5, hh - l) }, Color(0xFF1D7A66), style = Stroke(u * 1.4f, cap = StrokeCap.Round))
            }
        }
        Scene.FIREWORKS -> {
            sky(0xFF070B24, 0xFF1A1C4A, 0xFF3A2A5E)
            stars(50, t, 0.6f)
            val cs = listOf(0xFFFF7D6B, 0xFFFFD166, 0xFF7BE0AD, 0xFF7DB8FF, 0xFFE59BFF)
            for (j in 0 until 8) {
                val x = t / 4.6f + j / 8f
                val n = floor(x).toInt() * 8 + j
                firework(w * (0.14f + 0.72f * h(n, 81)), hh * (0.12f + 0.34f * h(n, 82)), u * (17 + 12 * h(n, 83)), fract(x), Color(cs[Math.floorMod(n, 5)]))
            }
            hills(0.93f, 0.012f, Color(0xFF05071A), 3, 3f)
        }
        Scene.MOON -> {
            sky(0xFF0B1433, 0xFF24305E, 0xFF6A5A7A)
            stars(80, t, 0.7f)
            val x = w * 0.7f
            val y = hh * 0.17f
            glow(x, y, u * 42, Color(0xFFFFEFB8), 0.45f)
            drawCircle(Color(0xFFFFF1C4), u * 13, Offset(x, y))
            for ((a, b, r) in listOf(Triple(-4f, -3f, 2.6f), Triple(3.5f, 2f, 3.2f), Triple(-2f, 5.5f, 1.8f))) drawCircle(Color(0x22A88A4A), u * r, Offset(x + a * u, y + b * u))
            clouds(3, t, Color(0x44C9CBE8), 0.2f, 0.42f)
            hills(0.86f, 0.03f, Color(0xFF1C1F3D), 4)
            for (i in 0 until 30) { // すすき
                val bx = w * (i + h(i, 91)) / 30f
                val l = hh * (0.1f + 0.13f * h(i, 92))
                val tip = Offset(bx + u * (4 + 3 * sin(t * 0.8f + bx * 0.004f)), hh - l)
                drawPath(Path().apply { moveTo(bx, hh); quadraticTo(bx, hh - l * 0.7f, tip.x, tip.y) }, Color(0xFF8A7748), style = Stroke(u * 0.4f))
                rotate(38f, tip) { drawOval(Color(0xFFD9C48A), Offset(tip.x - u * 0.8f, tip.y - u * 3.6f), Size(u * 1.6f, u * 7f)) }
            }
        }
        Scene.MOMIJI -> {
            sky(0xFF4A2440, 0xFF9A3C2C, 0xFFD98A3E)
            glow(w * 0.25f, hh * 0.12f, u * 60, Color(0xFFFFD58A), 0.5f)
            hills(0.72f, 0.05f, Color(0xFF8C3A28), 2)
            hills(0.82f, 0.05f, Color(0xFF6B2524), 5)
            hills(0.93f, 0.03f, Color(0xFF3F1720), 8)
            val cs = listOf(0xFFE5482D, 0xFFF08A2C, 0xFFF6C445, 0xFFC92F35)
            falling(34, t, 0.045f, 9f) { i, x, y, a -> leafMaple(x, y, u * (1.8f + 2.6f * h(i, 6)), a, Color(cs[i % 4])) }
        }
        Scene.SNOW -> {
            sky(0xFF2B3F66, 0xFF6E8DB5, 0xFFB9C9DD)
            hills(0.74f, 0.05f, Color(0xFFA9BDD6), 2)
            for (i in 0 until 9) pine(w * (i + 0.2f + 0.6f * h(i, 95)) / 9f, hh * (0.83f + 0.03f * h(i, 96)), u * (3.6f + 2.6f * h(i, 97)), Color(0xFF3C5A6E))
            hills(0.86f, 0.03f, Color(0xFFDFE8F2), 5)
            snow(90, t)
        }
        Scene.CHRISTMAS -> {
            sky(0xFF0C1030, 0xFF1E2A5A, 0xFF3F4C80)
            stars(70, t, 0.6f)
            hills(0.62f, 0.02f, Color(0xFFB9C8E0), 3)
            val s2 = min(u * 13, hh * 0.13f)
            val x = w * 0.5f
            val b = hh * 0.65f
            pine(x, b, s2, Color(0xFF1F5B43))
            val cs = listOf(0xFFFFD166, 0xFFFF6B6B, 0xFF7BE0FF, 0xFFFFFFFF)
            for (i in 0 until 24) {
                val k = (i + 1) / 25f
                val lx = x + (h(i, 98) - 0.5f) * s2 * 1.9f * k
                val a = 0.5f + 0.5f * sin(t * 2.2f + i * 1.7f)
                glow(lx, b - s2 * 3 + s2 * 2.7f * k, s2 * 0.22f, Color(cs[i % 4]), 0.35f + 0.65f * a)
            }
            glow(x, b - s2 * 3.2f, s2 * 0.8f, Color(0xFFFFE9A0), 0.9f)
            snow(70, t)
        }
        Scene.MILKYWAY -> {
            sky(0xFF050820, 0xFF101A48, 0xFF2A2F6B)
            rotate(-28f, Offset(w / 2, hh * 0.4f)) {
                for (k in 0 until 5) drawOval(Brush.radialGradient(listOf(Color(0x33B9A8FF), Color.Transparent), Offset(w * (0.1f + 0.2f * k), hh * 0.4f), u * 46), Offset(w * (0.1f + 0.2f * k) - u * 46, hh * 0.4f - u * 20), Size(u * 92, u * 40))
                for (i in 0 until 170) {
                    val d = (h(i, 101) + h(i, 102) + h(i, 103) - 1.5f) * u * 26
                    drawCircle(Color.White.copy(alpha = 0.25f + 0.65f * (0.5f + 0.5f * sin(t + i))), u * (0.12f + 0.3f * h(i, 104)), Offset(w * (h(i, 105) * 1.5f - 0.25f), hh * 0.4f + d))
                }
            }
            stars(110, t)
            shooting(t)
            hills(0.92f, 0.03f, Color(0xFF060818), 4)
        }
        Scene.AURORA -> {
            sky(0xFF050B22, 0xFF0C2440, 0xFF17455A)
            stars(100, t, 0.8f)
            for (b in 0 until 3) {
                val c = Color(listOf(0xFF52F2A8, 0xFF4FD6E8, 0xFFB07BFF)[b])
                val n = 56
                for (k in 0 until n) {
                    val x = k / (n - 1f)
                    val y = hh * (0.3f + 0.1f * b + 0.07f * sin(x * 5 + t * 0.35f + b * 2) + 0.03f * sin(x * 13 - t * 0.5f + b))
                    val l = hh * (0.2f + 0.08f * sin(x * 9 + t * 0.6f + b * 3))
                    val a = 0.2f + 0.16f * sin(x * 21 + t * 0.9f + b * 4)
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.copy(alpha = a), Color.Transparent), y - l, y + l * 0.25f), Offset(x * w - w / n * 0.5f, y - l), Size(w / n * 1.15f, l * 1.25f))
                }
            }
            hills(0.88f, 0.04f, Color(0xFF07182A), 2)
            for (i in 0 until 12) pine(w * (i + h(i, 95)) / 12f, hh * 0.95f, u * (3f + 2.4f * h(i, 97)), Color(0xFF04101D))
        }
        Scene.SPACE -> {
            sky(0xFF07061A, 0xFF1C1140, 0xFF3A1B52)
            glow(w * 0.2f, hh * 0.65f, u * 70, Color(0xFF6B3FA0), 0.35f)
            glow(w * 0.9f, hh * 0.35f, u * 55, Color(0xFF2B6CB0), 0.35f)
            stars(130, t)
            val x = w * 0.78f
            val y = hh * 0.14f + sin(t * 0.4f) * u
            rotate(-18f, Offset(x, y)) {
                drawArc(Color(0xFFE8CFA0), 180f, 180f, false, Offset(x - u * 21, y - u * 5), Size(u * 42, u * 10), style = Stroke(u * 1.6f))
                drawCircle(Brush.linearGradient(listOf(Color(0xFFFFD9A0), Color(0xFFC8743E)), Offset(x - u * 9, y - u * 9), Offset(x + u * 9, y + u * 9)), u * 11, Offset(x, y))
                drawArc(Color(0xFFE8CFA0), 0f, 180f, false, Offset(x - u * 21, y - u * 5), Size(u * 42, u * 10), style = Stroke(u * 1.6f))
            }
            drawCircle(Brush.linearGradient(listOf(Color(0xFF8FE0E8), Color(0xFF2A5C9A)), Offset(w * 0.1f, hh * 0.5f), Offset(w * 0.2f, hh * 0.56f)), u * 5.5f, Offset(w * 0.14f, hh * 0.53f))
            val rx = w * (fract(t * 0.035f) * 1.4f - 0.2f) // ロケット
            val ry = hh * (0.62f - 0.3f * fract(t * 0.035f))
            rotate(58f, Offset(rx, ry)) {
                glow(rx, ry + u * 8, u * (4 + sin(t * 20)), Color(0xFFFFA64D), 0.9f)
                drawPath(Path().apply { moveTo(rx - u * 2.4f, ry + u * 2); lineTo(rx - u * 4.4f, ry + u * 6); lineTo(rx + u * 4.4f, ry + u * 6); lineTo(rx + u * 2.4f, ry + u * 2); close() }, Color(0xFFE0564A))
                drawOval(Color(0xFFF4F1EC), Offset(rx - u * 2.7f, ry - u * 7), Size(u * 5.4f, u * 13))
                drawCircle(Color(0xFF3F7FB8), u * 1.2f, Offset(rx, ry - u * 1.6f))
            }
            shooting(t + 3)
        }
        Scene.BALLOONS -> {
            sky(0xFF3A63A8, 0xFF7E9FCC, 0xFFF0B98E)
            clouds(6, t, Color(0x99FFFFFF), 0.05f, 0.75f)
            hills(0.88f, 0.03f, Color(0xFF6B7FA0), 2)
            hills(0.94f, 0.03f, Color(0xFF3F5378), 5)
            val cs = listOf(0xFFE4574F, 0xFFF2B63D, 0xFF3E9C8F, 0xFF6B5BB5, 0xFFE87BA0)
            for (i in 0 until 7) {
                val r = u * (4.5f + 7f * h(i, 111))
                val x = w * (0.1f + 0.8f * fract(i * 0.382f + 0.13f)) + sin(t * 0.25f + i) * u * 3
                balloon(x, hh * (0.08f + 0.72f * (i + 0.2f) / 7f) + sin(t * 0.5f + i * 2) * u * 1.6f, r, Color(cs[i % 5]), Color(0xFFFFF1DC))
            }
        }
        Scene.LANTERNS -> {
            sky(0xFF120A2C, 0xFF3B1F4E, 0xFF8A4A46)
            stars(60, t, 0.6f)
            falling(30, t, -0.022f, 5f) { i, x, y, _ ->
                val s1 = u * (1.6f + 3.6f * h(i, 121).pow(2))
                glow(x, y, s1 * 4.2f, Color(0xFFFFB04D), 0.42f + 0.1f * sin(t * 3 + i))
                drawPath(Path().apply { moveTo(x - s1, y - s1 * 1.2f); quadraticTo(x, y - s1 * 1.7f, x + s1, y - s1 * 1.2f); lineTo(x + s1 * 0.72f, y + s1 * 1.2f); lineTo(x - s1 * 0.72f, y + s1 * 1.2f); close() }, Brush.verticalGradient(listOf(Color(0xFFF08A3C), Color(0xFFFFE9A8)), y - s1 * 1.5f, y + s1 * 1.2f))
            }
            hills(0.93f, 0.02f, Color(0xFF180B24), 3)
        }
        Scene.CONFETTI -> {
            sky(0xFF4A2C82, 0xFFB03C78, 0xFFF0904A)
            for (i in 0 until 9) glow(w * h(i, 131), hh * h(i, 132), u * (10 + 14 * h(i, 133)), Color(0xFFFFE0F0), 0.12f + 0.06f * sin(t + i))
            val cs = listOf(0xFFFFD166, 0xFF6BE0C8, 0xFFFF7D8E, 0xFF8AB8FF, 0xFFFFFFFF)
            falling(90, t, 0.09f, 6f) { i, x, y, a ->
                val c = Color(cs[i % 5])
                val sx = u * (1.1f + 1.1f * h(i, 7))
                translate(x, y) { rotate(a * 2, Offset.Zero) {
                    if (i % 3 == 0) drawCircle(c, sx * 0.6f, Offset.Zero) else drawRect(c, Offset(-sx, -sx * 0.45f * cos(t * 3 + i)), Size(sx * 2, sx * 0.9f * kotlin.math.abs(cos(t * 3 + i))))
                } }
            }
        }
        Scene.SUNNY -> {
            sky(0xFF1E6FB8, 0xFF4E9FD8, 0xFF9CCBE6)
            val x = w * 0.74f
            val y = hh * 0.13f
            glow(x, y, u * 52, Color(0xFFFFF3B8), 0.7f)
            for (k in 0 until 12) {
                val a = k / 12f * TAU + t * 0.12f
                val l = u * (19 + 1.5f * sin(t * 1.5f + k))
                drawLine(Color(0xFFFFE27A), Offset(x + cos(a) * u * 14, y + sin(a) * u * 14), Offset(x + cos(a) * l, y + sin(a) * l), u * 1.5f, StrokeCap.Round)
            }
            drawCircle(Color(0xFFFFE27A), u * 11, Offset(x, y))
            clouds(6, t, Color(0xCCFFFFFF), 0.22f, 0.72f)
            hills(0.87f, 0.03f, Color(0xFF4F9A62), 1)
            hills(0.94f, 0.02f, Color(0xFF2F7550), 5)
        }
        Scene.CLOUDY -> {
            sky(0xFF4A5A70, 0xFF76889C, 0xFFA3AFBA)
            glow(w * 0.3f, hh * 0.12f, u * 45, Color(0xFFFFF4DA), 0.4f)
            clouds(5, t * 0.7f, Color(0x77DCE4EC), 0.06f, 0.5f, 1.9f)
            clouds(7, t * 1.6f, Color(0xAAC6D0DA), 0.16f, 0.72f, 1.3f)
            hills(0.86f, 0.03f, Color(0xFF55706B), 2)
            hills(0.94f, 0.02f, Color(0xFF39524F), 6)
        }
        Scene.RAIN -> {
            sky(0xFF25354A, 0xFF3F566E, 0xFF5F7A8C)
            clouds(5, t, Color(0x997A8EA2), 0.03f, 0.22f, 1.8f)
            rain(110, t)
            for (i in 0 until 16) { // 水たまりの波紋
                val x = t * 0.7f + h(i, 141)
                val n = floor(x).toInt() * 16 + i
                val k = fract(x)
                val r = u * 7 * k
                drawOval(Color(0xFFCFE2F2).copy(alpha = 0.6f * (1 - k)), Offset(h(n, 142) * w - r, hh * (0.84f + 0.14f * h(n, 143)) - r * 0.3f), Size(r * 2, r * 0.6f), style = Stroke(u * 0.3f))
            }
        }
        Scene.THUNDER -> {
            sky(0xFF14162C, 0xFF2C2C4E, 0xFF4A4364)
            // 光は6秒に1回、ゆっくり消える（点滅させない）
            val k = fract(t / 6f)
            val n = floor(t / 6f).toInt()
            val a = if (k < 0.3f) (1 - k / 0.3f).pow(1.5f) else 0f
            if (a > 0f) {
                var x = w * (0.2f + 0.6f * h(n, 151))
                var y = hh * 0.12f
                glow(x, y, u * 60, Color(0xFFCFC8FF), 0.4f * a)
                val p = Path().apply { moveTo(x, y) }
                for (j in 0 until 7) { x += (h(n * 7 + j, 152) - 0.5f) * u * 16; y += hh * 0.075f; p.lineTo(x, y) }
                drawPath(p, Color(0xFFFFF3B8).copy(alpha = a), style = Stroke(u * 0.9f, cap = StrokeCap.Round))
            }
            clouds(6, t, Color(0xCC4C4B70), 0.03f, 0.2f, 1.9f)
            rain(80, t)
        }
        Scene.ISLAND -> {
            sky(0xFF2E9BD6, 0xFF7CCBE6, 0xFFFFE3B0)
            val sun = Offset(w * 0.3f, hh * 0.16f)
            glow(sun.x, sun.y, u * 55, Color(0xFFFFF6C8), 0.75f)
            drawCircle(Color(0xFFFFF3C0), u * 9, sun)
            clouds(4, t, Color(0xCCFFFFFF), 0.14f, 0.46f)
            val sea = hh * 0.6f
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1C87B8), Color(0xFF2FC4C0), Color(0xFF9CEBD8)), sea, hh * 0.86f), Offset(0f, sea), Size(w, hh - sea))
            drawPath(Path().apply { moveTo(w * 0.62f, sea); quadraticTo(w * 0.78f, sea - hh * 0.06f, w * 0.95f, sea); close() }, Color(0xFF3E8F78))
            for (i in 0 until 34) { // 波のきらめき
                val y = sea + (hh * 0.24f) * h(i, 171).pow(0.8f)
                val l = u * (2 + 5 * h(i, 172)) * (0.4f + (y - sea) / (hh * 0.24f))
                val x = (h(i, 173) + 0.02f * sin(t * 0.6f + i)) * w
                drawLine(Color.White.copy(alpha = 0.2f + 0.45f * (0.5f + 0.5f * sin(t * 1.6f + i * 2))), Offset(x - l, y), Offset(x + l, y), u * 0.45f, StrokeCap.Round)
            }
            val tide = hh * 0.855f + sin(t * 0.7f) * hh * 0.012f
            fun shore(dy: Float) = Path().apply {
                moveTo(0f, hh); lineTo(0f, tide + dy)
                for (k in 0..24) lineTo(w * k / 24f, tide + dy - hh * 0.03f * sin(k / 24f * 3f) + u * 0.9f * sin(k * 0.9f + t * 0.8f))
                lineTo(w, hh); close()
            }
            drawPath(shore(-u * 1.6f), Color(0xB3FFFFFF))
            drawPath(shore(0f), Color(0xFFF6DFAE))
            palm(w * 0.97f, hh * 0.97f, min(hh * 0.56f, w * 1.1f), -1, t)
            palm(w * 0.03f, hh * 1.0f, min(hh * 0.4f, w * 0.8f), 1, t + 2)
        }
        Scene.HOTARU -> {
            sky(0xFF06122A, 0xFF0F2A3E, 0xFF1D4A48)
            stars(70, t, 0.5f)
            hills(0.56f, 0.04f, Color(0xFF0B2230), 3)
            hills(0.66f, 0.04f, Color(0xFF081B26), 6)
            drawPath(Path().apply { // 川
                moveTo(w * 0.52f, hh * 0.68f); cubicTo(w * 0.3f, hh * 0.78f, w * 0.8f, hh * 0.84f, w * 0.3f, hh); lineTo(w * 0.95f, hh)
                cubicTo(w * 1.1f, hh * 0.84f, w * 0.5f, hh * 0.78f, w * 0.56f, hh * 0.68f); close()
            }, Brush.verticalGradient(listOf(Color(0xFF2A5D6E), Color(0xFF12313F)), hh * 0.68f, hh))
            for (i in 0 until 46) { // 草
                val x = w * (i + h(i, 181)) / 46f
                val l = hh * (0.06f + 0.1f * h(i, 182))
                drawPath(Path().apply { moveTo(x, hh); quadraticTo(x, hh - l * 0.6f, x + sin(t * 0.7f + i) * u * 2 + (h(i, 183) - 0.5f) * u * 8, hh - l) }, Color(0xFF041017), style = Stroke(u * 0.9f, cap = StrokeCap.Round))
            }
            for (i in 0 until 42) {
                val x = (h(i, 184) + 0.07f * sin(t * 0.23f + i * 1.7f) + 0.03f * sin(t * 0.6f + i)) * w
                val y = (0.36f + 0.58f * h(i, 185) + 0.04f * sin(t * 0.31f + i * 2.3f)) * hh
                val a = (0.5f + 0.5f * sin(t * (0.9f + 0.5f * h(i, 186)) + i * 1.9f)).pow(1.6f)
                glow(x, y, u * (3.2f + 3f * h(i, 187)), Color(0xFFC8FF6A), 0.75f * a)
                drawCircle(Color(0xFFF4FFC0).copy(alpha = a), u * 0.55f, Offset(x, y))
            }
        }
        Scene.HIMAWARI -> {
            sky(0xFF2A86CF, 0xFF6FB9E6, 0xFFD6EFF6)
            glow(w * 0.78f, hh * 0.1f, u * 55, Color(0xFFFFF6C0), 0.8f)
            clouds(5, t, Color(0xE6FFFFFF), 0.1f, 0.44f, 1.3f)
            hills(0.6f, 0.03f, Color(0xFF5FA05A), 2)
            drawRect(Color(0xFF3F7F3C), Offset(0f, hh * 0.64f), Size(w, hh * 0.36f))
            for (row in 0 until 7) { // 奥から手前へ
                val k = row / 6f
                val r = u * (1.5f + 8.5f * k * k)
                val n = (w / (r * 2.5f)).toInt() + 2
                for (j in 0 until n) {
                    val i = row * 60 + j
                    val x = (j + 0.5f * (row % 2) + 0.35f * (h(i, 191) - 0.5f)) * r * 2.5f
                    val y = hh * (0.635f + 0.27f * k.pow(1.4f)) + (h(i, 192) - 0.5f) * r * 0.8f
                    sunflower(x + sin(t * 0.9f + x * 0.01f + row) * r * 0.1f, y, r, t + i)
                }
            }
        }
        Scene.UNKAI -> {
            sky(0xFF5A3A6E, 0xFFE08A4E, 0xFFFFDC8C)
            val y = hh * 0.44f
            glow(w / 2, y, u * (90 + 3 * sin(t * 0.5f)), Color(0xFFFFE9A8), 0.75f)
            for (k in 0 until 14) { // 光の筋
                val a = k / 14f * TAU + t * 0.03f
                drawPath(Path().apply {
                    moveTo(w / 2, y); lineTo(w / 2 + cos(a - 0.05f) * u * 130, y + sin(a - 0.05f) * u * 130); lineTo(w / 2 + cos(a + 0.05f) * u * 130, y + sin(a + 0.05f) * u * 130); close()
                }, Brush.radialGradient(listOf(Color(0x55FFF3C0), Color.Transparent), Offset(w / 2, y), u * 110))
            }
            drawCircle(Color(0xFFFFFBE6), u * 11, Offset(w / 2, y))
            hills(0.6f, 0.05f, Color(0xFF7A4A5E), 4, 1.4f)
            for (layer in 0 until 5) { // 流れる雲の海
                val c = lerp(Color(0xFFFFC98A), Color(0xFFFFF4DC), layer / 4f)
                val top = hh * (0.6f + 0.085f * layer)
                val r = u * (7 + 3.4f * layer)
                val step = r * 1.25f
                val n = (w / step).toInt() + 4
                val move = t * u * (0.5f + 0.45f * layer)
                val first = floor(move / step).toInt()
                drawPath(Path().apply {
                    for (j in 0 until n) {
                        val q = j + first
                        val x = q * step - move - step
                        val rr = r * (0.75f + 0.5f * h(q + layer * 97, 195))
                        addOval(Rect(x - rr, top - rr * 0.62f, x + rr, top + rr * 0.9f))
                    }
                    addRect(Rect(0f, top + r * 0.1f, w, hh))
                }, Brush.verticalGradient(listOf(c, lerp(c, Color(0xFFD98A66), 0.45f)), top - r * 0.6f, top + hh * 0.16f))
            }
            for (i in 0 until 30) drawCircle(Color(0xFFFFF6C8).copy(alpha = 0.7f * (0.5f + 0.5f * sin(t * 1.5f + i * 2))), u * (0.3f + 0.5f * h(i, 196)), Offset(h(i, 197) * w, hh * (0.12f + 0.5f * h(i, 198))))
        }
        Scene.KUJIRA -> {
            sky(0xFF131A4A, 0xFF4A4A9A, 0xFFF0A0A8)
            stars(90, t, 0.55f)
            clouds(5, t, Color(0x66FFD9E6), 0.06f, 0.5f, 1.3f)
            val s = min(u * 34, hh * 0.24f)
            whale(w * (0.5f + 0.05f * sin(t * 0.16f)), hh * 0.38f + sin(t * 0.5f) * u * 2.5f, s, t)
            clouds(6, t * 1.8f, Color(0xCCFFEAF0), 0.66f, 1.0f, 2.0f)
            falling(26, t, -0.03f, 5f) { i, x, yy, _ -> drawCircle(Color(0xFFFFF3C8).copy(alpha = 0.35f + 0.5f * (0.5f + 0.5f * sin(t * 2 + i))), u * (0.3f + 0.6f * h(i, 199)), Offset(x, yy)) }
        }
    }
}

/** dir は幹が傾く向き */
private fun DrawScope.palm(x: Float, base: Float, tall: Float, dir: Int, t: Float) {
    val sway = sin(t * 0.7f) * tall * 0.012f
    val top = Offset(x + dir * tall * 0.3f + sway, base - tall)
    fun trunk(k: Float): Offset { // 2次曲線の上の点
        val c = Offset(x + dir * tall * 0.02f, base - tall * 0.55f)
        val a = 1 - k
        return Offset(a * a * x + 2 * a * k * c.x + k * k * top.x, a * a * base + 2 * a * k * c.y + k * k * top.y)
    }
    for (i in 0 until 26) drawLine(if (i % 2 == 0) Color(0xFF7A5536) else Color(0xFF8D6541), trunk(i / 26f), trunk((i + 1) / 26f), tall * (0.055f - 0.022f * i / 26f), StrokeCap.Round)
    for (j in 0 until 9) {
        val a = (-172f + j * 20.5f + sin(t * 0.9f + j) * 2.5f) * (TAU / 360f)
        val l = tall * (0.36f + 0.05f * h(j, 175))
        val mid = Offset(top.x + cos(a) * l * 0.55f, top.y + sin(a) * l * 0.55f - l * 0.1f)
        val tip = Offset(top.x + cos(a) * l, top.y + sin(a) * l * 0.55f + l * 0.42f)
        val c = if (j % 2 == 0) Color(0xFF1F7A48) else Color(0xFF2F9A58)
        drawPath(Path().apply {
            moveTo(top.x, top.y)
            quadraticTo(mid.x, mid.y - l * 0.12f, tip.x, tip.y)
            quadraticTo(mid.x - cos(a) * l * 0.05f, mid.y + l * 0.14f, top.x, top.y)
            close()
        }, c)
    }
    for (d in listOf(-0.03f, 0.015f, 0.05f)) drawCircle(Color(0xFF6B4226), tall * 0.024f, Offset(top.x + d * tall, top.y + tall * 0.03f))
}

private fun DrawScope.sunflower(x: Float, y: Float, r: Float, t: Float) {
    drawLine(Color(0xFF2E6B34), Offset(x, y), Offset(x, y + r * 3.2f), r * 0.2f)
    drawOval(Color(0xFF3F8A42), Offset(x - r * 1.15f, y + r * 1.25f), Size(r * 1.1f, r * 0.5f))
    drawOval(Color(0xFF3F8A42), Offset(x + r * 0.05f, y + r * 1.6f), Size(r * 1.1f, r * 0.5f))
    val n = if (r < u * 3) 10 else 16
    rotate(sin(t * 0.8f) * 4, Offset(x, y)) {
        for (k in 0 until n) rotate(k * 360f / n, Offset(x, y)) {
            drawOval(if (k % 2 == 0) Color(0xFFFFC928) else Color(0xFFFFB014), Offset(x - r * 0.19f, y - r), Size(r * 0.38f, r * 0.72f))
        }
        drawCircle(Color(0xFF6B3E1E), r * 0.46f, Offset(x, y))
        drawCircle(Color(0xFF8A5528), r * 0.28f, Offset(x, y))
    }
}

private fun DrawScope.whale(x: Float, y: Float, s: Float, t: Float) {
    val tail = sin(t * 0.9f) * s * 0.12f
    val body = Brush.verticalGradient(listOf(Color(0xFF5E7FD0), Color(0xFF2C3E86)), y - s * 0.5f, y + s * 0.45f)
    glow(x, y, s * 1.5f, Color(0xFFBFD0FF), 0.28f)
    // 尾びれ
    drawPath(Path().apply {
        moveTo(x + s * 0.92f, y - s * 0.02f + tail * 0.5f)
        quadraticTo(x + s * 1.12f, y - s * 0.16f + tail, x + s * 1.42f, y - s * 0.44f + tail)
        quadraticTo(x + s * 1.36f, y - s * 0.16f + tail, x + s * 1.2f, y - s * 0.04f + tail)
        quadraticTo(x + s * 1.38f, y + s * 0.02f + tail, x + s * 1.44f, y + s * 0.22f + tail)
        quadraticTo(x + s * 1.12f, y + s * 0.14f + tail, x + s * 0.92f, y + s * 0.1f + tail * 0.5f)
        close()
    }, Color(0xFF3F57A8))
    val shape = Path().apply {
        moveTo(x - s * 1.05f, y + s * 0.02f)
        cubicTo(x - s * 1.02f, y - s * 0.52f, x - s * 0.1f, y - s * 0.56f, x + s * 0.4f, y - s * 0.26f)
        cubicTo(x + s * 0.66f, y - s * 0.12f, x + s * 0.84f, y - s * 0.06f, x + s * 1.04f, y + tail * 0.6f)
        cubicTo(x + s * 0.8f, y + s * 0.2f, x + s * 0.4f, y + s * 0.44f, x - s * 0.2f, y + s * 0.46f)
        cubicTo(x - s * 0.75f, y + s * 0.46f, x - s * 1.06f, y + s * 0.3f, x - s * 1.05f, y + s * 0.02f)
        close()
    }
    drawPath(shape, body)
    // おなか
    drawPath(Path().apply {
        moveTo(x - s * 1.04f, y + s * 0.1f)
        cubicTo(x - s * 0.6f, y + s * 0.26f, x - s * 0.1f, y + s * 0.26f, x + s * 0.3f, y + s * 0.3f)
        cubicTo(x, y + s * 0.46f, x - s * 0.3f, y + s * 0.46f, x - s * 0.4f, y + s * 0.45f)
        cubicTo(x - s * 0.8f, y + s * 0.42f, x - s * 1.02f, y + s * 0.3f, x - s * 1.04f, y + s * 0.1f)
        close()
    }, Color(0xFFDDE6FF))
    for (k in 0 until 4) drawLine(Color(0x553F57A8), Offset(x - s * (0.9f - 0.04f * k), y + s * (0.2f + 0.05f * k)), Offset(x - s * (0.25f + 0.05f * k), y + s * (0.285f + 0.04f * k)), s * 0.012f)
    drawCircle(Color(0xFF10183F), s * 0.035f, Offset(x - s * 0.74f, y + s * 0.03f))
    drawCircle(Color.White, s * 0.012f, Offset(x - s * 0.75f, y + s * 0.02f))
    rotate(8 * sin(t * 0.9f), Offset(x - s * 0.3f, y + s * 0.25f)) { // 胸びれ
        drawPath(Path().apply {
            moveTo(x - s * 0.42f, y + s * 0.2f)
            quadraticTo(x - s * 0.28f, y + s * 0.62f, x + s * 0.12f, y + s * 0.72f)
            quadraticTo(x - s * 0.04f, y + s * 0.42f, x - s * 0.14f, y + s * 0.2f)
            close()
        }, Color(0xFF34499A))
    }
    for (i in 0 until 9) { // 背中から吹き出す星
        val k = fract(t * 0.16f + i / 9f)
        val a = (h(i, 201) - 0.5f) * 1.3f
        drawCircle(Color(0xFFFFF3B8).copy(alpha = 1 - k), s * 0.022f * (1.3f - k), Offset(x - s * 0.45f + sin(a) * s * 0.55f * k, y - s * 0.43f - s * 0.5f * k * (1.7f - k)))
    }
}

private fun DrawScope.shooting(t: Float) {
    val x = t / 5f
    val k = fract(x) / 0.22f
    if (k > 1) return
    val n = floor(x).toInt()
    val a = Offset(w * (0.3f + 0.7f * h(n, 161)) - k * u * 55, hh * (0.05f + 0.25f * h(n, 162)) + k * u * 28)
    val b = Offset(a.x + u * 18, a.y - u * 9)
    drawLine(Brush.linearGradient(listOf(Color.White.copy(alpha = 1 - k * 0.6f), Color.Transparent), a, b), a, b, u * 0.6f, StrokeCap.Round)
}
