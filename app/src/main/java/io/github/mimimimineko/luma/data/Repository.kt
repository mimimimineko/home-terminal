package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Place
import io.github.mimimimineko.luma.model.Server
import io.github.mimimimineko.luma.model.Settings
import io.github.mimimimineko.luma.model.Source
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

class DataRepository(
    private val scope: CoroutineScope,
    private val settings: Flow<Settings>,
    private val secrets: SecretStore,
    private val http: Http,
    private val openMeteo: OpenMeteo,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val wake = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val secretsVersion = MutableStateFlow(0)

    private val _weather = MutableStateFlow(Feed<Weather>())
    val weather: StateFlow<Feed<Weather>> = _weather

    private val _monitor = MutableStateFlow(MonitorState())
    val monitor: StateFlow<MonitorState> = _monitor

    fun start() {
        scope.launch { settings.map { it.place }.distinctUntilChanged().collectLatest(::pollWeather) }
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

    private suspend fun pollWeather(place: Place) {
        _weather.value = Feed()
        Poller(WEATHER_INTERVAL, wake).run {
            attempt({ value -> _weather.update { it.succeeded(value, clock.instant()) } }, { e -> _weather.update { it.failed(e.words) } }) {
                openMeteo.forecast(place)
            }
        }
    }

    private suspend fun pollMonitor(c: Connections) = coroutineScope {
        val sources = buildList {
            if (c.grafana.enabled) add(source(Source.GRAFANA, c.grafana))
            if (c.zabbix.enabled) add(source(Source.ZABBIX, c.zabbix))
        }
        _monitor.value = MonitorState(sources.associate { it.source to Feed() }, c.metrics.associate { it.id to Feed() })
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

        /** これより古い値は「古い」と画面に出す。 */
        val WEATHER_STALE: Duration = Duration.ofMinutes(50)

        fun monitorStale(pollSeconds: Int): Duration = Duration.ofSeconds(maxOf(pollSeconds * 3L, 180L))
    }
}
