package io.github.mimimimineko.luma.data

import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 画面に出している駅の時刻表と、その路線の列車の位置を取り続ける。 */
class StationFeeds(private val odpt: OdptStations, private val secrets: SecretStore, private val clock: Clock, private val wake: Flow<Unit>) {
    private val _state = MutableStateFlow(StationState())
    val state: StateFlow<StationState> = _state

    suspend fun poll(picks: List<StationPick>) = coroutineScope {
        // 選び直したときは、残した駅の値をそのまま使う。
        _state.update { old ->
            val near = old.near.filterKeys { id -> picks.any { it.id == id } }
            val beside = near.values.flatten().map { it.pick.id }.filter { it in old.tables }
            StationState((picks.map { it.id } + beside).associateWith { old.tables[it] ?: Feed() }, old.spots.filterKeys { id -> picks.any { it.line.id == id } }, near)
        }
        for (pick in picks) launch {
            val desk = TrainOperator.of(pick.line.operator)?.desk
            val token = desk?.secret?.let(secrets::token)
            if (desk == null || desk.secret != null && token.isNullOrBlank()) {
                table(pick) { Feed(error = if (desk == null) "この会社の時刻表は読めません" else "設定の「電車」で「${desk.label}」を入れると出ます") }
                return@launch
            }
            Poller(TABLE_INTERVAL, wake).run {
                try {
                    val value = odpt.tables(pick, token) { it.secret?.let(secrets::token) }
                    table(pick) { it.succeeded(value, clock.instant()) }
                    if (value.localOnly) beside(pick, value, token)
                    true
                } catch (e: IOException) {
                    table(pick) { it.failed(e.message ?: "通信に失敗しました") }
                    false
                }
            }
        }
        for (line in picks.map { it.line }.distinctBy { it.id }) launch {
            val operator = TrainOperator.of(line.operator)?.takeIf { it.located } ?: return@launch
            val token = operator.desk.secret?.let(secrets::token)
            if (operator.desk.secret != null && token.isNullOrBlank()) return@launch
            Poller(SPOT_INTERVAL, wake).run {
                if (!running(picks.filter { it.line.id == line.id })) return@run true
                try {
                    val value = odpt.spots(line, token)
                    _state.update { it.copy(spots = it.spots + (line.id to Feed(value, clock.instant()))) }
                    true
                } catch (e: IOException) {
                    _state.update { it.copy(spots = it.spots + (line.id to (it.spots[line.id] ?: Feed()).failed(e.message ?: "通信に失敗しました"))) }
                    false
                }
            }
        }
    }

    /** 切り替えたときにすぐ出せるよう、切り替え先の時刻表も先に読んでおく。読めなくても、選んだ駅はそのまま出す。 */
    private suspend fun beside(pick: StationPick, here: StationTables, token: String?) {
        try {
            val near = odpt.near(pick, here, token)
            for (it in near) if (it.pick.id != pick.id) {
                val value = odpt.tables(it.pick, token) { desk -> desk.secret?.let(secrets::token) }
                table(it.pick) { old -> old.succeeded(value, clock.instant()) }
            }
            _state.update { it.copy(near = it.near + (pick.id to near)) }
        } catch (e: IOException) {
            // 前に読めた切り替え先があれば、そのまま使う。
        }
    }

    private fun table(pick: StationPick, change: (Feed<StationTables>) -> Feed<StationTables>) =
        _state.update { it.copy(tables = it.tables + (pick.id to change(it.tables[pick.id] ?: Feed()))) }

    /** 電車のない夜中は、位置を聞きに行かない。 */
    private fun running(picks: List<StationPick>): Boolean {
        val now = LocalDateTime.ofInstant(clock.instant(), TOKYO)
        val today = now.minusHours(Sign.DAY_START.toLong()).toLocalDate()
        val minute = Duration.between(today.atStartOfDay(), now).toMinutes()
        return picks.mapNotNull { _state.value.tables[it.id]?.value }.any { t ->
            t.directions.flatMap { t.on(today, it) }.flatMap { it.departures }.any { it.minute - minute in -60L..60L }
        }
    }

    companion object {
        val TABLE_INTERVAL: Duration = Duration.ofHours(6)
        val SPOT_INTERVAL: Duration = Duration.ofSeconds(30)
        val TOKYO: ZoneId = ZoneId.of("Asia/Tokyo")
    }
}
