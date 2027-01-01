package io.github.mimimimineko.luma.link

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import io.github.mimimimineko.luma.data.LumaJson
import io.github.mimimimineko.luma.data.SecretStore
import io.github.mimimimineko.luma.model.PhoneSettings
import io.github.mimimimineko.luma.model.Settings
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

private class PrefsLinkStore(context: Context) : LinkStore {
    private val prefs = context.getSharedPreferences("link", Context.MODE_PRIVATE)

    override fun load(): LinkMemory = try {
        prefs.getString("memory", null)?.let { LumaJson.decodeFromString<LinkMemory>(it) } ?: LinkMemory()
    } catch (e: SerializationException) {
        LinkMemory()
    }

    override fun save(memory: LinkMemory) = prefs.edit().putString("memory", LumaJson.encodeToString(memory)).apply()

    /** この端末のLumaを見分ける名前。IPアドレスが変わっても、スマホが同じLumaを見つけられる。 */
    val lumaId: String
        get() = prefs.getString("id", null) ?: UUID.randomUUID().toString().take(8).also { prefs.edit().putString("id", it).apply() }
}

/** スマホとの連携を動かす。受け口を開き、家の中から見つけられるようにし、朝の画面と音を出す時を決める。 */
class LinkController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: StateFlow<Settings>,
    secrets: SecretStore,
    private val change: ((PhoneSettings) -> PhoneSettings) -> Unit,
    private val onRing: () -> Unit,
) {
    private val store = PrefsLinkStore(context)
    val link = PhoneLink(
        secrets, store,
        lumaId = { store.lumaId },
        lumaName = { "Luma（${Build.MODEL}）" },
        onPaired = { id, name -> change { it.copy(id = id, name = name) } },
        onLeft = { change { it.copy(id = "", name = "") } },
    )
    private val server = LinkServer(link::handle)
    private val player = RingPlayer(context)

    private val _morning = MutableStateFlow<Morning?>(null)
    val morning: StateFlow<Morning?> = _morning

    private val _glow = MutableStateFlow<Float?>(null)

    /** 朝の画面を出すあいだの画面の明るさ。出さないときは null。 */
    val glow: StateFlow<Float?> = _glow

    private val _words = MutableStateFlow<PhoneWords?>(null)
    val words: StateFlow<PhoneWords?> = _words

    private val _address = MutableStateFlow<String?>(null)

    /** スマホで自動で見つからないときに、手で入れてもらうアドレス。 */
    val address: StateFlow<String?> = _address

    private var dismissed = 0L
    private val lans = mutableSetOf<Network>()
    private var ringing = ""

    fun start() {
        try {
            server.start()
            advertise()
        } catch (e: IOException) {
            Log.w("Luma", "link server", e)
        }
        watchNetwork()
        scope.launch {
            while (true) {
                evaluate()
                delay(TICK_MILLIS)
            }
        }
        // 届いた知らせは、次の見回りを待たずにすぐ画面と音へ移す。
        scope.launch { link.state.collect { evaluate() } }
    }

    fun evaluate() {
        link.expire()
        val now = System.currentTimeMillis()
        val phone = settings.value.phone
        val zone = ZoneId.systemDefault()
        val state = link.state.value
        val morning = Morning.of(state, phone, now, dismissed, zone)
        val ring = (morning as? Morning.Ringing)?.ring
        if (ring != null && ring.id != ringing) onRing()
        ringing = ring?.id.orEmpty()
        _morning.value = morning
        _glow.value = when (morning) {
            null -> null
            // 目は暗いところの変化に敏感なので、はじめはゆっくり明るくする。
            is Morning.Dawn -> 0.01f + 0.79f * morning.progress * morning.progress
            is Morning.Ringing -> 1f
            is Morning.Greeting -> 0.8f
        }
        _words.value = PhoneWords.of(state, phone, _address.value != null, now) { at -> Instant.ofEpochMilli(at).atZone(zone).let { "%d:%02d".format(it.hour, it.minute) } }
        if (ring != null && phone.sound && !morning.hushed) player.play(ring, state.ringFrom, phone.volume) else player.stop()
    }

    /** 朝焼けや「おはようございます」を、触って閉じる。 */
    fun dismiss() {
        dismissed = System.currentTimeMillis()
        evaluate()
    }

    // ---------------- 家のネットワーク ----------------

    private fun watchNetwork() {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = changed { lans += network }
            override fun onLost(network: Network) = changed { lans -= network }
        }
        for (kind in listOf(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_ETHERNET)) {
            // インターネットに出られなくても、家の中だけで通じていればよい。
            manager.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(kind).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback,
            )
        }
    }

    private fun changed(change: () -> Unit) {
        scope.launch {
            change()
            _address.value = if (lans.isEmpty()) null else localAddress()
            // つながった直後は、まだアドレスが決まっていないことがある。
            if (lans.isNotEmpty() && _address.value == null) {
                delay(3_000)
                _address.value = localAddress()
            }
            evaluate()
        }
    }

    private fun localAddress(): String? = try {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback && (it.name.startsWith("wlan") || it.name.startsWith("eth")) }
            .flatMap { it.inetAddresses.asSequence() }
            .filterIsInstance<Inet4Address>().firstOrNull { !it.isLinkLocalAddress }
            ?.let { if (server.port == Protocol.PORT) it.hostAddress else "${it.hostAddress}:${server.port}" }
    } catch (e: IOException) {
        null
    }

    private fun advertise() {
        val info = NsdServiceInfo().apply {
            serviceName = "Luma-${store.lumaId}"
            serviceType = Protocol.SERVICE
            port = server.port
            setAttribute("id", store.lumaId)
            setAttribute("name", Build.MODEL.take(60))
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                Log.w("Luma", "nsd $error")
            }
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
        }
        context.getSystemService(NsdManager::class.java)?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    private companion object {
        const val TICK_MILLIS = 1_000L
    }
}
