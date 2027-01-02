package io.github.mimimimineko.luma.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl

/** 運行状況を出す路線。[id] は公共交通オープンデータセンターの路線の名前。 */
@Serializable
data class TrainLine(
    val id: String,
    val name: String,
    val operator: String,
    /** 路線記号（JK など）。空なら [LineMarks] の控えを使う。 */
    val code: String = "",
    /** 路線カラー。「#00B2E5」の形。空なら [LineMarks] の控えを使う。 */
    val color: String = "",
    /** 本人が端末から選んだ札の画像。[SignImages] の中の名前で、空なら札を描く。 */
    val image: String = "",
) {
    companion object {
        val KEIHIN_TOHOKU = TrainLine("odpt.Railway:JR-East.KeihinTohokuNegishi", "京浜東北線", "JR-East")

        /** 何も用意しなくても見られる路線。最初の画面に出す。 */
        val OPEN = listOf(TrainLine("odpt.Railway:Toei.Oedo", "大江戸線", "Toei"), TrainLine("odpt.Railway:Toei.Shinjuku", "新宿線", "Toei"))
        val ASAKUSA = TrainLine("odpt.Railway:Toei.Asakusa", "浅草線", "Toei")
        val MITA = TrainLine("odpt.Railway:Toei.Mita", "三田線", "Toei")

        /** 何路線か並べるひな形で、リストの路線が足りないときに入れるもの。トークンがなくても出る。 */
        val SPARE = OPEN + ASAKUSA + MITA
    }
}

/** 公共交通オープンデータセンターの窓口。[secret] が null の窓口は、アクセストークンなしで使える。 */
enum class TrainDesk(val secret: String?, val label: String, val url: String) {
    CHALLENGE("ODPT_CHALLENGE", "チャレンジ2026のアクセストークン", "https://api-challenge.odpt.org/api/v4/"),
    STANDARD("ODPT", "通常のアクセストークン", "https://api.odpt.org/api/v4/"),
    OPEN(null, "トークンなし", "https://api-public.odpt.org/api/v4/"),
}

/**
 * [status] は運行情報を出している名前。JR東日本だけ、路線の会社と違う。null なら、時刻表だけで運行情報がない。
 * [located] は、列車の位置を出しているか（2027年1月2日にデータカタログで確認）。
 */
enum class TrainOperator(val id: String, val label: String, val desk: TrainDesk, val status: String? = id, val located: Boolean = false) {
    JR_EAST("JR-East", "JR東日本", TrainDesk.CHALLENGE, "jre-is", located = true),
    TOKYU("Tokyu", "東急", TrainDesk.CHALLENGE),
    KEIKYU("Keikyu", "京急", TrainDesk.CHALLENGE, located = true),
    TOBU("Tobu", "東武", TrainDesk.CHALLENGE, located = true),
    SEIBU("Seibu", "西武", TrainDesk.CHALLENGE),
    KEIO("Keio", "京王", TrainDesk.CHALLENGE, located = true),
    TOKYO_METRO("TokyoMetro", "東京メトロ", TrainDesk.STANDARD),
    TOEI("Toei", "都営", TrainDesk.OPEN, located = true),
    YOKOHAMA("YokohamaMunicipal", "横浜市営地下鉄", TrainDesk.STANDARD, located = true),
    TWR("TWR", "りんかい線", TrainDesk.STANDARD),
    MIR("MIR", "つくばエクスプレス", TrainDesk.STANDARD),
    TAMA("TamaMonorail", "多摩モノレール", TrainDesk.STANDARD),
    ODAKYU("Odakyu", "小田急", TrainDesk.CHALLENGE, null),
    SOTETSU("Sotetsu", "相鉄", TrainDesk.CHALLENGE, null),
    YURIKAMOME("Yurikamome", "ゆりかもめ", TrainDesk.STANDARD, null),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
    }
}

/**
 * 路線の様子。[normal] が false なら、遅れや運休などの知らせがある。
 * [at] は情報が作られた時刻、[until] は使ってよい期限。どちらも、開発者ガイドラインで守るように決められている。
 */
data class TrainStatus(val normal: Boolean, val headline: String, val detail: String, val at: Instant?, val until: Instant? = null)

/** 画面が見る運行状況の全体。路線の並びは設定の順。 */
data class TrainState(val lines: Map<String, Feed<TrainStatus>> = emptyMap())

class OdptTrains(private val http: Http, private val url: (TrainDesk) -> String = { it.url }) {
    /** [lines] は同じ会社の路線。届いた中に路線がなければ「情報なし」にし、平常とは言わない。乱れたときだけ情報を出す路線もある。 */
    suspend fun status(operator: TrainOperator, lines: List<TrainLine>, token: String?, now: Instant): Map<String, TrainStatus> {
        val all = information(operator, token)
        // 京急や西武は路線ごとに分けず、会社全体で1件だけを出す。
        val whole = all.filter { it.railway == null }
        return lines.associate { line -> line.id to sum(all.filter { it.railway == line.id }.ifEmpty { whole }, now) }
    }

    /** 1つの路線の情報をまとめる。上りと下りで分かれて届くことがあるので、どれかが乱れていれば乱れとして伝える。 */
    private fun sum(all: List<Information>, now: Instant): TrainStatus {
        if (all.isEmpty()) return UNKNOWN
        val latest = all.groupBy { it.id to it.direction }.values.map { same -> same.maxBy { it.date?.instant() ?: Instant.MIN }.read() }
        // 期限が切れたものしかなければ、期限を残して返す。画面では「不明」になる。
        val valid = latest.filter { it.until?.isBefore(now) != true }.ifEmpty { return UNKNOWN.copy(until = latest.mapNotNull { it.until }.maxOrNull()) }
        val worst = valid.maxBy { TrainLevel.of(it)?.ordinal ?: if (it.normal) -2 else -1 }
        if (worst.normal || valid.size == 1) return worst
        val troubled = valid.filter { TrainLevel.of(it) != null }.ifEmpty { listOf(worst) }.sortedByDescending { TrainLevel.of(it) }
        return worst.copy(detail = troubled.map { it.detail }.filter { it.isNotEmpty() }.distinct().joinToString(" "), at = troubled.mapNotNull { it.at }.minOrNull(), until = troubled.mapNotNull { it.until }.minOrNull())
    }

    /** 仕様では、当てはまるデータがないときに空の一覧か404が返る。 */
    private suspend fun information(operator: TrainOperator, token: String?): List<Information> = try {
        if (operator.status == null) emptyList() else ask(operator.desk, "odpt:TrainInformation", operator.status, token) { LumaJson.decodeFromString<List<Information>>(it) }
    } catch (e: SourceException) {
        if (e.code == 404) emptyList() else throw e
    }

    /** つながるかを、実際に使う2種類のデータで確かめる。つながらなければ理由を投げる。 */
    suspend fun check(desk: TrainDesk, token: String?): String {
        val operator = when (desk) {
            TrainDesk.CHALLENGE -> TrainOperator.JR_EAST
            TrainDesk.STANDARD -> TrainOperator.TOKYO_METRO
            TrainDesk.OPEN -> TrainOperator.TOEI
        }
        val lines = lines(operator, token).size
        val news = information(operator, token).size
        if (lines == 0 && news == 0) throw SourceException("つながりましたが、${operator.label}のデータが届きません")
        return "${operator.label}の路線 $lines、運行情報 ${news}件"
    }

    suspend fun lines(operator: TrainOperator, token: String?): List<TrainLine> =
        ask(operator.desk, "odpt:Railway", operator.id, token) { LumaJson.decodeFromString<List<Railway>>(it) }
            .map { TrainLine(it.id, it.names.words() ?: it.title ?: it.id.substringAfterLast('.'), operator.id, it.code.orEmpty(), it.color?.takeIf { c -> parseColor(c) != null }.orEmpty()) }

    private suspend fun <T> ask(desk: TrainDesk, kind: String, operator: String, token: String?, parse: (String) -> T): T {
        val address = (url(desk) + kind).toHttpUrl().newBuilder()
            .addQueryParameter("odpt:operator", "odpt.Operator:$operator")
            .apply { if (desk.secret != null) addQueryParameter("acl:consumerKey", token.orEmpty().trim()) }
            .build()
        val text = http.get(address)
        return reading { parse(text) }
    }

    @Serializable
    private data class Information(
        @SerialName("owl:sameAs") val id: String? = null,
        @SerialName("odpt:railway") val railway: String? = null,
        @SerialName("odpt:railDirection") val direction: String? = null,
        @SerialName("odpt:trainInformationStatus") val status: JsonElement? = null,
        @SerialName("odpt:trainInformationText") val text: JsonElement? = null,
        @SerialName("dc:date") val date: String? = null,
        @SerialName("dct:valid") val valid: String? = null,
    ) {
        fun read(): TrainStatus = judge(status.words().orEmpty(), text.words().orEmpty(), date?.instant()).copy(until = valid?.instant())
    }

    @Serializable
    private data class Railway(
        @SerialName("owl:sameAs") val id: String,
        @SerialName("dc:title") val title: String? = null,
        @SerialName("odpt:railwayTitle") val names: JsonElement? = null,
        @SerialName("odpt:lineCode") val code: String? = null,
        @SerialName("odpt:color") val color: String? = null,
    )

    companion object {
        val UNKNOWN = TrainStatus(normal = false, headline = "情報なし", detail = "", at = null)

        /** 「平常」と書いてあるときだけ平常とみなす。「平常運転に戻ったが遅れが残る」のような文は平常にしない。 */
        fun judge(status: String, text: String, at: Instant?): TrainStatus {
            val clean = text.replace(Regex("\\s+"), " ").trim()
            val all = "$status $clean".replace(Regex("(遅延|遅れ|運休)([・、や](遅延|遅れ|運休))*(など|等)?(に関する|についての|の)?(情報|お知らせ|影響)?(は|も)?(、|現在)*(ありません|ございません|発生し?て(い|お)?(り)?ません|出て(い|お)?(り)?ません)"), "平常")
            val trouble = Regex("遅れ|遅延|運休|見合|中止|運転変更|ダイヤ.{0,3}乱れ").containsMatchIn(all)
            if (!trouble && Regex("平常|通常(どおり|通り)").containsMatchIn(all)) return TrainStatus(true, "平常運転", clean.takeIf { it != "平常運転" }.orEmpty(), at)
            if (status.isBlank() && clean.isEmpty()) return UNKNOWN
            // 東京メトロは、終電のあとに知らせが「運行を終了しております」に変わる。乱れではない。
            if (!trouble && Regex("運行(を|は)?終了").containsMatchIn(all)) return TrainStatus(true, "運行終了", clean, at)
            val headline = status.trim().takeIf { it.isNotEmpty() && "平常" !in it } ?: when {
                "見合" in all -> "運転見合わせ"
                "遅れ" in all || "遅延" in all -> "遅延"
                "運休" in all -> "一部運休"
                "直通" in all && "中止" in all -> "直通運転中止"
                else -> "お知らせ"
            }
            return TrainStatus(false, headline, clean, at)
        }

        /** トークンを入れる前でも選べる、首都圏のJRの主な路線。 */
        val common: List<TrainLine> = listOf(TrainLine.KEIHIN_TOHOKU) + listOf(
            "Yamanote" to "山手線", "ChuoRapid" to "中央線快速", "ShonanShinjuku" to "湘南新宿ライン", "Tokaido" to "東海道線",
            "Yokosuka" to "横須賀線", "SobuRapid" to "総武線快速", "Utsunomiya" to "宇都宮線", "Takasaki" to "高崎線",
            "Musashino" to "武蔵野線", "Nambu" to "南武線", "Yokohama" to "横浜線", "Keiyo" to "京葉線",
            "JobanRapid" to "常磐線快速", "JobanLocal" to "常磐線各駅停車",
        ).map { (id, name) -> TrainLine("odpt.Railway:JR-East.$id", name, "JR-East") }
    }
}

/** 文字のままのことも、言語ごとに分けてあることもある。 */
private fun JsonElement?.words(): String? = when (this) {
    is JsonPrimitive -> contentOrNull
    is JsonObject -> (this["ja"] as? JsonPrimitive)?.contentOrNull
    else -> null
}?.takeIf { it.isNotBlank() }

private fun String.instant(): Instant? = try {
    OffsetDateTime.parse(this).toInstant()
} catch (e: DateTimeParseException) {
    null
}
