package com.blushstudio.draw.ui.draw

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Images
import com.blushstudio.draw.data.Pigments
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

/** One paint chip. A hairline keeps white and black visible on either theme; the chosen one gets a ring. */
@Composable
private fun Swatch(color: Color, selected: Boolean, label: String, modifier: Modifier = Modifier, height: Dp = 44.dp, onClick: () -> Unit) {
    val c = Blush.colors
    val shape = RoundedCornerShape(Corner.s)
    Box(
        modifier
            .height(height)
            .then(if (selected) Modifier.border(2.5.dp, c.acc, shape).padding(4.dp) else Modifier)
            .clip(RoundedCornerShape(if (selected) 7.dp else Corner.s))
            .background(color)
            .border(1.dp, c.ink.copy(alpha = 0.16f), RoundedCornerShape(if (selected) 7.dp else Corner.s))
            .pressable(label, onClick, role = Role.RadioButton, isSelected = selected),
    )
}

@Composable
private fun SwatchRows(st: DrawState, colors: List<Color>, columns: Int, name: String, height: Dp = 44.dp) {
    Cells(colors, columns, Space.xxs) { i, col ->
        Swatch(col, st.color == col, "${I18n.t(name)} ${i + 1}, ${hex(col)}", Modifier.fillMaxWidth(), height) { st.choose(col) }
    }
}

/** Hue around the circle, saturation out from the middle. */
@Composable
private fun Wheel(st: DrawState, modifier: Modifier) {
    val hues = remember { List(7) { Color.hsv((it * 60f) % 360f, 1f, 1f) } }
    val ink = Blush.colors.ink
    Canvas(
        modifier.pointerInput(st) {
            awaitEachGesture {
                fun pick(p: Offset) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dx = p.x - cx
                    val dy = p.y - cy
                    val hue = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f
                    val sat = sqrt(dx * dx + dy * dy) / min(cx, cy)
                    // from black or a very dark shade the wheel would seem dead, so it comes up to full brightness
                    st.wheel(hue, sat, if (st.value < 0.2f) 1f else st.value)
                }
                val down = awaitFirstDown()
                down.consume()
                pick(down.position)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()
                    pick(change.position)
                }
            }
        },
    ) {
        val r = size.minDimension / 2f
        drawCircle(Brush.sweepGradient(hues, center), r)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = r), r)
        // the wheel darkens with the brightness slider, so what you see is what you get
        drawCircle(Color.Black.copy(alpha = ((1f - st.value) * 0.8f).coerceIn(0f, 0.8f)), r)
        drawCircle(ink.copy(alpha = .18f), r, style = Stroke(1.dp.toPx()))
        val a = Math.toRadians(st.hue.toDouble())
        val dist = st.saturation * (r - 12.dp.toPx())
        val knob = Offset(center.x + (cos(a) * dist).toFloat(), center.y + (sin(a) * dist).toFloat())
        drawCircle(st.color, 10.dp.toPx(), knob)
        drawCircle(Color.Black.copy(alpha = .5f), 13.dp.toPx(), knob, style = Stroke(1.dp.toPx()))
        drawCircle(Color.White, 11.dp.toPx(), knob, style = Stroke(3.dp.toPx()))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorTab(st: DrawState) {
    val c = Blush.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val colors = withContext(Dispatchers.IO) { Images.load(ctx, uri, 256)?.let { Images.palette(it) } }
            if (!colors.isNullOrEmpty()) { st.photoPalette = colors.map { Color(it) }; st.palette = Pigments.packs.size }
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(Corner.m)).background(st.color).border(1.dp, c.ink.copy(alpha = .16f), RoundedCornerShape(Corner.m)))
        Column(Modifier.weight(1f)) {
            Txt("Current color", BlushType.t3, maxLines = 1)
            Txt(hex(st.color), BlushType.t1, maxLines = 1)
        }
        Btn("Eyedropper", { st.startEyedropper() }, kind = ButtonKind.Secondary, icon = BlushIcons.Drop)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        listOf("Black" to Color.Black, "White" to Color.White).forEach { (name, col) ->
            val on = st.color == col
            val shape = RoundedCornerShape(Corner.m)
            Row(
                Modifier.weight(1f).height(52.dp).clip(shape).background(if (on) c.accSoft else c.field)
                    .then(if (on) Modifier.border(1.5.dp, c.acc, shape) else Modifier)
                    .pressable(name, { st.choose(col) }, role = Role.RadioButton, isSelected = on),
                horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(col).border(1.dp, c.ink2, CircleShape))
                Txt(name, BlushType.t2, color = if (on) c.acc else c.ink)
            }
        }
    }

    Txt("Light to dark", BlushType.d3)
    Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Pigments.chart.forEach { family ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                family.shades.forEachIndexed { i, argb ->
                    val col = Color(argb)
                    Swatch(col, st.color == col, "${I18n.t(family.name)} ${i + 1}", Modifier.weight(1f)) { st.choose(col) }
                }
            }
        }
    }

    // the steps stay put while she picks among them, and follow a color chosen anywhere else
    var base by remember { mutableStateOf(st.color) }
    val steps = remember(base) { Pigments.shades(base.toArgb()).map { Color(it) } }
    LaunchedEffect(st.color) { if (st.color !in steps) base = st.color }
    Txt("Shades of this color", BlushType.d3)
    SwatchRows(st, steps, 7, "Shade")

    Txt("Mix your own", BlushType.d3)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Wheel(st, Modifier.size(220.dp))
    }
    SliderRow("Brightness", "${(st.value * 100).roundToInt()}%", st.value, { st.wheel(v = it) })

    Txt("Palettes", BlushType.d3)
    val names = Pigments.packs.map { it.name } + listOfNotNull(st.photoPalette?.let { "Your photo" })
    val chosen = st.palette.coerceIn(0, names.lastIndex)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        names.forEachIndexed { i, n -> Chip(n, chosen == i, { st.palette = i }) }
    }
    val pack = if (chosen < Pigments.packs.size) Pigments.packs[chosen].shades.map { Color(it) } else st.photoPalette.orEmpty()
    SwatchRows(st, pack, 6, "Color")
    Txt("The same colors, darker", BlushType.t3)
    SwatchRows(st, pack.map { Color(Pigments.darker(it.toArgb())) }, 6, "Darker color")
    Btn(
        "Palette from a photo",
        { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        Modifier.fillMaxWidth(), ButtonKind.Secondary, BlushIcons.Image,
    )

    if (st.recent.isNotEmpty()) {
        Txt("Recent colors", BlushType.d3)
        SwatchRows(st, st.recent.toList(), 8, "Recent color")
    }
}
