package com.blushstudio.draw.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import com.blushstudio.draw.ui.kit.card
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Txt
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** A page with a pen drawing a flowing line on the left while the right side copies it, looping. */
@Composable
fun MirrorDemo(modifier: Modifier = Modifier) {
    val c = Blush.colors
    val t by rememberInfiniteTransition(label = "mirror").animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier.fillMaxWidth().height(190.dp)) {
        val pad = 6.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        drawRoundRect(c.paper, Offset(pad, pad), Size(w, h), CornerRadius(22.dp.toPx()))
        drawRoundRect(c.hair, Offset(pad, pad), Size(w, h), CornerRadius(22.dp.toPx()), style = Stroke(1.dp.toPx()))
        val cx = pad + w / 2
        drawLine(c.acc.copy(alpha = 0.55f), Offset(cx, pad + 14.dp.toPx()), Offset(cx, pad + h - 14.dp.toPx()), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f)))
        // the line she draws: a ribbon that swings out and back
        fun point(s: Float): Offset {
            val x = pad + w * (0.46f - 0.38f * s * (1f - 0.45f * s))
            val y = pad + h * (0.80f - 0.64f * s + 0.10f * sin(s * 2f * PI.toFloat() * 1.5f))
            return Offset(x, y)
        }
        val head = (t / 0.82f).coerceIn(0f, 1f)
        val fade = if (t > 0.86f) 1f - (t - 0.86f) / 0.14f else 1f
        val steps = (head * 90).toInt().coerceAtLeast(2)
        val left = Path()
        val right = Path()
        for (i in 0..steps) {
            val p = point(i / 90f)
            val m = Offset(2 * cx - p.x, p.y)
            if (i == 0) { left.moveTo(p.x, p.y); right.moveTo(m.x, m.y) } else { left.lineTo(p.x, p.y); right.lineTo(m.x, m.y) }
        }
        val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(left, c.acc.copy(alpha = 0.9f * fade), style = line)
        drawPath(right, c.acc.copy(alpha = 0.9f * fade), style = line)
        if (t < 0.86f) {
            val p = point(head)
            drawCircle(Color.White, 11.dp.toPx(), p)
            drawCircle(c.acc, 6.dp.toPx(), p)
            val m = Offset(2 * cx - p.x, p.y)
            drawCircle(c.acc.copy(alpha = 0.35f), 11.dp.toPx(), m)
        }
    }
}

/** Two, three and four fingers tapping in turn, each with what it does. */
@Composable
fun GestureDemo(modifier: Modifier = Modifier) {
    val c = Blush.colors
    val t by rememberInfiniteTransition(label = "fingers").animateFloat(0f, 3f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val active = floor(t).toInt().coerceIn(0, 2)
    val local = t - floor(t)
    val pulse = if (local < 0.5f) local * 2f else (1f - local) * 2f
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        listOf(2 to "Undo", 3 to "Redo", 4 to "Full screen").forEachIndexed { i, (n, label) ->
            val on = i == active
            Box(Modifier.weight(1f).height(144.dp).card(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Canvas(Modifier.size(78.dp, 62.dp)) {
                        val gap = size.width / n
                        for (k in 0 until n) {
                            val ctr = Offset(gap * (k + 0.5f), size.height * (0.5f + 0.12f * (if (k % 2 == 0) 1 else -1) * 0.4f))
                            val r = 9.dp.toPx() * (if (on) 1f - 0.18f * pulse else 1f)
                            if (on) drawCircle(c.acc.copy(alpha = 0.25f * (1f - pulse) + 0.1f), r + 9.dp.toPx() * pulse, ctr)
                            drawCircle(if (on) c.acc else c.ink2.copy(alpha = 0.35f), r, ctr)
                        }
                    }
                    Txt(label, BlushType.t4, color = if (on) c.acc else c.ink2, maxLines = 1)
                }
            }
        }
    }
}

/** The tool dock, choosing one tool after another. */
@Composable
fun ToolsDemo(modifier: Modifier = Modifier) {
    val c = Blush.colors
    val tools = listOf(BlushIcons.Brush to "Brush", BlushIcons.Eraser to "Eraser", BlushIcons.Shapes to "Shapes", BlushIcons.Sticker to "Stickers")
    var sel by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1400); sel = (sel + 1) % tools.size } }
    Column(modifier.fillMaxWidth().card().padding(Space.m), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(200.dp, 64.dp)) {
                val w = size.width
                val h = size.height
                when (sel) {
                    0 -> drawPath(Path().apply { moveTo(w * .08f, h * .7f); cubicTo(w * .3f, -h * .1f, w * .6f, h * 1.2f, w * .92f, h * .3f) }, c.acc, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                    1 -> {
                        drawLine(c.ink, Offset(w * .08f, h / 2), Offset(w * .36f, h / 2), 12.dp.toPx(), StrokeCap.Round)
                        drawLine(c.ink, Offset(w * .66f, h / 2), Offset(w * .92f, h / 2), 12.dp.toPx(), StrokeCap.Round)
                        drawCircle(c.ink2, h * .34f, Offset(w * .51f, h / 2), style = Stroke(1.5.dp.toPx()))
                    }
                    2 -> {
                        val line = Stroke(3.dp.toPx(), join = StrokeJoin.Round)
                        drawRect(c.acc, Offset(w * .08f, h * .12f), Size(h * .76f, h * .76f), style = line)
                        drawPath(Path().apply { moveTo(w * .5f, h * .1f); lineTo(w * .62f, h * .9f); lineTo(w * .38f, h * .9f); close() }, c.acc, style = line)
                        drawCircle(c.acc, h * .38f, Offset(w * .81f, h / 2), style = line)
                    }
                    else -> {
                        val line = Stroke(3.dp.toPx(), join = StrokeJoin.Round)
                        listOf(.2f, .5f, .8f).forEach { x ->
                            val p = Path()
                            for (i in 0 until 10) {
                                val a = -PI / 2 + i * PI / 5
                                val r = h * (if (i % 2 == 0) .45f else .2f)
                                val px = w * x + (kotlin.math.cos(a) * r).toFloat()
                                val py = h / 2 + (kotlin.math.sin(a) * r).toFloat()
                                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                            }
                            p.close()
                            drawPath(p, c.acc, style = line)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
            tools.forEachIndexed { i, (icon, label) ->
                val on = i == sel
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(Corner.s)).background(if (on) c.accSoft else c.surface).padding(vertical = Space.xs),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xxs),
                ) {
                    BlushIcon(icon, tint = if (on) c.acc else c.ink2, size = 22.dp)
                    Txt(label, BlushType.t4, color = if (on) c.acc else c.ink2, maxLines = 1)
                }
            }
        }
    }
}
