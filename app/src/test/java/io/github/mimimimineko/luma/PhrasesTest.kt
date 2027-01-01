package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.PhraseSize
import io.github.mimimimineko.luma.data.Phrases
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.Topic
import io.github.mimimimineko.luma.ui.item.ItemKinds
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhrasesTest {
    private fun at(month: Int, day: Int, hour: Int, sky: Sky = Sky.SUNNY) = Samples.data(LocalDateTime.of(2026, month, day, hour, 0), sky)

    /** 1年じゅう、どの時刻のどの天気でも、長さに合ったことばが出る。 */
    @Test
    fun thereAreWordsForEveryMoment() {
        val longest = mapOf(PhraseSize.FEW to 8, PhraseSize.ONE to 20, PhraseSize.SHORT to 60, PhraseSize.LONG to 200)
        val seen = mutableSetOf<String>()
        for (month in 1..12) for (day in listOf(1, 3, 15, 24, 28)) for (hour in listOf(0, 6, 9, 12, 15, 18, 22)) for (sky in Sky.entries + null) {
            val data = at(month, day, hour, sky ?: Sky.SUNNY)
            val phrases = Phrases(data.now, if (sky == null) null else data.weather.value, data.sun)
            for (size in PhraseSize.entries) for (topic in Topic.entries) {
                val text = phrases.pick(size, topic)
                val where = "${month}月${day}日${hour}時 $sky $size $topic: $text"
                assertTrue(where, text.isNotBlank() && text.length <= longest.getValue(size) && "{" !in text && "null" !in text)
                seen += text
            }
        }
        assertTrue("毎日見ても飽きない数がある: ${seen.size}", seen.size > 300)
    }

    @Test
    fun wordsFollowTheMomentAndStayForAnHour() {
        fun pick(month: Int, day: Int, hour: Int, minute: Long = 0, sky: Sky = Sky.SUNNY) = at(month, day, hour, sky).let { Phrases(it.now.plusMinutes(minute), it.weather.value, it.sun).pick(PhraseSize.SHORT) }
        assertEquals("同じ時間のあいだは変わらない", pick(4, 10, 9), pick(4, 10, 9, 59))
        assertTrue("時間が変わると変わる", (6..21).map { pick(4, 10, it) }.let { all -> all.zipWithNext().count { (a, b) -> a == b } <= 1 && all.toSet().size >= 8 })
    }

    /** 表示の例は、情報のない状態からでも、すべて違う場面として作れる。 */
    @Test
    fun everyExampleCanBeMade() {
        val data = Samples.data()
        for (kind in ItemKinds.all) {
            for (e in kind.examples) e.data(data, ItemKinds.create(kind, "x"))
            assertEquals(kind.label, kind.examples.size, kind.examples.map { it.label }.distinct().size)
            assertFalse("条件を選べる項目には、その説明がある: ${kind.label}", kind.notable != null && kind.notableWhen.isEmpty())
        }
    }
}
