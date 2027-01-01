package io.github.mimimimineko.luma.data

import java.time.DayOfWeek
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlin.random.Random

/** ことばの長さ。 */
enum class PhraseSize { FEW, ONE, SHORT, LONG }

/** ことばの話題。 */
enum class Topic(val id: String, val label: String) { ALL("all", "おまかせ"), HELLO("hello", "あいさつ"), SEASON("season", "季節"), SKY("sky", "天気") }

/**
 * 時刻、季節、曜日、祝日、天気に合うことばを選ぶ。1時間ごとに変わり、同じ時間のあいだは変わらない。
 * ことばは [PhraseBook] にあり、条件がすべて合うものだけが候補になる。古い天気では、天気のことばを使わない。
 */
class Phrases(private val now: ZonedDateTime, private val weather: Weather?, private val sun: SunTimes) {
    private val date = now.toLocalDate()
    private val local = now.toLocalDateTime()
    private val tags: Set<String> = buildSet {
        add(
            when (now.hour) {
                in 5..10 -> "morning"
                in 11..13 -> "noon"
                in 14..16 -> "afternoon"
                in 17..19 -> "evening"
                in 20..23 -> "night"
                else -> "late"
            },
        )
        add(listOf("winter", "spring", "summer", "autumn")[now.monthValue % 12 / 3])
        add("m${now.monthValue}")
        add("d%02d%02d".format(now.monthValue, now.dayOfMonth))
        add(now.dayOfWeek.name.take(3).lowercase())
        add(if (Holidays.isRest(date)) "rest" else "work")
        if (Holidays.name(date) != null) add("holiday")
        if (!Holidays.isRest(date) && Holidays.isRest(date.plusDays(1))) add("eve")
        if (now.dayOfWeek == DayOfWeek.SUNDAY && !Holidays.isRest(date.plusDays(1))) add("lastrest")
        weather?.let { w ->
            val falling = w.hoursFrom(local).firstOrNull()?.let(RainWords::falls) == true || w.sky.wet
            val later = !falling && RainWords.expected(w, local)
            add(if (falling) "wet" else if (later) "later" else "dry")
            if (falling) add(if (w.sky == Sky.SNOW || !w.sky.wet && w.hoursFrom(local).first().sky == Sky.SNOW) "snow" else if (w.sky == Sky.THUNDER) "thunder" else "rain")
            else when (w.sky) {
                Sky.SUNNY -> add("sunny")
                Sky.PARTLY -> add("partly")
                Sky.CLOUDY -> add("cloudy")
                Sky.FOG -> add("fog")
                else -> Unit
            }
            val t = w.temperature
            add(if (t >= 30) "hot" else if (t >= 18) "mild" else if (t > 7) "cool" else "cold")
            if ((w.wind ?: 0.0) >= 8) add("windy")
            if ((w.humidity ?: 50) <= 35) add("dryair")
            w.day(date)?.let { if (it.high - it.low >= 11) add("gap") }
        }
    }

    private val values: Map<String, String?> = weather?.day(date).let { today ->
        mapOf(
            "high" to today?.high?.roundToInt()?.toString(), "low" to today?.low?.roundToInt()?.toString(), "temp" to weather?.temperature?.roundToInt()?.toString(),
            "rain" to weather?.let { RainWords.of(it, local) }, "date" to "${now.monthValue}月${now.dayOfMonth}日", "weekday" to "${now.dayOfWeek.jp}曜日",
            "set" to sun.set?.let { "${it.hour}時${it.minute}分" }, "holiday" to Holidays.name(date),
            "clothes" to weather?.let { Outing.clothes(it, local).short },
            "tomorrow" to weather?.day(date.plusDays(1))?.let { "${it.sky.label}、最高${it.high.roundToInt()}度" },
        )
    }

    fun pick(size: PhraseSize, topic: Topic = Topic.ALL): String {
        if (size != PhraseSize.LONG) return one(PhraseBook.of(size).filter { topic == Topic.ALL || it.topic == topic }.ifEmpty { PhraseBook.of(size) }, size.ordinal)
        // 長い文は、あいさつ、空のようす、季節の話をつないで作る。
        val parts = PhraseBook.of(PhraseSize.LONG)
        return Topic.entries.drop(1).filter { it != Topic.SKY || weather != null }.joinToString("") { t -> one(parts.filter { it.topic == t }, 10 + t.ordinal) }
    }

    private fun one(from: List<Phrase>, salt: Int): String {
        // ほとんどの条件に合う、いつ出してもよいことばが最後に残る。
        val fitting = from.filter { p -> p.tags.all { it in tags } && p.holes.all { values[it] != null } }.ifEmpty { return "今日もよい一日を" }
        val hour = date.toEpochDay() * 24 + now.hour
        val chosen = draw(fitting, hour, salt).let { if (fitting.size > 1 && it == draw(fitting, hour - 1, salt)) draw(fitting - it, hour, salt) else it }
        return chosen.holes.fold(chosen.text) { text, hole -> text.replace("{$hole}", values.getValue(hole)!!) }
    }

    /** いまの条件にぴったり合うことばほど出やすくする。 */
    private fun draw(from: List<Phrase>, hour: Long, salt: Int): Phrase {
        var left = Random(hour * 31 + salt).nextInt(from.sumOf { it.weight })
        return from.first { p -> (left < p.weight).also { left -= p.weight } }
    }
}

class Phrase(val topic: Topic, val tags: List<String>, val text: String) {
    val holes = Regex("\\{(\\w+)\\}").findAll(text).map { it.groupValues[1] }.toList()
    val weight = if (tags.any { it.matches(Regex("d\\d{4}")) }) 200 else 1 + tags.size * 2
}
