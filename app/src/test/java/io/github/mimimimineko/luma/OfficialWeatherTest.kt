package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Day
import io.github.mimimimineko.luma.data.Hour
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.JmaOffice
import io.github.mimimimineko.luma.data.JmaSpot
import io.github.mimimimineko.luma.data.JmaWeather
import io.github.mimimimineko.luma.data.JmaWords
import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.data.RainSpot
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.SoonWords
import io.github.mimimimineko.luma.data.SourceException
import io.github.mimimimineko.luma.data.Weather
import io.github.mimimimineko.luma.data.YahooRain
import io.github.mimimimineko.luma.model.Place
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.WeatherSource
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** 気象庁とYahoo!から届くものを読む。電文は、気象庁が公開している形に合わせて手で作った短いもの。 */
class OfficialWeatherTest {
    private val day = LocalDate.of(2026, 12, 30)
    private val tokyo = JmaOffice("130000", "東京都")

    private fun time(id: Int, at: String, span: String) = """<TimeDefine timeId="$id"><DateTime>$at:00+09:00</DateTime><Duration>$span</Duration></TimeDefine>"""
    private fun series(times: String, items: String) = "<TimeSeriesInfo><TimeDefines>$times</TimeDefines>$items</TimeSeriesInfo>"
    private fun area(name: String, code: String, kinds: String) = "<Item>$kinds<Area><Name>$name</Name><Code>$code</Code></Area></Item>"
    private fun station(name: String, code: String, kinds: String) = "<Item>$kinds<Station><Name>$name</Name><Code>$code</Code></Station></Item>"
    private fun kind(type: String, body: String) = "<Kind><Property><Type>$type</Type>$body</Property></Kind>"
    private fun word(id: Int, text: String) = """<jmx_eb:Weather refID="$id" type="天気">$text</jmx_eb:Weather>"""
    private fun chance(id: Int, text: String) = """<jmx_eb:ProbabilityOfPrecipitation refID="$id" type="降水確率" unit="%">$text</jmx_eb:ProbabilityOfPrecipitation>"""
    private fun degree(id: Int, type: String, text: String) = """<jmx_eb:Temperature refID="$id" type="$type" unit="度">$text</jmx_eb:Temperature>"""
    private fun report(body: String) =
        """<?xml version="1.0" encoding="UTF-8"?><Report xmlns="http://xml.kishou.go.jp/jmaxml1/"><Head xmlns="http://xml.kishou.go.jp/jmaxml1/informationBasis1/"><ReportDateTime>2026-12-30T05:00:00+09:00</ReportDateTime></Head><Body xmlns="http://xml.kishou.go.jp/jmaxml1/body/meteorology1/" xmlns:jmx_eb="http://xml.kishou.go.jp/jmaxml1/elementBasis1/"><MeteorologicalInfos>$body</MeteorologicalInfos></Body></Report>"""

    private val soon = report(
        series(
            time(1, "2026-12-30T05:00", "PT19H") + time(2, "2026-12-31T00:00", "P1D"),
            area("東京地方", "130010", kind("天気", "<WeatherPart>${word(1, "くもり時々雨")}${word(2, "晴れ")}</WeatherPart>")) +
                area("大島", "130020", kind("天気", "<WeatherPart>${word(1, "雨")}${word(2, "くもり")}</WeatherPart>")),
        ) + series(
            time(1, "2026-12-30T00:00", "PT6H") + time(2, "2026-12-30T06:00", "PT6H") + time(3, "2026-12-30T12:00", "PT6H"),
            area("東京地方", "130010", kind("降水確率", chance(1, "") + chance(2, "20") + chance(3, "70"))),
        ) + series(
            time(1, "2026-12-30T09:00", "PT9H") + time(2, "2026-12-31T00:00", "PT9H"),
            station("東京", "44132", kind("日中の最高気温", degree(1, "日中の最高気温", "12")) + kind("朝の最低気温", degree(2, "朝の最低気温", "4"))),
        ) + series(
            time(1, "2026-12-30T12:00", "PT3H") + time(2, "2026-12-30T15:00", "PT3H"),
            area("東京地方", "130010", kind("３時間内卓越天気", "<WeatherPart>${word(1, "くもり")}${word(2, "雨")}</WeatherPart>")),
        ),
    )
    private val week = report(
        series(
            time(1, "2026-12-31T00:00", "P1D") + time(2, "2027-01-01T00:00", "P1D"),
            area("東京地方", "130010", kind("天気", "<WeatherPart>${word(1, "雪")}${word(2, "くもり一時雪")}</WeatherPart>") + kind("降水確率", chance(1, "") + chance(2, "50"))) +
                station("東京", "44132", kind("最低気温", degree(2, "最低気温", "1")) + kind("最高気温", degree(2, "最高気温", "8"))),
        ),
    )

    private fun base(): Weather {
        val hours = (0 until 72).map { Hour(day.atStartOfDay().plusHours(it.toLong()), 9.0, Sky.RAIN, 90, 2.0) }
        return Weather(ZoneId.of("Asia/Tokyo"), 9.0, 50, 3.0, Sky.CLOUDY, hours, (0L until 4).map { Day(day.plusDays(it), Sky.FOG, 30.0, 20.0, 5, null, null) })
    }

    @Test
    fun officialForecastReplacesWhatItCovers() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            // 一覧に書かれた気象庁のアドレスを、試験用のサーバーへ向ける。
            val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
                val url = chain.request().url.newBuilder().scheme("http").host(server.hostName).port(server.port).build()
                chain.proceed(chain.request().newBuilder().url(url).build())
            }.build()
            val at = "https://www.data.jma.go.jp/developer/xml/data"
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = request.url.encodedPath.let { path ->
                    when {
                        "regular_l" in path -> MockResponse(body = "<id>$at/20261229200000_0_VPFD51_130000.xml</id><id>$at/20261229210000_0_VPFD51_130000.xml</id><id>$at/20261229220000_0_VPFD51_140000.xml</id><id>$at/20261229200000_0_VPFW50_130000.xml</id>")
                        "20261229210000_0_VPFD51_130000" in path -> MockResponse(body = soon)
                        "VPFW50_130000" in path -> MockResponse(body = week)
                        else -> MockResponse(code = 404)
                    }
                }
            }
            val jma = JmaWeather(Http(client))
            val got = jma.forecast(tokyo)
            assertEquals(listOf("東京地方", "大島"), got.areas.map { it.name })
            val w = got.over(base(), "", "")
            assertEquals(listOf("くもり時々雨", "晴れ", "くもり一時雪", "霧"), w.days.map { it.label })
            assertEquals(listOf(12.0, 30.0, 8.0, 30.0), w.days.map { it.high })
            assertEquals(listOf(20.0, 4.0, 1.0, 20.0), w.days.map { it.low })
            assertEquals(listOf(70, 5, 50, 5), w.days.map { it.chance })
            // 3時間ごとの予報がある時間は気象庁、ない時間はもとのまま。
            assertEquals(Sky.CLOUDY, w.hours[13].sky)
            assertEquals(70, w.hours[13].chance)
            assertEquals(Sky.RAIN, w.hours[16].sky)
            assertEquals(20, w.hours[8].chance)
            assertEquals(90, w.hours[40].chance)
            assertEquals("いまの気温は発表されない", 9.0, w.temperature, 0.0)
            // 選んだ区域の予報になる。
            assertEquals("雨", got.over(base(), "130020", "").days.first().label)
            // 1時間のうちは読み直さない。
            val asked = server.requestCount
            jma.forecast(tokyo)
            assertEquals(asked, server.requestCount)
            try {
                jma.forecast(JmaOffice("270000", "大阪府"))
                fail("一覧にないはず")
            } catch (e: SourceException) {
                assertTrue("大阪府" in e.message!!)
            }
        }
    }

    @Test
    fun wordsBecomePictures() {
        val expected = mapOf(
            "晴れ" to Sky.SUNNY, "晴れ時々くもり" to Sky.PARTLY, "くもり時々晴れ" to Sky.PARTLY, "くもり時々雨" to Sky.RAIN, "晴れ後雨" to Sky.RAIN, "くもり一時雨" to Sky.CLOUDY,
            "雨のち晴れ" to Sky.RAIN, "雪" to Sky.SNOW, "雨か雪" to Sky.RAIN, "雷雨" to Sky.THUNDER, "くもり" to Sky.CLOUDY,
        )
        for ((words, sky) in expected) assertEquals(words, sky, JmaWords.sky(words))
    }

    @Test
    fun placesBelongToTheirOffice() {
        fun office(prefecture: String, latitude: Double, longitude: Double) = JmaWeather.office(prefecture, Place("x", latitude, longitude))?.code
        assertEquals("130000", office("東京都", 35.6, 139.7))
        assertEquals("020000", office("青森県", 40.8, 140.7))
        assertEquals("450000", office("宮崎県", 31.9, 131.4))
        assertEquals("016000", office("北海道", 43.06, 141.35))
        assertEquals("017000", office("北海道", 41.77, 140.73))
        assertEquals("十勝は釧路といっしょに発表される", "014100", office("北海道", 42.92, 143.2))
        assertEquals("奄美は鹿児島といっしょに発表される", "460100", office("鹿児島県", 28.38, 129.49))
        assertEquals("474000", office("沖縄県", 24.34, 124.16))
        assertNull(office("", 48.8, 2.3))
    }

    /** 選んでいないときは、場所に近い区域と地点になる。 */
    @Test
    fun theNearestAreaIsTheFirstChoice() {
        fun near(prefecture: String, latitude: Double, longitude: Double): Pair<String, String> {
            val place = Place("x", latitude, longitude)
            return JmaSpot.nearest(JmaWeather.office(prefecture, place)!!, place)!!.let { it.area to it.station }
        }
        assertEquals("130010" to "44132", near("東京都", 35.61, 139.73))
        assertEquals("130030" to "44263", near("東京都", 33.11, 139.79))
        assertEquals("電文では熊谷が先に並ぶ", "110010" to "43241", near("埼玉県", 35.86, 139.65))
        assertEquals("460040" to "88837", near("鹿児島県", 28.38, 129.49))
        assertEquals("014030" to "20432", near("北海道", 42.92, 143.2))
        assertEquals("011000" to "11016", near("北海道", 45.4, 141.7))
        assertEquals("100010" to "42251", near("群馬県", 36.39, 139.06))
        assertEquals("200030" to "48767", near("長野県", 35.51, 137.82))
        assertEquals("370000" to "72086", near("香川県", 34.3, 134.0))
    }

    @Test
    fun theNextHourOfRainIsReadAndSaid() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse(
                    body = """{"ResultInfo":{"Count":1},"Feature":[{"Id":"1","Property":{"WeatherAreaCode":4410,"WeatherList":{"Weather":[{"Type":"observation","Date":"202612301030","Rainfall":0.0},{"Type":"forecast","Date":"202612301040","Rainfall":0.0},{"Type":"forecast","Date":"202612301050","Rainfall":1.25}]}}}]}""",
                ),
            )
            val spots = YahooRain(Http(), server.url("/weather").toString()).soon(Place("x", 35.6, 139.7), " my-id ")
            assertEquals(RainSpot(LocalDateTime.of(2026, 12, 30, 10, 50), 1.25), spots.last())
            val asked = server.takeRequest().url
            assertEquals("139.7,35.6", asked.queryParameter("coordinates"))
            assertEquals("my-id", asked.queryParameter("appid"))
            assertEquals("20分ほどで雨", SoonWords.of(spots, LocalDateTime.of(2026, 12, 30, 10, 30)))
        }
        val now = LocalDateTime.of(2026, 12, 30, 10, 30)
        fun words(vararg mm: Double) = SoonWords.of(mm.mapIndexed { i, v -> RainSpot(now.plusMinutes(i * 10L), v) }, now)
        assertEquals("1時間は降らない", words(0.0, 0.1, 0.0))
        assertEquals("1時間は降りつづく", words(2.0, 1.0))
        assertEquals("あと20分ほどでやむ", words(2.0, 1.0, 0.0))
        assertNull(words(1.0))
        assertNull("古い値では言わない", SoonWords.of(listOf(RainSpot(now.minusHours(2), 1.0), RainSpot(now.minusHours(1), 1.0)), now))
    }

    /** 前の版の設定には、情報源の欄がない。 */
    @Test
    fun oldSettingsKeepOpenMeteo() {
        val old = LumaJson.decodeFromString<Settings>("""{"place":{"name":"品川区","latitude":35.6,"longitude":139.7}}""")
        assertEquals(WeatherSource.OPEN_METEO, old.weather.source)
        assertEquals("品川区", old.place.name)
    }
}
