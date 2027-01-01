package io.github.mimimimineko.luma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.ui.item.Big
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemScope
import io.github.mimimimineko.luma.ui.item.Words
import io.github.mimimimineko.luma.ui.item.monitorWords
import io.github.mimimimineko.luma.ui.item.words
import io.github.mimimimineko.luma.ui.theme.Fonts
import io.github.mimimimineko.luma.ui.theme.Look
import io.github.mimimimineko.luma.ui.theme.Tone
import java.time.Duration

private val night = Color(0xFF12303A)
private val pale = Color(0xFFE6EFEE)
internal val orange = Color(0xFFFF6B1F)
internal val amber = Color(0xFFFFC928)

internal val alertInk = Color(0xFF1F0A00)

internal fun colorOf(severity: Severity) = if (severity == Severity.CRITICAL) orange else amber

internal val noItem = Item("takeover", "takeover", 0, 0, 12, 8)

internal fun plain(ink: Color, ground: Color) = Look(ground, listOf(Tone(ground, ink)), Fonts.barlow, Fonts.kaku, 0f)

/** アラートを閉じるボタン。 */
@Composable
internal fun ItemScope.Confirm(onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).border(3.dp, tone.ink).clickable(onClickLabel = "このアラートを閉じる", onClick = onClick)
        .padding(horizontal = cell * 0.3f, vertical = cell * 0.1f),
    Alignment.Center,
) { Words("確認した", cell * 0.34f) }

/** 異常が起きているあいだ画面の上側を覆う。時計は下に残す。 */
@Composable
fun Takeover(alerts: List<Alert>, data: BoardData, onAcknowledge: () -> Unit) {
    val main = alerts.first()
    val fill = colorOf(main.severity)
    val ink = alertInk
    BoxWithConstraints(Modifier.fillMaxSize().background(night)) {
        val portrait = maxHeight > maxWidth
        val cell = if (portrait) maxWidth / 6 else maxHeight / 8
        val upper = ItemScope(data, noItem, plain(ink, fill), Tone(fill, ink), cell)
        val lower = ItemScope(data, noItem, plain(pale, night), Tone(night, pale), cell)
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1.65f).fillMaxWidth().background(fill).padding(horizontal = cell * 0.5f, vertical = cell * 0.4f),
                Arrangement.SpaceBetween,
            ) {
                val age = Duration.between(main.since, data.now.toInstant()).coerceAtLeast(Duration.ZERO)
                val since = if (main.train != null) listOf("電車", main.label, upper.whenMade(main)).filter { it.isNotEmpty() }.joinToString("、") else "${main.severity.label}、${data.clockTime(main.since)}から${age.words()}"
                upper.Words(if (main.train == null && data.monitorStale) "$since（更新が止まっています）" else since, cell * 0.42f)
                Box(Modifier.weight(1f), Alignment.CenterStart) { upper.Signed(main, cell * 1.3f) { upper.Big(main.title, numbers = false, max = cell * 1.7f) } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(cell * 0.3f)) {
                    Column(Modifier.weight(1f)) {
                        if (main.detail.isNotEmpty()) upper.Words(main.detail, cell * 0.4f, lines = 2)
                        if (alerts.size > 1) upper.Words("ほかに${alerts.size - 1}件: ${alerts[1].title}", cell * 0.32f)
                    }
                    upper.Confirm(onAcknowledge)
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = cell * 0.5f), Arrangement.spacedBy(cell * 0.6f), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    lower.Big("%d:%02d".format(data.now.hour, data.now.minute), max = cell * 1.9f, fit = listOf("00:00"))
                }
                Column(Modifier.weight(1f)) {
                    data.weather.value?.takeIf { !data.weatherStale }?.let { lower.Words("${it.temperature.toInt()}° ${it.sky.label}", cell * 0.4f) }
                    lower.Words("監視: ${data.monitorWords().first}", cell * 0.34f)
                }
            }
        }
    }
}

/** 消灯中に届いた重大アラート。まぶしくないよう、黒地に暗い橙で出す。 */
@Composable
fun NightAlert(alerts: List<Alert>, data: BoardData) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val cell = if (maxHeight > maxWidth) maxWidth / 6 else maxHeight / 8
        val dim = Color(0xFFB8652F)
        val scope = ItemScope(data, noItem, plain(orange, Color.Black), Tone(Color.Black, orange), cell)
        Column(Modifier.fillMaxSize().padding(cell * 0.6f), Arrangement.SpaceBetween) {
            scope.Words("%d:%02d".format(data.now.hour, data.now.minute), cell * 0.8f, dim)
            Column {
                scope.Big(alerts.firstOrNull()?.title ?: "重大なアラート", numbers = false, max = cell * 1.2f)
                alerts.firstOrNull()?.let { scope.Words("${it.detail}　${data.clockTime(it.since)}から", cell * 0.45f) }
            }
            scope.Words("30秒後に消灯します", cell * 0.3f, dim)
        }
    }
}
