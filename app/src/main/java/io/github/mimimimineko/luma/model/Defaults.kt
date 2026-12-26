package io.github.mimimimineko.luma.model

/** 最初の画面と、ひな形。 */
object Defaults {
    private fun item(
        kind: String, x: Int, y: Int, w: Int, h: Int,
        view: String = "", tone: Int = 0, showWhen: ShowWhen = ShowWhen.ALWAYS,
    ) = Item("$kind-$x-$y", kind, x, y, w, h, view, tone, showWhen)

    private const val CLEAR = Item.TONE_CLEAR

    /** 背景の絵がよく見えるよう、真ん中と右をあけた並べ方。 */
    private val scenic = listOf(
        item("clock", 0, 0, 7, 3, tone = CLEAR),
        item("date", 0, 3, 6, 1, tone = CLEAR),
        item("weather", 0, 6, 4, 2, tone = CLEAR),
        item("rain", 4, 6, 3, 2, "words", tone = CLEAR),
        item("monitor", 7, 6, 2, 2, tone = CLEAR),
        item("sun", 9, 6, 3, 2, "list", tone = CLEAR),
    )

    val scenes: List<Scene>
        get() = listOf(
            Scene(
                "morning", "朝", 5 * 60,
                screens = listOf(
                    Screen(
                        "morning-1", ground = 1, items = listOf(
                            item("clock", 0, 0, 6, 3, tone = CLEAR),
                            item("date", 0, 3, 6, 1, tone = CLEAR),
                            item("weather", 6, 0, 6, 4, "detail"),
                            item("hourly", 0, 4, 7, 2, "table"),
                            item("rain", 7, 4, 5, 2, "words", tone = 2),
                            item("sun", 0, 6, 5, 2, "list"),
                            item("monitor", 5, 6, 3, 2),
                            item("weekly", 8, 6, 4, 2),
                        ),
                    ),
                ),
            ),
            Scene(
                "day", "昼", 9 * 60,
                screens = listOf(
                    Screen("day-1", ground = 0, items = scenic),
                    Screen(
                        "day-2", ground = 0, items = listOf(
                            item("clock", 0, 0, 7, 4, tone = CLEAR),
                            item("weather", 7, 0, 5, 2),
                            item("date", 7, 2, 5, 2, tone = CLEAR),
                            item("hourly", 0, 4, 6, 2, "graph"),
                            item("rain", 6, 4, 6, 2, "bars", tone = 2),
                            item("monitor", 0, 6, 3, 2),
                            item("metric", 3, 6, 5, 2),
                            item("sun", 8, 6, 4, 2, "arc", tone = 3),
                        ),
                    ),
                    Screen(
                        "day-3", ground = 4, items = listOf(
                            item("weekly", 0, 0, 7, 5),
                            item("clock", 7, 0, 5, 3, tone = CLEAR),
                            item("date", 7, 3, 5, 2, tone = CLEAR),
                            item("alerts", 0, 5, 7, 3),
                            item("sun", 7, 5, 5, 3, "arc", tone = 3),
                        ),
                    ),
                ),
            ),
            Scene(
                "night", "夜", 20 * 60,
                screens = listOf(
                    Screen(
                        "night-1", ground = 5, staySeconds = 0, items = listOf(
                            item("clock", 0, 0, 12, 6, tone = CLEAR),
                            item("date", 0, 6, 5, 2, tone = CLEAR),
                            item("weather", 5, 6, 4, 2, "tomorrow", tone = CLEAR),
                            item("monitor", 9, 6, 3, 2, tone = CLEAR),
                        ),
                    ),
                ),
            ),
        )

    val templates: List<Pair<String, List<Item>>> = listOf(
        "背景を見せる" to scenic,
        "時計を大きく" to listOf(
            item("clock", 0, 0, 12, 5, tone = CLEAR),
            item("date", 0, 5, 5, 3, tone = CLEAR),
            item("weather", 5, 5, 4, 3),
            item("monitor", 9, 5, 3, 3),
        ),
        "情報たっぷり" to listOf(
            item("clock", 0, 0, 4, 2, tone = CLEAR),
            item("date", 4, 0, 3, 2, tone = CLEAR),
            item("weather", 7, 0, 5, 2),
            item("hourly", 0, 2, 5, 2, "table"),
            item("weekly", 8, 2, 4, 4),
            item("alerts", 5, 2, 3, 4),
            item("rain", 0, 4, 5, 2, "bars", tone = 2),
            item("monitor", 0, 6, 3, 2),
            item("metric", 3, 6, 5, 2),
            item("sun", 8, 6, 4, 2, "arc", tone = 3),
        ),
        "監視を中心に" to listOf(
            item("metric", 0, 0, 6, 4),
            item("alerts", 0, 4, 6, 4),
            item("clock", 6, 0, 6, 3, tone = CLEAR),
            item("monitor", 6, 3, 6, 3, tone = 1),
            item("weather", 6, 6, 6, 2),
        ),
        "天気を中心に" to listOf(
            item("weather", 0, 0, 5, 4, "detail", tone = 2),
            item("clock", 5, 0, 7, 3, tone = CLEAR),
            item("date", 5, 3, 7, 1, tone = CLEAR),
            item("hourly", 0, 4, 7, 2, "table"),
            item("rain", 0, 6, 7, 2, "bars", tone = 2),
            item("weekly", 7, 4, 5, 4),
        ),
    )
}
