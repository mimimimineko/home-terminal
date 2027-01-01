package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.DataRepository
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOptions
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.argb
import io.github.mimimimineko.luma.data.trainAlert
import io.github.mimimimineko.luma.ui.motion.MotionHost
import io.github.mimimimineko.luma.ui.motion.Motions
import io.github.mimimimineko.luma.ui.theme.Look
import io.github.mimimimineko.luma.ui.theme.Tone
import java.time.Instant

/** 1つの路線をひと目で。確かめられていないものを「平常」と言わない。 */
data class TrainWords(val line: TrainLine, val headline: String, val detail: String, val trouble: Boolean, val at: Instant? = null)

fun BoardData.trainWords(lines: List<TrainLine> = settings.trains): List<TrainWords> = lines.map { line ->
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

/** 知らせることになっている路線と時間だけの、電車の乱れ。古い情報や期限の切れた情報では知らせない。 */
fun BoardData.trainAlerts(lines: List<TrainLine>): List<Alert> {
    val rule = settings.trainAlerts
    if (!rule.active(now.toLocalDateTime())) return emptyList()
    return trainWords(lines.filter { it.id !in rule.muted }).filter { it.trouble }.mapNotNull { t -> trains.lines[t.line.id]?.value?.let { trainAlert(t.line, it) } }
}

/** この枠に出す路線。選んでいなければリストの全部。名前や色は、リストにあればそちらに合わせる。 */
fun BoardData.linesFor(options: Map<String, String>): List<TrainLine> =
    TrainOptions.lines(options)?.map { own -> settings.trains.firstOrNull { it.id == own.id } ?: own } ?: settings.trains

/** 路線の目印。公式の図柄は使わず、色の帯と、色の地に文字を置いた札を自分で描く。 */
enum class LineSign(val id: String, val label: String, val bar: Boolean, val badge: Boolean) {
    BAR("bar", "カラーバー", true, false),
    BADGE("badge", "路線記号", false, true),
    BOTH("both", "バーと記号", true, true),
    NONE("none", "なし", false, false),
    ;

    companion object {
        fun default(look: Look) = if (look.mono) NONE else BAR
    }
}

/** 目印のほかに、路線カラーをどこに使うか。 */
enum class LinePaint(val id: String, val label: String) {
    NONE("none", "使わない"),
    TEXT("text", "路線名の文字"),
    FILL("fill", "行の背景"),
}

private val ItemScope.lineSign get() = LineSign.entries.firstOrNull { it.id == item.options[TrainOptions.MARK] } ?: LineSign.default(look)
private val ItemScope.linePaint get() = LinePaint.entries.firstOrNull { it.id == item.options[TrainOptions.PAINT] } ?: LinePaint.NONE

/** 行の背景を路線カラーにしたときは、同じ色の帯は見えないので出さない。 */
private val ItemScope.barShown get() = lineSign.bar && linePaint != LinePaint.FILL

private fun TrainLine.paint(): Color? = argb?.let { Color(it) }

/** 文字のうしろに見える色。 */
private val ItemScope.ground: Color get() = if (tone.fill.alpha > 0.5f) tone.fill.compositeOver(look.ground) else tone.halo ?: look.ground

/** 入りきらないときは、遅れている路線を先に出して、残りの数を添える。 */
@Composable
fun ItemScope.TrainBoard() = Trains { lines ->
    if (lines.size == 1) return@Trains One(lines, 0)
    val shown = if (lines.size <= rows) lines else lines.sortedByDescending { it.trouble }.take(rows)
    Lines(lines, shown, if (lines.size > shown.size) "ほか${lines.size - shown.size}路線" else null)
}

/** 入りきらない分を、ページを送って順に出す。 */
@Composable
fun ItemScope.TrainPages() = Trains { lines ->
    val pages = lines.chunked(rows)
    Turning(pages.size) { i -> if (lines.size == 1) One(lines, 0) else Lines(lines, pages[i], if (pages.size > 1) "${i + 1}/${pages.size}" else null) }
}

/** 1路線ずつ大きく、順に出す。 */
@Composable
fun ItemScope.TrainOne() = Trains { lines -> Turning(lines.size) { One(lines, it) } }

@Composable
private fun ItemScope.Trains(content: @Composable ItemScope.(List<TrainWords>) -> Unit) {
    val lines = data.trainWords(data.linesFor(item.options))
    if (lines.isEmpty()) Notice("運行状況", if (TrainOptions.lines(item.options) == null) "設定で路線を選べます" else "配置画面で路線を選べます") else content(lines)
}

@Composable
private fun ItemScope.Turning(count: Int, content: @Composable (Int) -> Unit) {
    if (count <= 1) return content(0)
    val seconds = rememberSeconds(true)
    val each = item.options[TrainOptions.SECONDS]?.toLongOrNull()?.coerceAtLeast(3) ?: DEFAULT_SECONDS
    val turning = rememberTurn(count, each, seconds)
    val turn by remember(turning) { derivedStateOf { turning.now } }
    val pager = LocalPager.current
    DisposableEffect(turning, pager) {
        pager?.pages = turning
        onDispose { if (pager?.pages === turning) pager.pages = null }
    }
    MotionHost(turn, "fade", Modifier.fillMaxSize(), Motions.forTile, bare = true) { content(it.coerceIn(0, count - 1)) }
}

private val ItemScope.rows: Int get() = ((item.h - 0.7f) / 0.47f).toInt().coerceAtLeast(1)

/** 横に余裕がなく、時刻を名前の横に置けない枠。 */
private val ItemScope.narrow: Boolean get() = item.w <= 4

/** 名前と様子を並べるのがやっとの枠。 */
private val ItemScope.tight: Boolean get() = item.w <= 3

@Composable
private fun ItemScope.Lines(all: List<TrainWords>, shown: List<TrainWords>, note: String?) = Column(Modifier.fillMaxSize()) {
    if (roomy) Words(listOfNotNull("運行状況".takeIf { item.w > 3 }, timeOf(shown), note).joinToString("　").ifEmpty { "運行状況" }, small, tone.muted, bold = false)
    Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceEvenly) {
        for (l in shown) LineRow(l, all, if (roomy) null else listOfNotNull(timeOf(shown), note))
    }
}

/** 情報がいつのものか。路線で違うときは、いちばん古い時刻にする。 */
private fun ItemScope.timeOf(shown: List<TrainWords>) = shown.mapNotNull { it.at }.minOrNull()?.let { "${data.clockTime(it)}時点" }

/** 1行に1路線。[notes] は、見出しの行がない低い枠でだけ、うしろに添える。 */
@Composable
private fun ItemScope.LineRow(l: TrainWords, all: List<TrainWords>, notes: List<String>?) {
    val color = l.line.paint()
    val fill = color?.takeIf { linePaint == LinePaint.FILL }
    val scope = if (fill == null) this else ItemScope(data, item, look, Tone(fill, inkOn(fill)), cell)
    Row(
        Modifier.fillMaxWidth().then(if (fill == null) Modifier else Modifier.clip(RoundedCornerShape(cell * 0.06f)).background(fill).padding(horizontal = cell * 0.1f)),
        Arrangement.spacedBy(cell * 0.12f), Alignment.CenterVertically,
    ) {
        if (notes != null && narrow) Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(cell * 0.1f), Alignment.CenterVertically) { scope.NameAndNews(l, all, color, normal * 0.92f) }
            notes.firstOrNull()?.let { scope.Words(it, small * 0.9f, scope.tone.muted, bold = false) }
        } else {
            scope.NameAndNews(l, all, color, normal)
            if (!notes.isNullOrEmpty()) scope.Words(notes.joinToString("　"), small, scope.tone.muted, bold = false)
        }
    }
}

/** 名前と様子の幅の割合をどの行でも同じにして、行ごとに文字の大きさが変わらないようにする。 */
@Composable
private fun ItemScope.NameAndNews(l: TrainWords, all: List<TrainWords>, color: Color?, size: Dp) = Row(
    Modifier.fillMaxWidth(if (roomy || narrow) 1f else 0.76f), Arrangement.spacedBy(cell * 0.12f), Alignment.CenterVertically,
) {
    Mark(l.line, all.map { it.line }, color, size)
    // 長い名前や長い知らせがあるときは、その分だけ場所を広く取る。
    // 狭い枠では、名前が縮んだり切れたりしても、様子のほうを必ず読めるようにする。
    val names = all.maxOf { it.line.name.length }.coerceIn(3, if (tight) 6 else 10).toFloat()
    val news = all.maxOf { it.headline.length }.coerceIn(3, 7) + if (tight) 0.8f else 0.4f
    Words(l.line.name, size, nameInk(color), modifier = Modifier.weight(names), fit = all.map { it.line.name }, least = if (tight) 0.5f else NAME_LEAST)
    Box(Modifier.weight(news), Alignment.CenterEnd) { Headline(l, size, all.map { it.headline }, TextAlign.End) }
}

private fun ItemScope.nameInk(color: Color?) = if (color != null && linePaint == LinePaint.TEXT) readable(color, ground) else tone.ink

/** 駅の案内のように、路線名の左に置く色の帯と札。 */
@Composable
private fun ItemScope.Mark(line: TrainLine, all: List<TrainLine>, color: Color?, size: Dp) {
    val shown = color ?: tone.muted
    // 地と同じような色の帯は見えなくなるので、ふちを付ける。
    val edge = if (contrast(shown, ground) < 1.6f) Modifier.border(size * 0.06f, tone.ink, RoundedCornerShape(size * 0.08f)) else Modifier
    if (barShown) Box(Modifier.width(size * 0.3f).height(size * 1.25f).clip(RoundedCornerShape(size * 0.08f)).background(shown).then(edge))
    // 記号のある路線とない路線が混ざっても、名前の始まりがそろうように場所だけ空ける。
    if (lineSign.badge && all.any { it.hasBadge }) Badge(line, shown, size * 1.34f)
}

@Composable
private fun ItemScope.Badge(line: TrainLine, color: Color, height: Dp) = LineBadge(
    line, data.settings.signShapes[line.operator], height, font = look.words, plain = tone.muted,
    onColor = color == tone.fill, outline = tone.ink.takeIf { contrast(color, ground) < 1.6f },
)

@Composable
private fun ItemScope.Headline(l: TrainWords, size: Dp, fit: List<String>, align: TextAlign) {
    val ink = if (l.trouble) reverse else tone.muted
    // 乱れているときだけ地を敷く。平常のときも同じだけ内側に置き、大きさと位置をそろえる。
    val inset = Modifier.padding(horizontal = cell * 0.08f, vertical = cell * 0.01f)
    Box((if (l.trouble) Modifier.background(tone.ink) else Modifier).then(inset)) { Words(l.headline, size, ink, align = align, fit = fit, least = NEWS_LEAST) }
}

/** 1つの路線を大きく。[lines] のどれが来ても、文字の大きさと位置が変わらない。 */
@Composable
private fun ItemScope.One(lines: List<TrainWords>, index: Int) {
    val l = lines[index]
    val note = if (lines.size > 1) "${index + 1}/${lines.size}" else null
    val color = l.line.paint()
    val fill = color?.takeIf { linePaint == LinePaint.FILL }
    val scope = if (fill == null) this else ItemScope(data, item, look, Tone(fill, inkOn(fill)), cell)
    val painted = if (fill == null) Modifier else Modifier.clip(RoundedCornerShape(cell * 0.1f)).background(fill).padding(horizontal = cell * 0.15f)
    Box(Modifier.fillMaxSize().then(painted), Alignment.CenterStart) {
        if (!roomy) scope.LineRowPlain(l, lines, color, listOfNotNull(timeOf(listOf(l)), note)) else scope.OneLarge(l, lines, color, note)
    }
}

@Composable
private fun ItemScope.LineRowPlain(l: TrainWords, all: List<TrainWords>, color: Color?, notes: List<String>) {
    if (narrow) Column {
        NameAndNews(l, all, color, normal * 0.92f)
        if (notes.isNotEmpty()) Words(notes.joinToString("　"), small * 0.9f, tone.muted, bold = false)
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(cell * 0.12f)) {
        NameAndNews(l, all, color, normal)
        if (notes.isNotEmpty()) Words(notes.joinToString("　"), small, tone.muted, bold = false)
    }
}

@Composable
private fun ItemScope.OneLarge(l: TrainWords, all: List<TrainWords>, color: Color?, note: String?) {
    val size = cell * when (item.h) { 2 -> 0.42f; 3 -> 0.56f; else -> 0.72f }
    val shown = color ?: tone.muted
    Row(Modifier.fillMaxSize().padding(vertical = cell * 0.03f), Arrangement.spacedBy(cell * 0.18f), Alignment.CenterVertically) {
        if (barShown) Box(
            Modifier.width(size * 0.34f).fillMaxHeight().clip(RoundedCornerShape(size * 0.1f)).background(shown)
                .then(if (contrast(shown, ground) < 1.6f) Modifier.border(size * 0.05f, tone.ink, RoundedCornerShape(size * 0.1f)) else Modifier),
        )
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceEvenly) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(size * 0.25f), Alignment.CenterVertically) {
                    if (lineSign.badge && all.any { it.line.hasBadge }) Badge(l.line, shown, size * 1.2f)
                    Words(l.line.name, size, nameInk(color), modifier = Modifier.weight(1f), fit = all.map { it.line.name }, least = NAME_LEAST)
                }
                Headline(l, size, all.map { it.headline }, TextAlign.Start)
                if (l.detail.isNotEmpty() && item.h >= 3) BasicText(
                    l.detail,
                    style = TextStyle(tone.muted, small.text(), FontWeight.Medium, fontFamily = look.words, lineHeight = 1.25.em),
                    maxLines = if (item.h >= 4) 4 else 2, overflow = TextOverflow.Ellipsis,
                )
            }
            listOfNotNull(timeOf(listOf(l)), note).joinToString("　").ifEmpty { null }?.let { Words(it, small, tone.muted, bold = false) }
        }
    }
}

/** 長い名前が1つあるだけで、ほかの行まで読みにくくならないようにする下限。 */
private const val NAME_LEAST = 0.65f
/** 運行の様子は、小さくなっても途中で切らない。 */
private const val NEWS_LEAST = 0.3f
private const val DEFAULT_SECONDS = 10L
