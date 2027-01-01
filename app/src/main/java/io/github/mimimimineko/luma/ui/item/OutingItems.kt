package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.mimimimineko.luma.data.Outing
import io.github.mimimimineko.luma.data.PhraseSize
import io.github.mimimimineko.luma.data.Phrases
import io.github.mimimimineko.luma.data.Topic
import io.github.mimimimineko.luma.data.Weather
import kotlin.math.roundToInt

/** 出かける前に見ることの1行。[needed] なら、気をつけることがある。 */
private data class Check(val name: String, val words: String, val needed: Boolean)

private val BoardData.fresh: Weather? get() = weather.value?.takeIf { !weatherStale }

/** 分からないものは「不明」と出す。都合のよいほうに決めつけない。 */
private fun BoardData.checks(): List<Check> = buildList {
    val w = fresh
    val at = now.toLocalDateTime()
    val unknown = if (weather.value == null && weather.error == null) "取得中" else "不明"
    val umbrella = w?.let { Outing.umbrella(it, at) }
    add(Check("傘", umbrella?.short ?: unknown, umbrella?.needed == true))
    val clothes = w?.let { Outing.clothes(it, at) }
    add(Check("服装", clothes?.short ?: unknown, false))
    val today = w?.day(now.toLocalDate())
    add(Check("気温", if (w == null) unknown else "いま${w.temperature.roundToInt()}°" + (today?.let { "、最高${it.high.roundToInt()}°" } ?: ""), false))
    val trains = trainWords()
    if (trains.isNotEmpty()) {
        val late = trains.filter { it.trouble }
        val words = when {
            late.isNotEmpty() -> "${late.first().line.name} ${late.first().headline}" + if (late.size > 1) " ほか${late.size - 1}" else ""
            trains.all { it.headline == "平常運転" } -> "平常運転"
            trains.any { it.headline == "確認中" } -> "確認中"
            else -> "不明な路線があります"
        }
        add(Check("電車", words, late.isNotEmpty()))
    }
    w?.let { Outing.ultraviolet(it, at) }?.let { add(Check("紫外線", it.short, it.needed)) }
}

/** 出かける前の確認を並べる。入りきらないときは、気をつけることがあるものを残す。 */
@Composable
fun ItemScope.OutingChecks() {
    val all = data.checks()
    val rows = (item.h / 0.58f).toInt().coerceAtLeast(1)
    val shown = if (all.size <= rows) all else all.sortedByDescending { it.needed }.take(rows).let { keep -> all.filter { it in keep } }
    val size = cell * (item.h.toFloat() / shown.size * 0.5f).coerceIn(0.3f, 0.5f)
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        for (c in shown) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Words(c.name, size * 0.8f, tone.muted, bold = false, modifier = Modifier.weight(0.34f), fit = shown.map { it.name })
            // 気をつけることは印でも分かるようにする。
            Words(if (c.needed) "！${c.words}" else c.words, size, modifier = Modifier.weight(1f), fit = shown.map { "！${it.words}" }, least = 0.6f)
        }
    }
}

/** いちばん伝えたいことを1文で。 */
@Composable
fun ItemScope.OutingWords() {
    val w = data.fresh ?: return Notice("お出かけ", if (data.weather.error == null && data.weather.value == null) "取得中" else "天気が分かりません")
    val at = data.now.toLocalDateTime()
    val umbrella = Outing.umbrella(w, at)
    val late = data.trainWords().firstOrNull { it.trouble }
    Prose(
        listOfNotNull(
            late?.let { "${it.line.name}は${it.headline}です" }, umbrella.full, Outing.clothes(w, at).full, Outing.ultraviolet(w, at)?.takeIf { it.needed }?.full,
        ).take(if (item.h >= 3) 4 else 2).joinToString("。", postfix = "。"),
        max = cell * 0.55f,
    )
}

@Composable
fun ItemScope.Clothes() {
    val w = data.fresh ?: return Notice("服装の目安", "天気が分かりません")
    val advice = Outing.clothes(w, data.now.toLocalDateTime())
    Titled("服装の目安") {
        Big(advice.short, Modifier.weight(1f), numbers = false, max = cell * 0.8f)
        if (item.h >= 2) w.day(data.now.toLocalDate())?.let { Words("最高${it.high.roundToInt()}° 最低${it.low.roundToInt()}°", small, tone.muted, bold = false) }
    }
}

@Composable
fun ItemScope.Ultraviolet() {
    val advice = data.fresh?.let { Outing.ultraviolet(it, data.now.toLocalDateTime()) } ?: return Notice("紫外線", "分かりません")
    Titled("今日の紫外線") { Big(advice.short, Modifier.weight(1f), numbers = false, max = cell * 0.9f) }
}

/** 本人が書いた文字。短ければ1行で大きく、長いときや改行があるときは折り返す。 */
@Composable
fun ItemScope.FreeText() {
    val text = option("text").ifBlank { "おかえり" }
    if ('\n' !in text && (text.length <= item.w * 3 || item.h < 2)) Column(Modifier.fillMaxSize(), Arrangement.Center) { Big(text, numbers = false, max = cell * 1.2f) }
    else Column(Modifier.fillMaxSize(), Arrangement.Center) { Prose(text, max = cell) }
}

/** 季節、時刻、天気に合わせて変わることば。 */
@Composable
fun ItemScope.Phrase(size: PhraseSize) {
    val topic = Topic.entries.firstOrNull { it.id == option("topic") } ?: Topic.ALL
    val text = Phrases(data.now, data.fresh, data.sun).pick(size, topic)
    Column(Modifier.fillMaxSize(), Arrangement.Center) {
        when (size) {
            PhraseSize.FEW -> Big(text, numbers = false, max = cell * 1.4f)
            PhraseSize.ONE -> if (item.h >= 2 && text.length > item.w * 2) Prose(text, max = cell * 0.8f) else Big(text, numbers = false, max = cell * 0.9f)
            PhraseSize.SHORT -> Prose(text, max = cell * 0.62f)
            PhraseSize.LONG -> Prose(text, max = cell * 0.55f)
        }
    }
}
