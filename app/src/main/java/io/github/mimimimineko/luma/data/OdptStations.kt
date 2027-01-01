package io.github.mimimimineko.luma.data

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

    suspend fun tables(pick: StationPick, token: String?): StationTables {
        val desk = deskOf(pick.line)
        val railway = railway(desk, pick.line.id, token)
        val raw = ask(desk, "odpt:StationTimetable", token, RawTable.serializer(), "odpt:station" to pick.id)
        if (raw.isEmpty()) throw SourceException("${pick.name}駅の時刻表は提供されていません")
        val types = ask(desk, "odpt:TrainType", token, Named.serializer(), "odpt:operator" to "odpt.Operator:${pick.line.operator}").associate { it.id to it.title }
        val ends = raw.flatMap { it.departures }.flatMap { it.to.orEmpty() }.distinct()
        val names = (ends + pick.id).chunked(AT_ONCE).flatMap { some ->
            ask(desk, "odpt:Station", token, Named.serializer(), "owl:sameAs" to some.joinToString(","))
        }.associate { it.id to StationName(it.id, it.title?.replace(TERMINAL, "") ?: romanized(it.id), it.code.orEmpty()) }
        val days = if (raw.none { it.calendar.orEmpty().startsWith(SPECIFIC) }) emptyMap() else
            ask(desk, "odpt:Calendar", token, Named.serializer()).associate { it.id to it.days.orEmpty().mapNotNull(::date).toSet() }
        fun name(id: String) = names[id] ?: StationName(id, FAR[id.substringAfter(':')] ?: romanized(id))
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
        )
    }

    suspend fun spots(line: TrainLine, token: String?): List<TrainSpot> =
        ask(deskOf(line), "odpt:Train", token, RawTrain.serializer(), "odpt:railway" to line.id)
            .map { TrainSpot(it.id, it.direction, it.from, it.to, it.delay, it.cars, it.date?.let(::moment), it.valid?.let(::moment)) }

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

        /** 都営の窓口には、乗り入れ先の駅の名前が入っていない。その行き先になる駅の名前。 */
        internal val FAR = mapOf(
            "Hokuso.Hokuso.ImbaNihonIdai" to "印旛日本医大", "Hokuso.Hokuso.InzaiMakinohara" to "印西牧の原",
            "Keikyu.Airport.HanedaAirportTerminal1and2" to "羽田空港", "Keikyu.Kurihama.KeikyuKurihama" to "京急久里浜",
            "Keikyu.Kurihama.Misakiguchi" to "三崎口", "Keikyu.Kurihama.Miurakaigan" to "三浦海岸", "Keikyu.Main.KanagawaShimmachi" to "神奈川新町",
            "Keikyu.Main.KanazawaBunko" to "金沢文庫", "Keikyu.Main.Shinagawa" to "品川", "Keikyu.Zushi.ZushiHayama" to "逗子・葉山",
            "Keisei.Main.KeiseiNarita" to "京成成田", "Keisei.Main.KeiseiSakura" to "京成佐倉", "Keisei.Main.KeiseiTakasago" to "京成高砂",
            "Keisei.Main.NaritaAirportTerminal1" to "成田空港", "Keisei.Main.Sogosando" to "宗吾参道", "Keisei.NaritaSkyAccess.NaritaAirportTerminal1" to "成田空港",
            "Keisei.Oshiage.Aoto" to "青砥", "Shibayama.Shibayama.ShibayamaChiyoda" to "芝山千代田",
            "Sotetsu.Izumino.Shonandai" to "湘南台", "Sotetsu.Main.Ebina" to "海老名", "Sotetsu.Main.Yamato" to "大和", "Sotetsu.SotetsuShinYokohama.Nishiya" to "西谷",
            "Tokyu.Meguro.Hiyoshi" to "日吉", "Tokyu.Meguro.MusashiKosugi" to "武蔵小杉", "Tokyu.TokyuShinYokohama.ShinYokohama" to "新横浜",
            "Keio.KeioNew.Sasazuka" to "笹塚", "Keio.Sagamihara.Hashimoto" to "橋本", "Keio.Sagamihara.KeioTamaCenter" to "京王多摩センター", "Keio.Sagamihara.Wakabadai" to "若葉台",
            "TokyoMetro.Namboku.ShirokaneTakanawa" to "白金高輪",
        )
    }
}
