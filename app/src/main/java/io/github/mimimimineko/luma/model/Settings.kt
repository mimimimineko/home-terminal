package io.github.mimimimineko.luma.model

import io.github.mimimimineko.luma.data.FrameOptions
import io.github.mimimimineko.luma.data.FrameSource
import io.github.mimimimineko.luma.data.Holidays
import io.github.mimimimineko.luma.data.LineShape
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.TrainLevel
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOperator
import io.github.mimimimineko.luma.data.TrainOptions
import java.time.LocalDateTime
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl

@Serializable
data class LumaConfig(
    /** 初めて入れたときは、時間帯で分けない。前の版から続けて使う人の保存データには allDay がなく、分けたままになる。 */
    val board: Board = Board(allDay = "day"),
    val settings: Settings = Settings(),
) {
    /** 運行状況を取りに行く路線。リストの路線と、枠だけで選んだ路線。 */
    val trainLines: List<TrainLine>
        get() = (settings.trains + faces.filter { it.kind == "train" }.flatMap { TrainOptions.lines(it.options).orEmpty() } +
            stations.map { it.line }.filter { TrainOperator.of(it.operator)?.status != null }).distinctBy { it.id }

    /** 時刻表を取りに行く駅。 */
    val stations: List<StationPick>
        get() = faces.filter { it.kind == "station" }.map { StationOptions.station(it.options) }.distinctBy { it.id }

    /** 枠に入れた写真と動画のファイル。 */
    val frameFiles: Set<String>
        get() = frames.flatMap { it.files }.toSet()

    /** 中身を読みに行く共有リンク。 */
    val albums: Set<HttpUrl>
        get() = frames.filter { it.source == FrameSource.GOOGLE }.mapNotNull { it.album }.toSet()

    private val frames get() = faces.filter { it.kind == FrameOptions.KIND }.map { FrameOptions(it.options) }

    private val faces get() = board.scenes.flatMap { it.screens }.flatMap { it.items }.flatMap { it.faces }
}

/** 天気をどこから取るか。 */
@Serializable
enum class WeatherSource(val label: String) { OPEN_METEO("Open-Meteo"), JMA("気象庁") }

/** 気象庁のときの、予報の区域と気温の地点。空なら、場所から決める。 */
@Serializable
data class WeatherChoice(
    val source: WeatherSource = WeatherSource.OPEN_METEO,
    val office: String = "",
    val area: String = "",
    val station: String = "",
    /** これから1時間の雨を、Yahoo! から足すか。 */
    val yahoo: Boolean = false,
)

@Serializable
data class Settings(
    val place: Place = Place("東京", 35.6812, 139.7671),
    val weather: WeatherChoice = WeatherChoice(),
    val grafana: Server = Server(),
    val zabbix: Server = Server(),
    val metrics: List<Metric> = emptyList(),
    val display: DisplaySettings = DisplaySettings(),
    /** 重大なアラートの知らせ方。 */
    val criticalSign: AlertSign = AlertSign(AlertShape.FULL),
    /** 警告の知らせ方。null なら、まだ選んでいない。 */
    val warningSign: AlertSign? = null,
    /** 0.3.0 までの「画面いっぱいに知らせる重さ」。[warningSign] を選ぶまでは、前の選び方を引き継ぐ。 */
    val takeoverFrom: Severity = Severity.CRITICAL,
    /** 先に見せる監視。null なら、どちらも同じに扱う。 */
    val monitorFirst: Source? = null,
    val pollSeconds: Int = 60,
    val startOnBoot: Boolean = true,
    val shiftPixels: Boolean = true,
    val artwork: ArtworkPace = ArtworkPace.DAILY,
    /** 運行状況を出す路線のリスト。枠ごとに、この中から選んだり、ここにない路線を足したりできる。 */
    val trains: List<TrainLine> = TrainLine.OPEN,
    /** 会社ごとに選んだ、路線記号の札の形。選んでいない会社は [io.github.mimimimineko.luma.data.SignLook] に任せる。 */
    val signShapes: Map<String, LineShape> = emptyMap(),
    val phone: PhoneSettings = PhoneSettings(),
    val trainAlerts: TrainAlerts = TrainAlerts(),
    /** この端末の通信と電池を、画面の端に出すか。 */
    val networkSign: CornerSign = CornerSign.ALWAYS,
    val batterySign: CornerSign = CornerSign.ALWAYS,
    val guest: GuestWifi = GuestWifi(),
) {
    fun signOf(severity: Severity): AlertSign = when (severity) {
        Severity.CRITICAL -> criticalSign
        Severity.WARNING -> warningSign ?: AlertSign(if (takeoverFrom <= Severity.WARNING) AlertShape.FULL else AlertShape.NONE)
        Severity.INFO -> AlertSign()
    }

    fun withSign(severity: Severity, sign: AlertSign): Settings = when (severity) {
        Severity.CRITICAL -> copy(criticalSign = sign)
        Severity.WARNING -> copy(warningSign = sign)
        Severity.INFO -> this
    }
}

/** Wi-Fiの暗号化。[code] は、QRコードの中での書き方。WPA2とWPA3は同じ書き方になる。 */
@Serializable
enum class WifiLock(val label: String, val code: String) { WPA("WPA・WPA2・WPA3", "WPA"), WEP("WEP", "WEP"), OPEN("なし", "nopass") }

/** 来客に教えるWi-Fi。パスワードはここには入れない。[io.github.mimimimineko.luma.data.SecretStore] を参照。 */
@Serializable
data class GuestWifi(
    val name: String = "",
    val lock: WifiLock = WifiLock.WPA,
    /** 名前を電波に出していないとき true。 */
    val hidden: Boolean = false,
)

/** アラートを出す形。全画面のほかは、いつもの画面を縮めて場所を空けるので、表示を隠さない。 */
@Serializable
enum class AlertShape(val label: String) { FULL("全画面"), FRAME("L字"), BANNER("バナー"), TICKER("テロップ"), NONE("出さない") }

/** アラートの知らせ方。[blink] は画面のふちの点滅で、どの形とも組み合わせられる。 */
@Serializable
data class AlertSign(val shape: AlertShape = AlertShape.NONE, val blink: Boolean = false) {
    val visible get() = shape != AlertShape.NONE || blink
}

/** 電車の乱れの知らせ方。重さごとに形を選べ、知らせる時間と路線を絞れる。 */
@Serializable
data class TrainAlerts(
    val stop: AlertSign = AlertSign(AlertShape.BANNER),
    val delay: AlertSign = AlertSign(AlertShape.TICKER),
    val notice: AlertSign = AlertSign(),
    /** true なら、[fromMinute] から [untilMinute] のあいだだけ知らせる。 */
    val timed: Boolean = false,
    val fromMinute: Int = 6 * 60,
    val untilMinute: Int = 10 * 60,
    /** 土日と祝日は知らせない。 */
    val workdaysOnly: Boolean = false,
    /** 「確認した」で閉じたあと、乱れが続いていれば出し直すまでの分。0 なら出し直さない。 */
    val againMinutes: Int = 30,
    /** 知らせない路線の ID。 */
    val muted: Set<String> = emptySet(),
) {
    fun signOf(level: TrainLevel): AlertSign = when (level) {
        TrainLevel.STOP -> stop
        TrainLevel.DELAY -> delay
        TrainLevel.NOTICE -> notice
    }

    fun withSign(level: TrainLevel, sign: AlertSign): TrainAlerts = when (level) {
        TrainLevel.STOP -> copy(stop = sign)
        TrainLevel.DELAY -> copy(delay = sign)
        TrainLevel.NOTICE -> copy(notice = sign)
    }

    /** いま知らせてよい時間か。日付をまたぐ時間帯も選べる。 */
    fun active(now: LocalDateTime): Boolean {
        val minute = now.hour * 60 + now.minute
        val inside = if (fromMinute <= untilMinute) minute in fromMinute until untilMinute else minute >= fromMinute || minute < untilMinute
        return (!timed || fromMinute == untilMinute || inside) && !(workdaysOnly && Holidays.isRest(now.toLocalDate()))
    }
}

/** 画面の端の札を、いつ出すか。 */
@Serializable
enum class CornerSign(val label: String) { ALWAYS("いつも"), TROUBLE("問題があるときだけ"), NEVER("出さない") }

/** スマホの目覚まし（WakeClock）といっしょに動くための設定。 */
@Serializable
data class PhoneSettings(
    /** つないだスマホの名前。空なら、まだつないでいない。 */
    val name: String = "",
    val id: String = "",
    val sound: Boolean = true,
    /** Lumaで鳴らす音の大きさ。0 から 100。 */
    val volume: Int = 60,
    /** 鳴る何分前から朝焼けを始めるか。0 はしない。 */
    val dawnMinutes: Int = 10,
    /** 止めたあとの「おはようございます」を出すか。 */
    val greeting: Boolean = true,
    val sign: CornerSign = CornerSign.ALWAYS,
) {
    val paired get() = id.isNotEmpty()
}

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
