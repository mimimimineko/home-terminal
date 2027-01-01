package io.github.mimimimineko.luma.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 本人が端末から選んだ路線の画像。アプリの中にだけ置き、どこにも送らない。 */
class SignImages(context: Context) {
    private val folder = File(context.filesDir, "signs")
    private val resolver: ContentResolver = context.contentResolver

    /** 小さくして取り込み、付けた名前を返す。 */
    suspend fun add(uri: Uri): String = withContext(Dispatchers.IO) {
        fun open() = resolver.openInputStream(uri) ?: throw IOException("画像を開けません")
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        if (size.outWidth <= 0 || size.outHeight <= 0) throw IOException("画像として読めません")
        val longest = maxOf(size.outWidth, size.outHeight)
        val rough = BitmapFactory.Options().apply { inSampleSize = (longest / MAX).coerceAtLeast(1).takeHighestOneBit() }
        val image = open().use { BitmapFactory.decodeStream(it, null, rough) } ?: throw IOException("画像として読めません")
        val scale = minOf(1f, MAX.toFloat() / maxOf(image.width, image.height))
        val small = Bitmap.createScaledBitmap(image, (image.width * scale).roundToInt().coerceAtLeast(1), (image.height * scale).roundToInt().coerceAtLeast(1), true)
        val name = "${UUID.randomUUID()}.png"
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("画像を保存できません")
        File(folder, name).outputStream().use { if (!small.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("画像を保存できません") }
        name
    }

    /** なくなっていれば null。そのときは描いた札を出す。 */
    suspend fun read(name: String): Bitmap? = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(folder, name).path) }

    /** [used] にない画像を消す。 */
    suspend fun keepOnly(used: Set<String>) = withContext(Dispatchers.IO) {
        folder.listFiles().orEmpty().filter { it.name !in used }.forEach { it.delete() }
    }

    private companion object {
        const val MAX = 256
    }
}
