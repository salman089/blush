package com.blushstudio.draw.ui.draw

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun GuideGlyph(guide: Guide, color: Color) {
    Canvas(Modifier.size(36.dp)) {
        val k = size.width / 44f
        val dash = PathEffect.dashPathEffect(floatArrayOf(3f * k, 4f * k))
        val st = Stroke(2.4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * k, y1 * k), Offset(x2 * k, y2 * k), strokeWidth = 2.4f * k, cap = StrokeCap.Round, pathEffect = dash)
        fun tri(vararg p: Float) {
            val path = Path().apply { moveTo(p[0] * k, p[1] * k); lineTo(p[2] * k, p[3] * k); lineTo(p[4] * k, p[5] * k); close() }
            drawPath(path, color, style = st)
        }
        when (guide) {
            Guide.Off -> { drawCircle(color, 14f * k, Offset(22f * k, 22f * k), style = st); drawLine(color, Offset(12f * k, 32f * k), Offset(32f * k, 12f * k), strokeWidth = 2.4f * k, cap = StrokeCap.Round) }
            Guide.Vertical -> { line(22f, 4f, 22f, 40f); tri(17f, 12f, 7f, 32f, 17f, 32f); tri(27f, 12f, 37f, 32f, 27f, 32f) }
            Guide.Horizontal -> { line(4f, 22f, 40f, 22f); tri(12f, 17f, 32f, 17f, 22f, 7f); tri(12f, 27f, 32f, 27f, 22f, 37f) }
            Guide.Quadrant -> {
                line(22f, 4f, 22f, 40f); line(4f, 22f, 40f, 22f)
                listOf(12f to 12f, 32f to 12f, 12f to 32f, 32f to 32f).forEach { (x, y) -> drawCircle(color, 4f * k, Offset(x * k, y * k), style = st) }
            }
            Guide.Radial -> { line(22f, 4f, 22f, 40f); line(4f, 22f, 40f, 22f); line(9f, 9f, 35f, 35f); line(35f, 9f, 9f, 35f); drawCircle(color, 3f * k, Offset(22f * k, 22f * k)) }
            Guide.Face -> {
                drawOval(color, Offset(9f * k, 5f * k), Size(26f * k, 34f * k), style = st)
                line(22f, 3f, 22f, 41f)
                line(9f, 19f, 35f, 19f)
                line(9f, 28f, 35f, 28f)
            }
        }
    }
}

/** Opened by holding the Mirror button: pick how strokes are repeated. */
@Composable
fun MirrorPopup(st: DrawState, modifier: Modifier = Modifier) {
    val c = Blush.colors
    Column(modifier.verticalScroll(rememberScrollState()).padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt("Drawing guide", BlushType.d3, Modifier.weight(1f))
            IconBtn("Close", BlushIcons.Close, { st.mirrorOpen = false })
        }
        Guide.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                row.forEach { g ->
                    val on = st.guide == g
                    val shape = RoundedCornerShape(Corner.m)
                    Column(
                        Modifier.weight(1f).height(88.dp).clip(shape).background(if (on) c.accSoft else c.field)
                            .then(if (on) Modifier.border(1.5.dp, c.acc, shape) else Modifier)
                            .pressable(g.label, { st.pick(g) }, role = Role.RadioButton, isSelected = on)
                            .padding(Space.xxs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
                    ) {
                        GuideGlyph(g, if (on) c.acc else c.ink)
                        Txt(g.label, BlushType.t4, color = if (on) c.acc else c.ink, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
        if (st.guide == Guide.Vertical || st.guide == Guide.Horizontal || st.guide == Guide.Quadrant) {
            SliderRow(
                "Axis position", if (st.axis == 0.5f) I18n.t("Center") else "${(st.axis * 100).roundToInt()}%",
                st.axis, { st.axis = if (abs(it - 0.5f) < 0.03f) 0.5f else it },
            )
        }
        if (st.guide == Guide.Radial) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt("Segments", BlushType.t1, Modifier.weight(1f))
                IconBtn("Fewer segments", BlushIcons.Minus, { st.radial = (st.radial - 1).coerceAtLeast(3) }, enabled = st.radial > 3)
                Txt("${st.radial}", BlushType.t1, Modifier.width(32.dp), textAlign = TextAlign.Center)
                IconBtn("More segments", BlushIcons.Plus, { st.radial = (st.radial + 1).coerceAtMost(16) }, enabled = st.radial < 16)
            }
        }
        Txt("Draw on one side and the other follows. Drag the dashed line to move the axis.", BlushType.t3)
    }
}
