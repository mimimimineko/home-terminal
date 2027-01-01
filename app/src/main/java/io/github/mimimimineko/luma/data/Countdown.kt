package io.github.mimimimineko.luma.data

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class Repeat(val id: String, val label: String) {
    ONCE("once", "1回だけ"), YEARLY("year", "毎年"), MONTHLY("month", "毎月の日にち"), NTH("nth", "毎月の第何曜日"), WEEKLY("week", "毎週の曜日"),
}

/** 休みの日に当たったときの動かし方。 */
enum class Shift(val id: String, val label: String) { NONE("none", "動かさない"), BEFORE("before", "直前の平日"), AFTER("after", "次の平日") }

/** カウントダウンの決め方。[io.github.mimimimineko.luma.model.Item.options] に文字で読み書きする。 */
data class CountdownPlan(
    val repeat: Repeat = Repeat.ONCE,
    /** 1回だけと毎年で使う。null なら次の元日。 */
    val date: LocalDate? = null,
    /** 毎月の日にち。[LAST] なら月末。その日がない月も月末にする。 */
    val day: Int = 25,
    val weekday: DayOfWeek = DayOfWeek.FRIDAY,
    /** 第何週か。 */
    val nth: Int = 1,
    val shift: Shift = Shift.NONE,
    /** 12月31日から1月3日も休みとして数える。銀行の休みに合わせるため。 */
    val yearEnd: Boolean = true,
) {
    /** 今日か、今日より後で最初に来る日。1回だけのときは、過ぎた日もそのまま返す。 */
    fun target(today: LocalDate): LocalDate = when (repeat) {
        Repeat.ONCE -> moved(date ?: LocalDate.of(today.year + 1, 1, 1))
        Repeat.YEARLY -> (date ?: LocalDate.of(today.year, 1, 1)).let { d ->
            (today.year - 1..today.year + 2).map { y -> moved(YearMonth.of(y, d.month).let { it.atDay(minOf(d.dayOfMonth, it.lengthOfMonth())) }) }.first { it >= today }
        }
        Repeat.MONTHLY -> months(today) { m -> m.atDay(minOf(day, m.lengthOfMonth())) }
        Repeat.NTH -> months(today) { m -> m.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(nth, weekday)).takeIf { it.month == m.month } }
        Repeat.WEEKLY -> generateSequence(today.minusWeeks(2).with(TemporalAdjusters.nextOrSame(weekday))) { it.plusWeeks(1) }.map(::moved).first { it >= today }
    }

    /** 動かした結果が前後の月にずれることもあるので、前の月から順に見る。 */
    private fun months(today: LocalDate, pick: (YearMonth) -> LocalDate?): LocalDate =
        generateSequence(YearMonth.from(today).minusMonths(1)) { it.plusMonths(1) }.mapNotNull(pick).map(::moved).first { it >= today }

    private fun moved(date: LocalDate): LocalDate {
        fun rest(d: LocalDate) = Holidays.isRest(d) || yearEnd && Holidays.isYearEnd(d)
        return when (shift) {
            Shift.NONE -> date
            Shift.BEFORE -> generateSequence(date) { it.minusDays(1) }.first { !rest(it) }
            Shift.AFTER -> generateSequence(date) { it.plusDays(1) }.first { !rest(it) }
        }
    }

    fun days(today: LocalDate): Long = ChronoUnit.DAYS.between(today, target(today))

    /** 決め方をことばにする。 */
    val words: String
        get() = when (repeat) {
            Repeat.ONCE -> date?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" } ?: "次の元日"
            Repeat.YEARLY -> "毎年" + (date?.let { "${it.monthValue}月${it.dayOfMonth}日" } ?: "1月1日")
            Repeat.MONTHLY -> if (day >= LAST) "毎月の月末" else "毎月${day}日"
            Repeat.NTH -> "毎月第$nth${weekday.jp}曜日"
            Repeat.WEEKLY -> "毎週${weekday.jp}曜日"
        } + when (shift) {
            Shift.NONE -> ""
            else -> "（土日祝なら${shift.label}）"
        }

    fun write(): Map<String, String> = mapOf(
        REPEAT to repeat.id, DATE to date?.toString().orEmpty(), DAY to "$day", WEEKDAY to "${weekday.value}", NTH to "$nth", SHIFT to shift.id, YEAR_END to "$yearEnd",
    )

    companion object {
        const val LAST = 31
        private const val REPEAT = "repeat"
        private const val DATE = "date"
        private const val DAY = "day"
        private const val WEEKDAY = "weekday"
        private const val NTH = "nth"
        private const val SHIFT = "shift"
        private const val YEAR_END = "yearEnd"

        /** 読めない日付のときは null。前の版では、日付を文字で入れていた。 */
        fun read(options: Map<String, String>): CountdownPlan? {
            val date = try {
                options[DATE]?.trim()?.ifEmpty { null }?.let(LocalDate::parse)
            } catch (e: DateTimeException) {
                return null
            }
            val base = CountdownPlan()
            return CountdownPlan(
                Repeat.entries.firstOrNull { it.id == options[REPEAT] } ?: base.repeat, date,
                options[DAY]?.toIntOrNull()?.coerceIn(1, LAST) ?: base.day,
                options[WEEKDAY]?.toIntOrNull()?.takeIf { it in 1..7 }?.let(DayOfWeek::of) ?: base.weekday,
                options[NTH]?.toIntOrNull()?.coerceIn(1, 5) ?: base.nth,
                Shift.entries.firstOrNull { it.id == options[SHIFT] } ?: base.shift, options[YEAR_END] != "false",
            )
        }

        /** よく使う決め方。 */
        val presets: List<Pair<String, CountdownPlan>> = listOf(
            "給料日" to CountdownPlan(Repeat.MONTHLY, day = 25, shift = Shift.BEFORE),
            "月末" to CountdownPlan(Repeat.MONTHLY, day = LAST),
            "週末" to CountdownPlan(Repeat.WEEKLY, weekday = DayOfWeek.SATURDAY),
            "お正月" to CountdownPlan(Repeat.YEARLY, LocalDate.of(2027, 1, 1)),
            "クリスマス" to CountdownPlan(Repeat.YEARLY, LocalDate.of(2027, 12, 25)),
        )
    }
}

val DayOfWeek.jp: String get() = "月火水木金土日"[value - 1].toString()
