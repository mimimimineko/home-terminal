package io.github.mimimimineko.luma.ui.morning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.RainWords
import io.github.mimimimineko.luma.link.Morning
import io.github.mimimimineko.luma.link.StateReply
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.text
import io.github.mimimimineko.luma.ui.item.trainWords
import io.github.mimimimineko.luma.ui.theme.Fonts
import java.time.Instant
import kotlin.math.roundToInt

private val cream = Color(0xFFFFF3E8)
private val brown = Color(0xFF5A2A08)
private val shade = Shadow(Color(0xB3000000), Offset(0f, 2f), 14f)

/** 朝の画面。鳴る前の朝焼け、鳴っているとき、止めたあとのあいさつ。 */
@Composable
fun MorningScreen(morning: Morning, data: BoardData, onPress: (String) -> Unit, onHush: () -> Unit, onClose: () -> Unit, moving: Boolean = true) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // 朝焼けから鳴動、あいさつへ移っても、同じ景色なら動きを途切れさせない。
        key(morning.scene) { SceneView(Scene.of(morning.scene), Modifier.fillMaxSize(), moving) }
        val dark = if (morning is Morning.Dawn) 0.92f * (1 - morning.progress) * (1 - morning.progress) + 0.12f else 0.18f
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dark)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val unit = minOf(maxWidth / 100, maxHeight / 62).let { if (maxHeight > maxWidth) maxWidth / 58 else it }
            val wide = maxWidth > maxHeight
            when (morning) {
                is Morning.Dawn -> Closing(onClose) { DawnWords(morning, data, unit) }
                is Morning.Greeting -> Closing(onClose) { GreetingWords(data, unit) }
                is Morning.Ringing ->
                    if (wide) Row(Modifier.fillMaxSize().padding(unit * 4), Arrangement.spacedBy(unit * 4), Alignment.CenterVertically) {
                        Column(Modifier.weight(1.1f), horizontalAlignment = Alignment.CenterHorizontally) { RingWords(morning, data, unit) }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Buttons(morning, unit, onPress, onHush) }
                    } else Column(Modifier.fillMaxSize().padding(unit * 3), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.weight(0.6f))
                        RingWords(morning, data, unit)
                        Spacer(Modifier.weight(1f))
                        Buttons(morning, unit, onPress, onHush)
                        Spacer(Modifier.height(unit * 3))
                    }
            }
        }
    }
}

@Composable
private fun Say(text: String, size: Dp, family: FontFamily = Fonts.kaku, weight: FontWeight = FontWeight.Bold, color: Color = cream, shadow: Shadow? = shade) =
    Text(text, color = color, textAlign = TextAlign.Center, style = TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.text(), lineHeight = (size * 1.2f).text(), shadow = shadow, fontFeatureSettings = "tnum"))

/** 画面のどこを触っても閉じる。 */
@Composable
private fun Closing(onClose: () -> Unit, content: @Composable () -> Unit) = Column(
    Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "閉じる", onClick = onClose),
    Arrangement.Center, Alignment.CenterHorizontally,
) { content() }

@Composable
private fun Clock(data: BoardData, size: Dp) = Say("%d:%02d".format(data.now.hour, data.now.minute), size, Fonts.barlow, FontWeight.SemiBold)

@Composable
private fun DawnWords(dawn: Morning.Dawn, data: BoardData, unit: Dp) {
    Clock(data, unit * 20)
    Say("${data.clockTime(Instant.ofEpochMilli(dawn.next.at))} に鳴ります", unit * 3.2f)
    if (dawn.next.early > 0) Say("${dawn.next.early}分早めています", unit * 2.4f)
}

@Composable
private fun RingWords(r: Morning.Ringing, data: BoardData, unit: Dp) {
    Clock(data, unit * 19)
    if (r.ring.label.isNotBlank()) Say(r.ring.label, unit * 4)
    weatherLine(data)?.let { Say(it.replace("　最高", "\n最高"), unit * 2.8f) }
    if (r.ring.test) Say("テスト中", unit * 2.6f)
}

@Composable
private fun Buttons(r: Morning.Ringing, unit: Dp, onPress: (String) -> Unit, onHush: () -> Unit) {
    val ring = r.ring
    val m = Modifier.widthIn(max = unit * 50).fillMaxWidth()
    when {
        !r.reachable -> Say("スマホからの知らせが\n途切れています。\n止めるときはスマホで", unit * 3)
        r.pressed -> Say("スマホに伝えています", unit * 3.4f)
        else -> {
            ring.snooze?.let { Wide("あと${it}分", "スヌーズ", m.height(unit * 15), unit, solid = true) { onPress(StateReply.SNOOZE) } }
            if (ring.snooze != null) Spacer(Modifier.height(unit * 2.4f))
            if (ring.canStop) Wide("止める", null, m.height(unit * if (ring.snooze == null) 15 else 10), unit, solid = ring.snooze == null) { onPress(StateReply.STOP) }
            else Say("止めるときはスマホで", unit * 3)
        }
    }
    Spacer(Modifier.height(unit * 2))
    if (r.hushed) Say("Lumaの音は止めました", unit * 2.4f)
    else Box(Modifier.clip(RoundedCornerShape(unit * 3)).clickable(role = Role.Button, onClick = onHush).padding(horizontal = unit * 3, vertical = unit * 1.6f)) {
        Say("Lumaの音だけ止める", unit * 2.4f)
    }
}

@Composable
private fun Wide(title: String, note: String?, modifier: Modifier, unit: Dp, solid: Boolean, onClick: () -> Unit) {
    val ink = if (solid) brown else cream
    Column(
        modifier.clip(RoundedCornerShape(unit * 4)).background(if (solid) cream else Color(0x73000000)).clickable(role = Role.Button, onClick = onClick),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Say(title, unit * if (note != null) 5 else 4, color = ink, shadow = null)
        if (note != null) Say(note, unit * 2.6f, color = ink, shadow = null)
    }
}

@Composable
private fun GreetingWords(data: BoardData, unit: Dp) {
    Say("おはようございます", unit * 6.5f)
    Clock(data, unit * 15)
    weatherLine(data)?.let { Say(it, unit * 3.2f) }
    data.weather.value?.takeIf { !data.weatherStale }?.let { Say(RainWords.of(it, data.now.toLocalDateTime()), unit * 3.2f) }
    // 朝いちばんに知りたいのは、乱れているかどうか。平常のときは1行にまとめる。
    val trains = data.trainWords()
    val trouble = trains.filter { it.trouble }
    if (trouble.isNotEmpty()) for (t in trouble.take(3)) Say("${t.line.name}　${t.headline}", unit * 3.2f, color = Color(0xFFFFD166))
    else if (trains.isNotEmpty() && trains.all { it.headline == "平常運転" }) Say(if (trains.size == 1) "${trains[0].line.name}　平常運転" else "電車は${trains.size}路線とも平常運転", unit * 3.2f)
}

private fun weatherLine(data: BoardData): String? {
    val w = data.weather.value?.takeIf { !data.weatherStale } ?: return null
    val day = w.day(data.now.toLocalDate())
    return listOfNotNull(w.sky.label, "${w.temperature.roundToInt()}°", day?.let { "最高${it.high.roundToInt()}° 最低${it.low.roundToInt()}°" }).joinToString("　")
}
