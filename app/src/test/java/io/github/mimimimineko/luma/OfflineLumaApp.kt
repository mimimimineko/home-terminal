package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Http
import java.net.UnknownHostException
import okhttp3.OkHttpClient

/** テストから外のサーバーへつながないようにしたアプリ。 */
class OfflineLumaApp : LumaApp() {
    override fun createHttp() = Http(OkHttpClient.Builder().addInterceptor { throw UnknownHostException("テスト中") }.build())
}
