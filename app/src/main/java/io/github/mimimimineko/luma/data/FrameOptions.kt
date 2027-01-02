package io.github.mimimimineko.luma.data

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 写真の枠に出す1つ。[file] は端末から取り込んだもの、[url] は共有アルバムのもの。 */
@Serializable
data class Medium(val id: String, val film: Boolean, val file: String = "", val url: String = "")

/** 写真の枠に何を出すか。 */
enum class FrameSource(val id: String, val label: String) {
    FILES("files", "端末の写真と動画"),
    GOOGLE("google", "Googleフォトの共有リンク"),
    YOUTUBE("youtube", "YouTube"),
}

/** 写真の枠の設定。[io.github.mimimimineko.luma.model.Item.options] に文字で入れてある。 */
class FrameOptions(private val options: Map<String, String>) {
    val source get() = FrameSource.entries.firstOrNull { it.id == options[SOURCE] } ?: FrameSource.FILES
    val files: List<String> get() = split(options[FILES])
    val album: HttpUrl? get() = SharedAlbum.link(options[ALBUM].orEmpty())
    val video: YouTubeLink? get() = YouTubeLink.of(options[VIDEO].orEmpty())
    val seconds: Int get() = options[SECONDS]?.toIntOrNull()?.coerceAtLeast(3) ?: DEFAULT_SECONDS
    val shuffle: Boolean get() = options[ORDER] == SHUFFLE
    val sound: Boolean get() = options[SOUND] == "on"

    companion object {
        const val KIND = "photo"
        const val SOURCE = "source"
        const val FILES = "files"
        const val ALBUM = "album"
        const val VIDEO = "video"
        const val SECONDS = "seconds"
        const val ORDER = "order"
        const val SHUFFLE = "shuffle"
        const val SOUND = "sound"
        const val DEFAULT_SECONDS = 15

        fun split(files: String?) = files.orEmpty().split('\n').filter { it.isNotBlank() }
        fun join(files: List<String>) = files.joinToString("\n")
    }
}

/** YouTubeの動画か再生リスト。どちらかは必ずある。 */
data class YouTubeLink(val video: String?, val list: String?) {
    companion object {
        private val ID = Regex("[A-Za-z0-9_-]{11}")
        private val LIST = Regex("[A-Za-z0-9_-]{12,64}")

        /** 共有で写した文の中から、動画か再生リストのURLを探す。 */
        fun of(text: String): YouTubeLink? {
            val url = firstUrl(text) ?: return null
            val host = url.host.removePrefix("www.").removePrefix("m.").removePrefix("music.")
            val path = url.pathSegments.filter { it.isNotEmpty() }
            val video = when {
                host == "youtu.be" -> path.firstOrNull()
                host != "youtube.com" && host != "youtube-nocookie.com" -> return null
                path.firstOrNull() in setOf("shorts", "live", "embed", "v") -> path.getOrNull(1)
                else -> url.queryParameter("v")
            }?.takeIf(ID::matches)
            val list = url.queryParameter("list")?.takeIf(LIST::matches)
            return if (video == null && list == null) null else YouTubeLink(video, list)
        }
    }
}

private val URL_IN_TEXT = Regex("""https?://[^\s"'<>]+""")

internal fun firstUrl(text: String): HttpUrl? = (URL_IN_TEXT.find(text)?.value ?: text.trim().takeIf { '.' in it && ' ' !in it }?.let { "https://$it" })?.toHttpUrlOrNull()
