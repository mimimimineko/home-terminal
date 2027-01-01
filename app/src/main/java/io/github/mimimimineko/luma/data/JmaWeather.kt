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
data class JmaForecast(val office: JmaOffice, val at: Instant?, val areas: List<Area>, val stations: List<Station>) {
    data class Rain(val from: LocalDateTime, val until: LocalDateTime, val chance: Int)
    data class Sign(val words: String) { val sky: Sky get() = JmaWords.sky(words) }

    data class Area(
        val code: String, val name: String, val days: Map<LocalDate, Sign> = emptyMap(), val rain: List<Rain> = emptyList(), val slots: Map<LocalDateTime, Sign> = emptyMap(),
        /** 週間予報の、1日ごとの降水確率。 */
        val chances: Map<LocalDate, Int> = emptyMap(),
    )

    data class Station(val code: String, val name: String, val highs: Map<LocalDate, Double> = emptyMap(), val lows: Map<LocalDate, Double> = emptyMap())

    /** 本人が選んだもの。なければ、最初のもの（その地方の中心）。 */
    fun area(code: String): Area? = areas.firstOrNull { it.code == code } ?: areas.firstOrNull()
    fun station(code: String): Station? = stations.firstOrNull { it.code == code } ?: stations.firstOrNull()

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

        private class Spot(val office: JmaOffice, val latitude: Double, val longitude: Double)

        /** 1つの道や県で、いくつかに分けて発表されるところ。 */
        private val split = mapOf(
            "北海道" to listOf(
                Spot(JmaOffice("011000", "宗谷地方"), 45.2, 141.8), Spot(JmaOffice("012000", "上川・留萌地方"), 43.9, 142.2), Spot(JmaOffice("013000", "網走・北見・紋別地方"), 43.95, 143.9),
                Spot(JmaOffice("014030", "十勝地方"), 42.9, 143.2), Spot(JmaOffice("014100", "釧路・根室地方"), 43.2, 144.7), Spot(JmaOffice("015000", "胆振・日高地方"), 42.4, 141.6),
                Spot(JmaOffice("016000", "石狩・空知・後志地方"), 43.1, 141.3), Spot(JmaOffice("017000", "渡島・檜山地方"), 41.9, 140.4),
            ),
            "鹿児島県" to listOf(Spot(JmaOffice("460100", "鹿児島県"), 31.5, 130.5), Spot(JmaOffice("460040", "奄美地方"), 28.3, 129.4)),
            "沖縄県" to listOf(
                Spot(JmaOffice("471000", "沖縄本島地方"), 26.4, 127.8), Spot(JmaOffice("472000", "大東島地方"), 25.85, 131.2), Spot(JmaOffice("473000", "宮古島地方"), 24.8, 125.3), Spot(JmaOffice("474000", "八重山地方"), 24.4, 123.9),
            ),
        )

        /** [prefecture] の中で、[place] の予報を出しているところ。分かれている道県では近いほうにし、あとで選び直せる。 */
        fun office(prefecture: String, place: Place): JmaOffice? =
            single[prefecture] ?: split[prefecture]?.minBy { hypot(it.latitude - place.latitude, (it.longitude - place.longitude) * cos(Math.toRadians(place.latitude))) }?.office

        /** 同じ道県の中で選べるもの。1つしかなければ空。 */
        fun offices(prefecture: String): List<JmaOffice> = split[prefecture].orEmpty().map { it.office }
    }
}
