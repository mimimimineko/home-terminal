package io.github.mimimimineko.luma.data

import kotlinx.serialization.Serializable

/** 路線記号の札の形。どれも自分で描く簡単な図形で、鉄道会社の図柄の写しではない。 */
@Serializable
enum class LineShape(val label: String) { PLATE("塗りつぶし"), FRAME("四角い枠"), RING("輪") }

/** 札の文字の色。 */
enum class SignInk { DARK, NAVY, LIGHT, LINE }

/** 札の見た目。[edge] は枠の太さで、札の高さに対する割合。 */
data class SignLook(val shape: LineShape, val ink: SignInk, val edge: Float = 0f) {
    companion object {
        private val companies = mapOf(
            TrainOperator.JR_EAST to SignLook(LineShape.FRAME, SignInk.DARK, 0.1f),
            TrainOperator.TOKYU to SignLook(LineShape.PLATE, SignInk.LIGHT),
            TrainOperator.KEIKYU to SignLook(LineShape.RING, SignInk.NAVY, 0.11f),
            TrainOperator.KEIO to SignLook(LineShape.RING, SignInk.LINE, 0.06f),
            // 西武の記号は電車の絵になっている。絵は写さず、枠と文字だけにする。
            TrainOperator.SEIBU to SignLook(LineShape.FRAME, SignInk.DARK, 0.1f),
            // 東京メトロは、路線記号を再現するときは渡されたデータを使うように求めているので、似せない。
            // 都営は東京メトロと見た目がそろっているので、同じ扱いにする。
        )

        /** [chosen] は本人が選んだ形。なければ会社ごとの形、それもなければ塗りつぶし。 */
        fun of(operator: String, chosen: LineShape? = null): SignLook {
            val own = TrainOperator.of(operator)?.let { companies[it] } ?: SignLook(LineShape.PLATE, SignInk.LIGHT)
            return when (chosen) {
                null, own.shape -> own
                LineShape.PLATE -> SignLook(chosen, SignInk.LIGHT)
                LineShape.FRAME -> SignLook(chosen, SignInk.DARK, 0.1f)
                LineShape.RING -> SignLook(chosen, SignInk.DARK, 0.18f)
            }
        }
    }
}
