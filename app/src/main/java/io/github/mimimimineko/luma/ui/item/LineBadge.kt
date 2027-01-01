package io.github.mimimimineko.luma.ui.item

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import io.github.mimimimineko.luma.data.LineShape
import io.github.mimimimineko.luma.data.SignImages
import io.github.mimimimineko.luma.data.SignInk
import io.github.mimimimineko.luma.data.SignLook
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.argb
import io.github.mimimimineko.luma.data.sign

/** 札に出せるものがあるか。 */
internal val TrainLine.hasBadge get() = sign.isNotEmpty() || image.isNotEmpty()

/** 札の場所の幅。形が違っても、うしろの名前の始まりをそろえる。 */
internal const val BADGE_WIDTH = 1.16f

/**
 * 路線の札。本人の画像があればそれを、なければ会社ごとの形に路線記号を描く。
 * [plain] は路線カラーが分からないときの色、[onColor] は路線カラーの地の上に置くとき、[outline] は札が地に沈むときに付けるふち。
 */
@Composable
internal fun LineBadge(
    line: TrainLine, chosen: LineShape?, height: Dp, modifier: Modifier = Modifier,
    font: FontFamily? = null, plain: Color = Color.Gray, onColor: Boolean = false, outline: Color? = null,
) = Box(modifier.size(height * BADGE_WIDTH, height), Alignment.Center) {
    val picture = rememberPicture(line.image)
    when {
        picture != null -> Image(picture, null, Modifier.size(height * BADGE_WIDTH, height))
        line.sign.isNotEmpty() -> DrawnBadge(line.sign, line.argb?.let { Color(it) } ?: plain, SignLook.of(line.operator, chosen), height, font, onColor, outline)
    }
}

@Composable
private fun DrawnBadge(text: String, color: Color, look: SignLook, height: Dp, font: FontFamily?, onColor: Boolean, outline: Color?) {
    val plate = look.shape == LineShape.PLATE
    val shape = if (look.shape == LineShape.RING) CircleShape else RoundedCornerShape(height * if (plate) 0.24f else 0.1f)
    // 路線カラーの地の上では、塗りつぶしの札は色を逆にする。枠と輪は中が白いので、そのままで見える。
    val fill = if (!plate) Color.White else if (onColor) inkOn(color) else color
    val ink = when {
        plate && onColor -> color
        plate -> if (look.ink == SignInk.LIGHT && contrast(Color.White, color) >= LEAST) Color.White else inkOn(color)
        look.ink == SignInk.NAVY -> Color(0xFF011A68)
        look.ink == SignInk.LINE -> readable(color, fill)
        else -> Color(0xFF111111)
    }
    // 枠は、路線カラーの地に白い中身を重ねて描く。線として描くと、外側に白がにじむ。
    val inner = if (look.shape == LineShape.RING) CircleShape else RectangleShape
    val edge = if (!plate) Modifier.padding(height * look.edge).background(fill, inner) else if (outline != null && !onColor) Modifier.border(height * 0.05f, outline, shape) else Modifier
    val letters = height * when {
        look.shape == LineShape.RING -> (1f - look.edge * 2) * if (text.length == 1) 0.78f else 0.58f
        plate -> 0.66f
        else -> 0.62f
    }
    Box(Modifier.size(if (plate) height * BADGE_WIDTH else height, height).background(if (plate) fill else color, shape).then(edge).padding(horizontal = height * 0.04f), Alignment.Center) {
        val size = letters.text()
        BasicText(
            text, maxLines = 1, softWrap = false, autoSize = remember(size) { SteadySize(size * 0.4f, size, 20, 0f) },
            style = TextStyle(
                ink, size, FontWeight.Bold, fontFamily = font, textAlign = TextAlign.Center, lineHeight = 1.1.em,
                platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            ),
        )
    }
}

@Composable
private fun rememberPicture(name: String): ImageBitmap? {
    if (name.isEmpty()) return null
    val context = LocalContext.current.applicationContext
    val picture by produceState<ImageBitmap?>(null, name) { value = SignImages(context).read(name)?.asImageBitmap() }
    return picture
}

/** 塗りつぶしの地に白い文字を置いてよい濃さの比。これより薄い黄色などでは、黒い文字にする。 */
private const val LEAST = 2.2f
