package com.blushstudio.draw.ui.draw

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Images
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.panel
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.roundToInt

/** A bar at the top while something is being moved: what to do, Cancel and Done. */
@Composable
fun DoneBar(text: String, onDone: () -> Unit, onCancel: () -> Unit, onUndo: (() -> Unit)? = null, canUndo: Boolean = false) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.xs)) {
        Row(
            Modifier.align(Alignment.TopCenter).widthIn(max = 520.dp).fillMaxWidth().panel().padding(Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn("Cancel", BlushIcons.Close, onCancel)
            Txt(text, BlushType.t2, Modifier.weight(1f), maxLines = 2)
            if (onUndo != null) IconBtn("Undo", BlushIcons.Undo, onUndo, enabled = canUndo)
            Btn("Done", onDone, icon = BlushIcons.Check)
        }
    }
}

/** Live color adjustment of the active layer: the canvas previews it while you drag, Apply keeps it. */
@Composable
fun AdjustPanel(st: DrawState) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.xs)) {
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 420.dp).panel()
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState()).padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt("Adjust this layer", BlushType.d3, Modifier.weight(1f))
                Btn("Reset", { st.resetAdjust() }, kind = ButtonKind.Quiet)
            }
            SliderRow("Hue", "${((st.adjHue - 0.5f) * 360).roundToInt()}°", st.adjHue, { st.adjHue = it })
            SliderRow("Saturation", "${(st.adjSat * 200).roundToInt()}%", st.adjSat, { st.adjSat = it })
            SliderRow("Brightness", "${((st.adjBright - 0.5f) * 200).roundToInt()}", st.adjBright, { st.adjBright = it })
            SliderRow("Contrast", "${((0.5f + st.adjContrast) * 100).roundToInt()}%", st.adjContrast, { st.adjContrast = it })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Btn("Cancel", { st.adjusting = false }, Modifier.weight(1f), ButtonKind.Secondary)
                Btn("Apply", { st.engine.applyAdjust(st.adjustMatrix()); st.adjusting = false }, Modifier.weight(1f))
            }
        }
    }
}

/** Type some words, pick a look, and they land on the canvas as an object you can move, pinch and turn. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextDialog(st: DrawState) {
    val ctx = LocalContext.current
    val c = Blush.colors
    var text by rememberSaveable { mutableStateOf("") }
    var style by remember { mutableStateOf(Images.TextStyle.Serif) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun place() {
        val t = text.trim()
        st.textOpen = false
        if (t.isNotEmpty() && !st.placeBitmap(Images.text(ctx, t, style, st.color.toArgb()))) {
            Toast.makeText(ctx.applicationContext, I18n.t("Pick a drawing layer in Layers."), Toast.LENGTH_SHORT).show()
        }
    }
    Box(
        Modifier.fillMaxSize().background(c.scrim).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(Space.m),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().panel().verticalScroll(rememberScrollState()).padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Txt("Add text", BlushType.d3)
            Box(Modifier.fillMaxWidth().heightIn(min = 88.dp).clip(RoundedCornerShape(Corner.m)).background(c.field).padding(Space.m)) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(120) },
                    textStyle = BlushType.t1.copy(color = c.ink),
                    cursorBrush = SolidColor(c.acc),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner ->
                        if (text.isEmpty()) Txt("Write something sweet", BlushType.t1, color = c.ink2)
                        inner()
                    },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Images.TextStyle.entries.forEach { s -> Chip(s.label, style == s, { style = s }) }
            }
            Txt("It takes your current color. You can move, pinch and turn it.", BlushType.t3)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Btn("Cancel", { st.textOpen = false }, Modifier.weight(1f), ButtonKind.Secondary)
                Btn("Place text", ::place, Modifier.weight(1f))
            }
        }
    }
}
