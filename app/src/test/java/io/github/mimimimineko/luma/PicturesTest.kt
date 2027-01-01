package io.github.mimimimineko.luma

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.ui.edit.PictureSource
import io.github.mimimimineko.luma.ui.edit.Pictures
import io.github.mimimimineko.luma.ui.theme.AppChrome
import io.github.mimimimineko.luma.ui.theme.Themes
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** アプリに入れたひな形の見本の絵が、いまの描き方と合っているか。LUMA_PICTURES=write を付けて走らせると描き直す。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class PicturesTest {
    @get:Rule
    val compose = createComposeRule()

    private class Shot(val name: String, val width: Dp, val height: Dp, val content: @Composable () -> Unit)

    @Test
    fun picturesMatchTheTemplates() {
        val shots = Themes.all.flatMap { theme ->
            Templates.all.flatMap { t -> t.screens.mapIndexed { i, s -> Shot(Pictures.of(theme, t, i), 640.dp, 400.dp) { PictureSource(s, i, theme) } } } +
                Templates.frames.flatMap { f -> (0 until Pictures.facesShown(f)).map { i -> (50 * f.h).dp.let { h -> Shot(Pictures.of(theme, f, i), 640.dp * f.w / 12, h) { PictureSource(f, i, theme, h) } } } }
        }
        val folder = File("src/main/assets/${Pictures.FOLDER}")
        val write = System.getenv("LUMA_PICTURES") == "write"
        if (write) folder.deleteRecursively().also { folder.mkdirs() }
        var shot by mutableStateOf(shots.first())
        compose.mainClock.autoAdvance = false
        compose.setContent { AppChrome { key(shot.name) { Box(Modifier.size(shot.width, shot.height).testTag(shot.name)) { shot.content() } } } }
        val wrong = mutableListOf<String>()
        for (s in shots) {
            compose.runOnIdle { shot = s }
            // 前の絵のまま写さないよう、入れ替わりきるまで進める。
            repeat(4) {
                compose.mainClock.advanceTimeBy(50)
                compose.waitForIdle()
            }
            val drawn = File("build/pictures/${s.name}.png")
            compose.onNodeWithTag(s.name).captureRoboImage(drawn.path)
            val now = BitmapFactory.decodeFile(drawn.path)
            val kept = File(folder, "${s.name}.webp")
            if (write) kept.outputStream().use { @Suppress("DEPRECATION") now.compress(Bitmap.CompressFormat.WEBP, 80, it) }
            val old = if (kept.exists()) BitmapFactory.decodeFile(kept.path) else null
            val off = if (old == null || old.width != now.width || old.height != now.height) 255f else difference(now, old)
            if (off > ALLOWED) wrong += "${s.name}: $off"
        }
        assertTrue("見本の絵が古くなっています。LUMA_PICTURES=write を付けて描き直してください。\n$wrong", wrong.isEmpty())
        assertEquals("使わない絵が残っている", shots.map { "${it.name}.webp" }.toSet(), folder.list()?.toSet())
    }

    @Test
    fun theAppCanReadThePictures() = runBlocking {
        val assets = ApplicationProvider.getApplicationContext<android.app.Application>().assets
        val name = Pictures.of(Themes.all.first(), Templates.all.first(), 0)
        assertEquals(640 to 400, Pictures.load(assets, name)!!.let { it.width to it.height })
        assertNull(Pictures.load(assets, "no-such-picture"))
    }

    /** 明るさの違いの平均。圧縮による小さな違いは出る。 */
    private fun difference(a: Bitmap, b: Bitmap): Float {
        fun pixels(x: Bitmap) = IntArray(x.width * x.height).also { x.getPixels(it, 0, x.width, 0, 0, x.width, x.height) }
        val left = pixels(a)
        val right = pixels(b)
        var sum = 0L
        for (i in left.indices) sum += abs(Color.green(left[i]) - Color.green(right[i]))
        return sum / left.size.toFloat()
    }

    private companion object {
        const val ALLOWED = 3f
    }
}
