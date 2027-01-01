package io.github.mimimimineko.luma.model

/** 画面のひな形。[screens] が2枚以上なら、順に切り替わる組。 */
class Template(val name: String, val note: String, val group: String, val screens: List<Screen>)

/** 1つの枠のひな形。[faces] が2つ以上なら、枠の中で順に入れ替わる。[group] は、中の項目の分類と同じ言葉。 */
class FrameTemplate(val group: String, val name: String, val note: String, val w: Int, val h: Int, val faces: List<Face>, val turnSeconds: Int = 20) {
    fun fill(item: Item) = item.withFaces(faces).copy(turnSeconds = turnSeconds)
}

object Templates {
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
    private val daily = mapOf("step" to "1")

    val all: List<Template> = listOf(
        // ---------------- 天気 ----------------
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
            "1時間ごとの天気", "これからの数時間を細かく", "天気",
            item("clock", 0, 0, 5, 2, tone = CLEAR), item("weather", 5, 0, 7, 2, "two"), item("hourly", 0, 2, 12, 3, "table", options = daily),
            item("hourly", 0, 5, 7, 3, "chance", BLUE, options = daily), item("rain", 7, 5, 5, 3, "umbrella"),
        ),
        one(
            "週間予報を大きく", "1週間の予定を立てるときに", "天気",
            item("weekly", 0, 0, 7, 8), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 1, tone = CLEAR, options = holiday),
            item("weekly", 7, 4, 5, 2, "weekend", GREEN), item("weather", 7, 6, 5, 2, "today"),
        ),
        one(
            "雨の日に", "いつまで降るかをひと目で", "天気",
            item("rain", 0, 0, 7, 3, "words", BLUE), item("rain", 0, 3, 7, 3, "bars"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("rain", 7, 3, 5, 3, "umbrella"),
            item("hourly", 0, 6, 7, 2, "table"), item("weather", 7, 6, 5, 2, "tomorrow"),
        ),
        // ---------------- 電車 ----------------
        one(
            "駅の発車標", "次の電車と、手前の駅のどこまで来ているか。初めは大森駅", "電車",
            item("station", 0, 0, 7, 8, "approach"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("weather", 7, 3, 5, 2), item("train", 7, 5, 5, 3),
        ),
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
        // ---------------- お出かけ ----------------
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
            "週末のお出かけ", "週末の天気、服装、紫外線", "お出かけ",
            item("weekly", 0, 0, 6, 4, "weekend", GREEN), item("clock", 6, 0, 6, 3, tone = CLEAR), item("date", 6, 3, 6, 1, tone = CLEAR), item("outing", 0, 4, 4, 2, "clothes"),
            item("outing", 4, 4, 4, 2, "uv", ORANGE), item("sun", 8, 4, 4, 2, "length"), item("weekly", 0, 6, 8, 2, "strip"), item("date", 8, 6, 4, 2, "holiday"),
        ),
        // ---------------- くらし ----------------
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
            "カレンダー", "月のカレンダーと、次の祝日、数えたい日", "くらし",
            item("date", 0, 0, 7, 8, "calendar"), item("clock", 7, 0, 5, 3, tone = CLEAR), item("date", 7, 3, 5, 2, "holiday", GREEN),
            item("countdown", 7, 5, 3, 3, "dated", ORANGE, payday), item("weather", 10, 5, 2, 3, "range"),
        ),
        // ---------------- くつろぎ ----------------
        Template("背景を見せる", "景色がよく見える、すっきりした並び", "くつろぎ", listOf(screen(*Defaults.scenic.toTypedArray(), stay = 60))),
        one(
            "時計を大きく", "遠くからでも時刻が読める", "くつろぎ",
            item("clock", 0, 0, 12, 5, tone = CLEAR), item("date", 0, 5, 5, 3, tone = CLEAR, options = holiday), item("weather", 5, 5, 4, 3), item("rain", 9, 5, 3, 3, "umbrella"),
        ),
        one("時計だけ", "時刻と日付だけ", "くつろぎ", item("clock", 0, 0, 12, 6, tone = CLEAR), item("date", 3, 6, 6, 2, tone = CLEAR), ground = 5),
        one(
            "時計とことば", "季節や天気で変わることばを添えて", "くつろぎ",
            item("clock", 0, 0, 8, 4, tone = CLEAR), item("date", 0, 4, 6, 1, tone = CLEAR, options = holiday), item("text", 0, 5, 8, 3, "short", CLEAR), item("weather", 9, 0, 3, 2, tone = CLEAR, view = "range"),
        ),
        one(
            "ことばを大きく", "長めの文を、時刻といっしょに", "くつろぎ",
            item("text", 0, 0, 12, 5, "long"), item("clock", 0, 5, 6, 3, tone = CLEAR), item("date", 6, 5, 6, 1, tone = CLEAR), item("weather", 6, 6, 6, 2),
        ),
        one(
            "日めくり", "日めくりカレンダーのように", "くつろぎ",
            item("date", 0, 0, 5, 8, "leaf", options = holiday), item("clock", 5, 0, 7, 4, tone = CLEAR), item("text", 5, 4, 7, 2, "one", CLEAR), item("weather", 5, 6, 7, 2, "two"),
        ),
        one(
            "おやすみ前", "明日の天気と目覚ましだけ", "くつろぎ",
            item("clock", 0, 0, 12, 4, tone = CLEAR), item("text", 0, 4, 7, 2, "one", CLEAR), item("weather", 0, 6, 6, 2, "tomorrow", CLEAR), item("phone", 7, 6, 5, 2, tone = CLEAR), item("sun", 7, 4, 5, 2, "next", CLEAR),
            ground = 5,
        ),
        // ---------------- 監視 ----------------
        one(
            "監視を中心に", "グラフとアラートを大きく", "監視",
            item("metric", 0, 0, 6, 4), item("alerts", 0, 4, 6, 4), item("clock", 6, 0, 6, 3, tone = CLEAR), item("monitor", 6, 3, 6, 3, tone = INK), item("weather", 6, 6, 6, 2),
        ),
        one(
            "監視と暮らし", "監視は小さく、天気と電車も", "監視",
            item("clock", 0, 0, 6, 3, tone = CLEAR), item("date", 0, 3, 6, 1, tone = CLEAR), item("monitor", 6, 0, 3, 2, "short", INK), item("weather", 9, 0, 3, 2, "sky"),
            item("alerts", 6, 2, 6, 3), item("metric", 6, 5, 6, 3), item("train", 0, 4, 6, 2), item("rain", 0, 6, 6, 2, "bars", BLUE),
        ),
        // ---------------- 枠が入れ替わる ----------------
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
        // ---------------- 画面の組 ----------------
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

    val groups: List<String> = all.map { it.group }.distinct()

    val frames: List<FrameTemplate> = listOf(
        FrameTemplate("時刻と日付", "日付いろいろ", "月日、和暦、次の祝日", 4, 2, listOf(Face("date", "full", holiday), Face("date", "year", mapOf("year" to "era")), Face("date", "holiday"))),
        FrameTemplate("時刻と日付", "カレンダーと週間天気", "大きめの枠に", 5, 4, listOf(Face("date", "calendar"), Face("weekly", "list")), 30),
        FrameTemplate("時刻と日付", "あと何日", "給料日、週末、お正月", 3, 2, listOf(Face("countdown", "dated", payday), Face("countdown", "days", mapOf("name" to "週末", "repeat" to "week", "weekday" to "6")), Face("countdown", "days", newYear)), 10),
        FrameTemplate("時刻と日付", "世界の時刻", "ロンドン、ニューヨーク、シドニー", 3, 2, listOf("Europe/London", "America/New_York", "Australia/Sydney").map { Face("world", "date", mapOf("zone" to it)) }, 10),
        FrameTemplate("天気", "天気ひとまわり", "いま、時間ごと、雨、週間", 5, 3, listOf(Face("weather", "now"), Face("hourly", "table"), Face("rain", "bars"), Face("weekly", "strip"))),
        FrameTemplate("天気", "今日と明日と週末", "予報だけを順に", 5, 2, listOf(Face("weather", "today"), Face("weather", "tomorrow"), Face("weekly", "weekend"))),
        FrameTemplate("天気", "空気のようす", "湿度や風、降水確率、気温のグラフ", 6, 3, listOf(Face("weather", "air"), Face("hourly", "chance"), Face("hourly", "graph"))),
        FrameTemplate("天気", "太陽の1日", "太陽の位置、日の出と日の入り、昼の長さ", 4, 2, listOf(Face("sun", "arc"), Face("sun", "list"), Face("sun", "length"))),
        FrameTemplate("天気", "すきまの情報", "細い枠で、天気、雨、日の入り、祝日", 5, 1, listOf(Face("weather", "now"), Face("rain", "umbrella"), Face("sun", "next"), Face("date", "holiday")), 10),
        FrameTemplate("電車", "駅ひとまわり", "発車標、発車時刻の一覧、運行状況", 6, 4, listOf(Face("station", "approach"), Face("station", "table"), Face("train", "board")), 30),
        FrameTemplate("電車", "電車と天気", "運行状況と、いまの天気", 5, 2, listOf(Face("train", "board"), Face("weather", "now")), 15),
        FrameTemplate("電車", "次の電車", "ホームの発車標、あと何分、くわしい運行状況", 6, 3, listOf(Face("station", "platform"), Face("station", "next"), Face("train", "one")), 20),
        FrameTemplate("電車", "電光掲示板と位置", "駅の電光掲示板と、手前の駅のどこまで来ているか", 7, 4, listOf(Face("station", "led"), Face("station", "approach")), 30),
        FrameTemplate("お出かけ", "お出かけ前", "まとめ、電車、雨", 5, 3, listOf(Face("outing", "check"), Face("train", "board"), Face("rain", "bars")), 15),
        FrameTemplate("お出かけ", "傘と服装", "傘、服装、紫外線、最高と最低", 4, 2, listOf(Face("rain", "umbrella"), Face("outing", "clothes"), Face("outing", "uv"), Face("weather", "range")), 10),
        FrameTemplate("監視", "監視ひとまわり", "状態、アラート、グラフ", 5, 3, listOf(Face("monitor", "words"), Face("alerts", "list"), Face("metric", "line")), 15),
        FrameTemplate("ことば", "ことばひとまわり", "あいさつ、季節、天気のことば", 5, 2, listOf("hello", "season", "sky").map { Face("text", "one", mapOf("topic" to it)) }, 60),
    )
}
