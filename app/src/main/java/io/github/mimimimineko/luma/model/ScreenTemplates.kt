package io.github.mimimimineko.luma.model

import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOptions

/** 画面のひな形の中身。分類ごとに分けてある。足したり並べ替えたりしたら、見本の絵を描き直す（PicturesTest）。 */
internal object ScreenTemplates {
    private const val CLEAR = Item.TONE_CLEAR
    private const val INK = 1
    private const val BLUE = 2
    private const val GREEN = 3
    private const val ORANGE = 4

    private fun item(kind: String, x: Int, y: Int, w: Int, h: Int, view: String = "", tone: Int = 0, options: Map<String, String> = emptyMap(), more: List<Face> = emptyList(), turn: Int = 30) =
        Item("$kind-$x-$y", kind, x, y, w, h, view, tone, options = options, more = more, turnSeconds = turn)

    private fun screen(vararg items: Item, ground: Int = 0, stay: Int = 30, motion: String = Screen.MOTION_AUTO) = Screen("template", items.toList(), ground, stay, motion)

    private fun one(name: String, note: String, group: String, vararg items: Item, ground: Int = 0) = Template(name, note, group, listOf(screen(*items, ground = ground, stay = 60)))

    private val payday = mapOf("name" to "給料日", "repeat" to "month", "day" to "25", "shift" to "before")
    private val newYear = mapOf("name" to "お正月", "repeat" to "year", "date" to "2027-01-01")
    private val holiday = mapOf("holiday" to "yes")
    private val north = mapOf("direction" to "odpt.RailDirection:Northbound")
    private val south = mapOf("direction" to "odpt.RailDirection:Southbound")
    private val weekend = mapOf("name" to "週末", "repeat" to "week", "weekday" to "6")
    private val monthEnd = mapOf("name" to "月末", "repeat" to "month", "day" to "31")
    private val christmas = mapOf("name" to "クリスマス", "repeat" to "year", "date" to "2026-12-25")
    private val twelve = mapOf("hours" to "12")
    private val era = mapOf("year" to "era")
    private val newYork = mapOf("zone" to "America/New_York")
    private val paris = mapOf("zone" to "Europe/Paris")
    private val sydney = mapOf("zone" to "Australia/Sydney")
    private val seoul = mapOf("zone" to "Asia/Seoul")
    private val singapore = mapOf("zone" to "Asia/Singapore")
    private val honolulu = mapOf("zone" to "Pacific/Honolulu")
    private val hello = mapOf("topic" to "hello")
    private val season = mapOf("topic" to "season")
    private val welcome = mapOf("text" to "ようこそ\nゆっくりしていってね")
    private val album = mapOf("text" to "https://example.com", "title" to "うちのアルバム")
    private val shown = mapOf("password" to "yes")
    private val note = mapOf("text" to "ここに伝言を\n書けます")
    private val daily = mapOf("step" to "1")

    /** 何番目の路線や値かの印。置くときに、本人の路線や駅に入れ替えて消す。 */
    const val PLACE = "place"

    /** 本人が使っている駅を順に入れる発車標。 */
    private fun board(place: Int, x: Int, y: Int, w: Int, h: Int, view: String) =
        item("station", x, y, w, h, view, options = mapOf(PLACE to "$place", StationOptions.STATION to StationOptions.write(StationPick.SPARE[place])))

    /** 本人のリストの路線を、上から順に1つずつ入れる運行状況。 */
    private fun status(place: Int, x: Int, y: Int, w: Int, h: Int) =
        item("train", x, y, w, h, "one", options = mapOf(PLACE to "$place", TrainOptions.LINES to TrainOptions.write(listOf(TrainLine.SPARE[place])), TrainOptions.MARK to "both"))

    /** 登録した監視の値を、上から順に1つずつ入れるグラフ。 */
    private fun value(place: Int, x: Int, y: Int, w: Int, h: Int, view: String) = item("metric", x, y, w, h, view, options = mapOf(PLACE to "$place", "metric" to "sample-$place"))

    val all: List<Template> = weather() + byLines() + trains() + outing() + rooms() + living() + calendar() + clocks() + relaxing() + simple() + photos() + guests() + seasons() + monitoring() + turning() + sets()

    private fun weather() = listOf(
        one(
            "天気をまとめて", "いま、時間ごと、週間、雨、日の出まで", "天気",
            item("weather", 0, 0, 5, 4, "detail", BLUE), item("clock", 5, 0, 4, 2, tone = CLEAR), item("date", 9, 0, 3, 2, tone = CLEAR, options = holiday),
            item("hourly", 5, 2, 7, 2, "table"), item("weekly", 7, 4, 5, 4), item("rain", 0, 4, 4, 2, "bars", BLUE), item("rain", 4, 4, 3, 2, "umbrella"),
            item("sun", 0, 6, 4, 2, "arc", GREEN), item("outing", 4, 6, 3, 2, "clothes"),
        ),
        one(
            "天気をくわしく", "湿度、風、紫外線、気圧と、気温や降水確率のグラフ", "天気",
            item("weather", 0, 0, 4, 2, "now"), item("weather", 4, 0, 5, 2, "two"), item("clock", 9, 0, 3, 1, tone = CLEAR), item("date", 9, 1, 3, 1, tone = CLEAR),
            item("weather", 0, 2, 6, 2, "air"), item("hourly", 6, 2, 6, 2, "graph"), item("hourly", 0, 4, 6, 2, "chance", BLUE), item("rain", 6, 4, 6, 2, "bars", BLUE),
            item("weekly", 0, 6, 8, 2, "strip"), item("sun", 8, 6, 4, 2, "list", GREEN),
        ),
        one(
            "いまの天気を大きく", "くわしい天気を画面いっぱいに", "天気",
            item("weather", 0, 0, 8, 8, "detail", tone = BLUE), item("clock", 8, 0, 4, 3, tone = CLEAR), item("rain", 8, 3, 4, 3, "umbrella"), item("weather", 8, 6, 4, 2, "range"),
        ),
        one(
            "今日と明日を並べて", "今日の予報と明日の予報を左右で見比べる", "天気",
            item("weather", 0, 0, 6, 3, "today", tone = BLUE), item("weather", 6, 0, 6, 3, "tomorrow"), item("clock", 0, 3, 5, 2, tone = CLEAR), item("rain", 5, 3, 7, 2, "bars", tone = BLUE),
            item("hourly", 0, 5, 12, 3, "table"),
        ),
        one(
            "1時間ごとの天気", "これからの数時間を細かく", "天気",
            item("clock", 0, 0, 5, 2, tone = CLEAR), item("weather", 5, 0, 7, 2, "two"), item("hourly", 0, 2, 12, 3, "table", options = daily),
            item("hourly", 0, 5, 7, 3, "chance", BLUE, options = daily), item("rain", 7, 5, 5, 3, "umbrella"),
        ),
        one(
            "気温の動きを大きく", "グラフで、暖かい時間と寒い時間を", "天気",
            item("hourly", 0, 0, 12, 5, "graph"), item("clock", 0, 5, 4, 3, tone = CLEAR), item("weather", 4, 5, 4, 3, "temperature", tone = ORANGE), item("outing", 8, 5, 4, 3, "clothes"),
        ),
        one(
            "降水確率を大きく", "何時ごろ降りそうかを棒で", "天気",
            item("hourly", 0, 0, 12, 4, "chance", tone = BLUE, options = daily), item("clock", 0, 4, 5, 2, tone = CLEAR), item("rain", 0, 6, 5, 2, "chance"), item("rain", 5, 4, 7, 4, "umbrella"),
        ),
        one(
            "週間予報を大きく", "1週間の予定を立てるときに", "天気",
            item("weekly", 0, 0, 7, 8), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 1, tone = CLEAR, options = holiday),
            item("weekly", 7, 4, 5, 2, "weekend", GREEN), item("weather", 7, 6, 5, 2, "today"),
        ),
        one(
            "週間予報を横いっぱいに", "上に1週間、下にいまの天気", "天気",
            item("weekly", 0, 0, 12, 3, "strip"), item("clock", 0, 3, 6, 5, tone = CLEAR), item("weather", 6, 3, 6, 5, "detail", tone = BLUE),
        ),
        one(
            "雨の日に", "いつまで降るかをひと目で", "天気",
            item("rain", 0, 0, 7, 3, "words", BLUE), item("rain", 0, 3, 7, 3, "bars"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("rain", 7, 3, 5, 3, "umbrella"),
            item("hourly", 0, 6, 7, 2, "table"), item("weather", 7, 6, 5, 2, "tomorrow"),
        ),
        one(
            "天気をことばで", "数字より文で読みたい人に", "天気",
            item("outing", 0, 0, 7, 5, "words"), item("rain", 0, 5, 7, 3, "words", tone = BLUE), item("clock", 7, 0, 5, 3, tone = CLEAR), item("text", 7, 3, 5, 3, "short"),
            item("weather", 7, 6, 5, 2, "sky"),
        ),
        one(
            "空気のようす", "湿度、風、紫外線を大きく", "天気",
            item("weather", 0, 0, 8, 4, "air"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("outing", 8, 3, 4, 2, "uv", tone = ORANGE), item("hourly", 0, 4, 8, 4, "graph"),
            item("weather", 8, 5, 4, 3, "sky"),
        ),
        one(
            "太陽の動き", "太陽の位置、日の出と日の入り、昼の長さ", "天気",
            item("sun", 0, 0, 8, 5, "arc"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("sun", 8, 3, 4, 2, "next", tone = ORANGE), item("sun", 0, 5, 4, 3, "rise"), item("sun", 4, 5, 4, 3, "set"),
            item("sun", 8, 5, 4, 3, "length", tone = GREEN),
            ground = 4,
        ),
    )

    private fun byLines() = listOf(
        one(
            "1路線用の発車標", "次の電車と、手前の駅のどこまで来ているか", "電車 1〜4路線用",
            board(0, 0, 0, 7, 8, "approach"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 7, 3, 5, 2), item("train", 7, 5, 5, 3),
        ),
        one(
            "2路線用の発車標", "2つの路線を左右に。両方の方面と、手前の駅のどこまで来ているか", "電車 1〜4路線用",
            board(0, 0, 0, 6, 6, "approach"), board(1, 6, 0, 6, 6, "approach"),
            item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "3路線用の発車標", "3つの路線を横に並べて、両方の方面を", "電車 1〜4路線用",
            board(0, 0, 0, 4, 6, "platform"), board(1, 4, 0, 4, 6, "platform"), board(2, 8, 0, 4, 6, "platform"),
            item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "4路線用の発車標", "4つの路線を一度に。方面は順に替わる", "電車 1〜4路線用",
            board(0, 0, 0, 6, 3, "platform"), board(1, 6, 0, 6, 3, "platform"), board(2, 0, 3, 6, 3, "platform"), board(3, 6, 3, 6, 3, "platform"),
            item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "1路線用の電光掲示板", "駅の電光掲示板のように、横いっぱいに", "電車 1〜4路線用",
            board(0, 0, 0, 12, 5, "led"), item("clock", 0, 5, 5, 3, tone = CLEAR), item("train", 5, 5, 4, 3), item("rain", 9, 5, 3, 3, "umbrella", tone = BLUE),
        ),
        one(
            "2路線用の電光掲示板", "2つの路線の電光掲示板を左右に", "電車 1〜4路線用",
            board(0, 0, 0, 6, 6, "led"), board(1, 6, 0, 6, 6, "led"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "3路線用の電光掲示板", "3つの路線の電光掲示板。方面は順に替わる", "電車 1〜4路線用",
            board(0, 0, 0, 6, 4, "led"), board(1, 6, 0, 6, 4, "led"), board(2, 0, 4, 6, 4, "led"), item("clock", 6, 4, 6, 2, tone = CLEAR), item("train", 6, 6, 4, 2),
            item("weather", 10, 6, 2, 2, "range"),
        ),
        one(
            "4路線用の電光掲示板", "4つの路線の電光掲示板を一度に", "電車 1〜4路線用",
            board(0, 0, 0, 6, 3, "led"), board(1, 6, 0, 6, 3, "led"), board(2, 0, 3, 6, 3, "led"), board(3, 6, 3, 6, 3, "led"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2),
            item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "1路線用のあと何分", "次の電車まであと何分かを大きく", "電車 1〜4路線用",
            board(0, 0, 0, 8, 8, "next"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("weather", 8, 3, 4, 2), item("train", 8, 5, 4, 3),
        ),
        one(
            "2路線用のあと何分", "2つの路線の、次の電車までの時間", "電車 1〜4路線用",
            board(0, 0, 0, 6, 6, "next"), board(1, 6, 0, 6, 6, "next"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "3路線用のあと何分", "3つの路線の、次の電車までの時間", "電車 1〜4路線用",
            board(0, 0, 0, 6, 4, "next"), board(1, 6, 0, 6, 4, "next"), board(2, 0, 4, 6, 4, "next"), item("clock", 6, 4, 6, 2, tone = CLEAR), item("train", 6, 6, 4, 2),
            item("weather", 10, 6, 2, 2, "range"),
        ),
        one(
            "4路線用のあと何分", "4つの路線の、次の電車までの時間", "電車 1〜4路線用",
            board(0, 0, 0, 6, 3, "next"), board(1, 6, 0, 6, 3, "next"), board(2, 0, 3, 6, 3, "next"), board(3, 6, 3, 6, 3, "next"), item("clock", 0, 6, 5, 2, tone = CLEAR),
            item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "1路線用の発車時刻", "これから出る電車を、たくさん並べて", "電車 1〜4路線用",
            board(0, 0, 0, 7, 8, "table"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 7, 3, 5, 2), item("train", 7, 5, 5, 3),
        ),
        one(
            "2路線用の発車時刻", "2つの路線の発車時刻を左右に", "電車 1〜4路線用",
            board(0, 0, 0, 6, 6, "table"), board(1, 6, 0, 6, 6, "table"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "3路線用の発車時刻", "3つの路線の発車時刻。方面は順に替わる", "電車 1〜4路線用",
            board(0, 0, 0, 6, 4, "table"), board(1, 6, 0, 6, 4, "table"), board(2, 0, 4, 6, 4, "table"), item("clock", 6, 4, 6, 2, tone = CLEAR), item("train", 6, 6, 4, 2),
            item("weather", 10, 6, 2, 2, "range"),
        ),
        one(
            "4路線用の発車時刻", "4つの路線の発車時刻。方面は順に替わる", "電車 1〜4路線用",
            board(0, 0, 0, 6, 3, "table"), board(1, 6, 0, 6, 3, "table"), board(2, 0, 3, 6, 3, "table"), board(3, 6, 3, 6, 3, "table"), item("clock", 0, 6, 5, 2, tone = CLEAR),
            item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "1路線用の運行状況", "いつもの路線を大きく、天気といっしょに", "電車 1〜4路線用",
            status(0, 0, 0, 7, 5), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 7, 3, 5, 2), item("hourly", 0, 5, 8, 3, "table", options = daily), item("rain", 8, 5, 4, 3, "umbrella", BLUE),
        ),
        one(
            "2路線用の運行状況", "2つの路線を上下に大きく", "電車 1〜4路線用",
            status(0, 0, 0, 7, 4), status(1, 0, 4, 7, 4), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 7, 3, 5, 2), item("rain", 7, 5, 5, 3, "umbrella", BLUE),
        ),
        one(
            "3路線用の運行状況", "3つの路線を横に並べて", "電車 1〜4路線用",
            status(0, 0, 0, 4, 5), status(1, 4, 0, 4, 5), status(2, 8, 0, 4, 5), item("clock", 0, 5, 5, 3, tone = CLEAR), item("weather", 5, 5, 4, 3), item("rain", 9, 5, 3, 3, "umbrella", BLUE),
        ),
        one(
            "4路線用の運行状況", "4つの路線を同じ大きさで", "電車 1〜4路線用",
            status(0, 0, 0, 6, 3), status(1, 6, 0, 6, 3), status(2, 0, 3, 6, 3), status(3, 6, 3, 6, 3),
            item("clock", 0, 6, 5, 2, tone = CLEAR), item("weather", 5, 6, 4, 2), item("rain", 9, 6, 3, 2, "umbrella", BLUE),
        ),
    )

    private fun trains() = listOf(
        one(
            "ホームの発車標を大きく", "駅のホームのように、画面の横いっぱいに", "電車",
            item("station", 0, 0, 12, 5, "platform"), item("clock", 0, 5, 5, 3, tone = CLEAR), item("train", 5, 5, 4, 3), item("rain", 9, 5, 3, 3, "umbrella", BLUE),
        ),
        one(
            "上りと下りを並べて", "1つの駅の両方の方面を、左右で見比べる。初めは大森駅", "電車",
            item("station", 0, 0, 6, 6, "table", options = north), item("station", 6, 0, 6, 6, "table", options = south),
            item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
        ),
        one(
            "あと何分で出るか", "次の電車までの時間と、傘、服装", "電車",
            item("station", 0, 0, 8, 5, "next"), item("clock", 8, 0, 4, 2, tone = CLEAR), item("rain", 8, 2, 4, 3, "umbrella", BLUE),
            item("train", 0, 5, 5, 3), item("hourly", 5, 5, 7, 3, "table", options = daily),
        ),
        one(
            "電車をしっかり", "いくつもの路線の運行状況と、くわしい内容", "電車",
            item("train", 0, 0, 6, 5, "pages"), item("train", 6, 3, 6, 5, "one"), item("clock", 6, 0, 6, 3, tone = CLEAR), item("date", 0, 5, 6, 1, tone = CLEAR), item("weather", 0, 6, 6, 2, "two"),
        ),
        one(
            "たくさんの路線の一覧", "5つ以上の路線を使う家に", "電車",
            item("train", 0, 0, 8, 8, "board"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("date", 8, 3, 4, 2, tone = CLEAR), item("weather", 8, 5, 4, 3),
        ),
        one(
            "発車標と週間天気", "駅の発車標と、1週間の予報", "電車",
            item("station", 0, 0, 7, 5, "platform"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 7, 3, 5, 2), item("weekly", 0, 5, 12, 3, "strip"),
        ),
        one(
            "発車標とカレンダー", "駅の発車標と、月のカレンダー", "電車",
            item("station", 0, 0, 7, 8, "approach"), item("date", 7, 0, 5, 5, "calendar"), item("clock", 7, 5, 5, 3, tone = CLEAR),
        ),
        one(
            "時計と電車だけ", "時刻を大きく、下に次の電車", "電車",
            item("clock", 0, 0, 12, 5, tone = CLEAR), item("station", 0, 5, 7, 3, "platform"), item("train", 7, 5, 5, 3),
        ),
    )

    private fun outing() = listOf(
        one(
            "お出かけ前の確認", "傘、服装、気温、電車、紫外線をまとめて", "お出かけ",
            item("clock", 0, 0, 6, 3, tone = CLEAR), item("date", 0, 3, 6, 1, tone = CLEAR, options = holiday), item("outing", 6, 0, 6, 4, "check", BLUE),
            item("train", 0, 4, 6, 2), item("rain", 6, 4, 6, 2, "bars"), item("hourly", 0, 6, 8, 2, "table", options = mapOf("step" to "2")), item("weather", 8, 6, 4, 2, "range"),
        ),
        one(
            "通勤・通学", "時刻と電車を大きく", "お出かけ",
            item("clock", 0, 0, 7, 4, tone = CLEAR), item("weather", 7, 0, 5, 2), item("rain", 7, 2, 5, 2, "umbrella", BLUE),
            item("train", 0, 4, 7, 4), item("outing", 7, 4, 5, 4, "words"),
        ),
        one(
            "傘と服装", "迷うところだけを大きく", "お出かけ",
            item("rain", 0, 0, 6, 5, "umbrella", tone = BLUE), item("outing", 6, 0, 6, 5, "clothes"), item("clock", 0, 5, 6, 3, tone = CLEAR), item("weather", 6, 5, 6, 3, "today"),
        ),
        one(
            "子どもの登校前", "針の時計と、傘、服装", "お出かけ",
            item("clock", 0, 0, 5, 5, "hands", tone = CLEAR), item("date", 0, 5, 5, 1, tone = CLEAR), item("rain", 5, 0, 7, 3, "umbrella", tone = BLUE), item("outing", 5, 3, 7, 3, "clothes"),
            item("weather", 0, 6, 6, 2), item("text", 6, 6, 6, 2, "one"),
        ),
        one(
            "自転車と徒歩に", "雨、風、紫外線、日の入り", "お出かけ",
            item("rain", 0, 0, 7, 3, "words", tone = BLUE), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 0, 3, 7, 3, "air"), item("outing", 7, 3, 5, 3, "uv", tone = ORANGE),
            item("hourly", 0, 6, 8, 2, "table"), item("sun", 8, 6, 4, 2, "next"),
        ),
        one(
            "帰りの時間に", "これからの雨と電車、明日の天気", "お出かけ",
            item("clock", 0, 0, 6, 3, tone = CLEAR), item("rain", 6, 0, 6, 3, "words", tone = BLUE), item("train", 0, 3, 6, 3), item("hourly", 6, 3, 6, 3, "table", options = daily),
            item("weather", 0, 6, 6, 2, "tomorrow"), item("phone", 6, 6, 6, 2),
        ),
        one(
            "週末のお出かけ", "週末の天気、服装、紫外線", "お出かけ",
            item("weekly", 0, 0, 6, 4, "weekend", GREEN), item("clock", 6, 0, 6, 3, tone = CLEAR), item("date", 6, 3, 6, 1, tone = CLEAR), item("outing", 0, 4, 4, 2, "clothes"),
            item("outing", 4, 4, 4, 2, "uv", ORANGE), item("sun", 8, 4, 4, 2, "length"), item("weekly", 0, 6, 8, 2, "strip"), item("date", 8, 6, 4, 2, "holiday"),
        ),
    )

    private fun rooms() = listOf(
        one(
            "玄関", "出かける直前に、傘と服装と電車", "部屋ごとに",
            item("outing", 0, 0, 7, 5, "check", tone = BLUE), item("clock", 7, 0, 5, 3, tone = CLEAR), item("rain", 7, 3, 5, 2, "umbrella"), item("train", 0, 5, 7, 3),
            item("weather", 7, 5, 5, 3, "range"),
        ),
        one(
            "リビング", "天気、カレンダー、ことばをゆったり", "部屋ごとに",
            item("clock", 0, 0, 7, 4, tone = CLEAR), item("date", 7, 0, 5, 4, "calendar"), item("weather", 0, 4, 7, 4, "detail", tone = BLUE), item("text", 7, 4, 5, 2, "one"),
            item("rain", 7, 6, 5, 2, "umbrella"),
        ),
        one(
            "キッチン", "秒まで出る時計と、買い物の前の天気", "部屋ごとに",
            item("clock", 0, 0, 12, 4, "seconds", tone = CLEAR), item("weather", 0, 4, 4, 4), item("hourly", 4, 4, 8, 2, "table"), item("text", 4, 6, 4, 2, "one"),
            item("rain", 8, 6, 4, 2, "umbrella", tone = BLUE),
        ),
        one(
            "寝室", "暗めの背景に、時計と明日のことだけ", "部屋ごとに",
            item("clock", 0, 0, 12, 5, tone = CLEAR), item("phone", 0, 5, 5, 3, tone = CLEAR), item("weather", 5, 5, 7, 3, "tomorrow", tone = CLEAR),
            ground = 5,
        ),
        one(
            "枕もと", "起きる時刻と、目覚ましの確認", "部屋ごとに",
            item("clock", 0, 0, 8, 5, "dated", tone = CLEAR), item("phone", 8, 0, 4, 5), item("weather", 0, 5, 6, 3, "today"), item("sun", 6, 5, 6, 3, "rise"),
            ground = 5,
        ),
        one(
            "書斎と仕事部屋", "時計、カレンダー、世界の時刻、監視", "部屋ごとに",
            item("clock", 0, 0, 6, 3, tone = CLEAR), item("date", 0, 3, 6, 1, tone = CLEAR), item("date", 6, 0, 6, 4, "calendar"), item("world", 0, 4, 3, 2, "date"),
            item("world", 3, 4, 3, 2, "date", options = newYork), item("monitor", 6, 4, 3, 2, "short", tone = INK), item("weather", 9, 4, 3, 2, "sky"), item("metric", 0, 6, 6, 2),
            item("hourly", 6, 6, 6, 2, "table"),
        ),
        one(
            "子ども部屋", "針の時計、日めくり、天気のしるし", "部屋ごとに",
            item("clock", 0, 0, 6, 6, "hands", tone = CLEAR), item("date", 6, 0, 6, 5, "leaf", options = holiday), item("weather", 6, 5, 6, 3, "sky", tone = BLUE),
            item("text", 0, 6, 6, 2, "few", tone = ORANGE),
        ),
        one(
            "洗面所", "朝の支度に、秒の時計と服装", "部屋ごとに",
            item("clock", 0, 0, 12, 3, "seconds", tone = CLEAR), item("outing", 0, 3, 6, 5, "clothes"), item("weather", 6, 3, 6, 3), item("rain", 6, 6, 6, 2, "umbrella", tone = BLUE),
        ),
    )

    private fun living() = listOf(
        one(
            "くらしと監視を1枚に", "天気、監視、雨、日の出を1枚に", "くらし",
            item("clock", 0, 0, 4, 2, tone = CLEAR), item("date", 4, 0, 3, 2, tone = CLEAR), item("weather", 7, 0, 5, 2), item("hourly", 0, 2, 5, 2, "table"),
            item("weekly", 8, 2, 4, 4), item("alerts", 5, 2, 3, 4), item("rain", 0, 4, 5, 2, "bars", BLUE), item("monitor", 0, 6, 3, 2), item("metric", 3, 6, 5, 2), item("sun", 8, 6, 4, 2, "arc", GREEN),
        ),
        one(
            "くらしの情報", "天気、電車、カレンダー、給料日", "くらし",
            item("clock", 0, 0, 5, 2, tone = CLEAR), item("weather", 5, 0, 4, 2), item("rain", 9, 0, 3, 2, "umbrella", BLUE), item("date", 0, 2, 4, 4, "calendar"),
            item("hourly", 4, 2, 8, 2, "table", options = mapOf("step" to "2")), item("train", 4, 4, 5, 2), item("countdown", 9, 4, 3, 2, "dated", ORANGE, payday),
            item("weekly", 0, 6, 7, 2, "strip"), item("text", 7, 6, 5, 2, "one"),
        ),
        one(
            "小さな枠をたくさん", "近くで見るタブレットに", "くらし",
            item("clock", 0, 0, 3, 1, tone = CLEAR), item("date", 3, 0, 4, 1, tone = CLEAR), item("world", 7, 0, 5, 1, tone = CLEAR),
            item("weather", 0, 1, 4, 2), item("weather", 4, 1, 4, 2, "air"), item("outing", 8, 1, 4, 3, "check", BLUE),
            item("hourly", 0, 3, 8, 2, "table", options = mapOf("step" to "2")), item("train", 8, 4, 4, 2), item("weekly", 0, 5, 5, 3), item("rain", 5, 5, 3, 2, "bars", BLUE),
            item("sun", 5, 7, 3, 1, "next"), item("monitor", 8, 6, 2, 2), item("countdown", 10, 6, 2, 2, options = payday),
        ),
        one(
            "洗濯の日に", "いつまで干せるかを、雨と湿度と日の入りから", "くらし",
            item("rain", 0, 0, 7, 3, "words", tone = BLUE), item("clock", 7, 0, 5, 3, tone = CLEAR), item("hourly", 0, 3, 12, 3, "chance", options = daily), item("weather", 0, 6, 8, 2, "air"),
            item("sun", 8, 6, 4, 2, "set", tone = ORANGE),
        ),
        one(
            "家族への伝言", "自分で書いた文字を大きく。文字はあとで直せる", "くらし",
            item("text", 0, 0, 12, 5, "text", ORANGE, note), item("clock", 0, 5, 5, 3, tone = CLEAR), item("weather", 5, 5, 4, 3), item("rain", 9, 5, 3, 3, "umbrella"),
        ),
        one(
            "伝言とカレンダー", "書いた文字と、月のカレンダー", "くらし",
            item("text", 0, 0, 7, 4, "text", ORANGE, note), item("date", 7, 0, 5, 5, "calendar"), item("clock", 0, 4, 7, 4, tone = CLEAR), item("weather", 7, 5, 5, 3),
        ),
        one(
            "買い物と家事", "今日の残りの天気と、明日、週末", "くらし",
            item("clock", 0, 0, 6, 3, tone = CLEAR), item("weather", 6, 0, 6, 3, "two"), item("hourly", 0, 3, 12, 2, "table"), item("rain", 0, 5, 6, 3, "bars", tone = BLUE),
            item("weekly", 6, 5, 6, 3, "weekend", tone = GREEN),
        ),
    )

    private fun calendar() = listOf(
        one(
            "カレンダー", "月のカレンダーと、次の祝日、数えたい日", "カレンダー",
            item("date", 0, 0, 7, 8, "calendar"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 2, "holiday", GREEN),
            item("countdown", 7, 5, 3, 3, "dated", ORANGE, payday), item("weather", 10, 5, 2, 3, "range"),
        ),
        one(
            "カレンダーと週間天気", "今月と、この1週間の天気を並べて", "カレンダー",
            item("date", 0, 0, 6, 6, "calendar"), item("weekly", 6, 0, 6, 6, "list"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("weather", 5, 6, 4, 2),
            item("rain", 9, 6, 3, 2, "umbrella", tone = BLUE),
        ),
        one(
            "あと何日", "給料日、週末、月末、お正月を数える", "カレンダー",
            item("countdown", 0, 0, 6, 3, "dated", tone = ORANGE, options = payday), item("countdown", 6, 0, 6, 3, "dated", tone = GREEN, options = weekend),
            item("countdown", 0, 3, 6, 3, "dated", options = monthEnd), item("countdown", 6, 3, 6, 3, "dated", tone = BLUE, options = newYear), item("clock", 0, 6, 5, 2, tone = CLEAR),
            item("date", 5, 6, 7, 2, tone = CLEAR, options = holiday),
        ),
        one(
            "次の祝日まで", "祝日と週末を楽しみに", "カレンダー",
            item("date", 0, 0, 7, 4, "holiday", tone = GREEN), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weekly", 7, 3, 5, 5, "weekend"), item("date", 0, 4, 7, 4, "calendar"),
        ),
        one(
            "今日の日付をたしかめる", "書類に日付を書くときに。西暦と和暦", "カレンダー",
            item("date", 0, 0, 5, 8, "leaf", options = holiday), item("date", 5, 0, 7, 2, "year"), item("date", 5, 2, 7, 2, "year", options = era), item("clock", 5, 4, 7, 4, tone = CLEAR),
        ),
        one(
            "日めくり", "日めくりカレンダーのように", "カレンダー",
            item("date", 0, 0, 5, 8, "leaf", options = holiday), item("clock", 5, 0, 7, 4, tone = CLEAR), item("text", 5, 4, 7, 2, "one", CLEAR), item("weather", 5, 6, 7, 2, "two"),
        ),
        one(
            "日めくりと週間天気", "日めくりを大きく、下に1週間", "カレンダー",
            item("date", 0, 0, 5, 5, "leaf", options = holiday), item("clock", 5, 0, 7, 3, tone = CLEAR), item("text", 5, 3, 7, 2, "one", tone = CLEAR), item("weekly", 0, 5, 12, 3, "strip"),
        ),
    )

    private fun clocks() = listOf(
        one(
            "時計を大きく", "遠くからでも時刻が読める", "時計",
            item("clock", 0, 0, 12, 5, tone = CLEAR), item("date", 0, 5, 5, 3, tone = CLEAR, options = holiday), item("weather", 5, 5, 4, 3), item("rain", 9, 5, 3, 3, "umbrella"),
        ),
        one("時計だけ", "時刻と日付だけ", "時計", item("clock", 0, 0, 12, 6, tone = CLEAR), item("date", 3, 6, 6, 2, tone = CLEAR), ground = 5),
        one(
            "秒まで出る時計", "秒を合わせたいときに", "時計",
            item("clock", 0, 0, 12, 5, "seconds", tone = CLEAR), item("date", 0, 5, 6, 3, tone = CLEAR, options = holiday), item("weather", 6, 5, 6, 3),
        ),
        one(
            "針の時計", "壁の時計のように", "時計",
            item("clock", 0, 0, 8, 8, "hands", tone = CLEAR), item("date", 8, 0, 4, 3, tone = CLEAR), item("weather", 8, 3, 4, 2), item("sun", 8, 5, 4, 3, "next"),
        ),
        one(
            "針の時計と数字の時計", "秒針つきの針と、数字を並べて", "時計",
            item("clock", 0, 0, 6, 8, "handsseconds", tone = CLEAR), item("clock", 6, 0, 6, 4, tone = CLEAR), item("date", 6, 4, 6, 1, tone = CLEAR), item("weather", 6, 5, 6, 3, "two"),
        ),
        one(
            "午前・午後の時計", "12時間で読む、大きな時計", "時計",
            item("clock", 0, 0, 12, 5, tone = CLEAR, options = twelve), item("date", 0, 5, 7, 3, "full", tone = CLEAR), item("weather", 7, 5, 5, 3),
        ),
        one(
            "世界の4都市", "東京の時刻と、世界の4つの都市", "時計",
            item("clock", 0, 0, 8, 4, tone = CLEAR), item("date", 8, 0, 4, 4, "full", tone = CLEAR), item("world", 0, 4, 6, 2, "date"), item("world", 6, 4, 6, 2, "date", options = newYork),
            item("world", 0, 6, 6, 2, "date", options = paris), item("world", 6, 6, 6, 2, "date", options = sydney),
        ),
        one(
            "アジアとハワイの時刻", "旅行や、離れて暮らす家族に", "時計",
            item("clock", 0, 0, 7, 3, tone = CLEAR), item("weather", 7, 0, 5, 3), item("world", 0, 3, 4, 5, "date", options = seoul), item("world", 4, 3, 4, 5, "date", options = singapore),
            item("world", 8, 3, 4, 5, "date", options = honolulu),
        ),
    )

    private fun relaxing() = listOf(
        Template("背景を見せる", "景色がよく見える、すっきりした並び", "くつろぎ", listOf(screen(*Defaults.scenic.toTypedArray(), stay = 60))),
        one(
            "時計とことば", "季節や天気で変わることばを添えて", "くつろぎ",
            item("clock", 0, 0, 8, 4, tone = CLEAR), item("date", 0, 4, 6, 1, tone = CLEAR, options = holiday), item("text", 0, 5, 8, 3, "short", CLEAR), item("weather", 9, 0, 3, 2, tone = CLEAR, view = "range"),
        ),
        one(
            "ことばを大きく", "長めの文を、時刻といっしょに", "くつろぎ",
            item("text", 0, 0, 12, 5, "long"), item("clock", 0, 5, 6, 3, tone = CLEAR), item("date", 6, 5, 6, 1, tone = CLEAR), item("weather", 6, 6, 6, 2),
        ),
        one(
            "ことばだけ", "季節や時間に合う文を、画面いっぱいに", "くつろぎ",
            item("text", 0, 0, 12, 6, "long", tone = CLEAR), item("clock", 0, 6, 4, 2, tone = CLEAR), item("date", 7, 6, 5, 2, tone = CLEAR),
            ground = 5,
        ),
        one(
            "朝のひとこと", "あいさつと、今日の空", "くつろぎ",
            item("text", 0, 0, 12, 3, "one", CLEAR, hello), item("clock", 0, 3, 7, 4, tone = CLEAR), item("date", 0, 7, 7, 1, tone = CLEAR), item("weather", 7, 3, 5, 3, "today"),
            item("rain", 7, 6, 5, 2, "umbrella", tone = BLUE),
            ground = 1,
        ),
        one(
            "夕暮れ", "日の入りと、明日の天気", "くつろぎ",
            item("sun", 0, 0, 7, 4, "arc", tone = CLEAR), item("clock", 7, 0, 5, 3, tone = CLEAR), item("text", 0, 4, 7, 2, "one", tone = CLEAR), item("sun", 7, 3, 5, 3, "set", tone = ORANGE),
            item("weather", 0, 6, 7, 2, "tomorrow"), item("phone", 7, 6, 5, 2),
            ground = 3,
        ),
        one(
            "隅に小さく", "景色や柄を広く見せて、時計と天気は下に", "くつろぎ",
            item("clock", 0, 6, 5, 2, tone = CLEAR), item("date", 5, 6, 4, 2, tone = CLEAR), item("weather", 9, 6, 3, 2, "temperature", tone = CLEAR),
        ),
        one(
            "おやすみ前", "明日の天気と目覚ましだけ", "くつろぎ",
            item("clock", 0, 0, 12, 4, tone = CLEAR), item("text", 0, 4, 7, 2, "one", CLEAR), item("weather", 0, 6, 6, 2, "tomorrow", CLEAR), item("phone", 7, 6, 5, 2, tone = CLEAR), item("sun", 7, 4, 5, 2, "next", CLEAR),
            ground = 5,
        ),
    )

    private fun simple() = listOf(
        one(
            "時計と天気", "2つだけを左右に", "すっきり",
            item("clock", 0, 0, 7, 8, "dated", tone = CLEAR), item("weather", 7, 0, 5, 8, "detail", tone = BLUE),
        ),
        one(
            "上下に2つ", "上に時計、下に時間ごとの天気", "すっきり",
            item("clock", 0, 0, 12, 5, tone = CLEAR), item("hourly", 0, 5, 12, 3, "table"),
        ),
        one(
            "左に大きく、右に3つ", "時計を主役に、天気、雨、電車", "すっきり",
            item("clock", 0, 0, 7, 7, tone = CLEAR), item("date", 0, 7, 7, 1, tone = CLEAR), item("weather", 7, 0, 5, 3), item("rain", 7, 3, 5, 2, "umbrella", tone = BLUE),
            item("train", 7, 5, 5, 3),
        ),
        one(
            "右に大きく、左に3つ", "1週間の天気を主役に", "すっきり",
            item("clock", 0, 0, 5, 3, tone = CLEAR), item("weather", 0, 3, 5, 3), item("rain", 0, 6, 5, 2, "umbrella", tone = BLUE), item("weekly", 5, 0, 7, 8, "list"),
        ),
        one(
            "同じ大きさで4つ", "時計、天気、電車、雨", "すっきり",
            item("clock", 0, 0, 6, 4, tone = CLEAR), item("weather", 6, 0, 6, 4, tone = BLUE), item("train", 0, 4, 6, 4), item("rain", 6, 4, 6, 4, "umbrella", tone = GREEN),
        ),
        one(
            "同じ大きさで6つ", "項目を入れ替える土台にも", "すっきり",
            item("clock", 0, 0, 4, 4, tone = CLEAR), item("weather", 4, 0, 4, 4, "today", tone = BLUE), item("date", 8, 0, 4, 4, "calendar"), item("train", 0, 4, 4, 4),
            item("rain", 4, 4, 4, 4, "umbrella", tone = ORANGE), item("sun", 8, 4, 4, 4, "arc", tone = GREEN),
        ),
        one(
            "縦に3つ", "3つの柱に分けて", "すっきり",
            item("clock", 0, 0, 4, 3, tone = CLEAR), item("date", 0, 3, 4, 5, "leaf"), item("weekly", 4, 0, 4, 8, "list"), item("weather", 8, 0, 4, 4, "now", tone = BLUE), item("train", 8, 4, 4, 4),
        ),
        one(
            "横に3段", "時計、時間ごと、週間を段に分けて", "すっきり",
            item("clock", 0, 0, 6, 3, tone = CLEAR), item("weather", 6, 0, 6, 3, "now"), item("hourly", 0, 3, 12, 2, "table", tone = BLUE), item("weekly", 0, 5, 12, 3, "strip"),
        ),
    )

    private fun photos() = listOf(
        one("写真だけ", "画面いっぱいのフォトフレーム", "写真と動画", item("photo", 0, 0, 12, 8, "fill")),
        one(
            "写真と時計", "大きな写真の横に、時刻と日付と天気", "写真と動画",
            item("photo", 0, 0, 8, 8, "fill"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("date", 8, 3, 4, 2, tone = CLEAR), item("weather", 8, 5, 4, 3, tone = BLUE),
        ),
        one(
            "写真と今日の情報", "写真の下に、天気と運行状況と傘", "写真と動画",
            item("photo", 0, 0, 8, 5, "fill"), item("clock", 8, 0, 4, 2, tone = CLEAR), item("weather", 8, 2, 4, 3, "detail", BLUE), item("hourly", 0, 5, 8, 3, "table"), item("rain", 8, 5, 4, 3, "umbrella", ORANGE),
        ),
        one(
            "写真と電車", "出かける前に、写真の横で次の電車", "写真と動画",
            item("photo", 0, 0, 6, 5, "fill"), item("station", 6, 0, 6, 5, "platform"), item("clock", 0, 5, 5, 3, tone = CLEAR), item("train", 5, 5, 7, 3),
        ),
        one(
            "白いふちの写真", "写真を飾るように。暦とことばを添えて", "写真と動画",
            item("photo", 0, 0, 7, 8, "paper", CLEAR), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 2, tone = CLEAR), item("text", 7, 5, 5, 3, "short", options = season),
            ground = 1,
        ),
        one(
            "写真を2つ", "別々の写真や動画を並べて", "写真と動画",
            item("photo", 0, 0, 6, 5, "fill"), item("photo", 6, 0, 6, 5, "fill"), item("clock", 0, 5, 5, 3, tone = CLEAR), item("date", 5, 5, 3, 3, tone = CLEAR), item("weather", 8, 5, 4, 3),
        ),
        one(
            "家族の写真と予定", "写真、カレンダー、今日のメモ", "写真と動画",
            item("photo", 0, 0, 7, 5, "fill"), item("date", 7, 0, 5, 5, "calendar"), item("clock", 0, 5, 5, 3, tone = CLEAR), item("text", 5, 5, 7, 3, "text", ORANGE, note),
        ),
    )

    private fun guests() = listOf(
        one(
            "来客用Wi-Fi", "読み取るだけでつながるQRコードを大きく。名前は設定で一度決めるだけ", "来客",
            item("wifi", 0, 0, 7, 8, "named", options = shown), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 2, tone = CLEAR), item("weather", 7, 5, 5, 3),
        ),
        one(
            "ようこそ", "あいさつと、来客用Wi-Fi", "来客",
            item("text", 0, 0, 12, 3, "text", CLEAR, welcome), item("wifi", 0, 3, 6, 5, "named", options = shown), item("clock", 6, 3, 6, 3, tone = CLEAR), item("weather", 6, 6, 6, 2),
            ground = 1,
        ),
        one(
            "Wi-Fiと帰りの電車", "お客さんの帰りに。つなぐ、次の電車、雨", "来客",
            item("wifi", 0, 0, 5, 5, "named"), item("station", 5, 0, 7, 5, "platform"), item("clock", 0, 5, 5, 3, tone = CLEAR), item("rain", 5, 5, 4, 3, "umbrella", BLUE), item("weather", 9, 5, 3, 3, "range"),
        ),
        one(
            "QRコードを2つ", "Wi-Fiと、アルバムや連絡先など好きなもの", "来客",
            item("wifi", 0, 0, 6, 5, "named"), item("qr", 6, 0, 6, 5, "named", options = album), item("clock", 0, 5, 6, 3, tone = CLEAR), item("text", 6, 5, 6, 3, "text", CLEAR, welcome),
        ),
        one(
            "QRコードと伝言", "スマホで開いてほしいページと、書いた文字", "来客",
            item("qr", 0, 0, 5, 8, "named", options = album), item("text", 5, 0, 7, 5, "text", ORANGE, note), item("clock", 5, 5, 7, 3, tone = CLEAR),
        ),
        one(
            "くらしにWi-Fiを添えて", "いつもの情報の隅に、来客用のQRコード", "来客",
            item("clock", 0, 0, 7, 4, tone = CLEAR), item("weather", 7, 0, 5, 4, "detail", BLUE), item("hourly", 0, 4, 8, 2, "table"), item("train", 0, 6, 8, 2), item("wifi", 8, 4, 4, 4, "code"),
        ),
    )

    private fun seasons() = listOf(
        one(
            "暑い日に", "気温、紫外線、湿度を目立たせて", "季節と行事",
            item("weather", 0, 0, 6, 4, "temperature", tone = ORANGE), item("clock", 6, 0, 6, 3, tone = CLEAR), item("outing", 6, 3, 6, 2, "uv"), item("hourly", 0, 4, 6, 4, "graph"),
            item("weather", 6, 5, 6, 3, "air"),
        ),
        one(
            "寒い日に", "最低気温と服装、日の入り", "季節と行事",
            item("weather", 0, 0, 6, 4, "range", tone = BLUE), item("clock", 6, 0, 6, 3, tone = CLEAR), item("outing", 6, 3, 6, 3, "clothes"), item("hourly", 0, 4, 6, 4, "graph"),
            item("sun", 6, 6, 6, 2, "set"),
        ),
        one(
            "梅雨どきに", "晴れ間をさがす", "季節と行事",
            item("rain", 0, 0, 7, 3, "words", tone = BLUE), item("clock", 7, 0, 5, 3, tone = CLEAR), item("hourly", 0, 3, 7, 3, "chance", options = daily), item("rain", 7, 3, 5, 3, "umbrella"),
            item("weekly", 0, 6, 12, 2, "strip"),
        ),
        one(
            "台風のときに", "雨、風、電車の乱れをまとめて", "季節と行事",
            item("rain", 0, 0, 7, 3, "bars", tone = BLUE), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 0, 3, 7, 2, "air"), item("train", 7, 3, 5, 5),
            item("hourly", 0, 5, 7, 3, "table", options = daily),
        ),
        one(
            "年末年始", "お正月まで数え、カレンダーと天気を", "季節と行事",
            item("countdown", 0, 0, 7, 4, "dated", tone = ORANGE, options = newYear), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 5, "calendar"), item("text", 0, 4, 7, 2, "one"),
            item("weather", 0, 6, 7, 2, "two"),
        ),
        one(
            "クリスマスまで", "クリスマスとお正月を数える", "季節と行事",
            item("countdown", 0, 0, 7, 5, "dated", tone = GREEN, options = christmas), item("clock", 7, 0, 5, 3, tone = CLEAR),
            item("countdown", 7, 3, 5, 2, "days", tone = ORANGE, options = newYear), item("text", 0, 5, 7, 3, "short", tone = CLEAR), item("weather", 7, 5, 5, 3),
        ),
        one(
            "季節のことば", "季節の文と、昼の長さ、日めくり", "季節と行事",
            item("text", 0, 0, 8, 4, "short", CLEAR, season), item("date", 8, 0, 4, 5, "leaf"), item("clock", 0, 4, 8, 4, tone = CLEAR), item("sun", 8, 5, 4, 3, "length", tone = GREEN),
            ground = 3,
        ),
    )

    private fun monitoring() = listOf(
        one(
            "監視を中心に", "グラフとアラートを大きく", "監視",
            item("metric", 0, 0, 6, 4), item("alerts", 0, 4, 6, 4), item("clock", 6, 0, 6, 3, tone = CLEAR), item("monitor", 6, 3, 6, 3, tone = INK), item("weather", 6, 6, 6, 2),
        ),
        one(
            "異常をすぐ知る", "状態と、起きていることを横いっぱいに", "監視",
            item("monitor", 0, 0, 12, 2, "short", tone = INK), item("alerts", 0, 2, 12, 3), item("clock", 0, 5, 6, 3, tone = CLEAR), item("metric", 6, 5, 6, 3),
        ),
        one(
            "アラートの一覧を大きく", "たくさん出たときも追えるように", "監視",
            item("alerts", 0, 0, 8, 8), item("clock", 8, 0, 4, 3, tone = CLEAR), item("monitor", 8, 3, 4, 2, "short", tone = INK), item("metric", 8, 5, 4, 3),
        ),
        one(
            "値を2つ大きく", "登録した値を、上から順に2つ", "監視",
            value(0, 0, 0, 6, 5, "line"), value(1, 6, 0, 6, 5, "line"), item("clock", 0, 5, 5, 3, tone = CLEAR), item("monitor", 5, 5, 7, 3, tone = INK),
        ),
        one(
            "値を4つ並べて", "登録した値を、上から順に4つ", "監視",
            value(0, 0, 0, 6, 3, "line"), value(1, 6, 0, 6, 3, "line"), value(2, 0, 3, 6, 3, "line"), value(3, 6, 3, 6, 3, "line"), item("clock", 0, 6, 5, 2, tone = CLEAR),
            item("monitor", 5, 6, 7, 2, tone = INK),
        ),
        one(
            "値を数字と円で", "グラフより、いまの値を大きく", "監視",
            value(0, 0, 0, 4, 4, "ring"), value(1, 4, 0, 4, 4, "ring"), value(2, 8, 0, 4, 4, "number"), value(0, 0, 4, 7, 4, "line"), item("clock", 7, 4, 5, 2, tone = CLEAR),
            item("monitor", 7, 6, 5, 2, "short", tone = INK),
        ),
        one(
            "監視と電車", "帰る前に、仕事と電車を一緒に", "監視",
            item("monitor", 0, 0, 6, 3, "words", tone = INK), item("clock", 6, 0, 6, 3, tone = CLEAR), item("alerts", 0, 3, 6, 5), item("train", 6, 3, 6, 3),
            item("rain", 6, 6, 6, 2, "umbrella", tone = BLUE),
        ),
        one(
            "監視と暮らし", "監視は小さく、天気と電車も", "監視",
            item("clock", 0, 0, 6, 3, tone = CLEAR), item("date", 0, 3, 6, 1, tone = CLEAR), item("monitor", 6, 0, 3, 2, "short", INK), item("weather", 9, 0, 3, 2, "sky"),
            item("alerts", 6, 2, 6, 3), item("metric", 6, 5, 6, 3), item("train", 0, 4, 6, 2), item("rain", 0, 6, 6, 2, "bars", BLUE),
        ),
    )

    private fun turning() = listOf(
        one(
            "まわりの枠が順に変わる", "時計はそのまま、まわりの枠の中身が順に変わる", "枠が入れ替わる",
            item("clock", 0, 0, 7, 4, tone = CLEAR), item("date", 0, 4, 7, 1, tone = CLEAR),
            item("weather", 7, 0, 5, 5, "detail", more = listOf(Face("weekly", "list"), Face("rain", "bars"), Face("sun", "arc"))),
            item("monitor", 0, 5, 5, 3, more = listOf(Face("alerts"), Face("metric"))),
            item("hourly", 5, 5, 7, 3, "table", more = listOf(Face("hourly", "graph"), Face("weekly", "strip")), turn = 60),
        ),
        one(
            "大きな枠がひとつ", "右の大きな枠で、天気、お出かけ、週間が順に出る", "枠が入れ替わる",
            item("clock", 0, 0, 6, 4, tone = CLEAR), item("date", 0, 4, 6, 1, tone = CLEAR, options = holiday), item("text", 0, 5, 6, 3, "short", CLEAR),
            item("weather", 6, 0, 6, 8, "detail", more = listOf(Face("outing", "check"), Face("weekly", "list"), Face("date", "calendar")), turn = 20),
        ),
        one(
            "下の段だけ入れ替わる", "時計と天気は固定で、下の2つが順に変わる", "枠が入れ替わる",
            item("clock", 0, 0, 7, 4, tone = CLEAR), item("date", 7, 0, 5, 1, tone = CLEAR), item("weather", 7, 1, 5, 3, "detail"),
            item("outing", 0, 4, 6, 4, "check", BLUE, more = listOf(Face("train", "board"), Face("rain", "bars")), turn = 20),
            item("weekly", 6, 4, 6, 4, "list", more = listOf(Face("hourly", "chance"), Face("weather", "air"), Face("date", "calendar")), turn = 20),
        ),
        one(
            "4つの枠が順に変わる", "時計、天気、電車、くらしが、それぞれに変わる", "枠が入れ替わる",
            item("clock", 0, 0, 6, 4, "digits", CLEAR, more = listOf(Face("clock", "hands"), Face("clock", "dated")), turn = 60),
            item("weather", 6, 0, 6, 4, "detail", BLUE, more = listOf(Face("weather", "two"), Face("hourly", "graph")), turn = 20),
            item("train", 0, 4, 6, 4, "board", 0, more = listOf(Face("station", "platform"), Face("outing", "check")), turn = 20),
            item("date", 6, 4, 6, 4, "calendar", 0, more = listOf(Face("weekly", "list"), Face("text", "short")), turn = 30),
        ),
        one(
            "電車の枠が順に変わる", "発車標、発車時刻、運行状況が同じ場所に", "枠が入れ替わる",
            item("station", 0, 0, 8, 8, "approach", 0, more = listOf(Face("station", "table"), Face("train", "pages")), turn = 20), item("clock", 8, 0, 4, 3, tone = CLEAR),
            item("weather", 8, 3, 4, 2), item("rain", 8, 5, 4, 3, "umbrella", tone = BLUE),
        ),
        one(
            "右の列だけ変わる", "時計は大きいまま、右に細かな情報", "枠が入れ替わる",
            item("clock", 0, 0, 7, 6, tone = CLEAR), item("date", 0, 6, 7, 2, tone = CLEAR, options = holiday),
            item("weather", 7, 0, 5, 3, "now", BLUE, more = listOf(Face("weather", "air"), Face("weather", "tomorrow")), turn = 20),
            item("rain", 7, 3, 5, 2, "umbrella", 0, more = listOf(Face("outing", "clothes"), Face("outing", "uv")), turn = 15),
            item("train", 7, 5, 5, 3, "board", 0, more = listOf(Face("monitor", "words"), Face("date", "holiday")), turn = 30),
        ),
        one(
            "画面いっぱいに順に", "下の細い段に時計、上は1つずつ大きく", "枠が入れ替わる",
            item("weather", 0, 0, 12, 6, "detail", 0, more = listOf(Face("hourly", "graph"), Face("weekly", "strip"), Face("outing", "check"), Face("text", "long")), turn = 20),
            item("clock", 0, 6, 5, 2, tone = CLEAR), item("date", 5, 6, 7, 2, tone = CLEAR, options = holiday),
        ),
        one(
            "必要なときだけ出す", "時計と天気のほかは、知らせがあるときだけ顔を出す。ないときは背景が見える", "枠が入れ替わる",
            item("clock", 0, 0, 7, 4, tone = CLEAR), item("date", 0, 4, 7, 1, tone = CLEAR), item("weather", 0, 5, 7, 3),
            item("rain", 7, 0, 5, 2, "words", tone = BLUE).copy(showWhen = ShowWhen.NOTABLE), item("train", 7, 2, 5, 3, "board").copy(showWhen = ShowWhen.NOTABLE),
            item("monitor", 7, 5, 5, 3, "words", tone = INK).copy(showWhen = ShowWhen.NOTABLE),
        ),
    )

    private fun sets() = listOf(
        Template(
            "天気の3枚", "いまの天気、これからの天気、1週間", "画面の組",
            listOf(
                screen(item("weather", 0, 0, 6, 5, "detail", BLUE), item("clock", 6, 0, 6, 3, tone = CLEAR), item("date", 6, 3, 6, 2, tone = CLEAR), item("weather", 0, 5, 7, 3, "air"), item("rain", 7, 5, 5, 3, "umbrella")),
                screen(item("hourly", 0, 0, 8, 4, "graph"), item("clock", 8, 0, 4, 2, tone = CLEAR), item("weather", 8, 2, 4, 2), item("hourly", 0, 4, 12, 2, "table", options = daily), item("rain", 0, 6, 12, 2, "bars", BLUE), ground = 1),
                screen(item("weekly", 0, 0, 7, 8), item("clock", 7, 0, 5, 2, tone = CLEAR), item("weekly", 7, 2, 5, 3, "weekend", GREEN), item("sun", 7, 5, 5, 3, "arc"), ground = 4),
            ),
        ),
        Template(
            "朝の支度の3枚", "お出かけ前の確認、電車、天気が15秒ごとに", "画面の組",
            listOf(
                screen(item("clock", 0, 0, 5, 3, tone = CLEAR), item("date", 0, 3, 5, 1, tone = CLEAR, options = holiday), item("outing", 5, 0, 7, 6, "check", BLUE), item("text", 0, 4, 5, 4, "short", CLEAR), item("rain", 5, 6, 7, 2, "bars"), ground = 1, stay = 15, motion = "flow"),
                screen(item("station", 0, 0, 8, 5), item("clock", 8, 0, 4, 2, tone = CLEAR), item("weather", 8, 2, 4, 3), item("train", 0, 5, 12, 3), ground = 1, stay = 15, motion = "flow"),
                screen(item("weather", 0, 0, 6, 4, "detail", BLUE), item("clock", 6, 0, 6, 4, tone = CLEAR), item("hourly", 0, 4, 12, 2, "table", options = daily), item("outing", 0, 6, 6, 2, "clothes"), item("rain", 6, 6, 6, 2, "umbrella"), ground = 1, stay = 15, motion = "flow"),
            ),
        ),
        Template(
            "電車の2枚", "発車標と、路線ごとの運行状況", "画面の組",
            listOf(
                screen(item("station", 0, 0, 8, 8, "approach"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("weather", 8, 3, 4, 2), item("rain", 8, 5, 4, 3, "umbrella", BLUE), stay = 30, motion = "flow"),
                screen(item("train", 0, 0, 8, 8, "pages"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("date", 8, 3, 4, 2, tone = CLEAR), item("outing", 8, 5, 4, 3, "words"), stay = 15, motion = "flow"),
            ),
        ),
        Template(
            "路線ごとの2枚", "2つの路線を、1枚ずつ大きく", "画面の組",
            listOf(
                screen(
                    board(0, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 0, stay = 20, motion = "flow",
                ),
                screen(
                    board(1, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 1, stay = 20, motion = "flow",
                ),
            ),
        ),
        Template(
            "路線ごとの3枚", "3つの路線を、1枚ずつ大きく", "画面の組",
            listOf(
                screen(
                    board(0, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 0, stay = 20, motion = "flow",
                ),
                screen(
                    board(1, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 1, stay = 20, motion = "flow",
                ),
                screen(
                    board(2, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 2, stay = 20, motion = "flow",
                ),
            ),
        ),
        Template(
            "路線ごとの4枚", "4つの路線を、1枚ずつ大きく", "画面の組",
            listOf(
                screen(
                    board(0, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 0, stay = 15, motion = "flow",
                ),
                screen(
                    board(1, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 1, stay = 15, motion = "flow",
                ),
                screen(
                    board(2, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 2, stay = 15, motion = "flow",
                ),
                screen(
                    board(3, 0, 0, 12, 6, "approach"), item("clock", 0, 6, 5, 2, tone = CLEAR), item("train", 5, 6, 4, 2), item("weather", 9, 6, 3, 2, "range"),
                    ground = 3, stay = 15, motion = "flow",
                ),
            ),
        ),
        Template(
            "電車と天気の2枚", "発車標と、これからの天気", "画面の組",
            listOf(
                screen(
                    item("station", 0, 0, 8, 8, "approach"), item("clock", 8, 0, 4, 3, tone = CLEAR), item("train", 8, 3, 4, 5),
                    ground = 0, stay = 20, motion = "flow",
                ),
                screen(
                    item("weather", 0, 0, 6, 4, "detail", tone = BLUE), item("clock", 6, 0, 6, 4, tone = CLEAR), item("hourly", 0, 4, 12, 2, "table", options = daily), item("weekly", 0, 6, 12, 2, "strip"),
                    ground = 1, stay = 20, motion = "flow",
                ),
            ),
        ),
        Template(
            "時計の3枚", "数字、針、日めくりがゆっくり替わる", "画面の組",
            listOf(
                screen(
                    item("clock", 0, 0, 12, 6, tone = CLEAR), item("date", 0, 6, 7, 2, tone = CLEAR), item("weather", 8, 6, 4, 2, "temperature", tone = CLEAR),
                    ground = 0, stay = 120, motion = "flow",
                ),
                screen(
                    item("clock", 0, 0, 7, 8, "hands", tone = CLEAR), item("date", 7, 0, 5, 4, tone = CLEAR), item("weather", 7, 5, 5, 3, tone = CLEAR),
                    ground = 1, stay = 120, motion = "flow",
                ),
                screen(
                    item("date", 0, 0, 5, 8, "leaf", options = holiday), item("clock", 5, 0, 7, 5, tone = CLEAR), item("text", 5, 5, 7, 3, "one", tone = CLEAR),
                    ground = 4, stay = 120, motion = "flow",
                ),
            ),
        ),
        Template(
            "夜の2枚", "明日の支度と、静かな時計", "画面の組",
            listOf(
                screen(
                    item("weather", 0, 0, 7, 3, "tomorrow"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("phone", 7, 3, 5, 2), item("rain", 7, 5, 5, 3, "umbrella"), item("hourly", 0, 3, 7, 3, "table"),
                    item("sun", 0, 6, 7, 2, "rise"),
                    ground = 5, stay = 60, motion = "flow",
                ),
                screen(
                    item("clock", 0, 0, 12, 6, tone = CLEAR), item("text", 0, 6, 12, 2, "one", tone = CLEAR),
                    ground = 5, stay = 60, motion = "flow",
                ),
            ),
        ),
        Template(
            "週末の3枚", "お出かけの天気、カレンダー、くつろぎ", "画面の組",
            listOf(
                screen(
                    item("weekly", 0, 0, 7, 5, "weekend", tone = GREEN), item("clock", 7, 0, 5, 3, tone = CLEAR), item("outing", 7, 3, 5, 2, "clothes"), item("hourly", 0, 5, 7, 3, "table"),
                    item("outing", 7, 5, 5, 3, "uv", tone = ORANGE),
                    ground = 1, stay = 45, motion = "flow",
                ),
                screen(
                    item("date", 0, 0, 7, 8, "calendar"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 2, "holiday", tone = GREEN), item("weather", 7, 5, 5, 3),
                    ground = 0, stay = 45, motion = "flow",
                ),
                screen(
                    item("text", 0, 0, 12, 5, "long", tone = CLEAR), item("clock", 0, 5, 6, 3, tone = CLEAR), item("sun", 8, 6, 4, 2, "next", tone = CLEAR),
                    ground = 3, stay = 45, motion = "flow",
                ),
            ),
        ),
        Template(
            "監視の2枚", "状態とアラート、登録した値", "画面の組",
            listOf(
                screen(
                    item("monitor", 0, 0, 7, 4, "words", tone = INK), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 7, 3, 5, 2), item("alerts", 0, 4, 7, 4), item("train", 7, 5, 5, 3),
                    ground = 0, stay = 30, motion = "flow",
                ),
                screen(
                    value(0, 0, 0, 6, 4, "line"), value(1, 6, 0, 6, 4, "line"), value(2, 0, 4, 6, 4, "line"), item("clock", 6, 4, 6, 2, tone = CLEAR), item("monitor", 6, 6, 6, 2, "short", tone = INK),
                    ground = 4, stay = 30, motion = "flow",
                ),
            ),
        ),
        Template(
            "家族の3枚", "伝言、天気、カレンダー", "画面の組",
            listOf(
                screen(
                    item("text", 0, 0, 12, 5, "text", ORANGE, note), item("clock", 0, 5, 6, 3, tone = CLEAR), item("weather", 6, 5, 6, 3),
                    ground = 0, stay = 30, motion = "flow",
                ),
                screen(
                    item("weather", 0, 0, 6, 5, "detail", tone = BLUE), item("clock", 6, 0, 6, 3, tone = CLEAR), item("rain", 6, 3, 6, 2, "umbrella"), item("weekly", 0, 5, 12, 3, "strip"),
                    ground = 1, stay = 30, motion = "flow",
                ),
                screen(
                    item("date", 0, 0, 7, 8, "calendar"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("countdown", 7, 3, 5, 2, "dated", tone = ORANGE, options = payday),
                    item("date", 7, 5, 5, 3, "holiday", tone = GREEN),
                    ground = 4, stay = 30, motion = "flow",
                ),
            ),
        ),
        Template(
            "のんびりの3枚", "時計、ことば、日めくりをゆっくり", "画面の組",
            listOf(
                screen(*Defaults.scenic.filter { it.kind in setOf("clock", "date", "weather", "sun") }.toTypedArray(), stay = 120, motion = "flow"),
                screen(item("text", 0, 0, 8, 5, "long", CLEAR), item("clock", 0, 5, 6, 3, tone = CLEAR), item("weather", 8, 6, 4, 2, tone = CLEAR), stay = 60, motion = "flow"),
                screen(item("date", 0, 0, 4, 5, "leaf", CLEAR, holiday), item("clock", 0, 5, 7, 3, tone = CLEAR), item("date", 8, 5, 4, 3, "calendar", CLEAR), ground = 4, stay = 60, motion = "flow"),
            ),
        ),
        Template(
            "ぜんぶ見る4枚", "くらし、天気、お出かけ、監視", "画面の組",
            listOf(
                screen(item("clock", 0, 0, 8, 4, tone = CLEAR), item("date", 0, 4, 8, 1, tone = CLEAR), item("date", 8, 0, 4, 5, "calendar"), item("text", 0, 5, 8, 3, "short"), item("countdown", 8, 5, 4, 3, "dated", ORANGE, newYear)),
                screen(item("weather", 0, 0, 5, 4, "detail", BLUE), item("clock", 5, 0, 7, 2, tone = CLEAR), item("hourly", 5, 2, 7, 2, "table"), item("weekly", 0, 4, 7, 4), item("rain", 7, 4, 5, 2, "bars"), item("sun", 7, 6, 5, 2, "arc", GREEN)),
                screen(item("outing", 0, 0, 6, 5, "check", BLUE), item("clock", 6, 0, 6, 2, tone = CLEAR), item("train", 6, 2, 6, 6), item("rain", 0, 5, 6, 3, "umbrella"), ground = 1),
                screen(item("monitor", 0, 0, 5, 3, tone = INK), item("clock", 5, 0, 7, 3, tone = CLEAR), item("alerts", 0, 3, 7, 5), item("metric", 7, 3, 5, 5), ground = 4),
            ),
        ),
    )
}
