package io.github.mimimimineko.luma.ui.theme

import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.TimeOfDay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** SVG のパスで書いた1つの図形。stroke が 0 なら塗り。 */
data class Shape(val path: String, val color: Int, val alpha: Float = 1f, val stroke: Float = 0f)

enum class Season { SPRING, SUMMER, AUTUMN, WINTER }

enum class Air { CLEAR, CLOUDY, RAIN, SNOW }

/**
 * 図形で描く自然の風景。12か所 x 季節 x 時間帯 x 天気の組み合わせで絵が決まる。
 * 座標は 1280x800。文字を置く左上には、星や雨を描かない。
 */
object NatureScene {
    const val WIDTH = 1280f
    const val HEIGHT = 800f

    /** 画面の上からこの割合より下は、手前の丘だけになる。 */
    const val FOREGROUND = 0.74f

    enum class Spot(val label: String) {
        LAKE("山と湖"), BEACH("海辺"), LIGHTHOUSE("灯台の島"), FOREST("森"), TERRACES("棚田"), WINDMILL("花畑と風車"),
        BRIDGE("川と橋"), BAMBOO("竹林"), SHRINE("鳥居の丘"), DUNES("砂丘"), WATERFALL("滝"), BALLOONS("気球の谷"),
    }

    data class Key(val art: Int, val spot: Spot, val season: Season, val time: TimeOfDay, val air: Air, val mirrored: Boolean, val faintSun: Boolean) {
        companion object {
            fun of(mood: Mood) = Key(
                art = mood.artwork,
                spot = Spot.entries[Math.floorMod(mood.artwork * 5, Spot.entries.size)],
                season = seasonOf(mood.now.monthValue),
                time = mood.timeOfDay,
                air = airOf(mood.sky),
                mirrored = mood.clockOnRight,
                faintSun = mood.clockIsWide,
            )
        }
    }

    data class SkyColors(val sky: Int, val ink: Int)

    fun seasonOf(month: Int) = when (month) {
        in 3..5 -> Season.SPRING
        in 6..8 -> Season.SUMMER
        in 9..11 -> Season.AUTUMN
        else -> Season.WINTER
    }

    fun airOf(sky: Sky?) = when (sky) {
        null, Sky.SUNNY, Sky.PARTLY -> Air.CLEAR
        Sky.CLOUDY, Sky.FOG -> Air.CLOUDY
        Sky.RAIN, Sky.THUNDER -> Air.RAIN
        Sky.SNOW -> Air.SNOW
    }

    fun colors(mood: Mood) = colors(mood.timeOfDay, airOf(mood.sky))

    fun colors(time: TimeOfDay, air: Air): SkyColors {
        val night = time == TimeOfDay.NIGHT
        val clear = rgb(listOf("#FBE6D3", "#CBE5E1", "#F7BE94", "#1B2A4A")[time.ordinal])
        val sky = if (air == Air.CLEAR) clear else mix(clear, rgb(if (night) "#1A2233" else "#C3CDD0"), if (air == Air.CLOUDY) 0.35 else 0.6)
        return SkyColors(sky, rgb(listOf("#46301F", "#1F4434", "#4A1A26", "#F7EDCF")[time.ordinal]))
    }

    fun shapes(key: Key): List<Shape> = Painter(key).paint()

    internal fun rgb(hex: String): Int = (0xFF000000 or hex.removePrefix("#").toLong(16)).toInt()

    internal fun mix(a: Int, b: Int, t: Double): Int {
        fun channel(shift: Int): Int {
            val p = a shr shift and 0xFF
            val q = b shr shift and 0xFF
            return (p + (q - p) * t).roundToInt() shl shift
        }
        return 0xFF shl 24 or channel(16) or channel(8) or channel(0)
    }
}

/** 種が同じなら同じ並びになる乱数(mulberry32)。 */
private class Dice(seed: Int) {
    private var a = (seed * 2654435761L).toInt()

    fun next(): Double {
        a += 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return (t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0
    }

    fun next(size: Number) = next() * size.toDouble()
}

private class Painter(private val key: NatureScene.Key) {
    private val out = mutableListOf<Shape>()
    private val dice = Dice(key.art * 7 + 3)
    private val art = key.art
    private val night = key.time == TimeOfDay.NIGHT
    private val snowy = key.season == Season.WINTER
    private val wet = key.air == Air.RAIN || key.air == Air.SNOW
    private val sky = NatureScene.colors(key.time, key.air).sky

    private fun rgb(hex: String) = NatureScene.rgb(hex)
    private fun mix(a: Int, b: Int, t: Double) = NatureScene.mix(a, b, t)

    /** 時間帯と天気に合わせて色を寄せる。 */
    private fun lit(hex: String): Int {
        val base = rgb(hex)
        val timed = when (key.time) {
            TimeOfDay.NIGHT -> mix(base, rgb("#0F1B38"), 0.62)
            TimeOfDay.EVENING -> mix(base, rgb("#C9584A"), 0.22)
            TimeOfDay.MORNING -> mix(base, rgb("#FBD9C0"), 0.22)
            TimeOfDay.DAY -> base
        }
        if (key.air == Air.CLEAR) return timed
        return mix(timed, rgb(if (night) "#101A2E" else "#8FA0A8"), if (key.air == Air.CLOUDY) 0.12 else 0.22)
    }

    private fun <T> bySeason(spring: T, summer: T, autumn: T, winter: T) = when (key.season) {
        Season.SPRING -> spring
        Season.SUMMER -> summer
        Season.AUTUMN -> autumn
        Season.WINTER -> winter
    }

    private val hill = bySeason("#C3DB94" to "#A0C876", "#93C270" to "#70A855", "#E0B765" to "#CC9548", "#F6F9FB" to "#DFE9EF").lit()
    private val far = (if (snowy) "#C9D8E2" to "#AFC3D0" else "#A9C9C9" to "#8FB5B8").lit()
    private val water = ("#7DB8C4" to "#5E9FB0").lit()
    private val leaf = bySeason("#F3BCC4" to "#E79DAA", "#7FB262" to "#5F964A", "#E58A45" to "#C96F35", "#FFFFFF" to "#D5E2EA")
    private val bloom = bySeason(
        listOf("#FFFFFF", "#F2A7A0", "#F6B548"),
        listOf("#F6B548", "#FFFFFF", "#F07F5A"),
        listOf("#D9694A", "#F6B548", "#FFFFFF"),
        listOf("#FFFFFF", "#D5E2EA"),
    )

    private fun Pair<String, String>.lit() = lit(first) to lit(second)

    private fun raw(path: String, color: Int, alpha: Double = 1.0) {
        out += Shape(path, color, alpha.toFloat())
    }

    private fun fill(path: String, hex: String, alpha: Double = 1.0) = raw(path, lit(hex), alpha)

    fun paint(): List<Shape> {
        raw(rect(0, 0, 1280, 800), sky)
        sunOrMoon()
        val clouds = when (key.air) {
            Air.CLEAR -> 2
            Air.RAIN -> 5
            else -> 4
        }
        repeat(clouds) { i ->
            cloud(690 + (i * 137 + dice.next(70)) % 420, 90 + (i % 3) * 62 + dice.next(30), 0.45 + dice.next(0.45))
        }
        landscape()
        falling()
        val band = if (night) "#0E1A30" else bySeason("#2F5B45", "#28543F", "#5E3626", "#33506A")
        raw("M0 596Q320 ${540 + art % 4 * 8} 640 596T1280 ${570 + art % 3 * 10}V800H0Z", rgb(band))
        return out
    }

    private fun openSky(x: Double, y: Double) = x > 640 || y > 340

    private fun sunOrMoon() {
        val x = 880 + dice.next(230)
        val y = when (key.time) {
            TimeOfDay.DAY -> 170 + dice.next(50)
            TimeOfDay.NIGHT -> 160 + dice.next(50)
            else -> 330 + dice.next(40)
        }
        if (wet) return
        if (night) {
            repeat(46) {
                val sx = dice.next(1280)
                val sy = dice.next(400)
                if (openSky(sx, sy)) raw(circle(sx, sy, 1.5 + dice.next(2)), rgb("#F7EDCF"), 0.4 + dice.next(0.4))
            }
            raw(circle(x, y, 66), if (key.faintSun) mix(sky, rgb("#F7EDCF"), 0.2) else rgb("#F7EDCF"))
            if (art % 3 != 0) raw(circle(x + 26 + art % 3 * 10, y - 14, 58), sky)
        } else {
            val c = rgb(listOf("#F9C47A", "#F6B548", "#EE6B4D")[key.time.ordinal])
            raw(circle(x, y, 170), mix(sky, c, 0.14))
            raw(circle(x, y, 124), mix(sky, c, 0.32))
            raw(circle(x, y, 80), when {
                key.faintSun -> mix(sky, c, 0.42)
                key.air == Air.CLEAR -> c
                else -> mix(sky, c, 0.6)
            })
        }
    }

    private fun falling() {
        when (key.air) {
            Air.RAIN -> repeat(90) {
                val x = dice.next(1300)
                val y = dice.next(620)
                if (openSky(x, y)) out += Shape(line(x to y, x - 7 to y + 24), rgb(if (night) "#8FA6C9" else "#5E7F94"), 0.4f, 2.5f)
            }
            Air.SNOW -> repeat(110) {
                val x = dice.next(1280)
                val y = dice.next(620)
                if (openSky(x, y)) raw(circle(x, y, 2 + dice.next(4)), rgb("#FFFFFF"), 0.85)
            }
            else -> Unit
        }
    }

    private fun tree(x: Number, y: Number, s: Number) {
        val (cx, cy, k) = Triple(x.toDouble(), y.toDouble(), s.toDouble())
        fill(rect(cx - 4 * k, cy - 40 * k, 8 * k, 42 * k), "#7A5238")
        fill(circle(cx, cy - 62 * k, 30 * k), leaf.first)
        fill(rightHalf(cx, cy - 62 * k, 30 * k), leaf.second)
    }

    private fun facet(x: Double, y: Double, w: Double, h: Double, colors: Pair<String, String>) {
        fill(poly(x - w / 2 to y, x to y - h, x + w / 2 to y), colors.first)
        fill(poly(x to y, x to y - h, x + w / 2 to y), colors.second)
    }

    private fun fir(x: Number, y: Number, s: Number) {
        val (cx, cy, k) = Triple(x.toDouble(), y.toDouble(), s.toDouble())
        val colors = if (snowy) "#E9F1F5" to "#5F8C86" else "#3E7A5A" to "#2F6349"
        fill(rect(cx - 4 * k, cy - 14 * k, 8 * k, 16 * k), "#7A5238")
        facet(cx, cy - 12 * k, 64 * k, 56 * k, colors)
        facet(cx, cy - 42 * k, 50 * k, 48 * k, colors)
    }

    private fun mountain(x: Int, h: Int, w: Int, cap: Boolean = false) {
        val base = 560.0
        val top = base - h
        raw(poly(x - w / 2 to base, x to top, x + w / 2 to base), far.first)
        raw(poly(x to base, x to top, x + w / 2 to base), far.second)
        if (!cap && !snowy) return
        val k = 0.24
        val l = w / 2 * k
        fill(
            poly(
                x to top, x - l to base - h * (1 - k), x - l * 0.35 to base - h * (1 - k * 0.8), x to base - h * (1 - k * 1.15),
                x + l * 0.45 to base - h * (1 - k * 0.8), x + l to base - h * (1 - k),
            ),
            "#FFFFFF",
        )
    }

    private fun house(x: Number, y: Number, s: Number, roof: String = "#D9694A") {
        val (cx, cy, k) = Triple(x.toDouble(), y.toDouble(), s.toDouble())
        fill(rect(cx, cy - 80 * k, 120 * k, 80 * k), "#FFF6E3")
        fill(poly(cx - 15 * k to cy - 78 * k, cx + 60 * k to cy - 138 * k, cx + 135 * k to cy - 78 * k), if (snowy) "#FFFFFF" else roof)
        val glowing = night || key.time == TimeOfDay.EVENING
        raw(rect(cx + 18 * k, cy - 60 * k, 34 * k, 34 * k), if (glowing) rgb("#FFD36B") else lit("#F6B548"))
        fill(rect(cx + 74 * k, cy - 50 * k, 28 * k, 50 * k), "#8A4B38")
    }

    private fun cloud(x: Double, y: Double, s: Double) {
        val path = "M${n(x)} ${n(y)}h${n(190 * s)}a${n(32 * s)} ${n(32 * s)} 0 0 0 0 ${n(-64 * s)}h${n(-20 * s)}" +
            "a${n(50 * s)} ${n(50 * s)} 0 0 0 ${n(-98 * s)} ${n(-14 * s)}a${n(39 * s)} ${n(39 * s)} 0 0 0 ${n(-72 * s)} ${n(78 * s)}z"
        raw(path, rgb(if (night) "#3A4A6B" else if (wet) "#AEBBC1" else "#FFFFFF"), 0.9)
    }

    private fun ground(y1: Int, y2: Int) {
        raw(ellipse(240 + dice.next(120), y1 + 540, 640, 540), hill.first)
        raw(ellipse(1010 + dice.next(100), y2 + 620, 720, 620), hill.second)
    }

    private fun sea(y: Int) {
        raw(rect(0, y, 1280, 800 - y), water.first)
        raw(rect(0, y + 70, 1280, 800 - y), water.second)
        repeat(9) {
            raw(rect(60 + dice.next(1100), y + 16 + dice.next(110), 40 + dice.next(70), 5), mix(water.first, rgb("#FFFFFF"), 0.5))
        }
    }

    private fun flowers(x0: Int, x1: Int, y0: Int, y1: Int, count: Int) = repeat(count) { i ->
        fill(circle(x0 + dice.next(x1 - x0), y0 + dice.next(y1 - y0), 5 + dice.next(3)), bloom[i % bloom.size])
    }

    private fun landscape() = when (key.spot) {
        NatureScene.Spot.LAKE -> lake()
        NatureScene.Spot.BEACH -> beach()
        NatureScene.Spot.LIGHTHOUSE -> lighthouse()
        NatureScene.Spot.FOREST -> forest()
        NatureScene.Spot.TERRACES -> terraces()
        NatureScene.Spot.WINDMILL -> windmill()
        NatureScene.Spot.BRIDGE -> bridge()
        NatureScene.Spot.BAMBOO -> bamboo()
        NatureScene.Spot.SHRINE -> shrine()
        NatureScene.Spot.DUNES -> dunes()
        NatureScene.Spot.WATERFALL -> waterfall()
        NatureScene.Spot.BALLOONS -> balloons()
    }

    private fun lake() {
        mountain(180, 200, 460)
        mountain(470, 185, 420)
        mountain(800, 285, 560, cap = true)
        mountain(1140, 225, 480)
        ground(500, 485)
        raw(dome(680, 640, 220, 74), water.first)
        fir(70, 545, 1.3)
        fir(140, 525, 1.6)
        tree(400, 545, 1.1)
        house(1010, 510, 1)
        fir(1205, 512, 1.4)
    }

    private fun beach() {
        sea(470)
        fill(poly(880 to 452, 880 to 330, 970 to 452), "#FFFFFF")
        fill(poly(870 to 452, 870 to 352, 806 to 452), "#F2A7A0")
        fill(poly(800 to 462, 980 to 462, 950 to 492, 830 to 492), "#8A4B38")
        fill(ellipse(1120, 930, 760, 330), "#F2DDB0")
        if (snowy) {
            flowers(700, 1240, 620, 650, 8)
        } else {
            fill(rect(1096, 480, 8, 150), "#8A4B38")
            fill(dome(1100, 500, 110, 78), "#E2604A")
            fill(poly(1100 to 422, 1064 to 500, 1136 to 500), "#FFF6E3")
        }
        tree(120, 640, 1.2)
    }

    private fun lighthouse() {
        sea(460)
        raw(dome(1010, 580, 290, 130), hill.second)
        fill(poly(985 to 470, 1000 to 270, 1050 to 270, 1065 to 470), "#FFF6E3")
        fill(poly(990 to 410, 993 to 366, 1057 to 366, 1060 to 410), "#D9694A")
        fill(rect(992, 240, 66, 32), "#46607A")
        raw(rect(1004, 246, 42, 22), rgb("#FFD36B"))
        fill(dome(1025, 240, 40, 30), "#D9694A")
        if (night) raw(poly(1004 to 250, 640 to 330, 640 to 390, 1004 to 264), rgb("#FFD36B"), 0.22)
        house(850, 505, 0.6)
        tree(1180, 510, 0.8)
        raw(dome(200, 520, 170, 46), far.second)
    }

    private fun forest() {
        mountain(300, 170, 620)
        mountain(1000, 240, 700, cap = true)
        ground(470, 470)
        repeat(9) { fir(40 + it * 75 + dice.next(20), 520 + dice.next(14), 1 + dice.next(0.5)) }
        repeat(7) { fir(720 + it * 85 + dice.next(20), 540 + dice.next(20), 1.6 + dice.next(0.8)) }
        repeat(4) { tree(120 + it * 330 + dice.next(60), 640, 1.1 + dice.next(0.4)) }
    }

    private fun terraces() {
        mountain(250, 180, 560)
        mountain(900, 230, 640)
        ground(480, 440)
        val paddies = bySeason("#A9D3CF" to "#8FBF6B", "#7FB65C" to "#6AA24B", "#E9C25F" to "#D9A648", "#FFFFFF" to "#DCE8EE")
        repeat(5) { fill(ellipse(960 - it * 12, 700 + it * 8, 560 - it * 70, 215 - it * 34), if (it % 2 == 0) paddies.first else paddies.second) }
        house(1050, 478, 0.8, "#7A5238")
        tree(1210, 500, 1)
        fir(80, 530, 1.4)
        fir(150, 520, 1.1)
    }

    private fun windmill() {
        mountain(220, 150, 560)
        ground(490, 480)
        fill(poly(985 to 505, 1000 to 330, 1060 to 330, 1075 to 505), "#FFF6E3")
        fill(dome(1030, 332, 42, 34), "#D9694A")
        repeat(4) {
            val turn = (art % 90 * 17 % 90) * PI / 180 + it * PI / 2
            val c = cos(turn)
            val s = sin(turn)
            fill(
                poly(
                    1030 to 330, 1030 + c * 135 to 330 + s * 135,
                    1030 + c * 135 - s * 32 to 330 + s * 135 + c * 32, 1030 + c * 28 - s * 32 to 330 + s * 28 + c * 32,
                ),
                "#C98F6A",
            )
        }
        fill(circle(1030, 330, 10), "#8A4B38")
        repeat(4) { j -> repeat(26) { i -> fill(circle(20 + i * 50 + j % 2 * 25, 545 + j * 26, 8 + j), bloom[j % bloom.size]) } }
        tree(150, 520, 1.1)
    }

    private fun bridge() {
        mountain(200, 190, 560)
        mountain(1050, 230, 620)
        ground(480, 470)
        raw("M560 470C700 540 420 600 520 800H900C760 640 800 540 660 470Z", water.first)
        fill("M380 610A270 150 0 0 1 920 610L880 610A230 118 0 0 0 420 610Z", "#C9503F")
        fill("M380 596A270 150 0 0 1 920 596L914 582A266 150 0 0 0 386 582Z", "#8A3B30")
        tree(1010, 540, 1.3)
        tree(1120, 530, 1.6)
        tree(1220, 550, 1.2)
        tree(130, 545, 1.4)
        fir(250, 530, 1.1)
    }

    private fun bamboo() {
        mountain(300, 160, 640)
        ground(500, 510)
        repeat(11) { i ->
            val x = 720 + i * 50 + dice.next(18)
            val w = 13 + dice.next(9)
            val c = rgb(if (i % 2 == 1) "#6FA35B" else "#8CBB70")
            fill(rect(x, 0, w, 690), hex(if (snowy) mix(c, rgb("#DCE8EE"), 0.35) else c))
            var knot = 40 + dice.next(60)
            while (knot < 620) {
                fill(rect(x - 2, knot, w + 4, 5), "#4E7F45")
                knot += 96
            }
            if (i % 2 == 1) repeat(3) {
                val y = 60 + dice.next(420)
                fill(poly(x + w to y, x + w + 54 to y + 16, x + w + 8 to y + 18), "#5F964A")
            }
        }
        house(150, 550, 0.7, "#5B6B7A")
    }

    private fun shrine() {
        mountain(180, 190, 500)
        mountain(620, 150, 520)
        ground(500, 440)
        tree(790, 520, 1.3)
        tree(1200, 500, 1.5)
        fir(80, 540, 1.3)
        fir(700, 540, 1.1)
        val red = "#D2452F"
        fill(rect(925, 330, 20, 150), red)
        fill(rect(1075, 330, 20, 150), red)
        fill(rect(905, 362, 210, 14), red)
        fill("M880 300Q1010 328 1140 300L1132 330Q1010 346 888 330Z", red)
        fill("M880 292Q1010 320 1140 292L1140 303Q1010 331 880 303Z", "#3A2A2A")
        repeat(6) { fill(rect(980 - it * 9, 484 + it * 22, 60 + it * 18, 12), "#D9D2C4") }
        flowers(100, 600, 540, 600, 9)
    }

    private fun dunes() {
        val (light, shade) = if (snowy) "#EEF3F6" to "#D3DEE6" else "#F0D3A0" to "#DDB478"
        fill(poly(-40 to 640, 330 to 430, 760 to 640), light)
        fill(poly(330 to 430, 420 to 640, 760 to 640), shade)
        fill(poly(520 to 660, 980 to 360, 1400 to 660), light)
        fill(poly(980 to 360, 900 to 500, 1010 to 660, 1400 to 660), shade)
        fill("M0 600Q400 520 760 610T1280 580V800H0Z", light)
        raw(dome(240, 640, 110, 26), water.first)
        for ((x, s) in listOf(160 to 1.0, 330 to 0.8)) {
            fill(rect(x - 4 * s, 560, 8 * s, 70), "#7A5238")
            for ((u, v) in listOf(-52 to 16, -34 to -22, 34 to -22, 52 to 16)) {
                fill(poly(x to 562, x + u * s to 562 + v * s, x + u * 0.3 * s to 562 + v * 0.9 * s + 12), "#5F964A")
            }
        }
    }

    private fun waterfall() {
        val foam = if (night) 0.35 else 0.8
        mountain(220, 180, 560)
        fill(poly(690 to 800, 760 to 330, 930 to 300, 930 to 800), "#7F958F")
        fill(poly(1040 to 800, 1040 to 300, 1190 to 280, 1280 to 360, 1280 to 800), "#6E857F")
        raw(rect(925, 306, 120, 300), water.first)
        repeat(5) { raw(rect(934 + it * 23, 306 + dice.next(30), 7, 270 - dice.next(40)), rgb("#FFFFFF"), foam) }
        ground(490, 560)
        raw(ellipse(985, 606, 190, 34), water.second)
        repeat(4) { raw(circle(930 + it * 36, 598, 20), rgb("#FFFFFF"), foam) }
        fir(800, 330, 0.9)
        fir(870, 315, 1.1)
        tree(1150, 290, 0.9)
        tree(150, 540, 1.3)
        fir(260, 530, 1.2)
    }

    private fun balloons() {
        mountain(240, 160, 600)
        mountain(900, 200, 720)
        ground(500, 490)
        val colors = listOf("#E2604A" to "#FFF6E3", "#F6B548" to "#3E7A8C", "#7FA6C9" to "#FFFFFF", "#E79DAA" to "#FFF6E3")
        listOf(Triple(830, 190, 1.0), Triple(1090, 290, 0.8), Triple(985, 110, 0.5)).forEachIndexed { i, (bx, y, s) ->
            val x = bx + dice.next(40)
            val (skin, stripe) = colors[(art + i) % colors.size]
            val r = 74 * s
            fill(circle(x, y, r), skin)
            fill(ellipse(x, y, r * 0.42, r), stripe)
            fill(poly(x - r * 0.72 to y + r * 0.7, x + r * 0.72 to y + r * 0.7, x + r * 0.2 to y + r * 1.35, x - r * 0.2 to y + r * 1.35), skin)
            fill(rect(x - r * 0.2, y + r * 1.5, r * 0.4, r * 0.3), "#8A4B38")
        }
        house(1080, 520, 0.7)
        tree(960, 540, 1)
        tree(140, 540, 1.3)
        fir(240, 530, 1.1)
        flowers(300, 900, 570, 630, 12)
    }

    private fun hex(color: Int) = "#%06X".format(Locale.ROOT, color and 0xFFFFFF)

    private companion object {
        fun n(v: Number): String = "%.1f".format(Locale.ROOT, v.toDouble())
        fun points(p: Array<out Pair<Number, Number>>) = "M" + p.joinToString("L") { (x, y) -> "${n(x)} ${n(y)}" }
        fun poly(vararg p: Pair<Number, Number>) = points(p) + "Z"
        fun line(vararg p: Pair<Number, Number>) = points(p)

        fun rect(x: Number, y: Number, w: Number, h: Number): String {
            val right = x.toDouble() + w.toDouble()
            val bottom = y.toDouble() + h.toDouble()
            return poly(x to y, right to y, right to bottom, x to bottom)
        }

        fun ellipse(x: Number, y: Number, a: Number, b: Number): String {
            val left = n(x.toDouble() - a.toDouble())
            val right = n(x.toDouble() + a.toDouble())
            val arc = "A${n(a)} ${n(b)} 0 1 1"
            return "M$left ${n(y)}$arc $right ${n(y)}$arc $left ${n(y)}Z"
        }

        fun circle(x: Number, y: Number, r: Number) = ellipse(x, y, r, r)

        fun rightHalf(x: Number, y: Number, r: Number): String {
            val top = n(y.toDouble() - r.toDouble())
            val bottom = n(y.toDouble() + r.toDouble())
            return "M${n(x)} ${top}A${n(r)} ${n(r)} 0 0 1 ${n(x)} ${bottom}Z"
        }

        fun dome(x: Number, y: Number, a: Number, b: Number): String {
            val left = n(x.toDouble() - a.toDouble())
            val right = n(x.toDouble() + a.toDouble())
            return "M$left ${n(y)}A${n(a)} ${n(b)} 0 0 1 $right ${n(y)}Z"
        }
    }
}
