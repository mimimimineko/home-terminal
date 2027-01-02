package io.github.mimimimineko.luma.ui.item

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.mimimimineko.luma.data.FrameMedia
import io.github.mimimimineko.luma.data.FrameOptions
import io.github.mimimimineko.luma.data.FrameSource
import io.github.mimimimineko.luma.data.Medium
import io.github.mimimimineko.luma.data.YouTubeLink
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 枠と写真の縦横の比が違うときの見せ方。 */
enum class PhotoFit { FILL, WHOLE, PAPER }

@Composable
fun ItemScope.PhotoFrame(fit: PhotoFit) {
    val options = FrameOptions(item.options)
    val still = LocalStill.current
    when (options.source) {
        FrameSource.FILES -> options.files.let { files ->
            if (files.isEmpty()) Unset("写真か動画を選んでください", fit) else Slides(remember(files) { files.map(FrameMedia::medium) }, options, fit)
        }
        FrameSource.GOOGLE -> {
            val feed = options.album?.let { data.albums[it] }
            val media = feed?.value?.media
            if (options.album == null) Unset("Googleフォトの共有リンクを入れてください", fit)
            else if (media.isNullOrEmpty()) Told(feed?.error ?: "アルバムを読んでいます")
            else Slides(media, options, fit)
        }
        FrameSource.YOUTUBE -> options.video.let { link ->
            if (link == null) Unset("YouTubeのリンクを入れてください", fit)
            else if (still) Cover(link)
            // 全体がYouTubeだと、触っても操作のボタンを出せない。下に触れる場所を残す。
            else YouTubePlayer(link, options.sound, leaveStrip = item.w * item.h >= WHOLE_SCREEN)
        }
    }
}

/** 写真の代わりに出すことば。枠の色が透明でも読めるよう、地を敷く。 */
@Composable
internal fun ItemScope.Told(text: String) = Box(Modifier.fillMaxSize().background(DARK).padding(cell * 0.2f), Alignment.Center) {
    Words(text, normal, Color.White, align = TextAlign.Center, lines = 5)
}

/** まだ選んでいない枠。見本と配置の画面では、置いたあとの姿が分かるよう、作った絵を出す。 */
@Composable
private fun ItemScope.Unset(text: String, fit: PhotoFit) {
    if (!LocalStill.current) return Told(text)
    Framed(4f / 3, fit, { SampleScenery(Modifier.fillMaxSize()) }) { SampleScenery(Modifier.fillMaxSize()) }
    Label("見本の絵")
}

@Composable
private fun ItemScope.Label(text: String) = Box(Modifier.fillMaxSize().padding(cell * 0.16f), Alignment.BottomStart) {
    Box(Modifier.background(DARK.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = cell * 0.16f, vertical = cell * 0.04f)) { Words(text, small * 0.85f, Color.White) }
}

/** 見本で出す、YouTubeの動画の表紙。 */
@Composable
private fun ItemScope.Cover(link: YouTubeLink) {
    val video = link.video ?: return Told("YouTubeの再生リスト")
    val medium = remember(video) { Medium("youtube-$video", film = false, url = "https://i.ytimg.com/vi/$video/hqdefault.jpg") }
    Slides(listOf(medium), FrameOptions(emptyMap()), PhotoFit.FILL, waiting = "YouTubeの動画")
    Label("YouTube")
}

/** いま出している写真か動画。[film] があれば、[image] の上で再生する。 */
private class Slide(val medium: Medium, val image: ImageBitmap, val film: File? = null, val ended: CompletableDeferred<Boolean> = CompletableDeferred())

/** 画面が切り替わって戻ってきたときに、続きから出すための覚え。 */
private val lastSeen = HashMap<String, String>()

@Composable
private fun ItemScope.Slides(listed: List<Medium>, options: FrameOptions, fit: PhotoFit, waiting: String = "読み込んでいます") = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
    val still = LocalStill.current
    val frames = FrameMedia.of(LocalContext.current)
    val today = data.now.toLocalDate().toEpochDay()
    val media = remember(listed, options.shuffle, today) { if (options.shuffle) listed.shuffled(Random(today)) else listed }
    val place = "${item.id}-${options.source}"
    // 動画は終わるまで見せるので、時刻では進めず、ここから1つずつ送る。
    val seconds = rememberSeconds(false)
    val turn = remember(media) { Turn(media.size, Long.MAX_VALUE / 4, seconds).apply { go(media.indexOfFirst { it.id == lastSeen[place] }.coerceAtLeast(0)) } }
    val at by remember(turn) { derivedStateOf { turn.now } }
    val pager = LocalPager.current
    DisposableEffect(turn, pager) {
        if (media.size > 1) pager?.pages = turn
        onDispose { if (pager?.pages === turn) pager.pages = null }
    }

    val w = constraints.maxWidth
    val h = constraints.maxHeight
    var shown by remember { mutableStateOf<Slide?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(turn, at, w, h, options.seconds) {
        var index = at
        var misses = 0
        var image: ImageBitmap?
        while (true) {
            image = frames.picture(media[index], w, h)?.asImageBitmap()
            if (image != null) break
            if (still) {
                failed = true
                return@LaunchedEffect
            }
            // 読めないものは飛ばす。ひとまわりして全部だめなら、しばらく待ってから試し直す。
            if (++misses >= media.size) {
                failed = true
                misses = 0
                delay(RETRY_MILLIS)
            }
            index = (index + 1) % media.size
        }
        failed = false
        if (index != at) {
            turn.go(index)
            return@LaunchedEffect
        }
        val medium = media[index]
        shown = Slide(medium, image)
        if (still) return@LaunchedEffect
        lastSeen[place] = medium.id
        if (medium.film) {
            val film = frames.film(medium)
            if (film != null) {
                val playing = Slide(medium, image, film)
                shown = playing
                if (playing.ended.await()) {
                    if (media.size > 1) turn.go(at + 1)
                    return@LaunchedEffect
                }
            }
        }
        if (media.size == 1) return@LaunchedEffect
        // 次のものを先に受け取っておき、替わるときに待たせない。
        launch { media[(at + 1) % media.size].let { if (it.film) frames.film(it) else frames.picture(it, 64, 64) } }
        delay(options.seconds * 1000L)
        turn.go(at + 1)
    }

    val slide = shown
    if (slide == null) Told(if (failed) "写真を読めません" else waiting)
    else if (still) SlideView(slide, fit, options.sound, alone = true)
    // 同じ動画の、再生が始まる前と後では、絵を動かさない。
    else Crossfade(slide.medium to (slide.film != null), Modifier.fillMaxSize(), tween(FADE_MILLIS)) { key ->
        val own = remember(key) { slide }
        SlideView(own, fit, options.sound, alone = media.size == 1)
    }
}

@Composable
private fun ItemScope.SlideView(slide: Slide, fit: PhotoFit, sound: Boolean, alone: Boolean) =
    Framed(slide.image.width.toFloat() / slide.image.height, fit, { Blurred(slide.image) }) {
        Image(slide.image, if (slide.medium.film) "動画" else "写真", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        if (slide.film != null) Film(slide.film, sound, loop = alone, Modifier.fillMaxSize()) { slide.ended.complete(it) }
    }

/** [ratio] の絵を、[fit] に合わせた大きさで枠に置く。はみ出したところは切る。 */
@Composable
private fun ItemScope.Framed(ratio: Float, fit: PhotoFit, behind: @Composable () -> Unit, picture: @Composable () -> Unit) {
    if (fit == PhotoFit.WHOLE) behind()
    val edge = if (fit == PhotoFit.PAPER) Modifier.background(Color(0xFFFBFAF6)).padding(cell * 0.2f) else Modifier
    BoxWithConstraints(Modifier.fillMaxSize().then(edge).clipToBounds(), Alignment.Center) {
        val wide = maxWidth / maxHeight < ratio
        // 覆うなら余るほうへ、収めるなら足りるほうへ合わせる。
        val byHeight = if (fit == PhotoFit.WHOLE) !wide else wide
        Box(if (byHeight) Modifier.requiredSize(maxHeight * ratio, maxHeight) else Modifier.requiredSize(maxWidth, maxWidth / ratio)) { picture() }
    }
}

/** 余ったところを埋める、写真をぼかした背景。小さく縮めてから伸ばすので、古い端末でも軽い。 */
@Composable
private fun Blurred(image: ImageBitmap) {
    val tiny = remember(image) { Bitmap.createScaledBitmap(image.asAndroidBitmap(), TINY, (TINY * image.height / image.width).coerceIn(1, TINY * 4), true).asImageBitmap() }
    Image(tiny, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
}

/** 見本に出す、作りものの風景。 */
@Composable
private fun SampleScenery(modifier: Modifier) = Canvas(modifier.semantics { contentDescription = "見本の絵" }) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(0f to Color(0xFF7DB7D9), 0.45f to Color(0xFFF7D9B0), 0.6f to Color(0xFFF6B98C), endY = h))
    drawCircle(Color(0xFFFFF3D6), h * 0.09f, Offset(w * 0.68f, h * 0.42f))
    fun ridge(color: Color, vararg points: Pair<Float, Float>) = drawPath(
        Path().apply {
            moveTo(0f, h)
            var last = 0f to points.first().second
            lineTo(0f, h * last.second)
            for (p in points.drop(1)) {
                val mid = (last.first + p.first) / 2
                cubicTo(w * mid, h * last.second, w * mid, h * p.second, w * p.first, h * p.second)
                last = p
            }
            lineTo(w, h)
            close()
        },
        color,
    )
    ridge(Color(0xFF8FA6B8), 0f to 0.5f, 0.22f to 0.34f, 0.45f to 0.52f, 0.7f to 0.47f, 1f to 0.56f)
    drawRect(Color(0xFF4E86A6), Offset(0f, h * 0.58f), Size(w, h * 0.42f))
    for (i in 0..4) drawRect(Color(0xFFFFE3BC).copy(alpha = 0.55f - i * 0.08f), Offset(w * (0.61f - i * 0.012f), h * (0.61f + i * 0.045f)), Size(w * (0.14f + i * 0.024f), h * 0.008f))
    drawPath(Path().apply { moveTo(w * 0.36f, h * 0.49f); lineTo(w * 0.36f, h * 0.64f); lineTo(w * 0.27f, h * 0.64f); close() }, Color(0xFFFDFBF5))
    drawPath(Path().apply { moveTo(w * 0.37f, h * 0.53f); lineTo(w * 0.37f, h * 0.64f); lineTo(w * 0.42f, h * 0.64f); close() }, Color(0xFFF2E6D2))
    drawPath(Path().apply { moveTo(w * 0.25f, h * 0.655f); lineTo(w * 0.44f, h * 0.655f); lineTo(w * 0.41f, h * 0.69f); lineTo(w * 0.28f, h * 0.69f); close() }, Color(0xFF7A4B34))
    ridge(Color(0xFF3E6B57), 0f to 0.78f, 0.3f to 0.86f, 0.6f to 0.93f, 1f to 0.8f)
    ridge(Color(0xFF2C5145), 0f to 0.94f, 0.35f to 0.9f, 0.7f to 0.97f, 1f to 0.9f)
}

private val DARK = Color(0xFF17252B)
private const val TINY = 24
private const val FADE_MILLIS = 1200
private const val RETRY_MILLIS = 60_000L

/** 縦長の画面いっぱいのマスの数。これ以上の枠は、画面をほとんど覆う。 */
private const val WHOLE_SCREEN = 72
