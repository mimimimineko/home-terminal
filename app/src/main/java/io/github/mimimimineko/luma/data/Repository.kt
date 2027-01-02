package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Place
import io.github.mimimimineko.luma.model.Server
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Source
import io.github.mimimimineko.luma.model.WeatherChoice
import io.github.mimimimineko.luma.model.WeatherSource
import java.io.IOException
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 一定の間隔で取りに行く。失敗したら短い間隔から少しずつ延ばして試し直し、通信が戻ったらすぐ試す。 */
class Poller(private val interval: Duration, private val wake: Flow<Unit>) {
    suspend fun run(load: suspend () -> Boolean) {
        var failures = 0
        while (true) {
            failures = if (load()) 0 else failures + 1
            withTimeoutOrNull(waitMillis(interval, failures)) { wake.first() }
        }
    }

    companion object {
        fun waitMillis(interval: Duration, failures: Int): Long =
            if (failures == 0) interval.toMillis()
            else minOf(FIRST_RETRY_MILLIS shl (failures - 1).coerceAtMost(8), interval.toMillis())

        private const val FIRST_RETRY_MILLIS = 5_000L
    }
}

/** 設定画面から接続を確かめられる相手。 */
sealed interface CheckTarget {
    data object Weather : CheckTarget
    data object Rain : CheckTarget
    data class Trains(val desk: TrainDesk) : CheckTarget
    data class Monitor(val source: Source) : CheckTarget
}

class DataRepository(
    private val scope: CoroutineScope,
    private val settings: Flow<Settings>,
    private val secrets: SecretStore,
    private val http: Http,
    private val openMeteo: OpenMeteo,
    private val clock: Clock = Clock.systemUTC(),
    val odpt: OdptTrains = OdptTrains(http),
    private val trainLines: Flow<List<TrainLine>> = settings.map { it.trains },
    private val stationPicks: Flow<List<StationPick>> = flowOf(emptyList()),
    val odptStations: OdptStations = OdptStations(http),
    private val jma: JmaWeather = JmaWeather(http, clock),
    private val yahoo: YahooRain = YahooRain(http),
    /** 場所のある都道府県。日本の外なら null。 */
    private val prefecture: suspend (Place) -> String? = { null },
) {
    private val wake = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val secretsVersion = MutableStateFlow(0)

    private val _weather = MutableStateFlow(Feed<Weather>())
    val weather: StateFlow<Feed<Weather>> = _weather

    private val _rain = MutableStateFlow(Feed<List<RainSpot>>())
    val rain: StateFlow<Feed<List<RainSpot>>> = _rain

    private val _monitor = MutableStateFlow(MonitorState())
    val monitor: StateFlow<MonitorState> = _monitor

    private val _trains = MutableStateFlow(TrainState())
    val trains: StateFlow<TrainState> = _trains

    private val stationFeeds = StationFeeds(odptStations, secrets, clock, wake)
    val stations: StateFlow<StationState> = stationFeeds.state

    fun start() {
        scope.launch { combine(stationPicks.distinctUntilChanged(), secretsVersion) { s, _ -> s }.collectLatest(stationFeeds::poll) }
        scope.launch { combine(trainLines.distinctUntilChanged { a, b -> a.map { it.id } == b.map { it.id } }, secretsVersion) { t, _ -> t }.collectLatest(::pollTrains) }
        scope.launch { settings.map { it.place to it.weather }.distinctUntilChanged().collectLatest { (place, choice) -> pollWeather(place, choice) } }
        scope.launch { combine(settings.map { it.place to it.weather.yahoo }.distinctUntilChanged(), secretsVersion) { s, _ -> s }.collectLatest { (place, on) -> pollRain(place.takeIf { on }) } }
        scope.launch { settings.map { it.monitorFirst }.distinctUntilChanged().collect { first -> _monitor.update { it.copy(first = first) } } }
        scope.launch {
            val connections = settings.map { Connections(it.grafana, it.zabbix, it.metrics, it.pollSeconds) }.distinctUntilChanged()
            combine(connections, secretsVersion) { c, _ -> c }.collectLatest(::pollMonitor)
        }
    }

    /** 通信が戻ったときなどに、次の予定を待たずに取り直す。 */
    fun refreshNow() {
        wake.tryEmit(Unit)
    }

    fun tokensChanged() = secretsVersion.update { it + 1 }

    fun source(kind: Source, server: Server): MonitorSource = when (kind) {
        Source.GRAFANA -> GrafanaSource(http.trusting(server.certificate), server.url, secrets.token(kind))
        Source.ZABBIX -> ZabbixSource(http.trusting(server.certificate), server.url, secrets.token(kind))
    }

    /** つながるかをその場で確かめる。つながれば伝える言葉を返し、だめなら理由を投げる。 */
    suspend fun check(target: CheckTarget, now: Settings): String = when (target) {
        CheckTarget.Weather -> forecast(now.place, now.weather).let { w -> "${now.place.name}の天気が届きました" + (w.official?.let { "。${it.office.name} ${it.area(now.weather.area)?.name}の予報です" } ?: "") }
        CheckTarget.Rain -> yahoo.soon(now.place, secrets.token(YahooRain.SECRET) ?: throw SourceException("Client IDを入れてください")).let { "これから1時間の雨が届きました" }
        is CheckTarget.Trains -> odpt.check(target.desk, target.desk.secret?.let(secrets::token))
        is CheckTarget.Monitor -> source(target.source, if (target.source == Source.GRAFANA) now.grafana else now.zabbix).status()
            .let { s -> "アラート ${s.alerts.size}件" + (s.watched?.let { "、見張っている項目 $it" } ?: "") }
    }

    private suspend fun forecast(place: Place, choice: WeatherChoice): Weather {
        val base = openMeteo.forecast(place)
        if (choice.source != WeatherSource.JMA) return base
        val home = prefecture(place) ?: throw SourceException("気象庁の予報は、日本の中の場所でだけ使えます")
        val office = JmaWeather.offices(home).firstOrNull { it.code == choice.office } ?: JmaWeather.office(home, place) ?: throw SourceException("この場所の予報は、気象庁にありません")
        return jma.forecast(office).near(place).over(base, choice.area, choice.station)
    }

    /** これから1時間の雨。届かないときは、古い値を残さず消す。保存してはいけない決まりもある。 */
    private suspend fun pollRain(place: Place?) {
        _rain.value = Feed()
        val id = secrets.token(YahooRain.SECRET)
        if (place == null || id.isNullOrBlank()) return
        Poller(RAIN_INTERVAL, wake).run {
            attempt({ v -> _rain.value = Feed(v, clock.instant()) }, { e -> _rain.value = Feed(error = e.words) }) { yahoo.soon(place, id) }
        }
    }

    private suspend fun pollWeather(place: Place, choice: WeatherChoice) {
        _weather.value = Feed()
        Poller(WEATHER_INTERVAL, wake).run {
            attempt({ value -> _weather.update { it.succeeded(value, clock.instant()) } }, { e -> _weather.update { it.failed(e.words) } }) {
                forecast(place, choice)
            }
        }
    }

    private suspend fun pollMonitor(c: Connections) = coroutineScope {
        val sources = buildList {
            if (c.grafana.enabled) add(source(Source.GRAFANA, c.grafana))
            if (c.zabbix.enabled) add(source(Source.ZABBIX, c.zabbix))
        }
        _monitor.value = MonitorState(sources.associate { it.source to Feed() }, c.metrics.associate { it.id to Feed() }, first = _monitor.value.first)
        val interval = Duration.ofSeconds(c.pollSeconds.toLong().coerceAtLeast(15))
        for (source in sources) {
            launch {
                Poller(interval, wake).run {
                    attempt({ v -> updateSource(source.source) { it.succeeded(v, clock.instant()) } }, { e -> updateSource(source.source, (e as? SourceException)?.certificate) { it.failed(e.words) } }) {
                        source.status()
                    }
                }
            }
            for (metric in c.metrics.filter { it.source == source.source }) launch {
                Poller(interval, wake).run {
                    attempt({ v -> updateSeries(metric.id) { it.succeeded(v, clock.instant()) } }, { e -> updateSeries(metric.id) { it.failed(e.words) } }) {
                        source.series(metric, clock.instant())
                    }
                }
            }
        }
    }

    private suspend fun pollTrains(lines: List<TrainLine>) = coroutineScope {
        // 選び直したときは、残した路線の値をそのまま使う。
        _trains.update { old -> TrainState(lines.associate { it.id to (old.lines[it.id] ?: Feed()) }) }
        for ((id, own) in lines.groupBy { it.operator }) launch {
            val operator = TrainOperator.of(id)
            fun each(change: (TrainLine, Feed<TrainStatus>) -> Feed<TrainStatus>) =
                _trains.update { s -> s.copy(lines = s.lines + own.associate { it.id to change(it, s.lines[it.id] ?: Feed()) }) }
            val token = operator?.desk?.secret?.let(secrets::token)
            if (operator == null || operator.desk.secret != null && token.isNullOrBlank()) {
                each { _, _ -> Feed(error = "設定でアクセストークンを入れてください") }
                return@launch
            }
            Poller(TRAIN_INTERVAL, wake).run {
                attempt(
                    { v: Map<String, TrainStatus> -> each { line, feed -> feed.succeeded(v.getValue(line.id), clock.instant()) } },
                    { e -> each { _, feed -> feed.failed(e.words) } },
                ) { odpt.status(operator, own, token, clock.instant()) }
            }
        }
    }

    private fun updateSource(kind: Source, rejected: ServerCertificate? = null, change: (Feed<SourceStatus>) -> Feed<SourceStatus>) =
        _monitor.update {
            it.copy(
                sources = it.sources + (kind to change(it.sources[kind] ?: Feed())),
                rejected = if (rejected == null) it.rejected - kind else it.rejected + (kind to rejected),
            )
        }

    private fun updateSeries(id: String, change: (Feed<Series>) -> Feed<Series>) =
        _monitor.update { it.copy(series = it.series + (id to change(it.series[id] ?: Feed()))) }

    private suspend fun <T> attempt(onSuccess: (T) -> Unit, onFailure: (IOException) -> Unit, load: suspend () -> T): Boolean = try {
        onSuccess(load())
        true
    } catch (e: IOException) {
        onFailure(e)
        false
    }

    private val IOException.words get() = message ?: "通信に失敗しました"

    private data class Connections(
        val grafana: Server,
        val zabbix: Server,
        val metrics: List<Metric>,
        val pollSeconds: Int,
    )

    companion object {
        val WEATHER_INTERVAL: Duration = Duration.ofMinutes(15)

        val RAIN_INTERVAL: Duration = Duration.ofMinutes(10)

        /** これより古い値は「古い」と画面に出す。 */
        val WEATHER_STALE: Duration = Duration.ofMinutes(50)

        val TRAIN_INTERVAL: Duration = Duration.ofMinutes(1)
        val TRAIN_STALE: Duration = Duration.ofMinutes(10)

        fun monitorStale(pollSeconds: Int): Duration = Duration.ofSeconds(maxOf(pollSeconds * 3L, 180L))
    }
}
