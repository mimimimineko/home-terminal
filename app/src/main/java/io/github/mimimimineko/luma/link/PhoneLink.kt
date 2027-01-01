package io.github.mimimimineko.luma.link

import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.data.SecretStore
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** 再起動しても、次のアラームと最後に確かめた時刻を覚えておく。 */
@Serializable
data class LinkMemory(val state: PhoneState? = null, val seenAt: Long = 0)

interface LinkStore {
    fun load(): LinkMemory
    fun save(memory: LinkMemory)
}

/** スマホとの連携でいま分かっていること。時刻はどれもミリ秒。 */
data class LinkState(
    val next: NextAlarm? = null,
    val ring: PhoneRing? = null,
    /** この端末の時計で、音が鳴り始めた時刻。 */
    val ringFrom: Long = 0,
    val snoozeUntil: Long? = null,
    /** 最後に知らせが届いた時刻。 */
    val seenAt: Long = 0,
    /** 最後の鳴動が終わった時刻と、そのときの内容。 */
    val endedAt: Long = 0,
    val ended: PhoneRing? = null,
    val stopped: Boolean = false,
    /** 押されて、まだスマホに渡していないボタン。 */
    val command: String = "",
    val commandAt: Long = 0,
    /** Lumaの音だけを止めた鳴動。 */
    val hushed: String = "",
    /** つなぐための番号。受け付けていなければ null。 */
    val code: String? = null,
)

/** スマホから届いた知らせを、いまの状態にまとめる。通信の受け口と画面のあいだに立つ。 */
class PhoneLink(
    private val secrets: SecretStore,
    private val store: LinkStore,
    private val lumaId: () -> String,
    private val lumaName: () -> String,
    private val onPaired: (id: String, name: String) -> Unit,
    private val onLeft: () -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val random = SecureRandom()
    private var lastSeq = 0L
    private var codeUntil = 0L
    private var wrong = 0

    private val _state = MutableStateFlow(LinkState())
    val state: StateFlow<LinkState> = _state

    init {
        val memory = store.load()
        lastSeq = memory.state?.seq ?: 0
        // 鳴っている途中だったことは引き継がない。まだ鳴っていれば、すぐに次の知らせが来る。
        _state.value = LinkState(next = memory.state?.next, snoozeUntil = memory.state?.snoozeUntil, seenAt = memory.seenAt)
    }

    fun handle(request: Request): Response = when (request.path) {
        Protocol.PAIR -> reading<PairRequest>(request.body)?.let(::pair) ?: Response(400, "{}")
        Protocol.STATE ->
            if (!trusted(request.token)) Response(401, LumaJson.encodeToString(StateReply(error = "unpaired")))
            else reading<PhoneState>(request.body)?.let(::accept) ?: Response(400, "{}")
        else -> Response(404, "{}")
    }

    private inline fun <reified T> reading(body: String): T? = try {
        LumaJson.decodeFromString<T>(body)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun trusted(token: String?): Boolean {
        val own = secrets.token(SECRET) ?: return false
        return token != null && MessageDigest.isEqual(own.encodeToByteArray(), token.encodeToByteArray())
    }

    // ---------------- つなぐ ----------------

    /** 設定画面を開いているあいだだけ、番号を出して受け付ける。 */
    @Synchronized
    fun openPairing() {
        wrong = 0
        codeUntil = now() + CODE_MILLIS
        _state.update { it.copy(code = (1..CODE_DIGITS).joinToString("") { random.nextInt(10).toString() }) }
    }

    @Synchronized
    fun closePairing() {
        codeUntil = 0
        _state.update { it.copy(code = null) }
    }

    @Synchronized
    private fun pair(request: PairRequest): Response {
        fun refuse(reason: String) = Response(403, LumaJson.encodeToString(PairReply(error = reason)))
        val code = _state.value.code
        if (code == null || now() > codeUntil) {
            closePairing()
            return refuse("closed")
        }
        if (request.code != code) {
            // 総当たりで当てられないよう、数回まちがえたら番号を作り直す。
            if (++wrong >= MAX_WRONG) openPairing()
            return refuse("code")
        }
        if (request.phoneId.isBlank()) return refuse("code")
        val token = ByteArray(32).also(random::nextBytes).joinToString("") { "%02x".format(it) }
        secrets.setToken(SECRET, token)
        lastSeq = 0
        store.save(LinkMemory())
        _state.value = LinkState(seenAt = now())
        codeUntil = 0
        onPaired(request.phoneId, request.name.trim().take(40).ifEmpty { "スマホ" })
        return Response(200, LumaJson.encodeToString(PairReply(token, lumaId(), lumaName())))
    }

    @Synchronized
    fun forget() {
        secrets.setToken(SECRET, "")
        lastSeq = 0
        store.save(LinkMemory())
        _state.update { LinkState(code = it.code) }
        onLeft()
    }

    // ---------------- 知らせ ----------------

    @Synchronized
    private fun accept(s: PhoneState): Response {
        if (s.bye) {
            forget()
            return Response(200, LumaJson.encodeToString(StateReply()))
        }
        // 遅れて届いた古い知らせで、止めた音を鳴らし直さない。
        if (s.seq <= lastSeq) return Response(200, LumaJson.encodeToString(StateReply()))
        lastSeq = s.seq
        val at = now()
        val old = _state.value
        val same = s.ring != null && s.ring.id == old.ring?.id
        val command = old.command.takeIf { it.isNotEmpty() && s.ring != null && same }
        _state.value = old.copy(
            next = s.next,
            ring = s.ring,
            ringFrom = if (same) old.ringFrom else at - (s.ring?.elapsed ?: 0),
            snoozeUntil = s.snoozeUntil,
            seenAt = at,
            endedAt = if (old.ring != null && s.ring == null) at else old.endedAt,
            ended = if (old.ring != null && s.ring == null) old.ring else old.ended,
            stopped = if (s.ring == null) s.stopped else false,
            command = if (same) old.command else "",
        )
        // 毎秒の知らせのたびには書かない。鳴っていないときの内容だけを覚える。
        if (s.ring == null) store.save(LinkMemory(s, at))
        return Response(200, LumaJson.encodeToString(StateReply(command.orEmpty(), if (command != null) s.ring!!.id else "")))
    }

    // ---------------- 画面のボタン ----------------

    /** スマホは鳴っているあいだ毎秒知らせてくるので、その返事に乗せて渡す。 */
    fun press(command: String) = _state.update { if (it.ring == null) it else it.copy(command = command, commandAt = now()) }

    fun hush() = _state.update { it.copy(hushed = it.ring?.id.orEmpty()) }

    /** 時間がたったものを片付ける。1秒ごとに呼ぶ。 */
    @Synchronized
    fun expire() {
        val at = now()
        if (codeUntil in 1 until at) closePairing()
        _state.update {
            when {
                // 知らせが途切れたまま時間がたったら、鳴りっぱなしにならないよう終わりにする。
                it.ring != null && at - it.seenAt > LOST_MILLIS -> it.copy(ring = null, command = "", ended = null, stopped = false)
                // スマホが受け付けなかったら、もう一度押せるようにボタンへ戻す。
                it.command.isNotEmpty() && at - it.commandAt > PRESS_MILLIS -> it.copy(command = "")
                else -> it
            }
        }
    }

    companion object {
        const val SECRET = "PHONE"
        const val CODE_DIGITS = 6
        const val LOST_MILLIS = 60_000L
        private const val CODE_MILLIS = 10 * 60_000L
        private const val PRESS_MILLIS = 8_000L
        private const val MAX_WRONG = 5
    }
}
