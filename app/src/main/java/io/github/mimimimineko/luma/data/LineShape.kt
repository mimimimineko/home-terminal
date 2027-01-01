package io.github.mimimimineko.luma.data

import kotlinx.serialization.Serializable

/** 路線記号の札の形。どれも自分で描く簡単な図形で、鉄道会社の図柄の写しではない。 */
@Serializable
enum class LineShape(val label: String) { PLATE("塗りつぶし"), FRAME("四角い枠"), RING("輪"), DOUBLE("二重の輪"), TRAIN("電車の形") }

/** 札の文字の色。 */
enum class SignInk { DARK, NAVY, LIGHT, LINE }

/**
 * 札の見た目。[edge] は枠の太さで、札の高さに対する割合。
 * [outer] と [inner] は、路線カラーとは別に決まっている二重の輪の色（外側と、中の丸）。
 */
data class SignLook(val shape: LineShape, val ink: SignInk, val edge: Float = 0f, val outer: Long? = null, val inner: Long? = null) {
    companion object {
        private val companies = mapOf(
            TrainOperator.JR_EAST to SignLook(LineShape.FRAME, SignInk.DARK, 0.1f),
            TrainOperator.TOKYU to SignLook(LineShape.PLATE, SignInk.LIGHT),
            TrainOperator.KEIKYU to SignLook(LineShape.RING, SignInk.NAVY, 0.11f),
            TrainOperator.KEIO to SignLook(LineShape.RING, SignInk.LINE, 0.06f),
            // 西武の記号は電車の絵。図柄は写さず、似た趣の電車を自分で描く。
            TrainOperator.SEIBU to SignLook(LineShape.TRAIN, SignInk.DARK),
            // 東京メトロは、路線記号を再現するときは渡されたデータを使うように求めている。輪にするのは本人の希望。
            TrainOperator.TOKYO_METRO to SignLook(LineShape.RING, SignInk.DARK, 0.17f),
            TrainOperator.TWR to SignLook(LineShape.DOUBLE, SignInk.LIGHT, 0.11f, outer = 0xFF89C5CB, inner = 0xFF38267D),
        )

        /** [chosen] は本人が選んだ形。なければ会社ごとの形、それもなければ塗りつぶし。 */
        fun of(operator: String, chosen: LineShape? = null): SignLook {
            val own = TrainOperator.of(operator)?.let { companies[it] } ?: SignLook(LineShape.PLATE, SignInk.LIGHT)
            return when (chosen) {
                null, own.shape -> own
                LineShape.PLATE -> SignLook(chosen, SignInk.LIGHT)
                LineShape.FRAME -> SignLook(chosen, SignInk.DARK, 0.1f)
                LineShape.RING -> SignLook(chosen, SignInk.DARK, 0.17f)
                LineShape.DOUBLE -> SignLook(chosen, SignInk.LIGHT, 0.11f)
                LineShape.TRAIN -> SignLook(chosen, SignInk.DARK)
            }
        }
    }
}
