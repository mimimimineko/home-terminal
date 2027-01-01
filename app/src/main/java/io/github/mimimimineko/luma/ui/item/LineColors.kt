package io.github.mimimimineko.luma.ui.item

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

internal fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

/** [ground] の上に置く文字の色。白か黒の、読みやすいほう。 */
internal fun inkOn(ground: Color): Color = Color(0xFF111111).let { if (contrast(it, ground) >= contrast(Color.White, ground)) it else Color.White }

/** 路線カラーを文字に使うときの色。黄色など地に沈む色は、読める濃さになるまで黒か白に寄せる。 */
internal fun readable(color: Color, ground: Color): Color {
    val toward = inkOn(ground)
    return (0..20).asSequence().map { lerp(color, toward, it / 20f) }.first { contrast(it, ground) >= READABLE || it == toward }
}

/** 大きい文字に求められる濃さの比。 */
private const val READABLE = 3.2f
