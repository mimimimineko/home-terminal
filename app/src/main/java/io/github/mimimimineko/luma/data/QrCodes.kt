package io.github.mimimimineko.luma.data

import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import io.github.mimimimineko.luma.model.GuestWifi
import io.github.mimimimineko.luma.model.WifiLock

/** QRコードの白黒のマス。まわりの余白は含まない。 */
class QrCode(val size: Int, private val black: BooleanArray) {
    fun isBlack(x: Int, y: Int) = black[y * size + x]

    companion object {
        /** 読み取りに必要な、まわりの余白のマスの数。 */
        const val MARGIN = 4

        /** 長すぎて1つに入らないときは null。 */
        fun of(text: String): QrCode? {
            // 文字コードの印は、いらないときに付けると読めない機械がある。
            val hints = if (text.all { it.code < 128 }) emptyMap() else mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
            // 汚れや映り込みに強いほうから試し、入らなければ弱いほうにする。
            for (level in listOf(ErrorCorrectionLevel.M, ErrorCorrectionLevel.L)) {
                val matrix = try {
                    Encoder.encode(text, level, hints).matrix
                } catch (e: WriterException) {
                    continue
                }
                return QrCode(matrix.width, BooleanArray(matrix.width * matrix.height) { matrix.get(it % matrix.width, it / matrix.width).toInt() == 1 })
            }
            return null
        }
    }
}

/** スマホのカメラで読むとWi-Fiにつながる文字列。名前かパスワードが足りなければ null。 */
fun GuestWifi.code(password: String): String? {
    if (name.isBlank() || lock != WifiLock.OPEN && password.isEmpty()) return null
    return buildString {
        append("WIFI:T:${lock.code};S:${escaped(name)};")
        if (lock != WifiLock.OPEN) append("P:${escaped(password)};")
        if (hidden) append("H:true;")
        append(";")
    }
}

private fun escaped(text: String) = text.replace(Regex("""[\\;,:"]""")) { "\\" + it.value }
