package io.github.mimimimineko.luma

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.mimimimineko.luma.data.Album
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.FrameMedia
import io.github.mimimimineko.luma.data.FrameOptions
import io.github.mimimimineko.luma.data.Medium
import io.github.mimimimineko.luma.data.SharedAlbum
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Face
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.ui.ScreenView
import io.github.mimimimineko.luma.ui.edit.EditorScreen
import io.github.mimimimineko.luma.ui.edit.EditorStart
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.LocalClock
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.theme.AppChrome
import io.github.mimimimineko.luma.ui.theme.NatureTheme
import java.io.File
import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class PhotoFrameTest {
    @get:Rule
    val compose = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val frames get() = FrameMedia.of(context)

    /** 上が空色、下が [ground] の、向きが分かる写真。 */
    private fun picked(name: String, width: Int, height: Int, ground: Int, orientation: Int? = null): Uri = File(context.cacheDir, name).let { f ->
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(image).run {
            drawColor(Color.rgb(140, 190, 220))
            drawRect(0f, height * 0.6f, width.toFloat(), height.toFloat(), Paint().apply { color = ground })
            drawCircle(width / 2f, height * 0.5f, minOf(width, height) * 0.2f, Paint().apply { color = Color.WHITE })
        }
        f.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (orientation != null) ExifInterface(f.path).run {
            setAttribute(ExifInterface.TAG_ORIENTATION, "$orientation")
            saveAttributes()
        }
        Uri.fromFile(f)
    }

    private fun options(vararg files: String) = mapOf(FrameOptions.FILES to FrameOptions.join(files.toList()), FrameOptions.SECONDS to "10")

    private fun show(data: BoardData, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { CompositionLocalProvider(LocalClock provides Clock.fixed(data.now.toInstant(), data.now.zone)) { AppChrome(content) } }
        settle()
    }

    /** 写真は裏で読むので、届いて、替わりきるまで待つ。 */
    private fun settle() = repeat(12) {
        compose.waitForIdle()
        Thread.sleep(40)
        compose.mainClock.advanceTimeBy(160)
    }

    private fun shoot(name: String) = compose.onRoot().captureRoboImage("build/screens/$name.png")

    @Test
    fun aPhotoIsShrunkKeptAndCleanedUp(): Unit = runBlocking {
        val name = frames.add(picked("big", 4000, 3000, Color.GREEN))
        frames.picture(FrameMedia.medium(name), 4000, 4000)!!.let { assertEquals(2048 to 1536, it.width to it.height) }
        assertTrue(frames.picture(FrameMedia.medium(name), 300, 300)!!.width <= 1024)
        frames.keepOnly(setOf(name))
        assertEquals(2048, frames.picture(FrameMedia.medium(name), 4000, 4000)?.width)
        frames.keepOnly(emptySet())
        assertNull(frames.picture(FrameMedia.medium(name), 300, 300))
        val text = Uri.fromFile(File(context.cacheDir, "text").apply { writeText("写真ではない") })
        assertThrows(IOException::class.java) { runBlocking { frames.add(text) } }
    }

    @Test
    fun aSidewaysPhotoStandsUp() = sideways()

    @Test
    @Config(sdk = [26])
    fun aSidewaysPhotoStandsUpOnAndroid8() = sideways()

    private fun sideways(): Unit = runBlocking {
        val name = frames.add(picked("side", 800, 600, Color.GREEN, ExifInterface.ORIENTATION_ROTATE_90))
        frames.picture(FrameMedia.medium(name), 800, 800)!!.let { assertEquals(600 to 800, it.width to it.height) }
    }

    @Test
    fun threeWaysToFrame() {
        val (tall, wide) = runBlocking { frames.add(picked("tall", 900, 1600, Color.rgb(90, 130, 80))) to frames.add(picked("wide", 1600, 900, Color.rgb(200, 170, 120))) }
        val items = listOf("fill", "fit", "paper").flatMapIndexed { i, view ->
            listOf(Item("$view-a", "photo", i * 4, 0, 4, 4, view, options = options(tall)), Item("$view-b", "photo", i * 4, 4, 4, 4, view, Item.TONE_CLEAR, options = options(wide)))
        }
        val data = Samples.data(sky = Sky.SUNNY)
        show(data) { ScreenView(items, NatureTheme, moodOf(Screen("s", items), 0, data), data) }
        compose.onAllNodesWithContentDescription("写真").assertCountEquals(6)
        shoot("photo-fits")
    }

    @Test
    fun photosTakeTurnsAndSkipWhatCannotBeRead() {
        val (a, b) = runBlocking { frames.add(picked("a", 800, 600, Color.RED)) to frames.add(picked("b", 800, 600, Color.BLUE)) }
        val item = Item("turn", "photo", 0, 0, 12, 8, "fill", options = options(a, "p-gone.jpg", b))
        val data = Samples.data(sky = Sky.SUNNY)
        show(data) { ScreenView(listOf(item), NatureTheme, moodOf(Screen("s", listOf(item)), 0, data), data) }
        fun ground() = File("build/screens/photo-turn.png").let { f ->
            shoot("photo-turn")
            android.graphics.BitmapFactory.decodeFile(f.path).getPixel(200, 700).let { if (Color.red(it) > Color.blue(it)) "赤" else "青" }
        }
        assertEquals("赤", ground())
        compose.mainClock.advanceTimeBy(10_000)
        settle()
        assertEquals("青", ground())
        compose.mainClock.advanceTimeBy(10_000)
        settle()
        assertEquals("赤", ground())
    }

    @Test
    fun whatIsMissingIsSaidInWords() {
        val link = "https://photos.app.goo.gl/AbC"
        val dead = "https://photos.app.goo.gl/Dead"
        fun item(x: Int, y: Int, vararg options: Pair<String, String>) = Item("$x-$y", "photo", x, y, 6, 4, "fill", options = mapOf(*options))
        val items = listOf(
            item(0, 0), item(6, 0, "source" to "google", "album" to dead), item(0, 4, "source" to "google", "album" to link), item(6, 4, "source" to "youtube"),
        )
        val data = Samples.data(sky = Sky.SUNNY).copy(albums = mapOf(SharedAlbum.link(dead)!! to Feed(error = "共有リンクを開けません"), SharedAlbum.link(link)!! to Feed()))
        show(data) { ScreenView(items, NatureTheme, moodOf(Screen("s", items), 0, data), data) }
        for (words in listOf("写真か動画を選んでください", "共有リンクを開けません", "アルバムを読んでいます", "YouTubeのリンクを入れてください")) compose.onNodeWithText(words).assertExists()
        shoot("photo-missing")
    }

    @Test
    fun aFrameCanMixPhotosAndWeather() {
        val name = runBlocking { frames.add(picked("mix", 1600, 900, Color.GREEN)) }
        val item = Item("mix", "weather", 0, 0, 6, 5, "detail", more = listOf(Face("photo", "fill", options(name))), turnSeconds = 30)
        val data = Samples.data(sky = Sky.SUNNY)
        show(data) { ScreenView(listOf(item), NatureTheme, moodOf(Screen("s", listOf(item)), 0, data), data, faceOf = { 1 }) }
        compose.onAllNodesWithContentDescription("写真").assertCountEquals(1)
    }

    private fun editing(name: String, item: Item, data: BoardData = Samples.data(sky = Sky.SUNNY)) {
        val items = listOf(item, Item("clock", "clock", 8, 0, 4, 3), Item("weather", "weather", 8, 3, 4, 5, "detail"))
        show(data) { EditorScreen(Board("nature", listOf(Scene("day", "昼", 0, listOf(Screen("one", items)))), "day"), data, EditorStart("day", "one"), {}, {}) }
        compose.onAllNodesWithContentDescription("写真と動画", substring = true)[0].performClick()
        settle()
        shoot(name)
    }

    @Test
    fun choosingFiles() {
        val files = runBlocking { listOf(Color.RED, Color.GREEN, Color.BLUE).mapIndexed { i, c -> frames.add(picked("e$i", 1200, 900, c)) } }
        editing("photo-edit", Item("p", "photo", 0, 0, 8, 8, "fill", options = options(*files.toTypedArray())))
        compose.onNodeWithText("写真3枚。押すと外せます。").assertExists()
    }

    @Test
    fun anEmptyFrameShowsAnExample() {
        editing("photo-edit-empty", Item("p", "photo", 0, 0, 8, 8, "fill"))
        assertTrue(compose.onAllNodesWithText("見本の絵").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun anAlbumSaysWhatItHolds() {
        val link = "https://photos.app.goo.gl/AbC"
        val album = Album("夏の旅", listOf(Medium("1", false), Medium("2", true)))
        editing(
            "photo-edit-album", Item("p", "photo", 0, 0, 8, 8, "fit", options = mapOf("source" to "google", "album" to link)),
            Samples.data(sky = Sky.SUNNY).copy(albums = mapOf(SharedAlbum.link(link)!! to Feed(album))),
        )
        compose.onNodeWithText("「夏の旅」 写真1枚、動画1本を読めました").assertExists()
    }
}
