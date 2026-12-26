package io.github.mimimimineko.luma

import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.Day
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.Hour
import io.github.mimimimineko.luma.data.MonitorState
import io.github.mimimimineko.luma.data.Series
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.SourceStatus
import io.github.mimimimineko.luma.data.Weather
import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.ui.item.BoardData
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin

/** 画面の確認に使う見本の値。 */
object Samples {
    val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")
    private val metric = Metric("cpu", "サーバーCPU", Source.GRAFANA, "cpu", "prom", "%")

    fun alerts(now: Instant) = listOf(
        Alert("1", "NASの空きがもうすぐなくなります", "nas-01、残り 148GB", Severity.CRITICAL, now.minusSeconds(720), Source.GRAFANA),
        Alert("2", "回線の遅延が大きい", "router", Severity.WARNING, now.minusSeconds(5000), Source.ZABBIX),
    )

    fun data(at: LocalDateTime = LocalDateTime.of(2026, 12, 26, 14, 32), sky: Sky = Sky.CLOUDY, alerts: Boolean = false, staleMinutes: Long = 1): BoardData {
        val now = at.atZone(tokyo)
        val read = now.minusMinutes(staleMinutes).toInstant()
        val start = at.toLocalDate().atStartOfDay()
        val rain = mapOf(15 to 1.0, 16 to 3.0, 17 to 4.0, 18 to 3.0, 19 to 2.0, 20 to 1.0)
        val weather = Weather(
            tokyo, 9.2, 58, 3.0, sky,
            hours = (0 until 72).map { h ->
                val mm = if (h < 24) rain[h] ?: 0.0 else 0.0
                Hour(start.plusHours(h.toLong()), 7 + 4 * sin((h - 9) * PI / 12), if (mm > 0) Sky.RAIN else if (h < 12) Sky.SUNNY else Sky.CLOUDY, if (mm > 0) 80 else 10, mm)
            },
            days = listOf(Sky.RAIN, Sky.SUNNY, Sky.PARTLY, Sky.CLOUDY, Sky.SNOW, Sky.FOG, Sky.THUNDER).mapIndexed { i, s ->
                Day(at.toLocalDate().plusDays(i.toLong()), s, 11.0 + i % 3, 3.0 - i % 4, i * 13 % 100)
            },
        )
        val points = (0..60).map { Series.Point(read.minusSeconds((60 - it) * 180L), 20 + 8 * sin(it / 5.0) + it % 7) }
        return BoardData(
            now, Settings(metrics = listOf(metric)), Feed(weather, read),
            MonitorState(
                mapOf(Source.GRAFANA to Feed(SourceStatus(if (alerts) alerts(now.toInstant()) else emptyList(), 24), read)),
                mapOf("cpu" to Feed(Series(points, "%"), read)),
            ),
        )
    }
}
