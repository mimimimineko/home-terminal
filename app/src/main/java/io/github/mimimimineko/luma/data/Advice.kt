package io.github.mimimimineko.luma.data

import java.time.LocalDateTime
import kotlin.math.roundToInt

/** 出かける前に知りたいことを、予報からことばにする。[short] は数文字、[full] は1文。 */
data class Advice(val short: String, val full: String, val needed: Boolean)

object Outing {
    /** これから12時間の雨と風から、傘がいるかを決める。 */
    fun umbrella(w: Weather, now: LocalDateTime): Advice {
        val hours = w.hoursFrom(now).take(12)
        if (hours.isEmpty()) return Advice("不明", "予報がありません", false)
        val wet = hours.filter(RainWords::falls)
        if (wet.isEmpty()) return Advice("いりません", "傘はいりません", false)
        val rain = RainWords.of(w, now)
        val windy = (w.wind ?: 0.0) >= 8
        return when {
            wet.all { it.sky == Sky.SNOW } -> Advice("雪の用意を", "$rain。滑りにくい靴で", true)
            windy -> Advice("傘と風に注意", "$rain。風が強いので傘に注意", true)
            wet.sumOf { it.millimeters } < 2.0 -> Advice("折りたたみ傘を", "$rain。折りたたみ傘があると安心", true)
            else -> Advice("傘を持って", "$rain。傘を持って出かけましょう", true)
        }
    }

    /** これから10時間でいちばん高い気温に合わせた服装の目安。 */
    fun clothes(w: Weather, now: LocalDateTime): Advice {
        val hours = w.hoursFrom(now).take(10).map { it.temperature }.ifEmpty { listOf(w.temperature) }
        val short = when (hours.max().roundToInt()) {
            in 30..Int.MAX_VALUE -> "半そで、暑さ対策"
            in 25..29 -> "半そで"
            in 20..24 -> "長そで1枚"
            in 16..19 -> "薄い上着"
            in 12..15 -> "ジャケット"
            in 7..11 -> "コート"
            else -> "厚手のコート"
        }
        val cools = hours.max() - hours.last() >= 7
        return Advice(short, "${short}がちょうどよさそう" + if (cools) "。あとで冷えるので羽織るものも" else "", cools || hours.max() >= 30 || hours.max() < 7)
    }

    /** 1日でいちばん強い紫外線。世界保健機関の区分に合わせる。 */
    fun ultraviolet(w: Weather, now: LocalDateTime): Advice? {
        val uv = w.day(now.toLocalDate())?.uv ?: return null
        return when {
            uv < 3 -> Advice("弱い", "紫外線は弱め", false)
            uv < 6 -> Advice("中くらい", "紫外線は中くらい。長く外にいるなら対策を", false)
            uv < 8 -> Advice("強い", "紫外線が強い日。日焼け止めを", true)
            else -> Advice("とても強い", "紫外線がとても強い日。日かげを選んで", true)
        }
    }
}

private val winds = listOf("北", "北東", "東", "南東", "南", "南西", "西", "北西")

/** 風の吹いてくる向き。 */
fun windName(degrees: Int): String = winds[((degrees + 22.5) / 45).toInt().mod(8)]
