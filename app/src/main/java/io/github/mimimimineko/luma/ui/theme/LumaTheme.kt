package io.github.mimimimineko.luma.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.mimimimineko.luma.R
import io.github.mimimimineko.luma.data.SignFace
import io.github.mimimimineko.luma.data.Sky
import io.github.mimimimineko.luma.data.TimeOfDay
import io.github.mimimimineko.luma.model.ArtworkPace
import io.github.mimimimineko.luma.model.Item
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

object Fonts {
    val barlow = FontFamily(Font(R.font.barlow_medium, FontWeight.Medium), Font(R.font.barlow_semibold, FontWeight.SemiBold))
    private val signs = mapOf(
        SignFace.HIND to R.font.sign_hind, SignFace.MUKTA to R.font.sign_mukta, SignFace.SPARTAN to R.font.sign_spartan, SignFace.JOST to R.font.sign_jost,
        SignFace.PLAY to R.font.sign_play, SignFace.ROBOTO to R.font.sign_roboto, SignFace.MAVEN to R.font.sign_maven, SignFace.BARLOW to R.font.sign_barlow,
    ).mapValues { (_, font) -> FontFamily(Font(font, FontWeight.Bold)) }

    /** 路線記号と駅番号の札の文字。tools/sign_fonts.py で作った、英大文字と数字だけの書体。 */
    fun sign(face: SignFace): FontFamily = signs.getValue(face)
    val kaku = FontFamily(Font(R.font.zen_kaku_medium, FontWeight.Medium), Font(R.font.zen_kaku_bold, FontWeight.Bold))
    val maru = FontFamily(Font(R.font.zen_maru_medium, FontWeight.Medium), Font(R.font.zen_maru_bold, FontWeight.Bold))
    val mincho = FontFamily(Font(R.font.zen_mincho_bold, FontWeight.Bold))
}

/**
 * 項目の地の色と文字色。fill が透明なら背景の上に直に置く。
 * [halo] は、絵の上に直に置いても読めるように文字や線を縁取る色。
 */
data class Tone(val fill: Color, val ink: Color, val muted: Color = ink.copy(alpha = 0.78f), val halo: Color? = null)

/** いまの条件でのテーマの見た目。 */
data class Look(
    val ground: Color,
    /** 標準、濃い色、青、緑、橙、背景と同じ。[Item.tone] の順。 */
    val tones: List<Tone>,
    val numbers: FontFamily,
    val words: FontFamily,
    /** マスの高さに対する角の丸み。 */
    val corner: Float,
    /** 2色だけで見せるテーマなら true。選ばれない限り、路線カラーなどの色を足さない。 */
    val mono: Boolean = false,
)

/** 見た目と絵柄を決める材料。絵柄は日付・季節・時間帯・天気で変わる。 */
data class Mood(
    val now: ZonedDateTime,
    val timeOfDay: TimeOfDay,
    val sky: Sky?,
    val ground: Int,
    /** 絵柄の番号。同じ番号なら同じ絵になる。 */
    val artwork: Int,
    /** 時計が右側にあるとき true。絵の見どころを左に寄せる。 */
    val clockOnRight: Boolean = false,
    /** 時計が横いっぱいにあるとき true。太陽や月が数字と紛れないよう淡くする。 */
    val clockIsWide: Boolean = false,
) {
    companion object {
        fun artwork(now: ZonedDateTime, pace: ArtworkPace, screen: Int): Int {
            val base = when (pace) {
                ArtworkPace.DAILY -> now.toLocalDate().toEpochDay()
                ArtworkPace.HOURLY -> ChronoUnit.HOURS.between(java.time.LocalDateTime.of(2020, 1, 1, 0, 0), now.toLocalDateTime())
                ArtworkPace.FIXED -> 0L
            }
            return Math.floorMod(base + screen * 7L, 1_000_000L).toInt()
        }
    }
}

/** テーマを足すときは、これを実装して [Themes.all] に並べる。 */
interface LumaTheme {
    val id: String
    val label: String

    /** 画面ごとの背景色を選べるなら、その名前と色。 */
    val grounds: List<Pair<String, Color>> get() = emptyList()

    fun look(mood: Mood): Look

    /** [area] は画面全体を 1x1 としたときの項目の場所。 */
    fun tone(look: Look, mood: Mood, item: Item, area: Rect): Tone = look.tones[item.tone.coerceIn(look.tones.indices)]

    @Composable
    fun Backdrop(look: Look, mood: Mood) = Unit
}

object Themes {
    val all: List<LumaTheme> = listOf(
        StandardTheme,
        PlainTheme("white", "白地に黒", paper = Color.White, ink = Color.Black),
        PlainTheme("black", "黒地に白", paper = Color.Black, ink = Color.White),
        NatureTheme,
    )

    fun of(id: String): LumaTheme = all.firstOrNull { it.id == id } ?: StandardTheme
}

object StandardTheme : LumaTheme {
    override val id = "standard"
    override val label = "標準"

    override val grounds = listOf(
        "淡い青" to Color(0xFFD3E2E6),
        "黄" to Color(0xFFF4DC7A),
        "緑" to Color(0xFFC9DDBE),
        "紫" to Color(0xFFD9D2EA),
        "白" to Color(0xFFF7F9F9),
        "黒" to Color(0xFF000000),
    )

    private const val BLACK = 5
    private val ink = Color(0xFF10262E)
    private val sand = Color(0xFFCDBB98)

    override fun look(mood: Mood): Look {
        val index = mood.ground.coerceIn(grounds.indices)
        val light = Color(0xFFFFFFFF)
        val tones = if (index == BLACK) {
            listOf(
                Tone(Color(0xFF1B1812), sand), Tone(sand, Color(0xFF14110B)), Tone(Color(0xFF14384F), Color(0xFFDCE8EC)),
                Tone(Color(0xFF1F402D), Color(0xFFDDEBDD)), Tone(Color(0xFF8A3D14), Color(0xFFFFEBDD)), Tone(Color.Transparent, sand),
            )
        } else {
            listOf(
                Tone(Color.White.copy(alpha = 0.62f), ink), Tone(ink, light), Tone(Color(0xFF1A659C), light),
                Tone(Color(0xFF2F6B45), light), Tone(Color(0xFFFF6B1F), Color(0xFF1F0A00)), Tone(Color.Transparent, ink),
            )
        }
        return Look(grounds[index].second, tones, Fonts.barlow, Fonts.kaku, corner = 0.08f)
    }
}

/** 地の色と文字の色の2色だけ。飽きないように、書体が日ごとに変わる。 */
class PlainTheme(override val id: String, override val label: String, private val paper: Color, private val ink: Color) : LumaTheme {
    override fun look(mood: Mood): Look {
        val (numbers, words) = faces[mood.artwork % faces.size]
        val tone = Tone(Color.Transparent, ink, muted = ink)
        return Look(paper, List(6) { tone }, numbers, words, corner = 0f, mono = true)
    }

    private companion object {
        val faces = listOf(Fonts.barlow to Fonts.kaku, Fonts.mincho to Fonts.mincho, Fonts.maru to Fonts.maru)
    }
}
