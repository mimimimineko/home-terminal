package io.github.mimimimineko.luma.link

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.GeneralSecurityException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class Request(val path: String, val token: String?, val body: String)
class Response(val code: Int, val body: String)

/**
 * 家の中のスマホからの知らせを受け取る、小さな HTTP の受け口。
 * 読むのは短い JSON だけなので、大きいもの・遅いもの・形の違うものはすぐに断る。
 */
class LinkServer(private val handle: (Request) -> Response) {
    private var socket: ServerSocket? = null
    private val workers = ThreadPoolExecutor(1, MAX_AT_ONCE, 30, TimeUnit.SECONDS, ArrayBlockingQueue(MAX_AT_ONCE))

    val port: Int get() = socket?.localPort ?: 0

    /** 決まった番号が使われていたら、空いている番号にする。番号は見つけるときにいっしょに伝わる。 */
    fun start(preferred: Int = Protocol.PORT) {
        val opened = try {
            open(preferred)
        } catch (e: IOException) {
            open(0)
        }
        socket = opened
        thread(name = "luma-link", isDaemon = true) {
            while (!opened.isClosed) {
                val client = try {
                    opened.accept()
                } catch (e: IOException) {
                    if (opened.isClosed) break
                    Thread.sleep(200)
                    continue
                }
                try {
                    workers.execute { client.use(::serve) }
                } catch (e: java.util.concurrent.RejectedExecutionException) {
                    client.close()
                }
            }
        }
    }

    fun stop() {
        socket?.close()
        workers.shutdown()
    }

    private fun open(port: Int) = ServerSocket().apply {
        reuseAddress = true
        bind(InetSocketAddress(port))
    }

    private fun serve(client: Socket) {
        try {
            client.soTimeout = READ_MILLIS
            val deadline = System.nanoTime() + TOTAL_MILLIS * 1_000_000L
            val reply = try {
                handle(read(BufferedInputStream(client.getInputStream()), deadline))
            } catch (e: Refused) {
                Response(e.code, "{}")
            } catch (e: GeneralSecurityException) {
                // トークンを守る鍵が使えないとき。Lumaごと落とさず、スマホにだめだったと伝える。
                Response(500, "{}")
            }
            val bytes = reply.body.encodeToByteArray()
            client.getOutputStream().run {
                write("HTTP/1.1 ${reply.code} ${if (reply.code == 200) "OK" else "Error"}\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".encodeToByteArray())
                write(bytes)
                flush()
            }
        } catch (e: IOException) {
            // 途中で切れた相手には返事のしようがない。スマホは次の機会にまた送ってくる。
        }
    }

    private class Refused(val code: Int) : Exception()

    private fun read(input: InputStream, deadline: Long): Request {
        var budget = MAX_HEADER
        fun line(): String {
            val out = StringBuilder()
            while (true) {
                if (System.nanoTime() > deadline) throw Refused(408)
                if (budget-- <= 0) throw Refused(431)
                when (val c = input.read()) {
                    -1 -> throw Refused(400)
                    '\n'.code -> return out.toString().trimEnd('\r')
                    else -> out.append(c.toChar())
                }
            }
        }
        val first = line().split(' ')
        if (first.size < 2) throw Refused(400)
        if (first[0] != "POST") throw Refused(405)
        val headers = HashMap<String, String>()
        while (true) {
            val h = line()
            if (h.isEmpty()) break
            headers[h.substringBefore(':').trim().lowercase()] = h.substringAfter(':', "").trim()
        }
        // ブラウザで開いた外のページから、家の中のLumaへ送らせない。
        if ("origin" in headers) throw Refused(403)
        val length = headers["content-length"]?.toIntOrNull() ?: throw Refused(411)
        if (length !in 0..MAX_BODY) throw Refused(413)
        val body = ByteArray(length)
        var got = 0
        while (got < length) {
            if (System.nanoTime() > deadline) throw Refused(408)
            val n = input.read(body, got, length - got)
            if (n < 0) throw Refused(400)
            got += n
        }
        return Request(first[1], headers["authorization"]?.removePrefix("Bearer ")?.trim(), body.decodeToString())
    }

    private companion object {
        const val MAX_AT_ONCE = 4
        const val READ_MILLIS = 4_000
        const val TOTAL_MILLIS = 8_000L
        const val MAX_HEADER = 8 * 1024
        const val MAX_BODY = 32 * 1024
    }
}
