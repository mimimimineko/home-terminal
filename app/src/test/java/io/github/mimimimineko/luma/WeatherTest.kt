package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Hour
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.OpenMeteo
import io.github.mimimimineko.luma.data.RainWords
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.SunTimes
import io.github.mimimimineko.luma.data.TimeOfDay
import io.github.mimimimineko.luma.data.Weather
import io.github.mimimimineko.luma.data.timeOfDay
import io.github.mimimimineko.luma.model.Place
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val now = LocalDateTime.of(2026, 12, 26, 14, 32)

    private fun weather(vararg rain: Pair<Int, Double>): Weather {
        val wet = rain.toMap()
        val hours = (0 until 48).map {
            val mm = wet[it] ?: 0.0
            Hour(now.toLocalDate().atStartOfDay().plusHours(it.toLong()), 9.0, if (mm > 0) Sky.RAIN else Sky.CLOUDY, 0, mm)
        }
        return Weather(tokyo, 9.0, 50, 3.0, Sky.CLOUDY, hours, emptyList())
    }

    @Test
    fun rainIsDescribedInWords() {
        assertEquals("雨の心配なし", RainWords.of(weather(), now))
        assertEquals("16時ごろから雨", RainWords.of(weather(16 to 1.0), now))
        assertEquals("16時ごろまで雨", RainWords.of(weather(14 to 1.0, 15 to 2.0), now))
        assertEquals("過ぎた雨は言わない", "雨の心配なし", RainWords.of(weather(10 to 5.0, 13 to 1.0), now))
        assertTrue(RainWords.expected(weather(20 to 1.0), now))
    }

    @Test
    fun hoursStartFromTheCurrentHour() {
        assertEquals(14, weather().hoursFrom(now).first().time.hour)
        assertEquals(15, weather().hoursFrom(now.withHour(15).withMinute(0)).first().time.hour)
    }

    @Test
    fun forecastIsReadAndGapsAreSkipped() = runTest {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse(
                    body = """{"timezone":"Asia/Tokyo","current":{"time":"2026-12-26T14:30","interval":900,"temperature_2m":9.2,"relative_humidity_2m":58,"weather_code":3,"wind_speed_10m":3.1},
                    "hourly":{"time":["2026-12-26T14:00","2026-12-26T15:00","2026-12-26T16:00"],"temperature_2m":[9.2,8.9,null],"weather_code":[3,61,61],"precipitation_probability":[10,70,null],"precipitation":[0.0,1.2,null]},
                    "daily":{"time":["2026-12-26"],"weather_code":[61],"temperature_2m_max":[11.0],"temperature_2m_min":[3.0],"precipitation_probability_max":[80]}}""",
                ),
            )
            val api = OpenMeteo(Http(), server.url("/v1/forecast").toString())
            val w = api.forecast(Place("東京", 35.68, 139.76))
            assertEquals(Sky.CLOUDY, w.sky)
            assertEquals("気温の無い時間は捨てる", 2, w.hours.size)
            assertEquals(1.2, w.hours[1].millimeters, 0.0)
            assertEquals(11.0, w.day(LocalDate.of(2026, 12, 26))!!.high, 0.0)
            val url = server.takeRequest().url
            assertEquals("auto", url.queryParameter("timezone"))
            assertEquals("35.68", url.queryParameter("latitude"))
        }
    }

    @Test
    fun sunTimesMatchTheAlmanac() {
        // 国立天文台の東京の値: 12月26日 6:48 / 16:33、6月21日 4:25 / 19:00
        assertNear(LocalTime.of(6, 48), sun(2026, 12, 26).rise!!.toLocalTime())
        assertNear(LocalTime.of(16, 33), sun(2026, 12, 26).set!!.toLocalTime())
        assertNear(LocalTime.of(4, 25), sun(2026, 6, 21).rise!!.toLocalTime())
        assertNear(LocalTime.of(19, 0), sun(2026, 6, 21).set!!.toLocalTime())
        assertEquals(LocalDate.of(2026, 6, 21), sun(2026, 6, 21).rise!!.toLocalDate())
        assertNull("極夜", SunTimes.of(LocalDate.of(2026, 12, 21), 78.2, 15.6, ZoneId.of("Europe/Oslo")).rise)
    }

    @Test
    fun timeOfDayFollowsTheSun() {
        val times = sun(2026, 12, 26)
        fun at(h: Int, m: Int) = times.timeOfDay(LocalDate.of(2026, 12, 26).atTime(h, m).atZone(tokyo))
        assertEquals(TimeOfDay.NIGHT, at(5, 0))
        assertEquals(TimeOfDay.MORNING, at(7, 0))
        assertEquals(TimeOfDay.DAY, at(12, 0))
        assertEquals(TimeOfDay.EVENING, at(16, 20))
        assertEquals(TimeOfDay.NIGHT, at(18, 0))
    }

    private fun sun(y: Int, m: Int, d: Int) = SunTimes.of(LocalDate.of(y, m, d), 35.6581, 139.7414, tokyo)

    private fun assertNear(expected: LocalTime, actual: LocalTime) =
        assertTrue("$expected のはずが $actual", Duration.between(expected, actual).abs() <= Duration.ofMinutes(2))
}
