package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.Municipalities
import io.github.mimimimineko.luma.data.OpenMeteo
import io.github.mimimimineko.luma.data.PlaceFinder
import java.io.File
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesTest {
    private val lines = File("src/main/res/raw/municipalities.tsv").readLines()
    private val places = Municipalities(lines)

    private fun names(query: String) = places.search(query).map { it.name }

    @Test
    fun shinagawaIsInTokyo() {
        for (query in listOf("品川区", "品川", "東京都品川区", "東京都 品川区", "しながわく", "シナガワ", "品川区大崎")) {
            val first = places.search(query).first()
            assertEquals(query, "品川区、東京都", first.name)
            assertEquals(35.61, first.latitude, 0.05)
            assertEquals(139.73, first.longitude, 0.05)
        }
        assertEquals(listOf("品川区、東京都"), names("品川区"))
    }

    @Test
    fun everyMunicipalityIsFoundByItsOwnName() {
        val wrong = lines.map { it.split('\t') }.filter { (prefecture, city) -> names(prefecture + city).firstOrNull() != "$city、$prefecture" }
        assertTrue(wrong.toString(), wrong.isEmpty())
        assertEquals(47, lines.map { it.substringBefore('\t') }.distinct().size)
        assertTrue("日本の中にある", lines.map { it.split('\t') }.all { it[3].toDouble() in 24.0..46.0 && it[4].toDouble() in 122.0..146.0 })
    }

    @Test
    fun sameNamesAreAllOffered() {
        assertEquals(listOf("府中市、東京都", "府中市、広島県"), names("府中市"))
        assertEquals("横浜市、神奈川県", names("横浜").first())
        assertEquals("京都市、京都府", names("京都").first())
        assertTrue(names("中央区").toString(), names("中央区").containsAll(listOf("中央区、東京都", "札幌市中央区、北海道", "大阪市中央区、大阪府")))
        assertEquals("足柄下郡箱根町、神奈川県", names("箱根町").first())
        assertEquals("千代田区、東京都", names("東京都").first())
        assertTrue(names("").isEmpty())
    }

    @Test
    fun placesAbroadAreAskedOnline() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse(body = """{"results":[{"name":"パリ","latitude":48.85,"longitude":2.35,"admin1":"イル＝ド＝フランス"}]}"""))
            val finder = PlaceFinder(OpenMeteo(Http(), searchUrl = server.url("/v1/search").toString())) { lines }
            assertEquals("品川区、東京都", finder.search("品川区").single().name)
            assertEquals("市区町村の検索では外へ問い合わせない", 0, server.requestCount)
            assertEquals("パリ、イル＝ド＝フランス", finder.search("パリ").single().name)
        }
    }
}
