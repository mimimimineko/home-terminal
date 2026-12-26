package io.github.mimimimineko.luma.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.foundation.layout.Spacer
import io.github.mimimimineko.luma.data.TimeOfDay
import io.github.mimimimineko.luma.model.Item

object NatureTheme : LumaTheme {
    override val id = "nature"
    override val label = "自然の風景"

    override fun look(mood: Mood): Look {
        val scene = NatureScene.colors(mood)
        val sky = Color(scene.sky)
        val ink = Color(scene.ink)
        val tones = if (mood.timeOfDay == TimeOfDay.NIGHT) {
            listOf(
                Tone(Color(0xE00C1426), Color(0xFFF0E6C8)), Tone(Color(0xFFE8D9B0), Color(0xFF101A2E)), Tone(Color(0xFF23506A), Color(0xFFF0E6C8)),
                Tone(Color(0xFF2C5A46), Color(0xFFF0E6C8)), Tone(Color(0xFFC98A2E), Color(0xFF1A1003)), Tone(Color.Transparent, ink, ink),
            )
        } else {
            listOf(
                Tone(Color(0xE6FFFAEE), Color(0xFF1F4434)), Tone(Color(0xFF28543F), Color(0xFFFFF6E3)), Tone(Color(0xFF2B6478), Color.White),
                Tone(Color(0xFF3B7450), Color.White), Tone(Color(0xFFF6B548), Color(0xFF3A2405)), Tone(Color.Transparent, ink, ink),
            )
        }
        return Look(sky, tones, Fonts.maru, Fonts.maru, corner = 0.26f)
    }

    /** 透明を選んだ項目は、どこに置いても地を敷かない。景色に重なるところでは、文字を縁取って読めるようにする。 */
    override fun tone(look: Look, mood: Mood, item: Item, area: Rect): Tone {
        val chosen = super.tone(look, mood, item, area)
        if (item.tone != Item.TONE_CLEAR) return chosen
        val openSide = if (mood.clockOnRight) area.left >= 0.45f else area.right <= 0.6f
        return when {
            area.bottom <= 0.51f && openSide -> chosen
            mood.timeOfDay == TimeOfDay.NIGHT -> chosen.copy(halo = look.ground)
            area.center.y >= NatureScene.FOREGROUND -> Tone(Color.Transparent, cream, cream, halo = shade)
            else -> chosen.copy(halo = lerp(look.ground, Color.White, 0.6f))
        }
    }

    private val cream = Color(0xFFFFF6E3)
    private val shade = Color(0xFF1C3540)

    @Composable
    override fun Backdrop(look: Look, mood: Mood) {
        val key = NatureScene.Key.of(mood)
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                // 図形は数百あるので、条件が変わったときだけ1枚の絵にして使い回す。
                val image = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                CanvasDrawScope().draw(this, layoutDirection, Canvas(image), size) { drawShapes(NatureScene.shapes(key), key.mirrored) }
                onDrawBehind { drawImage(image) }
            },
        )
    }

    private fun DrawScope.drawShapes(shapes: List<Shape>, mirrored: Boolean) {
        val scale = maxOf(size.width / NatureScene.WIDTH, size.height / NatureScene.HEIGHT)
        // 縦長の画面では、見どころのある右寄りを残して切り取る。
        val left = (size.width - NatureScene.WIDTH * scale) * 0.72f
        val top = size.height - NatureScene.HEIGHT * scale
        withTransform({
            if (mirrored) scale(-1f, 1f, center)
            translate(left, top)
            scale(scale, scale, Offset.Zero)
        }) {
            val parser = PathParser()
            for (shape in shapes) {
                parser.clear()
                parser.parsePathString(shape.path)
                val path = parser.toPath()
                val color = Color(shape.color)
                if (shape.stroke > 0f) drawPath(path, color, shape.alpha, Stroke(shape.stroke)) else drawPath(path, color, shape.alpha)
            }
        }
    }
}
