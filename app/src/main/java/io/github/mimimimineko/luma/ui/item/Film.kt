package io.github.mimimimineko.luma.ui.item

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.io.IOException

/** 動画を1本再生する。終わったら [onEnd] に true、再生できなければ false を渡す。最初の場面が出るまでは、下の絵が透けて見える。 */
@Composable
internal fun Film(file: File, sound: Boolean, loop: Boolean, modifier: Modifier, onEnd: (Boolean) -> Unit) {
    val end by rememberUpdatedState(onEnd)
    val player = remember(file, sound, loop) { FilmPlayer(file, sound, loop) { end(it) } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(player, owner) {
        // ほかのアプリを使っているあいだは止める。
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) player.run(true) else if (event == Lifecycle.Event.ON_STOP) player.run(false)
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    AndroidView({ TextureView(it).apply { isOpaque = false } }, modifier) { it.surfaceTextureListener = player.also { p -> if (it.isAvailable) p.show(it.surfaceTexture) } }
}

private class FilmPlayer(private val file: File, private val sound: Boolean, private val loop: Boolean, private val onEnd: (Boolean) -> Unit) : TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var texture: SurfaceTexture? = null
    private var ready = false
    private var running = true
    private var over = false

    fun show(texture: SurfaceTexture?) {
        if (texture == null || over || texture === this.texture) return
        this.texture = texture
        surface?.release()
        surface = Surface(texture)
        player?.let { return it.setSurface(surface) }
        val made = MediaPlayer()
        player = made
        try {
            made.setDataSource(file.path)
            made.setSurface(surface)
            if (!sound) made.setVolume(0f, 0f)
            made.isLooping = loop
            made.setOnPreparedListener {
                ready = true
                if (running) it.start()
            }
            made.setOnCompletionListener { finish(true) }
            made.setOnErrorListener { _, what, extra ->
                Log.w("Luma", "動画を再生できません: $what, $extra")
                finish(false)
                true
            }
            made.prepareAsync()
        } catch (e: IOException) {
            Log.w("Luma", "動画を開けません", e)
            finish(false)
        }
    }

    fun run(on: Boolean) {
        running = on
        val p = player?.takeIf { ready && !over } ?: return
        if (on) p.start() else p.pause()
    }

    private fun finish(ok: Boolean) {
        if (over) return
        over = true
        onEnd(ok)
    }

    fun release() {
        over = true
        player?.release()
        player = null
        surface?.release()
        surface = null
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = show(texture)
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        this.texture = null
        player?.setSurface(null)
        return true
    }
}
