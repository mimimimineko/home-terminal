package io.github.mimimimineko.luma.ui.edit

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import io.github.mimimimineko.luma.model.FrameTemplate
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.model.Template
import io.github.mimimimineko.luma.model.Templates
import io.github.mimimimineko.luma.ui.theme.LumaTheme
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ひな形の見本の絵。本物の画面を何十枚も組み立てると重いので、[sampleBoard] で先に描いたものをアプリに入れておく。
 * ひな形や表示を変えたら、`LUMA_PICTURES=write ./gradlew testDebugUnitTest --tests '*PicturesTest*'` で描き直す。
 */
internal object Pictures {
    const val FOLDER = "templates"

    fun of(theme: LumaTheme, template: Template, page: Int) = "${theme.id}-screen-${Templates.all.indexOf(template)}-$page"
    fun of(theme: LumaTheme, frame: FrameTemplate, face: Int) = "${theme.id}-frame-${Templates.frames.indexOf(frame)}-$face"

    /** 枠のひな形の、[face] 番目に出るもの。 */
    fun item(frame: FrameTemplate, face: Int) = frame.faces[face].let { Item("mini", it.kind, 0, 0, frame.w, frame.h, it.view, options = it.options) }

    /** 枠の見本は、2つまで並べる。 */
    fun facesShown(frame: FrameTemplate) = minOf(2, frame.faces.size)

    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun ready(name: String): ImageBitmap? = cache[name]

    suspend fun load(assets: AssetManager, name: String): ImageBitmap? = ready(name) ?: withContext(Dispatchers.IO) {
        try {
            assets.open("$FOLDER/$name.webp").use(BitmapFactory::decodeStream)?.asImageBitmap()?.also { cache.put(name, it) }
        } catch (e: IOException) {
            // 絵がなくても、名前と説明で選べる。
            null
        }
    }

    private const val CACHE_BYTES = 32 * 1024 * 1024
}

@Composable
private fun Picture(name: String, modifier: Modifier) {
    val assets = LocalContext.current.assets
    val picture by produceState(Pictures.ready(name), name) { value = Pictures.load(assets, name) }
    Box(modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}

/** ひな形の画面の見本。 */
@Composable
internal fun TemplatePicture(template: Template, page: Int, theme: LumaTheme, modifier: Modifier = Modifier) =
    Picture(Pictures.of(theme, template, page), modifier.fillMaxWidth().aspectRatio(SCREEN_RATIO))

/** 枠のひな形の見本。 */
@Composable
internal fun FramePictures(frame: FrameTemplate, theme: LumaTheme, height: Dp, gap: Dp) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
    for (face in 0 until Pictures.facesShown(frame)) Box(Modifier.weight(1f).height(height), Alignment.Center) {
        Picture(Pictures.of(theme, frame, face), Modifier.aspectRatio(frameRatio(frame)))
    }
}

/** 見本の絵のもとになる、本物の描き方。 */
@Composable
internal fun PictureSource(screen: Screen, page: Int, theme: LumaTheme) = ScreenMini(screen, page, theme, sampleBoard, rounded = false)

@Composable
internal fun PictureSource(frame: FrameTemplate, face: Int, theme: LumaTheme, height: Dp) =
    ItemMini(Pictures.item(frame, face), Screen("template", emptyList()), theme, sampleBoard, height, rounded = false)
