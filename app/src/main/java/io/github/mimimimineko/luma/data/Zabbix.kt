package io.github.mimimimineko.luma.data

import io.github.mimimimineko.luma.model.Metric
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.model.Source
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.add

/** Zabbix の API トークンで読む。6.4 以降は認証をヘッダーで、それより前は本文で渡す。 */
class ZabbixSource(private val http: Http, private val url: String, private val token: String?) : MonitorSource {
    override val source = Source.ZABBIX

    @Volatile
    private var tokenInHeader: Boolean? = null

    override suspend fun status(): SourceStatus {
        val result = call("trigger.get") {
            put("monitored", true)
            put("skipDependent", true)
            put("expandDescription", true)
            put("maintenance", false)
            putJsonObject("filter") { put("value", 1) }
            putJsonArray("output") { listOf("triggerid", "description", "priority", "lastchange").forEach { add(it) } }
            putJsonArray("selectHosts") { add("name") }
            put("sortfield", "priority")
            put("sortorder", "DESC")
            put("limit", 100)
        }
        val alerts = reading {
            LumaJson.decodeFromJsonElement<List<TriggerDto>>(result).map {
                Alert(
                    id = "zabbix:${it.triggerid}:${it.lastchange}",
                    title = it.description,
                    detail = it.hosts.joinToString("、") { h -> h.name },
                    severity = severityOf(it.priority.toInt()),
                    since = Instant.ofEpochSecond(it.lastchange.toLong()),
                    source = Source.ZABBIX,
                )
            }
        }
        val watched = reading {
            call("trigger.get") {
                put("monitored", true)
                put("countOutput", true)
            }.jsonPrimitive.int
        }
        return SourceStatus(alerts, watched)
    }

    override suspend fun series(metric: Metric, now: Instant): Series {
        val items = reading {
            LumaJson.decodeFromJsonElement<List<ItemDto>>(
                call("item.get") {
                    putJsonArray("itemids") { add(metric.query.trim()) }
                    putJsonArray("output") { listOf("itemid", "value_type", "units").forEach { add(it) } }
                },
            )
        }
        val item = items.firstOrNull() ?: throw SourceException("アイテムIDが見つかりません")
        if (item.valueType !in NUMERIC) throw SourceException("数値のアイテムではありません")
        val history = reading {
            LumaJson.decodeFromJsonElement<List<HistoryDto>>(
                call("history.get") {
                    putJsonArray("itemids") { add(item.itemid) }
                    put("history", item.valueType.toInt())
                    put("time_from", now.minus(GrafanaSource.SPAN).epochSecond)
                    put("output", "extend")
                    put("sortfield", "clock")
                    put("sortorder", "DESC")
                    put("limit", 1000)
                },
            ).map { Series.Point(Instant.ofEpochSecond(it.clock.toLong()), it.value.toDouble()) }.asReversed()
        }
        return Series(history, metric.unit.ifBlank { item.units })
    }

    private suspend fun call(method: String, params: JsonObjectBuilder.() -> Unit): JsonElement {
        val inHeader = tokenInHeader ?: headerSupported().also { tokenInHeader = it }
        return post(method, buildJsonObject(params), inHeader = inHeader, authenticate = true)
    }

    private suspend fun headerSupported(): Boolean {
        val version = reading { post("apiinfo.version", null, inHeader = false, authenticate = false).jsonPrimitive.content }
        val (major, minor) = version.split('.').map { it.toIntOrNull() ?: 0 } + listOf(0, 0)
        return major > 6 || (major == 6 && minor >= 4)
    }

    private suspend fun post(method: String, params: JsonObject?, inHeader: Boolean, authenticate: Boolean): JsonElement {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
            if (params != null) put("params", params) else putJsonArray("params") {}
            if (authenticate && !inHeader) put("auth", token.orEmpty().trim())
            put("id", 1)
        }
        val text = http.postJson(endpoint(), body.toString(), token.takeIf { authenticate && inHeader })
        return reading {
            val reply = LumaJson.decodeFromString<Reply>(text)
            reply.error?.let {
                val reason = it.data.ifBlank { it.message }
                throw SourceException(
                    if ("authori" in reason.lowercase() || "re-login" in reason) "トークンが正しくないか、権限が足りません" else "Zabbix: $reason",
                )
            }
            reply.result ?: throw SourceException("サーバーの返事を読み取れません。URLを確かめてください")
        }
    }

    private fun endpoint() = baseUrl(url).let {
        if (it.pathSegments.last() == ENDPOINT) it else it.newBuilder().addPathSegment(ENDPOINT).build()
    }

    @Serializable
    private data class Reply(val result: JsonElement? = null, val error: Failure? = null) {
        @Serializable
        data class Failure(val message: String = "", val data: String = "")
    }

    @Serializable
    private data class TriggerDto(
        val triggerid: String,
        val description: String,
        val priority: String,
        val lastchange: String,
        val hosts: List<HostDto> = emptyList(),
    )

    @Serializable
    private data class HostDto(val name: String = "")

    @Serializable
    private data class ItemDto(
        val itemid: String,
        @kotlinx.serialization.SerialName("value_type") val valueType: String,
        val units: String = "",
    )

    @Serializable
    private data class HistoryDto(val clock: String, val value: String)

    companion object {
        private const val ENDPOINT = "api_jsonrpc.php"
        private val NUMERIC = setOf("0", "3")

        /** Zabbix の重要度: 0 未分類、1 情報、2 警告、3 軽度、4 重度、5 致命的。 */
        fun severityOf(priority: Int) = when {
            priority >= 4 -> Severity.CRITICAL
            priority >= 2 -> Severity.WARNING
            else -> Severity.INFO
        }
    }
}
