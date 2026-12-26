package io.github.mimimimineko.luma.model

import kotlinx.serialization.Serializable

@Serializable
data class LumaConfig(
    val board: Board = Board(),
    val settings: Settings = Settings(),
)

@Serializable
data class Settings(
    val place: Place = Place("東京", 35.6812, 139.7671),
    val grafana: Server = Server(),
    val zabbix: Server = Server(),
    val metrics: List<Metric> = emptyList(),
    val display: DisplaySettings = DisplaySettings(),
    /** この重さ以上のアラートを画面いっぱいに出す。 */
    val takeoverFrom: Severity = Severity.CRITICAL,
    val pollSeconds: Int = 60,
    val startOnBoot: Boolean = true,
    val shiftPixels: Boolean = true,
    val artwork: ArtworkPace = ArtworkPace.DAILY,
)

/** 背景の絵柄が変わる間隔。 */
@Serializable
enum class ArtworkPace(val label: String) { DAILY("毎日"), HOURLY("1時間ごと"), FIXED("変えない") }

@Serializable
data class Place(val name: String, val latitude: Double, val longitude: Double)

/** トークンはここには入れない。[io.github.mimimimineko.luma.data.SecretStore] を参照。 */
@Serializable
data class Server(
    val url: String = "",
    /** 本人が信頼した証明書の SHA-256。公的に確認できる証明書なら空のまま。 */
    val certificate: String = "",
) {
    val enabled get() = url.isNotBlank()
}

@Serializable
enum class Source(val label: String) { GRAFANA("Grafana"), ZABBIX("Zabbix") }

/** グラフにする値。Zabbix は query にアイテムID、Grafana は query に式、datasource にデータソースの UID。 */
@Serializable
data class Metric(
    val id: String,
    val label: String,
    val source: Source,
    val query: String,
    val datasource: String = "",
    val unit: String = "",
)

@Serializable
enum class Severity(val label: String) { INFO("情報"), WARNING("警告"), CRITICAL("重大") }

@Serializable
enum class OffMode(val label: String) {
    BLACK("真っ黒な画面にする"),
    SCREEN_OFF("画面を消す"),
}

@Serializable
data class DisplaySettings(
    val autoBrightness: Boolean = true,
    /** 0 から 100。暗い部屋と明るい部屋での画面の明るさ。自動調整を切ったときは max を使う。 */
    val minBrightness: Int = 2,
    val maxBrightness: Int = 100,
    val offWhenDark: Boolean = true,
    val offLux: Int = 5,
    val offAfterSeconds: Int = 180,
    val offMode: OffMode = OffMode.BLACK,
    /** 照度センサーがない端末向けの、時刻での消灯。 */
    val offBySchedule: Boolean = false,
    val offFromMinute: Int = 23 * 60 + 30,
    val offUntilMinute: Int = 6 * 60,
    val wakeOnCritical: Boolean = true,
    /** 画面オフ中に照度センサーが止まる端末だと分かったら true。以後は真っ黒な画面で代替する。 */
    val sensorSleepsWithScreen: Boolean = false,
    /** 消した画面を点け直せない端末だと分かったら true。以後は画面を消さない。 */
    val wakeFails: Boolean = false,
)
