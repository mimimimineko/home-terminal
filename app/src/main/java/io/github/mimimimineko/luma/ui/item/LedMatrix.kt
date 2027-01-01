package io.github.mimimimineko.luma.ui.item

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import io.github.mimimimineko.luma.R
import kotlin.math.floor
import kotlinx.coroutines.delay

internal enum class LedInk(val color: Color) { WHITE(Color(0xFFF4F4FF)), ORANGE(Color(0xFFFF9A2E)), YELLOW(Color(0xFFF2EE3C)) }

/** 電光掲示板の1行。[note] は、遅れや最終のしるし。 */
internal data class LedRow(val type: String, val color: Color, val to: String, val cars: String, val time: String, val note: String)

/** 粒の並びに描いた、電光掲示板の中身。下の1行には [words] が流れる。2色だけのテーマでは、色を白だけにする。 */
@Composable
internal fun LedMatrix(rows: List<LedRow>, words: List<Pair<String, LedInk>>, mono: Boolean, modifier: Modifier) = BoxWithConstraints(
    modifier.clipToBounds().semantics { contentDescription = (rows.map { "${it.type} ${it.time} ${it.to} ${it.cars} ${it.note}".trim() } + words.map { it.first }).joinToString("、") },
) {
    val context = LocalContext.current
    // 粒の大きさがそろうよう整数にする。縮めた見本では1より小さくなるので、そのまま使う。
    val dot = (constraints.maxHeight / ((rows.size + 1f) * ROW)).let { if (it >= 1f) floor(it) else it }
    val wide = (constraints.maxWidth / dot).toInt()
    val face = remember(context) { ledFace(context) }
    val upper = remember(rows, wide, mono) { drawRows(rows, wide, face, mono) }
    val lower = remember(words, mono) { drawWords(words, face, mono) }
    val mesh = remember(dot) { ShaderBrush(ImageShader(mesh(dot.toInt().coerceAtLeast(1)), TileMode.Repeated, TileMode.Repeated)) }
    // 位置の時刻は30秒ごとに変わる。そのたびに流し直すと長い知らせを終わりまで読めないので、先頭の文が変わったときだけ左端に戻す。
    val head = words.firstOrNull()?.first
    var shift by remember(head) { mutableIntStateOf(0) }
    val length by rememberUpdatedState(lower.width)
    val still = LocalStill.current || lower.width <= wide
    // 初めは左端から見せ、読み終えるころに動き出す。左へ抜けたら、右の端からまた入ってくる。
    LaunchedEffect(head, wide, still) {
        shift = 0
        if (still) return@LaunchedEffect
        delay(REST_MILLIS)
        var from = 0
        var start = withFrameNanos { it }
        while (true) withFrameNanos { t ->
            shift = from - ((t - start) / 1e9f * DOTS_PER_SECOND).toInt()
            if (shift < -length) {
                from = wide
                start = t
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF050505))
        // 粒の大きさは整数なので、余った高さは上下に分ける。
        fun Int.dots() = (this * dot).toInt()
        val rest = (size.height.toInt() - ((rows.size + 1) * ROW).dots()).coerceAtLeast(0) / 2
        val top = IntOffset(0, rest)
        drawImage(upper, IntOffset.Zero, IntSize(upper.width, upper.height), top, IntSize(upper.width.dots(), upper.height.dots()), filterQuality = FilterQuality.None)
        drawImage(lower, IntOffset.Zero, IntSize(lower.width, lower.height), IntOffset(shift.dots(), rest + (rows.size * ROW).dots()), IntSize(lower.width.dots(), lower.height.dots()), filterQuality = FilterQuality.None)
        if (dot >= 3) translate(top = rest.toFloat()) { drawRect(mesh, Offset(0f, -rest.toFloat()), size) }
    }
}

/** 1行の高さの粒の数。漢字の線がつぶれない細かさにする。 */
private const val ROW = 26
private const val LETTERS = 23f
private const val DOTS_PER_SECOND = 55f
private const val REST_MILLIS = 3000L
private val off = Color(0xFF0B0B0B)

private fun ledFace(context: Context): Typeface = ResourcesCompat.getFont(context, R.font.zen_kaku_bold) ?: Typeface.DEFAULT_BOLD

private fun paint(face: Typeface) = Paint().apply {
    typeface = face
    textSize = LETTERS
    isAntiAlias = false
    isSubpixelText = false
}

/** [width] に収まるよう、長い文字は横に縮めて書く。 */
private fun Canvas.write(text: String, left: Float, width: Float, row: Int, color: Color, paint: Paint, right: Boolean = false) {
    paint.color = color.toArgb()
    paint.textScaleX = 1f
    val natural = paint.measureText(text)
    if (natural > width) paint.textScaleX = width / natural
    val own = minOf(natural, width)
    drawText(text, if (right) left + width - own else left, row * ROW + ROW * 0.84f, paint)
}

private fun drawRows(rows: List<LedRow>, wide: Int, face: Typeface, mono: Boolean): ImageBitmap {
    val bitmap = Bitmap.createBitmap(wide.coerceAtLeast(1), rows.size.coerceAtLeast(1) * ROW, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = paint(face)
    val white = LedInk.WHITE.color
    val cars = rows.any { it.cars.isNotEmpty() }
    val notes = rows.any { it.note.isNotEmpty() }
    val type = wide * 0.24f
    val time = wide * 0.22f
    val carsWide = if (cars) wide * 0.14f else 0f
    val noteWide = if (notes) wide * 0.2f else 0f
    rows.forEachIndexed { i, r ->
        val ground = Paint().apply { color = (if (mono) white else r.color).toArgb() }
        if (r.type.isNotEmpty()) canvas.drawRect(0f, i * ROW + 1f, type, (i + 1) * ROW - 1f, ground)
        val ink = if (mono) Color.Black else inkOn(r.color)
        paint.textScaleX = 1f
        val length = minOf(paint.measureText(r.type), type - 6)
        canvas.write(r.type, (type - length) / 2, type - 6, i, ink, paint)
        canvas.write(r.to, type + 6, wide - type - time - carsWide - noteWide - 12, i, white, paint)
        if (cars) canvas.write(r.cars, wide - time - carsWide - noteWide - 4, carsWide, i, white, paint, right = true)
        if (notes) canvas.write(r.note, wide - time - noteWide, noteWide - 4, i, if (mono) white else LedInk.YELLOW.color, paint, right = true)
        canvas.write(r.time, wide - time + 4, time - 5, i, white, paint, right = true)
    }
    return bitmap.asImageBitmap()
}

private fun drawWords(words: List<Pair<String, LedInk>>, face: Typeface, mono: Boolean): ImageBitmap {
    val paint = paint(face)
    val cut = words.map { (text, ink) -> text.take(LONGEST) to ink }
    val widths = cut.map { paint.measureText(it.first) + GAP }
    val bitmap = Bitmap.createBitmap(widths.sum().toInt().coerceAtLeast(1), ROW, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    var at = 2f
    cut.forEachIndexed { i, (text, ink) ->
        canvas.write(text, at, widths[i], 0, if (mono) LedInk.WHITE.color else ink.color, paint)
        at += widths[i]
    }
    return bitmap.asImageBitmap()
}

/** 粒と粒のすきま。丸い穴の開いた黒い板を敷きつめる。 */
private fun mesh(dot: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(dot, dot, Bitmap.Config.ARGB_8888)
    val middle = (dot - 1) / 2f
    val reach = dot * 0.5f
    for (x in 0 until dot) for (y in 0 until dot) {
        val away = kotlin.math.hypot(x - middle, y - middle)
        val dark = ((away - reach + 0.9f) / 0.9f).coerceIn(0f, 1f)
        bitmap.setPixel(x, y, off.copy(alpha = dark * 0.85f).toArgb())
    }
    return bitmap.asImageBitmap()
}

private const val LONGEST = 200
private const val GAP = 46f
