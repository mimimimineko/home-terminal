package io.github.mimimimineko.luma.device

/** Luma を動かしている端末の、電池と通信。まだ分からないものや、ないもの（電池のない端末など）は null。 */
data class DeviceState(val battery: Battery? = null, val network: NetworkState? = null)

/** 電池の残り。[percent] は 0 から 100。 */
data class Battery(val percent: Int, val plugged: Boolean, val charging: Boolean = plugged) {
    val low get() = percent <= LOW_PERCENT && !plugged

    /** 充電器につないでいても、満充電や電池の保護で充電が止まっていることがある。 */
    val detail get() = "$percent%、" + if (charging) "充電中" else if (plugged) "電源につながっています" else if (low) "残りわずかです" else "電源につながっていません"

    private companion object {
        const val LOW_PERCENT = 20
    }
}

enum class NetworkKind(val label: String) { WIFI("Wi-Fi"), ETHERNET("有線LAN"), MOBILE("モバイル通信"), OTHER("通信"), NONE("未接続") }

/** いま使っている通信。[online] はインターネットまで届くか、[level] は Wi-Fi の電波の強さで 0 から 4。分からなければ null。 */
data class NetworkState(val kind: NetworkKind, val online: Boolean = true, val level: Int? = null) {
    val trouble get() = kind == NetworkKind.NONE || !online

    /** 札に出す短いことば。 */
    val short get() = if (kind == NetworkKind.NONE || online) kind.label else "${kind.label} ネットなし"

    val detail get() = when {
        kind == NetworkKind.NONE -> "どこにもつながっていません"
        !online -> "${kind.label}につながっていますが、インターネットに出られません"
        level != null -> "${kind.label}、電波は" + if (level >= 3) "強い" else if (level == 2) "ふつう" else "弱い"
        else -> kind.label
    }

    companion object {
        val NONE = NetworkState(NetworkKind.NONE, online = false)

        /** 電波の強さ（dBm）を 0 から 4 に分ける。 */
        fun levelOf(dbm: Int): Int = WEAKEST_DBM.count { dbm >= it }

        private val WEAKEST_DBM = listOf(-88, -77, -66, -55)
    }
}
