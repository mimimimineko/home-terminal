package io.github.mimimimineko.luma.ui.item

import androidx.compose.runtime.Composable
import io.github.mimimimineko.luma.data.RainWords
import io.github.mimimimineko.luma.data.TrainOptions
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.ui.theme.Look

class ItemView(val id: String, val label: String, val content: @Composable ItemScope.() -> Unit)

/** 項目ごとに変えられる設定。設定画面の入力欄になる。 */
sealed interface ItemOption {
    val key: String
    val label: String

    data class Text(override val key: String, override val label: String, val hint: String = "") : ItemOption

    /** 設定で登録した監視の値から選ぶ。 */
    data class MetricChoice(override val key: String, override val label: String) : ItemOption

    /** 決まった中から1つ選ぶ。[views] があれば、その見せ方のときだけ意味がある。 */
    data class Choice(
        override val key: String,
        override val label: String,
        val choices: List<Pair<String, String>>,
        val views: Set<String>? = null,
        val default: (Look) -> String,
    ) : ItemOption

    /** この枠に出す路線。 */
    data class Lines(override val key: String, override val label: String) : ItemOption
}

/** 画面に置ける項目の種類。増やすときは1つ作って [ItemKinds.all] に並べる。 */
class ItemKind(
    val id: String,
    val label: String,
    val category: String,
    val w: Int,
    val h: Int,
    val views: List<ItemView>,
    val options: List<ItemOption> = emptyList(),
    /** 「変化があるときだけ」を選んだとき、いま出すべきか。null ならその条件を選べない。 */
    val notable: ((BoardData, Map<String, String>) -> Boolean)? = null,
) {
    fun view(id: String): ItemView = views.firstOrNull { it.id == id } ?: views.first()
}

object ItemKinds {
    val all: List<ItemKind> = listOf(
        ItemKind(
            "clock", "時計", "時間", 6, 4,
            listOf(
                ItemView("digits", "数字") { ClockDigits() },
                ItemView("seconds", "秒まで") { ClockSeconds() },
                ItemView("hands", "針") { ClockHands() },
            ),
        ),
        ItemKind(
            "date", "日付", "時間", 4, 2,
            listOf(ItemView("full", "月日と曜日") { DateFull() }, ItemView("weekday", "曜日だけ") { DateWeekday() }),
        ),
        ItemKind(
            "world", "世界時計", "時間", 3, 2,
            listOf(ItemView("one", "時刻") { WorldClock() }),
            options = listOf(ItemOption.Text("zone", "都市（タイムゾーン）", "Europe/London")),
        ),
        ItemKind(
            "countdown", "カウントダウン", "時間", 3, 2,
            listOf(ItemView("days", "日数") { Countdown() }),
            options = listOf(ItemOption.Text("name", "名前", "旅行"), ItemOption.Text("date", "日付", "2027-05-01")),
        ),
        ItemKind(
            "weather", "いまの天気", "天気", 4, 2,
            listOf(
                ItemView("now", "気温と天気") { WeatherNow() },
                ItemView("detail", "くわしく") { WeatherDetail() },
                ItemView("tomorrow", "明日") { WeatherTomorrow() },
            ),
        ),
        ItemKind(
            "hourly", "時間ごとの天気", "天気", 6, 2,
            listOf(ItemView("table", "一覧") { HourlyTable() }, ItemView("graph", "気温のグラフ") { HourlyGraph() }),
        ),
        ItemKind("weekly", "週間天気", "天気", 5, 4, listOf(ItemView("list", "縦に並べる") { Weekly() }, ItemView("strip", "横に並べる") { WeeklyStrip() })),
        ItemKind(
            "rain", "雨の予報", "天気", 5, 2,
            listOf(ItemView("bars", "棒") { RainBars() }, ItemView("words", "ことば") { RainText() }),
            notable = { d, _ -> !d.weatherStale && d.weather.value?.let { RainWords.expected(it, d.now.toLocalDateTime()) } == true },
        ),
        ItemKind(
            "sun", "日の出と日の入り", "天気", 4, 2,
            listOf(ItemView("arc", "太陽の位置") { SunArc() }, ItemView("list", "時刻") { SunList() }),
        ),
        ItemKind(
            "train", "電車の運行状況", "電車", 5, 2,
            listOf(
                ItemView("board", "一覧") { TrainBoard() },
                ItemView("pages", "一覧を順に送る") { TrainPages() },
                ItemView("one", "1路線ずつ順に") { TrainOne() },
            ),
            options = listOf(
                ItemOption.Lines(TrainOptions.LINES, "出す路線"),
                ItemOption.Choice(TrainOptions.SECONDS, "順に送る間隔", listOf(5, 10, 20, 30, 60).map { "$it" to if (it == 60) "1分" else "${it}秒" }, setOf("pages", "one")) { "10" },
                ItemOption.Choice(TrainOptions.MARK, "路線の目印", LineSign.entries.map { it.id to it.label }) { LineSign.default(it).id },
                ItemOption.Choice(TrainOptions.PAINT, "路線カラーを使うところ", LinePaint.entries.map { it.id to it.label }) { LinePaint.NONE.id },
            ),
            notable = { d, options -> d.trainWords(d.linesFor(options)).any { it.trouble } },
        ),
        ItemKind(
            "phone", "スマホの目覚まし", "時間", 4, 2,
            listOf(ItemView("next", "次のアラーム") { PhoneNext() }),
            notable = { d, _ -> d.phone?.trouble == true },
        ),
        ItemKind(
            "monitor", "監視の状態", "監視", 3, 2,
            listOf(ItemView("words", "ことば") { MonitorWords() }),
            notable = { d, _ -> d.monitor.configured && (d.monitor.alerts.isNotEmpty() || d.monitorStale) },
        ),
        ItemKind(
            "alerts", "アラート一覧", "監視", 5, 3,
            listOf(ItemView("list", "一覧") { AlertList() }),
            notable = { d, _ -> d.monitor.alerts.isNotEmpty() },
        ),
        ItemKind(
            "metric", "監視のグラフ", "監視", 4, 2,
            listOf(
                ItemView("line", "折れ線") { MetricLine() },
                ItemView("number", "数値") { MetricNumber() },
                ItemView("ring", "円") { MetricRing() },
            ),
            options = listOf(ItemOption.MetricChoice("metric", "表示する値")),
        ),
        ItemKind(
            "text", "好きな文字", "文字", 4, 2,
            listOf(ItemView("text", "文字") { FreeText() }),
            options = listOf(ItemOption.Text("text", "文字", "おかえり")),
        ),
    )

    val categories: List<String> = all.map { it.category }.distinct()

    fun of(id: String): ItemKind? = all.firstOrNull { it.id == id }

    fun create(kind: ItemKind, id: String) = Item(id, kind.id, 0, 0, kind.w, kind.h, kind.views.first().id)
}
