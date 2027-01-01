package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import io.github.mimimimineko.luma.data.DataRepository
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainStatus
import java.time.Instant

/** 1つの路線をひと目で。確かめられていないものを「平常」と言わない。 */
data class TrainWords(val line: TrainLine, val headline: String, val detail: String, val trouble: Boolean, val at: Instant? = null)

fun BoardData.trainWords(): List<TrainWords> = settings.trains.map { line ->
    val feed = trains.lines[line.id] ?: Feed<TrainStatus>()
    val value = feed.value
    val expired = value?.until?.isBefore(now.toInstant()) == true
    val stale = expired || feed.isStale(now.toInstant(), DataRepository.TRAIN_STALE)
    when {
        value == null -> TrainWords(line, if (feed.error == null) "確認中" else "不明", feed.error.orEmpty(), false)
        stale -> TrainWords(line, "不明", feed.error ?: "${feed.updatedAt?.let(::clockTime)}から更新なし", false)
        else -> TrainWords(line, value.headline, value.detail, !value.normal && value.headline != OdptTrains.UNKNOWN.headline, value.at)
    }
}

@Composable
fun ItemScope.TrainBoard() {
    val lines = data.trainWords()
    when (lines.size) {
        0 -> Notice("運行状況", "設定で路線を選べます")
        1 -> OneLine(lines.first())
        else -> Column(Modifier.fillMaxSize()) {
            val rows = ((item.h - 0.7f) / 0.47f).toInt().coerceAtLeast(1)
            // 入りきらないときに、遅れている路線が隠れないようにする。
            val shown = if (lines.size <= rows) lines else lines.sortedByDescending { it.trouble }.take(rows)
            if (roomy) Words(listOfNotNull("運行状況", timeOf(shown), if (lines.size > rows) "ほか${lines.size - rows}路線" else null).joinToString("　"), small, tone.muted, bold = false)
            Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceEvenly) {
                for (l in shown) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(cell * 0.15f), Alignment.CenterVertically) {
                    Words(l.line.name, normal, modifier = Modifier.weight(1f))
                    Headline(l)
                    if (!roomy) timeOf(shown)?.let { Words(it, small, tone.muted, bold = false) }
                }
            }
        }
    }
}

/** 情報がいつのものか。路線で違うときは、いちばん古い時刻にする。 */
private fun ItemScope.timeOf(shown: List<TrainWords>) = shown.mapNotNull { it.at }.minOrNull()?.let { "${data.clockTime(it)}時点" }

@Composable
private fun ItemScope.Headline(l: TrainWords) {
    if (!l.trouble) return Words(l.headline, normal, tone.muted, align = TextAlign.End)
    Box(Modifier.background(tone.ink).padding(horizontal = cell * 0.1f, vertical = cell * 0.02f)) {
        Words(l.headline, normal, if (tone.fill.alpha > 0.5f) tone.fill.copy(alpha = 1f) else tone.halo ?: look.ground)
    }
}

@Composable
private fun ItemScope.OneLine(l: TrainWords) = Column(Modifier.fillMaxSize()) {
    val time = timeOf(listOf(l))
    Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(cell * 0.15f), Alignment.CenterVertically) {
        Big("${l.line.name} ${l.headline}", Modifier.weight(1f), numbers = false, max = cell * 0.8f)
        if (!roomy && time != null) Words(time, small, tone.muted, bold = false)
    }
    if (roomy && time != null) Words(time, small, tone.muted, bold = false)
    if (roomy && l.detail.isNotEmpty()) BasicText(
        l.detail,
        style = TextStyle(tone.muted, small.text(), FontWeight.Medium, fontFamily = look.words, lineHeight = 1.25.em),
        maxLines = if (item.h >= 3) 4 else 2, overflow = TextOverflow.Ellipsis,
    )
}
