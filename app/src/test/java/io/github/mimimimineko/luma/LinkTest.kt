package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.data.SecretStore
import io.github.mimimimineko.luma.link.LinkMemory
import io.github.mimimimineko.luma.link.LinkServer
import io.github.mimimimineko.luma.link.LinkState
import io.github.mimimimineko.luma.link.LinkStore
import io.github.mimimimineko.luma.link.Morning
import io.github.mimimimineko.luma.link.NextAlarm
import io.github.mimimimineko.luma.link.PairReply
import io.github.mimimimineko.luma.link.PairRequest
import io.github.mimimimineko.luma.link.PhoneLink
import io.github.mimimimineko.luma.link.PhoneRing
import io.github.mimimimineko.luma.link.PhoneState
import io.github.mimimimineko.luma.link.PhoneWords
import io.github.mimimimineko.luma.link.Protocol
import io.github.mimimimineko.luma.link.Request
import io.github.mimimimineko.luma.link.RingPlayer
import io.github.mimimimineko.luma.link.StateReply
import io.github.mimimimineko.luma.model.PhoneSettings
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URI
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkTest {
    private var now = LocalDateTime.of(2027, 1, 5, 6, 30).atZone(Samples.tokyo).toInstant().toEpochMilli()
    private val saved = HashMap<String, String>()
    private val secrets = object : SecretStore {
        override fun token(name: String) = saved[name]?.takeIf { it.isNotEmpty() }
        override fun setToken(name: String, token: String) { saved[name] = token }
    }
    private var memory = LinkMemory()
    private val store = object : LinkStore {
        override fun load() = memory
        override fun save(memory: LinkMemory) { this@LinkTest.memory = memory }
    }
    private var paired = ""
    private fun link() = PhoneLink(secrets, store, { "luma" }, { "Luma" }, { id, _ -> paired = id }, { paired = "" }, { now })
    private val link = link()
    private var token = ""
    private var seq = 0L
    private val ring = PhoneRing("r1", "起きる", snooze = 5)

    private fun pair(code: String) = link.handle(Request(Protocol.PAIR, null, LumaJson.encodeToString(PairRequest(code, "p1", "Pixel"))))
        .let { it.code to LumaJson.decodeFromString<PairReply>(it.body) }

    private fun connect() {
        link.openPairing()
        token = pair(link.state.value.code!!).second.token
    }

    private fun send(s: PhoneState, with: String? = token) = link.handle(Request(Protocol.STATE, with, LumaJson.encodeToString(s)))
    private fun sent(ring: PhoneRing? = null, next: NextAlarm? = null, stopped: Boolean = false, snooze: Long? = null): StateReply =
        LumaJson.decodeFromString(send(PhoneState(++seq, next, ring, snooze, stopped)).body)

    @Test
    fun pairsOnlyWithTheShownNumberWhileItIsOpen() {
        assertEquals("closed", pair("123456").second.error)
        link.openPairing()
        val code = link.state.value.code!!
        val wrong = if (code == "000000") "111111" else "000000"
        assertEquals(403, pair(wrong).first)
        assertEquals("", paired)
        val (status, reply) = pair(code)
        assertEquals(200, status)
        assertEquals("p1", paired)
        assertEquals(64, reply.token.length)
        assertNull("つないだら番号は消える", link.state.value.code)
        assertEquals("同じ番号は2度使えない", 403, pair(code).first)
    }

    @Test
    fun theNumberChangesAfterManyWrongTriesAndExpires() {
        link.openPairing()
        val code = link.state.value.code!!
        val wrong = if (code == "000000") "111111" else "000000"
        repeat(5) { pair(wrong) }
        assertNotEquals(code, link.state.value.code)
        now += 11 * 60_000
        link.expire()
        assertNull(link.state.value.code)
    }

    @Test
    fun strangersAreRefused() {
        connect()
        assertEquals(401, send(PhoneState(1), null).code)
        assertEquals(401, send(PhoneState(1), "x".repeat(64)).code)
        assertEquals(400, link.handle(Request(Protocol.STATE, token, "{")).code)
    }

    @Test
    fun aLateOldMessageDoesNotRingAgain() {
        connect()
        sent(ring)
        sent(stopped = true)
        send(PhoneState(1, ring = ring))
        assertNull(link.state.value.ring)
        assertTrue(link.state.value.stopped)
    }

    @Test
    fun aButtonReachesOnlyTheRingItWasPressedFor() {
        connect()
        sent(ring)
        link.press(StateReply.SNOOZE)
        assertEquals(StateReply("snooze", "r1"), sent(ring))
        sent(snooze = now + 300_000)
        assertEquals("", sent(ring.copy(id = "r2")).command)
        // スマホが受け付けなければ、ボタンへ戻る。
        link.press(StateReply.STOP)
        now += 9_000
        link.expire()
        assertEquals("", link.state.value.command)
    }

    @Test
    fun ringingEndsWhenThePhoneDisappears() {
        connect()
        sent(ring)
        now += 30_000
        link.expire()
        assertFalse((morning() as Morning.Ringing).reachable)
        now += 31_000
        link.expire()
        assertNull("知らせが途切れて終わったときは、あいさつもしない", morning())
    }

    @Test
    fun remembersTheNextAlarmAfterRestart() {
        connect()
        sent(next = NextAlarm(now + 1000))
        assertEquals(now + 1000, link().state.value.next!!.at)
    }

    @Test
    fun leavingFromThePhoneForgetsIt() {
        connect()
        send(PhoneState(++seq, bye = true))
        assertEquals("", paired)
        assertEquals(401, send(PhoneState(++seq)).code)
    }

    private val settings = PhoneSettings("Pixel", "p1", dawnMinutes = 10)
    private fun morning(state: LinkState = link.state.value, s: PhoneSettings = settings, dismissed: Long = 0) = Morning.of(state, s, now, dismissed, Samples.tokyo)

    @Test
    fun dawnRisesBeforeTheAlarm() {
        val next = NextAlarm(now + 5 * 60_000)
        assertEquals(0.5f, (morning(LinkState(next = next)) as Morning.Dawn).progress, 0.01f)
        assertNull(morning(LinkState(next = NextAlarm(now + 11 * 60_000))))
        assertNull("触って閉じた", morning(LinkState(next = next), dismissed = now))
        assertNull("二度寝のあいだ", morning(LinkState(next = next, snoozeUntil = next.at)))
        assertNull(morning(LinkState(next = next), settings.copy(dawnMinutes = 0)))
        assertNull("つないでいない", morning(LinkState(next = next), PhoneSettings()))
    }

    @Test
    fun greetsOnlyWhenStopped() {
        connect()
        sent(ring)
        assertTrue(morning() is Morning.Ringing)
        sent(stopped = true)
        assertTrue(morning() is Morning.Greeting)
        now += 4 * 60_000
        assertNull(morning())
        sent(ring.copy(id = "r2"))
        sent(snooze = now + 300_000)
        assertNull("スヌーズではあいさつしない", morning())
        sent(ring.copy(id = "r3", test = true))
        sent(stopped = true)
        assertNull("テストではあいさつしない", morning())
    }

    @Test
    fun wordsTellTroubleFromRest() {
        fun words(s: LinkState, online: Boolean = true) = PhoneWords.of(s, settings, online, now) { "0:00" }!!
        assertEquals("接続中", words(LinkState(seenAt = now - 60_000)).short)
        assertEquals("待機中", words(LinkState(seenAt = now - 3 * 3_600_000)).short)
        assertTrue(words(LinkState(seenAt = now - 11 * 3_600_000)).trouble)
        assertTrue(words(LinkState(seenAt = now - 600_000, next = NextAlarm(now - 120_000))).trouble)
        assertTrue(words(LinkState(seenAt = now), online = false).trouble)
        assertNull(PhoneWords.of(LinkState(), PhoneSettings(), true, now) { "" })
    }

    @Test
    fun soundRisesAndGivesWayToTheVoice() {
        assertTrue(RingPlayer.level(0, 30, false) < 0.05f)
        assertEquals(1f, RingPlayer.level(30_000, 30, false), 0.001f)
        assertEquals(1f, RingPlayer.level(0, 0, false), 0.001f)
        assertTrue(RingPlayer.level(30_000, 30, true) < 0.2f)
    }

    @Test
    fun theServerAnswersPostsAndRefusesTheRest() {
        connect()
        val server = LinkServer(link::handle)
        server.start(0)
        try {
            fun post(method: String = "POST", origin: String? = null): Int =
                (URI("http://127.0.0.1:${server.port}${Protocol.STATE}").toURL().openConnection() as HttpURLConnection).run {
                    requestMethod = method
                    setRequestProperty("Authorization", "Bearer $token")
                    if (origin != null) setRequestProperty("X-Test", origin)
                    if (method == "POST") {
                        doOutput = true
                        outputStream.use { it.write(LumaJson.encodeToString(PhoneState(++seq, ring = ring)).encodeToByteArray()) }
                    }
                    responseCode.also { disconnect() }
                }
            assertEquals(200, post())
            assertEquals("r1", link.state.value.ring!!.id)
            assertEquals(405, post("GET"))
            fun raw(text: String) = Socket("127.0.0.1", server.port).use {
                it.getOutputStream().write(text.encodeToByteArray())
                it.getInputStream().bufferedReader().readLine().split(' ')[1].toInt()
            }
            assertEquals("外のページから送られたもの", 403, raw("POST /v1/state HTTP/1.1\r\nOrigin: http://evil\r\nContent-Length: 2\r\n\r\n{}"))
            assertEquals(413, raw("POST /v1/state HTTP/1.1\r\nContent-Length: 99999999\r\n\r\n"))
            assertEquals(411, raw("POST /v1/state HTTP/1.1\r\n\r\n"))
        } finally {
            server.stop()
        }
    }
}
