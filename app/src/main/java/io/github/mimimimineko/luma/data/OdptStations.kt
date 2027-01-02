package io.github.mimimimineko.luma.data

import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl

/** 駅の時刻表と列車の位置を、公共交通オープンデータセンターから読む。 */
class OdptStations(private val http: Http, private val url: (TrainDesk) -> String = { it.url }) {
    /** 路線の駅を、並び順で。並びを出していない路線では空。 */
    suspend fun stations(line: TrainLine, token: String?): List<StationName> =
        railway(deskOf(line), line.id, token)?.names().orEmpty().distinctBy { it.id }

    /** [other] は、乗り入れ先の会社の窓口で使うトークン。入れていない窓口には聞きに行かず、[FarStations] の控えを使う。 */
    suspend fun tables(pick: StationPick, token: String?, other: (TrainDesk) -> String? = { null }): StationTables {
        val desk = deskOf(pick.line)
        val railway = railway(desk, pick.line.id, token)
        val raw = ask(desk, "odpt:StationTimetable", token, RawTable.serializer(), "odpt:station" to pick.id)
        if (raw.isEmpty()) throw SourceException("${pick.name}駅の時刻表は提供されていません")
        val types = ask(desk, "odpt:TrainType", token, Named.serializer(), "odpt:operator" to "odpt.Operator:${pick.line.operator}").associate { it.id to it.title }
        val ends = raw.flatMap { it.departures }.flatMap { it.to.orEmpty() }.distinct()
        // 乗り入れ先の駅は、その駅の会社の窓口にある。都営の窓口には、京急や京成の駅の名前が入っていない。
        val names = (ends + pick.id).groupBy { TrainOperator.of(it.substringAfter(':').substringBefore('.'))?.desk ?: desk }.flatMap { (place, ids) ->
            val key = if (place == desk) token else other(place)
            if (place != desk && place.secret != null && key.isNullOrBlank()) return@flatMap emptyList()
            try {
                stations(place, ids, key)
            } catch (e: IOException) {
                // 乗り入れ先の名前が届かないだけで、時刻表を出せなくしない。
                if (place == desk) throw e else emptyList()
            }
        }.associateBy { it.id }
        val days = if (raw.none { it.calendar.orEmpty().startsWith(SPECIFIC) }) emptyMap() else
            ask(desk, "odpt:Calendar", token, Named.serializer()).associate { it.id to it.days.orEmpty().mapNotNull(::date).toSet() }
        fun name(id: String): StationName {
            val far = FarStations.of(id)
            val own = names[id] ?: return StationName(id, far?.name ?: romanized(id), far?.code.orEmpty())
            return if (own.code.isEmpty() && far != null) own.copy(code = far.code) else own
        }
        return StationTables(
            names[pick.id] ?: StationName(pick.id, pick.name),
            pick.line.copy(code = railway?.code ?: pick.line.code, color = railway?.color?.takeIf { parseColor(it) != null } ?: pick.line.color),
            railway?.names().orEmpty(), railway?.ascending, railway?.descending,
            raw.map { t ->
                DayTable(
                    t.direction.orEmpty(), t.calendar.orEmpty().substringAfter(':'), days[t.calendar].orEmpty(), t.date?.let(::moment),
                    t.departures.mapNotNull { d ->
                        // 終点に着くだけの列車には、出る時刻がない。
                        val minute = d.time?.let(::minuteOf) ?: return@mapNotNull null
                        Departure(
                            minute, d.type?.let { types[it] }.orEmpty(), d.to.orEmpty().map(::name), d.train, d.cars,
                            d.platform?.takeIf { it.isNotBlank() }, d.last == true, d.origin == true,
                        )
                    },
                )
            },
            types.mapNotNull { (id, name) -> name?.let { id to it } }.toMap(),
        )
    }

    /** 普通しか止まらない駅の、両隣へたどって最初に上の種別が止まる駅。[REACH] 駅先までに見つからなければ、その側は出さない。 */
    suspend fun near(pick: StationPick, here: StationTables, token: String?): List<NearStation> {
        val at = here.order.indexOfFirst { it.id == pick.id }
        if (at < 0) return emptyList()
        val sides = listOf(here.order.take(at).reversed(), here.order.drop(at + 1)).map { it.take(REACH) }
        val ids = sides.flatten().map { it.id }.distinct() - pick.id
        if (ids.isEmpty()) return emptyList()
        val types = ask(deskOf(pick.line), "odpt:StationTimetable", token, RawTable.serializer(), "odpt:station" to ids.joinToString(","))
            .groupBy { it.station }.mapValues { (_, all) -> StationTables.upper(all.flatMap { it.departures }.filter { it.time != null }.map { here.types[it.type].orEmpty() }) }
        val (before, after) = sides.map { side -> side.firstOrNull { it.id != pick.id && !types[it.id].isNullOrEmpty() }?.let { NearStation(StationPick(it.id, it.name, pick.line), types.getValue(it.id)) } }
        if (before == null && after == null) return emptyList()
        return listOfNotNull(before, NearStation(pick, emptyList()), after).distinctBy { it.pick.id }
    }

    private suspend fun stations(desk: TrainDesk, ids: List<String>, token: String?) = ids.chunked(AT_ONCE).flatMap { some ->
        ask(desk, "odpt:Station", token, Named.serializer(), "owl:sameAs" to some.joinToString(","))
    }.map { StationName(it.id, it.title?.replace(TERMINAL, "") ?: FarStations.of(it.id)?.name ?: romanized(it.id), it.code.orEmpty()) }

    suspend fun spots(line: TrainLine, token: String?): List<TrainSpot> =
        ask(deskOf(line), "odpt:Train", token, RawTrain.serializer(), "odpt:railway" to line.id)
            .map { TrainSpot(it.id, it.direction, it.from, it.to, it.delay, it.cars, it.date?.let(::moment), it.valid?.let(::moment), it.type) }

    private fun deskOf(line: TrainLine): TrainDesk =
        TrainOperator.of(line.operator)?.desk ?: throw SourceException("この会社の時刻表は読めません")

    private suspend fun railway(desk: TrainDesk, id: String, token: String?): RawRailway? = ask(desk, "odpt:Railway", token, RawRailway.serializer(), "owl:sameAs" to id).firstOrNull()

    /** 当てはまるデータがないときは、空の一覧か404が返る。 */
    private suspend fun <T> ask(desk: TrainDesk, kind: String, token: String?, one: KSerializer<T>, vararg query: Pair<String, String>): List<T> {
        val address = (url(desk) + kind).toHttpUrl().newBuilder()
            .apply { for ((key, value) in query) addQueryParameter(key, value) }
            .apply { if (desk.secret != null) addQueryParameter("acl:consumerKey", token.orEmpty().trim()) }
            .build()
        val text = try {
            http.get(address)
        } catch (e: SourceException) {
            if (e.code == 404) return emptyList() else throw e
        }
        return reading { LumaJson.decodeFromString(ListSerializer(one), text) }
    }

    @Serializable
    private data class RawRailway(
        @SerialName("odpt:lineCode") val code: String? = null,
        @SerialName("odpt:color") val color: String? = null,
        @SerialName("odpt:ascendingRailDirection") val ascending: String? = null,
        @SerialName("odpt:descendingRailDirection") val descending: String? = null,
        @SerialName("odpt:stationOrder") val order: List<Stop> = emptyList(),
    ) {
        fun names() = order.sortedBy { it.index }.map { StationName(it.station, it.title.japanese() ?: romanized(it.station)) }
    }

    @Serializable
    private data class Stop(
        @SerialName("odpt:index") val index: Int = 0,
        @SerialName("odpt:station") val station: String,
        @SerialName("odpt:stationTitle") val title: JsonElement? = null,
    )

    /** 駅、種別、曜日の区分。 */
    @Serializable
    private data class Named(
        @SerialName("owl:sameAs") val id: String,
        @SerialName("dc:title") val title: String? = null,
        @SerialName("odpt:stationCode") val code: String? = null,
        @SerialName("odpt:day") val days: List<String>? = null,
    )

    @Serializable
    private data class RawTable(
        @SerialName("odpt:station") val station: String? = null,
        @SerialName("dc:date") val date: String? = null,
        @SerialName("odpt:railDirection") val direction: String? = null,
        @SerialName("odpt:calendar") val calendar: String? = null,
        @SerialName("odpt:stationTimetableObject") val departures: List<RawDeparture> = emptyList(),
    )

    @Serializable
    private data class RawDeparture(
        @SerialName("odpt:departureTime") val time: String? = null,
        @SerialName("odpt:destinationStation") val to: List<String>? = null,
        @SerialName("odpt:trainType") val type: String? = null,
        @SerialName("odpt:train") val train: String? = null,
        @SerialName("odpt:carComposition") val cars: Int? = null,
        @SerialName("odpt:platformNumber") val platform: String? = null,
        @SerialName("odpt:isLast") val last: Boolean? = null,
        @SerialName("odpt:isOrigin") val origin: Boolean? = null,
    )

    @Serializable
    private data class RawTrain(
        @SerialName("owl:sameAs") val id: String,
        @SerialName("dc:date") val date: String? = null,
        @SerialName("dct:valid") val valid: String? = null,
        @SerialName("odpt:railDirection") val direction: String? = null,
        @SerialName("odpt:trainType") val type: String? = null,
        @SerialName("odpt:fromStation") val from: String? = null,
        @SerialName("odpt:toStation") val to: String? = null,
        @SerialName("odpt:delay") val delay: Int? = null,
        @SerialName("odpt:carComposition") val cars: Int? = null,
    )

    companion object {
        private const val SPECIFIC = "odpt.Calendar:Specific"

        /** ホームの案内にならって、「羽田空港第１・第２ターミナル」は「羽田空港」とする。 */
        private val TERMINAL = Regex("(?<=空港)第.+ターミナル$")

        /** 1度に聞ける名前の数。11個以上を並べると、400で断られる（2027年1月2日に確認）。 */
        internal const val AT_ONCE = 10
        private const val REACH = AT_ONCE / 2

        internal fun minuteOf(time: String): Int? {
            val (h, m) = time.split(':').takeIf { it.size >= 2 }?.map { it.toIntOrNull() ?: return null } ?: return null
            return h * 60 + m + if (h < Sign.DAY_START) 24 * 60 else 0
        }

        private fun moment(text: String) = try {
            OffsetDateTime.parse(text).toInstant()
        } catch (e: DateTimeParseException) {
            null
        }

        private fun date(text: String) = try {
            LocalDate.parse(text)
        } catch (e: DateTimeParseException) {
            null
        }

        private fun JsonElement?.japanese(): String? = ((this as? JsonObject)?.get("ja") as? JsonPrimitive)?.contentOrNull

        /** 日本語の名前が分からない駅。データにある英字の名前を、そのまま区切って出す。 */
        internal fun romanized(id: String) = id.substringAfterLast('.').replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), " ")
    }
}
