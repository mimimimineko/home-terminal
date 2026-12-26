package io.github.mimimimineko.luma

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import io.github.mimimimineko.luma.data.DataRepository
import io.github.mimimimineko.luma.data.Http
import io.github.mimimimineko.luma.data.KeystoreSecretStore
import io.github.mimimimineko.luma.data.OpenMeteo
import io.github.mimimimineko.luma.data.PlaceFinder
import io.github.mimimimineko.luma.data.SecretStore
import io.github.mimimimineko.luma.data.configStore
import io.github.mimimimineko.luma.display.DisplayController
import io.github.mimimimineko.luma.display.ScreenOffAdmin
import io.github.mimimimineko.luma.display.WakePermission
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.LumaConfig
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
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
    val secrets: SecretStore by lazy { KeystoreSecretStore(this) }
    val data by lazy { DataRepository(scope, config.filterNotNull().map { it.settings }, secrets, http, openMeteo) }
    val display by lazy { DisplayController(this, scope, settings) { ScreenOffAdmin.isActive(this) && WakePermission.isGranted(this) } }

    /** 「確認した」アラート。同じアラートで何度も画面をふさがない。 */
    val acknowledged = MutableStateFlow(emptySet<String>())

    private var started = false

    /** 画面か見張りが必要としたときに1度だけ動かす。 */
    fun startOnce() {
        if (started) return
        started = true
        data.start()
        display.start()
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = data.refreshNow()
            },
        )
        scope.launch {
            var known = emptySet<String>()
            data.monitor.collect { state ->
                val critical = state.alerts.filter { it.severity == Severity.CRITICAL }.map { it.id }.toSet()
                if ((critical - known).isNotEmpty()) display.criticalAlert()
                known = critical
                acknowledged.value = acknowledged.value.intersect(state.alerts.map { it.id }.toSet())
            }
        }
    }

    fun updateSettings(change: (Settings) -> Settings) {
        scope.launch { store.updateData { it.copy(settings = change(it.settings)) } }
    }

    fun updateBoard(change: (Board) -> Board) {
        scope.launch { store.updateData { it.copy(board = change(it.board)) } }
    }
}
