package io.github.mimimimineko.luma.data

/**
 * 路線記号と路線カラーの控え。一覧が届けばそちらの値を使い、届かないときやトークンを入れる前に使う。
 * 都営は公共交通オープンデータセンターの値（2027年1月1日に確認）。ほかは公開されている資料の近い色。
 * 鉄道会社のロゴや記号の図柄は商標なので使わず、文字と色だけを持つ。
 */
object LineMarks {
    data class Mark(val code: String, val color: String)

    private fun group(operator: String, vararg marks: Triple<String, String, String>) =
        marks.associate { (id, code, color) -> "odpt.Railway:$operator.$id" to Mark(code, color) }

    private val known: Map<String, Mark> =
        group(
            "Toei",
            Triple("Asakusa", "A", "#FF535F"), Triple("Mita", "I", "#0067B0"), Triple("Shinjuku", "S", "#9FB01C"), Triple("Oedo", "E", "#CF3366"),
            Triple("Arakawa", "SA", ""), Triple("NipporiToneri", "NT", ""),
        ) + group(
            "JR-East",
            Triple("KeihinTohokuNegishi", "JK", "#00B2E5"), Triple("Yamanote", "JY", "#9ACD32"), Triple("ChuoRapid", "JC", "#FF4500"),
            Triple("ChuoSobuLocal", "JB", "#FFD700"), Triple("ShonanShinjuku", "JS", "#FF0000"), Triple("SaikyoKawagoe", "JA", "#2E8B57"),
            Triple("Tokaido", "JT", "#FFA500"), Triple("Yokosuka", "JO", "#0070B9"), Triple("SobuRapid", "JO", "#0070B9"),
            Triple("Utsunomiya", "JU", "#FFA500"), Triple("Takasaki", "JU", "#FFA500"), Triple("Musashino", "JM", "#FF4500"),
            Triple("Nambu", "JN", "#FFD700"), Triple("Yokohama", "JH", "#9ACD32"), Triple("Keiyo", "JE", "#DC143C"),
            Triple("JobanRapid", "JJ", "#3CB371"), Triple("JobanLocal", "JL", "#808080"),
        ) + group(
            "TokyoMetro",
            Triple("Ginza", "G", "#FF9500"), Triple("Marunouchi", "M", "#F62E36"), Triple("Hibiya", "H", "#B5B5AC"), Triple("Tozai", "T", "#009BBF"),
            Triple("Chiyoda", "C", "#00BB85"), Triple("Yurakucho", "Y", "#C1A470"), Triple("Hanzomon", "Z", "#8F76D6"), Triple("Namboku", "N", "#00AC9B"),
            Triple("Fukutoshin", "F", "#9C5E31"),
        ) + group(
            "Tokyu",
            Triple("Toyoko", "TY", "#DA0442"), Triple("Meguro", "MG", "#009CD2"), Triple("DenEnToshi", "DT", "#20A288"), Triple("Oimachi", "OM", "#F18C43"),
            Triple("Ikegami", "IK", "#EE86A7"), Triple("TokyuTamagawa", "TM", "#AE0378"), Triple("Setagaya", "SG", "#FCC70D"),
        )

    fun of(id: String): Mark? = known[id]
}

/** 「#00B2E5」を不透明な ARGB にする。形が違えば null。 */
fun parseColor(text: String): Int? =
    text.trim().removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or (0xFF shl 24) }

val TrainLine.sign: String get() = code.ifBlank { LineMarks.of(id)?.code.orEmpty() }

/** 路線カラー。分からなければ null。 */
val TrainLine.argb: Int? get() = parseColor(color) ?: LineMarks.of(id)?.let { parseColor(it.color) }
