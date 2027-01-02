package io.github.mimimimineko.luma.ui.edit

import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.Day
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.Hour
import io.github.mimimimineko.luma.data.MonitorState
import io.github.mimimimineko.luma.data.OdptTrains
import io.github.mimimimineko.luma.data.Series
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.SourceStatus
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainState
import io.github.mimimimineko.luma.data.TrainStatus
import io.github.mimimimineko.luma.data.Weather
import io.github.mimimimineko.luma.link.NextAlarm
import io.github.mimimimineko.luma.link.PhoneWords
import io.github.mimimimineko.luma.model.GuestWifi
import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.SampleStations
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.sin

/** ひな形の見本に使う、作りものの情報。つないでいない項目でも、つないだあとの姿が分かる。 */
internal val sampleBoard: BoardData by lazy {
    val zone = ZoneId.of("Asia/Tokyo")
    val now = ZonedDateTime.of(2027, 4, 14, 10, 8, 0, 0, zone)
    val read = now.minusMinutes(1).toInstant()
    val midnight = now.toLocalDate().atStartOfDay()
    val rain = mapOf(16 to 0.5, 17 to 2.0, 18 to 3.5, 19 to 2.5, 20 to 1.0)
    val weather = Weather(
        zone, 17.0, 52, 2.4, Sky.SUNNY,
        hours = (0 until 96).map { h ->
            val wet = if (h < 24) rain[h] ?: 0.0 else 0.0
            Hour(midnight.plusHours(h.toLong()), 15 + 5 * sin((h - 9) * PI / 12), if (wet > 0) Sky.RAIN else if (h in 14..23) Sky.CLOUDY else Sky.SUNNY, if (wet > 0) 70 else 10, wet)
        },
        days = listOf(Sky.PARTLY, Sky.SUNNY, Sky.SUNNY, Sky.CLOUDY, Sky.RAIN, Sky.PARTLY, Sky.SUNNY).mapIndexed { i, sky ->
            Day(now.toLocalDate().plusDays(i.toLong()), sky, 20.0 + i % 3, 11.0 - i % 2, listOf(60, 0, 10, 30, 80, 20, 0)[i], 5.0, if (sky == Sky.RAIN) 12.0 else 0.0)
        },
        feels = 16.0, windFrom = 180, pressure = 1014.0,
    )
    // ひな形の「値を並べる」枠は、ここの順に入る。
    val metrics = listOf("サーバーCPU", "メモリ", "ディスク", "回線の混み具合").mapIndexed { i, label -> Metric("sample-$i", label, Source.GRAFANA, "", unit = "%") }
    val lines = TrainLine.OPEN + OdptTrains.common.take(3)
    val shown = (lines + TrainLine.SPARE).distinctBy { it.id }
    val alert = Alert("sample", "NASの空きが少なくなっています", "nas-01", Severity.WARNING, now.minusMinutes(35).toInstant(), Source.GRAFANA)
    BoardData(
        now, Settings(metrics = metrics, trains = lines), Feed(weather, read),
        MonitorState(
            mapOf(Source.GRAFANA to Feed(SourceStatus(listOf(alert), 24), read)),
            metrics.mapIndexed { i, metric ->
                metric.id to Feed(Series((0..60).map { Series.Point(read.minusSeconds((60 - it) * 180L), 24 + 17 * i + (9 - 2 * i) * sin(it / (6.0 + 3 * i)) + it * 7 % 5) }, "%"), read)
            }.toMap(),
        ),
        TrainState(
            shown.mapIndexed { i, line ->
                line.id to Feed(if (i == 1) TrainStatus(false, "遅延", "車両点検の影響で、一部の列車に遅れが出ています。", read) else TrainStatus(true, "平常運転", "", read), read)
            }.toMap(),
        ),
        PhoneWords("接続中", "スマホとつながっています", false, NextAlarm(now.plusDays(1).withHour(6).withMinute(30).toInstant().toEpochMilli()), null),
        SampleStations.several(now),
    ).let { it.copy(settings = it.settings.copy(guest = GuestWifi("Guest-WiFi")), guestPassword = "sample-password") }
}
