package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Place
import java.text.Normalizer
import kotlin.math.cos
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 端末の中に持つ、日本の市区町村の一覧(res/raw/municipalities.tsv、作り方は tools/municipalities.py)。
 *
 * Open-Meteo の地名検索は日本の区や町に弱く、別の県の似た地名を返すことがあるので、先にこちらで探す。
 */
class Municipalities(lines: List<String>) {
    private class Entry(val prefecture: String, val city: String, val kana: String, val latitude: Double, val longitude: Double) {
        /** 「中央区」「葉山町」のように、市や郡を付けずに呼ぶ名前。 */
        val short = city.replace(Regex("^.+?[市郡](?=.+[区町村]$)"), "")

        fun place() = Place("$city、$prefecture", latitude, longitude)
    }

    private val entries = lines.filter { it.isNotBlank() }.map { line ->
        val (prefecture, city, kana, latitude, longitude) = line.split('\t')
        Entry(prefecture, city, kana, latitude.toDouble(), longitude.toDouble())
    }

    fun search(text: String): List<Place> {
        val query = normalize(text)
        if (query.isEmpty()) return emptyList()
        return entries.mapNotNull { e -> rank(e, query)?.let { it to e } }
            .sortedBy { it.first }
            .take(LIMIT)
            .map { it.second.place() }
    }

    /** [place] がある都道府県。日本の外なら null。 */
    fun prefecture(place: Place): String? {
        fun far(e: Entry) = hypot(e.latitude - place.latitude, (e.longitude - place.longitude) * cos(Math.toRadians(place.latitude)))
        return entries.minByOrNull(::far)?.takeIf { far(it) < FAR }?.prefecture
    }

    /** 小さいほど近い。合わなければ null。 */
    private fun rank(e: Entry, query: String): Int? {
        val full = normalize(e.prefecture + e.city)
        val city = normalize(e.city)
        val short = normalize(e.short)
        return when {
            query == full || query == city || query == e.kana -> 0
            // 「横浜」は、青森県の横浜町より先に横浜市を出す。
            query == bare(city) || query == bareKana(e.kana) -> 1
            query == short || query == bare(short) -> 2
            query == e.prefecture || query == e.prefecture.dropLast(1) -> 3
            city.startsWith(query) || short.startsWith(query) || e.kana.startsWith(query) -> 4
            query in full -> 5
            // 「品川区大崎」のように、町名まで入れたとき。
            query.startsWith(full) || query.startsWith(city) -> 6
            else -> null
        }
    }

    private fun bare(name: String) = if (name.length > 2) name.dropLast(1) else name
    private fun bareKana(kana: String) = kana.removeSuffix("ちょう").removeSuffix("まち").removeSuffix("むら").removeSuffix("そん").removeSuffix("し").removeSuffix("く")

    /** 全角と半角、空白、カタカナ、「ヶ」と「ケ」の違いで外れないようにそろえる。 */
    private fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)
        .filterNot { it.isWhitespace() || it == '、' || it == ',' }
        .map { if (it in 'ァ'..'ヶ') it - 0x60 else it }
        .joinToString("")
        .replace('ゖ', 'け')

    private companion object {
        const val LIMIT = 40

        /** 緯度1度は、およそ111キロ。 */
        const val FAR = 0.6
    }
}

/** 場所を名前で探す。日本の市区町村になければ、海外の都市などを Open-Meteo で探す。 */
class PlaceFinder(private val openMeteo: OpenMeteo, readLines: () -> List<String>) {
    private val municipalities by lazy { Municipalities(readLines()) }

    suspend fun prefecture(place: Place): String? = withContext(Dispatchers.IO) { municipalities.prefecture(place) }

    suspend fun search(name: String): List<Place> =
        withContext(Dispatchers.IO) { municipalities.search(name) }.ifEmpty { openMeteo.search(name) }
}
