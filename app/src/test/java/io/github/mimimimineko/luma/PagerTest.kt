package io.github.mimimimineko.luma

import androidx.compose.runtime.mutableLongStateOf
import io.github.mimimimineko.luma.ui.item.Pager
import io.github.mimimimineko.luma.ui.item.Turn
import org.junit.Assert.assertEquals
import org.junit.Test

class PagerTest {
    private val seconds = mutableLongStateOf(0)

    @Test
    fun aPageTurnedByHandStaysAWhileThenGoesOn() {
        val turn = Turn(3, 10, seconds)
        seconds.longValue = 10
        assertEquals(1, turn.now)
        turn.go(turn.now + 1)
        assertEquals(2, turn.now)
        seconds.longValue = 39
        assertEquals("短い間隔の枠でも、30秒は待つ", 2, turn.now)
        seconds.longValue = 40
        assertEquals("そこから順に続く", 0, turn.now)
        seconds.longValue = 50
        assertEquals(1, turn.now)
    }

    @Test
    fun pagesComeBeforeTheNextItem() {
        val pager = Pager().apply {
            faces = Turn(2, 1000, seconds)
            pages = Turn(2, 1000, seconds)
        }
        pager.next()
        assertEquals(1 to 0, pager.pages!!.now to pager.faces!!.now)
        pager.next()
        assertEquals(1, pager.faces!!.now)
        pager.pages = null
        pager.back()
        assertEquals(0, pager.faces!!.now)
        pager.back()
        assertEquals("初めの前は終わり", 1, pager.faces!!.now)
    }
}
