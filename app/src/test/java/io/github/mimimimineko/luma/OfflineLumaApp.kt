package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.SecretStore
import java.net.UnknownHostException
import okhttp3.OkHttpClient

/** テストから外のサーバーへつながないようにしたアプリ。テストの中には Keystore がないので、トークンは覚えておくだけにする。 */
class OfflineLumaApp : LumaApp() {
    override fun createHttp() = Http(OkHttpClient.Builder().addInterceptor { throw UnknownHostException("テスト中") }.build())

    override fun createSecrets() = object : SecretStore {
        private val saved = HashMap<String, String>()
        override fun token(name: String) = saved[name]?.takeIf { it.isNotBlank() }
        override fun setToken(name: String, token: String) { saved[name] = token }
    }
}
