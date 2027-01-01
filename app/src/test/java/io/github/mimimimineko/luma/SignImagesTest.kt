package io.github.mimimimineko.luma

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import io.github.mimimimineko.luma.data.SignImages
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SignImagesTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val signs = SignImages(context)
    private fun file(write: (File) -> Unit) = Uri.fromFile(File(context.cacheDir, "picked").also(write))

    @Test
    fun aPictureIsShrunkKeptAndCleanedUp(): Unit = runBlocking {
        val uri = file { f -> f.outputStream().use { Bitmap.createBitmap(1500, 750, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val name = signs.add(uri)
        val read = signs.read(name)!!
        assertEquals(256 to 128, read.width to read.height)
        assertEquals(Color.RED, read.getPixel(100, 60))
        signs.keepOnly(setOf(name))
        assertEquals(256, signs.read(name)?.width)
        signs.keepOnly(emptySet())
        assertNull(signs.read(name))
    }

    @Test
    fun somethingElseIsRefused() {
        val uri = file { it.writeText("画像ではない") }
        assertThrows(IOException::class.java) { runBlocking { signs.add(uri) } }
    }
}
