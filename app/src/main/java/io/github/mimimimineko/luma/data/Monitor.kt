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
    /** 監視サーバー。電車の知らせなら null。 */
    val source: Source?,
    /** 電車の知らせなら、その重さ。 */
    val train: TrainLevel? = null,
    /** 電車の知らせなら、その路線。札を出すのに使う。 */
    val line: TrainLine? = null,
) {
    /** 「確認した」の目印。同じアラートが重くなったら、もう一度知らせる。 */
    val mark get() = "${train ?: severity} $id"

    /** 確認したことにする目印。軽くなっただけでは、もう一度知らせない。 */
    val marks: Set<String> get() = if (train == null) setOf(mark) else TrainLevel.entries.filter { it <= train }.map { "$it $id" }.toSet()

    val label get() = train?.label ?: severity.label
}

/** 乱れている路線を知らせに変える。乱れていなければ null。 */
fun trainAlert(line: TrainLine, status: TrainStatus): Alert? {
    val level = TrainLevel.of(status) ?: return null
    // 「運行情報あり」だけでは何が起きたか分からないので、本文から読み取った重さに言いかえる。
    val news = if (Regex("遅|見合|運休|中止").containsMatchIn(status.headline) || level == TrainLevel.NOTICE) status.headline else level.label
    return Alert("train ${line.id}", "${line.name} $news", status.detail, if (level == TrainLevel.STOP) Severity.CRITICAL else Severity.WARNING, status.at ?: Instant.EPOCH, null, level, line)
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

/**
 * 「確認した」を押した時刻の控えから、いまも閉じておくものの目印を選ぶ。
 * 電車の乱れは、続いているあいだ [againMinutes] 分ごとに出し直す。0 なら出し直さない。監視のアラートは出し直さない。
 */
fun stillClosed(closed: Map<String, Instant>, now: Instant, againMinutes: Int): Set<String> =
    closed.filter { (mark, at) -> againMinutes <= 0 || !mark.substringAfter(' ').startsWith("train ") || now < at.plusSeconds(againMinutes * 60L) }.keys

/** まだ続いているアラートの「確認した」だけを残す。 */
fun stillAcknowledged(marks: Set<String>, alerts: List<Alert>, lines: List<TrainLine>, trains: TrainState): Set<String> {
    val current = alerts.map { it.mark }.toMutableSet()
    for (line in lines) {
        val status = trains.lines[line.id]?.value
        // 乱れたときだけ情報を出す路線では、情報がなくなることが「もとに戻った」にあたる。
        if (status?.normal == true || status == OdptTrains.UNKNOWN) continue
        val alert = status?.let { trainAlert(line, it) }
        // 届かないあいだと、期限が切れているあいだは、重さが分からないので全部残す。
        current += alert?.marks ?: TrainLevel.entries.map { "$it train ${line.id}" }
    }
    return marks intersect current
}
