package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** [fit] のうち、いちばん長いものの幅。文字の大きさに対する割合。何もなければ 0。 */
@Composable
internal fun rememberWidest(fit: List<String>, style: TextStyle): Float {
    if (fit.isEmpty()) return 0f
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    return remember(fit, style.fontFamily, style.fontWeight, density) {
        val big = style.copy(fontSize = 100.sp)
        fit.distinct().maxOf { measurer.measure(it, big, softWrap = false, maxLines = 1).multiParagraph.maxIntrinsicWidth } / with(density) { 100.sp.toPx() }
    }
}

/**
 * 表示が変わっても文字の大きさが揺れないようにする。
 * 実際に出す文字だけでなく、幅が文字の [widest] 倍のものが来ても入る大きさを選ぶ。
 * 数字の幅は、書体のほうでそろえてある（tools/tabular_digits.py）。
 */
internal data class SteadySize(private val min: TextUnit, private val max: TextUnit, private val steps: Int, private val widest: Float) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        fun at(step: Int): TextUnit = (min.value + (max.value - min.value) * step / steps).sp
        fun fits(step: Int) = at(step).let { size ->
            (!constraints.hasBoundedWidth || widest * size.toPx() <= constraints.maxWidth) && performLayout(constraints, text, size).complete
        }
        if (fits(steps)) return max
        // 入る大きさの中でいちばん大きいものを、半分ずつ絞って探す。
        var low = 0
        var high = steps
        while (high - low > 1) {
            val middle = (low + high) / 2
            if (fits(middle)) low = middle else high = middle
        }
        return at(low)
    }

    private val TextLayoutResult.complete get() = !hasVisualOverflow && (lineCount == 0 || !isLineEllipsized(lineCount - 1))
}
