package io.github.mimimimineko.luma.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 写真の枠に出す写真と動画。
 * 端末から選んだものは、元のファイルを消しても出せるよう、アプリの中に写す。どこにも送らない。
 * 共有アルバムのものは、同じものを何度も受け取らないよう、消えてもよい場所に置いておく。
 */
class FrameMedia(private val context: Context, http: Http? = null) {
    private val http by lazy { http ?: Http() }
    private val folder = File(context.filesDir, "frames")
    private val cache = File(context.cacheDir, "frames")
    private val resolver: ContentResolver = context.contentResolver
    private val downloading = ConcurrentHashMap<String, Mutex>()

    /** 取り込んで、付けた名前を返す。 */
    suspend fun add(uri: Uri): String = withContext(Dispatchers.IO) {
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("保存できません")
        if (resolver.getType(uri)?.startsWith("video/") == true) copyFilm(uri) else copyPhoto(uri)
    }

    private fun copyPhoto(uri: Uri): String {
        val image = if (Build.VERSION.SDK_INT >= 28) decode(uri) else decodeOld(uri)
        return "$PHOTO${UUID.randomUUID()}.jpg".also { name ->
            File(folder, name).outputStream().use { if (!image.compress(Bitmap.CompressFormat.JPEG, 90, it)) throw IOException("写真を保存できません") }
        }
    }

    /** 向きの情報も見て、正しい向きで読む。 */
    @androidx.annotation.RequiresApi(28)
    private fun decode(uri: Uri): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = minOf(1f, LONGEST.toFloat() / maxOf(info.size.width, info.size.height))
        decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
    }

    private fun decodeOld(uri: Uri): Bitmap {
        fun open() = resolver.openInputStream(uri) ?: throw IOException("写真を開けません")
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        val image = open().use { BitmapFactory.decodeStream(it, null, sampled(size, LONGEST, LONGEST)) } ?: throw IOException("写真として読めません")
        val turn = when (open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return image
        }
        return Bitmap.createBitmap(image, 0, 0, image.width, image.height, Matrix().apply { postRotate(turn) }, true)
    }

    private suspend fun copyFilm(uri: Uri): String {
        if (reading({ it.setDataSource(context, uri) }) { it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) } == null) throw IOException("動画として読めません")
        val name = "$FILM${UUID.randomUUID()}"
        val file = File(folder, name)
        var done = false
        try {
            (resolver.openInputStream(uri) ?: throw IOException("動画を開けません")).use { from ->
                file.outputStream().use { to ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (folder.usableSpace < SPARE) throw IOException("端末の空き容量が足りません")
                        val n = from.read(buffer)
                        if (n < 0) break
                        to.write(buffer, 0, n)
                    }
                }
            }
            done = true
        } finally {
            if (!done) file.delete()
        }
        return name
    }

    /** [used] にない取り込みを消す。 */
    suspend fun keepOnly(used: Set<String>) = withContext(Dispatchers.IO) {
        folder.listFiles().orEmpty().filter { it.name !in used }.forEach { it.delete() }
    }

    /** 枠を覆える大きさの絵。動画なら初めの場面。読めなければ null。 */
    suspend fun picture(medium: Medium, width: Int, height: Int): Bitmap? = withContext(Dispatchers.IO) {
        if (medium.film && medium.file.isNotEmpty()) return@withContext reading({ it.setDataSource(File(folder, medium.file).path) }) { it.getFrameAtTime(0) }
        val file = if (medium.file.isNotEmpty()) File(folder, medium.file) else fetched(medium.id, medium.url + if (medium.sized) "=w$LONGEST-h$LONGEST" else "", PHOTO_LIMIT) ?: return@withContext null
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        BitmapFactory.decodeFile(file.path, sampled(size, width, height))
    }

    /** 再生できる動画のファイル。共有アルバムのものは、受け取り終わってから返す。 */
    suspend fun film(medium: Medium): File? =
        if (medium.file.isNotEmpty()) File(folder, medium.file).takeIf { it.exists() } else fetched(medium.id + "-film", medium.url + "=dv", FILM_LIMIT)

    private val Medium.sized get() = url.toHttpUrlOrNull()?.host?.endsWith(".googleusercontent.com") == true

    private suspend fun fetched(id: String, url: String, limit: Long): File? = withContext(Dispatchers.IO) {
        val file = File(cache, hashed(id))
        downloading.getOrPut(file.name) { Mutex() }.withLock {
            if (file.exists()) {
                file.setLastModified(System.currentTimeMillis())
                return@withLock file
            }
            val from = url.toHttpUrlOrNull() ?: return@withLock null
            try {
                cache.mkdirs()
                if (cache.usableSpace < SPARE) trim(0)
                http.download(from, file, limit)
                trim(CACHE_LIMIT, file)
                file
            } catch (e: IOException) {
                // URLは知っている人なら誰でも開けるので、記録に残さない。
                Log.w("Luma", "共有アルバムの写真か動画を受け取れません: ${e.message}")
                null
            }
        }
    }

    /** 長く使っていないものから消して、[limit] バイトに収める。 */
    private fun trim(limit: Long, fresh: File? = null) {
        val files = cache.listFiles().orEmpty().filter { it != fresh }.sortedByDescending { it.lastModified() }
        var total = fresh?.length() ?: 0
        for (f in files) {
            total += f.length()
            if (total > limit) f.delete()
        }
    }

    private fun <T> reading(open: (MediaMetadataRetriever) -> Unit, read: (MediaMetadataRetriever) -> T?): T? {
        val retriever = MediaMetadataRetriever()
        return try {
            open(retriever)
            read(retriever)
        } catch (e: RuntimeException) {
            // 壊れた動画や、知らない形の動画では、いろいろな例外になる。
            Log.w("Luma", "動画を読めません", e)
            null
        } finally {
            retriever.release()
        }
    }

    companion object {
        private const val PHOTO = "p-"
        private const val FILM = "v-"

        /** 写真の長い辺。大きなタブレットいっぱいに出しても粗くならない大きさ。 */
        private const val LONGEST = 2048
        private const val PHOTO_LIMIT = 30L * 1024 * 1024
        private const val FILM_LIMIT = 400L * 1024 * 1024
        private const val CACHE_LIMIT = 1024L * 1024 * 1024

        /** 端末に残しておく空き。 */
        private const val SPARE = 500L * 1024 * 1024

        fun isFilm(file: String) = file.startsWith(FILM)
        fun medium(file: String) = Medium(file, isFilm(file), file = file)

        /** 縦横とも [width] と [height] を下回らない範囲で、小さく読む。 */
        private fun sampled(size: BitmapFactory.Options, width: Int, height: Int) = BitmapFactory.Options().apply {
            val k = minOf(size.outWidth / width.coerceAtLeast(1), size.outHeight / height.coerceAtLeast(1)).coerceAtLeast(1)
            inSampleSize = k.takeHighestOneBit()
        }

        @Volatile private var shared: FrameMedia? = null

        /** 受け取りを重ねないよう、アプリに1つだけ置く。 */
        fun of(context: Context): FrameMedia = context.applicationContext.let { app ->
            fun made() = shared?.takeIf { it.context === app }
            made() ?: synchronized(this) { made() ?: FrameMedia(app).also { shared = it } }
        }
    }
}
