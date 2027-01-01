package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.RainWords
import io.github.mimimimineko.luma.data.Outing
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.SoonWords
import io.github.mimimimineko.luma.data.SunTimes
import io.github.mimimimineko.luma.data.Weather
import io.github.mimimimineko.luma.data.YahooRain
import io.github.mimimimineko.luma.data.windName
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private fun Double.degrees() = "${roundToInt()}°"

/** 気温が1けたから2けたになっても、氷点下になっても、大きさを変えないための見本。 */
private val TEMPERATURES = listOf("00°", "-0°")

/** 天気がまだ無い、または古いときの扱いをまとめる。古い値は時刻を添えて薄く出す。 */
@Composable
private fun ItemScope.WithWeather(title: String, content: @Composable ItemScope.(Weather, String) -> Unit) {
    val weather = data.weather.value
        ?: return Notice(title, if (data.weather.error == null) "取得中" else "天気を取得できません")
    if (!data.weatherStale) return content(weather, title)
    val at = data.weather.updatedAt?.let(data::clockTime).orEmpty()
    ItemScope(data, item, look, tone.copy(ink = tone.muted), cell).content(weather, "${at}時点の$title")
}

@Composable
fun ItemScope.WeatherNow() = WithWeather("天気") { w, title ->
    val today = w.day(data.now.toLocalDate())
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        SkyIcon(w.sky, cell * 0.9f)
        Spacer(Modifier.width(cell * 0.16f))
        Big(w.temperature.degrees(), Modifier.weight(0.62f), max = cell * 1.25f, fit = TEMPERATURES)
        Column(Modifier.weight(1.15f)) {
            if (data.weatherStale) Words(title, small)
            Words(w.sky.label, normal)
            if (today != null && !data.weatherStale) Words("最高${today.high.degrees()} 最低${today.low.degrees()}", small, tone.muted, bold = false)
        }
    }
}

@Composable
fun ItemScope.WeatherDetail() = WithWeather("天気") { w, title ->
    val today = w.day(data.now.toLocalDate())
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SkyIcon(w.sky, cell * 1.3f)
            Spacer(Modifier.width(cell * 0.25f))
            Big(w.temperature.degrees(), Modifier.weight(1f), max = cell * 2f, fit = TEMPERATURES)
        }
        Words(if (data.weatherStale) title else "${w.sky.label}、${RainWords.of(w, data.now.toLocalDateTime())}", cell * 0.42f)
        if (today != null) Words("最高${today.high.degrees()} 最低${today.low.degrees()}", normal, tone.muted, bold = false)
        val air = listOfNotNull(w.humidity?.let { "湿度 $it%" }, w.wind?.let { "風 ${it.roundToInt()}m" }).joinToString("、")
        if (item.h >= 4) Words(air, normal, tone.muted, bold = false)
    }
}

@Composable
fun ItemScope.WeatherTomorrow() = WithWeather("天気") { w, _ ->
    val day = w.day(data.now.toLocalDate().plusDays(1)) ?: return@WithWeather Notice("明日", "予報がありません")
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        SkyIcon(day.sky, cell * 0.8f)
        Spacer(Modifier.width(cell * 0.2f))
        Column {
            Words("明日は${day.label}", cell * 0.38f)
            Words("最高${day.high.degrees()} 最低${day.low.degrees()}", small, tone.muted, bold = false)
        }
    }
}

/** 1つの値だけを、名前を添えて大きく。 */
@Composable
private fun ItemScope.Single(name: String, value: String, fit: List<String> = emptyList(), numbers: Boolean = false, max: Dp = cell * 1.3f) =
    Titled(name) { Big(value, Modifier.weight(1f), numbers, max = max, fit = fit) }

@Composable
fun ItemScope.WeatherTemperature() = WithWeather("いまの気温") { w, title -> Single(title, w.temperature.degrees(), TEMPERATURES, numbers = true, max = cell * 3) }

@Composable
fun ItemScope.WeatherSky() = WithWeather("いまの天気") { w, title ->
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        SkyIcon(w.sky, cell * if (roomy) 1.1f else 0.8f)
        Spacer(Modifier.width(cell * 0.2f))
        Column(Modifier.weight(1f)) {
            if (data.weatherStale) Words(title, small)
            Words(w.sky.label, cell * 0.5f)
        }
    }
}

@Composable
fun ItemScope.WeatherRange() = WithWeather("今日の最高と最低") { w, title ->
    val day = w.day(data.now.toLocalDate()) ?: return@WithWeather Notice(title, "予報がありません")
    Single(title, "${day.high.degrees()} / ${day.low.degrees()}", listOf("-0° / -0°", "00° / 00°"))
}

@Composable
private fun ItemScope.DayForecast(w: Weather, name: String, date: java.time.LocalDate, modifier: Modifier = Modifier) {
    val day = w.day(date) ?: return Words("${name}の予報がありません", normal, modifier = modifier)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SkyIcon(day.sky, cell * 0.8f)
        Spacer(Modifier.width(cell * 0.2f))
        Column(Modifier.weight(1f)) {
            Words("${name}は${day.label}", cell * 0.38f)
            Words("最高${day.high.degrees()} 最低${day.low.degrees()}" + if (item.h >= 2) "　雨${day.chance ?: 0}%" else "", small, tone.muted, bold = false)
        }
    }
}

@Composable
fun ItemScope.WeatherToday() = WithWeather("天気") { w, title ->
    Column(Modifier.fillMaxSize(), Arrangement.Center) {
        if (data.weatherStale) Words(title, small)
        DayForecast(w, "今日", data.now.toLocalDate())
    }
}

/** 今日と明日。横長なら左右に、ほかは上下に並べる。 */
@Composable
fun ItemScope.WeatherTwoDays() = WithWeather("天気") { w, title ->
    val today = data.now.toLocalDate()
    Column(Modifier.fillMaxSize()) {
        if (data.weatherStale) Words(title, small)
        if (item.w >= 7 || item.h < 2) Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(cell * 0.3f), Alignment.CenterVertically) {
            DayForecast(w, "今日", today, Modifier.weight(1f))
            DayForecast(w, "明日", today.plusDays(1), Modifier.weight(1f))
        } else if (item.h == 2) Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceEvenly) {
            // 低い枠では、1日を1行に収める。
            for ((name, day) in listOf("今日" to w.day(today), "明日" to w.day(today.plusDays(1)))) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(cell * 0.12f), Alignment.CenterVertically) {
                Words(name, normal)
                if (day == null) Words("予報がありません", normal, tone.muted, bold = false) else {
                    SkyIcon(day.sky, cell * 0.55f)
                    Words("${day.high.degrees()} / ${day.low.degrees()}", normal, align = TextAlign.End, modifier = Modifier.weight(1f), fit = listOf("-00° / -00°"))
                    if (item.w >= 4) Words("雨${day.chance ?: 0}%", small, tone.muted, bold = false, align = TextAlign.End, modifier = Modifier.weight(0.7f), fit = listOf("雨100%"))
                }
            }
        } else Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceEvenly) {
            DayForecast(w, "今日", today)
            DayForecast(w, "明日", today.plusDays(1))
        }
    }
}

/** 湿度、風、紫外線などの値を、枠に入るだけ並べる。 */
@Composable
fun ItemScope.WeatherAir() = WithWeather("空気のようす") { w, title ->
    val today = w.day(data.now.toLocalDate())
    val cells = listOfNotNull(
        w.feels?.let { "体感" to it.degrees() }, w.humidity?.let { "湿度" to "$it%" },
        w.wind?.let { "風" to listOfNotNull(w.windFrom?.let(::windName), "${it.roundToInt()}m").joinToString(" ") },
        today?.uv?.let { "紫外線" to Outing.ultraviolet(w, data.now.toLocalDateTime())!!.short }, today?.chance?.let { "降水確率" to "$it%" },
        today?.rain?.let { "今日の雨量" to "${if (it < 10) (it * 10).roundToInt() / 10.0 else it.roundToInt()}mm" }, w.pressure?.let { "気圧" to "${it.roundToInt()}" },
    )
    val columns = (item.w / 1.9f).toInt().coerceIn(1, 4)
    val rows = (item.h / 1.1f).toInt().coerceAtLeast(1)
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        if (data.weatherStale) Words(title, small)
        for (line in cells.take(columns * rows).chunked(columns)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(cell * 0.15f)) {
            for ((name, value) in line) Column(Modifier.weight(1f)) {
                Words(name, small, tone.muted, bold = false)
                Words(value, cell * 0.42f, fit = cells.map { it.second })
            }
            repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** 時間ごとの天気の、1こまの間隔。 */
private val ItemScope.step: Int get() = option("step").toIntOrNull()?.coerceIn(1, 6) ?: 3

@Composable
fun ItemScope.HourlyTable() = WithWeather("これからの天気") { w, title ->
    val count = (item.w * 0.85f).toInt().coerceIn(2, 8)
    val hours = w.hoursFrom(data.now.toLocalDateTime()).drop(1).filterIndexed { i, _ -> i % step == 0 }.take(count)
    Column(Modifier.fillMaxSize()) {
        if (data.weatherStale) Words(title, small)
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            for (h in hours) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Words("${h.time.hour}時", small, tone.muted, bold = false, fit = listOf("00時"))
                SkyIcon(h.sky, cell * 0.44f)
                Words(h.temperature.degrees(), normal, fit = hours.map { it.temperature.degrees() })
                if (item.h >= 3) Words("${h.chance ?: 0}%", small, tone.muted, bold = false, fit = listOf("100%"))
            }
        }
    }
}

@Composable
fun ItemScope.HourlyGraph() = WithWeather("気温") { w, title ->
    val hours = w.hoursFrom(data.now.toLocalDateTime()).take(13)
    if (hours.size < 2) return@WithWeather Notice(title, "予報がありません")
    val high = hours.maxBy { it.temperature }
    val low = hours.minBy { it.temperature }
    Titled("$title　${high.time.hour}時 ${high.temperature.degrees()}、${low.time.hour}時 ${low.temperature.degrees()}") {
        LineChart(hours.map { it.temperature }, tone.ink, Modifier.weight(1f).fillMaxWidth().padding(vertical = cell * 0.08f))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            hours.filterIndexed { i, _ -> i % 4 == 0 }.forEach { Words("${it.time.hour}時", small * 0.9f, tone.muted, bold = false) }
        }
    }
}

/** これからの降水確率。 */
@Composable
fun ItemScope.HourlyChance() = WithWeather("降水確率") { w, title ->
    val hours = w.hoursFrom(data.now.toLocalDateTime()).filterIndexed { i, _ -> i % step == 0 }.take((item.w * 1.2f).toInt().coerceIn(3, 12))
    Titled(title) {
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(cell * 0.1f), Alignment.Bottom) {
            for (h in hours) Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val chance = h.chance ?: 0
                if (item.h >= 2) Words("$chance%", small * 0.95f, fit = listOf("100%"))
                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) { Box(Modifier.fillMaxWidth(0.7f).fillMaxHeight(0.04f + 0.96f * chance / 100f).background(tone.ink)) }
                Words("${h.time.hour}時", small * 0.9f, tone.muted, bold = false, fit = listOf("00時"))
            }
        }
    }
}

/** 次の土日だけ。 */
@Composable
fun ItemScope.Weekend() = WithWeather("週末の天気") { w, title ->
    val days = w.days.filter { !it.date.isBefore(data.now.toLocalDate()) && it.date.dayOfWeek.value >= 6 }.take(2).sortedBy { it.date }
    if (days.isEmpty()) return@WithWeather Notice(title, "予報がありません")
    Titled(title) {
        for (d in days) Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(cell * 0.15f), Alignment.CenterVertically) {
            Words("${d.date.dayOfMonth}日 ${d.date.shortWeekday()}", normal, modifier = Modifier.weight(1f), fit = listOf("00日 土"))
            SkyIcon(d.sky, cell * if (item.h >= 3) 0.7f else 0.5f)
            Words("${d.high.degrees()} / ${d.low.degrees()}", normal, align = TextAlign.End, modifier = Modifier.weight(1.3f), fit = listOf("-0° / -0°"))
        }
    }
}

/** 明日から見せるか、今日から見せるか。 */
private fun ItemScope.firstDay() = data.now.toLocalDate().plusDays(if (option("from") == "tomorrow") 1 else 0)

@Composable
fun ItemScope.Weekly() = WithWeather("週間天気") { w, title ->
    val rows = (item.h * 1.6f).toInt().coerceIn(1, 7)
    val days = w.days.filter { !it.date.isBefore(firstDay()) }.take(rows)
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        if (data.weatherStale) Words(title, small)
        val temperatures = days.flatMap { listOf(it.high.degrees(), it.low.degrees()) }
        for (d in days) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val name = if (d.date == data.now.toLocalDate()) "今日" else "${d.date.dayOfMonth}日 ${d.date.shortWeekday()}"
            Words(name, normal, modifier = Modifier.weight(1.25f), fit = listOf("00日 水"))
            SkyIcon(d.sky, cell * 0.4f)
            Words("${d.chance ?: 0}%", normal, tone.muted, bold = false, align = TextAlign.End, modifier = Modifier.weight(0.9f), fit = listOf("100%"))
            Words(d.high.degrees(), normal, align = TextAlign.End, modifier = Modifier.weight(0.8f), fit = temperatures)
            Words(d.low.degrees(), normal, tone.muted, bold = false, align = TextAlign.End, modifier = Modifier.weight(0.8f), fit = temperatures)
        }
    }
}

@Composable
fun ItemScope.WeeklyStrip() = WithWeather("週間天気") { w, title ->
    val today = data.now.toLocalDate()
    val days = w.days.filter { !it.date.isBefore(firstDay()) }.take((item.w * 1.2f).toInt().coerceIn(2, 7))
    Column(Modifier.fillMaxSize()) {
        if (data.weatherStale) Words(title, small)
        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            for (d in days) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Words(if (d.date == today) "今日" else "${d.date.dayOfMonth} ${d.date.shortWeekday()}", small, tone.muted, bold = false, fit = listOf("00 水"))
                SkyIcon(d.sky, cell * 0.44f)
                Words(d.high.degrees(), normal, fit = days.map { it.high.degrees() })
                if (roomy) Words(d.low.degrees(), small, tone.muted, bold = false, fit = days.map { it.low.degrees() })
            }
        }
    }
}

@Composable
fun ItemScope.RainText() = WithWeather("雨") { w, title ->
    // Yahoo! の値が使えるあいだは、分の細かさで言える。使ったときは、決まりの出典を添える。
    val soon = SoonWords.of(w.soon, data.now.toLocalDateTime())
    val words = RainWords.of(w, data.now.toLocalDateTime())
    Titled(if (soon == null) title else YahooRain.CREDIT) {
        Big(soon ?: words, Modifier.weight(1f), numbers = false, max = cell * 0.7f)
        if (soon != null && item.h >= 2) Words("そのあと: $words", small, tone.muted, bold = false)
    }
}

@Composable
fun ItemScope.Umbrella() = WithWeather("傘") { w, title ->
    val advice = Outing.umbrella(w, data.now.toLocalDateTime())
    Titled(title) {
        Big(advice.short, Modifier.weight(1f), numbers = false, max = cell * 0.9f)
        if (item.h >= 2) Words(RainWords.of(w, data.now.toLocalDateTime()), small, tone.muted, bold = false)
    }
}

@Composable
fun ItemScope.RainChance() = WithWeather("今日の降水確率") { w, title -> Single(title, w.day(data.now.toLocalDate())?.chance?.let { "$it%" } ?: "不明", listOf("100%")) }

@Composable
fun ItemScope.RainBars() = WithWeather("雨") { w, title ->
    val hours = w.hoursFrom(data.now.toLocalDateTime()).take(12)
    Titled(if (data.weatherStale) title else RainWords.of(w, data.now.toLocalDateTime())) {
        Row(Modifier.weight(1f).fillMaxWidth().padding(top = cell * 0.08f), Arrangement.spacedBy(cell * 0.05f), Alignment.Bottom) {
            for (h in hours) Box(Modifier.weight(1f).fillMaxHeight(), Alignment.BottomCenter) {
                // 5mm で上まで届く。降らない時間も目盛りとして細い線を残す。
                val share = (h.millimeters / 5).coerceIn(0.0, 1.0).toFloat()
                Box(Modifier.fillMaxWidth().fillMaxHeight(if (share > 0f) 0.12f + 0.88f * share else 0.04f).background(tone.ink))
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            hours.filterIndexed { i, _ -> i % 4 == 0 || i == hours.lastIndex }.forEach { Words("${it.time.hour}時", small * 0.9f, tone.muted, bold = false) }
        }
    }
}

@Composable
fun ItemScope.SunList() {
    val (rise, set) = data.sun
    if (rise == null || set == null) return Notice("日の出と日の入り", "今日はありません")
    Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly) {
        for ((name, at) in listOf("日の出" to rise, "日の入り" to set)) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Words(name, normal, tone.muted, bold = false, modifier = Modifier.weight(1f), fit = listOf("日の入り"))
            Words(data.clockTime(at.toInstant()), cell * 0.5f, align = TextAlign.End, modifier = Modifier.weight(1f), fit = listOf(WIDEST_TIME))
        }
    }
}

@Composable
fun ItemScope.SunRise() = SunSingle("日の出") { it.rise }

@Composable
fun ItemScope.SunSet() = SunSingle("日の入り") { it.set }

@Composable
private fun ItemScope.SunSingle(name: String, pick: (SunTimes) -> ZonedDateTime?) =
    Single(name, pick(data.sun)?.let { data.clockTime(it.toInstant()) } ?: "ありません", listOf(WIDEST_TIME))

/** 日の出と日の入りのうち、次に来るほう。 */
@Composable
fun ItemScope.SunNext() {
    val (rise, set) = data.sun
    if (rise == null || set == null) return Notice("日の出と日の入り", "今日はありません")
    val tomorrow = data.now.toLocalDate().plusDays(1)
    val next = when {
        data.now < rise -> "日の出" to rise
        data.now < set -> "日の入り" to set
        else -> "明日の日の出" to SunTimes.of(tomorrow, data.settings.place.latitude, data.settings.place.longitude, data.now.zone).rise
    }
    SunSingle(next.first) { next.second }
}

@Composable
fun ItemScope.DayLength() {
    val (rise, set) = data.sun
    if (rise == null || set == null) return Notice("昼の長さ", "今日はありません")
    Duration.between(rise, set).let { Single("昼の長さ", "${it.toHours()}時間${it.toMinutes() % 60}分", listOf("00時間00分")) }
}

@Composable
fun ItemScope.SunArc() {
    val (rise, set) = data.sun
    if (rise == null || set == null) return Notice("日の出と日の入り", "今日はありません")
    val total = Duration.between(rise, set).toMinutes().toFloat()
    val t = Duration.between(rise, data.now).toMinutes() / total
    Column(Modifier.fillMaxSize()) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val line = 2.dp.toPx()
            val dot = size.height * 0.13f
            val a = size.width * 0.42f
            val b = size.height - dot * 2
            val base = size.height - line
            val box = Rect(center.x - a, base - b, center.x + a, base + b)
            drawArc(tone.muted, 180f, 180f, false, box.topLeft, box.size, style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(line * 3, line * 3))))
            drawLine(tone.ink, Offset(0f, base), Offset(size.width, base), line)
            if (t in 0f..1f) {
                val angle = PI * (1 - t)
                drawCircle(tone.ink, dot, Offset(center.x + a * cos(angle).toFloat(), base - b * sin(angle).toFloat()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = cell * 0.04f), Arrangement.SpaceBetween) {
            Words("日の出 ${data.clockTime(rise.toInstant())}", small, modifier = Modifier.weight(1f), fit = listOf("日の入り $WIDEST_TIME"))
            Words("日の入り ${data.clockTime(set.toInstant())}", small, align = TextAlign.End, modifier = Modifier.weight(1f), fit = listOf("日の入り $WIDEST_TIME"))
        }
    }
}

@Composable
fun LineChart(values: List<Double>, color: Color, modifier: Modifier) = Canvas(modifier) {
    if (values.size < 2) return@Canvas
    val stroke = 3.dp.toPx()
    val low = values.min()
    val range = (values.max() - low).takeIf { it > 0 }
    val path = Path()
    values.forEachIndexed { i, v ->
        val x = stroke + i * (size.width - 2 * stroke) / (values.size - 1)
        val share = if (range == null) 0.5 else (v - low) / range
        val y = size.height - stroke - share.toFloat() * (size.height - 2 * stroke)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** 48x48 の座標で描いた天気の記号。 */
@Composable
fun ItemScope.SkyIcon(sky: Sky, side: Dp) = Canvas(Modifier.size(side).semantics { contentDescription = sky.label }) {
    val k = size.minDimension / 48f
    val stroke = Stroke(3f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun at(x: Float, y: Float) = Offset(x * k, y * k)
    fun DrawScope.sun(cx: Float, cy: Float, r: Float) {
        drawCircle(tone.ink, r * k, at(cx, cy), style = stroke)
        repeat(8) { rotate(it * 45f, at(cx, cy)) { drawLine(tone.ink, at(cx, cy - r * 1.55f), at(cx, cy - r * 2.15f), stroke.width, StrokeCap.Round) } }
    }
    fun DrawScope.cloud(dy: Float) {
        val path = Path().apply {
            moveTo(14 * k, (34 + dy) * k)
            arcTo(Rect(at(6f, 18 + dy), Size(16 * k, 16 * k)), 90f, 170f, false)
            arcTo(Rect(at(14.5f, 8 + dy), Size(23 * k, 23 * k)), 190f, 150f, false)
            arcTo(Rect(at(29f, 16 + dy), Size(18 * k, 18 * k)), 280f, 170f, false)
            close()
        }
        drawPath(path, tone.ink, style = stroke)
    }
    fun DrawScope.drops() = listOf(17f, 26f, 35f).forEach { drawLine(tone.ink, at(it, 35f), at(it - 3, 43f), stroke.width, StrokeCap.Round) }
    when (sky) {
        Sky.SUNNY -> sun(24f, 24f, 9f)
        Sky.PARTLY -> {
            sun(35f, 13f, 5f)
            cloud(8f)
        }
        Sky.CLOUDY -> cloud(3f)
        Sky.FOG -> listOf(14f, 24f, 34f).forEachIndexed { i, y -> drawLine(tone.ink, at(8f + i * 3, y), at(36f + i * 2, y), stroke.width, StrokeCap.Round) }
        Sky.RAIN -> {
            cloud(-6f)
            drops()
        }
        Sky.SNOW -> {
            cloud(-6f)
            listOf(16f, 25f, 34f).forEach { drawCircle(tone.ink, 2.4f * k, at(it, 39f)) }
        }
        Sky.THUNDER -> {
            cloud(-6f)
            val bolt = Path().apply { moveTo(27 * k, 31 * k); lineTo(20 * k, 39 * k); lineTo(27 * k, 39 * k); lineTo(22 * k, 46 * k) }
            drawPath(bolt, tone.ink, style = stroke)
        }
    }
}
