package io.github.mimimimineko.luma.ui.item

import androidx.compose.runtime.Composable
import io.github.mimimimineko.luma.data.CountdownPlan
import io.github.mimimimineko.luma.data.FrameOptions
import io.github.mimimimineko.luma.data.PhraseSize
import io.github.mimimimineko.luma.data.RainWords
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.Topic
import io.github.mimimimineko.luma.data.TrainOptions
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.ui.theme.Look

class ItemView(val id: String, val label: String, val content: @Composable ItemScope.() -> Unit)

/** 項目ごとに変えられる設定。設定画面の入力欄になる。[views] があれば、その見せ方のときだけ意味がある。 */
sealed interface ItemOption {
    val key: String
    val label: String
    val views: Set<String>? get() = null

    data class Text(
        override val key: String, override val label: String, val hint: String = "", override val views: Set<String>? = null, val lines: Int = 1,
    ) : ItemOption

    /** 設定で登録した監視の値から選ぶ。 */
    data class MetricChoice(override val key: String, override val label: String) : ItemOption

    /** 決まった中から1つ選ぶ。[free] があれば、ほかの値を文字で入れることもできる。 */
    data class Choice(
        override val key: String,
        override val label: String,
        val choices: List<Pair<String, String>>,
        override val views: Set<String>? = null,
        val free: String? = null,
        val default: (Look) -> String,
    ) : ItemOption

    /** この枠に出す路線。 */
    data class Lines(override val key: String, override val label: String) : ItemOption

    /** 発車標に出す駅と方面。 */
    data class Station(override val key: String, override val label: String) : ItemOption

    /** カウントダウンする日の決め方。 */
    data class Countdown(override val key: String, override val label: String) : ItemOption

    /** 来客に教えるWi-Fi。どの枠でも同じなので、設定のページで入れる。 */
    data class Wifi(override val key: String, override val label: String) : ItemOption

    /** 写真の枠に出すものと、替わり方。 */
    data class Photos(override val key: String, override val label: String) : ItemOption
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
    /** 場面ごとにどう出るかの例。 */
    val examples: List<Example> = emptyList(),
    /** 「変化があるときだけ」が、この項目ではどういうときか。 */
    val notableWhen: String = "",
    /** 「変化があるときだけ」を選んだとき、いま出すべきか。null ならその条件を選べない。 */
    val notable: ((BoardData, Map<String, String>) -> Boolean)? = null,
    /** 写真のように、枠の端まで余白も縁取りもなしで描くなら true。 */
    val bleed: Boolean = false,
) {
    fun view(id: String): ItemView = views.firstOrNull { it.id == id } ?: views.first()
}

private fun choice(key: String, label: String, vararg choices: Pair<String, String>, views: Set<String>? = null) =
    ItemOption.Choice(key, label, choices.toList(), views) { choices.first().first }

private val hours = choice("hours", "時刻の数え方", "24" to "24時間", "12" to "午前・午後")
private val zero = choice("zero", "1けたの時", "no" to "9:05", "yes" to "09:05")

object ItemKinds {
    val all: List<ItemKind> = listOf(
        ItemKind(
            "clock", "時計", "時刻と日付", 6, 4,
            listOf(
                ItemView("digits", "数字") { ClockDigits() },
                ItemView("seconds", "秒まで") { ClockSeconds() },
                ItemView("dated", "日付つき") { ClockWithDate() },
                ItemView("hands", "針") { ClockHands() },
                ItemView("handsseconds", "針（秒針つき）") { ClockHandsSeconds() },
            ),
            options = setOf("digits", "seconds", "dated").let { listOf(hours.copy(views = it), zero.copy(views = it)) },
        ),
        ItemKind(
            "date", "日付", "時刻と日付", 4, 2,
            listOf(
                ItemView("full", "月日と曜日") { DateFull() }, ItemView("monthday", "月日だけ") { DateMonthDay() }, ItemView("weekday", "曜日だけ") { DateWeekday() },
                ItemView("day", "日だけ") { DateDay() }, ItemView("yearfull", "年月日と曜日") { DateYearFull() }, ItemView("year", "年月日") { DateYear() },
                ItemView("yearonly", "年だけ") { DateYearOnly() }, ItemView("leaf", "日めくり") { DateLeaf() }, ItemView("calendar", "カレンダー") { DateCalendar() },
                ItemView("holiday", "次の祝日") { NextHoliday() },
            ),
            options = listOf(
                choice("form", "月日の書き方", "kanji" to "1月5日", "slash" to "1/5", "dot" to "01.05", "english" to "January 5", views = setOf("full", "monthday", "day", "yearfull", "year", "leaf")),
                choice("week", "曜日の書き方", "full" to "金曜日", "short" to "金", "paren" to "（金）", "english" to "Friday", "en3" to "Fri", views = setOf("full", "weekday", "yearfull", "leaf")),
                choice("year", "年の書き方", "ad" to "西暦", "era" to "和暦", views = setOf("yearfull", "year", "yearonly")),
                choice("holiday", "祝日の名前", "no" to "出さない", "yes" to "祝日に添える", views = setOf("full", "monthday", "weekday", "day", "yearfull", "year", "yearonly", "leaf")),
                choice("start", "週の始まり", "sunday" to "日曜", "monday" to "月曜", views = setOf("calendar")),
            ),
            examples = Examples.date,
        ),
        ItemKind(
            "world", "世界時計", "時刻と日付", 3, 2,
            listOf(ItemView("one", "時刻") { WorldClock() }, ItemView("date", "時刻と日付、時差") { WorldDate() }),
            options = listOf(ItemOption.Choice("zone", "都市", CITIES, free = "ほかの都市（例: Europe/Rome）") { "Europe/London" }, hours, zero),
        ),
        ItemKind(
            "countdown", "カウントダウン", "時刻と日付", 3, 2,
            listOf(ItemView("days", "日数") { Countdown() }, ItemView("dated", "日数と日付") { CountdownWithDate() }),
            options = listOf(ItemOption.Text("name", "名前", "旅行"), ItemOption.Countdown("date", "いつまで")),
            examples = Examples.countdown,
            notableWhen = "あと7日以内になったら出します",
            notable = { d, options -> CountdownPlan.read(options)?.days(d.now.toLocalDate())?.let { it in 0..7 } == true },
        ),
        ItemKind(
            "weather", "いまの天気", "天気", 4, 2,
            listOf(
                ItemView("now", "気温と天気") { WeatherNow() },
                ItemView("detail", "くわしく") { WeatherDetail() },
                ItemView("temperature", "気温だけ") { WeatherTemperature() },
                ItemView("sky", "天気だけ") { WeatherSky() },
                ItemView("range", "最高と最低だけ") { WeatherRange() },
                ItemView("air", "湿度・風・紫外線など") { WeatherAir() },
                ItemView("today", "今日の予報") { WeatherToday() },
                ItemView("tomorrow", "明日") { WeatherTomorrow() },
                ItemView("two", "今日と明日") { WeatherTwoDays() },
            ),
            examples = Examples.skies,
        ),
        ItemKind(
            "hourly", "時間ごとの天気", "天気", 6, 2,
            listOf(ItemView("table", "一覧") { HourlyTable() }, ItemView("graph", "気温のグラフ") { HourlyGraph() }, ItemView("chance", "降水確率") { HourlyChance() }),
            options = listOf(ItemOption.Choice("step", "何時間ごとに", listOf("1" to "1時間", "2" to "2時間", "3" to "3時間"), setOf("table", "chance")) { "3" }),
        ),
        ItemKind(
            "weekly", "週間天気", "天気", 5, 4,
            listOf(ItemView("list", "縦に並べる") { Weekly() }, ItemView("strip", "横に並べる") { WeeklyStrip() }, ItemView("weekend", "週末だけ") { Weekend() }),
            options = listOf(choice("from", "始まりの日", "today" to "今日から", "tomorrow" to "明日から", views = setOf("list", "strip"))),
        ),
        ItemKind(
            "rain", "雨の予報", "天気", 5, 2,
            listOf(
                ItemView("bars", "棒") { RainBars() }, ItemView("words", "ことば") { RainText() }, ItemView("umbrella", "傘がいるか") { Umbrella() }, ItemView("chance", "今日の降水確率") { RainChance() },
            ),
            examples = Examples.umbrella,
            notableWhen = "12時間以内に雨か雪が降りそうなときに出します",
            notable = { d, _ -> !d.weatherStale && d.weather.value?.let { RainWords.expected(it, d.now.toLocalDateTime()) } == true },
        ),
        ItemKind(
            "sun", "日の出と日の入り", "天気", 4, 2,
            listOf(
                ItemView("arc", "太陽の位置") { SunArc() }, ItemView("list", "時刻") { SunList() }, ItemView("rise", "日の出だけ") { SunRise() }, ItemView("set", "日の入りだけ") { SunSet() },
                ItemView("next", "次に来るほう") { SunNext() }, ItemView("length", "昼の長さ") { DayLength() },
            ),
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
            examples = Examples.trains,
            notableWhen = "遅れや運休などの知らせがあるときに出します",
            notable = { d, options -> d.trainWords(d.linesFor(options)).any { it.trouble } },
        ),
        ItemKind(
            "station", "駅の発車標", "電車", 6, 3,
            listOf(
                ItemView("platform", "ホームの発車標") { StationPlatform() },
                ItemView("approach", "列車の位置つき") { StationApproach() },
                ItemView("led", "電光掲示板") { StationLed() },
                ItemView("table", "発車時刻の一覧") { StationTable() },
                ItemView("next", "あと何分") { StationNext() },
            ),
            options = listOf(
                ItemOption.Station(StationOptions.STATION, "駅と方面"),
                ItemOption.Text(StationOptions.PLATFORM, "のりばの番号（データにない会社が多いので、手で入れます）", "1", setOf("platform", "approach", "led")),
                ItemOption.Text(StationOptions.TOWARD, "方面のことば（空なら、時刻表の行き先から作ります）", "川崎・横浜方面"),
                ItemOption.Choice(TrainOptions.SECONDS, "両方の方面を順に見せる間隔", listOf(5, 10, 20, 30, 60).map { "$it" to if (it == 60) "1分" else "${it}秒" }) { "10" },
            ),
            examples = Examples.stations,
        ),
        ItemKind(
            "outing", "お出かけ前の確認", "お出かけ", 5, 3,
            listOf(
                ItemView("check", "まとめて") { OutingChecks() }, ItemView("words", "文で") { OutingWords() }, ItemView("clothes", "服装の目安") { Clothes() }, ItemView("uv", "紫外線") { Ultraviolet() },
            ),
            examples = Examples.outing,
        ),
        ItemKind(
            "phone", "スマホの目覚まし", "時刻と日付", 4, 2,
            listOf(ItemView("next", "次のアラーム") { PhoneNext() }, ItemView("link", "つながりだけ") { PhoneLinkOnly() }),
            examples = Examples.phone,
            notableWhen = "スマホとつながらないときに出します",
            notable = { d, _ -> d.phone?.trouble == true },
        ),
        ItemKind(
            "monitor", "監視の状態", "監視", 3, 2,
            listOf(ItemView("words", "ことばと詳しい内容") { MonitorWords() }, ItemView("short", "ことばだけ") { MonitorShort() }),
            examples = Examples.monitor,
            notableWhen = "異常があるときと、確かめられないときに出します",
            notable = { d, _ -> d.monitor.configured && (d.monitor.alerts.isNotEmpty() || d.monitorStale) },
        ),
        ItemKind(
            "alerts", "アラート一覧", "監視", 5, 3,
            listOf(ItemView("list", "一覧") { AlertList() }),
            options = listOf(choice("least", "出すアラート", "all" to "すべて", "critical" to "重大だけ")),
            examples = Examples.monitor,
            notableWhen = "アラートがあるときに出します",
            notable = { d, options -> d.monitor.alerts.any { options["least"] != "critical" || it.severity == Severity.CRITICAL } },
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
            "text", "文字とことば", "ことば", 4, 2,
            listOf(
                ItemView("text", "自分で書く") { FreeText() },
                ItemView("few", "おまかせ・数文字") { Phrase(PhraseSize.FEW) },
                ItemView("one", "おまかせ・ひとこと") { Phrase(PhraseSize.ONE) },
                ItemView("short", "おまかせ・短い文") { Phrase(PhraseSize.SHORT) },
                ItemView("long", "おまかせ・長い文") { Phrase(PhraseSize.LONG) },
            ),
            options = listOf(
                ItemOption.Text("text", "文字（改行もできます）", "おかえり", setOf("text"), lines = 4),
                ItemOption.Choice("topic", "話題", Topic.entries.map { it.id to it.label }, setOf("few", "one", "short")) { Topic.ALL.id },
            ),
            examples = Examples.phrases,
        ),
        ItemKind(
            "wifi", "来客用Wi-Fi", "QRコード", 5, 3,
            listOf(ItemView("named", "QRコードと名前") { WifiCode() }, ItemView("code", "QRコードだけ") { WifiCodeOnly() }),
            options = listOf(
                ItemOption.Wifi("wifi", "共有するWi-Fi"),
                choice("password", "パスワードの文字", "no" to "出さない", "yes" to "出す", views = setOf("named")),
            ),
            examples = Examples.wifi,
        ),
        ItemKind(
            "qr", "好きな文字のQRコード", "QRコード", 5, 3,
            listOf(ItemView("named", "QRコードとことば") { TextCode() }, ItemView("code", "QRコードだけ") { TextCodeOnly() }),
            options = listOf(
                ItemOption.Text("text", "QRコードにする文字（URL、電話番号、メモなど）", "https://example.com", lines = 4),
                ItemOption.Text("title", "添えることば（空なら、QRコードの中身を出します）", "うちのアルバム", setOf("named")),
            ),
        ),
        ItemKind(
            FrameOptions.KIND, "写真と動画", "写真と動画", 5, 4,
            listOf(
                ItemView("fill", "枠いっぱいに") { PhotoFrame(PhotoFit.FILL) },
                ItemView("fit", "全体を見せる") { PhotoFrame(PhotoFit.WHOLE) },
                ItemView("paper", "白いふち") { PhotoFrame(PhotoFit.PAPER) },
            ),
            options = listOf(ItemOption.Photos(FrameOptions.SOURCE, "出すもの")),
            bleed = true,
        ),
    )

    val categories: List<String> = all.map { it.category }.distinct()

    fun of(id: String): ItemKind? = all.firstOrNull { it.id == id }

    fun create(kind: ItemKind, id: String) = Item(id, kind.id, 0, 0, kind.w, kind.h, kind.views.first().id)
}
