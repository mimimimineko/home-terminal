package io.github.mimimimineko.luma.data

import kotlinx.serialization.SerializationException

/** 電車の枠ごとの設定を [io.github.mimimimineko.luma.model.Item.options] に読み書きする。 */
object TrainOptions {
    /** この枠に出す路線。リストから消えても見せ続けられるよう、路線そのものを持つ。なければリストの全部。 */
    const val LINES = "lines"
    const val MARK = "mark"
    const val PAINT = "paint"
    const val SECONDS = "seconds"

    fun lines(options: Map<String, String>): List<TrainLine>? = options[LINES]?.let {
        try {
            LumaJson.decodeFromString<List<TrainLine>>(it)
        } catch (e: SerializationException) {
            // 読めないものは、選んでいないのと同じに扱う。
            null
        }
    }

    fun write(lines: List<TrainLine>): String = LumaJson.encodeToString(lines)
}

/** 会社ごとの路線の一覧を探す。1度読んだ一覧は覚えておく。 */
class LineFinder(private val odpt: OdptTrains? = null, private val secrets: SecretStore? = null, private val stations: OdptStations? = null) {
    private val found = mutableMapOf<TrainOperator, List<TrainLine>>()

    /** トークンがなくて一覧を読めない窓口。読めるなら null。 */
    fun missing(operator: TrainOperator): TrainDesk? =
        operator.desk.takeIf { it.secret != null && secrets?.token(it.secret).isNullOrBlank() }

    /** 読み込みを待たずに出せるもの。 */
    fun ready(operator: TrainOperator): List<TrainLine> =
        found[operator] ?: if (operator == TrainOperator.JR_EAST) OdptTrains.common else emptyList()

    suspend fun stations(line: TrainLine): List<StationName> =
        stations?.stations(line, TrainOperator.of(line.operator)?.desk?.secret?.let { secrets?.token(it) }).orEmpty()

    suspend fun lines(operator: TrainOperator): List<TrainLine> {
        found[operator]?.let { return it }
        val all = odpt?.lines(operator, operator.desk.secret?.let { secrets?.token(it) }).orEmpty()
        if (all.isNotEmpty()) found[operator] = all
        return all.ifEmpty { ready(operator) }
    }
}
