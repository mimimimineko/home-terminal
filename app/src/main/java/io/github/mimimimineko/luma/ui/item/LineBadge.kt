package io.github.mimimimineko.luma.ui.item

import io.github.mimimimineko.luma.data.SignFace
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.mimimimineko.luma.data.LineShape
import io.github.mimimimineko.luma.data.SignImages
import io.github.mimimimineko.luma.data.SignInk
import io.github.mimimimineko.luma.data.SignLook
import io.github.mimimimineko.luma.data.TrainLine
import io.github.mimimimineko.luma.data.argb
import io.github.mimimimineko.luma.data.sign
import io.github.mimimimineko.luma.ui.theme.Fonts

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
    plain: Color = Color.Gray, onColor: Boolean = false, outline: Color? = null,
) = Box(modifier.size(height * BADGE_WIDTH, height), Alignment.Center) {
    val picture = rememberPicture(line.image)
    when {
        picture != null -> Image(picture, null, Modifier.size(height * BADGE_WIDTH, height))
        line.sign.isNotEmpty() -> DrawnBadge(line.sign, line.argb?.let { Color(it) } ?: plain, SignLook.of(line.operator, chosen), height, onColor, outline)
    }
}

/** 駅番号の札。会社ごとの形の中に、上に路線の記号、下に数字を太い字で置く。[code] は「JK18」や「A-09」。 */
@Composable
internal fun StationMark(code: String, line: TrainLine, chosen: LineShape?, height: Dp, plain: Color = Color.Gray, outline: Color? = null) {
    val (letters, digits) = Regex("([A-Za-z]+)-?(\\d+)").matchEntire(code)?.destructured ?: return
    val look = SignLook.of(line.operator, chosen).station
    val color = line.argb?.let { Color(it) } ?: plain
    Shaped(look, color, height, onColor = false, outline) { ink ->
        // 輪や角の丸い形では、上の字がふちに当たらないよう少し小さくする。
        val large = look.shape == LineShape.FRAME || look.shape == LineShape.ROUND && look.corner < 0.3f
        val room = 1f - (if (look.shape == LineShape.DOUBLE) look.edge + 0.04f else if (look.shape == LineShape.PLATE) 0.03f else look.edge) * 2
        val top = height * room * if (large) 0.34f else 0.3f
        val bottom = height * room * if (large) 0.41f else 0.36f
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(height * 0.055f)) {
            Letters(letters.uppercase(), ink, top, look.face, tight = true)
            Letters(digits, ink, bottom, look.face, tight = true)
        }
    }
}

@Composable
private fun DrawnBadge(text: String, color: Color, look: SignLook, height: Dp, onColor: Boolean, outline: Color?) {
    if (look.shape == LineShape.TRAIN) return TrainFront(text, color, look, height, onColor, outline)
    val cap = look.cap * if (text.length == 1 && look.cap < 0.44f) 1.16f else 1f
    Shaped(look, color, height, onColor, outline) { ink -> Letters(text, ink, height * cap, look.face) }
}

/** 札の形。[content] には、中に置く文字の色を渡す。 */
@Composable
private fun Shaped(look: SignLook, color: Color, height: Dp, onColor: Boolean, outline: Color?, content: @Composable (Color) -> Unit) {
    if (look.shape == LineShape.DOUBLE) return DoubleRing(look.outer?.let { Color(it) } ?: color, look.inner?.let { Color(it) } ?: color, look.edge, height, onColor, content)
    val plate = look.shape == LineShape.PLATE
    val ring = look.shape == LineShape.RING
    val shape = if (ring) CircleShape else RoundedCornerShape(height * look.corner)
    // 路線カラーの地の上では、塗りつぶしの札は色を逆にする。枠と輪は中が白いので、そのままで見える。
    val fill = if (!plate) Color.White else if (onColor) inkOn(color) else color
    val ink = when {
        plate && onColor -> color
        plate -> if (look.ink == SignInk.LIGHT && contrast(Color.White, color) >= LEAST) Color.White else inkOn(color)
        look.ink == SignInk.NAVY -> Color(0xFF011A68)
        look.ink == SignInk.LINE -> readable(color, fill)
        else -> dark
    }
    // 枠は、路線カラーの地に白い中身を重ねて描く。線として描くと、外側に白がにじむ。
    val inner = if (ring) CircleShape else if (look.shape == LineShape.ROUND) RoundedCornerShape(height * (look.corner - look.edge).coerceAtLeast(0f)) else RectangleShape
    val edge = if (!plate) Modifier.padding(height * look.edge).background(fill, inner) else if (outline != null && !onColor) Modifier.border(height * 0.05f, outline, shape) else Modifier
    Box(Modifier.size(height).background(if (plate) fill else color, shape).then(edge).padding(horizontal = height * 0.045f), Alignment.Center) { content(ink) }
}

/**
 * 札の中の文字。小さな札や離れた所でも読めるよう、テーマの書体によらず太い書体で書く。幅に入りきらなければ縮める。
 * [cap] は文字の高さ。書体はどれも、文字の高さが字の大きさの 0.7 倍で、上下のまん中に来るように作ってある。
 */
@Composable
private fun Letters(text: String, ink: Color, cap: Dp, face: SignFace, tight: Boolean = false) {
    val size = (cap / 0.7f).text()
    BasicText(
        // 字の上下の余白のせいで小さくならないよう、高さではなく幅に合わせる。
        text, (if (tight) Modifier.height(cap) else Modifier).wrapContentHeight(unbounded = true), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
        autoSize = remember(size) { SteadySize(size * 0.4f, size, 20, 0f) },
        style = TextStyle(
            ink, size, FontWeight.Bold, fontFamily = Fonts.sign(face), textAlign = TextAlign.Center, lineHeight = 0.84.em,
            platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        ),
    )
}

/** 外側の輪、白いすきま、塗りつぶした丸に白い文字。[onColor] では、輪が地に沈まないよう白くふちどる。 */
@Composable
private fun DoubleRing(outer: Color, inner: Color, edge: Float, height: Dp, onColor: Boolean, content: @Composable (Color) -> Unit) = Box(
    Modifier.size(height).background(if (onColor) Color.White else outer, CircleShape).padding(if (onColor) height * 0.03f else 0.dp).background(outer, CircleShape)
        .padding(height * edge).background(Color.White, CircleShape).padding(height * 0.04f).background(inner, CircleShape).padding(horizontal = height * 0.045f),
    Alignment.Center,
) { content(if (contrast(Color.White, inner) >= LEAST) Color.White else inkOn(inner)) }

/** 正面から見た電車。窓に路線記号が入る。形は自分で決めたもので、鉄道会社の図柄の写しではない。 */
@Composable
private fun TrainFront(text: String, color: Color, look: SignLook, height: Dp, onColor: Boolean, outline: Color?) {
    val body = if (onColor) inkOn(color) else color
    val window = if (onColor && body != Color.White) color else Color.White
    Box(
        Modifier.size(height * BADGE_WIDTH, height).drawBehind {
            val h = size.height
            fun DrawScope.shape(grow: Float, paint: Color) {
                // 足もとの線路は、下へ広がる2本の線。
                for (side in listOf(-1f, 1f)) drawLine(paint, Offset(center.x + side * h * 0.24f, h * 0.82f), Offset(center.x + side * h * 0.42f, h * (0.955f)), h * 0.075f + grow * 2, StrokeCap.Round)
                drawRoundRect(paint, Offset(center.x - h * 0.47f - grow, h * 0.02f - grow), Size(h * 0.94f + grow * 2, h * 0.83f + grow * 2), CornerRadius(h * 0.17f + grow))
            }
            if (outline != null && !onColor) shape(h * 0.03f, outline)
            shape(0f, body)
            drawRoundRect(window, Offset(center.x - h * 0.4f, h * 0.09f), Size(h * 0.8f, h * 0.54f), CornerRadius(h * 0.1f))
            for (side in listOf(-1f, 1f)) drawCircle(window, h * 0.055f, Offset(center.x + side * h * 0.3f, h * 0.74f))
        },
        Alignment.TopCenter,
    ) {
        Box(Modifier.padding(top = height * 0.09f).size(height * 0.76f, height * 0.54f), Alignment.Center) { Letters(text, if (window == Color.White) dark else body, height * look.cap, look.face) }
    }
}

private val dark = Color(0xFF111111)

@Composable
private fun rememberPicture(name: String): ImageBitmap? {
    if (name.isEmpty()) return null
    val context = LocalContext.current.applicationContext
    val picture by produceState<ImageBitmap?>(null, name) { value = SignImages(context).read(name)?.asImageBitmap() }
    return picture
}

/** 塗りつぶしの地に白い文字を置いてよい濃さの比。これより薄い黄色などでは、黒い文字にする。 */
private const val LEAST = 2.2f
