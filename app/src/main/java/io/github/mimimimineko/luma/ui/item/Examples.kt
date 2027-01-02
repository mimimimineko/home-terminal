package io.github.mimimimineko.luma.ui.item

import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.CountdownPlan
import io.github.mimimimineko.luma.data.Day
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.Holidays
import io.github.mimimimineko.luma.data.Hour
import io.github.mimimimineko.luma.data.MonitorState
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.SourceStatus
import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationState
import io.github.mimimimineko.luma.data.TrainState
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.Weather
import io.github.mimimimineko.luma.link.NextAlarm
import io.github.mimimimineko.luma.link.PhoneWords
import io.github.mimimimineko.luma.model.GuestWifi
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * 「こういうときは、こう出る」の1つ。ことばを書き写さず、その場面の情報を作って本物の表示に渡す。
 * こうすると、表示を変えても例が古くならない。
 */
class Example(val label: String, private val views: Set<String>? = null, private val change: BoardData.(Item) -> BoardData) {
    fun fits(view: String) = views == null || view in views
    fun data(now: BoardData, item: Item): BoardData = now.change(item)
}

private fun BoardData.at(time: ZonedDateTime) = copy(now = time)
private fun BoardData.at(hour: Int, month: Int = now.monthValue, day: Int = 15) = at(now.withDayOfMonth(1).withMonth(month).withDayOfMonth(day).withHour(hour).withMinute(0))

/** 見本の天気。[rain] は、いまから何時間後に何ミリ降るか。 */
private fun BoardData.sky(sky: Sky, temperature: Double = 16.0, wind: Double = 2.0, wet: Sky = Sky.RAIN, rain: (Int) -> Double = { 0.0 }): BoardData {
    val start = now.toLocalDateTime().truncatedTo(ChronoUnit.HOURS)
    val hours = (0 until 96).map { i -> rain(i).let { mm -> Hour(start.plusHours(i.toLong()), temperature, if (mm > 0) wet else if (sky.wet) Sky.CLOUDY else sky, if (mm > 0) 80 else 10, mm) } }
    val days = (0L..6L).map { Day(now.toLocalDate().plusDays(it), if (it == 0L) sky else Sky.PARTLY, temperature + 3, temperature - 5, if (rain(0) > 0) 80 else 10, 4.0, 0.0) }
    return copy(weather = Feed(Weather(now.zone, temperature, 55, wind, sky, hours, days, temperature - 1, 0, 1013.0), now.toInstant()))
}

private fun BoardData.old(): BoardData = sky(Sky.SUNNY).let { it.copy(weather = it.weather.copy(updatedAt = now.minusHours(2).toInstant(), error = "通信に失敗しました")) }

object Examples {
    val umbrella = listOf(
        Example("降らないとき") { sky(Sky.SUNNY) },
        Example("あとで少し降るとき") { sky(Sky.CLOUDY) { if (it == 4) 1.0 else 0.0 } },
        Example("あとで降り出すとき") { sky(Sky.CLOUDY) { if (it in 3..8) 3.0 else 0.0 } },
        Example("いま降っていて、やむとき") { sky(Sky.RAIN) { if (it < 4) 2.0 else 0.0 } },
        Example("しばらく降り続くとき") { sky(Sky.RAIN) { 2.0 } },
        Example("雨で風が強いとき") { sky(Sky.CLOUDY, wind = 10.0) { if (it in 2..9) 3.0 else 0.0 } },
        Example("雪になるとき") { sky(Sky.CLOUDY, 1.0, wet = Sky.SNOW) { if (it in 3..9) 1.0 else 0.0 } },
        Example("いま雪が降っているとき") { sky(Sky.SNOW, 0.0, wet = Sky.SNOW) { if (it < 6) 1.0 else 0.0 } },
        Example("天気が届かないとき") { old() },
    )

    val skies = Sky.entries.map { s -> Example("${s.label}のとき") { sky(s, if (s == Sky.SNOW) 1.0 else 16.0, wet = if (s.wet) s else Sky.RAIN) { if (s.wet && it < 3) 2.0 else 0.0 } } } +
        Example("天気が届かないとき") { old() }

    val outing = umbrella.filter { it.label != "天気が届かないとき" }.take(4) +
        listOf(33.0 to "真夏の日", 24.0 to "過ごしやすい日", 14.0 to "肌寒い日", 4.0 to "真冬の日").map { (t, name) -> Example(name) { sky(Sky.SUNNY, t) } } +
        Example("電車が遅れているとき", setOf("check", "words")) { sky(Sky.SUNNY).news(TrainStatus(false, "遅延", "", null)) } +
        Example("天気が届かないとき") { old() }

    private fun BoardData.news(status: TrainStatus?): BoardData =
        copy(trains = TrainState((trains.lines.keys + settings.trains.map { it.id }).associateWith { Feed(status?.copy(at = now.minusMinutes(1).toInstant()), now.toInstant(), if (status == null) "通信に失敗しました" else null) }))

    val trains = listOf(
        Example("いつもどおり") { news(TrainStatus(true, "平常運転", "", null)) },
        Example("遅れているとき") { news(TrainStatus(false, "遅延", "車両点検の影響で、一部の列車に遅れが出ています。", null)) },
        Example("止まっているとき") { news(TrainStatus(false, "運転見合わせ", "強風の影響で、運転を見合わせています。", null)) },
        Example("情報が届かないとき") { news(null) },
    )

    /** 例では、選んだ駅によらず、見本の駅を出す。 */
    private fun station(label: String, hour: Int, scene: SampleStations.Scene, status: TrainStatus? = null) = Example(label) { item ->
        val at = now.withHour(hour).withMinute(43)
        val sample = SampleStations.state(at, scene)
        val pick = StationOptions.station(item.options)
        val placed = StationState(sample.tables.values.associateBy { pick.id }, sample.spots.values.associateBy { pick.line.id })
        val news = if (status == null) emptyMap() else mapOf(pick.line.id to Feed(status.copy(at = at.toInstant()), at.toInstant()))
        copy(now = at, stations = placed, trains = TrainState(news))
    }

    val stations = listOf(
        station("いつもどおり", 9, SampleStations.Scene.ONTIME),
        station("遅れているとき", 9, SampleStations.Scene.LATE),
        station("止まっているとき", 9, SampleStations.Scene.PLANNED, TrainStatus(false, "運転見合わせ", "強風の影響で、運転を見合わせています。", null)),
        station("列車の位置が分からないとき", 9, SampleStations.Scene.PLANNED),
        Example("トークンを入れていないとき") { item -> copy(stations = StationState(mapOf(StationOptions.station(item.options).id to Feed(error = "設定の「電車」で「チャレンジ2026のアクセストークン」を入れると出ます")))) },
    )

    val monitor = listOf(
        Example("異常がないとき") { watch(emptyList()) },
        Example("警告があるとき") { watch(listOf(Alert("w", "回線の遅延が大きい", "router", Severity.WARNING, now.minusMinutes(20).toInstant(), Source.ZABBIX))) },
        Example("重大な異常があるとき") { watch(listOf(Alert("c", "サーバーが応答しません", "nas-01", Severity.CRITICAL, now.minusMinutes(5).toInstant(), Source.ZABBIX))) },
        Example("つながらないとき") { copy(monitor = MonitorState(mapOf(Source.ZABBIX to Feed(null, null, "つながりません")))) },
        Example("つないでいないとき") { copy(monitor = MonitorState()) },
    )

    private fun BoardData.watch(alerts: List<Alert>) = copy(monitor = MonitorState(mapOf(Source.ZABBIX to Feed(SourceStatus(alerts, 24), now.toInstant()))))

    val phone = listOf(
        Example("つながっているとき") { copy(phone = PhoneWords("接続中", "スマホとつながっています", false, NextAlarm(now.plusDays(1).withHour(6).withMinute(30).toInstant().toEpochMilli()), null)) },
        Example("スヌーズ中") { copy(phone = PhoneWords("接続中", "スマホとつながっています", false, null, now.plusMinutes(5).toInstant().toEpochMilli())) },
        Example("つながらないとき") { copy(phone = PhoneWords("未接続", "スマホから知らせがありません", true, null, null)) },
        Example("まだつないでいないとき") { copy(phone = null) },
    )

    val date = listOf(
        Example("ふだんの日") { at(generateSequence(now.withDayOfMonth(10)) { it.plusDays(1) }.first { !Holidays.isRest(it.toLocalDate()) }) },
        Example("祝日") { at(now.withMonth(11).withDayOfMonth(3)) },
        Example("長い日付") { at(now.withMonth(12).withDayOfMonth(28)) },
    )

    val countdown = listOf(7L to "1週間前", 1L to "前日", 0L to "その日").map { (ahead, name) ->
        Example(name) { item -> CountdownPlan.read(item.options)?.target(now.toLocalDate())?.let { at(now.with(it.minusDays(ahead))) } ?: this }
    } + Example("過ぎたあと") { item -> CountdownPlan.read(item.options)?.target(now.toLocalDate())?.let { at(now.with(it.plusDays(3))) } ?: this }

    val wifi = listOf(
        Example("設定したあと") { copy(settings = settings.copy(guest = GuestWifi("Guest-WiFi")), guestPassword = "sample-password") },
        Example("まだ設定していないとき") { copy(settings = settings.copy(guest = GuestWifi()), guestPassword = "") },
    )

    private val auto = setOf("few", "one", "short", "long")
    val phrases = listOf(
        Example("晴れた春の朝", auto) { at(7, 4).sky(Sky.SUNNY) },
        Example("梅雨の朝", auto) { at(7, 6).sky(Sky.RAIN, 21.0) { 2.0 } },
        Example("真夏の午後", auto) { at(15, 8).sky(Sky.SUNNY, 34.0) },
        Example("秋の夕方", auto) { at(18, 10).sky(Sky.PARTLY, 18.0) },
        Example("寒い冬の夜", auto) { at(21, 1).sky(Sky.CLOUDY, 3.0) },
        Example("あとで雨になる日", auto) { at(8, 9).sky(Sky.CLOUDY, 22.0) { if (it in 7..12) 2.0 else 0.0 } },
        Example("雪の日", auto) { at(9, 2).sky(Sky.SNOW, 0.0, wet = Sky.SNOW) { 1.0 } },
        Example("元日", auto) { at(9, 1, 1).sky(Sky.SUNNY, 8.0) },
        Example("大みそか", auto) { at(20, 12, 31).sky(Sky.SUNNY, 6.0) },
        Example("天気が届かないとき", auto) { old() },
    )
}
