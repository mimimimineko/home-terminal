package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import java.time.Instant

data class Alert(
    val id: String,
    val title: String,
    val detail: String,
    val severity: Severity,
    val since: Instant,
    val source: Source,
) {
    /** 「確認した」の目印。同じアラートが重くなったら、もう一度知らせる。 */
    val mark get() = "$severity $id"
}

/** 1つの監視サーバーから読んだ状態。watched は見張っている項目の数で、分からなければ null。 */
data class SourceStatus(val alerts: List<Alert>, val watched: Int?)

data class Series(val points: List<Point>, val unit: String) {
    data class Point(val at: Instant, val value: Double)

    val last get() = points.lastOrNull()?.value
}

/** 監視サーバーの種類を増やすときは、これを実装して [MonitorRepository] に渡す。 */
interface MonitorSource {
    val source: Source
    suspend fun status(): SourceStatus
    suspend fun series(metric: Metric, now: Instant): Series
}

/** 画面が見る監視の全体。 */
data class MonitorState(
    val sources: Map<Source, Feed<SourceStatus>> = emptyMap(),
    val series: Map<String, Feed<Series>> = emptyMap(),
    /** 確認できずに断った証明書。信頼するかを設定画面で本人に尋ねる。 */
    val rejected: Map<Source, ServerCertificate> = emptyMap(),
    /** 先に見せる監視。つないでいなければ、ないものとして扱う。 */
    val first: Source? = null,
) {
    private val main: Source? get() = first?.takeIf { it in sources }

    /** 先に見せる監視の取得状況。決めていなければ null。 */
    val mainFeed: Pair<Source, Feed<SourceStatus>>? get() = main?.let { it to sources.getValue(it) }

    val configured get() = sources.isNotEmpty()

    val alerts: List<Alert>
        get() = sources.values.flatMap { it.value?.alerts.orEmpty() }
            .sortedWith(compareByDescending<Alert> { it.severity }.thenByDescending { it.source == main }.thenByDescending { it.since })

    val watched: Int?
        get() = sources.values.map { it.value?.watched ?: return null }.sum()

    /** いちばん古い更新時刻。どれか1つでも未取得なら null。先に見せる監視があれば、その時刻。 */
    val updatedAt: Instant?
        get() = mainFeed?.second?.updatedAt ?: if (main != null) null else sources.values.map { it.updatedAt ?: return null }.minOrNull()
}
