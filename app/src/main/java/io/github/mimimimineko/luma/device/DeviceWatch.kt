package io.github.mimimimineko.luma.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** この端末の電池と通信を見張る。変わったときに知らせが来るので、こちらからは読みに行かない。 */
class DeviceWatch(private val context: Context, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(DeviceState())
    val state: StateFlow<DeviceState> = _state

    private val network = MutableStateFlow<NetworkState?>(null)

    fun start() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = _state.update { it.copy(battery = batteryOf(intent)) }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)

        val manager = context.getSystemService(ConnectivityManager::class.java)
        // 初めからつながっていないと、何も知らせが来ない。
        if (manager.activeNetwork == null) network.value = NetworkState.NONE
        manager.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    this@DeviceWatch.network.value = networkOf(capabilities)
                }

                override fun onLost(network: Network) {
                    this@DeviceWatch.network.value = NetworkState.NONE
                }
            },
        )
        scope.launch {
            network.collectLatest { now ->
                // つなぎ直しの途中や、つながった直後の確認中に、問題があるように見せない。
                if (now?.trouble == true) delay(SETTLE_MILLIS)
                _state.update { it.copy(network = now) }
            }
        }
    }

    internal companion object {
        const val SETTLE_MILLIS = 5_000L

        fun batteryOf(intent: Intent): Battery? {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (!intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) || level < 0 || scale <= 0) return null
            return Battery(
                level * 100 / scale,
                plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
                charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING,
            )
        }

        fun networkOf(c: NetworkCapabilities): NetworkState {
            // VPN は下の通信の種類も持っているので、そちらを先に見る。
            val kind = when {
                c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
                c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
                c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.MOBILE
                else -> NetworkKind.OTHER
            }
            val dbm = if (Build.VERSION.SDK_INT >= 29) c.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED } else null
            return NetworkState(
                kind, c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                dbm?.takeIf { kind == NetworkKind.WIFI }?.let(NetworkState::levelOf),
            )
        }
    }
}
