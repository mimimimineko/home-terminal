package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Place
import java.io.StringReader
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos
import kotlin.math.hypot
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/** 気象庁が予報を出す単位。[code] は、電文の名前に付いている番号。 */
data class JmaOffice(val code: String, val name: String)

/** 気象庁の予報。値は発表されたとおりに持ち、足したり均したりしない。 */
data class JmaForecast(
    val office: JmaOffice, val at: Instant?, val areas: List<Area>, val stations: List<Station>,
    /** 場所から決めた、初めの区域と地点の番号。 */
    private val nearArea: String = "", private val nearStation: String = "",
) {
    data class Rain(val from: LocalDateTime, val until: LocalDateTime, val chance: Int)
    data class Sign(val words: String) { val sky: Sky get() = JmaWords.sky(words) }

    data class Area(
        val code: String, val name: String, val days: Map<LocalDate, Sign> = emptyMap(), val rain: List<Rain> = emptyList(), val slots: Map<LocalDateTime, Sign> = emptyMap(),
        /** 週間予報の、1日ごとの降水確率。 */
        val chances: Map<LocalDate, Int> = emptyMap(),
    )

    data class Station(val code: String, val name: String, val highs: Map<LocalDate, Double> = emptyMap(), val lows: Map<LocalDate, Double> = emptyMap())

    /** [place] に近い区域と地点を、選んでいないときの値にする。 */
    fun near(place: Place): JmaForecast = JmaSpot.nearest(office, place)?.let { copy(nearArea = it.area, nearStation = it.station) } ?: this

    /** 本人が選んだもの。なければ場所に近いもの、それもなければ最初のもの。 */
    fun area(code: String): Area? = areas.firstOrNull { it.code == code } ?: areas.firstOrNull { it.code == nearArea } ?: areas.firstOrNull()
    fun station(code: String): Station? = stations.firstOrNull { it.code == code } ?: stations.firstOrNull { it.code == nearStation } ?: stations.firstOrNull()

    /**
     * [base] のうち、気象庁が発表しているものを置きかえる。発表していないもの（いまの気温、湿度、雨量など）は [base] のまま残る。
     * 気象庁の予報がある時間は、雨が降るかどうかも気象庁に合わせる。
     */
    fun over(base: Weather, area: String, station: String): Weather {
        val a = area(area) ?: return base
        val s = station(station)
        fun slot(t: LocalDateTime) = a.slots.entries.firstOrNull { (from, _) -> !t.isBefore(from) && t.isBefore(from.plusHours(SLOT)) }?.value
        fun chance(t: LocalDateTime) = a.rain.firstOrNull { !t.isBefore(it.from) && t.isBefore(it.until) }?.chance
        return base.copy(
            zone = TOKYO,
            days = base.days.map { d ->
                val own = a.days[d.date]
                d.copy(
                    sky = own?.sky ?: d.sky, words = own?.words, high = s?.highs?.get(d.date) ?: d.high, low = s?.lows?.get(d.date) ?: d.low,
                    chance = a.rain.filter { it.from.toLocalDate() == d.date }.maxOfOrNull { it.chance } ?: a.chances[d.date] ?: d.chance,
                )
            },
            hours = base.hours.map { h ->
                val sky = slot(h.time)?.sky
                val chance = chance(h.time)
                h.copy(sky = sky ?: h.sky, chance = chance ?: h.chance, millimeters = if (sky != null && !sky.wet && (chance ?: 0) < 50) 0.0 else h.millimeters)
            },
            official = this,
        )
    }

    companion object {
        private const val SLOT = 3L
        val TOKYO: ZoneId = ZoneId.of("Asia/Tokyo")
    }
}

object JmaWords {
    private fun kind(text: String): Sky? = when {
        "雷" in text -> Sky.THUNDER
        else -> text.firstNotNullOfOrNull { c -> when (c) { '晴' -> Sky.SUNNY; '曇' -> Sky.CLOUDY; '雨' -> Sky.RAIN; '雪' -> Sky.SNOW; '霧' -> Sky.FOG; else -> null } }
    }

    /** 「晴れ時々くもり」「曇のち雨」のような短い天気を、絵にする。「のち」と「時々」の雨や雪は、絵にも出す。 */
    fun sky(words: String): Sky {
        val text = words.replace("くもり", "曇").replace("みぞれ", "雪").replace(Regex("[\\s　]"), "")
        val link = Regex("のち|時々|一時|後").find(text)
        val base = kind(if (link == null) text else text.take(link.range.first)) ?: return Sky.CLOUDY
        val then = link?.let { kind(text.drop(it.range.last + 1)) } ?: return base
        return when {
            then.wet && !base.wet && link.value != "一時" -> then
            base == Sky.SUNNY || base == Sky.CLOUDY && then == Sky.SUNNY -> if (then == base) base else Sky.PARTLY
            else -> base
        }
    }
}

/**
 * 気象庁防災情報XML（PULL型）の、府県天気予報(R1)と府県週間天気予報。鍵はいらず、出典を書けば使える。
 * 一覧は1時間に1度だけ読む。電文は1日に3回ほどしか変わらない。
 */
class JmaWeather(private val http: Http, private val clock: Clock = Clock.systemUTC(), private val feed: String = "https://www.data.jma.go.jp/developer/xml/feed/regular_l.xml") {
    private data class Kept(val office: String, val at: Instant, val value: JmaForecast)

    @Volatile
    private var kept: Kept? = null

    suspend fun forecast(office: JmaOffice): JmaForecast {
        val now = clock.instant()
        kept?.takeIf { it.office == office.code && Duration.between(it.at, now) < AGAIN }?.let { return it.value }
        val list = http.get(feed.toHttpUrl())
        val soon = latest(list, "VPFD51", office.code) ?: throw SourceException("気象庁の一覧に、${office.name}の予報がありません")
        val week = latest(list, "VPFW50", office.code)
        val value = merge(office, read(http.get(soon.toHttpUrl())), week?.let { read(http.get(it.toHttpUrl())) })
        if (value.areas.isEmpty()) throw SourceException("気象庁の予報を読み取れません")
        kept = Kept(office.code, now, value)
        return value
    }

    private class Bulletin(val at: Instant?, val areas: List<JmaForecast.Area>, val stations: List<JmaForecast.Station>)

    private fun merge(office: JmaOffice, soon: Bulletin, week: Bulletin?): JmaForecast {
        val areas = soon.areas.map { a ->
            // 週間予報は区域の分け方が広いことがあるので、番号、名前、最初のものの順に合わせる。
            val w = week?.areas?.let { all -> all.firstOrNull { it.code == a.code } ?: all.firstOrNull { it.name == a.name } ?: all.firstOrNull() }
            a.copy(days = w?.days.orEmpty() + a.days, chances = w?.chances.orEmpty())
        }
        val stations = soon.stations.map { s ->
            val w = week?.stations?.let { all -> all.firstOrNull { it.code == s.code } ?: all.firstOrNull() }
            s.copy(highs = w?.highs.orEmpty() + s.highs, lows = w?.lows.orEmpty() + s.lows)
        }
        return JmaForecast(office, soon.at, areas, stations)
    }

    companion object {
        private val AGAIN: Duration = Duration.ofMinutes(55)
        const val CREDIT = "気象庁ホームページ"

        /** 一覧の中の、いちばん新しい電文の場所。名前は「日時_0_VPFD51_130000.xml」。 */
        internal fun latest(list: String, kind: String, office: String): String? =
            Regex("https://[^\"<>\\s]+/(\\d{14})_\\d+_${kind}_$office\\.xml").findAll(list).maxByOrNull { it.groupValues[1] }?.value

        private fun read(text: String): Bulletin {
            if ("<!DOCTYPE" in text) throw SourceException("気象庁の予報を読み取れません")
            val root = try {
                DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(InputSource(StringReader(text))).documentElement
            } catch (e: SAXException) {
                throw SourceException("気象庁の予報を読み取れません", e)
            }
            val areas = LinkedHashMap<String, JmaForecast.Area>()
            val stations = LinkedHashMap<String, JmaForecast.Station>()
            for (series in root.all("TimeSeriesInfo")) {
                val times = series.child("TimeDefines")?.children("TimeDefine").orEmpty().mapNotNull { t -> t.child("DateTime")?.textContent?.let(::moment)?.let { t.getAttribute("timeId") to (it to hours(t.child("Duration")?.textContent)) } }.toMap()
                for (item in series.children("Item")) {
                    val properties = item.children("Kind").flatMap { it.children("Property") }
                    /** 種類が合うものの値を、時刻と組にする。「値なし」は捨てる。 */
                    fun values(tag: String, type: (String) -> Boolean) = properties.filter { type(it.child("Type")?.textContent.orEmpty()) }.flatMap { it.all(tag) }
                        .mapNotNull { v -> times[v.getAttribute("refID")]?.let { it to v.textContent.trim() } }.filter { it.second.isNotEmpty() }
                    item.child("Area")?.let { place ->
                        val code = place.child("Code")?.textContent.orEmpty()
                        val old = areas[code] ?: JmaForecast.Area(code, place.child("Name")?.textContent.orEmpty())
                        val chances = values("ProbabilityOfPrecipitation") { it == "降水確率" }.mapNotNull { (t, v) -> v.toIntOrNull()?.let { t to it } }
                        areas[code] = old.copy(
                            // 朝の発表では今日、夕方の発表では今夜の天気が1つ目に入る。
                            days = old.days + values("Weather") { it == "天気" }.associate { (t, v) -> t.first.toLocalDate() to JmaForecast.Sign(v) },
                            slots = old.slots + values("Weather") { it == "3時間内卓越天気" || it == "３時間内卓越天気" }.associate { (t, v) -> t.first to JmaForecast.Sign(v) },
                            rain = old.rain + chances.filter { it.first.second < DAY }.map { (t, v) -> JmaForecast.Rain(t.first, t.first.plusHours(t.second), v) },
                            chances = old.chances + chances.filter { it.first.second >= DAY }.associate { (t, v) -> t.first.toLocalDate() to v },
                        )
                    }
                    item.child("Station")?.let { place ->
                        val code = place.child("Code")?.textContent.orEmpty()
                        fun degrees(name: String) = values("Temperature") { it.endsWith(name) }.mapNotNull { (t, v) -> v.toDoubleOrNull()?.let { t.first.toLocalDate() to it } }.toMap()
                        val old = stations[code] ?: JmaForecast.Station(code, place.child("Name")?.textContent.orEmpty())
                        // 「日中の最高気温」と「最高気温」は同じ値のくり返しなので、どちらでもよい。
                        stations[code] = old.copy(highs = old.highs + degrees("最高気温"), lows = old.lows + degrees("最低気温"))
                    }
                }
            }
            val at = root.all("ReportDateTime").firstOrNull()?.textContent?.let { instant(it) }
            return Bulletin(at, areas.values.toList(), stations.values.filter { it.highs.isNotEmpty() || it.lows.isNotEmpty() })
        }

        private const val DAY = 24L

        /** 「PT6H」「P1D」。分からなければ1日とする。 */
        private fun hours(text: String?): Long = try {
            text?.let { Duration.parse(it).toHours() } ?: DAY
        } catch (e: DateTimeParseException) {
            DAY
        }

        private fun instant(text: String) = try {
            OffsetDateTime.parse(text.trim()).toInstant()
        } catch (e: DateTimeParseException) {
            null
        }

        private fun moment(text: String) = instant(text)?.atZone(JmaForecast.TOKYO)?.toLocalDateTime()

        private fun Element.children(name: String): List<Element> = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.localName == name }
        private fun Element.child(name: String) = children(name).firstOrNull()
        private fun Element.all(name: String): List<Element> = getElementsByTagNameNS("*", name).let { l -> (0 until l.length).map { l.item(it) as Element } }

        // ---------------- 場所 ----------------

        private val prefectures = (
            "青森県 岩手県 宮城県 秋田県 山形県 福島県 茨城県 栃木県 群馬県 埼玉県 千葉県 東京都 神奈川県 新潟県 富山県 石川県 福井県 山梨県 長野県 岐阜県 静岡県 愛知県 三重県 " +
                "滋賀県 京都府 大阪府 兵庫県 奈良県 和歌山県 鳥取県 島根県 岡山県 広島県 山口県 徳島県 香川県 愛媛県 高知県 福岡県 佐賀県 長崎県 熊本県 大分県 宮崎県"
            ).split(' ')
        // 都道府県の番号に 0 を4つ付けたもの。
        private val single = prefectures.associateWith { p -> JmaOffice("%02d0000".format(prefectures.indexOf(p) + 2), p) }

/** 1つの道や県で、いくつかに分けて発表されるところ。十勝は釧路と、奄美は鹿児島といっしょに発表される。 */
        private val split = mapOf(
            "北海道" to listOf(
                JmaOffice("011000", "宗谷地方"), JmaOffice("012000", "上川・留萌地方"), JmaOffice("013000", "網走・北見・紋別地方"), JmaOffice("014100", "釧路・根室・十勝地方"),
                JmaOffice("015000", "胆振・日高地方"), JmaOffice("016000", "石狩・空知・後志地方"), JmaOffice("017000", "渡島・檜山地方"),
            ),
            "鹿児島県" to listOf(JmaOffice("460100", "鹿児島県")),
            "沖縄県" to listOf(JmaOffice("471000", "沖縄本島地方"), JmaOffice("472000", "大東島地方"), JmaOffice("473000", "宮古島地方"), JmaOffice("474000", "八重山地方")),
        )

        /** [prefecture] の中で、[place] の予報を出しているところ。分かれている道県では近い地点のもので、あとで選び直せる。 */
        fun office(prefecture: String, place: Place): JmaOffice? = single[prefecture] ?: split[prefecture]?.let { all -> all.minBy { o -> JmaSpot.nearest(o, place)?.far(place) ?: Double.MAX_VALUE } }

        /** 同じ道県の中で選べるもの。1つしかなければ空。 */
        fun offices(prefecture: String): List<JmaOffice> = split[prefecture].orEmpty().takeIf { it.size > 1 }.orEmpty()
    }
}

/**
 * 気温の予報が出る地点と、その地点が入る予報の区域。場所からいちばん近いものを、初めの区域にする。
 * 番号は2027年1月2日の電文のもの。位置は市区町村の一覧から取ったおよその値。
 */
internal class JmaSpot(val station: String, val area: String, private val latitude: Double, private val longitude: Double) {
    fun far(place: Place) = hypot(latitude - place.latitude, (longitude - place.longitude) * cos(Math.toRadians(place.latitude)))

    /** 番号の初めの3桁は、予報を出すところと区域でそろっている。 */
    private fun within(office: JmaOffice) = area.take(3) == office.code.take(3)

    companion object {
        fun nearest(office: JmaOffice, place: Place): JmaSpot? = all.filter { it.within(office) }.minByOrNull { it.far(place) }

        private val all: List<JmaSpot> = (
            "11016,011000,45.40,141.69 12442,012010,43.77,142.38 13277,012020,43.94,141.65 17341,013010,44.02,144.27 17521,013020,43.81,143.89 17112,013030,44.35,143.35 19432,014020,43.01,144.33 " +
            "18273,014010,43.33,145.58 20432,014030,42.91,143.19 21323,015010,42.34,140.99 22327,015020,42.18,142.77 14163,016010,43.06,141.34 15356,016020,43.20,141.76 16217,016030,42.90,140.75 " +
            "23232,017010,41.79,140.77 24217,017020,41.87,140.14 31312,020010,40.81,140.74 31602,020030,40.51,141.49 31111,020020,41.30,141.19 31436,020010,40.61,139.95 31461,020010,40.60,140.47 " +
            "33431,030010,39.69,141.16 33472,030020,39.64,141.94 33877,030030,39.08,141.72 33071,030010,40.28,141.30 33911,030010,38.93,141.14 34392,040010,38.28,140.80 34292,040010,38.45,141.31 " +
            "34216,040010,38.58,140.95 34461,040020,38.00,140.62 32402,050010,39.71,140.13 32126,050020,40.19,140.37 32596,050020,39.30,140.51 35426,060010,38.25,140.32 35052,060030,38.91,139.86 " +
            "35162,060040,38.76,140.30 35552,060020,37.91,140.11 36127,070010,37.76,140.45 36846,070020,37.02,140.89 36361,070030,37.51,139.92 36667,070010,37.12,140.25 36476,070010,37.40,140.35 " +
            "36151,070020,37.79,140.92 36641,070030,37.20,139.70 40201,080010,36.37,140.46 40341,080020,36.08,140.19 41277,090010,36.56,139.88 41141,090020,36.86,140.04 42251,100010,36.39,139.08 " +
            "42091,100020,36.73,138.97 43056,110020,36.15,139.38 43241,110010,35.87,139.65 43156,110030,36.00,139.08 45212,120010,35.60,140.13 45148,120020,35.73,140.81 45401,120030,34.98,139.87 " +
            "44132,130010,35.69,139.76 44172,130020,34.77,139.37 44263,130030,33.12,139.79 44301,130040,26.66,142.14 46106,140010,35.44,139.64 46166,140020,35.27,139.17 54232,150010,37.92,139.05 " +
            "54501,150020,37.46,138.85 54651,150030,37.14,138.31 54157,150040,38.03,138.34 54841,150020,36.94,138.81 54421,150010,37.69,139.44 55102,160010,36.68,137.22 55091,160020,36.75,137.01 " +
            "56227,170010,36.58,136.66 56052,170020,37.35,136.88 57066,180010,36.06,136.21 57248,180020,35.65,136.07 57121,180010,35.98,136.51 49142,190010,35.66,138.57 49251,190020,35.49,138.72 " +
            "48156,200010,36.64,138.18 48361,200020,36.22,137.97 48491,200020,36.04,138.12 48767,200030,35.52,137.82 48331,200020,36.35,138.59 52586,210010,35.42,136.76 52146,210020,36.14,137.26 " +
            "50331,220010,34.96,138.39 50456,220040,34.72,137.73 50551,220040,34.64,138.15 50206,220030,35.12,138.92 50281,220020,35.10,139.07 50561,220020,34.66,138.84 51106,230010,35.17,136.96 " +
            "51331,230020,34.75,137.40 53133,240010,34.72,136.49 53378,240020,34.07,136.20 53061,240010,34.97,136.61 53112,240010,34.76,136.16 60216,250010,34.99,135.90 60131,250020,35.26,136.25 " +
            "61286,260010,35.01,135.76 61111,260020,35.46,135.36 62078,270000,34.68,135.51 63518,280010,34.70,135.20 63051,280020,35.51,134.82 63571,280010,34.35,134.87 63383,280010,34.83,134.68 " +
            "64036,290010,34.69,135.81 64227,290020,33.98,135.77 65042,300010,34.23,135.18 65356,300020,33.51,135.79 69122,310010,35.49,134.21 69076,310020,35.43,133.34 68132,320010,35.47,133.06 " +
            "68376,320020,34.87,132.08 68022,320030,36.21,133.33 66408,330010,34.67,133.91 66186,330020,35.06,134.01 67437,340010,34.39,132.45 67511,340010,34.25,132.58 67401,340010,34.49,133.37 " +
            "67116,340020,34.89,133.04 81428,350010,34.01,130.95 81286,350020,34.16,131.47 81481,350030,33.97,132.11 81071,350040,34.42,131.40 71106,360010,34.06,134.55 71066,360010,33.98,133.81 " +
            "71266,360020,33.74,134.54 72086,370000,34.33,134.05 73166,380010,33.84,132.77 73141,380020,33.96,133.30 73442,380030,33.22,132.56 74182,390010,33.56,133.54 74372,390020,33.31,134.15 " +
            "74516,390030,32.78,132.95 82182,400010,33.58,130.39 82056,400020,33.86,130.82 82136,400030,33.63,130.68 82306,400040,33.32,130.53 85142,410010,33.26,130.29 85116,410020,33.30,129.88 " +
            "84496,420010,32.75,129.87 84266,420020,33.18,129.72 84072,420030,34.37,129.31 84536,420040,32.69,128.81 86141,430010,32.80,130.71 86111,430020,32.95,131.08 86491,430030,32.45,130.18 " +
            "86467,430040,32.21,130.76 83216,440010,33.23,131.63 83137,440030,33.32,130.94 83051,440020,33.57,131.19 83401,440040,32.96,131.90 87376,450010,31.91,131.42 87141,450020,32.58,131.67 " +
            "87426,450030,31.74,131.07 87492,450010,31.60,131.38 87041,450040,32.74,131.31 88317,460010,31.58,130.53 88061,460010,32.02,130.20 88466,460010,31.28,130.30 88442,460020,31.39,130.85 " +
            "88612,460030,30.73,131.00 88837,460040,28.38,129.50 88971,460040,27.40,128.63 91197,471010,26.22,127.69 91107,471020,26.60,127.99 91146,471030,26.35,126.77 92011,472000,25.84,131.24 " +
            "93041,473000,24.76,125.30 94081,474010,24.38,124.17 94017,474020,24.46,122.99"
            ).split(' ').map { row -> row.split(',').let { (station, area, latitude, longitude) -> JmaSpot(station, area, latitude.toDouble(), longitude.toDouble()) } }
    }
}
