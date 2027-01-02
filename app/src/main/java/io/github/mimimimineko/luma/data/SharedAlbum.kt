package io.github.mimimimineko.luma.data

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 共有リンクで見える写真と動画。 */
@Serializable
data class Album(val title: String, val media: List<Medium>) {
    val words: String get() = (if (title.isBlank()) "" else "「$title」 ") + countWords(media.count { !it.film }, media.count { it.film })
}

internal fun countWords(photos: Int, films: Int) = listOfNotNull("写真${photos}枚".takeIf { photos > 0 || films == 0 }, "動画${films}本".takeIf { films > 0 }).joinToString("、")

/**
 * Googleフォトの共有リンクの中身を読む。
 *
 * 共有アルバムを読む公式の窓口は2025年3月で終わったので、リンクを開いた人に見えるページから読み取る。
 * ページの作りが変わると読めなくなる。そのときは理由を出し、前に読めたものを出し続ける。
 */
class SharedAlbum(private val http: Http, private val more: HttpUrl = MORE) {
    suspend fun read(link: HttpUrl): Album = try {
        var (at, html) = http.page(link)
        // 1枚だけの共有は、その写真のページへ送られることがある。共有そのもののページを読み直す。
        val photo = at.pathSegments.indexOf("photo")
        if (photo > 0) http.page(at.newBuilder().apply { for (i in at.pathSize - 1 downTo photo) removePathSegment(i) }.build()).let { (a, b) ->
            at = a
            html = b
        }
        val first = first(html) ?: throw SourceException("共有リンクの中身を読み取れません。リンクを開くと写真が見えるか、確かめてください")
        val media = LinkedHashMap<String, Medium>()
        first.media.associateByTo(media) { it.id }
        val key = at.queryParameter("key")
        var next = first.next
        var pages = 1
        while (next != null && first.id != null && key != null && pages++ < MAX_PAGES) {
            val page = rest(http.postForm(more, mapOf("f.req" to ask(first.id, next, key)))) ?: break
            page.media.associateByTo(media) { it.id }
            next = page.next.takeIf { it != next }
        }
        if (media.isEmpty()) throw SourceException("このリンクには、写真も動画もありません")
        Album(first.title, media.values.toList())
    } catch (e: SourceException) {
        if (e.code in setOf(400, 401, 403, 404, 410)) throw SourceException("共有リンクを開けません。共有が終わっていないか、URLが途中で切れていないか、確かめてください", e, code = e.code)
        throw e
    }

    internal class Part(val id: String?, val title: String, val media: List<Medium>, val next: String?)

    companion object {
        private val MORE = "https://photos.google.com/_/PhotosUi/data/batchexecute".toHttpUrl()
        private const val CALL = "snAcKc"
        private const val MAX_PAGES = 10

        /** 動画にだけ付く印。 */
        private const val FILM = "76647426"

        fun link(text: String): HttpUrl? = firstUrl(text)?.takeIf {
            it.isHttps && (it.host == "photos.app.goo.gl" || it.host == "photos.google.com" && "share" in it.pathSegments || it.host == "goo.gl" && it.pathSegments.first() == "photos") && it.pathSegments.last().isNotEmpty()
        }

        /** ページに埋めてあるデータのうち、写真の並びがあるもの。 */
        internal fun first(html: String): Part? {
            var from = 0
            while (true) {
                val call = html.indexOf("AF_initDataCallback(", from).takeIf { it >= 0 } ?: return null
                val end = html.indexOf("</script>", call).takeIf { it >= 0 } ?: html.length
                from = call + 1
                val data = html.indexOf("data:", call).takeIf { it in call until end } ?: continue
                val start = html.indexOf('[', data).takeIf { it in data until end } ?: continue
                part(parse(slice(html, start, end) ?: continue))?.takeIf { it.media.isNotEmpty() }?.let { return it }
            }
        }

        internal fun rest(answer: String): Part? {
            val start = answer.indexOf('[').takeIf { it >= 0 } ?: return null
            val call = (parse(slice(answer, start, answer.length) ?: return null) as? JsonArray)?.firstOrNull { it[1].text == CALL } ?: return null
            return part(parse(call[2].text ?: return null))
        }

        private fun ask(id: String, next: String, key: String): String {
            val inner = buildJsonArray {
                add(id)
                add(next)
                add(JsonNull)
                add(key)
            }
            return buildJsonArray { addJsonArray { addJsonArray { add(CALL); add(inner.toString()) } } }.toString()
        }

        private fun part(data: JsonElement?): Part? {
            val items = data[1] as? JsonArray ?: return null
            val about = data[3]
            return Part(about[0].text, about[1].text.orEmpty(), items.mapNotNull(::medium), data[2].text?.takeIf { it.isNotEmpty() })
        }

        private fun medium(item: JsonElement): Medium? {
            val id = item[0].text ?: return null
            val url = item[1][0].text?.toHttpUrlOrNull()?.takeIf { it.isHttps && it.host.endsWith(".googleusercontent.com") } ?: return null
            val film = ((item as JsonArray).lastOrNull() as? JsonObject)?.containsKey(FILM) == true
            return Medium(id, film, url = url.toString())
        }

        private operator fun JsonElement?.get(i: Int): JsonElement? = (this as? JsonArray)?.getOrNull(i)
        private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

        private fun parse(text: String): JsonElement? = try {
            LumaJson.parseToJsonElement(text)
        } catch (e: kotlinx.serialization.SerializationException) {
            // ほかの用途のデータも並んでいるので、読めないものは飛ばす。
            null
        }

        /** [start] の括弧から、それに対応する閉じ括弧まで。 */
        private fun slice(text: String, start: Int, end: Int): String? {
            var depth = 0
            var quoted = false
            var i = start
            while (i < end) {
                when (text[i]) {
                    '\\' -> if (quoted) i++
                    '"' -> quoted = !quoted
                    '[', '{' -> if (!quoted) depth++
                    ']', '}' -> if (!quoted && --depth == 0) return text.substring(start, i + 1)
                }
                i++
            }
            return null
        }
    }
}

/** 枠で使っている共有リンクの中身を、ときどき読み直す。前に読めたものは端末に残し、通信できないときも出せるようにする。 */
class SharedAlbums(
    private val scope: CoroutineScope,
    private val links: Flow<Set<HttpUrl>>,
    private val album: SharedAlbum,
    private val folder: File,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val wake = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _state = MutableStateFlow(emptyMap<HttpUrl, Feed<Album>>())
    val state: StateFlow<Map<HttpUrl, Feed<Album>>> = _state

    fun start() {
        scope.launch { links.distinctUntilChanged().collectLatest(::poll) }
    }

    fun refreshNow() {
        wake.tryEmit(Unit)
    }

    private suspend fun poll(links: Set<HttpUrl>) = coroutineScope {
        _state.update { old -> links.associateWith { old[it] ?: Feed() } }
        for (link in links) launch {
            if (_state.value[link]?.value == null) kept(link)?.let { album -> change(link) { it.copy(value = album) } }
            Poller(INTERVAL, wake).run {
                try {
                    val read = album.read(link)
                    change(link) { it.succeeded(read, clock.instant()) }
                    keep(link, read)
                    true
                } catch (e: IOException) {
                    change(link) { it.failed(e.message ?: "通信に失敗しました") }
                    false
                }
            }
        }
    }

    private fun change(link: HttpUrl, change: (Feed<Album>) -> Feed<Album>) = _state.update { if (link in it) it + (link to change(it.getValue(link))) else it }

    private fun file(link: HttpUrl) = File(folder, hashed(link.toString()) + ".json")

    private suspend fun kept(link: HttpUrl): Album? = withContext(Dispatchers.IO) {
        try {
            file(link).takeIf { it.exists() }?.let { LumaJson.decodeFromString(Album.serializer(), it.readText()) }
        } catch (e: IOException) {
            null
        } catch (e: kotlinx.serialization.SerializationException) {
            null
        }
    }

    private suspend fun keep(link: HttpUrl, album: Album) = withContext(Dispatchers.IO) {
        try {
            folder.mkdirs()
            file(link).writeText(LumaJson.encodeToString(Album.serializer(), album))
        } catch (e: IOException) {
            // 残せなくても、いま読めたものは出せる。
            android.util.Log.w("Luma", "共有アルバムの控えを残せません", e)
        }
    }

    companion object {
        /** アルバムに足した写真は、遅くともこのあとに出る。 */
        val INTERVAL: Duration = Duration.ofHours(1)
    }
}

internal fun hashed(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(40)
