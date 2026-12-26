package com.blushstudio.draw.canvas

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/**
 * The hands of the shape editor: the dots on the outline, the resize and turn handles around it, and what dragging each
 * of them does. [toScreen] is the view's canvas-to-screen matrix.
 */
class ShapeEditor(private val density: Float, private val toScreen: Matrix) {
    private enum class Drag { None, Dot, Move, Size, Turn }

    private var drag = Drag.None
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var added = false
    /** a touch on the outline that becomes a new dot if the finger lifts without dragging */
    private var tapped: ShapeData? = null
    private var tappedDot = -1

    private var start: Map<Layer, ShapeData> = emptyMap()
    private var piece: Layer? = null
    private var dot = -1
    private var partner = -1
    private var box = RectF()
    private var side = -1

    private val inverse = Matrix()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accent = 0xFFA81D53.toInt()

    /** x, y fractions of the box: corners and side middles, clockwise from top left. */
    private val at = floatArrayOf(0f, 0f, .5f, 0f, 1f, 0f, 1f, .5f, 1f, 1f, .5f, 1f, 0f, 1f, 0f, .5f)
    private val grips = FloatArray(16)
    private val turn = FloatArray(4)
    private val mover = FloatArray(4)

    private fun toCanvas(x: Float, y: Float): FloatArray {
        toScreen.invert(inverse)
        return floatArrayOf(x, y).also { inverse.mapPoints(it) }
    }

    private fun screenScale(): Float {
        val v = floatArrayOf(1f, 0f)
        toScreen.mapVectors(v)
        return max(1e-4f, hypot(v[0], v[1]))
    }

    private fun unionOf(layers: List<Layer>): RectF {
        val all = RectF()
        for (l in layers) l.shape?.let { all.union(Outlines.bounds(it)) }
        return all
    }

    /** The box sits a little outside the shape, so its handles never lie on top of the dots. */
    private fun placeHandles(b: RectF) {
        val pad = 24 * density / screenScale()
        val least = 40 * density / screenScale()
        val w = max(b.width(), least) + pad * 2
        val h = max(b.height(), least) + pad * 2
        for (i in 0 until 8) {
            grips[i * 2] = b.centerX() - w / 2 + w * at[i * 2]
            grips[i * 2 + 1] = b.centerY() - h / 2 + h * at[i * 2 + 1]
        }
        toScreen.mapPoints(grips)
        // the turning handle stands off the top edge
        val dx = grips[2] - (grips[10])
        val dy = grips[3] - (grips[11])
        val l = max(1e-3f, hypot(dx, dy))
        turn[0] = grips[2] + dx / l * 34 * density
        turn[1] = grips[3] + dy / l * 34 * density
        turn[2] = grips[2]
        turn[3] = grips[3]
        // and the moving handle the same way off the bottom edge
        mover[0] = grips[10] - dx / l * 34 * density
        mover[1] = grips[11] - dy / l * 34 * density
        mover[2] = grips[10]
        mover[3] = grips[11]
    }

    /** Too small on screen for its dots to be told apart: dragging it can only mean moving it. */
    private fun tiny(d: ShapeData): Boolean {
        val b = Outlines.bounds(d)
        return max(b.width(), b.height()) * screenScale() < 90 * density
    }

    private fun dotsOnScreen(d: ShapeData): FloatArray {
        val p = FloatArray(d.nodes.size * 2)
        d.nodes.forEachIndexed { i, n -> p[i * 2] = n.x; p[i * 2 + 1] = n.y }
        toScreen.mapPoints(p)
        return p
    }

    /** A touch at screen (x, y). False when it lands away from the shape, so the view can do something else with it. */
    fun down(engine: CanvasEngine, x: Float, y: Float): Boolean {
        val s = engine.editing ?: return false
        val current = s.piece ?: return false
        val data = current.shape ?: return false
        drag = Drag.None
        moved = false
        added = false
        side = -1
        tapped = null
        downX = x
        downY = y
        box = unionOf(s.targets)
        placeHandles(box)

        // 1. the handles that stand away from the shape
        if (hypot(x - mover[0], y - mover[1]) < 24 * density) { s.dot = -1; begin(engine, Drag.Move, current); return true }
        if (hypot(x - turn[0], y - turn[1]) < 24 * density) { begin(engine, Drag.Turn, current); return true }

        // 2. a dot of the selected piece
        val small = tiny(data)
        val bounds = Outlines.bounds(data)
        val thin = data.closed && minOf(bounds.width(), bounds.height()) * screenScale() < 48 * density
        val dots = dotsOnScreen(data)
        var near = (if (thin) 16 else 22) * density
        var hit = -1
        if (!small) for (i in data.nodes.indices) {
            val d = hypot(x - dots[i * 2], y - dots[i * 2 + 1])
            if (d < near) { near = d; hit = i }
        }
        if (hit >= 0) {
            begin(engine, Drag.Dot, current)
            dot = hit
            s.dot = hit
            return true
        }

        // 3. the handles around it
        near = 22 * density
        for (i in 0 until 8) {
            val d = hypot(x - grips[i * 2], y - grips[i * 2 + 1])
            if (d < near) { near = d; side = i }
        }
        if (side >= 0) { begin(engine, Drag.Size, current); return true }

        val p = toCanvas(x, y)
        // 4. anywhere else on it, the line included, drags the whole thing; a tap on the line adds a dot
        val n = Outlines.nearest(data, p[0], p[1])
        val onLine = n != null && n.distance * screenScale() < (if (data.closed) 15 else 28) * density
        val under = s.members.sortedBy { engine.layers.indexOf(it) }.firstOrNull { l -> l.shape?.let { Outlines.hit(it, p[0], p[1], 14 * density / screenScale()) } == true }
        // something little is hard to hit exactly: its whole dashed box counts
        val little = max(box.width(), box.height()) * screenScale() < 120 * density
        val room = RectF(box).apply { inset(-24 * density / screenScale(), -24 * density / screenScale()) }
        val target = when {
            under != null -> under
            onLine || (little && room.contains(p[0], p[1])) -> current
            else -> return false
        }
        if (target !== current) { s.piece = target; engine.active = engine.layers.indexOf(target) }
        s.dot = -1
        begin(engine, Drag.Move, target)
        box = unionOf(s.targets)
        if (target === current && onLine && !small) {
            tapped = Outlines.insert(data, n!!.segment, n.x, n.y)
            tappedDot = n.segment + 1
        }
        return true
    }

    private fun begin(engine: CanvasEngine, what: Drag, current: Layer) {
        val s = engine.editing ?: return
        drag = what
        piece = current
        partner = -1
        engine.checkpoint()
        start = s.members.mapNotNull { l -> l.shape?.let { l to it } }.toMap()
    }

    fun move(engine: CanvasEngine, x: Float, y: Float) {
        val s = engine.editing ?: return
        if (drag == Drag.None) return
        if (!moved) {
            // a wobble while tapping is not a drag
            if (hypot(x - downX, y - downY) < (if (tapped != null) 8 else 4) * density) return
            moved = true
            tapped = null
            if (drag == Drag.Dot && s.bothSides) findPartner(engine)
        }
        val from = toCanvas(downX, downY)
        val to = toCanvas(x, y)
        val dx = to[0] - from[0]
        val dy = to[1] - from[1]
        when (drag) {
            Drag.Dot -> moveDot(engine, dx, dy)
            Drag.Move -> transform(engine, s, Matrix().apply { setTranslate(dx, dy) }, 1f)
            Drag.Turn -> {
                val cx = box.centerX()
                val cy = box.centerY()
                var a = Math.toDegrees((atan2(to[1] - cy, to[0] - cx) - atan2(from[1] - cy, from[0] - cx)).toDouble()).toFloat()
                if (abs(a % 90f) < 3f) a -= a % 90f
                transform(engine, s, Matrix().apply { setRotate(a, cx, cy) }, 1f)
            }
            Drag.Size -> {
                val fx = at[side * 2]
                val fy = at[side * 2 + 1]
                val w = max(1f, box.width())
                val h = max(1f, box.height())
                val ax = box.left + w * (1f - fx)
                val ay = box.top + h * (1f - fy)
                val ex = w * (2f * fx - 1f)
                val ey = h * (2f * fy - 1f)
                var sx = 1f
                var sy = 1f
                var lines = 1f
                if (fx != .5f && fy != .5f) {
                    sx = (((ex + dx) * ex + (ey + dy) * ey) / (ex * ex + ey * ey)).coerceIn(0.05f, 20f)
                    sy = sx
                    lines = sx
                } else if (fx != .5f) sx = ((ex + dx) / ex).coerceIn(0.05f, 20f)
                else sy = ((ey + dy) / ey).coerceIn(0.05f, 20f)
                transform(engine, s, Matrix().apply { setScale(sx, sy, ax, ay) }, lines)
            }
            Drag.None -> Unit
        }
    }

    private fun transform(engine: CanvasEngine, s: CanvasEngine.ShapeSession, m: Matrix, lines: Float) {
        for (l in s.targets) start[l]?.let { engine.setShape(l, it.moved(m, lines)) }
    }

    /** The dot across from the one being dragged, made if the outline has none there. */
    private fun findPartner(engine: CanvasEngine) {
        val l = piece ?: return
        var d = start[l] ?: return
        val b = Outlines.bounds(d)
        val axis = b.centerX()
        val me = d.nodes[dot]
        val mirrorX = 2 * axis - me.x
        val reach = max(b.width(), b.height()) * 0.1f
        // on the middle line: it only moves up and down
        if (abs(me.x - axis) < reach * 0.5f) { partner = dot; return }
        var best = -1
        var bestD = reach
        d.nodes.forEachIndexed { i, n ->
            val dist = hypot(n.x - mirrorX, n.y - me.y)
            if (i != dot && dist < bestD) { bestD = dist; best = i }
        }
        if (best < 0) {
            val n = Outlines.nearest(d, mirrorX, me.y) ?: return
            d = Outlines.insert(d, n.segment, n.x, n.y)
            best = n.segment + 1
            if (best <= dot) dot += 1
            engine.setShape(l, d)
            start = start + (l to d)
            engine.editing?.dot = dot
        }
        partner = best
    }

    private fun moveDot(engine: CanvasEngine, dx: Float, dy: Float) {
        val l = piece ?: return
        val d = start[l] ?: return
        val nodes = d.nodes.toMutableList()
        val me = nodes.getOrNull(dot) ?: return
        nodes[dot] = me.copy(x = me.x + if (partner == dot) 0f else dx, y = me.y + dy)
        if (partner >= 0 && partner != dot) nodes[partner] = nodes[partner].let { it.copy(x = it.x - dx, y = it.y + dy) }
        engine.setShape(l, d.copy(nodes = nodes))
    }

    fun up(engine: CanvasEngine) {
        val withDot = tapped
        val current = piece
        if (drag == Drag.Move && !moved && withDot != null && current != null) {
            engine.editing?.dot = tappedDot
            engine.setShape(current, withDot)
            added = true
        }
        tapped = null
        // nothing moved and nothing added: that was only a tap, so there is nothing to undo
        if (drag != Drag.None && !moved && !added) engine.dropCheckpoint()
        drag = Drag.None
    }

    /** A second finger arrived: undo what the first one did, the two will move the view instead. */
    fun abandon(engine: CanvasEngine) {
        tapped = null
        if (drag == Drag.None) return
        if (moved || added) engine.sessionUndo() else engine.dropCheckpoint()
        drag = Drag.None
    }

    fun draw(c: Canvas, engine: CanvasEngine) {
        val s = engine.editing ?: return
        val data = s.piece?.shape ?: return
        placeHandles(unionOf(s.targets))

        line.color = 0x99A81D53.toInt()
        line.strokeWidth = 1.2f * density
        line.pathEffect = DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
        c.drawPath(Path().apply { moveTo(grips[0], grips[1]); lineTo(grips[4], grips[5]); lineTo(grips[8], grips[9]); lineTo(grips[12], grips[13]); close() }, line)
        c.drawLine(turn[2], turn[3], turn[0], turn[1], line)
        line.pathEffect = null

        // the outline, so it can be seen even on its own colour
        val outline = Outlines.path(data).apply { transform(toScreen) }
        line.color = 0xCCFFFFFF.toInt()
        line.strokeWidth = 3f * density
        c.drawPath(outline, line)
        line.color = accent
        line.strokeWidth = 1.4f * density
        c.drawPath(outline, line)

        fill.color = 0xFFFFFFFF.toInt()
        line.strokeWidth = 1.6f * density
        for (i in 0 until 8) {
            val half = (if (i % 2 == 0) 6f else 5f) * density
            c.drawRoundRect(grips[i * 2] - half, grips[i * 2 + 1] - half, grips[i * 2] + half, grips[i * 2 + 1] + half, 2f * density, 2f * density, fill)
            c.drawRoundRect(grips[i * 2] - half, grips[i * 2 + 1] - half, grips[i * 2] + half, grips[i * 2 + 1] + half, 2f * density, 2f * density, line)
        }
        c.drawCircle(turn[0], turn[1], 9f * density, fill)
        c.drawCircle(turn[0], turn[1], 9f * density, line)
        c.drawArc(turn[0] - 4.5f * density, turn[1] - 4.5f * density, turn[0] + 4.5f * density, turn[1] + 4.5f * density, -30f, 290f, false, line)

        // the moving handle: a round knob with four arrows
        val mx = mover[0]
        val my = mover[1]
        c.drawLine(mover[2], mover[3], mx, my, line)
        c.drawCircle(mx, my, 13f * density, fill)
        c.drawCircle(mx, my, 13f * density, line)
        val a = 7f * density
        val t = 2.5f * density
        c.drawLine(mx - a, my, mx + a, my, line)
        c.drawLine(mx, my - a, mx, my + a, line)
        for (k in intArrayOf(-1, 1)) {
            c.drawLine(mx + k * a, my, mx + k * (a - t), my - t, line)
            c.drawLine(mx + k * a, my, mx + k * (a - t), my + t, line)
            c.drawLine(mx, my + k * a, mx - t, my + k * (a - t), line)
            c.drawLine(mx, my + k * a, mx + t, my + k * (a - t), line)
        }

        // dots on something tiny would only hide it
        if (tiny(data)) return
        val dots = dotsOnScreen(data)
        line.strokeWidth = 2f * density
        data.nodes.forEachIndexed { i, n ->
            val on = i == s.dot
            val r = (if (on) 8.5f else 7f) * density
            val x = dots[i * 2]
            val y = dots[i * 2 + 1]
            fill.color = if (on) accent else 0xFFFFFFFF.toInt()
            line.color = if (on) 0xFFFFFFFF.toInt() else accent
            if (n.sharp) {
                c.drawRect(x - r * .85f, y - r * .85f, x + r * .85f, y + r * .85f, fill)
                c.drawRect(x - r * .85f, y - r * .85f, x + r * .85f, y + r * .85f, line)
            } else {
                c.drawCircle(x, y, r, fill)
                c.drawCircle(x, y, r, line)
            }
        }
    }
}
