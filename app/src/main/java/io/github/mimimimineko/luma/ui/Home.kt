package io.github.mimimimineko.luma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.display.Panel
import io.github.mimimimineko.luma.model.Board
import io.github.mimimimineko.luma.model.Grid
import io.github.mimimimineko.luma.model.Item
import io.github.mimimimineko.luma.model.Scene
import io.github.mimimimineko.luma.model.Screen
import io.github.mimimimineko.luma.ui.edit.EditorStart
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.CORNER_BADGE_SPACE
import io.github.mimimimineko.luma.ui.item.CornerBadges
import io.github.mimimimineko.luma.ui.item.LocalClock
import io.github.mimimimineko.luma.ui.item.cornerBadges
import io.github.mimimimineko.luma.ui.motion.MotionHost
import io.github.mimimimineko.luma.ui.settings.SettingsPage
import io.github.mimimimineko.luma.ui.theme.Themes
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay

/** 分が変わるたびに進む現在時刻。 */
@Composable
fun rememberMinute(): ZonedDateTime {
    val clock = LocalClock.current
    fun read() = clock.instant().atZone(ZoneId.systemDefault()).truncatedTo(ChronoUnit.MINUTES)
    val now by produceState(read(), clock) {
        while (true) {
            value = read()
            // 時計合わせや時差の変更にも早めに追いつけるよう、長くても10秒で見直す。
            delay(minOf(60_000L - clock.millis() % 60_000L, 10_000L))
        }
    }
    return now
}

/** 切り替えの1コマ。縦長では1つの画面が何ページかに分かれる。 */
private data class Page(val scene: Scene, val screen: Screen, val screenIndex: Int, val part: Int, val items: List<Item>) {
    val key get() = PageKey(scene.id, screen.id, part)
}

private data class PageKey(val scene: String, val screen: String, val part: Int)

private fun pagesOf(scene: Scene, portrait: Boolean, data: BoardData): List<Page> = scene.screens.flatMapIndexed { index, screen ->
    if (!portrait) return@flatMapIndexed listOf(Page(scene, screen, index, 0, screen.items))
    val parts = Grid.reflow(screen.items.filter { it.shown(data) }).ifEmpty { listOf(emptyList()) }
    parts.mapIndexed { part, items -> Page(scene, screen, index, part, items) }
}

@Composable
fun Home(
    board: Board,
    data: BoardData,
    panel: Panel,
    alerts: AlertPlan,
    critical: List<Alert>,
    onAcknowledge: () -> Unit,
    onEdit: (EditorStart) -> Unit,
    /** 開くページ。null なら、いつもの最初のページ。 */
    onSettings: (SettingsPage?) -> Unit,
    /** 「確認した」で閉じた知らせを、もう一度出す。 */
    onRecall: () -> Unit = {},
) {
    when (panel) {
        Panel.BLACK, Panel.OFF -> Box(Modifier.fillMaxSize().background(Color.Black))
        Panel.NIGHT_ALERT -> NightAlert(critical, data)
        Panel.ON -> AlertFrame(alerts, data, onAcknowledge) {
            // 形のない点滅だけの知らせは、画面を触ると出るボタンで閉じる。
            Rotation(board, data, onEdit, onSettings, onAcknowledge.takeIf { alerts.blinkOnly }, onRecall.takeIf { alerts.closed.isNotEmpty() })
        }
    }
}

@Composable
private fun Rotation(board: Board, data: BoardData, onEdit: (EditorStart) -> Unit, onSettings: (SettingsPage?) -> Unit, onAcknowledge: (() -> Unit)?, onRecall: (() -> Unit)?) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val portrait = maxHeight > maxWidth
    val scene = board.sceneAt(data.now.hour * 60 + data.now.minute)
    val pages = pagesOf(scene, portrait, data)
    var index by remember(scene.id) { mutableIntStateOf(0) }
    val page = pages[index.mod(pages.size)]
    var controls by remember { mutableStateOf(false) }

    // 枠を手で送ったら、読むあいだ画面が替わらないよう、待ち時間を数え直す。
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(page.key, page.screen.staySeconds, controls, pages.size, touched) {
        if (controls) {
            delay(CONTROLS_MILLIS)
            controls = false
        } else if (page.screen.staySeconds > 0 && pages.size > 1) {
            delay(page.screen.staySeconds * 1000L)
            index++
        }
    }

    val latest by rememberUpdatedState(pages)
    val opened by rememberUpdatedState(page)
    val edit by rememberUpdatedState(onEdit)
    val tall by rememberUpdatedState(portrait)
    val seen by rememberUpdatedState(data)
    val shift = if (data.settings.shiftPixels) pixelShift(data.now) else 0.dp to 0.dp
    val theme = Themes.of(board.theme)

    MotionHost(
        page.key, page.screen.motion,
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    // 長く押すと、その枠をすぐ直せる。縦長では並びが変わるので、画面だけを開く。
                    onLongPress = { at ->
                        val x = (at.x * Grid.COLS / size.width).toInt()
                        val y = (at.y * Grid.ROWS / size.height).toInt()
                        val here = opened
                        edit(EditorStart(here.scene.id, here.screen.id, here.items.firstOrNull { !tall && x in it.x until it.right && y in it.y until it.bottom && it.shown(seen) }?.id))
                    },
                ) { controls = !controls }
            }
            .pointerInput(Unit) {
                var moved = 0f
                detectHorizontalDragGestures(
                    onDragStart = { moved = 0f },
                    onDragEnd = { if (moved < -SWIPE_DP.dp.toPx()) index++ else if (moved > SWIPE_DP.dp.toPx()) index-- },
                ) { _, dx -> moved += dx }
            },
    ) { key ->
        // 切り替えの途中は、時間帯が変わって一覧から消えたページも描くことがある。
        val current = latest.firstOrNull { it.key == key }
        val shown = remember(key) { mutableStateOf(current) }.also { if (current != null) it.value = current }.value
        if (shown != null) ScreenView(shown.items, theme, moodOf(shown.screen, shown.screenIndex, data, portrait), data, portrait = portrait, shift = shift, foot = if (data.cornerBadges) CORNER_BADGE_SPACE else 0.dp, hand = Hand(controls) { touched++ })
    }

    CornerBadges(data, maxWidth < 600.dp, { onSettings(SettingsPage.PHONE) }, { onSettings(SettingsPage.DEVICE) }, Modifier.align(Alignment.BottomEnd).offset(shift.first, shift.second).padding(end = 8.dp))

    if (controls) FlowRow(
        Modifier.align(Alignment.BottomCenter).padding(24.dp).background(Color(0xF2FFFFFF), RoundedCornerShape(16.dp)).padding(12.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (onAcknowledge != null) Button(onAcknowledge) { Text("アラートを確認した") }
        if (onRecall != null) Button({
            controls = false
            onRecall()
        }) { Text("閉じた知らせをもう一度出す") }
        if (pages.size > 1) OutlinedButton({ index++ }) { Text("次の画面") }
        Button({ onEdit(EditorStart(page.scene.id, page.screen.id)) }) { Text("配置を変える") }
        Button({ onSettings(null) }) { Text("設定") }
        Text("枠を長く押すと、その枠をすぐ直せます", Modifier.align(Alignment.CenterVertically), color = Color(0xFF3F4B50), style = MaterialTheme.typography.bodyMedium)
    }
}

/** 焼き付きを防ぐため、1分ごとに数dpずつ円を描くように位置をずらす。 */
internal fun pixelShift(now: ZonedDateTime): Pair<Dp, Dp> {
    val angle = (now.hour * 60 + now.minute) % 24 * Math.PI / 12
    return (kotlin.math.cos(angle) * SHIFT_DP).dp to (kotlin.math.sin(angle) * SHIFT_DP).dp
}

private const val SHIFT_DP = 5.0
private const val SWIPE_DP = 60
private const val CONTROLS_MILLIS = 6_000L
