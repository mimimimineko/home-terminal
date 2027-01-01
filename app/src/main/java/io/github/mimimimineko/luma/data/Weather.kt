package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Place
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl

enum class Sky(val label: String) {
    SUNNY("晴れ"), PARTLY("晴れ時々くもり"), CLOUDY("くもり"), FOG("霧"), RAIN("雨"), SNOW("雪"), THUNDER("雷雨");

    val wet get() = this == RAIN || this == SNOW || this == THUNDER

    companion object {
        /** WMO の天気コード。 */
        fun of(code: Int): Sky = when (code) {
            0, 1 -> SUNNY
            2 -> PARTLY
            3 -> CLOUDY
            45, 48 -> FOG
            in 51..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> THUNDER
            else -> CLOUDY
        }
    }
}

data class Hour(val time: LocalDateTime, val temperature: Double, val sky: Sky, val chance: Int?, val millimeters: Double)
data class Day(val date: LocalDate, val sky: Sky, val high: Double, val low: Double, val chance: Int?, val uv: Double? = null, val rain: Double? = null, val words: String? = null) {
    /** 発表されたことばがあれば、そのまま使う。 */
    val label: String get() = words ?: sky.label
}

data class Weather(
    val zone: ZoneId,
    val temperature: Double,
    val humidity: Int?,
    val wind: Double?,
    val sky: Sky,
    val hours: List<Hour>,
    val days: List<Day>,
    /** 体感温度。 */
    val feels: Double? = null,
    /** 風の吹いてくる向き。北が 0 で、時計まわりの角度。 */
    val windFrom: Int? = null,
    val pressure: Double? = null,
    /** 気象庁の予報を重ねたときの、そのもとの予報。 */
    val official: JmaForecast? = null,
    /** これから1時間の雨。Yahoo! を使うときだけ入る。 */
    val soon: List<RainSpot> = emptyList(),
) {
    fun hoursFrom(now: LocalDateTime): List<Hour> = hours.filter { !it.time.plusHours(1).isBefore(now) && it.time.plusHours(1) != now }

    fun day(date: LocalDate): Day? = days.firstOrNull { it.date == date }
}

/** これから12時間の雨をことばにする。 */
object RainWords {
    private const val LOOK_AHEAD = 12

    fun of(weather: Weather, now: LocalDateTime): String {
        val hours = weather.hoursFrom(now).take(LOOK_AHEAD)
        if (hours.isEmpty()) return "予報がありません"
        fun name(h: Hour) = if (h.sky == Sky.SNOW) "雪" else "雨"
        if (falls(hours.first())) {
            val end = hours.firstOrNull { !falls(it) } ?: return "しばらく${name(hours.first())}"
            return "${end.time.hour}時ごろまで${name(hours.first())}"
        }
        val start = hours.firstOrNull(::falls) ?: return "雨の心配なし"
        return "${start.time.hour}時ごろから${name(start)}"
    }

    fun expected(weather: Weather, now: LocalDateTime) = weather.hoursFrom(now).take(LOOK_AHEAD).any(::falls)

    fun falls(h: Hour) = h.millimeters >= 0.3 || (h.sky.wet && (h.chance ?: 100) >= 50)
}

/** Open-Meteo。鍵なしで使えるのは非商用のみ。データは CC BY 4.0 なので設定画面に出典を出している。 */
class OpenMeteo(
    private val http: Http,
    private val forecastUrl: String = "https://api.open-meteo.com/v1/forecast",
    private val searchUrl: String = "https://geocoding-api.open-meteo.com/v1/search",
) {
    suspend fun forecast(place: Place): Weather {
        val url = forecastUrl.toHttpUrl().newBuilder()
            .addQueryParameter("latitude", place.latitude.toString())
            .addQueryParameter("longitude", place.longitude.toString())
            .addQueryParameter("current", "temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m,apparent_temperature,pressure_msl")
            .addQueryParameter("hourly", "temperature_2m,weather_code,precipitation_probability,precipitation")
            .addQueryParameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,uv_index_max")
            .addQueryParameter("wind_speed_unit", "ms")
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("forecast_days", "7")
            .build()
        val text = http.get(url)
        return reading { LumaJson.decodeFromString<Forecast>(text).toWeather() }
    }

    suspend fun search(name: String): List<Place> {
        val url = searchUrl.toHttpUrl().newBuilder()
            .addQueryParameter("name", name.trim())
            .addQueryParameter("count", "8")
            .addQueryParameter("language", "ja")
            .build()
        val text = http.get(url)
        return reading {
            LumaJson.decodeFromString<SearchResult>(text).results.map {
                Place(listOfNotNull(it.name, it.admin1?.takeIf { a -> a != it.name }).joinToString("、"), it.latitude, it.longitude)
            }
        }
    }

    @Serializable
    private data class SearchResult(val results: List<Hit> = emptyList()) {
        @Serializable
        data class Hit(val name: String, val latitude: Double, val longitude: Double, val admin1: String? = null)
    }

    @Serializable
    private data class Forecast(val timezone: String, val current: Current, val hourly: Hourly, val daily: Daily) {
        @Serializable
        data class Current(
            @SerialName("temperature_2m") val temperature: Double,
            @SerialName("relative_humidity_2m") val humidity: Double? = null,
            @SerialName("weather_code") val code: Int,
            @SerialName("wind_speed_10m") val wind: Double? = null,
            @SerialName("wind_direction_10m") val windFrom: Double? = null,
            @SerialName("apparent_temperature") val feels: Double? = null,
            @SerialName("pressure_msl") val pressure: Double? = null,
        )

        @Serializable
        data class Hourly(
            val time: List<String>,
            @SerialName("temperature_2m") val temperature: List<Double?>,
            @SerialName("weather_code") val code: List<Int?>,
            @SerialName("precipitation_probability") val chance: List<Int?> = emptyList(),
            val precipitation: List<Double?> = emptyList(),
        )

        @Serializable
        data class Daily(
            val time: List<String>,
            @SerialName("weather_code") val code: List<Int?>,
            @SerialName("temperature_2m_max") val high: List<Double?>,
            @SerialName("temperature_2m_min") val low: List<Double?>,
            @SerialName("precipitation_probability_max") val chance: List<Int?> = emptyList(),
            @SerialName("precipitation_sum") val rain: List<Double?> = emptyList(),
            @SerialName("uv_index_max") val uv: List<Double?> = emptyList(),
        )

        fun toWeather() = Weather(
            zone = ZoneId.of(timezone),
            temperature = current.temperature,
            humidity = current.humidity?.toInt(),
            wind = current.wind,
            sky = Sky.of(current.code),
            hours = hourly.time.mapIndexedNotNull { i, t ->
                Hour(
                    LocalDateTime.parse(t),
                    hourly.temperature.getOrNull(i) ?: return@mapIndexedNotNull null,
                    Sky.of(hourly.code.getOrNull(i) ?: return@mapIndexedNotNull null),
                    hourly.chance.getOrNull(i),
                    hourly.precipitation.getOrNull(i) ?: 0.0,
                )
            },
            days = daily.time.mapIndexedNotNull { i, t ->
                Day(
                    LocalDate.parse(t),
                    Sky.of(daily.code.getOrNull(i) ?: return@mapIndexedNotNull null),
                    daily.high.getOrNull(i) ?: return@mapIndexedNotNull null,
                    daily.low.getOrNull(i) ?: return@mapIndexedNotNull null,
                    daily.chance.getOrNull(i),
                    daily.uv.getOrNull(i),
                    daily.rain.getOrNull(i),
                )
            },
            feels = current.feels,
            windFrom = current.windFrom?.toInt(),
            pressure = current.pressure,
        )
    }
}
