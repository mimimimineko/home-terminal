package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.CountdownPlan
import io.github.mimimimineko.luma.data.Holidays
import io.github.mimimimineko.luma.data.Repeat
import io.github.mimimimineko.luma.data.Shift
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarTest {
    private fun d(text: String) = LocalDate.parse(text)
    private fun holidays(year: Int) = generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == year }.filter { Holidays.name(it) != null }.map { "${it.monthValue}/${it.dayOfMonth}" }.toList()

    /** 内閣府が発表している2026年と2027年の祝日。振替休日と、祝日にはさまれた休日を含む。 */
    @Test
    fun holidaysMatchTheOfficialCalendar() {
        assertEquals(listOf("1/1", "1/12", "2/11", "2/23", "3/20", "4/29", "5/3", "5/4", "5/5", "5/6", "7/20", "8/11", "9/21", "9/22", "9/23", "10/12", "11/3", "11/23"), holidays(2026))
        assertEquals(listOf("1/1", "1/11", "2/11", "2/23", "3/21", "3/22", "4/29", "5/3", "5/4", "5/5", "7/19", "8/11", "9/20", "9/23", "10/11", "11/3", "11/23"), holidays(2027))
        assertEquals("年が変わっても計算で出る", "元日", Holidays.name(d("2035-01-01")))
    }

    private val payday = CountdownPlan(Repeat.MONTHLY, day = 25, shift = Shift.BEFORE)

    @Test
    fun paydayMovesToTheWeekdayBefore() {
        assertEquals("平日ならそのまま", d("2027-01-25"), payday.target(d("2027-01-01")))
        assertEquals("土曜なら金曜", d("2026-04-24"), payday.target(d("2026-04-01")))
        assertEquals("日曜なら金曜", d("2026-10-23"), payday.target(d("2026-10-01")))
        assertEquals("早まった給料日を過ぎたら来月", d("2026-05-25"), payday.target(d("2026-04-25")))
        assertEquals("当日はその日", 0L, payday.days(d("2026-04-24")))
        assertEquals("次の平日にもできる", d("2026-04-27"), payday.copy(shift = Shift.AFTER).target(d("2026-04-01")))
        assertEquals("年をまたぐ", d("2027-01-25"), payday.target(d("2026-12-26")))
        assertEquals("祝日も避ける", d("2026-05-01"), payday.copy(day = 5).target(d("2026-05-01")))
    }

    @Test
    fun monthEndsAndYearEndsAreHandled() {
        val end = CountdownPlan(Repeat.MONTHLY, day = CountdownPlan.LAST)
        assertEquals(d("2027-02-28"), end.target(d("2027-02-01")))
        assertEquals(d("2028-02-29"), end.target(d("2028-02-01")))
        assertEquals("大みそかも休みとして数える", d("2026-12-30"), end.copy(shift = Shift.BEFORE).target(d("2026-12-01")))
        assertEquals(d("2026-12-31"), end.copy(shift = Shift.BEFORE, yearEnd = false).target(d("2026-12-01")))
    }

    @Test
    fun everyWayOfRepeatingFindsTheNextDay() {
        assertEquals("第5週のない月は飛ばす", d("2027-01-29"), CountdownPlan(Repeat.NTH, weekday = DayOfWeek.FRIDAY, nth = 5).target(d("2026-12-26")))
        assertEquals(d("2027-01-08"), CountdownPlan(Repeat.NTH, weekday = DayOfWeek.FRIDAY, nth = 2).target(d("2027-01-01")))
        assertEquals(d("2027-01-02"), CountdownPlan(Repeat.WEEKLY, weekday = DayOfWeek.SATURDAY).target(d("2027-01-01")))
        assertEquals("うるう日は2月末", d("2027-02-28"), CountdownPlan(Repeat.YEARLY, d("2028-02-29")).target(d("2027-01-01")))
        assertEquals("1回だけなら過ぎた日のまま", -1L, CountdownPlan(date = d("2026-12-31")).days(d("2027-01-01")))
        for (plan in CountdownPlan.presets.map { it.second }) generateSequence(d("2026-01-01")) { it.plusDays(1) }.take(800).forEach { assertTrue("${plan.words} $it", plan.days(it) in 0..366) }
    }

    /** 0.7.0 までは、日付だけを文字で入れていた。 */
    @Test
    fun plansSurviveSavingAndOldOnesStillWork() {
        for (plan in CountdownPlan.presets.map { it.second }) assertEquals(plan, CountdownPlan.read(plan.write()))
        assertEquals(CountdownPlan(Repeat.ONCE, d("2027-03-01")), CountdownPlan.read(mapOf("name" to "旅行", "date" to " 2027-03-01 ")))
        assertEquals("何も入れていなければ次の元日", d("2027-01-01"), CountdownPlan.read(emptyMap())!!.target(d("2026-12-26")))
        assertNull(CountdownPlan.read(mapOf("date" to "3月1日")))
    }
}
