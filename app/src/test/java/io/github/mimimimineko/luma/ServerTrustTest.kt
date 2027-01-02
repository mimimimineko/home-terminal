package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.DataRepository
import io.github.mimimimineko.luma.data.GrafanaSource
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.OpenMeteo
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.SecretStore
import io.github.mimimimineko.luma.data.ServerCertificate
import io.github.mimimimineko.luma.data.SourceException
import io.github.mimimimineko.luma.model.Server
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Source
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** 本物の自己証明書を使ったサーバーに、暗号化した接続でつなぐ。 */
class ServerTrustTest {
    // 名前も期限も合わない、家の中でよくある証明書。
    private val own = HeldCertificate.Builder().commonName("nas.local").validityInterval(0, 1_000).build()
    private val other = HeldCertificate.Builder().commonName("nas.local").addSubjectAlternativeName("localhost").build()
    private val server = MockWebServer()

    @Before
    fun start() = serve(server, own)

    @After
    fun stop() = server.close()

    private fun serve(server: MockWebServer, certificate: HeldCertificate) {
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        server.start()
    }

    private fun print(certificate: HeldCertificate) = ServerCertificate.of(certificate.certificate).fingerprint

    private suspend fun failure(http: Http): SourceException {
        try {
            http.get(server.url("/"), "secret")
        } catch (e: SourceException) {
            return e
        }
        fail("つながらないはずだった")
        error("")
    }

    @Test
    fun unknownCertificateIsRefusedAndShownBeforeTheTokenIsSent() = runBlocking {
        val e = failure(Http().trusting(""))
        assertEquals(print(own), e.certificate?.fingerprint)
        assertTrue("nas.local" in e.certificate!!.name)
        assertNull("トークンはまだ送らない", server.takeRequest(200, TimeUnit.MILLISECONDS)?.headers?.get("Authorization"))
    }

    /** IPv6 と IPv4 の両方を持つ名前では、片方につながらない失敗と証明書の失敗が混ざる。 */
    @Test
    fun certificateIsShownEvenWhenAnotherAddressIsUnreachable() = runBlocking {
        for (order in listOf(listOf("127.0.0.9", "127.0.0.1"), listOf("127.0.0.1", "127.0.0.9"))) {
            val client = OkHttpClient.Builder().dns { order.map(InetAddress::getByName) }.build()
            val e = failure(Http(client).trusting(""))
            assertEquals("$order: ${e.message}、${e.cause}", print(own), e.certificate?.fingerprint)
        }
    }

    @Test
    fun trustedCertificateConnects() = runBlocking {
        server.enqueue(MockResponse(body = "ok"))
        assertEquals("ok", Http().trusting(print(own)).get(server.url("/"), "secret"))
        assertEquals("Bearer secret", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun trustDoesNotExtendToAnotherCertificate() = runBlocking {
        assertEquals(print(own), failure(Http().trusting(print(other))).certificate?.fingerprint)
    }

    @Test
    fun ordinaryConnectionStillRefuses() = runBlocking {
        val e = failure(Http())
        assertNull(e.certificate)
    }

    @Test
    fun trustingInSettingsReconnectsAndClearsTheQuestion() = runBlocking {
        val settings = MutableStateFlow(Settings(grafana = Server(server.url("/").toString())))
        val secrets = object : SecretStore {
            override fun token(name: String) = "secret"
            override fun setToken(name: String, token: String) = Unit
        }
        val scope = CoroutineScope(Dispatchers.Default)
        val unreachable = OpenMeteo(Http(), "http://127.0.0.1:1/", "http://127.0.0.1:1/")
        val data = DataRepository(scope, settings, secrets, Http(), unreachable, odpt = OdptTrains(Http()) { "http://127.0.0.1:1/" })
        try {
            data.start()
            val asked = withTimeout(10_000) { data.monitor.first { Source.GRAFANA in it.rejected } }.rejected.getValue(Source.GRAFANA)
            repeat(2) { server.enqueue(MockResponse(body = "[]")) }
            settings.value = Settings(grafana = settings.value.grafana.copy(certificate = asked.fingerprint))
            val state = withTimeout(10_000) { data.monitor.first { it.sources[Source.GRAFANA]?.value != null } }
            assertTrue(state.rejected.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    /** つなぐ前に、証明書だけを読んで見せる。http:// と書いてあっても読める。 */
    @Test
    fun theCertificateCanBeReadBeforeConnecting() = runBlocking {
        val at = "${server.hostName}:${server.port}"
        for (text in listOf("https://$at/grafana/", "http://$at/grafana", " $at/grafana ")) {
            val found = Http().certificate(text)
            assertEquals(print(own), found.certificate.fingerprint)
            assertEquals("https://$at/grafana", found.url)
            assertTrue("端末だけでは確かめられない", !found.known)
        }
    }

    @Test
    fun redirectToHttpsIsExplained() = runBlocking {
        MockWebServer().use { plain ->
            plain.start()
            plain.enqueue(MockResponse.Builder().code(301).addHeader("Location", server.url("/").toString()).build())
            try {
                GrafanaSource(Http().trusting(""), plain.url("/").toString(), "t").status()
                fail("転送先へは行かないはず")
            } catch (e: SourceException) {
                assertTrue(e.message!!, "https://" in e.message!!)
            }
        }
    }
}
