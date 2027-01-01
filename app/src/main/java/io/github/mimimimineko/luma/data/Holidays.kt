package io.github.mimimimineko.luma.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters
import kotlin.math.floor

/**
 * 日本の祝日。法律の決まりから計算するので、通信がなくても、年が変わっても使える。
 * 祝日法が改正されたときだけ、ここを直す。春分と秋分は 2099 年までの計算式で求める。
 */
object Holidays {
    private val years = HashMap<Int, Map<LocalDate, String>>()

    /** 祝日の名前。祝日でなければ null。 */
    fun name(date: LocalDate): String? = synchronized(years) { years.getOrPut(date.year) { ofYear(date.year) } }[date]

    /** 土日か祝日。 */
    fun isRest(date: LocalDate) = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY || name(date) != null

    /** 銀行が年末年始に休む日。 */
    fun isYearEnd(date: LocalDate) = date.month == Month.DECEMBER && date.dayOfMonth == 31 || date.month == Month.JANUARY && date.dayOfMonth <= 3

    /** [from] より後の、いちばん近い祝日。 */
    fun next(from: LocalDate): Pair<LocalDate, String> =
        generateSequence(from.plusDays(1)) { it.plusDays(1) }.firstNotNullOf { d -> name(d)?.let { d to it } }

    private fun ofYear(year: Int): Map<LocalDate, String> {
        fun day(month: Int, day: Int) = LocalDate.of(year, month, day)
        fun monday(month: Int, nth: Int) = day(month, 1).with(TemporalAdjusters.dayOfWeekInMonth(nth, DayOfWeek.MONDAY))
        fun equinox(base: Double) = floor(base + 0.242194 * (year - 1980)).toInt() - (year - 1980) / 4
        val named = mapOf(
            day(1, 1) to "元日", monday(1, 2) to "成人の日", day(2, 11) to "建国記念の日", day(2, 23) to "天皇誕生日",
            day(3, equinox(20.8431)) to "春分の日", day(4, 29) to "昭和の日", day(5, 3) to "憲法記念日", day(5, 4) to "みどりの日",
            day(5, 5) to "こどもの日", monday(7, 3) to "海の日", day(8, 11) to "山の日", monday(9, 3) to "敬老の日",
            day(9, equinox(23.2488)) to "秋分の日", monday(10, 2) to "スポーツの日", day(11, 3) to "文化の日", day(11, 23) to "勤労感謝の日",
        )
        val all = named.toMutableMap()
        for (date in named.keys) if (date.dayOfWeek == DayOfWeek.SUNDAY) {
            all[generateSequence(date.plusDays(1)) { it.plusDays(1) }.first { it !in named }] = "振替休日"
        }
        // 祝日にはさまれた平日も休みになる。
        for (date in named.keys) date.plusDays(1).let { between ->
            if (between !in all && between.plusDays(1) in named && between.dayOfWeek != DayOfWeek.SUNDAY) all[between] = "国民の休日"
        }
        return all
    }
}
