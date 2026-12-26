package com.blushstudio.draw.ui.draw

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.canvas.BrushCatalog
import com.blushstudio.draw.canvas.Look
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.Hairline
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.SlideSelector
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.roundToInt

private fun tabIcon(t: StudioTab): ImageVector = when (t) {
    StudioTab.Brushes -> BlushIcons.Brush
    StudioTab.Color -> BlushIcons.Palette
    StudioTab.Layers -> BlushIcons.Layers
    StudioTab.Stickers -> BlushIcons.Sticker
    StudioTab.Tools -> BlushIcons.Sliders
}

/** One panel, five tabs: tap a tab, or press and slide along the row. */
@Composable
fun StudioPanel(st: DrawState, modifier: Modifier, bottomSheet: Boolean) {
    val c = Blush.colors
    Column(modifier.pointerInput(Unit) { detectTapGestures { } }) {
        Row(Modifier.fillMaxWidth().padding(start = Space.s, end = Space.xxs, top = Space.s, bottom = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            SlideSelector(
                count = StudioTab.entries.size,
                selected = st.studioTab.ordinal,
                onSelect = { st.studioTab = StudioTab.entries[it] },
                labels = StudioTab.entries.map { it.label },
                modifier = Modifier.weight(1f).height(56.dp),
                indicator = { Box(it.padding(horizontal = 2.dp).clip(RoundedCornerShape(Corner.m)).background(c.accSoft)) },
            ) { i, hot ->
                val t = StudioTab.entries[i]
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    BlushIcon(tabIcon(t), tint = if (hot) c.acc else c.ink, size = 20.dp)
                    Txt(t.label, BlushType.t4, color = if (hot) c.acc else c.ink2, maxLines = 1)
                }
            }
            IconBtn("Close", BlushIcons.Close, { st.closePopups() })
        }
        Hairline()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(st.studioTab) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .then(if (bottomSheet) Modifier.navigationBarsPadding() else Modifier)
                        .padding(Space.m),
                    verticalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    when (st.studioTab) {
                        StudioTab.Brushes -> BrushesTab(st)
                        StudioTab.Color -> ColorTab(st)
                        StudioTab.Layers -> LayersTab(st)
                        StudioTab.Stickers -> StickersTab(st)
                        StudioTab.Tools -> ToolsTab(st)
                    }
                }
            }
        }
    }
}

/** A grid inside a scrolling column: rows of equal cells. */
@Composable
internal fun <T> Cells(items: List<T>, columns: Int, gap: Dp = Space.xs, content: @Composable (Int, T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        items.chunked(columns).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEachIndexed { i, item -> Box(Modifier.weight(1f)) { content(r * columns + i, item) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- Brushes ----------

private const val WAVE = "M8 15C40 5 70 23 104 14S146 8 162 11"
private const val WAVE_FILL = "M4 18C34 4 62 24 100 13S150 8 166 4C150 14 110 24 80 20S30 28 4 18Z"

/** A stroke drawn the way the brush behaves. */
@Composable
private fun BrushPreview(look: Look, ink: Color) {
    val wave = remember { PathParser().parsePathString(WAVE).toPath() }
    val waveFill = remember { PathParser().parsePathString(WAVE_FILL).toPath() }
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val k = size.width / 170f
        val ky = size.height / 28f
        fun scaled(path: Path, dy: Float = 0f): Path = Path().apply {
            addPath(path)
            transform(Matrix().apply { scale(k, ky) })
            if (dy != 0f) translate(Offset(0f, dy * ky))
        }
        val sp = scaled(wave)
        fun stroke(w: Float, col: Color, cap: StrokeCap = StrokeCap.Round, effect: PathEffect? = null, path: Path = sp) =
            drawPath(path, col, style = Stroke(w * k, cap = cap, pathEffect = effect))
        when (look) {
            Look.Pencil -> stroke(2.5f, ink.copy(alpha = .9f))
            Look.Thin -> stroke(2f, ink)
            Look.Thick -> stroke(8f, ink)
            Look.Soft -> { stroke(14f, ink.copy(alpha = .18f)); stroke(7f, ink.copy(alpha = .4f)) }
            Look.Taper -> drawPath(scaled(waveFill), ink)
            Look.Dashed -> stroke(6f, ink.copy(alpha = .85f), StrokeCap.Butt, PathEffect.dashPathEffect(floatArrayOf(9f * k, 3f * k)))
            Look.Dots -> stroke(10f, ink.copy(alpha = .8f), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 9f * k)))
            Look.Flat -> stroke(10f, ink, StrokeCap.Butt)
            Look.Bristle -> { stroke(2.5f, ink); stroke(2.5f, ink, path = scaled(wave, 5f)); stroke(2.5f, ink, path = scaled(wave, -5f)) }
            Look.Water -> { stroke(14f, ink.copy(alpha = .25f)); stroke(5f, ink.copy(alpha = .45f)) }
            Look.Glow -> { stroke(16f, ink.copy(alpha = .2f)); stroke(6f, ink); stroke(2f, Color.White) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrushesTab(st: DrawState) {
    val c = Blush.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        BrushCatalog.categories.forEachIndexed { i, name -> Chip(name, st.category == i, { st.useBrush(i, 0) }) }
    }
    Cells(BrushCatalog.sets[st.category], 2) { i, b ->
        val on = st.brush == i && st.tool == Tool.Brush
        val shape = RoundedCornerShape(Corner.m)
        Column(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(shape).background(if (on) c.accSoft else c.field)
                .then(if (on) Modifier.border(1.5.dp, c.acc, shape) else Modifier)
                .pressable(b.name, { st.useBrush(st.category, i) }, role = Role.RadioButton, isSelected = on)
                .padding(horizontal = Space.s, vertical = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            Txt(b.name, BlushType.t2, color = if (on) c.acc else c.ink, maxLines = 1)
            BrushPreview(b.look, c.ink)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SliderRow("Size", "${(st.size * 100).roundToInt()}", st.size, { st.size = it.coerceIn(0.02f, 1f) })
        SliderRow("Opacity", "${(st.opacity * 100).roundToInt()}%", st.opacity, { st.opacity = it.coerceIn(0.05f, 1f) })
        SliderRow("Stabilize", "${(st.stabilize * 100).roundToInt()}", st.stabilize, { st.stabilize = it })
    }
}

// ---------- Tools ----------

private class ToolDef(val label: String, val icon: ImageVector, val on: Boolean?, val onClick: () -> Unit)

@Composable
private fun ToolsTab(st: DrawState) {
    val c = Blush.colors
    val ctx = LocalContext.current
    fun say(text: String) = Toast.makeText(ctx.applicationContext, I18n.t(text), Toast.LENGTH_SHORT).show()
    val tools = listOf(
        ToolDef("Select and stretch", BlushIcons.Stretch, null) { st.startSelect() },
        ToolDef("Move layer",BlushIcons.Move, null) { if (!st.startTransform()) say("There is nothing to move on this layer.") },
        ToolDef("Lasso", BlushIcons.Lasso, null) { if (st.engine.activeLayer() == null) say("Pick a drawing layer in Layers.") else st.startLasso() },
        ToolDef("Adjust colors", BlushIcons.Sliders, null) { if (st.engine.activeLayer() == null) say("Pick a drawing layer in Layers.") else st.startAdjust() },
        ToolDef("Eyedropper", BlushIcons.Drop, null) { st.startEyedropper() },
        ToolDef("Shape Snap", BlushIcons.Sparkle, st.shapeSnap) { st.shapeSnap = !st.shapeSnap },
        ToolDef("Flip canvas", BlushIcons.Flip, st.flipped) { st.flipped = !st.flipped },
        ToolDef("Check values", BlushIcons.Contrast, st.valuesMode) { st.valuesMode = !st.valuesMode },
        ToolDef("Full screen", BlushIcons.Full, null) { st.startFullscreen() },
    )
    Cells(tools, 3) { _, t ->
        val on = t.on == true
        val shape = RoundedCornerShape(Corner.m)
        Column(
            Modifier.fillMaxWidth().height(92.dp).clip(shape).background(if (on) c.accSoft else c.field)
                .then(if (on) Modifier.border(1.5.dp, c.acc, shape) else Modifier)
                .pressable(t.label, t.onClick, role = if (t.on != null) Role.Switch else Role.Button, isSelected = t.on)
                .padding(Space.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
        ) {
            BlushIcon(t.icon, tint = if (on) c.acc else c.ink, size = 24.dp)
            Txt(t.label, BlushType.t4, color = if (on) c.acc else c.ink, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
    Txt("Shape Snap: hold still at the end of a line or circle and it straightens.", BlushType.t3)
    Txt("Check values shows the page in gray, to judge light and dark.", BlushType.t3)
}
