package io.github.mimimimineko.luma

import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.mimimimineko.luma.data.Alert
import io.github.mimimimineko.luma.data.Feed
import io.github.mimimimineko.luma.data.MonitorState
import io.github.mimimimineko.luma.data.SourceStatus
import io.github.mimimimineko.luma.data.stillClosed
import io.github.mimimimineko.luma.display.DisplayState
import io.github.mimimimineko.luma.display.Panel
import io.github.mimimimineko.luma.display.ScreenOffAdmin
import io.github.mimimimineko.luma.display.ScreenOffService
import io.github.mimimimineko.luma.link.Morning
import io.github.mimimimineko.luma.model.Severity
import io.github.mimimimineko.luma.ui.AlertPlan
import io.github.mimimimineko.luma.ui.Home
import io.github.mimimimineko.luma.ui.edit.EditorScreen
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.trainAlerts
import io.github.mimimimineko.luma.ui.morning.MorningScreen
import io.github.mimimimineko.luma.ui.rememberMinute
import io.github.mimimimineko.luma.ui.settings.SettingsPage
import io.github.mimimimineko.luma.ui.settings.SettingsScreen
import io.github.mimimimineko.luma.ui.theme.AppChrome
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as LumaApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        app.startOnce()
        setContent { AppChrome { Root(app) } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { app.display.state.collect(::apply) }
        }
    }

    override fun onStart() {
        super.onStart()
        app.visible = true
        // 消灯中に電源ボタンで点けられたら、すぐ消し直さずに少し見せる。
        if (app.display.state.value.panel == Panel.OFF) app.display.peek()
    }

    override fun onStop() {
        app.visible = false
        super.onStop()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) app.display.peek()
        return super.dispatchTouchEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    private fun hideBars() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun apply(state: DisplayState) {
        window.attributes = window.attributes.apply { screenBrightness = state.brightness }
        if (state.panel == Panel.OFF) {
            ScreenOffService.start(this)
            ScreenOffAdmin.turnOff(this)
        }
    }
}

private const val SETTING_MILLIS = 5 * 60_000L
private const val TRIAL_MILLIS = 12_000L

private enum class Place { HOME, EDIT, SETTINGS }

@Composable
private fun Root(app: LumaApp) {
    val config by app.config.collectAsStateWithLifecycle()
    val weather by app.data.weather.collectAsStateWithLifecycle()
    val rain by app.data.rain.collectAsStateWithLifecycle()
    val monitor by app.data.monitor.collectAsStateWithLifecycle()
    val trains by app.data.trains.collectAsStateWithLifecycle()
    val stations by app.data.stations.collectAsStateWithLifecycle()
    val device by app.device.state.collectAsStateWithLifecycle()
    val albums by app.albums.state.collectAsStateWithLifecycle()
    val phone by app.link.words.collectAsStateWithLifecycle()
    val morning by app.link.morning.collectAsStateWithLifecycle()
    val display by app.display.state.collectAsStateWithLifecycle()
    val acknowledged by app.acknowledged.collectAsStateWithLifecycle()
    val guestPassword by app.guestPassword.collectAsStateWithLifecycle()
    val now = rememberMinute()
    val loaded = config ?: return Box(Modifier.fillMaxSize().background(Color.Black))

    var place by rememberSaveable { mutableStateOf(Place.HOME) }
    var editing by rememberSaveable { mutableStateOf("" to "") }
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // 配置画面から設定を開いたときは、閉じると配置画面に戻る。
    var backToEdit by rememberSaveable { mutableStateOf(false) }
    val data = BoardData(now, loaded.settings, remember(weather, rain) { weather.value?.let { weather.copy(value = it.copy(soon = rain.value.orEmpty())) } ?: weather }, monitor, trains, phone, stations, device, albums, guestPassword)
    val alerts = AlertPlan.of(monitor.alerts, data.trainAlerts(loaded.trainLines), loaded.settings, stillClosed(acknowledged, now.toInstant(), loaded.settings.trainAlerts.againMinutes))
    var trial by remember { mutableStateOf<Alert?>(null) }
    // 暗い部屋で設定しているあいだに消えないよう、開いたときに長めに点けておく。
    LaunchedEffect(place) { if (place != Place.HOME) app.display.peek(SETTING_MILLIS) }
    val closeSettings = {
        place = if (backToEdit) Place.EDIT else Place.HOME
        backToEdit = false
    }
    BackHandler(place != Place.HOME) { if (place == Place.SETTINGS) closeSettings() else place = Place.HOME }

    when (place) {
        Place.HOME -> Home(
            board = loaded.board,
            data = data,
            panel = display.panel,
            alerts = alerts,
            critical = monitor.alerts.filter { it.severity == Severity.CRITICAL },
            onAcknowledge = { app.acknowledged.value += alerts.shown.flatMap { it.marks }.associateWith { Instant.now() } },
            onRecall = { app.acknowledged.value -= alerts.closed.flatMap { it.marks }.toSet() },
            onEdit = { scene, screen ->
                editing = scene to screen
                place = Place.EDIT
            },
            onSettings = {
                page = it
                place = Place.SETTINGS
            },
        )
        Place.EDIT -> EditorScreen(
            board = loaded.board,
            data = data,
            sceneId = editing.first,
            screenId = editing.second,
            onChange = { board -> app.updateBoard { board } },
            onClose = { place = Place.HOME },
            finder = app.lines,
            onSettings = { to, scene, screen ->
                editing = scene to screen
                page = to
                backToEdit = true
                place = Place.SETTINGS
            },
        )
        Place.SETTINGS -> SettingsScreen(
            app, loaded, data,
            onTrial = { trial = it },
            onClose = closeSettings,
            onEdit = {
                if (!backToEdit) editing = loaded.board.sceneAt(now.hour * 60 + now.minute).id to ""
                backToEdit = false
                place = Place.EDIT
            },
            page = page,
            onPage = { page = it },
            closeLabel = if (backToEdit) "配置に戻る" else "閉じる",
        )
    }

    // 設定で選んだ知らせ方を、見本のアラートで試す。設定は下に開いたままにしておく。
    trial?.takeIf { place == Place.SETTINGS }?.let { sample ->
        val end = { trial = null }
        LaunchedEffect(sample) {
            delay(TRIAL_MILLIS)
            end()
        }
        BackHandler(onBack = end)
        val told = if (sample.source == null) data else data.copy(monitor = MonitorState(mapOf(sample.source to Feed(SourceStatus(listOf(sample), null), sample.since))))
        Home(loaded.board, told, Panel.ON, AlertPlan.of(listOf(sample), loaded.settings), emptyList(), end, { _, _ -> end() }, { end() })
    }

    // 鳴っているあいだは何より前に出す。その前後の演出は、重大なアラートや設定の作業をふさがない。
    val shown = morning?.takeIf { it is Morning.Ringing || (place == Place.HOME && alerts.full.isEmpty()) }
    var last by remember { mutableStateOf(shown) }
    if (shown != null) last = shown
    AnimatedVisibility(shown != null, enter = fadeIn(tween(900)), exit = fadeOut(tween(900))) {
        last?.let { MorningScreen(it, data, app.link.link::press, app.link.link::hush, app.link::dismiss) }
    }
}
