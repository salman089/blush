package com.blushstudio.draw.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.ProjectStore
import com.blushstudio.draw.data.TimelapseVideo
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.BlushSlider
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.panel
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Watch how a drawing was made, and save it as a video. */
@Composable
fun TimelapsePlayer(store: ProjectStore, info: ProjectStore.Info, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = Blush.colors
    var frames by remember { mutableStateOf<List<File>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var index by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    var speed by remember { mutableIntStateOf(1) }
    var progress by remember { mutableFloatStateOf(-1f) } // -1 = not exporting
    var videoFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(info.id) {
        frames = withContext(Dispatchers.IO) { store.timelapse(info.id).frames() }
        loaded = true
    }
    LaunchedEffect(playing, speed, frames) {
        while (playing && frames.isNotEmpty()) {
            delay(1000L / (12 * speed))
            if (index >= frames.lastIndex) playing = false else index++
        }
    }
    val picture by produceState<ImageBitmap?>(null, frames, index) {
        val f = frames.getOrNull(index) ?: return@produceState
        val b = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }
        if (b != null) value = b
    }
    BackHandler(onBack = onClose)

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(Space.m).widthIn(max = 520.dp).fillMaxWidth().panel(RoundedCornerShape(Corner.l))
                .verticalScroll(rememberScrollState()).padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("Time-lapse", BlushType.d3)
                    Txt(info.name, BlushType.t3, maxLines = 1)
                }
                IconBtn("Close", BlushIcons.Close, onClose)
            }
            val ratio = (info.width.toFloat() / info.height).coerceIn(0.3f, 3f)
            val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.heightIn(max = (screenH * 0.46f).dp).aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f)
                        .clip(RoundedCornerShape(Corner.s)).background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    val p = picture
                    if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else Txt(if (loaded) "Nothing recorded yet. Draw something and it shows up here." else "Loading…", BlushType.t3, Modifier.padding(Space.m), color = Color(0xFF5F5159), textAlign = TextAlign.Center)
                }
            }
            if (frames.size > 1) {
                BlushSlider(index.toFloat() / frames.lastIndex, { playing = false; index = (it * frames.lastIndex).toInt().coerceIn(0, frames.lastIndex) }, "Position")
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
                    Btn(if (playing) "Pause" else if (index >= frames.lastIndex) "Replay" else "Play", {
                        if (!playing && index >= frames.lastIndex) index = 0
                        playing = !playing
                    })
                    listOf(1, 2, 4).forEach { s -> Chip("${s}x", speed == s, { speed = s }) }
                    Txt("${index + 1} / ${frames.size}", BlushType.t3, Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 1)
                }
                if (progress >= 0f) {
                    Txt(I18n.f("Making your video… %d%%", (progress * 100).toInt()), BlushType.t2)
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Btn("Save video", {
                            progress = 0f
                            scope.launch {
                                val out = TimelapseVideo.cacheFile(ctx, info.id)
                                val ok = withContext(Dispatchers.IO) {
                                    runCatching { out.parentFile?.listFiles()?.forEach { it.delete() }; TimelapseVideo.encode(frames, out) { progress = it } }.isSuccess
                                }
                                progress = -1f
                                if (ok) {
                                    videoFile = out
                                    val saved = withContext(Dispatchers.IO) { TimelapseVideo.saveToMovies(ctx, out, info.name) }
                                    Toast.makeText(ctx, if (saved != null) I18n.f("Saved to %s", "Movies/Blush") else I18n.t("Video is ready: tap Share"), Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(ctx, I18n.t("Couldn't make the video on this phone"), Toast.LENGTH_LONG).show()
                                }
                            }
                        }, Modifier.weight(1f), ButtonKind.Secondary, BlushIcons.Down)
                        val v = videoFile
                        if (v != null) {
                            Btn("Share video", {
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(android.content.Intent.EXTRA_STREAM, TimelapseVideo.shareUri(ctx, v))
                                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                ctx.startActivity(android.content.Intent.createChooser(send, "Share time-lapse").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                            }, Modifier.weight(1f), ButtonKind.Secondary, BlushIcons.Share)
                        }
                    }
                }
            }
        }
    }
}
