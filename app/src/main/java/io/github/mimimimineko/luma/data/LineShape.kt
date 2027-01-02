package io.github.mimimimineko.luma.data

import kotlinx.serialization.Serializable

/** 路線記号の札の形。どれも自分で描く簡単な図形で、鉄道会社の図柄の写しではない。 */
@Serializable
enum class LineShape(val label: String) { PLATE("塗りつぶし"), FRAME("四角い枠"), ROUND("角の丸い枠"), RING("輪"), DOUBLE("二重の輪"), TRAIN("電車の形") }

/** 札の文字の色。 */
enum class SignInk { DARK, NAVY, LIGHT, LINE }

/** 札の書体。会社の標識に使われている書体に形が近く、アプリに入れて配ってよいもの。 */
enum class SignFace { HIND, MUKTA, SPARTAN, JOST, PLAY, ROBOTO, MAVEN, BARLOW }

/**
 * 札の見た目。[edge] は枠の太さ、[cap] は文字の高さ、[corner] は角の丸みで、どれも札の高さに対する割合。
 * [outer] と [inner] は、路線カラーとは別に決まっている二重の輪の色（外側と、中の丸）。
 */
data class SignLook(
    val shape: LineShape, val ink: SignInk, val edge: Float = 0f, val face: SignFace = SignFace.HIND, val cap: Float = 0.42f, val corner: Float = 0.2f,
    val outer: Long? = null, val inner: Long? = null,
) {
    /** 駅番号の札での形。西武の駅番号は、電車ではなく枠に入れる。 */
    val station: SignLook get() = if (shape == LineShape.TRAIN) copy(shape = LineShape.ROUND, edge = 0.09f, corner = 0.26f) else this

    companion object {
        private val tokyo = SignLook(LineShape.RING, SignInk.DARK, 0.16f, SignFace.SPARTAN, 0.38f)
        private val ring = SignLook(LineShape.RING, SignInk.LINE, 0.1f, SignFace.HIND, 0.34f)
        private val companies = mapOf(
            "JR-East" to SignLook(LineShape.FRAME, SignInk.DARK, 0.1f, SignFace.HIND, 0.45f, 0.12f),
            "Tokyu" to SignLook(LineShape.PLATE, SignInk.LIGHT, 0f, SignFace.MUKTA, 0.42f),
            "Keikyu" to SignLook(LineShape.RING, SignInk.NAVY, 0.11f, SignFace.JOST, 0.36f),
            "Keio" to SignLook(LineShape.RING, SignInk.LINE, 0.07f, SignFace.PLAY, 0.4f),
            // 西武の記号は電車の絵。図柄は写さず、似た趣の電車を自分で描く。
            "Seibu" to SignLook(LineShape.TRAIN, SignInk.DARK, 0f, SignFace.ROBOTO, 0.38f),
            // 東京メトロは、路線記号を再現するときは渡されたデータを使うように求めている。輪にするのは本人の希望。
            "TokyoMetro" to tokyo,
            "Toei" to tokyo,
            "TWR" to SignLook(LineShape.DOUBLE, SignInk.LIGHT, 0.11f, SignFace.BARLOW, 0.44f, outer = 0xFF89C5CB, inner = 0xFF38267D),
            "Odakyu" to SignLook(LineShape.ROUND, SignInk.LINE, 0.1f, SignFace.MAVEN, 0.34f, 0.36f),
            "Tobu" to SignLook(LineShape.ROUND, SignInk.DARK, 0.11f, SignFace.HIND, 0.4f, 0.22f),
            "YokohamaMunicipal" to SignLook(LineShape.PLATE, SignInk.LIGHT, 0f, SignFace.MUKTA, 0.5f),
            "Minatomirai" to SignLook(LineShape.PLATE, SignInk.LIGHT, 0f, SignFace.MUKTA, 0.42f),
            "Keisei" to ring, "Hokuso" to ring, "Shibayama" to ring, "SaitamaRailway" to ring, "ToyoRapid" to ring, "Sotetsu" to ring,
        )

        /** [chosen] は本人が選んだ形。なければ会社ごとの形、それもなければ塗りつぶし。書体は、形を変えても会社のもの。 */
        fun of(operator: String, chosen: LineShape? = null): SignLook {
            val own = companies[operator] ?: SignLook(LineShape.PLATE, SignInk.LIGHT)
            return when (chosen) {
                null, own.shape -> own
                LineShape.PLATE -> SignLook(chosen, SignInk.LIGHT, 0f, own.face)
                LineShape.FRAME -> SignLook(chosen, SignInk.DARK, 0.1f, own.face, 0.45f, 0.12f)
                LineShape.ROUND -> SignLook(chosen, SignInk.DARK, 0.1f, own.face, 0.38f, 0.3f)
                LineShape.RING -> SignLook(chosen, SignInk.DARK, 0.16f, own.face, 0.36f)
                LineShape.DOUBLE -> SignLook(chosen, SignInk.LIGHT, 0.11f, own.face, 0.38f)
                LineShape.TRAIN -> SignLook(chosen, SignInk.DARK, 0f, own.face, 0.38f)
            }
        }
    }
}
