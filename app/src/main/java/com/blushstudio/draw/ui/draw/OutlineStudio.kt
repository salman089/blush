package com.blushstudio.draw.ui.draw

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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Outline
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Segmented
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.panel
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Turns a picture into line art with live sliders. "Make outline" renders it at the picture's full size
 * (that is what ends up on the canvas and in the export).
 */
@Composable
fun OutlineStudio(source: android.graphics.Bitmap, pageSize: Pair<Int, Int>?, onCancel: () -> Unit, onUse: (android.graphics.Bitmap) -> Unit) {
    val c = Blush.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // with a screen size given, the picture can fill the whole screen (cropped to its shape) or stay whole
    // a photo that is nearly screen-shaped fills the screen by default; a very different shape stays whole so nothing is cut off
    var fill by remember {
        mutableStateOf(pageSize != null && run {
            val a = source.width.toFloat() / source.height
            val b = pageSize.first.toFloat() / pageSize.second
            maxOf(a, b) / minOf(a, b) <= 1.4f
        })
    }
    val shape = if (fill && pageSize != null) pageSize.first.toFloat() / pageSize.second else source.width.toFloat() / source.height
    val base = remember(source, fill) { if (fill && pageSize != null) cropToShape(source, shape) else source }
    val small = remember(base) { Outline.shrink(base, 900) }
    var detail by remember { mutableFloatStateOf(0.5f) }
    var thick by remember { mutableFloatStateOf(0.4f) }
    var smooth by remember { mutableFloatStateOf(0.45f) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var working by remember { mutableStateOf(false) }
    // Back always belongs to this screen; while the outline is being made it simply waits
    BackHandler { if (!working) onCancel() }
    LaunchedEffect(small, detail, thick, smooth) {
        delay(140)
        preview = withContext(Dispatchers.Default) { runCatching { Outline.make(small, detail, thick, smooth).asImageBitmap() }.getOrNull() }
    }

    fun make() {
        if (working) return
        working = true
        scope.launch {
            val out = withContext(Dispatchers.Default) {
                runCatching {
                    // filling the screen: the cropped picture is brought to the screen's own size so the lines come out smooth
                    val input = if (fill && pageSize != null) android.graphics.Bitmap.createScaledBitmap(base, pageSize.first, pageSize.second, true) else base
                    Outline.make(input, detail, thick, smooth)
                }.getOrNull()
            }
            if (out != null) onUse(out)
            else {
                working = false
                Toast.makeText(ctx.applicationContext, I18n.t("That picture is too big to outline. Try a smaller one."), Toast.LENGTH_LONG).show()
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.m),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().panel().verticalScroll(rememberScrollState()).padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt("Outline from photo", BlushType.d3)
                Txt("Move the sliders until the lines look right. You color underneath them.", BlushType.t3)
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.heightIn(max = 320.dp).aspectRatio(shape, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(Corner.m)).background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    val p = preview
                    if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else Txt("Making your outline…", BlushType.t3, color = Color(0xFF55454D))
                }
            }
            if (pageSize != null) Segmented(listOf("Fill my screen", "Whole photo"), if (fill) 0 else 1, { fill = it == 0 }, Modifier.fillMaxWidth())
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SliderRow("Detail", "${(detail * 100).roundToInt()}", detail, { detail = it })
                SliderRow("Line thickness", "${(thick * 100).roundToInt()}", thick, { thick = it })
                SliderRow("Smoothness", "${(smooth * 100).roundToInt()}", smooth, { smooth = it })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Btn("Cancel", { if (!working) onCancel() }, Modifier.weight(1f), ButtonKind.Secondary)
                Btn(if (working) "Making your outline…" else "Make outline", ::make, Modifier.weight(1f))
            }
        }
    }
}

/** The middle part of [src] that has the given width/height shape. */
private fun cropToShape(src: android.graphics.Bitmap, shape: Float): android.graphics.Bitmap {
    val have = src.width.toFloat() / src.height
    val w: Int
    val h: Int
    if (have > shape) { h = src.height; w = (h * shape).toInt().coerceAtLeast(1) } else { w = src.width; h = (w / shape).toInt().coerceAtLeast(1) }
    return android.graphics.Bitmap.createBitmap(src, (src.width - w) / 2, (src.height - h) / 2, w, h)
}
