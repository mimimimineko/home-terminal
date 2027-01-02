package io.github.mimimimineko.luma.ui.item

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.mimimimineko.luma.data.YouTubeLink
import kotlinx.coroutines.delay

/** 自動で再生するYouTubeは、画面に1つまでという決まりがある。先に出たものだけを再生し、消えたら次に譲る。 */
private object Stage {
    var owner by mutableStateOf<Any?>(null)
}

/**
 * YouTubeの公式の埋め込みプレーヤー。
 * 決まり: 200x200より小さくしない、上に何も重ねない、どのアプリかを名乗る。
 * https://developers.google.com/youtube/terms/required-minimum-functionality
 */
@Composable
internal fun ItemScope.YouTubePlayer(link: YouTubeLink, sound: Boolean, leaveStrip: Boolean) {
    val me = remember { Any() }
    LaunchedEffect(Stage.owner) { if (Stage.owner == null) Stage.owner = me }
    DisposableEffect(me) { onDispose { if (Stage.owner === me) Stage.owner = null } }
    if (Stage.owner !== me) return Told("YouTubeは、1つの画面で1つだけ再生できます")
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
            if (maxWidth < LEAST || maxHeight < LEAST) Told("YouTubeを出すには、枠をもう少し大きくしてください")
            else Player(link, sound)
        }
        if (leaveStrip) Box(Modifier.fillMaxWidth().height(36.dp), Alignment.Center) { Words("ここを触ると、操作のボタンが出ます", small * 0.8f, Color(0xFFB8C4C9), align = TextAlign.Center) }
    }
}

@Composable
private fun ItemScope.Player(link: YouTubeLink, sound: Boolean) {
    var attempt by remember(link, sound) { mutableIntStateOf(0) }
    var trouble by remember(link, sound) { mutableStateOf<Int?>(null) }
    trouble?.let { code ->
        LaunchedEffect(code) {
            delay(if (code in REFUSED) REFUSED_MILLIS else RETRY_MILLIS)
            trouble = null
            attempt++
        }
        return Told(
            when (code) {
                2, 100 -> "この動画は見つかりません。消されたか、非公開かもしれません"
                101, 150 -> "この動画は、YouTubeの外での再生が許可されていません"
                NO_WEBVIEW -> "この端末では、YouTubeを再生できません"
                else -> "YouTubeにつながりません。つながり次第、再生します"
            },
        )
    }
    val owner = LocalLifecycleOwner.current
    key(link, sound, attempt) {
        var view by remember { mutableStateOf<WebView?>(null) }
        DisposableEffect(view, owner) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_START) view?.onResume() else if (event == Lifecycle.Event.ON_STOP) view?.onPause() }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
        AndroidView(
            { context ->
                FrameLayout(context).also { box ->
                    try {
                        view = web(context) { trouble = it }.also { web ->
                            box.addView(web)
                            web.loadDataWithBaseURL("https://${context.packageName}", page(link, sound, "https://${context.packageName}"), "text/html", "utf-8", null)
                        }
                    } catch (e: RuntimeException) {
                        // WebViewが入っていない端末や、更新の途中では、作るときに例外になる。
                        Log.w("Luma", "WebViewを作れません", e)
                        box.post { trouble = NO_WEBVIEW }
                    }
                }
            },
            Modifier.fillMaxSize(),
            onRelease = {
                it.removeAllViews()
                view?.destroy()
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun web(context: Context, onTrouble: (Int) -> Unit) = WebView(context).apply {
    setBackgroundColor(android.graphics.Color.BLACK)
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.mediaPlaybackRequiresUserGesture = false
    addJavascriptInterface(Ears { code -> post { onTrouble(code) } }, "Luma")
    webViewClient = object : WebViewClient() {
        /** 枠の中で別のページへ移らせない。触って開いたYouTubeのリンクは、YouTubeのアプリかブラウザに渡す。 */
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val host = request.url.host.orEmpty()
            if (request.hasGesture() && request.url.scheme == "https" && (host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com"))) try {
                context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
            } catch (e: ActivityNotFoundException) {
                Log.w("Luma", "YouTubeを開くアプリがありません", e)
            }
            return true
        }

        /** 再生の仕組みだけが落ちたときに、アプリまで落とさない。 */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            onTrouble(OFFLINE)
            return true
        }
    }
}

/** ページから知らせを受ける口。番号しか受け取らない。 */
private class Ears(private val onTrouble: (Int) -> Unit) {
    @JavascriptInterface
    fun failed(code: Int) = onTrouble(code)
}

/** [link] の中身は、英数字と - と _ だけと確かめてある。 */
internal fun page(link: YouTubeLink, sound: Boolean, origin: String): String {
    val vars = buildList {
        add("autoplay:1,playsinline:1,loop:1,rel:0,origin:'$origin'")
        if (!sound) add("mute:1")
        // 1本だけをくり返すには、その動画だけの再生リストにする。
        if (link.list != null) add("listType:'playlist',list:'${link.list}'") else add("playlist:'${link.video}'")
    }.joinToString(",")
    return """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
        <style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden;border:0}</style></head><body><div id="p"></div><script>
        var inList=${link.list != null},skips=0;
        function onYouTubeIframeAPIReady(){new YT.Player('p',{width:'100%',height:'100%',${link.video?.let { "videoId:'$it'," }.orEmpty()}playerVars:{$vars},events:{
        onReady:function(e){${if (sound) "e.target.unMute()" else "e.target.mute()"};e.target.playVideo()},
        onStateChange:function(e){if(e.data===1)skips=0},
        onError:function(e){if(inList&&e.data!==153&&skips++<5)setTimeout(function(){e.target.nextVideo()},2000);else Luma.failed(e.data)}}})}
        </script><script src="https://www.youtube.com/iframe_api" onerror="Luma.failed($OFFLINE)"></script></body></html>
    """.trimIndent()
}

private val LEAST = 200.dp
private const val OFFLINE = -1
private const val NO_WEBVIEW = -2
private val REFUSED = setOf(2, 100, 101, 150, NO_WEBVIEW)
private const val RETRY_MILLIS = 60_000L
private const val REFUSED_MILLIS = 30 * 60_000L
