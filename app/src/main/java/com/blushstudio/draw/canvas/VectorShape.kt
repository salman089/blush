package com.blushstudio.draw.canvas

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One dot on a shape's outline: the curve runs through it, smoothly or with a corner. */
data class Node(val x: Float, val y: Float, val sharp: Boolean = false)

/** How a second colour is mixed into a shape. */
enum class Blend(val label: String) { None("No blend"), Down("Top to bottom"), Across("Side to side"), Middle("Middle out"), Cheeks("Cheeks") }

private val IDENTITY = listOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

/**
 * A shape that stays editable: its dots and its looks. Never changed in place, so undo only has to keep the old one.
 * [closed] shapes are filled; open ones are bendable lines. [paint] holds what was painted inside (256 px tiles),
 * placed on the canvas by [paintM].
 */
data class ShapeData(
    val nodes: List<Node>,
    val closed: Boolean = true,
    val color: Int,
    val color2: Int = 0xFFF28AA0.toInt(),
    val blend: Blend = Blend.None,
    val line: Float = 6f,
    val outline: Boolean = false,
    val lineColor: Int = 0xFF3A2028.toInt(),
    val shade: Boolean = false,
    val shine: Boolean = false,
    val taper: Boolean = false,
    /** pieces of one ready part move together */
    val group: String? = null,
    val paint: Map<Int, Bitmap> = emptyMap(),
    val paintM: List<Float> = IDENTITY,
) {
    fun paintMatrix() = Matrix().apply { setValues(paintM.toFloatArray()) }

    /** The same shape moved, resized or turned by [m]. [lineScale] thickens or thins the lines with it. */
    fun moved(m: Matrix, lineScale: Float = 1f): ShapeData {
        val pts = FloatArray(nodes.size * 2)
        nodes.forEachIndexed { i, n -> pts[i * 2] = n.x; pts[i * 2 + 1] = n.y }
        m.mapPoints(pts)
        val pm = FloatArray(9)
        paintMatrix().apply { postConcat(m) }.getValues(pm)
        return copy(nodes = nodes.mapIndexed { i, n -> Node(pts[i * 2], pts[i * 2 + 1], n.sharp) }, line = line * lineScale, paintM = pm.toList())
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("nodes", JSONArray().apply { nodes.forEach { put(it.x.toDouble()); put(it.y.toDouble()); put(if (it.sharp) 1 else 0) } })
        put("closed", closed); put("color", color); put("color2", color2); put("blend", blend.name)
        put("line", line.toDouble()); put("outline", outline); put("lineColor", lineColor)
        put("shade", shade); put("shine", shine); put("taper", taper)
        group?.let { put("group", it) }
        put("paintM", JSONArray().apply { paintM.forEach { put(it.toDouble()) } })
    }

    companion object {
        fun fromJson(o: JSONObject, paint: Map<Int, Bitmap>): ShapeData? = runCatching {
            val n = o.getJSONArray("nodes")
            val m = o.optJSONArray("paintM")
            ShapeData(
                nodes = (0 until n.length() / 3).map { Node(n.getDouble(it * 3).toFloat(), n.getDouble(it * 3 + 1).toFloat(), n.getInt(it * 3 + 2) == 1) },
                closed = o.getBoolean("closed"), color = o.getInt("color"), color2 = o.getInt("color2"),
                blend = Blend.entries.firstOrNull { it.name == o.optString("blend") } ?: Blend.None,
                line = o.getDouble("line").toFloat(), outline = o.getBoolean("outline"), lineColor = o.getInt("lineColor"),
                shade = o.getBoolean("shade"), shine = o.getBoolean("shine"), taper = o.getBoolean("taper"),
                group = if (o.has("group")) o.getString("group") else null,
                paint = paint,
                paintM = if (m != null && m.length() == 9) (0 until 9).map { m.getDouble(it).toFloat() } else IDENTITY,
            )
        }.getOrNull()
    }
}

/** The curve through a shape's dots, hit testing, and turning a hand-drawn loop into dots. */
object Outlines {

    /** Segment [i] as a cubic: x0 y0, c1, c2, x1 y1. */
    fun segment(d: ShapeData, i: Int): FloatArray {
        val n = d.nodes.size
        fun at(k: Int) = d.nodes[if (d.closed) ((k % n) + n) % n else k.coerceIn(0, n - 1)]
        val a = at(i)
        val b = at(i + 1)
        val len = hypot(b.x - a.x, b.y - a.y) / 3f
        // the direction through a smooth dot is that of the line joining its two neighbours
        fun tangent(k: Int, p: Node, ox: Float, oy: Float): FloatArray {
            var tx = ox
            var ty = oy
            if (!p.sharp) {
                val before = at(k - 1)
                val after = at(k + 1)
                if (hypot(after.x - before.x, after.y - before.y) > 0.01f) { tx = after.x - before.x; ty = after.y - before.y }
            }
            val l = max(0.0001f, hypot(tx, ty))
            return floatArrayOf(tx / l * len, ty / l * len)
        }
        val t0 = tangent(i, a, b.x - a.x, b.y - a.y)
        val t1 = tangent(i + 1, b, b.x - a.x, b.y - a.y)
        return floatArrayOf(a.x, a.y, a.x + t0[0], a.y + t0[1], b.x - t1[0], b.y - t1[1], b.x, b.y)
    }

    fun segments(d: ShapeData): Int = if (d.nodes.size < 2) 0 else if (d.closed) d.nodes.size else d.nodes.size - 1

    fun path(d: ShapeData): Path {
        val p = Path()
        if (d.nodes.isEmpty()) return p
        p.moveTo(d.nodes[0].x, d.nodes[0].y)
        for (i in 0 until segments(d)) {
            val s = segment(d, i)
            p.cubicTo(s[2], s[3], s[4], s[5], s[6], s[7])
        }
        if (d.closed) p.close()
        return p
    }

    fun bounds(d: ShapeData): RectF = RectF().also { path(d).computeBounds(it, true) }

    private const val STEPS = 16

    /** Points along the outline, [STEPS] to a segment. */
    private fun sample(d: ShapeData): FloatArray {
        val count = segments(d)
        val out = FloatArray((count * STEPS + 1) * 2)
        var k = 0
        for (i in 0 until count) {
            val s = segment(d, i)
            val from = if (i == 0) 0 else 1
            for (j in from..STEPS) {
                val t = j / STEPS.toFloat()
                val u = 1f - t
                out[k++] = u * u * u * s[0] + 3 * u * u * t * s[2] + 3 * u * t * t * s[4] + t * t * t * s[6]
                out[k++] = u * u * u * s[1] + 3 * u * u * t * s[3] + 3 * u * t * t * s[5] + t * t * t * s[7]
            }
        }
        return out
    }

    class Near(val segment: Int, val x: Float, val y: Float, val distance: Float)

    /** The closest point of the outline to (x, y). */
    fun nearest(d: ShapeData, x: Float, y: Float): Near? {
        if (segments(d) == 0) return null
        val p = sample(d)
        var best: Near? = null
        var i = 0
        while (i + 3 < p.size) {
            val dx = p[i + 2] - p[i]
            val dy = p[i + 3] - p[i + 1]
            val l = dx * dx + dy * dy
            val t = if (l < 1e-6f) 0f else (((x - p[i]) * dx + (y - p[i + 1]) * dy) / l).coerceIn(0f, 1f)
            val cx = p[i] + dx * t
            val cy = p[i + 1] + dy * t
            val dist = hypot(x - cx, y - cy)
            if (best == null || dist < best.distance) best = Near((i / 2) / STEPS, cx, cy, dist)
            i += 2
        }
        return best
    }

    /** Is (x, y) on this shape: inside a filled one, or within [reach] of a line? */
    fun hit(d: ShapeData, x: Float, y: Float, reach: Float): Boolean {
        if (d.closed) {
            val p = sample(d)
            var inside = false
            var j = p.size - 2
            var i = 0
            while (i < p.size) {
                if ((p[i + 1] > y) != (p[j + 1] > y) && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) inside = !inside
                j = i
                i += 2
            }
            return inside
        }
        return (nearest(d, x, y)?.distance ?: return false) <= reach + d.line / 2f
    }

    /** Adds a dot on segment [seg] at (x, y) and returns the new list; the dot lands at seg + 1. */
    fun insert(d: ShapeData, seg: Int, x: Float, y: Float): ShapeData =
        d.copy(nodes = d.nodes.toMutableList().apply { add(seg + 1, Node(x, y)) })

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float): List<Node> = List(8) {
        val a = it * PI / 4 - PI / 2
        // eight dots on the circle give a truly round curve
        Node(cx + (cos(a) * rx).toFloat(), cy + (sin(a) * ry).toFloat())
    }

    /**
     * Dots for a hand-drawn stroke ([p] is x, y, x, y ...). A loop that is nearly a circle or oval becomes a clean one;
     * anything else keeps its own form, smoothed, with corners where it really turned.
     */
    fun fromStroke(p: FloatArray, closed: Boolean): List<Node>? {
        val raw = resample(p) ?: return null
        val n = raw.size / 2
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until n) { minX = min(minX, raw[i * 2]); maxX = max(maxX, raw[i * 2]); minY = min(minY, raw[i * 2 + 1]); maxY = max(maxY, raw[i * 2 + 1]) }
        val size = max(maxX - minX, maxY - minY)
        if (size < 12f) return null
        if (closed) {
            val cx = (minX + maxX) / 2
            val cy = (minY + maxY) / 2
            var rx = (maxX - minX) / 2
            var ry = (maxY - minY) / 2
            val gap = hypot(raw[0] - raw[n * 2 - 2], raw[1] - raw[n * 2 - 1])
            if (rx > size * 0.12f && ry > size * 0.12f && gap < size * 0.35f) {
                var err = 0f
                var worst = 0f
                for (i in 0 until n) {
                    val e = abs(sqrt(((raw[i * 2] - cx) / rx).pow(2) + ((raw[i * 2 + 1] - cy) / ry).pow(2)) - 1f)
                    err += e
                    worst = max(worst, e)
                }
                if (err / n < 0.075f && worst < 0.2f) {
                    if (abs(rx - ry) < max(rx, ry) * 0.12f) { val m = (rx + ry) / 2; rx = m; ry = m }
                    return ellipse(cx, cy, rx, ry)
                }
            }
        }
        var eps = max(2f, size * 0.016f)
        var keep = simplify(raw, eps, closed)
        while (keep.size > 18) { eps *= 1.35f; keep = simplify(raw, eps, closed) }
        val least = if (closed) 5 else 3
        if (keep.size < least) keep = (0 until least).map { it * (if (closed) n / least else (n - 1) / (least - 1)) }.distinct()
        // a corner is where the stroke itself turns sharply, judged a little way either side of the dot
        val arm = max(2, (size * 0.05f / STEP).toInt())
        return keep.map { i ->
            fun at(k: Int) = (if (closed) ((k % n) + n) % n else k.coerceIn(0, n - 1)) * 2
            val a = at(i - arm)
            val b = at(i)
            val c = at(i + arm)
            val ux = raw[b] - raw[a]; val uy = raw[b + 1] - raw[a + 1]
            val vx = raw[c] - raw[b]; val vy = raw[c + 1] - raw[b + 1]
            val len = hypot(ux, uy) * hypot(vx, vy)
            val turn = if (len < 1e-3f) 0f else acos(((ux * vx + uy * vy) / len).coerceIn(-1f, 1f))
            Node(raw[b], raw[b + 1], turn > 1.05f)
        }
    }

    private const val STEP = 3f

    /** A stroke that runs from one end to the other without leaving the straight path between them. */
    fun isStraight(p: FloatArray): Boolean {
        if (p.size < 4) return false
        val ex = p[p.size - 2] - p[0]
        val ey = p[p.size - 1] - p[1]
        val long = hypot(ex, ey)
        if (long < 12f) return false
        for (i in 0 until p.size / 2) if (abs((p[i * 2] - p[0]) * ey - (p[i * 2 + 1] - p[1]) * ex) / long > long * 0.08f) return false
        return true
    }

    /** Evenly spaced, gently smoothed points. */
    private fun resample(p: FloatArray): FloatArray? {
        if (p.size < 6) return null
        val out = ArrayList<Float>(p.size)
        out.add(p[0]); out.add(p[1])
        var lx = p[0]
        var ly = p[1]
        var i = 2
        while (i < p.size) {
            var d = hypot(p[i] - lx, p[i + 1] - ly)
            while (d >= STEP) {
                lx += (p[i] - lx) / d * STEP
                ly += (p[i + 1] - ly) / d * STEP
                out.add(lx); out.add(ly)
                d = hypot(p[i] - lx, p[i + 1] - ly)
            }
            i += 2
        }
        if (out.size < 8) return null
        val a = out.toFloatArray()
        repeat(3) {
            val b = a.copyOf()
            var k = 2
            while (k < a.size - 2) {
                a[k] = (b[k - 2] + b[k] * 2 + b[k + 2]) / 4f
                a[k + 1] = (b[k - 1] + b[k + 1] * 2 + b[k + 3]) / 4f
                k += 2
            }
        }
        return a
    }

    /** Ramer-Douglas-Peucker: the indices of the points that matter. */
    private fun simplify(p: FloatArray, eps: Float, closed: Boolean): List<Int> {
        val n = p.size / 2
        val kept = BooleanArray(n)
        fun walk(from: Int, to: Int) {
            var best = -1
            var far = eps
            val dx = p[to * 2] - p[from * 2]
            val dy = p[to * 2 + 1] - p[from * 2 + 1]
            val len = hypot(dx, dy)
            for (i in from + 1 until to) {
                val d = if (len < 1e-3f) hypot(p[i * 2] - p[from * 2], p[i * 2 + 1] - p[from * 2 + 1])
                else abs(dx * (p[from * 2 + 1] - p[i * 2 + 1]) - (p[from * 2] - p[i * 2]) * dy) / len
                if (d > far) { far = d; best = i }
            }
            if (best >= 0) { kept[best] = true; walk(from, best); walk(best, to) }
        }
        kept[0] = true
        if (closed) {
            // split at the point farthest from the start, or a loop would look like a single point
            var far = 0
            var best = 0f
            for (i in 1 until n) {
                val d = hypot(p[i * 2] - p[0], p[i * 2 + 1] - p[1])
                if (d > best) { best = d; far = i }
            }
            kept[far] = true
            walk(0, far)
            walk(far, n - 1)
            // the pen lifted near where it started: one dot there is enough
            if (hypot(p[n * 2 - 2] - p[0], p[n * 2 - 1] - p[1]) > eps * 4) kept[n - 1] = true
        } else {
            kept[n - 1] = true
            walk(0, n - 1)
        }
        return (0 until n).filter { kept[it] }
    }
}

/** Draws an editable shape. The same code paints the live preview and the saved pixels. */
object ShapeRenderer {
    private val atop = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }

    private fun atopFill() = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }

    /** A warmer, deeper version of a colour: what its shadow looks like. */
    fun shadowOf(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = (hsv[1] * 1.15f + 0.08f).coerceAtMost(1f)
        hsv[2] *= 0.72f
        return Color.HSVToColor(hsv)
    }

    private fun clear(color: Int) = color and 0x00FFFFFF

    private fun solid(color: Int) = color or (0xFF shl 24)

    /** [wet] draws a stroke in progress on top of the paint inside, so it is kept inside the shape too. */
    fun draw(c: Canvas, d: ShapeData, wet: ((Canvas) -> Unit)? = null) {
        if (d.nodes.size < 2) return
        val path = Outlines.path(d)
        if (!d.closed) {
            line(c, path, d, solid(d.color))
            return
        }
        val b = RectF()
        path.computeBounds(b, true)
        val w = max(1f, b.width())
        val h = max(1f, b.height())
        val size = max(w, h)
        val all = RectF(b).apply { inset(-2f, -2f) }
        val layer = c.saveLayer(all, null)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = solid(d.color) }
        val one = solid(d.color)
        val two = solid(d.color2)
        fill.shader = when (d.blend) {
            Blend.Down -> LinearGradient(0f, b.top + h * .1f, 0f, b.bottom - h * .1f, one, two, Shader.TileMode.CLAMP)
            Blend.Across -> LinearGradient(b.left + w * .1f, 0f, b.right - w * .1f, 0f, one, two, Shader.TileMode.CLAMP)
            Blend.Middle -> RadialGradient(b.centerX(), b.centerY(), size * .62f, one, two, Shader.TileMode.CLAMP)
            else -> null
        }
        c.drawPath(path, fill)

        if (d.blend == Blend.Cheeks) {
            val r = w * 0.2f
            for (fx in floatArrayOf(0.26f, 0.74f)) {
                val x = b.left + w * fx
                val y = b.top + h * 0.63f
                val p = atopFill().apply { shader = RadialGradient(x, y, r, intArrayOf(two, clear(two) or (0xB0 shl 24), clear(two)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP) }
                c.drawCircle(x, y, r, p)
            }
        }

        if (d.paint.isNotEmpty() || wet != null) {
            val inside = c.saveLayer(all, atop)
            if (d.paint.isNotEmpty()) {
                c.save()
                c.concat(d.paintMatrix())
                val p = Paint(Paint.FILTER_BITMAP_FLAG)
                val dst = RectF()
                // tiles are numbered by the canvas they were painted on; the row width travels with each index
                for ((key, bmp) in d.paint) {
                    val x = (key and 0xFFFF) * TILE
                    val y = (key shr 16) * TILE
                    dst.set(x.toFloat(), y.toFloat(), (x + bmp.width).toFloat(), (y + bmp.height).toFloat())
                    c.drawBitmap(bmp, null, dst, p)
                }
                c.restore()
            }
            wet?.invoke(c)
            c.restoreToCount(inside)
        }

        if (d.shade) {
            // everything outside a copy of the shape nudged up and left, softened: a shadow along the lower right
            val outside = Path(path).apply { offset(-size * 0.07f, -size * 0.09f) }
            outside.addRect(b.left - size, b.top - size, b.right + size, b.bottom + size, Path.Direction.CW)
            outside.fillType = Path.FillType.EVEN_ODD
            val p = atopFill().apply {
                color = shadowOf(d.color)
                alpha = 170
                maskFilter = BlurMaskFilter(max(1f, size * 0.035f), BlurMaskFilter.Blur.NORMAL)
            }
            c.drawPath(outside, p)
        }

        if (d.shine) {
            val x = b.left + w * 0.36f
            val y = b.top + h * 0.22f
            val r = w * 0.3f
            c.save()
            c.rotate(-24f, x, y)
            c.scale(1f, 0.55f, x, y)
            val white = 0x00FFFFFF
            c.drawCircle(x, y, r, atopFill().apply { shader = RadialGradient(x, y, r, intArrayOf(white or (0xC8 shl 24), white or (0x6E shl 24), white), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP) })
            c.restore()
        }
        c.restoreToCount(layer)

        if (d.outline) line(c, path, d.copy(taper = false), solid(d.lineColor))
    }

    private fun line(c: Canvas, path: Path, d: ShapeData, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = d.line
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        if (!d.taper) { c.drawPath(path, p); return }
        // thin at both ends, full in the middle, like a strand of hair or a lash
        p.style = Paint.Style.FILL
        val m = PathMeasure(path, false)
        val len = m.length
        if (len <= 0f) return
        val step = max(0.8f, d.line * 0.12f)
        val at = FloatArray(2)
        var s = 0f
        while (s <= len) {
            m.getPosTan(s, at, null)
            val k = sin(PI * (s / len)).toFloat().coerceAtLeast(0f).pow(0.6f)
            c.drawCircle(at[0], at[1], d.line / 2f * max(0.12f, k), p)
            s += step
        }
    }

    /** How far past its outline a shape can paint. */
    fun reach(d: ShapeData) = (if (!d.closed || d.outline) d.line / 2f else 0f) + 2f

    /** The shape as pixels: tiles for a canvas of this size, keyed like [TiledSurface]. */
    fun rasterize(d: ShapeData, into: TiledSurface): Map<Int, Bitmap> {
        val out = HashMap<Int, Bitmap>()
        if (d.nodes.size < 2) return out
        val b = Outlines.bounds(d).apply { inset(-reach(d), -reach(d)) }
        if (b.right <= 0f || b.bottom <= 0f || b.left >= into.width || b.top >= into.height) return out
        val c0 = (b.left / TILE).toInt().coerceIn(0, into.cols - 1)
        val c1 = (b.right / TILE).toInt().coerceIn(0, into.cols - 1)
        val r0 = (b.top / TILE).toInt().coerceIn(0, into.rows - 1)
        val r1 = (b.bottom / TILE).toInt().coerceIn(0, into.rows - 1)
        for (r in r0..r1) for (col in c0..c1) {
            val idx = r * into.cols + col
            val bmp = Bitmap.createBitmap(into.tileWidth(idx), into.tileHeight(idx), Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            cv.translate(-into.originX(idx).toFloat(), -into.originY(idx).toFloat())
            draw(cv, d)
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            if (px.any { it ushr 24 != 0 }) out[idx] = bmp else bmp.recycle()
        }
        return out
    }

    /** Key of a painted-inside tile: column in the low half, row in the high half, so it means the same on any canvas. */
    fun paintKey(col: Int, row: Int) = (row shl 16) or col
}
