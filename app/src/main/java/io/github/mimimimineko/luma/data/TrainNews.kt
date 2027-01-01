package io.github.mimimimineko.luma.data

/** 運行の乱れの重さ。軽い順。 */
enum class TrainLevel(val label: String) {
    NOTICE("お知らせ"), DELAY("遅延"), STOP("運休・見合わせ");

    companion object {
        /** 会社によって、見出しに「遅延」と書くことも、「運行情報あり」とだけ書いて本文で伝えることもある。見出しで決まらなければ本文を読む。 */
        fun of(status: TrainStatus): TrainLevel? = if (status.normal || status.headline == OdptTrains.UNKNOWN.headline) null else read(status.headline) ?: read(status.detail) ?: NOTICE

        private fun read(text: String): TrainLevel? {
            // 直通運転だけの中止は、その路線が止まっているわけではない。
            // 「遅れや運休が発生する場合があります」は、まだ起きていないことの予告。
            val own = text.replace(Regex("[^。]*(場合|可能性|おそれ)があります"), "").replace(Regex("直通運転(は|を|の)?(中止|見合わせ|見合せ)(して|と|に)?"), "")
            val moving = Regex("運転を?再開(しました|し、|して|済)").containsMatchIn(own)
            return when {
                "運休" in own || !moving && Regex("見合|運転中止|運転を中止").containsMatchIn(own) -> STOP
                "遅れ" in own || "遅延" in own -> DELAY
                else -> null
            }
        }
    }
}
