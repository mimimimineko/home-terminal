package io.github.mimimimineko.luma.ui.item

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** 枠の中で順に替わるものの、いまの番号。ふだんは時刻で進み、手で送ったらそこから数え直す。 */
class Turn(val count: Int, each: Long, private val seconds: State<Long>) {
    private val each = each.coerceAtLeast(1)

    private class Held(val page: Int, val since: Long)

    private var held by mutableStateOf<Held?>(null)

    val now: Int
        get() {
            val h = held ?: return (seconds.value / each).mod(count)
            // 手で出したものは読むためのものなので、短い間隔の枠でも、しばらくそのままにする。
            val hold = maxOf(each, LEAST_HOLD)
            val past = seconds.value - h.since
            return (h.page + if (past < hold) 0 else 1 + (past - hold) / each).mod(count)
        }

    fun go(page: Int) {
        held = Held(page.mod(count), seconds.value)
    }

    companion object {
        const val LEAST_HOLD = 30L
    }
}

@Composable
internal fun rememberTurn(count: Int, each: Long, seconds: State<Long>) = remember(count, each, seconds) { Turn(count, each, seconds) }

/** 1つの枠を手で送る。中身が何ページかに分かれていれば先にページを送り、終わりまで来たら次の中身へ移る。 */
class Pager {
    /** 枠の中で入れ替わる項目。 */
    var faces by mutableStateOf<Turn?>(null)

    /** いまの項目の中のページ。 */
    var pages by mutableStateOf<Turn?>(null)

    val turns get() = faces != null || pages != null

    fun next() = move(1)
    fun back() = move(-1)

    private fun move(step: Int) {
        val inner = pages
        val outer = faces
        if (inner != null && (outer == null || inner.now + step in 0 until inner.count)) inner.go(inner.now + step) else outer?.go(outer.now + step)
    }
}

internal val LocalPager = staticCompositionLocalOf<Pager?> { null }
