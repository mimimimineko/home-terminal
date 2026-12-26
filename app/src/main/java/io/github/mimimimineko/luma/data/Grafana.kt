package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Grafana のサービスアカウントトークン(Viewer)で読む。 */
class GrafanaSource(private val http: Http, private val url: String, private val token: String?) : MonitorSource {
    override val source = Source.GRAFANA

    private fun path(p: String) = baseUrl(url).newBuilder().addPathSegments(p)

    override suspend fun status(): SourceStatus {
        val text = http.get(
            path("api/alertmanager/grafana/api/v2/alerts")
                .addQueryParameter("active", "true")
                .addQueryParameter("silenced", "false")
                .addQueryParameter("inhibited", "false")
                .build(),
            token,
        )
        val alerts = reading {
            LumaJson.decodeFromString<List<AlertDto>>(text)
                .filter { it.status.state != "suppressed" }
                .map { it.toAlert() }
        }
        return SourceStatus(alerts, watchedRules())
    }

    /** ルールの数は飾りなので、読めなくてもアラートの表示は続ける。 */
    private suspend fun watchedRules(): Int? = try {
        val text = http.get(path("api/prometheus/grafana/api/v1/rules").build(), token)
        reading { LumaJson.decodeFromString<RulesDto>(text).data.groups.sumOf { it.rules.size } }
    } catch (e: SourceException) {
        null
    }

    override suspend fun series(metric: Metric, now: Instant): Series {
        val body = buildJsonObject {
            put("from", now.minus(SPAN).toEpochMilli().toString())
            put("to", now.toEpochMilli().toString())
            putJsonArray("queries") {
                addJsonObject {
                    put("refId", "A")
                    putJsonObject("datasource") { put("uid", metric.datasource) }
                    put("expr", metric.query)
                    put("range", true)
                    put("instant", false)
                    put("intervalMs", SPAN.toMillis() / POINTS)
                    put("maxDataPoints", POINTS)
                }
            }
        }
        val text = http.postJson(path("api/ds/query").build(), body.toString(), token)
        val points = reading {
            val result = LumaJson.decodeFromString<QueryDto>(text).results.getValue("A")
            result.error?.let { throw SourceException("Grafanaが式を実行できません: $it") }
            result.frames.firstNotNullOfOrNull { it.points() }.orEmpty()
        }
        return Series(points, metric.unit)
    }

    @Serializable
    private data class AlertDto(
        val labels: Map<String, String> = emptyMap(),
        val annotations: Map<String, String> = emptyMap(),
        val startsAt: String,
        val fingerprint: String,
        val status: Status = Status(),
    ) {
        @Serializable
        data class Status(val state: String = "active")

        fun toAlert() = Alert(
            id = "grafana:$fingerprint",
            title = annotations["summary"]?.ifBlank { null } ?: labels["alertname"] ?: "名前のないアラート",
            detail = annotations["description"]?.ifBlank { null } ?: labels["instance"].orEmpty(),
            severity = severityOf(labels["severity"] ?: labels["priority"]),
            since = OffsetDateTime.parse(startsAt).toInstant(),
            source = Source.GRAFANA,
        )
    }

    @Serializable
    private data class RulesDto(val data: Data) {
        @Serializable
        data class Data(val groups: List<Group> = emptyList())

        @Serializable
        data class Group(val rules: JsonArray = JsonArray(emptyList()))
    }

    @Serializable
    private data class QueryDto(val results: Map<String, Result>) {
        @Serializable
        data class Result(val error: String? = null, val frames: List<Frame> = emptyList())

        @Serializable
        data class Frame(val schema: Schema, val data: Data) {
            fun points(): List<Series.Point>? {
                val time = schema.fields.indexOfFirst { it.type == "time" }
                val value = schema.fields.indexOfFirst { it.type == "number" }
                if (time < 0 || value < 0) return null
                val times = data.values.getOrNull(time) ?: return null
                val values = data.values.getOrNull(value) ?: return null
                return times.zip(values).mapNotNull { (t, v) ->
                    val at = (t as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                    val n = (v as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                    Series.Point(Instant.ofEpochMilli(at.toLong()), n)
                }
            }
        }

        @Serializable
        data class Schema(val fields: List<Field> = emptyList())

        @Serializable
        data class Field(val type: String = "")

        @Serializable
        data class Data(val values: List<JsonArray> = emptyList())
    }

    companion object {
        val SPAN: Duration = Duration.ofHours(3)
        private const val POINTS = 90

        fun severityOf(label: String?): Severity = when (label?.lowercase()) {
            "critical", "crit", "page", "high", "disaster", "emergency", "error", "p1" -> Severity.CRITICAL
            "info", "information", "informational", "low", "none", "p4", "p5" -> Severity.INFO
            else -> Severity.WARNING
        }
    }
}
