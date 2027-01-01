package io.github.mimimimineko.luma

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.MonitorState
import io.github.mimimimineko.luma.data.ServerCertificate
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Server
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.settings.SettingsPage
import io.github.mimimimineko.luma.ui.settings.SettingsScreen
import io.github.mimimimineko.luma.ui.theme.AppChrome
import java.time.Instant
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = OfflineLumaApp::class, qualifiers = "w1280dp-h800dp-land-mdpi")
class CertificateQuestionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun zabbixCanBeTrusted() = trusting(Source.ZABBIX) { it.zabbix }
    @Test fun grafanaCanBeTrusted() = trusting(Source.GRAFANA) { it.grafana }

    private fun trusting(source: Source, server: (Settings) -> Server) {
        val app = RuntimeEnvironment.getApplication() as LumaApp
        val url = "https://192.168.1.10/monitor"
        val certificate = ServerCertificate("ab".repeat(32), "CN=nas.local", Instant.parse("2036-01-01T00:00:00Z"))
        val settings = if (source == Source.ZABBIX) Settings(zabbix = Server(url)) else Settings(grafana = Server(url))
        val monitor = MonitorState(
            sources = mapOf(source to Feed(error = "サーバーの証明書を確認できません")),
            rejected = mapOf(source to certificate),
        )
        compose.setContent {
            AppChrome { SettingsScreen(app, LumaConfig(settings = settings), BoardData(ZonedDateTime.now(), settings, monitor = monitor), {}, {}, {}, SettingsPage.MONITOR, {}) }
        }
        compose.onNodeWithText("この証明書を信頼する").performScrollTo()
        compose.onRoot().captureRoboImage("build/screens/certificate-${source.name.lowercase()}.png")
        compose.onNodeWithText("この証明書を信頼する").performClick()
        compose.waitUntil(5_000) {
            // 保存の結果を画面が見ていないので、届いた知らせを自分で流す。
            ShadowLooper.idleMainLooper()
            app.config.value?.settings?.let(server)?.certificate?.isNotEmpty() == true
        }
        assertEquals(Server(url, certificate.fingerprint), server(app.config.value!!.settings))
    }
}
