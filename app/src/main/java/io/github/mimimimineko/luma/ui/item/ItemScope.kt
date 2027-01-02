package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import io.github.mimimimineko.luma.data.Album
import io.github.mimimimineko.luma.data.DataRepository
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.MonitorState
import io.github.mimimimineko.luma.data.StationState
import io.github.mimimimineko.luma.data.SunTimes
import io.github.mimimimineko.luma.data.TrainState
import io.github.mimimimineko.luma.data.Weather
import io.github.mimimimineko.luma.device.DeviceState
import io.github.mimimimineko.luma.link.PhoneWords
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.ui.theme.Look
import io.github.mimimimineko.luma.ui.theme.Tone
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import okhttp3.HttpUrl

/** 項目が読める情報のすべて。now は分単位で進む。 */
data class BoardData(
    val now: ZonedDateTime,
    val settings: Settings,
    val weather: Feed<Weather> = Feed(),
    val monitor: MonitorState = MonitorState(),
    val trains: TrainState = TrainState(),
    /** つないだスマホ。つないでいなければ null。 */
    val phone: PhoneWords? = null,
    val stations: StationState = StationState(),
    /** Luma を動かしている、この端末。 */
    val device: DeviceState = DeviceState(),
    /** 写真の枠で使っている共有リンクの中身。 */
    val albums: Map<HttpUrl, Feed<Album>> = emptyMap(),
    /** 来客用Wi-Fiのパスワード。保存していなければ空。 */
    val guestPassword: String = "",
) {

    val sun: SunTimes = SunTimes.of(now.toLocalDate(), settings.place.latitude, settings.place.longitude, now.zone)
    val weatherStale get() = weather.isStale(now.toInstant(), DataRepository.WEATHER_STALE)
    val monitorLimit get() = DataRepository.monitorStale(settings.pollSeconds)
    val monitorStale: Boolean get() = Feed(Unit, monitor.updatedAt).isStale(now.toInstant(), monitorLimit)

    fun clockTime(at: Instant): String = at.atZone(now.zone).let { "%d:%02d".format(it.hour, it.minute) }
}

/** 秒の表示や時計合わせに使う。テストでは止めた時計を渡す。 */
/** 見本や配置の画面では true。流れる文字などの、止まらない動きを出さない。 */
val LocalStill = staticCompositionLocalOf { false }

val LocalClock = compositionLocalOf<Clock> { Clock.systemDefaultZone() }

/** 1つの項目を描くときの材料。cell はマス1つの高さ。 */
class ItemScope(val data: BoardData, val item: Item, val look: Look, val tone: Tone, val cell: Dp) {
    /** 遠くから読める最小の文字の大きさ。 */
    val small: Dp get() = cell * 0.27f
    val normal: Dp get() = cell * 0.34f
    val roomy: Boolean get() = item.h >= 2

    /** [Tone.ink] で塗ったところに置く文字の色。 */
    val reverse: Color get() = if (tone.fill.alpha > 0.5f) tone.fill.copy(alpha = 1f) else tone.halo ?: look.ground

    fun option(key: String): String = item.options[key].orEmpty()
}

@Composable
fun Dp.text(): TextUnit = with(LocalDensity.current) { this@text.toSp() }

/**
 * 決まった大きさの文字。入りきらなければ縮める。
 * [fit] に表のほかの行や入れ替わる先の文字を渡すと、その全部が入る大きさにそろえる。[least] は縮める下限。
 */
@Composable
fun ItemScope.Words(
    text: String,
    size: Dp = normal,
    color: Color = tone.ink,
    bold: Boolean = true,
    align: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    fit: List<String> = emptyList(),
    least: Float = 0.5f,
) {
    val max = size.text()
    val style = style(color, bold, align, numbers = false, lineHeight = 1.2f)
    BasicText(
        text, modifier, style = style,
        maxLines = lines, softWrap = lines > 1, overflow = TextOverflow.Ellipsis,
        autoSize = SteadySize(max * least, max, 20, rememberWidest(fit, style)),
    )
}

/** 与えられた場所いっぱいまで大きくする文字。[fit] は、いずれ同じ場所に出る文字。 */
@Composable
fun ItemScope.Big(
    text: String,
    modifier: Modifier = Modifier,
    numbers: Boolean = true,
    color: Color = tone.ink,
    max: Dp = cell * 6,
    align: TextAlign = TextAlign.Start,
    fit: List<String> = emptyList(),
) {
    val top = max.text()
    val style = style(color, bold = true, align, numbers, lineHeight = if (numbers) 0.9f else 1.15f)
    BasicText(
        text, modifier.fillMaxWidth(), style = style,
        maxLines = 1, softWrap = false,
        autoSize = SteadySize(top * 0.03f, top, 160, rememberWidest(fit, style)),
    )
}

/** 枠いっぱいに折り返して出す文。長さに合わせて、全部が入る大きさにする。 */
@Composable
fun ItemScope.Prose(text: String, modifier: Modifier = Modifier, max: Dp = cell * 0.8f) {
    val top = max.text()
    BasicText(
        text, modifier.fillMaxWidth(),
        // 語の途中で折り返すと読みにくいので、文節で折り返せる端末ではそうする。
        style = style(tone.ink, bold = true, TextAlign.Start, numbers = false, lineHeight = 1.4f).copy(lineBreak = LineBreak(LineBreak.Strategy.Balanced, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)),
        overflow = TextOverflow.Ellipsis, autoSize = SteadySize(top * 0.15f, top, 40, 0f),
    )
}

/** 時刻の大きさを決める見本。1けたの時から2けたの時に変わっても、大きさが変わらない。 */
internal const val WIDEST_TIME = "00:00"

/** 秒ごとに進む時刻。順に入れ替えるものがなければ動かさない。 */
@Composable
internal fun rememberSeconds(needed: Boolean): State<Long> {
    val clock = LocalClock.current
    return produceState(clock.instant().epochSecond, clock, needed) {
        while (needed) {
            value = clock.instant().epochSecond
            delay(1000L - clock.millis() % 1000)
        }
    }
}

private fun ItemScope.style(color: Color, bold: Boolean, align: TextAlign, numbers: Boolean, lineHeight: Float) = TextStyle(
    color = color,
    fontFamily = if (numbers) look.numbers else look.words,
    fontWeight = if (bold) (if (numbers) FontWeight.SemiBold else FontWeight.Bold) else FontWeight.Medium,
    textAlign = align,
    lineHeight = lineHeight.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    // 字詰めをすると、となりの数字によって位置が変わる。
    fontFeatureSettings = "'tnum', 'kern' 0",
)

/** 名前を上に、中身を残り全部に置く。1行しかない項目では名前を省く。 */
@Composable
fun ItemScope.Titled(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        if (roomy) Words(title, small, tone.muted, bold = false)
        content()
    }
}

/** 値の代わりに出す短い知らせ。未設定や取得待ちのときに使う。 */
@Composable
fun ItemScope.Notice(title: String, message: String) = Titled(title) {
    Big(message, Modifier.weight(1f).align(Alignment.Start), numbers = false, max = normal)
}
