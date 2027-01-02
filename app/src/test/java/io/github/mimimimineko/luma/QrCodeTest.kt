package io.github.mimimimineko.luma

import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import io.github.mimimimineko.luma.data.QrCode
import io.github.mimimimineko.luma.data.code
import io.github.mimimimineko.luma.model.GuestWifi
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.WifiLock
import io.github.mimimimineko.luma.ui.ScreenView
import io.github.mimimimineko.luma.ui.moodOf
import io.github.mimimimineko.luma.ui.theme.AppChrome
import io.github.mimimimineko.luma.ui.theme.Themes
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 画面に描いたQRコードを、撮った絵から読み戻す。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class QrCodeTest {
    @get:Rule
    val compose = createComposeRule()

    private val wifi = GuestWifi("Guest-WiFi")
    private val password = "raisu-to-karee"
    private val japanese = "ようこそ。お茶は棚の上の段にあります。"

    private fun qr(x: Int, y: Int, w: Int, h: Int, text: String, view: String = "named", title: String = "", tone: Int = 0) =
        Item("$x-$y", "qr", x, y, w, h, view, tone, options = mapOf("text" to text, "title" to title))

    private fun draw(name: String, theme: String, items: List<Item>, portrait: Boolean = false): Set<String> {
        val data = Samples.data(LocalDateTime.of(2026, 7, 7, if (theme == "nature") 14 else 22, 48)).let { it.copy(settings = it.settings.copy(guest = wifi), guestPassword = password) }
        val screen = Screen("qr", items, ground = 5)
        compose.mainClock.autoAdvance = false
        compose.setContent { AppChrome { ScreenView(items, Themes.of(theme), moodOf(screen, 0, data), data, portrait = portrait) } }
        compose.mainClock.advanceTimeBy(500)
        val file = "build/screens/qr-$name.png"
        compose.onRoot().captureRoboImage(file)
        val picture = BitmapFactory.decodeFile(file)
        val pixels = IntArray(picture.width * picture.height).also { picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height) }
        return QRCodeMultiReader().decodeMultiple(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(picture.width, picture.height, pixels)))).map { it.text }.toSet()
    }

    private val items = listOf(
        Item("w", "wifi", 0, 0, 6, 4, "named", options = mapOf("password" to "yes")),
        Item("o", "wifi", 6, 0, 3, 4, "named", 1),
        Item("c", "clock", 9, 0, 3, 4, "digits", 5),
        qr(0, 4, 5, 3, "https://example.com/album?id=1", title = "うちのアルバム", tone = 5),
        qr(5, 4, 4, 4, japanese),
        qr(9, 4, 3, 3, "tel:0312345678", "code", tone = 2),
    )
    private val expected = setOf("WIFI:T:WPA;S:Guest-WiFi;P:raisu-to-karee;;", "https://example.com/album?id=1", japanese, "tel:0312345678")

    @Test fun readsOnTheDarkStandardTheme() = assertEquals(expected, draw("standard", "standard", items))
    @Test fun readsOnBlack() = assertEquals(expected, draw("black", "black", items))
    @Test fun readsOnNature() = assertEquals(expected, draw("nature", "nature", items))

    @Test
    @Config(qualifiers = "w412dp-h900dp-port-xhdpi")
    fun readsOnAPhone() = assertEquals(
        setOf("WIFI:T:WPA;S:Guest-WiFi;P:raisu-to-karee;;", japanese),
        draw("phone", "nature", listOf(items[0].copy(w = 6, h = 4), qr(0, 4, 6, 5, japanese)), portrait = true),
    )

    /** 細かすぎるときや入りきらないときは、読めない絵を出さずに、どうすればよいかを出す。 */
    @Test
    fun saysWhyWhenItCannotBeRead() {
        draw0(listOf(qr(0, 0, 2, 1, japanese), qr(0, 2, 6, 4, "あ".repeat(2000)), qr(6, 2, 4, 3, "")))
        compose.onNodeWithText("枠を広げると、QRコードが出ます").assertExists()
        compose.onNodeWithText("文字が多すぎて、QRコードにできません").assertExists()
        compose.onNodeWithText("文字を入れると出ます").assertExists()
    }

    private fun draw0(items: List<Item>) {
        val data = Samples.data()
        compose.setContent { AppChrome { ScreenView(items, Themes.of("standard"), moodOf(Screen("qr", items), 0, data), data) } }
        compose.onRoot().captureRoboImage("build/screens/qr-notices.png")
    }

    @Test
    fun wifiTextEscapesSymbolsAndNeedsAPassword() {
        assertEquals("""WIFI:T:WPA;S:a\;b\\c;P:p\:q\,r\"s;H:true;;""", GuestWifi("""a;b\c""", hidden = true).code("""p:q,r"s"""))
        assertEquals("WIFI:T:nopass;S:cafe;;", GuestWifi("cafe", WifiLock.OPEN).code(""))
        assertNull(GuestWifi("cafe").code(""))
        assertNull(GuestWifi().code("password"))
    }

    @Test
    fun longTextStillFitsAndTooLongIsRefused() {
        assertNotNull(QrCode.of("a".repeat(2900)))
        assertNull(QrCode.of("a".repeat(3000)))
    }
}
