package io.github.mimimimineko.luma.model

import kotlinx.serialization.Serializable

/** 画面に置いた1つの項目。座標は 12x8 マスの単位。 */
@Serializable
data class Item(
    val id: String,
    val kind: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val view: String = "",
    val tone: Int = TONE_PLAIN,
    val showWhen: ShowWhen = ShowWhen.ALWAYS,
    /** 種類ごとの設定。例: 好きな文字の text、監視のグラフの metric。 */
    val options: Map<String, String> = emptyMap(),
    /** 同じ枠の中で、[kind] のあとに順に見せる項目。空なら入れ替わらない。 */
    val more: List<Face> = emptyList(),
    val turnSeconds: Int = 30,
    val turnMotion: String = Screen.MOTION_AUTO,
) {
    /** この枠で順に見せるもの。1つ目は枠そのものの項目。 */
    val faces get() = listOf(Face(kind, view, options)) + more

    fun withFaces(faces: List<Face>) = showing(faces.first()).copy(more = faces.drop(1))

    fun showing(face: Face) = copy(kind = face.kind, view = face.view, options = face.options)

    val right get() = x + w
    val bottom get() = y + h
    fun overlaps(o: Item) = x < o.right && o.x < right && y < o.bottom && o.y < bottom

    companion object {
        const val TONE_PLAIN = 0
        const val TONE_CLEAR = 5
    }
}

/** 枠の中に見せる1つの項目。 */
@Serializable
data class Face(val kind: String, val view: String = "", val options: Map<String, String> = emptyMap())

@Serializable
enum class ShowWhen(val label: String) {
    ALWAYS("いつも"),
    NOTABLE("変化があるときだけ"),
}

@Serializable
data class Screen(
    val id: String,
    val items: List<Item>,
    val ground: Int = 0,
    /** 0 なら次の画面へ自動では進まない。 */
    val staySeconds: Int = 60,
    val motion: String = MOTION_AUTO,
) {
    companion object {
        const val MOTION_AUTO = "auto"
    }
}

/** 朝・昼・夜のような時間帯。startMinute から次の時間帯の開始まで使う。 */
@Serializable
data class Scene(
    val id: String,
    val label: String,
    val startMinute: Int,
    val screens: List<Screen>,
)

@Serializable
data class Board(
    val theme: String = "nature",
    val scenes: List<Scene> = Defaults.scenes,
) {
    fun sceneAt(minuteOfDay: Int): Scene {
        val sorted = scenes.sortedBy { it.startMinute }
        return sorted.lastOrNull { it.startMinute <= minuteOfDay } ?: sorted.last()
    }

    fun updateScreen(sceneId: String, screenId: String, change: (Screen) -> Screen): Board =
        updateScene(sceneId) { s -> s.copy(screens = s.screens.map { if (it.id == screenId) change(it) else it }) }

    fun updateScene(sceneId: String, change: (Scene) -> Scene): Board =
        copy(scenes = scenes.map { if (it.id == sceneId) change(it) else it })
}
