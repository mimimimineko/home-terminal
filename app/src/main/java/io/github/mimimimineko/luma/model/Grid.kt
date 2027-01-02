package io.github.mimimimineko.luma.model

/** マス目の上での配置の計算。描画には依存しない。 */
object Grid {
    const val COLS = 12
    const val ROWS = 8
    const val MIN_W = 2
    const val MIN_H = 1

    fun clamp(item: Item): Item {
        val w = item.w.coerceIn(MIN_W, COLS)
        val h = item.h.coerceIn(MIN_H, ROWS)
        return item.copy(w = w, h = h, x = item.x.coerceIn(0, COLS - w), y = item.y.coerceIn(0, ROWS - h))
    }

    /**
     * 端や角を引いて大きさを変える。[sideX] は -1 なら左の端、1 なら右の端、0 なら横は変えない。[sideY] は上下。
     * 引いた端だけが動き、反対側の端は動かない。
     */
    fun stretch(item: Item, sideX: Int, sideY: Int, dx: Int, dy: Int): Item {
        val left = if (sideX < 0) (item.x + dx).coerceIn(0, item.right - MIN_W) else item.x
        val right = if (sideX > 0) (item.right + dx).coerceIn(item.x + MIN_W, COLS) else item.right
        val top = if (sideY < 0) (item.y + dy).coerceIn(0, item.bottom - MIN_H) else item.y
        val bottom = if (sideY > 0) (item.bottom + dy).coerceIn(item.y + MIN_H, ROWS) else item.bottom
        return item.copy(x = left, y = top, w = right - left, h = bottom - top)
    }

    /**
     * [changed] を望みの位置に固定し、重なった項目をいちばん近い空きへよける。
     * 元の大きさで入らない項目は縮める。それでも入らなければ null。
     */
    fun put(items: List<Item>, changed: Item): List<Item>? {
        val fixed = clamp(changed)
        val others = items.filter { it.id != fixed.id }
        val placed = mutableListOf(fixed)
        placed += others.filter { !it.overlaps(fixed) }
        for (item in others.filter { it.overlaps(fixed) }) {
            placed += nearestSpace(placed, item) ?: return null
        }
        val byId = placed.associateBy { it.id }
        val order = if (items.any { it.id == fixed.id }) items else items + fixed
        return order.map { byId.getValue(it.id) }
    }

    /** 空いている場所に新しい項目を足す。場所がなければ null。 */
    fun add(items: List<Item>, item: Item): List<Item>? =
        nearestSpace(items, clamp(item))?.let { items + it }

    /** マス [x]、[y] を含む空きに、[item] をなるべく元の大きさで入れる。そのマスが埋まっていれば null。 */
    fun around(items: List<Item>, item: Item, x: Int, y: Int): Item? =
        nearestSpace(items, clamp(item.copy(x = x, y = y))) { x in it.x until it.right && y in it.y until it.bottom }

    private fun nearestSpace(placed: List<Item>, item: Item, allowed: (Item) -> Boolean = { true }): Item? {
        val sizes = buildList {
            for (w in item.w downTo MIN_W) for (h in item.h downTo MIN_H) add(w to h)
        }.sortedByDescending { (w, h) -> w * h }
        for ((w, h) in sizes) {
            var best: Item? = null
            var bestDistance = Int.MAX_VALUE
            for (y in 0..ROWS - h) for (x in 0..COLS - w) {
                val candidate = item.copy(x = x, y = y, w = w, h = h)
                if (!allowed(candidate) || placed.any { it.overlaps(candidate) }) continue
                val dx = x - item.x
                val dy = y - item.y
                val distance = dx * dx + dy * dy
                if (distance < bestDistance) {
                    best = candidate
                    bestDistance = distance
                }
            }
            if (best != null) return best
        }
        return null
    }

    /**
     * 縦長の画面向けの並べ直し。幅を半分か全幅にそろえて上から詰め、
     * [maxRows] を超えた分は次のページに送る。
     */
    fun reflow(items: List<Item>, maxRows: Int = PORTRAIT_ROWS): List<List<Item>> {
        val pages = mutableListOf<MutableList<Item>>()
        for (source in items.sortedWith(compareBy({ it.y }, { it.x }))) {
            val w = if (source.w < COLS / 3) PORTRAIT_COLS / 2 else PORTRAIT_COLS
            val h = source.h.coerceIn(2, 4)
            val last = pages.lastOrNull()
            val spot = last?.let { firstSpace(it, source, w, h, maxRows) }
            if (spot != null) last += spot else pages += mutableListOf(source.copy(x = 0, y = 0, w = w, h = h))
        }
        return pages
    }

    private fun firstSpace(placed: List<Item>, item: Item, w: Int, h: Int, maxRows: Int): Item? {
        for (y in 0..maxRows - h) for (x in 0..PORTRAIT_COLS - w step w) {
            val candidate = item.copy(x = x, y = y, w = w, h = h)
            if (placed.none { it.overlaps(candidate) }) return candidate
        }
        return null
    }

    const val PORTRAIT_COLS = 6
    const val PORTRAIT_ROWS = 12
}
