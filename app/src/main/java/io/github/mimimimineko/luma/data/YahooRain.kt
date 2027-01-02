package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Place
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl

/** ある時刻の雨の強さ。1時間あたりのミリ。 */
data class RainSpot(val time: LocalDateTime, val millimeters: Double)

/** これから1時間の雨をことばにする。 */
object SoonWords {
    /** 雨と呼ぶ強さ。これより弱いものは、傘がいらないことが多い。 */
    private const val WET = 0.3

    /** 1時間のうちに変わりがなければ、そのことを言う。見られる値がなければ null。 */
    fun of(spots: List<RainSpot>, now: LocalDateTime): String? {
        val ahead = spots.filter { it.time.isAfter(now.minusMinutes(10)) }.sortedBy { it.time }
        if (ahead.size < 2) return null
        val wet = ahead.first().millimeters >= WET
        val turn = ahead.firstOrNull { (it.millimeters >= WET) != wet }
        val minutes = turn?.let { java.time.Duration.between(now, it.time).toMinutes().coerceAtLeast(1) }
        return when {
            wet && minutes == null -> "1時間は降りつづく"
            wet -> "あと${minutes}分ほどでやむ"
            minutes == null -> "1時間は降らない"
            else -> "${minutes}分ほどで雨"
        }
    }
}

/**
 * Yahoo!デベロッパーネットワークの気象情報API。分かるのは、いまから1時間先までの雨の強さだけ。
 * 本人の Client ID が要り、届いた値の保存は禁止されているので、画面に出すあいだだけ持つ。
 */
class YahooRain(private val http: Http, private val url: String = "https://map.yahooapis.jp/weather/V1/place") {
    suspend fun soon(place: Place, id: String): List<RainSpot> {
        val address = url.toHttpUrl().newBuilder()
            .addQueryParameter("coordinates", "${place.longitude},${place.latitude}")
            .addQueryParameter("output", "json")
            .addQueryParameter("interval", "5")
            .addQueryParameter("appid", id.trim())
            .build()
        val text = http.get(address)
        return reading {
            LumaJson.decodeFromString<Reply>(text).features.firstOrNull()?.property?.list?.weather
                ?.mapNotNull { w -> time(w.date)?.let { RainSpot(it, w.rainfall) } } ?: throw SourceException("Yahoo!の返事に雨の値がありません")
        }
    }

    @Serializable
    private data class Reply(@SerialName("Feature") val features: List<Feature> = emptyList())

    @Serializable
    private data class Feature(@SerialName("Property") val property: Property)

    @Serializable
    private data class Property(@SerialName("WeatherList") val list: WeatherList)

    @Serializable
    private data class WeatherList(@SerialName("Weather") val weather: List<Spot> = emptyList())

    @Serializable
    private data class Spot(@SerialName("Date") val date: String, @SerialName("Rainfall") val rainfall: Double = 0.0)

    companion object {
        const val SECRET = "YAHOO"
        const val CREDIT = "Webサービス by Yahoo! JAPAN"
        const val CREDIT_URL = "https://developer.yahoo.co.jp/sitemap/"
        private val FORM = DateTimeFormatter.ofPattern("yyyyMMddHHmm")
        private fun time(text: String) = try {
            LocalDateTime.parse(text, FORM)
        } catch (e: DateTimeParseException) {
            null
        }
    }
}
