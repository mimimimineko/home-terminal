package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.Series
import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Severity
import java.time.Duration
import java.util.Locale
import kotlin.math.abs

/**
 * 監視のようすを一言にする。
 * 確かめられていないものを「正常」と言わないように、古い・取れていないを先に判断する。
 */
fun BoardData.monitorWords(): Pair<String, String> {
    if (!monitor.configured) return "未設定" to "設定でつなげます"
    val alerts = monitor.alerts
    val main = monitor.mainFeed
    val reason = (main?.let { mapOf(it) } ?: monitor.sources).entries.firstOrNull { it.value.error != null }?.let { "${it.key.label}: ${it.value.error}" }
    // 先に見せる監視が確かめられていても、もう片方が分からないことは黙らずに添える。
    val unsure = monitor.sources.entries.firstOrNull { main != null && it.key != main.first && it.value.isStale(now.toInstant(), monitorLimit) }?.let { "${it.key.label}は不明" }
    val at = monitor.updatedAt?.let { "${clockTime(it)}更新" }.orEmpty()
    return when {
        monitor.updatedAt == null && reason == null -> "確認中" to ""
        monitor.updatedAt == null || monitorStale -> "不明" to (reason ?: at)
        alerts.isNotEmpty() -> "${alerts.size}件の異常" to listOfNotNull(alerts.first().title, unsure).joinToString("、")
        else -> "正常" to listOfNotNull(unsure, monitor.watched?.let { "${it}項目" }, at).joinToString("、")
    }
}

/** 登録した値が1つも無い、または選んだ値が消えたときは null。 */
private fun ItemScope.metric(): Metric? = data.settings.metrics.let { all ->
    all.firstOrNull { it.id == item.options["metric"] } ?: all.firstOrNull { it.source == data.settings.monitorFirst } ?: all.firstOrNull()
}

fun formatValue(value: Double): String = when {
    abs(value) >= 1e9 -> String.format(Locale.ROOT, "%.1fG", value / 1e9)
    abs(value) >= 1e6 -> String.format(Locale.ROOT, "%.1fM", value / 1e6)
    abs(value) >= 1e4 -> String.format(Locale.ROOT, "%.0fk", value / 1e3)
    abs(value) >= 100 || value == value.toLong().toDouble() -> String.format(Locale.ROOT, "%.0f", value)
    else -> String.format(Locale.ROOT, "%.1f", value)
}

private fun Series.text(value: Double): String = formatValue(value) + (if (unit.isEmpty() || unit == "%") "" else " ") + unit

private fun Series.text(): String = last?.let { text(it) } ?: "データなし"

/** このところ出た値のうち長いもの。けた数が変わっても大きさを変えないために使う。 */
private fun Series.longest(): List<String> = points.map { text(it.value) }.distinct().sortedByDescending { it.length }.take(3)

@Composable
fun ItemScope.MonitorWords() {
    val (state, detail) = data.monitorWords()
    Titled("監視") {
        Big(state, Modifier.weight(1f), numbers = false, max = cell * 0.7f)
        if (detail.isNotEmpty()) Words(detail, small, tone.muted, bold = false)
    }
}

/** 正常か、異常の数かだけを大きく。 */
@Composable
fun ItemScope.MonitorShort() = Titled("監視") { Big(data.monitorWords().first, Modifier.weight(1f), numbers = false, max = cell * 1.1f) }

@Composable
fun ItemScope.AlertList() {
    val alerts = data.monitor.alerts.filter { option("least") != "critical" || it.severity == Severity.CRITICAL }
    val unsure = data.monitorStale
    if (alerts.isEmpty()) {
        val (state, detail) = data.monitorWords()
        return Notice("アラート", if (state == "正常") "異常はありません" else if (data.monitor.alerts.isNotEmpty() && !unsure) "重大なものはありません" else listOf(state, detail).filter { it.isNotEmpty() }.joinToString("、"))
    }
    val rows = ((item.h - 0.45f) / 0.72f).toInt().coerceAtLeast(1)
    Titled(if (unsure) "アラート（更新が止まっています）" else "アラート ${alerts.size}件") {
        Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceEvenly) {
            for (a in alerts.take(rows)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(cell * 0.12f)) {
                Box(Modifier.background(tone.ink).padding(horizontal = cell * 0.09f, vertical = cell * 0.02f)) {
                    Words(a.severity.label, small, reverse)
                }
                Column(Modifier.weight(1f)) {
                    Words(a.title, normal, fit = alerts.take(rows).map { it.title }, least = 0.8f)
                    if (item.h >= 4) Words(a.detail, small, tone.muted, bold = false, fit = alerts.take(rows).map { it.detail }, least = 0.8f)
                }
                Words(data.clockTime(a.since), small, tone.muted, bold = false)
            }
        }
    }
}

@Composable
private fun ItemScope.WithSeries(content: @Composable ItemScope.(Series, String) -> Unit) {
    val metric = metric() ?: return Notice("監視のグラフ", "設定で値を登録")
    val feed = data.monitor.series[metric.id] ?: Feed()
    val series = feed.value ?: return Notice(metric.label, feed.error ?: "取得中")
    if (!feed.isStale(data.now.toInstant(), data.monitorLimit)) return content(series, metric.label)
    val at = feed.updatedAt?.let(data::clockTime).orEmpty()
    ItemScope(data, item, look, tone.copy(ink = tone.muted), cell).content(series, "${metric.label}（${at}の値）")
}

@Composable
fun ItemScope.MetricLine() = WithSeries { series, label ->
    Titled(label) {
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(cell * 0.2f), Alignment.CenterVertically) {
            Words(series.text(), cell * 0.62f, modifier = Modifier.weight(1f), fit = series.longest())
            LineChart(series.points.map { it.value }, tone.ink, Modifier.weight(1.5f).fillMaxSize().padding(vertical = cell * 0.1f))
        }
    }
}

@Composable
fun ItemScope.MetricNumber() = WithSeries { series, label ->
    Titled(label) { Big(series.text(), Modifier.weight(1f), numbers = false, max = cell * 1.4f, fit = series.longest()) }
}

/** 0 から 100 の割合として円で出す。% の値に向く。 */
@Composable
fun ItemScope.MetricRing() = WithSeries { series, label ->
    Titled(label) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val line = size.minDimension * 0.11f
                val d = size.minDimension - line
                val corner = Offset(center.x - d / 2, center.y - d / 2)
                val share = ((series.last ?: 0.0) / 100).coerceIn(0.0, 1.0).toFloat()
                drawArc(tone.ink.copy(alpha = 0.2f), 0f, 360f, false, corner, Size(d, d), style = Stroke(line))
                drawArc(tone.ink, -90f, 360f * share, false, corner, Size(d, d), style = Stroke(line))
            }
            Words(series.text(), cell * 0.4f, align = TextAlign.Center, fit = series.longest())
        }
    }
}

fun Duration.words(): String = when {
    toMinutes() < 1 -> "たった今"
    toMinutes() < 60 -> "${toMinutes()}分"
    toHours() < 48 -> "${toHours()}時間"
    else -> "${toDays()}日"
}
