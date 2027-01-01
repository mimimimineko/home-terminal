package io.github.mimimimineko.luma.ui

import android.provider.Settings as SystemSettings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.TrainLevel
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.trainAlert
import io.github.mimimimineko.luma.model.AlertShape
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemScope
import io.github.mimimimineko.luma.ui.item.LineBadge
import io.github.mimimimineko.luma.ui.item.Words
import io.github.mimimimineko.luma.ui.item.hasBadge
import io.github.mimimimineko.luma.ui.theme.Tone
import java.time.Instant

/** いま、どのアラートをどう知らせるか。全画面のものがあれば先に出し、確認したあとに残りを出す。 */
data class AlertPlan(
    /** 画面いっぱいに出すもの。 */
    val full: List<Alert> = emptyList(),
    /** 画面の端に出すもの。形は、いちばん重いものに合わせる。 */
    val band: List<Alert> = emptyList(),
    val shape: AlertShape = AlertShape.NONE,
    /** ふちを点滅させる重さ。 */
    val blink: Severity? = null,
    /** 「確認した」で閉じるもの。 */
    val shown: List<Alert> = emptyList(),
    /** 「確認した」で閉じたが、まだ続いているもの。画面を触ると出るボタンで、もう一度出せる。 */
    val closed: List<Alert> = emptyList(),
) {
    val blinkOnly get() = blink != null && shape == AlertShape.NONE

    companion object {
        /** 監視のアラートと電車の知らせを合わせる。重さが同じなら、監視を先にする。 */
        fun of(monitor: List<Alert>, trains: List<Alert>, settings: Settings, acknowledged: Set<String>): AlertPlan =
            of((monitor + trains.sortedByDescending { it.train }).sortedByDescending { it.severity }, settings, acknowledged)

        /** [alerts] は重い順。 */
        fun of(alerts: List<Alert>, settings: Settings, acknowledged: Set<String> = emptySet()): AlertPlan {
            fun Alert.sign() = train?.let(settings.trainAlerts::signOf) ?: settings.signOf(severity)
            val (closed, waiting) = alerts.filter { it.sign().visible }.partition { it.mark in acknowledged }
            val full = waiting.filter { it.sign().shape == AlertShape.FULL }
            val shown = full.ifEmpty { waiting }
            val band = if (full.isEmpty()) waiting.filter { it.sign().shape != AlertShape.NONE } else emptyList()
            return AlertPlan(
                full, band, shown.map { it.sign().shape }.firstOrNull { it != AlertShape.NONE } ?: AlertShape.NONE,
                shown.filter { it.sign().blink }.maxOfOrNull { it.severity }, shown, closed,
            )
        }
    }
}

/** 設定で知らせ方を試すときの見本。 */
fun sampleAlert(severity: Severity, now: Instant) =
    Alert("sample", "これは試し表示です", "本物のアラートは、ここに名前と場所が出ます", severity, now, Source.ZABBIX)

fun sampleTrain(level: TrainLevel, now: Instant) = trainAlert(
    TrainLine("sample", "見本線", "", "MH", "#1A659C"),
    when (level) {
        TrainLevel.STOP -> TrainStatus(false, "運転見合わせ", "これは試し表示です。本物の知らせでは、ここに理由や見込みが出ます", now)
        TrainLevel.DELAY -> TrainStatus(false, "遅延", "これは試し表示です。本物の知らせでは、ここに理由や遅れの時間が出ます", now)
        TrainLevel.NOTICE -> TrainStatus(false, "お知らせ", "これは試し表示です。本物の知らせでは、ここに内容が出ます", now)
    },
)!!

/** 端末の設定で動きを止めていないか。 */
@Composable
internal fun rememberMotionAllowed(): Boolean {
    val context = LocalContext.current
    return remember { SystemSettings.Global.getFloat(context.contentResolver, SystemSettings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
}

/** いつもの画面 [content] に、アラートを決められた形で添える。帯の分だけ画面を縮め、表示を隠さない。 */
@Composable
fun AlertFrame(plan: AlertPlan, data: BoardData, onAcknowledge: () -> Unit, content: @Composable () -> Unit) {
    val moving = rememberMotionAllowed()
    if (plan.full.isNotEmpty()) Box(Modifier.fillMaxSize()) {
        Takeover(plan.full, data, onAcknowledge)
        Blink(plan, moving)
    } else BoxWithConstraints(Modifier.fillMaxSize()) {
        val portrait = maxHeight > maxWidth
        val cell = if (portrait) maxWidth / 6 else maxHeight / 8
        val notch = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
        // L字は縦横を同じ割合で縮め、残りの画面の形を変えない。
        val side = maxWidth * if (portrait) 0.15f else 0.2f
        val foot = maxHeight * if (portrait) 0.15f else 0.2f
        val banner = (cell * if (portrait) 2f else 1.45f).coerceAtLeast(64.dp) + notch
        val ticker = (cell * if (portrait) 1f else 0.8f).coerceAtLeast(56.dp)
        val room = when (plan.shape) {
            AlertShape.FRAME -> PaddingValues(start = side, bottom = foot)
            AlertShape.BANNER -> PaddingValues(top = banner)
            AlertShape.TICKER -> PaddingValues(bottom = ticker)
            AlertShape.FULL, AlertShape.NONE -> PaddingValues(0.dp)
        }
        Box(Modifier.fillMaxSize().padding(room).clipToBounds()) { content() }
        plan.band.firstOrNull()?.let { main ->
            val fill = colorOf(main.severity)
            val scope = ItemScope(data, noItem, plain(alertInk, fill), Tone(fill, alertInk), cell)
            // 何日も出たままでも焼き付かないよう、中の文字も少しずつ動かす。
            val (x, y) = if (data.settings.shiftPixels) pixelShift(data.now) else 0.dp to 0.dp
            val inner = Modifier.offset(x / 2, y / 2)
            when (plan.shape) {
                AlertShape.FRAME -> {
                    scope.Side(plan.band, portrait, onAcknowledge, Modifier.width(side).fillMaxHeight().background(fill).padding(bottom = foot).then(inner))
                    scope.Foot(
                        plan.band, portrait, onAcknowledge,
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().height(foot).background(fill).then(inner),
                    )
                }
                AlertShape.BANNER -> scope.Banner(plan.band, portrait, onAcknowledge, Modifier.fillMaxWidth().height(banner).background(fill).padding(top = notch).then(inner))
                AlertShape.TICKER -> scope.Ticker(plan.band, portrait, moving, onAcknowledge, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(ticker).background(fill))
                AlertShape.FULL, AlertShape.NONE -> Unit
            }
        }
        Blink(plan, moving)
    }
}

/** いつからか。電車は乱れの始まりが分からないので、情報が作られた時刻を出す。 */
private fun ItemScope.since(a: Alert) = if (a.train != null) whenMade(a) else "${data.clockTime(a.since)}から" + if (data.monitorStale) "（更新が止まっています）" else ""

internal fun ItemScope.whenMade(a: Alert) = if (a.since == Instant.EPOCH) "" else "${data.clockTime(a.since)}時点"

/** 電車は、長い本文が途中で切れても時点が残るように、時点を先に置く。 */
private fun ItemScope.detail(a: Alert) = (if (a.train != null) listOf(since(a), a.detail) else listOf(a.detail, since(a))).filter { it.isNotEmpty() }.joinToString("　")

private fun others(alerts: List<Alert>) = if (alerts.size > 1) "ほかに${alerts.size - 1}件: ${alerts[1].title}" else null

/** 重さを、地の色と逆の札で出す。 */
@Composable
private fun ItemScope.Badge(alert: Alert, size: Dp) = Box(Modifier.background(alertInk).padding(horizontal = size * 0.35f, vertical = size * 0.12f)) {
    Words(alert.label, size, colorOf(alert.severity))
}

/** 路線の札。帯の色に沈まないよう、白い台に載せる。 */
@Composable
internal fun ItemScope.Plaque(line: TrainLine, height: Dp) = Box(Modifier.background(Color.White, RoundedCornerShape(height * 0.14f)).padding(height * 0.08f)) {
    LineBadge(line, data.settings.signShapes[line.operator], height * 0.84f, font = look.words)
}

/** 札のある路線だけ、名前の前に札を置く。 */
@Composable
internal fun ItemScope.Signed(alert: Alert, height: Dp, modifier: Modifier = Modifier, title: @Composable () -> Unit) {
    val line = alert.line?.takeIf { it.hasBadge }
    Row(modifier, Arrangement.spacedBy(height * 0.25f), Alignment.CenterVertically) {
        if (line != null) Plaque(line, height)
        title()
    }
}

/** L字の縦の帯。 */
@Composable
private fun ItemScope.Side(alerts: List<Alert>, portrait: Boolean, onAcknowledge: () -> Unit, modifier: Modifier) =
    Column(modifier.padding(top = cell * 0.4f, bottom = cell * 0.15f, start = cell * 0.1f, end = cell * 0.1f), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // テレビのL字にならって縦に書く。
            val label = alerts.first().let { if (it.train == null) it.label else if (it.train == TrainLevel.STOP) "運休" else it.train.label }
            for (c in label) Words("$c", cell * (if (portrait) 0.7f else 1.1f) * minOf(1f, 3f / label.length), align = TextAlign.Center)
            if (!portrait) Words(since(alerts.first()), cell * 0.32f, align = TextAlign.Center, lines = 3)
        }
        if (!portrait) Confirm(onAcknowledge)
    }

/** L字の横の帯。 */
@Composable
private fun ItemScope.Foot(alerts: List<Alert>, portrait: Boolean, onAcknowledge: () -> Unit, modifier: Modifier) =
    Row(modifier.padding(horizontal = cell * 0.35f, vertical = cell * 0.1f), Arrangement.spacedBy(cell * 0.3f), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(cell * 0.04f)) {
            val main = alerts.first()
            Signed(main, cell * if (portrait) 0.6f else 0.66f) { Words(main.title, cell * if (portrait) 0.42f else 0.52f, lines = if (portrait) 2 else 1) }
            val more = others(alerts)
            if (portrait) {
                Words(detail(main), cell * 0.3f)
                more?.let { Words(it, cell * 0.28f, bold = false) }
            } else Words(listOfNotNull(main.detail.ifEmpty { null }, more).joinToString("　"), cell * 0.31f)
        }
        if (portrait) Confirm(onAcknowledge)
    }

@Composable
private fun ItemScope.Banner(alerts: List<Alert>, portrait: Boolean, onAcknowledge: () -> Unit, modifier: Modifier) =
    Row(modifier.padding(horizontal = cell * 0.35f, vertical = cell * 0.1f), Arrangement.spacedBy(cell * 0.3f), Alignment.CenterVertically) {
        val main = alerts.first()
        if (!portrait) Badge(main, cell * 0.5f)
        Column(Modifier.weight(1f), Arrangement.spacedBy(cell * 0.04f)) {
            Signed(main, cell * if (portrait) 0.6f else 0.66f) {
                Words(if (portrait && main.train == null) "${main.label}: ${main.title}" else main.title, cell * if (portrait) 0.42f else 0.52f, lines = if (portrait) 2 else 1)
            }
            val more = others(alerts)
            if (portrait) {
                Words(detail(main), cell * 0.3f)
                more?.let { Words(it, cell * 0.28f, bold = false) }
            } else Words(listOfNotNull(detail(main), more).joinToString("　"), cell * 0.32f)
        }
        Confirm(onAcknowledge)
    }

/**
 * 右から左へ流れるテロップ。動きを止めている端末では、流さずに出す。
 * 左には、いちばん重いものの重さと、同じ重さの路線の札を並べる。流れる文にも、路線ごとに札を付ける。
 */
@Composable
private fun ItemScope.Ticker(alerts: List<Alert>, portrait: Boolean, moving: Boolean, onAcknowledge: () -> Unit, modifier: Modifier) =
    Row(modifier.padding(horizontal = cell * 0.2f), Arrangement.spacedBy(cell * 0.25f), Alignment.CenterVertically) {
        val main = alerts.first()
        val same = if (main.train == null) emptyList() else alerts.filter { it.train == main.train }.mapNotNull { it.line }.filter { it.hasBadge }
        // 縦長では文の流れる幅がなくなるので1つだけ。ほかの路線の札は、流れる文の中に出る。
        val signs = if (portrait) same.take(1) else if (same.size <= TICKER_SIGNS) same else same.take(TICKER_SIGNS - 1)
        Row(horizontalArrangement = Arrangement.spacedBy(cell * 0.1f), verticalAlignment = Alignment.CenterVertically) {
            Badge(main, cell * if (portrait) 0.34f else 0.38f)
            for (line in signs) Plaque(line, cell * if (portrait) 0.5f else 0.56f)
            if (!portrait && same.size > signs.size) Words("+${same.size - signs.size}", cell * 0.34f)
        }
        val shown = alerts.take(TICKER_ALERTS)
        val rest = if (alerts.size > shown.size) "ほかに${alerts.size - shown.size}件" else ""
        val texts = shown.mapIndexed { i, a -> (if (i == 0 || a.label == shown[i - 1].label) "" else "【${a.label}】") to "${a.title}　${detail(a)}" }
        if (!moving) Words(texts.joinToString("　　　") { it.first + it.second } + if (rest.isEmpty()) "" else "　　　$rest", cell * 0.42f, modifier = Modifier.weight(1f))
        else Box(Modifier.weight(1f).fillMaxHeight().clipToBounds(), Alignment.CenterStart) {
            Crawl(texts to rest) {
                shown.forEachIndexed { i, a ->
                    val (label, text) = texts[i]
                    Row(Modifier.padding(end = cell * 1.2f), Arrangement.spacedBy(cell * 0.12f), Alignment.CenterVertically) {
                        if (label.isNotEmpty()) Words(label, cell * 0.42f)
                        Signed(a, cell * 0.5f) { Words(text, cell * 0.42f) }
                    }
                }
                if (rest.isNotEmpty()) Words(rest, cell * 0.42f)
            }
        }
        Confirm(onAcknowledge)
    }

/** [content] を流す。[words] が変わったら、初めから流し直す。 */
@Composable
private fun ItemScope.Crawl(words: Any, content: @Composable () -> Unit) = BoxWithConstraints {
    val view = constraints.maxWidth
    var wide by remember(words) { mutableIntStateOf(0) }
    val speed = with(LocalDensity.current) { (cell * TICKER_CELLS_PER_SECOND).toPx() }
    val travel by rememberUpdatedState(view + wide)
    var moved by remember(words) { mutableFloatStateOf(0f) }
    LaunchedEffect(words, speed) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { t ->
            moved = (moved + (t - last) / 1e9f * speed).mod(travel.coerceAtLeast(1).toFloat())
            last = t
        }
    }
    Row(
        Modifier.wrapContentWidth(Alignment.Start, unbounded = true).onSizeChanged { wide = it.width }.graphicsLayer { translationX = view - moved },
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** 画面のふちをゆっくり点滅させる。光の刺激にならないよう、1秒に1回より遅くする。触る操作は下へ通す。 */
@Composable
private fun Blink(plan: AlertPlan, moving: Boolean) {
    val severity = plan.blink ?: return
    // 橙や黄の帯の上でも見えるよう、形と組み合わせるときは赤くする。
    val color = if (plan.blinkOnly) colorOf(severity) else red
    if (!moving) return Glow(color, remember { mutableFloatStateOf(1f) })
    val strength = rememberInfiniteTransition("blink").animateFloat(0.08f, 1f, infiniteRepeatable(tween(BLINK_MILLIS / 2), RepeatMode.Reverse), "blink")
    Glow(color, strength)
}

@Composable
private fun Glow(color: Color, strength: State<Float>) = Box(
    Modifier.fillMaxSize().drawBehind {
        val line = size.minDimension * 0.014f
        val deep = size.minDimension * 0.055f
        val alpha = strength.value
        val fade = arrayOf(0f to color, line / deep to color, line / deep + 0.01f to color.copy(alpha = 0.55f), 1f to color.copy(alpha = 0f))
        val back = fade.map { (at, c) -> 1f - at to c }.reversed().toTypedArray()
        drawRect(Brush.verticalGradient(*fade, startY = 0f, endY = deep), Offset.Zero, Size(size.width, deep), alpha)
        drawRect(Brush.verticalGradient(*back, startY = size.height - deep, endY = size.height), Offset(0f, size.height - deep), Size(size.width, deep), alpha)
        drawRect(Brush.horizontalGradient(*fade, startX = 0f, endX = deep), Offset.Zero, Size(deep, size.height), alpha)
        drawRect(Brush.horizontalGradient(*back, startX = size.width - deep, endX = size.width), Offset(size.width - deep, 0f), Size(deep, size.height), alpha)
    },
)

private val red = Color(0xFFC40018)
private const val TICKER_ALERTS = 8
private const val TICKER_SIGNS = 4
private const val TICKER_CELLS_PER_SECOND = 1.6f
private const val BLINK_MILLIS = 1_800
