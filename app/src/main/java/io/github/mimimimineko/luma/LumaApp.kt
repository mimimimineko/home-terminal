package io.github.mimimimineko.luma

import android.app.Application
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.DataRepository
import io.github.mimimimineko.luma.data.FrameMedia
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.KeystoreSecretStore
import io.github.mimimimineko.luma.data.LineFinder
import io.github.mimimimineko.luma.data.OpenMeteo
import io.github.mimimimineko.luma.data.PlaceFinder
import io.github.mimimimineko.luma.data.SecretStore
import io.github.mimimimineko.luma.data.SharedAlbum
import io.github.mimimimineko.luma.data.SharedAlbums
import io.github.mimimimineko.luma.data.SignImages
import io.github.mimimimineko.luma.data.configStore
import io.github.mimimimineko.luma.data.stillAcknowledged
import io.github.mimimimineko.luma.device.DeviceWatch
import io.github.mimimimineko.luma.display.DisplayController
import io.github.mimimimineko.luma.display.Panel
import io.github.mimimimineko.luma.display.ScreenOffAdmin
import io.github.mimimimineko.luma.display.WakePermission
import io.github.mimimimineko.luma.link.LinkController
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.GuestWifi
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

open class LumaApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store by lazy { configStore(this) }

    /** 読み込みが終わるまでは null。 */
    val config: StateFlow<LumaConfig?> by lazy { store.data.stateIn(scope, SharingStarted.Eagerly, null) }
    val settings: StateFlow<Settings> by lazy {
        config.filterNotNull().map { it.settings }.stateIn(scope, SharingStarted.Eagerly, Settings())
    }

    protected open fun createHttp() = Http()
    val http by lazy { createHttp() }
    val openMeteo by lazy { OpenMeteo(http) }
    val places by lazy { PlaceFinder(openMeteo) { resources.openRawResource(R.raw.municipalities).bufferedReader().use { it.readLines() } } }
    protected open fun createSecrets(): SecretStore = KeystoreSecretStore(this)
    val secrets by lazy { createSecrets() }
    val data by lazy { DataRepository(scope, config.filterNotNull().map { it.settings }, secrets, http, openMeteo, trainLines = config.filterNotNull().map { it.trainLines }, stationPicks = config.filterNotNull().map { it.stations }, prefecture = { places.prefecture(it) }) }
    val lines by lazy { LineFinder(data.odpt, secrets, data.odptStations) }
    val signs by lazy { SignImages(this) }
    val albums by lazy { SharedAlbums(scope, config.filterNotNull().map { it.albums }, SharedAlbum(http), File(filesDir, "albums")) }
    val link by lazy {
        LinkController(this, scope, settings, secrets, change = { f -> updateSettings { it.copy(phone = f(it.phone)) } }, onRing = ::comeForward)
    }
    private val _guestPassword by lazy { MutableStateFlow(secrets.token(GUEST_SECRET).orEmpty()) }

    /** 来客用Wi-Fiのパスワード。保存していなければ空。 */
    val guestPassword: StateFlow<String> get() = _guestPassword

    /** [password] が null なら、保存してあるものを使い続ける。 */
    fun saveGuestWifi(wifi: GuestWifi, password: String?) {
        if (password != null) {
            secrets.setToken(GUEST_SECRET, password)
            _guestPassword.value = password.trim()
        }
        updateSettings { it.copy(guest = wifi) }
    }

    val display by lazy { DisplayController(this, scope, settings, link.glow) { ScreenOffAdmin.isActive(this) && WakePermission.isGranted(this) } }

    val device by lazy { DeviceWatch(this, scope) }

    /** 「確認した」アラートの目印（[Alert.mark]）と、押した時刻。同じアラートで何度も画面をふさがない。 */
    val acknowledged = MutableStateFlow(emptyMap<String, Instant>())

    private var started = false

    /** 画面が前に出ているか。[MainActivity] が知らせる。 */
    var visible = false

    /** 鳴ったとき、ほかのアプリを使っていても朝の画面を出す。「重ねて表示」の許可があるときだけできる。 */
    private fun comeForward() {
        if (visible || display.state.value.panel == Panel.OFF || !android.provider.Settings.canDrawOverlays(this)) return
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** 画面か見張りが必要としたときに1度だけ動かす。 */
    fun startOnce() {
        if (started) return
        started = true
        data.start()
        albums.start()
        link.start()
        display.start()
        device.start()
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    data.refreshNow()
                    albums.refreshNow()
                }
            },
        )
        scope.launch {
            // 外した路線の画像と、枠から外した写真を片づける。設定を読み終えるまでは、どれが要らないか分からない。
            signs.keepOnly(config.filterNotNull().first().trainLines.map { it.image }.toSet())
            FrameMedia.of(this@LumaApp).keepOnly(config.filterNotNull().first().frameFiles)
        }
        scope.launch { data.trains.collect { forget() } }
        scope.launch {
            var known = emptySet<String>()
            data.monitor.collect { state ->
                val critical = state.alerts.filter { it.severity == Severity.CRITICAL }.map { it.id }.toSet()
                if ((critical - known).isNotEmpty()) display.criticalAlert()
                known = critical
                forget()
            }
        }
    }

    /**
     * 終わったアラートの「確認した」を忘れ、次に起きたときにまた知らせる。
     * 電車は、平常に戻ったと分かったときだけ忘れる。情報が届かないあいだに忘れると、同じ乱れをもう一度知らせてしまう。
     */
    private fun forget() {
        val lines = config.value?.trainLines.orEmpty()
        val still = stillAcknowledged(acknowledged.value.keys, data.monitor.value.alerts, lines, data.trains.value)
        acknowledged.value = acknowledged.value.filterKeys { it in still }
    }

    fun updateSettings(change: (Settings) -> Settings) {
        scope.launch { store.updateData { it.copy(settings = change(it.settings)) } }
    }

    fun updateBoard(change: (Board) -> Board) {
        scope.launch { store.updateData { it.copy(board = change(it.board)) } }
    }

    private companion object {
        const val GUEST_SECRET = "GUEST_WIFI"
    }
}
