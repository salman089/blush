package com.blushstudio.draw.ui.draw

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.canvas.BrushCatalog
import com.blushstudio.draw.canvas.ShapeKind
import com.blushstudio.draw.canvas.ShapeStyle
import com.blushstudio.draw.canvas.Shapes
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.Segmented
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.Toggle
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.roundToInt

/** The settings of the tool in hand, opened by tapping it in the dock. */
@Composable
fun ToolPanel(st: DrawState, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        when (st.tool) {
            Tool.Eraser -> EraserSettings(st)
            Tool.Shape -> ShapeSettings(st)
            else -> BrushSettings(st)
        }
    }
}

@Composable
private fun Header(title: String, note: String, st: DrawState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(title, BlushType.d3, maxLines = 1)
            Txt(note, BlushType.t3, maxLines = 2)
        }
        IconBtn("Close", BlushIcons.Close, { st.closeToolPanel() })
    }
}

/** A dot at the size the tool will really draw on screen (until it is too big to fit). */
@Composable
private fun TrueSize(st: DrawState, color: Color, ring: Boolean) {
    val c = Blush.colors
    val density = LocalDensity.current.density
    val diameter: Dp = (st.params().diameter * st.viewScale / density).coerceIn(1.5f, 88f).dp
    Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(Corner.m)).background(c.paper).border(1.dp, c.hair, RoundedCornerShape(Corner.m)), contentAlignment = Alignment.Center) {
        if (ring) Box(Modifier.size(diameter).clip(CircleShape).background(Color(0x14000000)).border(1.5.dp, Color(0xFF1B1418), CircleShape))
        else Box(Modifier.size(diameter).clip(CircleShape).background(color))
    }
}

private val eraserPresets = listOf(0.12f, 0.25f, 0.45f, 0.7f, 1f)

@Composable
private fun EraserSettings(st: DrawState) {
    val c = Blush.colors
    Header("Eraser size", "Erases only the layer you are on.", st)
    TrueSize(st, Color.Black, ring = true)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        eraserPresets.forEachIndexed { i, v ->
            val on = kotlin.math.abs(st.eraserSize - v) < 0.02f
            Box(
                Modifier.size(56.dp, 48.dp).clip(RoundedCornerShape(Corner.m)).background(if (on) c.accSoft else c.field)
                    .pressable("${I18n.t("Size")} ${i + 1}", { st.eraserSize = v }, role = Role.RadioButton, isSelected = on),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size((6 + i * 6).dp).clip(CircleShape).background(if (on) c.acc else c.ink)) }
        }
    }
    SliderRow("Size", "${(st.eraserSize * 100).roundToInt()}", st.eraserSize, { st.eraserSize = it.coerceIn(0.03f, 1f) })
}

@Composable
private fun BrushSettings(st: DrawState) {
    val set = BrushCatalog.sets[st.category]
    Header(BrushCatalog.spec(st.category, st.brush).name, BrushCatalog.categories[st.category], st)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        set.forEachIndexed { i, b -> Chip(b.name, st.brush == i, { st.brush = i }) }
    }
    TrueSize(st, st.color.copy(alpha = st.opacity.coerceIn(0.05f, 1f)), ring = false)
    SliderRow("Size", "${(st.size * 100).roundToInt()}", st.size, { st.size = it.coerceIn(0.02f, 1f) })
    SliderRow("Opacity", "${(st.opacity * 100).roundToInt()}%", st.opacity, { st.opacity = it.coerceIn(0.05f, 1f) })
    SliderRow("Stabilize", "${(st.stabilize * 100).roundToInt()}", st.stabilize, { st.stabilize = it })
    Btn("All brushes", { st.openStudio(StudioTab.Brushes) }, Modifier.fillMaxWidth(), ButtonKind.Secondary, BlushIcons.Brush)
}

/** The shape pen: what a new shape or line gets, and the ready-made parts. */
@Composable
private fun PenSettings(st: DrawState) {
    val filled = st.shapeMode == 0
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Txt(if (filled) "Add an outline" else "Thin ends", BlushType.t1, Modifier.weight(1f))
        if (filled) Toggle(st.penOutline, { st.penOutline = it }, "Add an outline")
        else Toggle(st.penTaper, { st.penTaper = it }, "Thin ends")
    }
    if (!filled || st.penOutline) SliderRow("Line width", "${(st.shapeWidth * 100).roundToInt()}", st.shapeWidth, { st.shapeWidth = it })
    ReadyParts(st)
}

/** A small drawing of one shape in the style that is switched on. */
@Composable
private fun ShapeGlyph(kind: ShapeKind, filled: Boolean, color: Color) {
    Canvas(Modifier.size(28.dp)) {
        val pad = 3.dp.toPx()
        val line = 2.dp.toPx()
        val flat = kind == ShapeKind.Ellipse || kind == ShapeKind.Rectangle || kind == ShapeKind.Rounded || kind == ShapeKind.Heart
        val box = RectF(pad, if (flat) pad * 1.6f else pad, size.width - pad, if (flat) size.height - pad * 1.6f else size.height - pad)
        val path = if (kind.open) Shapes.path(kind, pad, size.height - pad, size.width - pad, pad, false, line)
        else Shapes.path(kind, box.left, box.top, box.right, box.bottom, false, line)
        drawPath(path.asComposePath(), color, style = if (filled && !kind.open) Fill else Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun ShapeSettings(st: DrawState) {
    val c = Blush.colors
    Header(
        when (st.shapeMode) { 0 -> "Shape pen"; 1 -> "Bendy line"; else -> st.shapeKind.label },
        when (st.shapeMode) {
            0 -> "Draw a loop and it fills with your color. Tap a shape to change it."
            1 -> "Draw a line, then pull its dots to bend it."
            else -> "Drag on the canvas from one corner to the other."
        },
        st,
    )
    Segmented(listOf("My shape", "Bendy line", "Geometric"), st.shapeMode, { st.shapeMode = it }, Modifier.fillMaxWidth())
    Btn("Move a brush drawing", { st.startSelect() }, Modifier.fillMaxWidth(), ButtonKind.Secondary, BlushIcons.Stretch)
    if (st.shapeMode < 2) {
        PenSettings(st)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        ShapeKind.entries.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                row.forEach { k ->
                    val on = st.shapeKind == k
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(Corner.s)).background(if (on) c.accSoft else c.field)
                            .then(if (on) Modifier.border(1.5.dp, c.acc, RoundedCornerShape(Corner.s)) else Modifier)
                            .pressable(k.label, { st.shapeKind = k }, role = Role.RadioButton, isSelected = on),
                        contentAlignment = Alignment.Center,
                    ) { ShapeGlyph(k, st.shapeStyle == ShapeStyle.Filled, if (on) c.acc else c.ink) }
                }
            }
        }
    }
    Segmented(ShapeStyle.entries.map { it.label }, st.shapeStyle.ordinal, { st.shapeStyle = ShapeStyle.entries[it] }, Modifier.fillMaxWidth())
    Txt(
        when (st.shapeStyle) {
            ShapeStyle.Outline -> "Only the edge, in your color."
            ShapeStyle.Filled -> "A solid shape in your color."
            ShapeStyle.Cutout -> "Takes this shape away from the current layer."
        },
        BlushType.t3,
    )
    // always there, so the panel doesn't jump under her finger; dimmed when a solid shape has no line
    val lined = st.shapeStyle == ShapeStyle.Outline || st.shapeKind.open
    SliderRow("Line width", "${(st.shapeWidth * 100).roundToInt()}", st.shapeWidth, { st.shapeWidth = it }, Modifier.graphicsLayer { alpha = if (lined) 1f else 0.38f })
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Column(Modifier.weight(1f)) {
            Txt("Keep proportions", BlushType.t1)
            Txt("Perfect squares, circles and straight angles", BlushType.t3)
        }
        Toggle(st.shapeProportional, { st.shapeProportional = it }, "Keep proportions")
    }
}
