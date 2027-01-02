package io.github.mimimimineko.luma.data

import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** 画面にそのまま出せる日本語の理由を持つ失敗。[certificate] は、確認できずに断った証明書。[code] は、サーバーが返した番号。 */
class SourceException(message: String, cause: Throwable? = null, val certificate: ServerCertificate? = null, val code: Int? = null) : IOException(message, cause)

val LumaJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

class Http(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        // 認証ヘッダーを別のサーバーへ渡さないよう、http と https をまたぐ転送はたどらない。
        .followSslRedirects(false)
        .build(),
    private val trust: ServerTrust? = null,
) {
    /** 本人が信頼した証明書(SHA-256、なければ空)も通す接続。1つのサーバーだけに使う。 */
    fun trusting(fingerprint: String): Http = ServerTrust(fingerprint).let { Http(it.install(client), it) }

    /**
     * サーバーの証明書だけを読む。トークンは送らない。[text] が http:// や書きかけでも、https:// で試す。
     * 証明書があれば、それを信頼していなくても読める。
     */
    suspend fun certificate(text: String): FoundCertificate {
        val url = baseUrl(if ("://" in text) text.trim().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://") else "https://${text.trim()}")
        val reader = ServerTrust("").let { it to it.install(client) }
        return runInterruptible(Dispatchers.IO) {
            try {
                reader.second.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    val first = response.handshake?.peerCertificates?.firstOrNull() as? X509Certificate ?: throw SourceException("証明書を読めませんでした")
                    FoundCertificate(ServerCertificate.of(first), url.toString().trimEnd('/'), known = true)
                }
            } catch (e: SourceException) {
                throw e
            } catch (e: IOException) {
                val refused = reader.first.rejected ?: throw SourceException(if (e.refusedByTls()) "このURLは https:// ではつながりません。証明書はありません" else "サーバーにつながりません", e)
                FoundCertificate(refused, url.toString().trimEnd('/'), known = false)
            }
        }
    }

    suspend fun get(url: HttpUrl, token: String? = null): String =
        send(Request.Builder().url(url).bearer(token).build())

    /** 転送をたどって着いた先のURLと、その中身。 */
    suspend fun page(url: HttpUrl): Pair<HttpUrl, String> = send(Request.Builder().url(url).build()) { it.request.url to it.body.string() }

    suspend fun postForm(url: HttpUrl, fields: Map<String, String>): String =
        send(Request.Builder().url(url).post(FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()).build())

    /** 大きなものを [file] へ受け取る。[limit] バイトを超えるものは断る。途中で失敗したら、書きかけを残さない。 */
    suspend fun download(url: HttpUrl, file: File, limit: Long) {
        val part = File(file.path + ".part")
        try {
            send(Request.Builder().url(url).build(), patient) { response ->
                if (response.body.contentLength() > limit) throw SourceException("大きすぎます")
                part.outputStream().use { out ->
                    response.body.byteStream().use { from ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = from.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > limit) throw SourceException("大きすぎます")
                            out.write(buffer, 0, n)
                        }
                    }
                }
            }
            if (!part.renameTo(file)) throw SourceException("保存できません")
        } finally {
            part.delete()
        }
    }

    /** 動画のように、受け取り終わるまで長くかかるもの用。 */
    private val patient by lazy { client.newBuilder().callTimeout(15, TimeUnit.MINUTES).build() }

    suspend fun postJson(url: HttpUrl, body: String, token: String? = null): String =
        send(Request.Builder().url(url).bearer(token).post(body.toRequestBody(JSON)).build())

    private fun Request.Builder.bearer(token: String?) = apply {
        if (!token.isNullOrBlank()) header("Authorization", "Bearer ${token.trim()}")
    }

    private suspend fun send(request: Request): String = send(request) { it.body.string() }

    private suspend fun <T> send(request: Request, client: OkHttpClient = this.client, read: (Response) -> T): T = runInterruptible(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw SourceException(
                        when (response.code) {
                            in 300..399 -> "別のURLへ転送されました。https:// で始まるURLを試してください（${response.code}）"
                            401, 403 -> "トークンが正しくないか、権限が足りません（${response.code}）"
                            400 -> if (response.request.url.isHttps) "サーバーがエラーを返しました（400）" else "サーバーがエラーを返しました（400）。https:// で始まるURLかもしれません"
                            404 -> "URLが違うようです（404）"
                            429 -> "アクセスが多すぎて断られました（429）"
                            else -> "サーバーがエラーを返しました（${response.code}）"
                        },
                        code = response.code,
                    )
                }
                read(response)
            }
        } catch (e: SourceException) {
            throw e
        } catch (e: IOException) {
            val rejected = trust?.rejected?.takeIf { e.refusedByTls() }
            throw SourceException(
                if (rejected != null) "サーバーの証明書を確認できません" else when (e) {
                    is UnknownHostException -> "サーバーが見つかりません"
                    is SocketTimeoutException -> "サーバーの返事がありません"
                    is ConnectException -> "サーバーにつながりません"
                    is SSLException -> "暗号化した接続を始められません"
                    else -> "通信に失敗しました"
                },
                e,
                rejected,
            )
        }
    }

    /** 複数のアドレスを試したときは、別のアドレスの失敗が前に出て、証明書の失敗は suppressed に入ることがある。 */
    private fun IOException.refusedByTls() = this is SSLException || suppressed.any { it is SSLException }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}

/** 応答の読み取り。形が違うときも理由を日本語で返す。 */
inline fun <T> reading(block: () -> T): T = try {
    block()
} catch (e: SourceException) {
    throw e
} catch (e: SerializationException) {
    throw SourceException("サーバーの返事を読み取れません。URLを確かめてください", e)
} catch (e: IllegalArgumentException) {
    throw SourceException("サーバーの返事を読み取れません。URLを確かめてください", e)
} catch (e: NoSuchElementException) {
    throw SourceException("サーバーの返事に必要な値がありません", e)
}

fun baseUrl(text: String): HttpUrl {
    val trimmed = text.trim()
    val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
    return withScheme.toHttpUrlOrNull()?.let { it.newBuilder().encodedPath(it.encodedPath.trimEnd('/').ifEmpty { "/" }).query(null).fragment(null).build() } ?: throw SourceException("URLの形が正しくありません")
}
