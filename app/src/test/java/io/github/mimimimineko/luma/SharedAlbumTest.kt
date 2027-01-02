package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Album
import io.github.mimimimineko.luma.data.FrameOptions
import io.github.mimimimineko.luma.data.FrameSource
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.Medium
import io.github.mimimimineko.luma.data.SharedAlbum
import io.github.mimimimineko.luma.data.SourceException
import io.github.mimimimineko.luma.data.YouTubeLink
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.ui.item.page
import java.io.File
import java.net.URLDecoder
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SharedAlbumTest {
    @get:Rule val folder = TemporaryFolder()

    private fun photo(id: String) = """["$id",["https://lh3.googleusercontent.com/pw/$id",4032,3024,null,[1]],1700000000000,"x",32400000,1700000000001,null,{"15":1}]"""
    private fun film(id: String) = """["$id",["https://lh3.googleusercontent.com/pw/$id",1920,1080],1700000000000,"x",32400000,1700000000001,null,{"76647426":[12000,1,1920,1080]}]"""
    private fun data(next: String?, vararg items: String) = """[null,[${items.joinToString(",")}],${if (next == null) "null" else "\"$next\""},["ALBUM","夏の旅] \"海\"",[1,2]]]"""
    private fun html(data: String) = """<html><script>AF_initDataCallback({key: 'ds:0', hash: '1', data:[["ほか",[1]]], sideChannel: {}});</script>
        <script>AF_initDataCallback({key: 'ds:1', hash: '2', data:$data, sideChannel: {}});</script></html>"""

    private fun MockWebServer.page(body: String) = enqueue(MockResponse.Builder().body(body).build())
    private fun MockWebServer.to(path: String) = enqueue(MockResponse.Builder().code(302).addHeader("Location", url(path)).build())

    @Test
    fun readsEveryPageOfAnAlbum(): Unit = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.to("/share/ALBUM?key=KEY")
            server.page(html(data("NEXT", photo("a"), film("b"))))
            val rest = data(null, photo("b"), photo("c")).replace("\\", "\\\\").replace("\"", "\\\"")
            server.page(""")]}'

[["wrb.fr","snAcKc","$rest",null,null,null,"generic"],["di",12]]""")
            val album = SharedAlbum(Http(), server.url("/more")).read(server.url("/short"))
            assertEquals("夏の旅] \"海\"", album.title)
            assertEquals(listOf("a", "b", "c"), album.media.map { it.id })
            assertEquals(Medium("a", false, url = "https://lh3.googleusercontent.com/pw/a"), album.media[0])
            server.takeRequest()
            server.takeRequest()
            val asked = server.takeRequest()
            assertEquals("f.req=[[[\"snAcKc\",\"[\\\"ALBUM\\\",\\\"NEXT\\\",null,\\\"KEY\\\"]\"]]]", URLDecoder.decode(asked.body!!.utf8(), "UTF-8"))
        }
    }

    @Test
    fun tellsFilmsFromPhotos(): Unit = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.page(html(data(null, photo("a"), film("b"))))
            val album = SharedAlbum(Http()).read(server.url("/share/ALBUM?key=KEY"))
            assertEquals(listOf(false, true), album.media.map { it.film })
            assertEquals("「夏の旅] \"海\"」 写真1枚、動画1本", album.words)
        }
    }

    @Test
    fun aSinglePhotoShareIsReadAsAnAlbum(): Unit = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.to("/share/ALBUM/photo/P?key=KEY")
            server.page("<html>1枚だけのページ</html>")
            server.page(html(data(null, photo("p"))))
            assertEquals(1, SharedAlbum(Http()).read(server.url("/short")).media.size)
            repeat(2) { server.takeRequest() }
            assertEquals("/share/ALBUM?key=KEY", server.takeRequest().target)
        }
    }

    @Test
    fun saysWhyAnAlbumCannotBeRead() {
        fun failure(answer: MockResponse) = MockWebServer().use { server ->
            server.start()
            server.enqueue(answer)
            assertThrows(SourceException::class.java) { runBlocking { SharedAlbum(Http()).read(server.url("/x")) } }.message!!
        }
        assertTrue("共有が終わって" in failure(MockResponse.Builder().code(404).build()))
        assertTrue("読み取れません" in failure(MockResponse.Builder().body("<html>ログイン</html>").build()))
    }

    @Test
    fun picturesFromElsewhereAreNotLoaded() {
        assertNull(SharedAlbum.first(html(data(null, photo("a").replace("lh3.googleusercontent.com", "example.com")))))
    }

    @Test
    fun onlyGooglePhotosLinksAreRead() {
        assertEquals("https://photos.app.goo.gl/AbC123", SharedAlbum.link("旅行の写真です https://photos.app.goo.gl/AbC123 見てね").toString())
        assertNotNull(SharedAlbum.link("https://photos.google.com/share/AF1Q?key=abc"))
        assertNotNull(SharedAlbum.link("photos.app.goo.gl/AbC123"))
        for (bad in listOf("", "https://photos.app.goo.gl/", "http://photos.app.goo.gl/a", "https://photos.google.com/album/x", "https://example.com/share/x", "写真")) assertNull(bad, SharedAlbum.link(bad))
    }

    @Test
    fun youTubeLinksOfEveryShape() {
        val id = "dQw4w9WgXcQ"
        val list = "PLabcdefghijklmnop"
        for (text in listOf("https://youtu.be/$id?si=xyz", "https://www.youtube.com/watch?v=$id&t=10s", "https://m.youtube.com/shorts/$id", "https://www.youtube.com/live/$id?feature=share", "見て https://youtu.be/$id", "youtu.be/$id"))
            assertEquals(text, YouTubeLink(id, null), YouTubeLink.of(text))
        assertEquals(YouTubeLink(null, list), YouTubeLink.of("https://www.youtube.com/playlist?list=$list"))
        assertEquals(YouTubeLink(id, list), YouTubeLink.of("https://www.youtube.com/watch?v=$id&list=$list"))
        for (bad in listOf("", "https://example.com/watch?v=$id", "https://youtu.be/", "https://www.youtube.com/watch?v=');alert(1)//", "https://www.youtube.com/@channel")) assertNull(bad, YouTubeLink.of(bad))
    }

    @Test
    fun thePlayerPageNamesTheAppAndStaysQuiet() {
        val one = page(YouTubeLink("dQw4w9WgXcQ", null), sound = false, origin = "https://app.example")
        assertTrue("videoId:'dQw4w9WgXcQ'" in one && "playlist:'dQw4w9WgXcQ'" in one && "mute:1" in one && "origin:'https://app.example'" in one)
        val many = page(YouTubeLink(null, "PLabcdefghijklmnop"), sound = true, origin = "https://app.example")
        assertTrue("list:'PLabcdefghijklmnop'" in many && "mute:1" !in many && "videoId" !in many)
    }

    @Test
    fun theSettingsKnowWhatTheFramesUse() {
        fun item(id: String, vararg options: Pair<String, String>) = Item(id, FrameOptions.KIND, 0, 0, 2, 2, options = mapOf(*options))
        val link = "https://photos.app.goo.gl/AbC"
        val files = item("a", FrameOptions.FILES to "p-1.jpg\nv-2")
        val album = item("b", FrameOptions.SOURCE to FrameSource.GOOGLE.id, FrameOptions.ALBUM to link, FrameOptions.FILES to "p-3.jpg")
        val config = LumaConfig(Board(scenes = listOf(Scene("s", "", 0, listOf(Screen("x", listOf(files, album)))))))
        assertEquals(setOf("p-1.jpg", "v-2", "p-3.jpg"), config.frameFiles)
        assertEquals(listOf(link), config.albums.map { it.toString() })
    }

    @Test
    fun aDownloadIsWholeOrNotThere(): Unit = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.page("12345")
            server.page("1234567890")
            val file = File(folder.root, "x")
            Http().download(server.url("/"), file, 5)
            assertEquals("12345", file.readText())
            file.delete()
            assertThrows(SourceException::class.java) { runBlocking { Http().download(server.url("/"), file, 5) } }
            assertFalse(file.exists())
            assertEquals(0, folder.root.list()!!.size)
        }
    }

    @Test
    fun countsAreInWords() = assertEquals("写真0枚", Album("", emptyList()).words)
}
