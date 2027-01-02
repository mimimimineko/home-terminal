package io.github.mimimimineko.luma.model

/** 枠のひな形の中身。足したり並べ替えたりしたら、見本の絵を描き直す（PicturesTest）。 */
internal object FrameTemplates {
    private val weekend = mapOf("name" to "週末", "repeat" to "week", "weekday" to "6")
    private val era = mapOf("year" to "era")
    private val seoul = mapOf("zone" to "Asia/Seoul")
    private val singapore = mapOf("zone" to "Asia/Singapore")
    private val honolulu = mapOf("zone" to "Pacific/Honolulu")
    private val season = mapOf("topic" to "season")
    private val note = mapOf("text" to "ここに伝言を\n書けます")
    private val sky = mapOf("topic" to "sky")
    private val payday = mapOf("name" to "給料日", "repeat" to "month", "day" to "25", "shift" to "before")
    private val newYear = mapOf("name" to "お正月", "repeat" to "year", "date" to "2027-01-01")
    private val holiday = mapOf("holiday" to "yes")

    val all: List<FrameTemplate> = listOf(
        FrameTemplate("時刻と日付", "日付いろいろ", "月日、和暦、次の祝日", 4, 2, listOf(Face("date", "full", holiday), Face("date", "year", mapOf("year" to "era")), Face("date", "holiday"))),
        FrameTemplate("時刻と日付", "カレンダーと週間天気", "大きめの枠に", 5, 4, listOf(Face("date", "calendar"), Face("weekly", "list")), 30),
        FrameTemplate("時刻と日付", "あと何日", "給料日、週末、お正月", 3, 2, listOf(Face("countdown", "dated", payday), Face("countdown", "days", mapOf("name" to "週末", "repeat" to "week", "weekday" to "6")), Face("countdown", "days", newYear)), 10),
        FrameTemplate("時刻と日付", "世界の時刻", "ロンドン、ニューヨーク、シドニー", 3, 2, listOf("Europe/London", "America/New_York", "Australia/Sydney").map { Face("world", "date", mapOf("zone" to it)) }, 10),
        FrameTemplate("時刻と日付", "時計いろいろ", "数字、針、日付つき", 5, 4, listOf(Face("clock", "digits"), Face("clock", "hands"), Face("clock", "dated")), 60),
        FrameTemplate("時刻と日付", "和暦と西暦", "書類を書くときに", 4, 2, listOf(Face("date", "year"), Face("date", "year", era)), 10),
        FrameTemplate("時刻と日付", "日めくりとことば", "日めくりと、その日のひとこと", 4, 4, listOf(Face("date", "leaf", holiday), Face("text", "one")), 30),
        FrameTemplate("時刻と日付", "祝日と週末", "次の祝日と、週末の天気", 5, 2, listOf(Face("date", "holiday"), Face("countdown", "days", weekend), Face("weekly", "weekend")), 15),
        FrameTemplate("時刻と日付", "アジアの時刻", "ソウル、シンガポール、ホノルル", 3, 2, listOf(Face("world", "date", seoul), Face("world", "date", singapore), Face("world", "date", honolulu)), 10),
        FrameTemplate("時刻と日付", "目覚ましと明日", "スマホの目覚ましと、明日の天気", 4, 2, listOf(Face("phone", "next"), Face("weather", "tomorrow"), Face("sun", "rise")), 20),
        FrameTemplate("天気", "天気ひとまわり", "いま、時間ごと、雨、週間", 5, 3, listOf(Face("weather", "now"), Face("hourly", "table"), Face("rain", "bars"), Face("weekly", "strip"))),
        FrameTemplate("天気", "今日と明日と週末", "予報だけを順に", 5, 2, listOf(Face("weather", "today"), Face("weather", "tomorrow"), Face("weekly", "weekend"))),
        FrameTemplate("天気", "空気のようす", "湿度や風、降水確率、気温のグラフ", 6, 3, listOf(Face("weather", "air"), Face("hourly", "chance"), Face("hourly", "graph"))),
        FrameTemplate("天気", "太陽の1日", "太陽の位置、日の出と日の入り、昼の長さ", 4, 2, listOf(Face("sun", "arc"), Face("sun", "list"), Face("sun", "length"))),
        FrameTemplate("天気", "すきまの情報", "細い枠で、天気、雨、日の入り、祝日", 5, 1, listOf(Face("weather", "now"), Face("rain", "umbrella"), Face("sun", "next"), Face("date", "holiday")), 10),
        FrameTemplate("天気", "雨だけをくわしく", "ことば、棒、降水確率、傘", 5, 2, listOf(Face("rain", "words"), Face("rain", "bars"), Face("rain", "chance"), Face("rain", "umbrella")), 15),
        FrameTemplate("天気", "気温だけ", "いま、最高と最低、グラフ", 4, 2, listOf(Face("weather", "temperature"), Face("weather", "range"), Face("hourly", "graph")), 15),
        FrameTemplate("天気", "大きな天気", "くわしく、グラフ、週間", 6, 5, listOf(Face("weather", "detail"), Face("hourly", "graph"), Face("weekly", "list")), 20),
        FrameTemplate("天気", "週間の見せ方", "横と縦と週末", 6, 4, listOf(Face("weekly", "strip"), Face("weekly", "list"), Face("weekly", "weekend")), 30),
        FrameTemplate("天気", "天気のことば", "空のようす、雨、ひとこと", 5, 2, listOf(Face("weather", "sky"), Face("rain", "words"), Face("text", "one", sky)), 20),
        FrameTemplate("天気", "日の出と日の入り", "時刻だけを順に", 3, 2, listOf(Face("sun", "rise"), Face("sun", "set"), Face("sun", "length")), 10),
        FrameTemplate("電車", "駅ひとまわり", "発車標、発車時刻の一覧、運行状況", 6, 4, listOf(Face("station", "approach"), Face("station", "table"), Face("train", "board")), 30),
        FrameTemplate("電車", "電車と天気", "運行状況と、いまの天気", 5, 2, listOf(Face("train", "board"), Face("weather", "now")), 15),
        FrameTemplate("電車", "次の電車", "ホームの発車標、あと何分、くわしい運行状況", 6, 3, listOf(Face("station", "platform"), Face("station", "next"), Face("train", "one")), 20),
        FrameTemplate("電車", "電光掲示板と位置", "駅の電光掲示板と、手前の駅のどこまで来ているか", 7, 4, listOf(Face("station", "led"), Face("station", "approach")), 30),
        FrameTemplate("電車", "発車標いろいろ", "ホーム、電光掲示板、一覧", 6, 4, listOf(Face("station", "platform"), Face("station", "led"), Face("station", "table")), 20),
        FrameTemplate("電車", "あと何分と傘", "出る前に見る2つ", 5, 3, listOf(Face("station", "next"), Face("rain", "umbrella")), 15),
        FrameTemplate("電車", "運行状況をくわしく", "一覧と、1路線ずつ", 5, 3, listOf(Face("train", "board"), Face("train", "one")), 20),
        FrameTemplate("電車", "細い枠の電車", "運行状況と、時刻", 6, 2, listOf(Face("train", "board"), Face("clock", "dated")), 20),
        FrameTemplate("お出かけ", "お出かけ前", "まとめ、電車、雨", 5, 3, listOf(Face("outing", "check"), Face("train", "board"), Face("rain", "bars")), 15),
        FrameTemplate("お出かけ", "傘と服装", "傘、服装、紫外線、最高と最低", 4, 2, listOf(Face("rain", "umbrella"), Face("outing", "clothes"), Face("outing", "uv"), Face("weather", "range")), 10),
        FrameTemplate("お出かけ", "支度を文で", "文のまとめと、雨のことば", 6, 3, listOf(Face("outing", "words"), Face("rain", "words")), 20),
        FrameTemplate("お出かけ", "日ざしと風", "紫外線、湿度や風、日の入り", 5, 2, listOf(Face("outing", "uv"), Face("weather", "air"), Face("sun", "set")), 15),
        FrameTemplate("お出かけ", "出かける日を選ぶ", "週末の天気と、1週間", 6, 3, listOf(Face("weekly", "weekend"), Face("weekly", "strip")), 20),
        FrameTemplate("監視", "監視ひとまわり", "状態、アラート、グラフ", 5, 3, listOf(Face("monitor", "words"), Face("alerts", "list"), Face("metric", "line")), 15),
        FrameTemplate("監視", "監視と天気", "異常がなければ天気も", 5, 2, listOf(Face("monitor", "words"), Face("weather", "now")), 15),
        FrameTemplate("監視", "値の見せ方", "折れ線、数値、円", 4, 3, listOf(Face("metric", "line"), Face("metric", "number"), Face("metric", "ring")), 15),
        FrameTemplate("監視", "アラートを主に", "一覧と、ことばの状態", 6, 4, listOf(Face("alerts", "list"), Face("monitor", "words")), 30),
        FrameTemplate("ことば", "ことばひとまわり", "あいさつ、季節、天気のことば", 5, 2, listOf("hello", "season", "sky").map { Face("text", "one", mapOf("topic" to it)) }, 60),
        FrameTemplate("ことば", "ことばとことば", "短い文と、ひとこと", 6, 3, listOf(Face("text", "short"), Face("text", "one")), 60),
        FrameTemplate("ことば", "ことばと景色", "ことば、空、日の入り", 5, 2, listOf(Face("text", "one"), Face("weather", "sky"), Face("sun", "next")), 30),
        FrameTemplate("ことば", "伝言とことば", "自分で書いた文字と、季節のことば", 6, 3, listOf(Face("text", "text", note), Face("text", "one", season)), 30),
        FrameTemplate("QRコード", "Wi-Fiとことば", "来客用のQRコードと、ひとこと", 5, 3, listOf(Face("wifi", "named"), Face("text", "one")), 30),
        FrameTemplate("QRコード", "QRコードいろいろ", "来客用Wi-Fiと、好きな文字", 5, 3, listOf(Face("wifi", "named"), Face("qr", "named", mapOf("text" to "https://example.com", "title" to "うちのアルバム"))), 30),
        FrameTemplate("写真と動画", "写真と天気", "写真のあいまに、いまの天気", 5, 4, listOf(Face("photo", "fill"), Face("weather", "detail")), 30),
        FrameTemplate("写真と動画", "写真とカレンダー", "写真のあいまに、今月の暦", 5, 4, listOf(Face("photo", "fill"), Face("date", "calendar")), 30),
    )
}
