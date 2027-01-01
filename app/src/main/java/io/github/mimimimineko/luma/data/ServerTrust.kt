package io.github.mimimimineko.luma.data

import android.annotation.SuppressLint
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.time.Instant
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSession
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import okhttp3.OkHttpClient

/** 確認できなかった証明書。本人が見て、信頼するかを決めるためのもの。 */
data class ServerCertificate(val fingerprint: String, val name: String, val expires: Instant) {
    /** サーバー側で表示される形に合わせた、2桁ずつの区切り。 */
    val readable get() = fingerprint.uppercase().chunked(2).joinToString(":")

    companion object {
        fun of(certificate: X509Certificate) = ServerCertificate(
            fingerprint = MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString("") { "%02x".format(it) },
            name = certificate.subjectX500Principal.name,
            expires = certificate.notAfter.toInstant(),
        )
    }
}

/** 読んだ証明書。[url] は読めた https:// のURL。[known] なら端末が自分で確認でき、信頼の設定はいらない。 */
data class FoundCertificate(val certificate: ServerCertificate, val url: String, val known: Boolean)

/**
 * ふつうの確認に加えて、本人が信頼した1枚の証明書([trusted] は SHA-256)だけを通す。
 *
 * 確認そのものを切ると、なりすましたサーバーへトークンを渡してしまう。1枚に絞れば、自己証明書でも相手を確かめられる。
 * 信頼した証明書は、名前や期限が合わなくても通す。IPアドレスでつなぐ家の中のサーバーでは、名前が合わないことが多い。
 */
@SuppressLint("CustomX509TrustManager") // 確認は端末のものに任せ、信頼済みの1枚だけを足す。
class ServerTrust(private val trusted: String) : X509ExtendedTrustManager() {
    private val system = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        .apply { init(null as KeyStore?) }
        .trustManagers.filterIsInstance<X509ExtendedTrustManager>().first()

    /** 最後に断った証明書。 */
    @Volatile
    var rejected: ServerCertificate? = null
        private set

    fun install(client: OkHttpClient): OkHttpClient {
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(this@ServerTrust), null) }
        return client.newBuilder()
            .sslSocketFactory(context.socketFactory, this)
            .hostnameVerifier(NameCheck(client.hostnameVerifier))
            .build()
    }

    private inline fun check(chain: Array<X509Certificate>, bySystem: () -> Unit) {
        val certificate = ServerCertificate.of(chain[0])
        if (certificate.fingerprint == trusted) return
        try {
            bySystem()
        } catch (e: CertificateException) {
            rejected = certificate
            throw e
        }
    }

    private inner class NameCheck(private val usual: HostnameVerifier) : HostnameVerifier {
        override fun verify(hostname: String, session: SSLSession): Boolean {
            val certificate = ServerCertificate.of(session.peerCertificates[0] as X509Certificate)
            if (certificate.fingerprint == trusted || usual.verify(hostname, session)) return true
            rejected = certificate
            return false
        }
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
        check(chain) { system.checkServerTrusted(chain, authType) }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) =
        check(chain) { system.checkServerTrusted(chain, authType, socket) }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) =
        check(chain) { system.checkServerTrusted(chain, authType, engine) }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = system.checkClientTrusted(chain, authType)
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) = system.checkClientTrusted(chain, authType, socket)
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) = system.checkClientTrusted(chain, authType, engine)

    override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
}
