package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.Approach
import io.github.mimimimineko.luma.data.NearStation
import io.github.mimimimineko.luma.data.Sign
import io.github.mimimimineko.luma.data.SignRow
import io.github.mimimimineko.luma.data.StationFeeds
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.StationTables
import io.github.mimimimineko.luma.data.TrainLevel
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.argb
import io.github.mimimimineko.luma.ui.theme.Tone
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** 1枚の発車標に出す材料。 */
internal class Board(val pick: StationPick, val tables: StationTables, val direction: String, val sign: Sign, val toward: String, val platform: String, private val news: TrainStatus?) {
    val line: TrainLine get() = tables.line
    /** 環状に走る電車には行き先がないので、回る向きを出す。 */
    fun to(row: SignRow): String = row.departure.to.joinToString("・") { it.name }.ifEmpty { StationTables.LOOPS[direction.substringAfter(':')] ?: "" }
    val level: TrainLevel? get() = news?.let(TrainLevel::of)
    val words: String get() = news?.let { "${it.headline}　${it.detail}".trim() }.orEmpty()
    val next get() = sign.rows.firstOrNull()

    /** 都営浅草線の南行きには、手前の泉岳寺で京急へ分かれて、この駅を通らない列車もいる。 */
    val passing: String get() = if (line.id == "odpt.Railway:Toei.Asakusa") "止まりません" else "通過"
}

/** 本物の発車標のような黒い板に白い文字。2色だけのテーマと、本人が色を選んだ枠では、その色に従う。 */
private val ItemScope.panel: Boolean get() = !look.mono && item.tone == 0

private val plate = Tone(Color(0xFF0C0D0F), Color.White, Color(0xFFB9BEC4))
private val strip = Color(0xFF3B3F45)
private val yellow = Color(0xFFF3F04A)

/** 目立たせる色。板の上では黄色、ほかでは文字の色。 */
private val ItemScope.alert: Color get() = if (panel) yellow else tone.ink

/** 絵の窓などに使う、文字と反対の色。 */
private val ItemScope.ground: Color get() = if (panel) plate.fill else reverse

@Composable
private fun ItemScope.OnPanel(content: @Composable ItemScope.() -> Unit) {
    if (!panel) return content()
    val scope = ItemScope(data, item, look, plate, cell)
    // 枠の内側の余白まで板にする。はみ出した分は枠の角で切れる。
    Box(Modifier.fillMaxSize().drawBehind { cell.toPx().let { drawRect(plate.fill, Offset(-it, -it), Size(size.width + it * 2, size.height + it * 2)) } }) { scope.content() }
}

/** [least] は、1つの方面を見せるのに要る高さ。両方の方面が入れば上下に並べ、入らなければ順に見せる。 */
@Composable
private fun ItemScope.Signs(least: Int, content: @Composable ItemScope.(Board) -> Unit) = OnPanel {
    val home = StationOptions.station(item.options)
    val near = data.stations.near[home.id].orEmpty()
    // 見本や配置の画面では押せないので出さない。低い枠では、時刻の場所がなくなる。
    if (near.size < 2 || LocalStill.current || item.h < 3 || item.w < 3) return@OnPanel Station(home, home, least, content)
    val pick = Detours.of(item.id, home, near, data.now.toInstant())
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(cell * 0.1f)) {
        Box(Modifier.weight(1f)) { Station(pick, home, least, content) }
        NearButtons(near, pick) { Detours.go(item.id, home, it, data.now.toInstant()) }
    }
}

/** 普通しか止まらない駅から、特急などが止まる近くの駅へ切り替えるボタン。 */
@Composable
private fun ItemScope.NearButtons(near: List<NearStation>, now: StationPick, onPick: (StationPick) -> Unit) = Row(Modifier.fillMaxWidth().height(cell * 0.46f), Arrangement.spacedBy(cell * 0.1f)) {
    for (n in near) {
        val on = n.pick.id == now.id
        val shape = RoundedCornerShape(cell * 0.1f)
        val types = if (n.types.isEmpty()) "普通" else n.types.take(2).joinToString("・")
        Box(
            Modifier.weight(1f).fillMaxHeight().clip(shape).then(if (on) Modifier.background(tone.ink) else Modifier.border(1.5.dp, tone.muted, shape))
                .selectable(on, role = Role.Tab) { onPick(n.pick) }.padding(horizontal = cell * 0.08f),
            Alignment.Center,
        ) { Words(if (item.w >= 5) "${n.pick.name}　$types" else n.pick.name, cell * 0.24f, if (on) ground else tone.ink, align = TextAlign.Center, least = 0.45f) }
    }
}

/** 枠ごとの、いま切り替えている駅。しばらくたつと、選んである駅に戻る。画面が切り替わっても覚えておく。 */
internal object Detours {
    private class Detour(val home: String, val to: String, val since: Instant)

    private val all = mutableStateMapOf<String, Detour>()
    val HOLD: Duration = Duration.ofMinutes(10)

    fun of(item: String, home: StationPick, near: List<NearStation>, now: Instant): StationPick {
        val d = all[item]?.takeIf { it.home == home.id && now < it.since + HOLD } ?: return home
        return near.firstOrNull { it.pick.id == d.to }?.pick ?: home
    }

    fun go(item: String, home: StationPick, to: StationPick, now: Instant) {
        if (to.id == home.id) all.remove(item) else all[item] = Detour(home.id, to.id, now)
    }
}

/** [home] は、枠に選んである駅。のりばの番号は、その駅のものとして入れてある。 */
@Composable
private fun ItemScope.Station(pick: StationPick, home: StationPick, least: Int, content: @Composable ItemScope.(Board) -> Unit) {
    val feed = data.stations.tables[pick.id]
    val tables = feed?.value
    if (tables == null) return Waiting(pick, feed?.error ?: "時刻表を読み込んでいます")
    val all = tables.directions
    val directions = all.filter { it == item.options[StationOptions.DIRECTION] }.ifEmpty { all }
    val now = data.now.withZoneSameInstant(StationFeeds.TOKYO)
    val boards = directions.map { d ->
        val sign = Sign.of(tables, d, data.stations.spots[pick.line.id], now.toLocalDateTime(), data.now.toInstant())
        val known = sign.rows.map { it.departure.platform }.distinct().singleOrNull()
        // 1つの欄なので、両方の方面を出す枠では、番号や方面の言葉を片方のものとして書けない。
        val own = directions.size == 1
        Board(
            pick, tables, d, sign, option(StationOptions.TOWARD).takeIf { own && it.isNotBlank() } ?: tables.toward(d),
            option(StationOptions.PLATFORM).takeIf { own && pick.id == home.id && it.isNotBlank() } ?: known.orEmpty(),
            data.trains.lines[pick.line.id]?.value.takeIf { data.trainWords(listOf(pick.line)).single().trouble },
        )
    }
    if (boards.size == 2 && item.h >= least * 2) Column(Modifier.fillMaxSize(), Arrangement.spacedBy(cell * 0.14f)) {
        for (b in boards) Box(Modifier.weight(1f)) { content(b) }
    } else Turning(boards.size) { content(boards[it]) }
}

@Composable
private fun ItemScope.Waiting(pick: StationPick, message: String) = Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(cell * 0.12f), Alignment.CenterVertically) {
        LineBadge(pick.line, data.settings.signShapes[pick.line.operator], normal * 1.3f, plain = tone.muted)
        Words("${pick.name}駅　${pick.line.name}", normal, modifier = Modifier.weight(1f))
    }
    Words(message, normal, tone.muted, lines = if (roomy) 3 else 1, modifier = Modifier.fillMaxWidth())
}

// ---------------- ことば ----------------

private fun day(at: Instant) = at.atZone(StationFeeds.TOKYO).let { "${it.year}/${it.monthValue}/${it.dayOfMonth}" }

/** 予定なのか、実際の動きも見ているのかを、いつも添える。データが作られた日を出すのは、提供元の決まり。 */
private fun ItemScope.source(b: Board): String =
    listOfNotNull(
        "${b.tables.station.name}駅", (if (b.sign.calendar.isEmpty()) "" else "${b.sign.calendar}の") + "時刻表" + (b.sign.made?.let { "（${day(it)}）" } ?: ""),
        b.sign.seenAt?.let { "列車の位置 ${clock(it)}時点" } ?: "予定の時刻です",
        if (b.sign.rows.any { it.date.monthValue == 12 && it.date.dayOfMonth >= 30 || it.date.monthValue == 1 && it.date.dayOfMonth <= 3 }) "年末年始は違うことがあります" else null,
    ).joinToString("　")

private fun clock(at: Instant) = at.atZone(StationFeeds.TOKYO).let { "%d:%02d".format(it.hour, it.minute) }

/** 1行だけ出す知らせ。大事なものを先に。ホームではなく家で見るので、「電車がまいります」のような案内は出さない。 */
private fun message(b: Board): String? = when {
    b.level == TrainLevel.STOP -> b.words
    b.sign.over -> "終電のあとです。次は始発の時刻です"
    b.level == TrainLevel.DELAY -> b.words
    else -> null
}

/** 遅れは、実際の動きが分かる列車だけに出す。 */
private fun state(row: SignRow): String = when {
    row.delay > 0 -> "約${row.delay}分遅れ"
    row.departure.last -> "最終"
    row.spot?.delaySeconds != null -> "遅れなし"
    else -> ""
}

/** 種別の地の色。見分けるための目安で、会社ごとの色ではない。 */
private fun typeColor(type: String, line: TrainLine): Color = when {
    Regex("特急|ライナー|ウィング|トレイン").containsMatchIn(type) && "通勤" !in type -> Color(0xFFD0202A)
    Regex("特快|特別快速|快特").containsMatchIn(type) -> Color(0xFF2443C8)
    Regex("快速|急行|準急|通勤").containsMatchIn(type) -> Color(0xFFE8731A)
    else -> line.argb?.let { Color(it) } ?: Color(0xFF5B6168)
}

// ---------------- 部品 ----------------

/** 路線の札、路線の名前、方面。 */
@Composable
private fun ItemScope.Header(b: Board, height: Dp, modifier: Modifier = Modifier) {
    val back = if (panel) Modifier.background(Brush.verticalGradient(listOf(strip, strip.copy(alpha = 0.72f)))) else Modifier.rule(tone.ink)
    Row(modifier.fillMaxWidth().height(height).then(back).padding(horizontal = height * 0.16f), Arrangement.spacedBy(height * 0.2f), Alignment.CenterVertically) {
        LineBadge(b.line, data.settings.signShapes[b.line.operator], height * 0.74f, plain = tone.muted)
        Words(b.line.name, height * 0.44f, modifier = Modifier.weight(0.42f))
        Words(b.toward, height * 0.42f, align = TextAlign.End, modifier = Modifier.weight(0.58f), least = 0.4f)
    }
}

private fun Modifier.rule(color: Color) = drawBehind { drawLine(color, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx()) }

/** 行き先の駅番号の札。乗り入れ先の駅は、その会社の色と形で出す。番号の分からない駅では何も出さない。 */
@Composable
private fun ItemScope.Destination(b: Board, row: SignRow, height: Dp) {
    val to = row.departure.to.singleOrNull()?.takeIf { it.code.isNotEmpty() } ?: return
    val line = if (to.line.id == b.line.id) b.line else to.line
    StationMark(to.code, line, data.settings.signShapes[line.operator], height, plain = tone.muted)
}

/** 種別、時刻、行き先、いまの様子。列の幅はどの行でも同じ。 */
@Composable
private fun ItemScope.DepartureRow(b: Board, row: SignRow, height: Dp, wide: Boolean) {
    val size = height * 0.5f
    Row(Modifier.fillMaxWidth().height(height), Arrangement.spacedBy(size * 0.3f), Alignment.CenterVertically) {
        val fit = b.sign.rows.take(FIT)
        Words(row.departure.type, size * 0.74f, modifier = Modifier.weight(0.2f), fit = fit.map { it.departure.type }, least = 0.45f)
        Big(row.time, Modifier.weight(0.23f), max = size * 1.16f, align = TextAlign.End, fit = listOf(WIDEST_TIME))
        Row(Modifier.weight(if (wide) 0.4f else 0.54f), Arrangement.spacedBy(size * 0.24f), Alignment.CenterVertically) {
            Destination(b, row, height * 0.72f)
            Words(b.to(row), size, fit = fit.map(b::to), least = 0.4f)
        }
        if (wide) Extra(this@DepartureRow, row, size * 0.56f)
    }
}

@Composable
private fun RowScope.Extra(scope: ItemScope, row: SignRow, size: Dp) = with(scope) {
    val late = row.delay > 0
    Column(Modifier.weight(0.19f), horizontalAlignment = Alignment.End) {
        val words = listOfNotNull(state(row).ifEmpty { null }, row.cars?.let { "${it}両" })
        for (w in words) Words(w, size, if (late && w == words.first() || w == "最終") alert else tone.muted, bold = late, align = TextAlign.End, modifier = Modifier.fillMaxWidth(), fit = listOf("約10分遅れ"))
    }
}

/** 大事な知らせの行。 */
@Composable
private fun ItemScope.MessageRow(text: String, height: Dp) = Box(Modifier.fillMaxWidth().height(height), Alignment.Center) {
    Words(text, height * 0.56f, alert, align = TextAlign.Center, least = 0.45f, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ItemScope.Source(b: Board, height: Dp) = Box(Modifier.fillMaxWidth().height(height), Alignment.CenterEnd) {
    Words(source(b), height * 0.66f, tone.muted, bold = false, align = TextAlign.End, modifier = Modifier.fillMaxWidth())
}

/** のりばの番号。データにない会社が多いので、そのときは本人が入れた番号だけを出す。 */
@Composable
private fun ItemScope.Numbered(b: Board, content: @Composable () -> Unit) = Row(Modifier.fillMaxSize(), Arrangement.spacedBy(cell * 0.2f)) {
    if (b.platform.isNotEmpty() && item.w >= 4) Box(Modifier.width(cell * if (item.w >= 6) 1.05f else 0.7f).fillMaxHeight(), Alignment.Center) { Big(b.platform, align = TextAlign.Center, max = cell * 2.2f) }
    Box(Modifier.weight(1f)) { content() }
}

// ---------------- 見せ方 ----------------

private const val FIT = 12

/** ホームの発車標。 */
@Composable
fun ItemScope.StationPlatform() = Signs(3) { b -> Numbered(b) { PlatformBody(b, map = false) } }

/** 手前の駅のどこまで来ているかの図がつく発車標。 */
@Composable
fun ItemScope.StationApproach() = Signs(3) { b -> Numbered(b) { PlatformBody(b, map = true) } }

@Composable
private fun ItemScope.PlatformBody(b: Board, map: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val head = minOf(cell * 0.62f, maxHeight * 0.26f)
    val foot = minOf(cell * 0.28f, maxHeight * 0.13f)
    val text = message(b)
    // 図も知らせも出すときは、次の電車の行がつぶれないよう、どちらも少し詰める。
    val tight = map && text != null
    val told = if (text == null) 0.dp else minOf(cell * 0.56f, maxHeight * if (tight) 0.16f else 0.22f)
    val drawn = if (map) minOf(cell * 0.95f, maxHeight * if (tight) 0.3f else 0.34f) else 0.dp
    val room = maxHeight - head - foot - told - drawn
    val count = (room / (cell * 0.62f)).toInt().coerceIn(1, b.sign.rows.size.coerceAtLeast(1))
    Column(Modifier.fillMaxSize()) {
        Header(b, head)
        Rows(b, count, minOf(room / count, cell * 1.15f), Modifier.weight(1f))
        if (text != null) MessageRow(text, told)
        if (map) ApproachMap(b, drawn)
        Source(b, foot)
    }
}

@Composable
private fun ItemScope.Rows(b: Board, count: Int, height: Dp, modifier: Modifier) = Column(modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
    if (b.sign.rows.isEmpty()) Words("この日の時刻表がありません", normal, tone.muted, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
    b.sign.rows.take(count).forEachIndexed { i, row ->
        Box(if (i > 0) Modifier.drawBehind { drawLine(tone.muted.copy(alpha = 0.6f), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) } else Modifier) { DepartureRow(b, row, height, item.w >= 5) }
    }
}

@Composable
private fun ItemScope.ApproachMap(b: Board, height: Dp) {
    val approach = b.sign.approach
    if (approach == null) {
        val why = when {
            TrainOperator.of(b.line.operator)?.located != true -> "この会社は、列車の位置を出していません"
            b.tables.before(b.direction, 1).isEmpty() -> "この方面では、手前の駅がありません"
            else -> "いまは、列車の位置が分かりません"
        }
        return Box(Modifier.fillMaxWidth().height(height), Alignment.Center) { Words(why, height * 0.32f, tone.muted, bold = false) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
        val each = maxWidth / approach.stations.size
        val box = minOf(each * 0.66f, height * 2.1f)
        val tall = height * 0.36f
        val level = height * 0.74f
        fun x(position: Float) = each * (position + 0.5f)
        val ink = tone.ink
        val own = if (look.mono) ink else Color(0xFFD9333F)
        Box(Modifier.fillMaxSize().drawBehind { drawLine(ink, Offset(0f, level.toPx()), Offset(x(approach.stations.lastIndex.toFloat()).toPx(), level.toPx()), height.toPx() * 0.035f) })
        approach.stations.forEachIndexed { i, s ->
            val mine = i == approach.stations.lastIndex
            val fill = if (mine) own else if (panel) plate.fill else tone.fill.takeIf { it.alpha > 0.5f } ?: reverse
            Box(
                Modifier.offset(x(i.toFloat()) - box / 2, level - tall / 2).size(box, tall).background(fill, RoundedCornerShape(tall * 0.24f))
                    .border(tall * 0.07f, if (mine) own else ink, RoundedCornerShape(tall * 0.24f)).padding(horizontal = tall * 0.15f),
                Alignment.Center,
            ) { Words(if (mine) "当駅" else s.name, tall * 0.62f, if (mine) { if (look.mono) ground else Color.White } else ink, align = TextAlign.Center, least = 0.35f) }
        }
        // 平和島での追い越しのように、同じ駅に2本いるときは、重ねずに横へ並べる。
        val wide = minOf(height * 0.72f, each * 0.62f)
        val apart = wide * 1.06f
        val trains = approach.trains.sortedWith(compareBy({ it.position }, { it.skips == null }))
        val places = trains.groupBy { it.position }.flatMap { (at, same) -> same.indices.map { x(at) + apart * (it - (same.size - 1) / 2f) } }.toMutableList()
        for (i in 1 until places.size) places[i] = maxOf(places[i], places[i - 1] + apart)
        for (i in places.indices.reversed()) places[i] = minOf(places[i], if (i == places.lastIndex) maxWidth - wide / 2 else places[i + 1] - apart)
        val noted = trains.indices.filter { trains[it].skips != null || trains[it].delay > 0 }
        trains.forEachIndexed { i, t ->
            val room = noted.filter { it != i }.minOfOrNull { maxOf(places[it] - places[i], places[i] - places[it]) } ?: (each * 1.2f)
            Running(t, x(t.position), places[i], wide, level, tall, height, label = minOf(room * 0.94f, each * 1.2f), word = b.passing)
        }
    }
}

@Composable
private fun ItemScope.Running(t: Approach.Mark, at: Dp, x: Dp, wide: Dp, level: Dp, tall: Dp, height: Dp, label: Dp, word: String) {
    val between = t.position % 1f != 0f
    val high = wide / 3
    val skips = t.skips != null
    val color = if (skips) tone.muted.copy(alpha = 0.5f) else if (t.delay > 0) alert else tone.ink
    Box(
        Modifier.offset(x - wide / 2, level - tall / 2 - high - height * 0.05f).size(wide, high).drawBehind {
            val w = size.width
            val h = size.height
            for (car in 0..1) {
                val left = car * w * 0.51f
                if (skips && look.mono) {
                    // 2色だけのテーマでは、薄い色を使わずに輪郭だけで描く。
                    drawRoundRect(tone.ink, Offset(left + h * 0.05f, h * 0.05f), Size(w * 0.49f - h * 0.1f, h * 0.74f), CornerRadius(h * 0.14f), style = Stroke(h * 0.09f))
                    continue
                }
                drawRoundRect(color, Offset(left, 0f), Size(w * 0.49f, h * 0.84f), CornerRadius(h * 0.16f))
                for (n in 0..2) drawRect(ground, Offset(left + w * (0.06f + n * 0.14f), h * 0.18f), Size(w * 0.09f, h * 0.28f))
                for (wheel in listOf(0.12f, 0.37f)) drawCircle(color, h * 0.13f, Offset(left + w * wheel, h * 0.87f))
            }
        },
    )
    if (between) Box(Modifier.offset(at - height * 0.045f, level - height * 0.045f).size(height * 0.09f).background(if (look.mono) tone.ink else Color(0xFFE5525C), RoundedCornerShape(50)))
    val note = if (skips) "${t.skips} $word" else if (t.delay > 0) "約${t.delay}分遅れ" else return
    Box(Modifier.offset(x - label / 2, 0.dp).width(label), Alignment.Center) { Words(note, height * 0.2f, if (skips) tone.muted else alert, align = TextAlign.Center, least = 0.4f) }
}

/** コンコースの発車時刻の一覧。 */
@Composable
fun ItemScope.StationTable() = Signs(4) { b ->
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val head = minOf(cell * 0.56f, maxHeight * 0.2f)
        val names = cell * 0.26f
        val foot = cell * 0.27f
        val text = message(b)
        val told = if (text == null) 0.dp else cell * 0.46f
        val room = maxHeight - head - names - foot - told
        val count = (room / (cell * 0.46f)).toInt().coerceIn(1, b.sign.rows.size.coerceAtLeast(1))
        val each = minOf(room / count, cell * 0.72f)
        val platform = b.sign.rows.any { it.departure.platform != null }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(head), Arrangement.spacedBy(head * 0.25f), Alignment.CenterVertically) {
                LineBadge(b.line, data.settings.signShapes[b.line.operator], head * 0.8f, plain = tone.muted)
                Words("${b.line.name}　発車時刻", head * 0.56f, modifier = Modifier.weight(0.55f))
                Words(b.toward, head * 0.46f, tone.muted, align = TextAlign.End, modifier = Modifier.weight(0.45f), least = 0.4f)
            }
            Columns(names) { i -> Words(listOf("種別", "時刻", "行先", if (platform) "番線" else "", "")[i], names * 0.74f, tone.muted, bold = false) }
            Column(Modifier.weight(1f), Arrangement.Top) {
                for (row in b.sign.rows.take(count)) {
                    val size = each * 0.56f
                    val fit = b.sign.rows.take(count)
                    Columns(each) { i ->
                        when (i) {
                            0 -> TypePlate(row.departure.type, b.line, each * 0.8f, fit.map { it.departure.type })
                            1 -> Big(row.time, max = size * 1.1f, fit = listOf(WIDEST_TIME))
                            2 -> Row(horizontalArrangement = Arrangement.spacedBy(size * 0.25f), verticalAlignment = Alignment.CenterVertically) {
                                Destination(b, row, each * 0.86f)
                                Words(b.to(row), size, fit = fit.map(b::to), least = 0.45f)
                            }
                            3 -> row.departure.platform?.let { Words("${it}番線", size * 0.8f) }
                            4 -> Words(
                                listOfNotNull(state(row).ifEmpty { null }, row.cars?.let { "${it}両" }).joinToString(" "), size * 0.7f,
                                if (row.delay > 0 || row.departure.last) alert else tone.muted, bold = false, align = TextAlign.End, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (b.sign.rows.isEmpty()) Words("この日の時刻表がありません", normal, tone.muted)
            }
            if (text != null) MessageRow(text, told)
            Source(b, foot)
        }
    }
}

/** 一覧の列。見出しとどの行も、同じ幅で並べる。 */
@Composable
private fun Columns(height: Dp, content: @Composable (Int) -> Unit) = Row(Modifier.fillMaxWidth().height(height), Arrangement.spacedBy(height * 0.2f), Alignment.CenterVertically) {
    listOf(0.25f, 0.17f, 0.27f, 0.11f, 0.2f).forEachIndexed { i, w -> Box(Modifier.weight(w)) { content(i) } }
}

@Composable
private fun ItemScope.TypePlate(type: String, line: TrainLine, height: Dp, fit: List<String>) {
    val color = if (look.mono) tone.ink else typeColor(type, line)
    val ink = if (look.mono) reverse else inkOn(color)
    Box(Modifier.fillMaxWidth().height(height).background(color).padding(horizontal = height * 0.15f), Alignment.Center) {
        Words(type, height * 0.62f, ink, align = TextAlign.Center, fit = fit)
    }
}

/** 駅のホームの電光掲示板。 */
@Composable
fun ItemScope.StationLed() = Signs(3) { b ->
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val head = minOf(cell * 0.7f, maxHeight * 0.27f)
        val room = maxHeight - head - cell * 0.08f
        val count = ((room / (cell * 0.56f)).toInt() - 1).coerceIn(1, b.sign.rows.size.coerceAtLeast(1))
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(cell * 0.08f)) {
            LedHeader(b, head)
            val rows = b.sign.rows.take(count).map { r ->
                LedRow(
                    r.departure.type, typeColor(r.departure.type, b.line), b.to(r), r.cars?.let { "${it}両" }.orEmpty(), r.time,
                    if (r.delay > 0) "遅れ約${r.delay}分" else if (r.departure.last) "最終" else "",
                )
            }
            LedMatrix(rows, ledWords(b), look.mono, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** 流れる文。知らせ、次の電車、時刻の出どころの順。[LedInk] を添える。 */
private fun ItemScope.ledWords(b: Board): List<Pair<String, LedInk>> = buildList {
    message(b)?.let { add(it to LedInk.YELLOW) }
    b.next?.let { add("次は、${it.time}発 ${b.to(it)}${if (it.departure.to.isEmpty()) "" else "行き"}です。" to LedInk.ORANGE) }
    add(source(b) to LedInk.WHITE)
}

@Composable
private fun ItemScope.LedHeader(b: Board, height: Dp) {
    val color = b.line.argb?.let { Color(it) } ?: tone.muted
    val back = if (panel) Modifier.background(strip) else Modifier.rule(tone.ink)
    Row(Modifier.fillMaxWidth().height(height).then(back).padding(horizontal = height * 0.2f), Arrangement.spacedBy(height * 0.2f), Alignment.CenterVertically) {
        Words(b.toward, height * 0.4f, align = TextAlign.End, modifier = Modifier.weight(0.5f), least = 0.4f)
        Column(Modifier.fillMaxHeight().widthIn(max = height), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(height * 0.1f))
            LineBadge(b.line, data.settings.signShapes[b.line.operator], height * 0.62f, plain = tone.muted)
            Box(Modifier.width(height * 0.62f).weight(1f).background(if (look.mono) tone.ink else color))
        }
        Words(b.line.name, height * 0.44f, modifier = Modifier.weight(if (b.platform.isEmpty()) 0.5f else 0.36f))
        if (b.platform.isNotEmpty()) Box(Modifier.weight(0.14f)) { Big(b.platform, max = height * 0.9f, align = TextAlign.End) }
    }
}

/** 次の電車まであと何分か。 */
@Composable
fun ItemScope.StationNext() = Signs(2) { b ->
    val next = b.next
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tall = maxHeight > cell * 2.2f
        val foot = minOf(cell * 0.25f, maxHeight * 0.16f)
        val head = minOf(cell * 0.42f, maxHeight * 0.26f)
        Column(Modifier.fillMaxSize()) {
            Header(b, head)
            if (next == null) Words("この日の時刻表がありません", normal, tone.muted) else Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(cell * 0.2f), Alignment.CenterVertically) {
                val now = data.now.withZoneSameInstant(StationFeeds.TOKYO).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
                val left = ChronoUnit.MINUTES.between(now, next.expected)
                Box(Modifier.weight(0.46f), Alignment.Center) {
                    when {
                        left <= 0 -> Big("まもなく", numbers = false, max = cell * 1.2f)
                        left < 60 -> Big("あと${left}分", numbers = false, max = cell * 1.2f, fit = listOf("あと00分"))
                        else -> Big(next.time, max = cell * 1.3f, fit = listOf(WIDEST_TIME))
                    }
                }
                Column(Modifier.weight(0.54f), Arrangement.SpaceEvenly) {
                    val lines = if (tall) 3 else 2
                    for ((i, row) in b.sign.rows.take(lines).withIndex()) {
                        val late = state(row).takeIf { row.delay > 0 || row.departure.last }
                        val size = if (i == 0) normal else small * 1.1f
                        val color = if (late != null) alert else if (i == 0) tone.ink else tone.muted
                        Row(horizontalArrangement = Arrangement.spacedBy(size * 0.3f), verticalAlignment = Alignment.CenterVertically) {
                            Destination(b, row, size * 1.3f)
                            Words("${row.time}　${b.to(row)}　${row.departure.type}" + if (late == null) "" else "　$late", size, color, least = 0.4f)
                        }
                    }
                    message(b)?.let { Words(it, small, alert) }
                }
            }
            Source(b, foot)
        }
    }
}
