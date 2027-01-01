package io.github.mimimimineko.luma.ui.motion

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.mimimimineko.luma.model.Item

/** 画面に置かれた項目。[area] は置き場全体を 1x1 としたときの場所。 */
data class Placed(val item: Item, val area: Rect, val fill: Color)

/**
 * 「流れて並び替わる」動きのあいだ、前後の画面が互いの配置を知るためのもの。
 * 両方の画面にある項目は、前の場所から次の場所へ、大きさを変えながら動く。
 */
class Passage(private val paired: Boolean = true, val progress: () -> Float) {
    var from by mutableStateOf(emptyList<Placed>())
    var to by mutableStateOf(emptyList<Placed>())

    private val pairs by derivedStateOf { if (paired) pair(from.map { it.item }, to.map { it.item }) else emptyMap() }

    fun partner(item: Item, entering: Boolean): Placed? =
        if (entering) pairs.entries.firstOrNull { it.value == item.id }?.let { p -> from.first { it.item.id == p.key } }
        else pairs[item.id]?.let { id -> to.first { it.item.id == id } }

    companion object {
        /** 同じ種類で同じ中身の項目を、前の画面の id から次の画面の id へ結ぶ。 */
        fun pair(from: List<Item>, to: List<Item>): Map<String, String> {
            val left = to.toMutableList()
            return buildMap {
                for (item in from) {
                    val same = left.firstOrNull { it.kind == item.kind && it.options == item.options } ?: continue
                    left -= same
                    put(item.id, same.id)
                }
            }
        }
    }
}

/** 1つの画面から見た [Passage]。 */
class Side(private val passage: Passage, val entering: Boolean) {
    val progress get() = passage.progress()

    fun place(items: List<Placed>) {
        if (entering) passage.to = items else passage.from = items
    }

    fun partner(item: Item) = passage.partner(item, entering)

    /** いまの場所。[partner] がなければ動かない。 */
    fun area(own: Rect, partner: Placed?): Rect = when {
        partner == null -> own
        entering -> lerp(partner.area, own, progress)
        else -> lerp(own, partner.area, progress)
    }

    /** 地の色も移り変わらせる。透明との間では、色を変えずに濃さだけを変える。 */
    fun fill(own: Color, partner: Placed?): Color {
        val other = partner?.fill ?: return own
        val t = if (entering) progress else 1 - progress
        return when {
            other.alpha == 0f -> own.copy(alpha = own.alpha * t)
            own.alpha == 0f -> other.copy(alpha = other.alpha * (1 - t))
            else -> lerp(other, own, t)
        }
    }

    /** 続けて出る項目は、まだほとんど動かないうちに入れ替えて1つに見せ、そうでない項目は、消えてから現れるようにする。 */
    fun alpha(shared: Boolean): Float = when {
        shared && entering -> progress / 0.12f
        shared -> 1 - (progress - 0.04f) / 0.1f
        entering -> (progress - 0.5f) / 0.5f
        else -> 1 - progress / 0.4f
    }.coerceIn(0f, 1f)
}

val LocalSide = compositionLocalOf<Side?> { null }
