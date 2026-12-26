package com.blushstudio.draw.canvas

import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

enum class ShapeKind(val label: String) {
    Rectangle("Rectangle"), Rounded("Soft box"), Ellipse("Circle"), Triangle("Triangle"), RightTriangle("Right triangle"),
    Diamond("Diamond"), Pentagon("Pentagon"), Hexagon("Hexagon"), Star("Star"), Heart("Heart"), Line("Line"), Arrow("Arrow");

    /** Lines and arrows have no inside: they are always drawn as strokes. */
    val open: Boolean get() = this == Line || this == Arrow
}

/** Outline = just the edge. Filled = solid. Cutout = takes that shape away from the layer. */
enum class ShapeStyle(val label: String) { Outline("Outline"), Filled("Filled"), Cutout("Cut out") }

/** Everything about the shape tool for one drag. [width] is the line width in canvas pixels. */
class ShapeOptions(val kind: ShapeKind, val style: ShapeStyle, val width: Float, val proportional: Boolean)

/** What the shape pen is set to: a filled shape or a bendable line, its colour and line width. */
class ShapePen(val closed: Boolean, val color: Int, val line: Float)

object Shapes {

    /** The shape dragged from (x0, y0) to (x1, y1). With [proportional] boxes become square and lines snap to 45 degree steps. */
    fun path(kind: ShapeKind, x0: Float, y0: Float, x1: Float, y1: Float, proportional: Boolean, width: Float): Path {
        var ex = x1
        var ey = y1
        if (proportional) {
            if (kind.open) {
                val len = hypot(x1 - x0, y1 - y0)
                val step = PI / 4
                val a = round(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble()) / step) * step
                ex = x0 + (cos(a) * len).toFloat()
                ey = y0 + (sin(a) * len).toFloat()
            } else {
                val side = max(abs(x1 - x0), abs(y1 - y0))
                ex = x0 + if (x1 >= x0) side else -side
                ey = y0 + if (y1 >= y0) side else -side
            }
        }
        val p = Path()
        if (kind.open) {
            p.moveTo(x0, y0)
            p.lineTo(ex, ey)
            if (kind == ShapeKind.Arrow) {
                val len = hypot(ex - x0, ey - y0)
                val head = min(len * 0.6f, max(width * 4f, len * 0.14f))
                val a = atan2(ey - y0, ex - x0)
                val spread = (PI / 7).toFloat()
                p.moveTo(ex - head * cos(a - spread), ey - head * sin(a - spread))
                p.lineTo(ex, ey)
                p.lineTo(ex - head * cos(a + spread), ey - head * sin(a + spread))
            }
            return p
        }
        val r = RectF(min(x0, ex), min(y0, ey), max(x0, ex), max(y0, ey))
        val w = r.width()
        val h = r.height()
        fun poly(vararg unit: Float) {
            for (i in unit.indices step 2) {
                val x = r.left + unit[i] * w
                val y = r.top + unit[i + 1] * h
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
        }
        /** corners of a regular figure, stretched to fill the box */
        fun regular(corners: Int, inner: Float) {
            val n = if (inner < 1f) corners * 2 else corners
            val xs = FloatArray(n)
            val ys = FloatArray(n)
            for (i in 0 until n) {
                val a = -PI / 2 + i * 2 * PI / n
                val rad = if (inner < 1f && i % 2 == 1) inner else 1f
                xs[i] = (cos(a) * rad).toFloat()
                ys[i] = (sin(a) * rad).toFloat()
            }
            val left = xs.min()
            val top = ys.min()
            val spanX = xs.max() - left
            val spanY = ys.max() - top
            val unit = FloatArray(n * 2)
            for (i in 0 until n) { unit[i * 2] = (xs[i] - left) / spanX; unit[i * 2 + 1] = (ys[i] - top) / spanY }
            poly(*unit)
        }
        when (kind) {
            ShapeKind.Rectangle -> p.addRect(r, Path.Direction.CW)
            ShapeKind.Rounded -> { val c = min(w, h) * 0.18f; p.addRoundRect(r, c, c, Path.Direction.CW) }
            ShapeKind.Ellipse -> p.addOval(r, Path.Direction.CW)
            ShapeKind.Triangle -> poly(0.5f, 0f, 1f, 1f, 0f, 1f)
            ShapeKind.RightTriangle -> poly(0f, 0f, 1f, 1f, 0f, 1f)
            ShapeKind.Diamond -> poly(0.5f, 0f, 1f, 0.5f, 0.5f, 1f, 0f, 0.5f)
            ShapeKind.Pentagon -> regular(5, 1f)
            ShapeKind.Hexagon -> regular(6, 1f)
            ShapeKind.Star -> regular(5, 0.42f)
            ShapeKind.Heart -> {
                fun x(u: Float) = r.left + u * w
                fun y(v: Float) = r.top + v * h
                p.moveTo(x(0.5f), y(1f))
                p.cubicTo(x(0.2f), y(0.78f), x(0f), y(0.56f), x(0f), y(0.3f))
                p.cubicTo(x(0f), y(0.12f), x(0.13f), y(0f), x(0.28f), y(0f))
                p.cubicTo(x(0.38f), y(0f), x(0.46f), y(0.06f), x(0.5f), y(0.16f))
                p.cubicTo(x(0.54f), y(0.06f), x(0.62f), y(0f), x(0.72f), y(0f))
                p.cubicTo(x(0.87f), y(0f), x(1f), y(0.12f), x(1f), y(0.3f))
                p.cubicTo(x(1f), y(0.56f), x(0.8f), y(0.78f), x(0.5f), y(1f))
                p.close()
            }
            ShapeKind.Line, ShapeKind.Arrow -> Unit
        }
        return p
    }
}
