package io.github.mimimimineko.luma.model

import io.github.mimimimineko.luma.data.StationOptions
import io.github.mimimimineko.luma.data.StationPick
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.TrainOptions

/** 画面のひな形。[screens] が2枚以上なら、順に切り替わる組。 */
class Template(val name: String, val note: String, val group: String, val screens: List<Screen>)

/** 1つの枠のひな形。[faces] が2つ以上なら、枠の中で順に入れ替わる。[group] は、中の項目の分類と同じ言葉。 */
class FrameTemplate(val group: String, val name: String, val note: String, val w: Int, val h: Int, val faces: List<Face>, val turnSeconds: Int = 20) {
    fun fill(item: Item) = item.withFaces(faces).copy(turnSeconds = turnSeconds)
}

object Templates {
    val all: List<Template> get() = ScreenTemplates.all

    val groups: List<String> = all.map { it.group }.distinct()

    val frames: List<FrameTemplate> get() = FrameTemplates.all

    /** 何番目かの印が付いた枠に、本人が使っている駅、路線、監視の値を入れる。足りない分は、ひな形のまま。同じものは2度入れない。 */
    fun fitted(screen: Screen, stations: List<StationPick>, lines: List<TrainLine>, metrics: List<String>): Screen {
        val picks = (stations + StationPick.SPARE).distinctBy { it.id }
        val own = (lines + TrainLine.SPARE).distinctBy { it.id }
        return screen.copy(
            items = screen.items.map { item ->
                val place = item.options[ScreenTemplates.PLACE]?.toIntOrNull() ?: return@map item
                val chosen = when (item.kind) {
                    "station" -> mapOf(StationOptions.STATION to StationOptions.write(picks[place]))
                    "train" -> mapOf(TrainOptions.LINES to TrainOptions.write(listOf(own[place])))
                    // 値が足りないときは、選んでいない枠と同じく、初めの値になる。
                    else -> mapOf("metric" to metrics.getOrNull(place).orEmpty())
                }
                item.copy(options = item.options - ScreenTemplates.PLACE + chosen)
            },
        )
    }
}
