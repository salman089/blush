package com.blushstudio.draw.canvas

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.blushstudio.draw.ui.draw.Guide
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The drawing surface. Draws the canvas and its layers under a pan / zoom / rotate matrix and turns
 * pen and finger input into strokes and shapes.
 *
 * Input rules:
 *  - stylus tip draws, the eraser end (or the barrel button) erases
 *  - until a stylus has been seen, one finger draws; once it has, fingers only navigate (palm rejection)
 *  - two fingers pan, zoom and rotate; a two-finger tap is undo, a three-finger tap is redo
 */
class CanvasView(context: Context) : View(context) {
    var engine: CanvasEngine? = null
    var paramsProvider: (() -> BrushParams)? = null
    var guide: Guide = Guide.Off
    var axis: Float = 0.5f
    var stylusSeen = false
        private set

    /** Eyedropper: while on, touching the page picks the color under the finger. */
    var eyedropper = false
    var onEyedrop: ((color: Int, done: Boolean) -> Unit)? = null
    var onAxisChange: ((Float) -> Unit)? = null
    var fitTick = 0

    /** Shape tool: non-null while it is active. Dragging draws that shape from corner to corner. */
    var shapeProvider: (() -> ShapeOptions?)? = null
    private var shapeX0 = 0f
    private var shapeY0 = 0f
    private var shapeX1 = 0f
    private var shapeY1 = 0f
    private var shapeOpts: ShapeOptions? = null

    /** A finger or pen touched the canvas: the UI uses it to put quick panels away. */
    var onTouchStart: (() -> Unit)? = null

    /** Drawing was refused because the active layer is hidden (or only the paper is selected). */
    var onBlocked: (() -> Unit)? = null

    /** Screen pixels per canvas pixel, reported after the view is fitted or zoomed (for true-size previews). */
    var onScale: ((Float) -> Unit)? = null

    /** Lasso: draw a loop around what you want to lift off the layer. */
    var lassoMode = false
    var onLasso: ((Path) -> Unit)? = null

    /** Select: a tap picks up the drawing under it. Reports the canvas point and how far off the finger may be. */
    var selectMode = false
    var onSelect: ((x: Float, y: Float, reach: Float) -> Unit)? = null

    /** Shape pen: non-null while it is in hand. A drawn loop (or line) is handed over to become an editable shape. */
    var penProvider: (() -> ShapePen?)? = null
    var onPenShape: ((points: FloatArray) -> Unit)? = null
    private var penOpts: ShapePen? = null
    private val penPoints = ArrayList<Float>()
    private val penPath = Path()

    /** The middle of the screen on the canvas, and the width of canvas it shows: where a ready part lands. */
    fun visibleCentre(): FloatArray {
        val p = toCanvas(width / 2f, height * 0.45f)
        return floatArrayOf(p[0], p[1], min(width, height) / scaleOf())
    }

    /** While set, the active layer is previewed with this color matrix (hue, saturation, brightness, contrast). */
    var adjust: android.graphics.ColorMatrix? = null

    /** Stamp brush: while a stamp is set, touching the page repeats it along the finger. */
    var stampBitmap: Bitmap? = null
    var stampSize: () -> Float = { 200f }
    private var stampLastX = 0f
    private var stampLastY = 0f

    /** Reference picture. Ghost = faint over the page (for tracing), otherwise a small window in the corner. */
    var reference: Bitmap? = null
    var refGhost = true
    var refAlpha = 0.4f

    private val floatM = Matrix()
    private var floatFor: Any? = null
    private val lassoPath = Path()
    private var fpx = 0f
    private var fpy = 0f
    private var fdist = 0f
    private var fang = 0f

    /** Puts the lifted pixels down where they are now. */
    fun commitFloat() {
        val eng = engine ?: return
        // picked up and put straight back: nothing changed, so no undo step
        if (floatM.isIdentity && eng.floating?.originals?.isNotEmpty() == true) eng.cancelFloat() else eng.commitFloat(Matrix(floatM))
        floatM.reset()
        invalidate()
    }

    fun cancelFloat() {
        engine?.cancelFloat()
        floatM.reset()
        invalidate()
    }
    var radial = 8
    var valuesMode = false

    /** Paint bucket: while on, tapping the page asks for a fill at that canvas point. */
    var fillMode = false
    var onFill: ((x: Int, y: Int) -> Unit)? = null
    var onFourFingerTap: (() -> Unit)? = null
    private var fillX = 0f
    private var fillY = 0f
    private var holdAnchorX = 0f
    private var holdAnchorY = 0f
    private val holdTask = Runnable {
        if (mode == Mode.Draw && stroke?.trySnap() == true) {
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); com.blushstudio.draw.ui.kit.Haptics.click()
            invalidate()
        }
    }
    private val grayPaint = Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
    }
    private var eyeColor = 0
    private var eyeX = 0f
    private var eyeY = 0f
    private var eyeShown = false

    // theme
    private var surroundColor = 0xFFDDD7DA.toInt()
    private val paperColor = 0xFFFFFFFF.toInt()
    private val accent = 0xFFA81D53.toInt()
    private val guideColor = 0xB3A81D53.toInt()

    private val density = resources.displayMetrics.density
    private val matrix = Matrix()
    private val inverse = Matrix()
    private val fitInsets = RectF(0f, 0f, 0f, 0f)
    private var userMoved = false

    /**
     * false: an endless-feeling canvas like Mi Canvas. It always covers the whole screen, you can't zoom out past that or
     * pan off its edge, and no border is shown, so every pixel you can touch is drawable.
     * true: a page with edges (A4, A5, a photo): shown whole on a darker desk, and it can be turned.
     */
    var bounded = false
        set(v) { if (field != v) { field = v; if (!userMoved) fit() else clampView(); invalidate() } }
    private var fitScale = 1f

    /** Shows the canvas mirrored left to right to check proportions; the pixels themselves don't change. */
    var mirrored = false
        set(v) {
            if (field == v) return
            field = v
            if (userMoved) { matrix.postScale(-1f, 1f, width / 2f, height / 2f); clampView() } else fit()
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val layerPaint = Paint().apply { isFilterBitmap = true }
    private val pageShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val values = FloatArray(9)
    private val drawInverse = Matrix()
    private val pageRect = RectF()

    // input state
    private enum class Mode { None, Draw, Gesture, Eye, Axis, Fill, Lasso, Float, Stretch, Select, Stamp, Shape, Pen, Edit }

    private var mode = Mode.None
    private var stroke: CanvasEngine.Stroke? = null
    private var drawPointerId = -1
    private var drawWithFinger = false
    private var gx = 0f
    private var gy = 0f
    private var gDist = 0f
    private var gAngle = 0f
    private var gDownTime = 0L
    private var gMoved = 0f
    private var gMaxFingers = 0
    private val pts = FloatArray(2)

    private var hoverX = 0f
    private var hoverY = 0f
    private var hovering = false

    // ---------- configuration ----------

    fun setSurround(color: Int) {
        if (surroundColor == color) return
        surroundColor = color
        invalidate()
    }

    fun setFitInsets(l: Float, t: Float, r: Float, b: Float) {
        if (fitInsets.left == l && fitInsets.top == t && fitInsets.right == r && fitInsets.bottom == b) return
        fitInsets.set(l, t, r, b)
        if (!userMoved) fit()
        invalidate()
    }

    /**
     * Puts the canvas on screen. An endless canvas covers the whole view; a page with edges is shown whole between the toolbars.
     */
    fun fit() {
        val eng = engine ?: return
        if (width == 0 || height == 0) return
        val w = eng.width.toFloat()
        val h = eng.height.toFloat()
        matrix.reset()
        if (!bounded) {
            val s = max(width / w, height / h)
            fitScale = s
            matrix.setScale(s, s)
            matrix.postTranslate((width - w * s) / 2f, (height - h * s) / 2f)
        } else {
            val aw = max(1f, width - fitInsets.left - fitInsets.right)
            val ah = max(1f, height - fitInsets.top - fitInsets.bottom)
            val s = min(aw / w, ah / h) * 0.96f
            fitScale = s
            matrix.setScale(s, s)
            matrix.postTranslate(fitInsets.left + (aw - w * s) / 2f, fitInsets.top + (ah - h * s) / 2f)
        }
        if (mirrored) matrix.postScale(-1f, 1f, if (bounded) (fitInsets.left + width - fitInsets.right) / 2f else width / 2f, height / 2f)
        userMoved = false
        onScale?.invoke(fitScale)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // turning the device starts from a fresh fit: keeping the old zoom could leave the canvas off screen
        if (oldw != w || oldh != h) { userMoved = false; fit() }
    }

    /** The zoom at which the whole canvas is on screen. It equals the covering zoom while canvas and screen have one shape. */
    private fun wholeScale(): Float {
        val eng = engine ?: return fitScale
        return min(width.toFloat() / eng.width, height.toFloat() / eng.height)
    }

    private fun scaleOf(): Float {
        val v = FloatArray(9)
        matrix.getValues(v)
        return sqrt(v[Matrix.MSCALE_X] * v[Matrix.MSCALE_X] + v[Matrix.MSKEW_Y] * v[Matrix.MSKEW_Y])
    }

    // ---------- drawing ----------

    override fun onDraw(c: Canvas) {
        val eng = engine ?: return
        // pinched out past the screen's edges: show where the canvas really ends
        c.drawColor(if (bounded || scaleOf() < fitScale * 0.98f) surroundColor else paperColor)
        val w = eng.width.toFloat()
        val h = eng.height.toFloat()
        val u = w / 342f // one "dp" of the page in canvas pixels

        c.save()
        c.concat(matrix)

        if (bounded) {
            // one soft shadow lifts the page off the desk
            val px = 1f / scaleOf()
            pageShadow.setShadowLayer(14f * density * px, 0f, 5f * density * px, 0x40000000)
            pageRect.set(0f, 0f, w, h)
            c.drawRect(pageRect, pageShadow)
        }

        // "check values": the page and its drawing in grayscale
        val grayLayer = if (valuesMode) c.saveLayer(-30 * u, -30 * u, w + 60 * u, h + 60 * u, grayPaint) else -1

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = paperColor
        c.drawRect(0f, 0f, w, h, fillPaint)
        c.save()
        c.clipRect(0f, 0f, w, h)
        // layers, bottom to top
        val live = eng.liveStroke
        matrix.getValues(values)
        val aligned = kotlin.math.abs(values[Matrix.MSKEW_X]) < 1e-4f && kotlin.math.abs(values[Matrix.MSKEW_Y]) < 1e-4f
        matrix.invert(drawInverse)
        fun drawSurf(s: TiledSurface, p: Paint?) { if (aligned) s.drawAligned(c, p, matrix, drawInverse) else s.drawTurned(c, p) }
        // the shape being dragged out, previewed inside the layer it will land on
        val so = if (mode == Mode.Shape) shapeOpts else null
        val params = if (so != null) paramsProvider?.invoke() else null
        val shapePreview = if (so != null && params != null) eng.shapePaths(so, shapeX0, shapeY0, shapeX1, shapeY1, params) to eng.shapePaint(so, params.color) else null
        val session = eng.editing
        val inside = eng.paintInside
        for (i in eng.layers.indices.reversed()) {
            val l = eng.layers[i]
            if (l.locked || !l.visible) continue
            // an open shape (or one being painted inside) is drawn from its dots, not from its saved pixels
            val data = l.shape
            val open = data != null && session != null && l in session.members
            val wet = data != null && l === inside && live != null
            if (data != null && (open || wet)) {
                layerPaint.alpha = (l.opacity * 255).toInt()
                layerPaint.xfermode = l.xfermode()
                layerPaint.colorFilter = null
                val sc = c.saveLayer(0f, 0f, w, h, layerPaint)
                ShapeRenderer.draw(c, data, if (wet) { _ -> drawSurf(eng.strokeBuffer, if (live!!.eraser) eraseLivePaint(live.opacity) else strokePaint(live.opacity)) } else null)
                c.restoreToCount(sc)
                continue
            }
            layerPaint.alpha = (l.opacity * 255).toInt()
            layerPaint.xfermode = l.xfermode()
            val adj = adjust
            layerPaint.colorFilter = if (i == eng.active && adj != null) android.graphics.ColorMatrixColorFilter(adj) else null
            val isTarget = i == eng.active && inside == null
            if (isTarget && live != null && live.eraser) {
                val sc = c.saveLayer(0f, 0f, w, h, layerPaint)
                drawSurf(l.surface, null)
                drawSurf(eng.strokeBuffer, eraseLivePaint(live.opacity))
                c.restoreToCount(sc)
            } else if (isTarget && shapePreview != null) {
                val sc = c.saveLayer(0f, 0f, w, h, layerPaint)
                drawSurf(l.surface, null)
                shapePreview.first.forEach { c.drawPath(it, shapePreview.second) }
                c.restoreToCount(sc)
            } else {
                drawSurf(l.surface, layerPaint)
                if (isTarget && live != null) drawSurf(eng.strokeBuffer, strokePaint(live.opacity * l.opacity))
            }
        }
        layerPaint.colorFilter = null
        // reference picture as a faint trace layer (never part of the saved or exported picture)
        val ref = reference
        if (ref != null && refGhost) {
            val k = minOf(w / ref.width, h / ref.height)
            val rw = ref.width * k
            val rh = ref.height * k
            layerPaint.alpha = (refAlpha * 255).toInt()
            layerPaint.xfermode = null
            pageRect.set((w - rw) / 2f, (h - rh) / 2f, (w + rw) / 2f, (h + rh) / 2f)
            c.drawBitmap(ref, null, pageRect, layerPaint)
        }
        // lifted pixels (transform / lasso), drawn through their own matrix
        val fs = eng.floating
        if (fs !== floatFor) { floatFor = fs; floatM.reset() }
        if (fs != null) {
            layerPaint.alpha = (fs.layer.opacity * 255).toInt()
            layerPaint.xfermode = fs.layer.xfermode()
            c.save()
            c.concat(floatM)
            fs.floating.drawTurned(c, layerPaint)
            c.restore()
        }
        if (mode == Mode.Lasso) {
            val sc = scaleOf()
            linePaint.color = accent
            linePaint.strokeWidth = 2.5f * density / sc
            linePaint.pathEffect = DashPathEffect(floatArrayOf(10f * density / sc, 7f * density / sc), 0f)
            c.drawPath(lassoPath, linePaint)
            linePaint.pathEffect = null
        }
        c.restore()

        if (grayLayer >= 0) c.restoreToCount(grayLayer)
        drawGuide(c, w, h, u)
        c.restore()

        drawAxisHandle(c)
        drawGrips(c)
        editor.draw(c, eng)
        if (mode == Mode.Pen) drawPen(c)
        if (ref != null && !refGhost) drawRefCorner(c, ref)
        // the eraser always shows its true size under the finger
        if ((mode == Mode.Draw && stroke?.eraser == true) || (hovering && mode != Mode.Gesture && !eyedropper && shapeProvider?.invoke() == null && penProvider?.invoke() == null && eng.editing == null)) drawBrushRing(c)
        if (eyeShown) drawLoupe(c)
    }

    // ---------- shape pen ----------

    private val editor by lazy { ShapeEditor(density, matrix) }

    /** While drawing: the line under the pen and, for a filled shape, a hint of the colour that will pour in. */
    private fun drawPen(c: Canvas) {
        val pen = penOpts ?: return
        if (pen.closed) {
            fillPaint.color = (pen.color and 0x00FFFFFF) or (0x59 shl 24)
            c.drawPath(penPath, fillPaint)
        }
        linePaint.pathEffect = null
        linePaint.strokeCap = Paint.Cap.ROUND
        linePaint.strokeJoin = Paint.Join.ROUND
        linePaint.color = pen.color or (0xFF shl 24)
        linePaint.strokeWidth = if (pen.closed) 2.5f * density else max(2f * density, pen.line * scaleOf())
        c.drawPath(penPath, linePaint)
        linePaint.strokeCap = Paint.Cap.BUTT
        linePaint.strokeJoin = Paint.Join.MITER
    }

    private fun startPen(e: MotionEvent) {
        penOpts = penProvider?.invoke()
        mode = Mode.Pen
        drawPointerId = e.getPointerId(0)
        drawWithFinger = !isPen(e.getToolType(0))
        penPoints.clear()
        penPath.reset()
        penPath.moveTo(e.x, e.y)
        fillX = e.x; fillY = e.y
        toCanvas(e.x, e.y).let { penPoints.add(it[0]); penPoints.add(it[1]) }
    }

    private fun feedPen(e: MotionEvent) {
        val idx = e.findPointerIndex(drawPointerId)
        if (idx < 0) return
        fun add(x: Float, y: Float) {
            penPath.lineTo(x, y)
            toCanvas(x, y).let { penPoints.add(it[0]); penPoints.add(it[1]) }
        }
        for (h in 0 until e.historySize) add(e.getHistoricalX(idx, h), e.getHistoricalY(idx, h))
        add(e.getX(idx), e.getY(idx))
    }

    /** Pen lifted: a real stroke becomes a new shape, a tap picks the shape under it. */
    private fun endPen(e: MotionEvent) {
        val eng = engine ?: return
        val b = RectF()
        penPath.computeBounds(b, true)
        if (max(b.width(), b.height()) < 14 * density) {
            val p = toCanvas(e.x, e.y)
            val tapped = eng.shapeAt(p[0], p[1], 16 * density / scaleOf())
            if (tapped != null) eng.openShape(tapped) else eng.closeShape(true)
        } else {
            eng.closeShape(true)
            onPenShape?.invoke(penPoints.toFloatArray())
        }
        penPath.reset()
    }

    // ---------- stretch handles ----------

    /** Where the eight handles sit on the box (x, y as fractions): corners and side middles, clockwise from top left. */
    private val gripAt = floatArrayOf(0f, 0f, .5f, 0f, 1f, 0f, 1f, .5f, 1f, 1f, .5f, 1f, 0f, 1f, 0f, .5f)
    private val grips = FloatArray(16)
    private var grip = -1
    private val gripStart = Matrix()
    private val gripFrom = FloatArray(2)

    /** Screen positions of the handles. A thin object gets a roomier box, so its middle can still be dragged. */
    private fun placeGrips(b: RectF) {
        val v = floatArrayOf(1f, 0f, 0f, 1f)
        floatM.mapVectors(v)
        matrix.mapVectors(v)
        val kx = max(1e-4f, hypot(v[0], v[1]))
        val ky = max(1e-4f, hypot(v[2], v[3]))
        val least = 88 * density
        val px = max(0f, least - b.width() * kx) / 2f / kx
        val py = max(0f, least - b.height() * ky) / 2f / ky
        for (i in 0 until 8) {
            grips[i * 2] = b.left - px + (b.width() + 2 * px) * gripAt[i * 2]
            grips[i * 2 + 1] = b.top - py + (b.height() + 2 * py) * gripAt[i * 2 + 1]
        }
        floatM.mapPoints(grips)
        matrix.mapPoints(grips)
    }

    private fun drawGrips(c: Canvas) {
        val fs = engine?.floating ?: return
        placeGrips(fs.bounds)
        val box = Path().apply { moveTo(grips[0], grips[1]); lineTo(grips[4], grips[5]); lineTo(grips[8], grips[9]); lineTo(grips[12], grips[13]); close() }
        linePaint.color = accent
        linePaint.strokeWidth = 1.5f * density
        linePaint.pathEffect = DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)
        c.drawPath(box, linePaint)
        linePaint.pathEffect = null
        linePaint.strokeWidth = 2f * density
        fillPaint.color = 0xFFFFFFFF.toInt()
        for (i in 0 until 8) {
            val r = (if (i % 2 == 0) 8f else 6.5f) * density
            c.drawCircle(grips[i * 2], grips[i * 2 + 1], r, fillPaint)
            c.drawCircle(grips[i * 2], grips[i * 2 + 1], r, linePaint)
        }
    }

    /** The handle under the finger, or -1. */
    private fun gripUnder(x: Float, y: Float): Int {
        val fs = engine?.floating ?: return -1
        placeGrips(fs.bounds)
        // a finger closer to the middle than to a handle means "move it"
        val middle = hypot(x - (grips[0] + grips[8]) / 2f, y - (grips[1] + grips[9]) / 2f)
        var near = 24 * density
        var found = -1
        for (i in 0 until 8) {
            val d = hypot(x - grips[i * 2], y - grips[i * 2 + 1])
            if (d < near && d < middle) { near = d; found = i }
        }
        return found
    }

    /** A screen point in the lifted object's own coordinates, as they were under [m]. */
    private fun toObject(x: Float, y: Float, m: Matrix): FloatArray {
        val p = toCanvas(x, y)
        Matrix().also { m.invert(it) }.mapPoints(p)
        return p
    }

    /** Dragging a side widens or heightens the object with the far side held still; a corner resizes it in proportion. */
    private fun stretch(x: Float, y: Float) {
        val b = engine?.floating?.bounds ?: return
        if (grip < 0) return
        val fx = gripAt[grip * 2]
        val fy = gripAt[grip * 2 + 1]
        val ax = b.left + b.width() * (1f - fx)
        val ay = b.top + b.height() * (1f - fy)
        val p = toObject(x, y, gripStart)
        // the edge moves by as much as the finger did, so nothing jumps when a handle is grabbed
        val dx = b.width() * (2f * fx - 1f)
        val dy = b.height() * (2f * fy - 1f)
        val nx = dx + p[0] - gripFrom[0]
        val ny = dy + p[1] - gripFrom[1]
        var sx = 1f
        var sy = 1f
        if (fx != .5f && fy != .5f) {
            sx = (nx * dx + ny * dy) / (dx * dx + dy * dy)
            sy = sx
        } else if (fx != .5f) {
            sx = nx / dx
        } else {
            sy = ny / dy
        }
        floatM.set(gripStart)
        floatM.preScale(sx.coerceIn(0.05f, 20f), sy.coerceIn(0.05f, 20f), ax, ay)
    }

    /** The reference as a small framed window pinned in the top-left corner of the drawing area. */
    private fun drawRefCorner(c: Canvas, ref: Bitmap) {
        val maxW = max(96 * density, min(width, height) * 0.22f) // big enough to read on a tablet
        val maxH = maxW * 1.2f
        val k = minOf(maxW / ref.width, maxH / ref.height)
        val rw = ref.width * k
        val rh = ref.height * k
        val x = fitInsets.left + 12 * density
        val y = fitInsets.top + 8 * density
        val r = RectF(x, y, x + rw, y + rh)
        val frame = RectF(r.left - 4 * density, r.top - 4 * density, r.right + 4 * density, r.bottom + 4 * density)
        fillPaint.color = 0xFFFFFFFF.toInt()
        c.drawRoundRect(frame, 10 * density, 10 * density, fillPaint)
        layerPaint.alpha = 255
        layerPaint.xfermode = null
        c.drawBitmap(ref, null, r, layerPaint)
        // an edge, so the picture never reads as part of the drawing
        linePaint.pathEffect = null
        linePaint.color = 0x5C1B1418
        linePaint.strokeWidth = 1.5f * density
        c.drawRoundRect(frame, 10 * density, 10 * density, linePaint)
    }

    private val handle = FloatArray(2)

    /** Screen position of the little grab handle on the mirror axis. */
    private fun axisHandle(): Boolean {
        val eng = engine ?: return false
        when (guide) {
            Guide.Vertical, Guide.Quadrant -> { handle[0] = eng.width * axis; handle[1] = 0f; matrix.mapPoints(handle); handle[1] = max(handle[1] - 26 * density, fitInsets.top + 10 * density) }
            Guide.Horizontal -> { handle[0] = eng.width.toFloat(); handle[1] = eng.height * axis; matrix.mapPoints(handle); handle[0] = min(handle[0] + 26 * density, width - 28 * density) }
            else -> return false
        }
        return true
    }

    private fun drawAxisHandle(c: Canvas) {
        if (!axisHandle()) return
        fillPaint.color = 0xE6FFFFFF.toInt()
        c.drawCircle(handle[0], handle[1], 15 * density, fillPaint)
        linePaint.color = accent
        linePaint.strokeWidth = 2f * density
        c.drawCircle(handle[0], handle[1], 15 * density, linePaint)
        val d = 5 * density
        val horiz = guide != Guide.Horizontal
        fillPaint.color = accent
        val p = Path()
        if (horiz) {
            p.moveTo(handle[0] - d * 1.6f, handle[1]); p.lineTo(handle[0] - d * .4f, handle[1] - d); p.lineTo(handle[0] - d * .4f, handle[1] + d); p.close()
            p.moveTo(handle[0] + d * 1.6f, handle[1]); p.lineTo(handle[0] + d * .4f, handle[1] - d); p.lineTo(handle[0] + d * .4f, handle[1] + d); p.close()
        } else {
            p.moveTo(handle[0], handle[1] - d * 1.6f); p.lineTo(handle[0] - d, handle[1] - d * .4f); p.lineTo(handle[0] + d, handle[1] - d * .4f); p.close()
            p.moveTo(handle[0], handle[1] + d * 1.6f); p.lineTo(handle[0] - d, handle[1] + d * .4f); p.lineTo(handle[0] + d, handle[1] + d * .4f); p.close()
        }
        c.drawPath(p, fillPaint)
    }

    private fun drawLoupe(c: Canvas) {
        val cy = eyeY - 64 * density
        fillPaint.color = eyeColor or (0xFF shl 24)
        c.drawCircle(eyeX, cy, 28 * density, fillPaint)
        linePaint.color = 0xFFFFFFFF.toInt()
        linePaint.strokeWidth = 5 * density
        c.drawCircle(eyeX, cy, 28 * density, linePaint)
        linePaint.color = 0x55000000
        linePaint.strokeWidth = 1 * density
        c.drawCircle(eyeX, cy, 31 * density, linePaint)
        linePaint.color = 0xFFFFFFFF.toInt()
        linePaint.strokeWidth = 2 * density
        c.drawCircle(eyeX, eyeY, 7 * density, linePaint)
    }

    private fun eyePick(e: MotionEvent, done: Boolean) {
        val eng = engine ?: return
        val p = toCanvas(e.x, e.y)
        eyeColor = eng.sample(p[0].toInt(), p[1].toInt(), paperColor)
        eyeX = e.x; eyeY = e.y
        eyeShown = !done
        onEyedrop?.invoke(eyeColor, done)
    }

    private fun axisMove(e: MotionEvent) {
        val eng = engine ?: return
        val p = toCanvas(e.x, e.y)
        var v = if (guide == Guide.Horizontal) p[1] / eng.height else p[0] / eng.width
        v = v.coerceIn(0.1f, 0.9f)
        if (kotlin.math.abs(v - 0.5f) < 0.025f) v = 0.5f
        axis = v
        onAxisChange?.invoke(v)
    }

    private val eraseLive = Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) }
    private fun eraseLivePaint(opacity: Float) = eraseLive.apply { alpha = (opacity * 255).toInt() }
    private val strokeP = Paint().apply { isFilterBitmap = true }
    private fun strokePaint(alpha: Float) = strokeP.apply { this.alpha = (alpha * 255).toInt().coerceIn(0, 255) }

    private fun drawGuide(c: Canvas, w: Float, h: Float, u: Float) {
        if (guide == Guide.Off) return
        val s = scaleOf()
        linePaint.color = guideColor
        linePaint.strokeWidth = 1.6f * density / s
        linePaint.pathEffect = DashPathEffect(floatArrayOf(7f * density / s, 7f * density / s), 0f)
        val ax = w * axis
        when (guide) {
            Guide.Vertical -> c.drawLine(ax, 0f, ax, h, linePaint)
            Guide.Horizontal -> c.drawLine(0f, h * axis, w, h * axis, linePaint)
            Guide.Quadrant -> { c.drawLine(ax, 0f, ax, h, linePaint); c.drawLine(0f, h / 2, w, h / 2, linePaint) }
            Guide.Radial -> for (i in 0 until radial) {
                val a = i * 2 * PI / radial
                c.drawLine(w / 2, h / 2, w / 2 + (cos(a) * w).toFloat(), h / 2 + (sin(a) * w).toFloat(), linePaint)
            }
            Guide.Face -> {
                c.drawLine(w / 2, 0f, w / 2, h, linePaint)
                c.drawLine(0f, h * 0.44f, w, h * 0.44f, linePaint)
                c.drawLine(0f, h * 0.58f, w, h * 0.58f, linePaint)
                c.drawOval(RectF(w * 0.27f, h * 0.12f, w * 0.73f, h * 0.88f), linePaint)
            }
            Guide.Off -> Unit
        }
        linePaint.pathEffect = null
    }

    private fun drawBrushRing(c: Canvas) {
        val p = paramsProvider?.invoke() ?: return
        val r = p.diameter / 2f * scaleOf()
        linePaint.color = 0x66000000
        linePaint.strokeWidth = 3f * density
        c.drawCircle(hoverX, hoverY, r.coerceAtLeast(3f * density), linePaint)
        linePaint.color = 0xFFFFFFFF.toInt()
        linePaint.strokeWidth = 1.2f * density
        c.drawCircle(hoverX, hoverY, r.coerceAtLeast(3f * density), linePaint)
    }

    // ---------- input ----------

    private fun isPen(tool: Int) = tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER

    private fun toCanvas(x: Float, y: Float): FloatArray {
        matrix.invert(inverse)
        pts[0] = x; pts[1] = y
        inverse.mapPoints(pts)
        return pts
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val eng = engine ?: return false
        if (adjust != null) return true // the adjust panel is open: touches must not paint
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                onTouchStart?.invoke()
                gDownTime = e.eventTime; gMoved = 0f; gMaxFingers = 0
                val tool = e.getToolType(0)
                if (eng.floating != null) {
                    grip = gripUnder(e.x, e.y)
                    if (grip >= 0) {
                        mode = Mode.Stretch
                        gripStart.set(floatM)
                        toObject(e.x, e.y, gripStart).copyInto(gripFrom)
                    } else {
                        mode = Mode.Float
                        floatBaseline(e, -1)
                    }
                } else if (eng.editing != null) {
                    if (isPen(tool)) stylusSeen = true
                    if (editor.down(eng, e.x, e.y)) mode = Mode.Edit
                    // away from the shape: the shape pen starts the next one, anything else moves the view
                    else if (penProvider?.invoke() != null && (isPen(tool) || !stylusSeen)) startPen(e)
                    else startGesture(e, -1)
                } else if (selectMode) {
                    mode = Mode.Select
                    fillX = e.x; fillY = e.y
                } else if (lassoMode) {
                    mode = Mode.Lasso
                    lassoPath.reset()
                    toCanvas(e.x, e.y).let { lassoPath.moveTo(it[0], it[1]) }
                } else if (eyedropper) {
                    mode = Mode.Eye
                    eyePick(e, false)
                } else if (fillMode) {
                    mode = Mode.Fill
                    fillX = e.x; fillY = e.y
                } else if (axisHandle() && hypot(e.x - handle[0], e.y - handle[1]) < 30 * density) {
                    mode = Mode.Axis
                } else if (stampBitmap != null && (isPen(tool) || !stylusSeen)) {
                    if (eng.activeLayer() == null) { mode = Mode.None; onBlocked?.invoke() } else {
                        mode = Mode.Stamp
                        eng.stampBegin()
                        toCanvas(e.x, e.y).let { stampLastX = it[0]; stampLastY = it[1] }
                        stampNow(stampLastX, stampLastY)
                    }
                } else if (penProvider?.invoke() != null && (isPen(tool) || !stylusSeen)) {
                    if (isPen(tool)) stylusSeen = true
                    startPen(e)
                } else if (shapeProvider?.invoke() != null && (isPen(tool) || !stylusSeen)) {
                    if (isPen(tool)) stylusSeen = true
                    if (eng.activeLayer() == null) { mode = Mode.None; onBlocked?.invoke() } else {
                        mode = Mode.Shape
                        shapeOpts = shapeProvider?.invoke()
                        toCanvas(e.x, e.y).let { shapeX0 = it[0]; shapeY0 = it[1]; shapeX1 = it[0]; shapeY1 = it[1] }
                        fillX = e.x; fillY = e.y
                    }
                } else if (isPen(tool)) {
                    stylusSeen = true
                    val eraser = tool == MotionEvent.TOOL_TYPE_ERASER || (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
                    startDraw(e, 0, eraser, stylus = true)
                } else if (!stylusSeen) {
                    startDraw(e, 0, false, stylus = false)
                } else {
                    startGesture(e, -1)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val tool = e.getToolType(e.actionIndex)
                if (mode == Mode.Float || mode == Mode.Stretch) {
                    mode = Mode.Float // a second finger pinches and turns instead
                    floatBaseline(e, -1)
                } else if (mode == Mode.Draw) {
                    if (drawWithFinger && !isPen(tool)) {
                        cancelDraw()
                        startGesture(e, -1)
                    } // a pen is drawing: extra fingers are palms, ignore
                } else if (mode == Mode.Edit || mode == Mode.Pen) {
                    // with the stylus down, extra fingers are a resting palm
                    if (!isPen(e.getToolType(0)) && !isPen(tool)) {
                        if (mode == Mode.Edit) editor.abandon(eng)
                        penPath.reset()
                        startGesture(e, -1)
                    }
                } else if (!isPen(tool)) {
                    // a second finger turns whatever was starting into a pan / zoom
                    if (mode == Mode.Shape && stylusSeen) return true // a pen is dragging the shape: this is a palm
                    if (mode == Mode.Stamp) eng.stampEnd()
                    if (mode == Mode.Lasso) lassoPath.reset()
                    if (mode == Mode.Eye) { eyeShown = false; onEyedrop?.invoke(eyeColor, true) }
                    startGesture(e, -1)
                }
            }
            MotionEvent.ACTION_MOVE -> when (mode) {
                Mode.Draw -> feed(e)
                Mode.Gesture -> updateGesture(e)
                Mode.Eye -> eyePick(e, false)
                Mode.Axis -> axisMove(e)
                Mode.Fill -> { fillX = e.x; fillY = e.y }
                Mode.Float -> floatUpdate(e)
                Mode.Stretch -> stretch(e.x, e.y)
                Mode.Select -> Unit
                Mode.Pen -> feedPen(e)
                Mode.Edit -> editor.move(eng, e.x, e.y)
                Mode.Lasso ->toCanvas(e.x, e.y).let { lassoPath.lineTo(it[0], it[1]) }
                Mode.Stamp -> {
                    val p = toCanvas(e.x, e.y)
                    val gap = stampSize() * 0.8f
                    var d = hypot(p[0] - stampLastX, p[1] - stampLastY)
                    if (d >= gap) {
                        val nx = p[0]; val ny = p[1]
                        val ux = (nx - stampLastX) / d; val uy = (ny - stampLastY) / d
                        while (d >= gap) {
                            stampLastX += ux * gap; stampLastY += uy * gap
                            stampNow(stampLastX, stampLastY)
                            d -= gap
                        }
                    }
                }
                Mode.Shape -> toCanvas(e.x, e.y).let { shapeX1 = it[0]; shapeY1 = it[1] }
                Mode.None -> Unit
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (mode == Mode.Gesture) startGesture(e, e.actionIndex)
                if (mode == Mode.Float) floatBaseline(e, e.actionIndex)
            }
            MotionEvent.ACTION_UP -> {
                when (mode) {
                    Mode.Draw -> endDraw(e)
                    Mode.Gesture -> {
                        val quick = e.eventTime - gDownTime < 300 && gMoved < 24 * density
                        if (quick && gMaxFingers == 2) eng.undo()
                        if (quick && gMaxFingers == 3) eng.redo()
                        if (quick && gMaxFingers == 4) onFourFingerTap?.invoke()
                        if (bounded) snapTurn()
                        onScale?.invoke(scaleOf())
                    }
                    Mode.Shape -> {
                        toCanvas(e.x, e.y).let { shapeX1 = it[0]; shapeY1 = it[1] }
                        val so = shapeOpts
                        val params = paramsProvider?.invoke()
                        // a tap is not a shape
                        if (so != null && params != null && hypot(e.x - fillX, e.y - fillY) > 10 * density) {
                            eng.addShape(eng.shapePaths(so, shapeX0, shapeY0, shapeX1, shapeY1, params), eng.shapePaint(so, params.color))
                        }
                    }
                    Mode.Eye -> eyePick(e, true)
                    Mode.Fill -> {
                        val p = toCanvas(e.x, e.y)
                        if (hypot(e.x - fillX, e.y - fillY) < 24 * density) onFill?.invoke(p[0].toInt(), p[1].toInt())
                    }
                    Mode.Lasso -> {
                        val b = RectF()
                        lassoPath.computeBounds(b, true)
                        if (b.width() > 24f && b.height() > 24f) { lassoPath.close(); onLasso?.invoke(Path(lassoPath)) }
                        lassoPath.reset()
                    }
                    Mode.Stamp -> eng.stampEnd()
                    Mode.Select -> {
                        val p = toCanvas(e.x, e.y)
                        if (hypot(e.x - fillX, e.y - fillY) < 24 * density) onSelect?.invoke(p[0], p[1], 18 * density / scaleOf())
                    }
                    Mode.Pen -> { feedPen(e); endPen(e) }
                    Mode.Edit -> editor.up(eng)
                    Mode.Axis, Mode.Float, Mode.Stretch, Mode.None -> Unit
                }
                mode = Mode.None
            }
            MotionEvent.ACTION_CANCEL -> {
                if (mode == Mode.Stamp) eng.stampEnd()
                if (mode == Mode.Draw) cancelDraw()
                if (mode == Mode.Edit) editor.abandon(eng)
                penPath.reset()
                if (mode == Mode.Eye) { eyeShown = false; onEyedrop?.invoke(eyeColor, true) }
                if (mode == Mode.Lasso) lassoPath.reset()
                mode = Mode.None
            }
        }
        invalidate()
        return true
    }


    private fun stampNow(x: Float, y: Float) {
        val b = stampBitmap ?: return
        val params = paramsProvider?.invoke() ?: return
        engine?.stampAt(b, x, y, stampSize(), params)
    }

    /** Remembers where the fingers are so the lifted pixels can follow them. Works in canvas coordinates. */
    private fun floatBaseline(e: MotionEvent, skip: Int) {
        val idx = (0 until e.pointerCount).filter { it != skip }
        if (idx.isEmpty()) return
        if (idx.size == 1) {
            val p = toCanvas(e.getX(idx[0]), e.getY(idx[0]))
            fpx = p[0]; fpy = p[1]; fdist = 0f
        } else {
            val a = toCanvas(e.getX(idx[0]), e.getY(idx[0])).let { floatArrayOf(it[0], it[1]) }
            val b = toCanvas(e.getX(idx[1]), e.getY(idx[1]))
            fpx = (a[0] + b[0]) / 2; fpy = (a[1] + b[1]) / 2
            fdist = hypot(b[0] - a[0], b[1] - a[1])
            fang = atan2(b[1] - a[1], b[0] - a[0])
        }
    }

    private fun floatUpdate(e: MotionEvent) {
        if (e.pointerCount == 1) {
            val p = toCanvas(e.getX(0), e.getY(0))
            floatM.postTranslate(p[0] - fpx, p[1] - fpy)
            fpx = p[0]; fpy = p[1]
        } else {
            val a = toCanvas(e.getX(0), e.getY(0)).let { floatArrayOf(it[0], it[1]) }
            val b = toCanvas(e.getX(1), e.getY(1))
            val cx = (a[0] + b[0]) / 2
            val cy = (a[1] + b[1]) / 2
            val dist = hypot(b[0] - a[0], b[1] - a[1])
            val ang = atan2(b[1] - a[1], b[0] - a[0])
            floatM.postTranslate(cx - fpx, cy - fpy)
            if (fdist > 1f && dist > 1f) {
                val k = dist / fdist
                floatM.postScale(k, k, cx, cy)
            }
            floatM.postRotate(Math.toDegrees((ang - fang).toDouble()).toFloat(), cx, cy)
            fpx = cx; fpy = cy; fdist = dist; fang = ang
        }
    }
    private fun startDraw(e: MotionEvent, index: Int, eraser: Boolean, stylus: Boolean) {
        val eng = engine ?: return
        val base = paramsProvider?.invoke() ?: return
        val params = if (eraser && !base.eraser) base.asEraser() else base
        val at = toCanvas(e.getX(index), e.getY(index))
        val s = eng.beginStroke(params, eraser || params.eraser, stylus, at[0], at[1])
        if (s == null) { mode = Mode.None; onBlocked?.invoke(); return }
        stroke = s
        drawPointerId = e.getPointerId(index)
        drawWithFinger = !stylus
        mode = Mode.Draw
        snapOn = params.snap
        holdAnchorX = e.getX(index); holdAnchorY = e.getY(index)
        removeCallbacks(holdTask)
        if (snapOn) postDelayed(holdTask, 550)
        feed(e)
    }

    private var snapOn = false

    private fun feed(e: MotionEvent) {
        val s = stroke ?: return
        val idx = e.findPointerIndex(drawPointerId)
        if (idx < 0) return
        for (h in 0 until e.historySize) {
            val p = toCanvas(e.getHistoricalX(idx, h), e.getHistoricalY(idx, h))
            s.add(p[0], p[1], e.getHistoricalPressure(idx, h), e.getHistoricalAxisValue(MotionEvent.AXIS_TILT, idx, h))
        }
        val p = toCanvas(e.getX(idx), e.getY(idx))
        s.add(p[0], p[1], e.getPressure(idx), e.getAxisValue(MotionEvent.AXIS_TILT, idx))
        hoverX = e.getX(idx); hoverY = e.getY(idx)
        // holding still at the end of a stroke straightens it (Shape Snap)
        if (snapOn && !s.snapped && hypot(hoverX - holdAnchorX, hoverY - holdAnchorY) > 10 * density) {
            holdAnchorX = hoverX; holdAnchorY = hoverY
            removeCallbacks(holdTask)
            postDelayed(holdTask, 550)
        }
    }

    private fun endDraw(e: MotionEvent) {
        removeCallbacks(holdTask)
        feed(e)
        stroke?.flush()
        stroke?.commit()
        stroke = null
        drawPointerId = -1
    }

    private fun cancelDraw() {
        removeCallbacks(holdTask)
        stroke?.cancel()
        stroke = null
        drawPointerId = -1
        mode = Mode.None
    }

    /** A page left almost upright (or sideways) after a pinch is straightened, so lines stay level. */
    private fun snapTurn() {
        matrix.getValues(values)
        val angle = Math.toDegrees(atan2(values[Matrix.MSKEW_Y].toDouble(), values[Matrix.MSCALE_X].toDouble())).toFloat()
        val nearest = Math.round(angle / 90f) * 90f
        val off = nearest - angle
        if (off != 0f && kotlin.math.abs(off) < 7f) matrix.postRotate(off, width / 2f, height / 2f)
    }

    /** (Re)reads the first two fingers as the baseline for pan / zoom / rotate. [skip] is a pointer that just lifted. */
    private fun startGesture(e: MotionEvent, skip: Int) {
        val fingers = (0 until e.pointerCount).filter { it != skip && !isPen(e.getToolType(it)) }
        mode = Mode.Gesture
        gMaxFingers = maxOf(gMaxFingers, fingers.size)
        if (fingers.size >= 2) {
            val a = fingers[0]; val b = fingers[1]
            gx = (e.getX(a) + e.getX(b)) / 2; gy = (e.getY(a) + e.getY(b)) / 2
            gDist = hypot(e.getX(b) - e.getX(a), e.getY(b) - e.getY(a))
            gAngle = atan2(e.getY(b) - e.getY(a), e.getX(b) - e.getX(a))
        }
    }

    private fun updateGesture(e: MotionEvent) {
        val fingers = (0 until e.pointerCount).filter { !isPen(e.getToolType(it)) }
        if (fingers.size != 2) return
        val a = fingers[0]; val b = fingers[1]
        val cx = (e.getX(a) + e.getX(b)) / 2
        val cy = (e.getY(a) + e.getY(b)) / 2
        val dist = hypot(e.getX(b) - e.getX(a), e.getY(b) - e.getY(a))
        val ang = atan2(e.getY(b) - e.getY(a), e.getX(b) - e.getX(a))
        gMoved += hypot(cx - gx, cy - gy) + kotlin.math.abs(dist - gDist)
        matrix.postTranslate(cx - gx, cy - gy)
        if (gDist > 1f) {
            var k = dist / gDist
            val s = scaleOf()
            // a screen-sized canvas turned the other way can be pinched out until all of the drawing shows
            val minZoom = if (bounded) 0.4f else wholeScale() / fitScale
            if (s * k < fitScale * minZoom) k = fitScale * minZoom / s
            if (s * k > fitScale * 16f) k = fitScale * 16f / s
            matrix.postScale(k, k, cx, cy)
        }
        if (bounded) matrix.postRotate(Math.toDegrees((ang - gAngle).toDouble()).toFloat(), cx, cy)
        gx = cx; gy = cy; gDist = dist; gAngle = ang
        userMoved = true
        clampView()
    }

    /** On an endless-feeling canvas the page must always cover the screen: keep it from sliding away from any edge. */
    private fun clampView() {
        if (bounded) return
        val eng = engine ?: return
        if (width == 0 || height == 0) return
        val v = FloatArray(9).also { matrix.getValues(it) }
        if (kotlin.math.abs(v[Matrix.MSKEW_X]) > 1e-3f || kotlin.math.abs(v[Matrix.MSKEW_Y]) > 1e-3f || v[Matrix.MSCALE_Y] <= 0f) return // turned: leave it
        val sc = v[Matrix.MSCALE_Y]
        val pw = eng.width * sc
        val ph = eng.height * sc
        // mirrored, the page runs leftwards from its origin
        val shift = if (v[Matrix.MSCALE_X] < 0f) pw else 0f
        var left = v[Matrix.MTRANS_X] - shift
        var ty = v[Matrix.MTRANS_Y]
        left = if (pw <= width) (width - pw) / 2f else left.coerceIn(width - pw, 0f)
        val tx = left + shift
        ty = if (ph <= height) (height - ph) / 2f else ty.coerceIn(height - ph, 0f)
        if (tx != v[Matrix.MTRANS_X] || ty != v[Matrix.MTRANS_Y]) {
            v[Matrix.MTRANS_X] = tx; v[Matrix.MTRANS_Y] = ty
            matrix.setValues(v)
        }
    }

    override fun onHoverEvent(e: MotionEvent): Boolean {
        if (isPen(e.getToolType(0))) {
            stylusSeen = true
            hovering = e.actionMasked != MotionEvent.ACTION_HOVER_EXIT
            hoverX = e.x; hoverY = e.y
            invalidate()
        }
        return true
    }
}
