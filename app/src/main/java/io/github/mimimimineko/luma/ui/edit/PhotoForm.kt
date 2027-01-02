package io.github.mimimimineko.luma.ui.edit

import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.mimimimineko.luma.data.FrameMedia
import io.github.mimimimineko.luma.data.FrameOptions
import io.github.mimimimineko.luma.data.FrameSource
import io.github.mimimimineko.luma.data.countWords
import io.github.mimimimineko.luma.ui.item.BoardData
import io.github.mimimimineko.luma.ui.item.ItemOption
import io.github.mimimimineko.luma.ui.settings.Buttons
import io.github.mimimimineko.luma.ui.settings.Choice
import io.github.mimimimineko.luma.ui.settings.Note
import io.github.mimimimineko.luma.ui.settings.Toggle
import java.io.IOException
import kotlinx.coroutines.launch

/** 写真の枠に何を出すか。[onSet] は1つの値を、[onChange] はいまの値をもとに変える。 */
@Composable
internal fun PhotoForm(
    options: Map<String, String>, data: BoardData, onSet: (key: String, value: String) -> Unit, onChange: ((Map<String, String>) -> Map<String, String>) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val frame = FrameOptions(options)
    Group("出すもの") { for (s in FrameSource.entries) Chip(s.label, s == frame.source) { onSet(FrameOptions.SOURCE, s.id) } }
    when (frame.source) {
        FrameSource.FILES -> Files(frame.files) { change -> onChange { it + (FrameOptions.FILES to FrameOptions.join(change(FrameOptions.split(it[FrameOptions.FILES])))) } }
        FrameSource.GOOGLE -> {
            val typed = options[FrameOptions.ALBUM].orEmpty()
            TextOption(ItemOption.Text(FrameOptions.ALBUM, "共有リンク", "https://photos.app.goo.gl/…"), typed) { onSet(FrameOptions.ALBUM, it.trim()) }
            val feed = frame.album?.let { data.albums[it] }
            when {
                typed.isBlank() -> Note("Googleフォトでアルバムを開き、「共有」から「リンクを作成」を選んで、写したリンクを貼ります。")
                frame.album == null -> Note("Googleフォトの共有リンクではないようです。https://photos.app.goo.gl/ で始まるリンクを貼ってください", error = true)
                feed?.error != null -> Note(feed.error + if (feed.value != null) "。前に読めた${feed.value.words}を出しています" else "", error = true)
                feed?.value != null -> Note(feed.value.words + "を読めました")
                else -> Note("アルバムを読んでいます")
            }
            Note("アルバムに足した写真は、1時間以内にここにも出ます。共有リンクは、知っている人なら誰でも開けます。Googleが用意した読み取り口ではなく、共有ページから読むので、Google側の変更で読めなくなることがあります。")
        }
        FrameSource.YOUTUBE -> {
            val typed = options[FrameOptions.VIDEO].orEmpty()
            TextOption(ItemOption.Text(FrameOptions.VIDEO, "動画か再生リストのリンク", "https://youtu.be/…"), typed) { onSet(FrameOptions.VIDEO, it.trim()) }
            if (typed.isNotBlank() && frame.video == null) Note("YouTubeの動画か再生リストのリンクではないようです", error = true)
            else frame.video?.let { Note(if (it.list != null) "再生リストを、くり返し再生します。" else "この動画を、くり返し再生します。") }
            Note("再生できるのは、1つの画面に1つまでです。広告が出ることがあります。持ち主が外での再生を止めている動画は出せません。")
        }
    }
    if (frame.source != FrameSource.YOUTUBE) {
        Choice("写真1枚を出す長さ", (listOf(5, 10, 15, 30, 60, 300, 1800) + frame.seconds).distinct().sorted().map { it to stayWords(it) }, frame.seconds) { onSet(FrameOptions.SECONDS, "$it") }
        Choice("順番", listOf(false to "並んでいる順", true to "ばらばら"), frame.shuffle) { onSet(FrameOptions.ORDER, if (it) FrameOptions.SHUFFLE else "listed") }
        Note("動画は、終わりまで再生してから次へ進みます。")
    }
    Toggle("動画の音を出す", frame.sound) { onSet(FrameOptions.SOUND, if (it) "on" else "off") }
}

@Composable
private fun Files(files: List<String>, onChange: ((List<String>) -> List<String>) -> Unit) {
    val frames = FrameMedia.of(LocalContext.current)
    val scope = rememberCoroutineScope()
    val change by rememberUpdatedState(onChange)
    var busy by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun take(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            message = ""
            val missed = mutableListOf<String>()
            uris.forEachIndexed { i, uri ->
                busy = "取り込んでいます（${i + 1}/${uris.size}）。終わるまで、この枠を開いたままにしてください"
                try {
                    val name = frames.add(uri)
                    change { it + name }
                } catch (e: IOException) {
                    Log.w("Luma", "写真か動画を取り込めません", e)
                    missed += e.message ?: "読めません"
                } catch (e: SecurityException) {
                    Log.w("Luma", "写真か動画を読む許可がありません", e)
                    missed += "読む許可がありません"
                }
            }
            busy = ""
            if (missed.isNotEmpty()) message = "${missed.size}個は取り込めませんでした: ${missed.distinct().joinToString("、")}"
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { take(it) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { take(it) }
    fun <T> ActivityResultLauncher<T>.open(input: T) = try {
        launch(input)
    } catch (e: ActivityNotFoundException) {
        Log.w("Luma", "写真を選ぶアプリがありません", e)
        message = "この端末には、写真を選ぶアプリがありません"
    }
    Buttons {
        Button({ gallery.open(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, enabled = busy.isEmpty()) { Text("写真と動画を選ぶ") }
        OutlinedButton({ documents.open(arrayOf("image/*", "video/*")) }, enabled = busy.isEmpty()) { Text("ファイルから選ぶ") }
    }
    if (busy.isNotEmpty()) Note(busy)
    if (message.isNotEmpty()) Note(message, error = true)
    if (files.isEmpty()) return Note("選んだものは、このアプリの中に写して使います。元のファイルを消しても出続けます。外へは送りません。")
    Note(countWords(files.count { !FrameMedia.isFilm(it) }, files.count(FrameMedia::isFilm)) + "。押すと外せます。")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(files, { it }) { name -> Thumb(frames, name) { onChange { it - name } } } }
    Buttons { OutlinedButton({ onChange { emptyList() } }) { Text("すべて外す") } }
}

@Composable
private fun Thumb(frames: FrameMedia, name: String, onRemove: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, name) { value = frames.picture(FrameMedia.medium(name), 200, 200)?.asImageBitmap() }
    val film = FrameMedia.isFilm(name)
    Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(onClickLabel = "枠から外す", onClick = onRemove)) {
        picture?.let { Image(it, if (film) "動画" else "写真", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Text(if (film) "動画 ×" else "×", Modifier.align(Alignment.TopEnd).background(Color(0xB3000000)).padding(horizontal = 6.dp, vertical = 2.dp), Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
