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

    /** 乗り入れ先として出てくる会社。色は、公開されている資料に近い色。 */
    private val far = group(
        "Tobu",
        Triple("Tojo", "TJ", "#004098"), Triple("TobuSkytree", "TS", "#0F6CC3"), Triple("TobuSkytreeBranch", "TS", "#0F6CC3"), Triple("Isesaki", "TI", "#E60012"),
        Triple("Nikko", "TN", "#F08300"), Triple("TobuUrbanPark", "TD", "#00A7DB"),
    ) + group(
        "Odakyu", Triple("Odawara", "OH", "#0085D0"), Triple("Enoshima", "OE", "#0085D0"), Triple("Tama", "OT", "#0085D0"),
    )

    /** どの路線も同じ記号と色の会社。 */
    private val by = mapOf(
        "Keisei" to Mark("KS", "#005AAA"), "Hokuso" to Mark("HS", "#00A0E9"), "Shibayama" to Mark("SR", "#00A650"), "Sotetsu" to Mark("SO", "#0071C1"),
        "SaitamaRailway" to Mark("SR", "#2B6CB8"), "ToyoRapid" to Mark("TR", "#00A968"), "Minatomirai" to Mark("MM", "#09347A"),
    )

    private val known: Map<String, Mark> =
        group(
            "Toei",
            Triple("Asakusa", "A", "#FF535F"), Triple("Mita", "I", "#0067B0"), Triple("Shinjuku", "S", "#9FB01C"), Triple("Oedo", "E", "#CF3366"),
            Triple("Arakawa", "SA", ""), Triple("NipporiToneri", "NT", ""),
        ) + group(
            "JR-East",
            Triple("KeihinTohokuNegishi", "JK", "#07B1E4"), Triple("Yamanote", "JY", "#85C441"), Triple("ChuoRapid", "JC", "#F26122"),
            Triple("ChuoSobuLocal", "JB", "#FFE002"), Triple("ShonanShinjuku", "JS", "#E41F26"), Triple("SaikyoKawagoe", "JA", "#00B48D"),
            Triple("Tokaido", "JT", "#F7911F"), Triple("Yokosuka", "JO", "#007BC1"), Triple("SobuRapid", "JO", "#007BC1"),
            Triple("Utsunomiya", "JU", "#F7901E"), Triple("Takasaki", "JU", "#F7901E"), Triple("Musashino", "JM", "#F26122"),
            Triple("Nambu", "JN", "#FFE002"), Triple("Yokohama", "JH", "#85C541"), Triple("Keiyo", "JE", "#D12332"),
            Triple("JobanRapid", "JJ", "#00B267"), Triple("JobanLocal", "JL", "#939597"),
        ) + group(
            "TokyoMetro",
            Triple("Ginza", "G", "#FF9500"), Triple("Marunouchi", "M", "#F62E36"), Triple("Hibiya", "H", "#B5B5AC"), Triple("Tozai", "T", "#009BBF"),
            Triple("Chiyoda", "C", "#00BB85"), Triple("Yurakucho", "Y", "#C1A470"), Triple("Hanzomon", "Z", "#8F76D6"), Triple("Namboku", "N", "#00AC9B"),
            Triple("Fukutoshin", "F", "#9C5E31"),
        ) + group(
            "Tokyu",
            Triple("Toyoko", "TY", "#DA0442"), Triple("Meguro", "MG", "#009CD2"), Triple("TokyuShinYokohama", "SH", "#6B2C91"), Triple("DenEnToshi", "DT", "#20A288"), Triple("Oimachi", "OM", "#F18C43"),
            Triple("Ikegami", "IK", "#EE86A7"), Triple("TokyuTamagawa", "TM", "#AE0378"), Triple("Setagaya", "SG", "#FCC70D"),
        ) + group(
            "Keikyu",
            *listOf("Main", "Airport", "Daishi", "Zushi", "Kurihama").map { Triple(it, "KK", "#33C2E4") }.toTypedArray(),
        ) + group(
            "Keio",
            *listOf("Keio", "KeioNew", "Sagamihara", "Keibajo", "Dobutsuen", "Takao").map { Triple(it, "KO", "#D5007F") }.toTypedArray(),
        ) + group(
            "Seibu",
            Triple("Ikebukuro", "SI", "#EF7A00"), Triple("Toshima", "SI", "#EF7A00"), Triple("SeibuYurakucho", "SI", "#EF7A00"), Triple("Sayama", "SI", "#EF7A00"),
            Triple("Shinjuku", "SS", "#00A6BF"), Triple("Haijima", "SS", "#00A6BF"),
            // 色は、届いた一覧のものを使う。
            Triple("Kokubunji", "SK", ""), Triple("SeibuEn", "SK", ""), Triple("Tamako", "ST", ""), Triple("Tamagawa", "SW", ""), Triple("Yamaguchi", "SY", ""),
        ) + group("TWR", Triple("Rinkai", "R", "#00418E")) + far

    fun of(id: String): Mark? = known[id] ?: id.substringAfter(':').substringBefore('.').let { by[it] }

}

/** 「#00B2E5」を不透明な ARGB にする。形が違えば null。 */
fun parseColor(text: String): Int? =
    text.trim().removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or (0xFF shl 24) }

val TrainLine.sign: String get() = code.ifBlank { LineMarks.of(id)?.code.orEmpty() }

/** 路線カラー。分からなければ null。 */
val TrainLine.argb: Int? get() = parseColor(color) ?: LineMarks.of(id)?.let { parseColor(it.color) }
