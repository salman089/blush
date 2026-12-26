package com.blushstudio.draw.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.blushstudio.draw.ui.draw.Guide
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** What the brush looks like for one stroke, read from the UI when the pen touches down. */
class BrushParams(
    val color: Int,
    val size: Float,
    val opacity: Float,
    val stabilize: Float,
    val eraser: Boolean,
    val guide: Guide,
    val axis: Float,
    val spec: BrushSpec,
    val radial: Int = 8,
    val snap: Boolean = true,
) {
    /** Brush diameter in canvas pixels at full pressure. */
    val diameter: Float get() = (2f + 198f * size * size) * spec.sizeScale

    fun asEraser() = BrushParams(color, size, opacity, stabilize, true, guide, axis, BrushCatalog.eraser, radial, snap)
}

/**
 * One undo step. Pixel changes swap [tiles] on [layer]; changes to the layer list swap the whole [stack]
 * (adding, deleting, merging and moving layers). A merge carries both.
 */
private class UndoEntry(val layer: Layer?, val tiles: HashMap<Int, Bitmap?>?, var stack: List<Layer>? = null, var stackActive: Int = 0) {
    /** editable shapes as they were (null = not a shape any more); their pixels are redrawn from this */
    var shapes: HashMap<Layer, ShapeData?>? = null
    /** roughly how much picture memory this step keeps alive */
    var weight = 0L
}

/** One symmetric copy of the stroke: where a point goes, and how a direction changes. */
private class Sym(val xf: (Float, Float, FloatArray) -> Unit, val angle: (Float) -> Float)

/** Layers, strokes, symmetry and undo. Everything here runs on the UI thread. */
class CanvasEngine(val width: Int, val height: Int, val maxLayers: Int = 8) {
    val layers = mutableStateListOf<Layer>()
    var active by mutableIntStateOf(0)
    var version by mutableIntStateOf(0)
    var undoCount by mutableIntStateOf(0)
        private set
    var redoCount by mutableIntStateOf(0)
        private set

    private val undoStack = ArrayDeque<UndoEntry>()
    private val redoStack = ArrayDeque<UndoEntry>()

    /** Live stroke, composited into the layer only when the pen lifts. */
    val strokeBuffer = TiledSurface(width, height)
    var liveStroke: Stroke? = null
        private set

    /** Called after a stroke or shape is committed (the UI uses it to remember recent colors). */
    var onStrokeCommitted: (() -> Unit)? = null

    /** Called when the eraser was dragged over a layer that had nothing there. */
    var onNothingErased: (() -> Unit)? = null

    init {
        layers += Layer("Layer 1", width = width, height = height)
        layers += Layer("Paper", locked = true, width = width, height = height)
    }

    fun activeLayer(): Layer? = layers.getOrNull(active)?.takeIf { !it.locked && it.visible }

    /**
     * The layer that brush, fill, stamps and pasted things paint on. An editable shape isn't painted over by them:
     * they go to the layer just above it, which is made here if there is none.
     */
    fun paintLayer(): Layer? {
        val l = activeLayer() ?: return null
        if (l.shape == null) return l
        val above = layers.getOrNull(active - 1)
        if (above != null && above.shape == null && !above.locked && above.visible) {
            active -= 1
            return above
        }
        if (!roomForLayer()) return layers.firstOrNull { !it.locked && it.visible && it.shape == null }?.also { active = layers.indexOf(it) }
        val made = Layer(nextLayerName(), width = width, height = height)
        layers.add(active, made)
        touch(); bump()
        return made
    }

    /** Layers only hold the parts that were painted, so past the usual limit more fit while memory allows. */
    private fun roomForLayer(): Boolean {
        if (layers.size <= maxLayers) return true
        val held = layers.sumOf { it.surface.filledTiles().size.toLong() } * TILE_BYTES
        return layers.size < 48 && held < Runtime.getRuntime().maxMemory() / 3
    }

    private fun touch() { version++ }

    /** Bumped whenever the picture or the layer stack really changes (not while a stroke is in progress). */
    var revision by mutableIntStateOf(0)
        private set

    private fun bump() { revision++ }

    // ---------- saving, loading and flattening ----------

    class LayerMeta(val id: String, val name: String, val blend: String, val opacity: Float, val visible: Boolean, val locked: Boolean, val shape: ShapeData? = null)
    class TileWrite(val layerId: String, val index: Int, val bitmap: Bitmap?, val inside: Boolean = false)
    class SaveSnapshot(val layers: List<LayerMeta>, val active: Int, val tiles: List<TileWrite>, val paintKept: Map<String, Set<Int>> = emptyMap())
    class LoadedLayer(val meta: LayerMeta, val tiles: Map<Int, Bitmap>, val shape: ShapeData? = null)
    class RenderLayer(val opacity: Float, val xfermode: PorterDuffXfermode?, val tiles: Array<Bitmap?>, val cols: Int)

    /** Collects what changed since the last save. Call on the UI thread, write the result on any thread. */
    fun snapshot(): SaveSnapshot {
        val writes = ArrayList<TileWrite>()
        val kept = HashMap<String, Set<Int>>()
        for (l in layers) {
            for (idx in l.dirty) writes += TileWrite(l.id, idx, l.surface.tiles[idx])
            l.dirty.clear()
            if (l.paintDirty) {
                val paint = l.shape?.paint ?: emptyMap()
                for ((key, bmp) in paint) writes += TileWrite(l.id, key, bmp, inside = true)
                kept[l.id] = paint.keys.toHashSet()
                l.paintDirty = false
            }
        }
        return SaveSnapshot(layers.map { LayerMeta(it.id, it.name, it.blend, it.opacity, it.visible, it.locked, it.shape) }, active, writes, kept)
    }

    /** Use after a failed save so the next one rewrites everything. */
    fun markAllDirty() {
        for (l in layers) { l.dirty.addAll(l.surface.filledTiles()); l.paintDirty = l.shape != null }
    }

    fun loadLayers(items: List<LoadedLayer>, activeIndex: Int) {
        layers.clear()
        for (item in items) {
            val m = item.meta
            val l = Layer(m.name, m.blend, m.opacity, m.visible, m.locked, width, height, m.id)
            for ((i, b) in item.tiles) l.surface.setTile(i, b)
            l.shape = item.shape
            layers += l
        }
        if (layers.none { it.locked }) layers += Layer("Paper", locked = true, width = width, height = height)
        active = activeIndex.coerceIn(0, layers.lastIndex)
        if (layers[active].locked) active = layers.indexOfFirst { !it.locked }.coerceAtLeast(0)
        clearHistory()
        touch()
    }

    /** Grabs the visible layers (bottom to top) so they can be drawn on another thread. */
    fun captureForRender(): List<RenderLayer> =
        layers.indices.reversed().map { layers[it] }
            .filter { !it.locked && it.visible }
            .map { RenderLayer(it.opacity, it.xfermode(), it.surface.tiles.copyOf(), it.surface.cols) }

    class ExportLayer(val name: String, val blend: String, val opacity: Float, val visible: Boolean, val tiles: Array<Bitmap?>, val cols: Int)

    /** Every layer with its settings (hidden ones too), bottom to top, for the layered PSD export. */
    fun captureForExport(): List<ExportLayer> =
        layers.indices.reversed().map { layers[it] }
            .filter { !it.locked }
            .map { ExportLayer(it.name, it.blend, it.opacity, it.visible, it.surface.tiles.copyOf(), it.surface.cols) }

    fun render(capture: List<RenderLayer>, paper: Int, scale: Float): Bitmap {
        val bmp = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(paper)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        val dst = android.graphics.Rect()
        for (l in capture) {
            p.alpha = (l.opacity * 255).toInt()
            p.xfermode = l.xfermode
            for (idx in l.tiles.indices) {
                val t = l.tiles[idx] ?: continue
                val x0 = (idx % l.cols) * TILE
                val y0 = (idx / l.cols) * TILE
                // whole pixels on both sides, so neighbouring tiles meet exactly at any scale
                dst.set(Math.round(x0 * scale), Math.round(y0 * scale), Math.round((x0 + t.width) * scale), Math.round((y0 + t.height) * scale))
                c.drawBitmap(t, null, dst, p)
            }
        }
        return bmp
    }

    // ---------- layers ----------

    /**
     * Puts line art on the page as a top "Outline" layer and starts a fresh "Color" layer right under it (made active),
     * so whatever she paints or fills goes beneath the lines. [fitInside] keeps the whole picture visible on a page of another shape;
     * [replaceEmpty] drops the blank starter layers (used when the page was just made for this picture).
     */
    fun addOutline(bmp: Bitmap, fitInside: Boolean, replaceEmpty: Boolean): Boolean {
        if (floating != null) return false
        val kx = width.toFloat() / bmp.width
        val ky = height.toFloat() / bmp.height
        val k = if (fitInside) min(kx, ky) else max(kx, ky)
        val dw = bmp.width * k
        val dh = bmp.height * k
        val dst = RectF((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f)
        val outline = Layer("Outline", width = width, height = height)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        outline.surface.drawShape(dst) { it.drawBitmap(bmp, null, dst, paint) }
        outline.dirty.addAll(outline.surface.filledTiles())
        val before = layers.toList()
        val beforeActive = active
        if (replaceEmpty) layers.removeAll { !it.locked && it.surface.filledTiles().isEmpty() }
        layers.add(0, outline)
        layers.add(1, Layer("Color", width = width, height = height))
        active = 1
        if (replaceEmpty) clearHistory() else push(UndoEntry(null, null, before, beforeActive))
        touch(); bump()
        return true
    }

    private fun nextLayerName(): String {
        val used = layers.mapNotNull { Regex("^Layer (\\d+)").find(it.name)?.groupValues?.get(1)?.toIntOrNull() }
        return "Layer ${(used.maxOrNull() ?: 0) + 1}"
    }

    /** Remembers the layer list as it is now, so the change that follows can be undone. */
    private fun rememberStack(tilesOf: Layer? = null, tiles: HashMap<Int, Bitmap?>? = null, extraWeight: Long = 0) {
        push(UndoEntry(tilesOf, tiles, layers.toList(), active), extraWeight)
    }

    fun addLayer(): Boolean {
        if (!roomForLayer() || floating != null) return false
        val name = nextLayerName()
        rememberStack()
        layers.add(0, Layer(name, width = width, height = height))
        active = 0
        touch(); bump()
        return true
    }

    fun duplicate(i: Int): Boolean {
        val src = layers.getOrNull(i) ?: return false
        if (src.locked || !roomForLayer() || floating != null) return false
        val copy = Layer("${src.name} copy", src.blend, src.opacity, src.visible, false, width, height)
        copy.surface = src.surface.copy()
        copy.shape = src.shape?.copy(group = null)
        copy.paintDirty = copy.shape != null
        copy.dirty.addAll(copy.surface.filledTiles())
        rememberStack()
        layers.add(i, copy)
        active = i
        touch(); bump()
        return true
    }

    fun removeLayer(i: Int): Boolean {
        val l = layers.getOrNull(i) ?: return false
        if (l.locked || layers.count { !it.locked } <= 1 || floating != null) return false
        rememberStack(extraWeight = l.surface.filledTiles().size * TILE_BYTES)
        if (l === paintInside) paintInside = null
        layers.removeAt(i)
        active = min(i, layers.size - 1).coerceAtLeast(0)
        if (layers[active].locked) active = max(0, active - 1)
        touch(); bump()
        return true
    }

    /** Moves layer [i] one step up (-1) or down (+1). The paper stays at the bottom. */
    fun moveLayer(i: Int, step: Int): Boolean {
        val l = layers.getOrNull(i) ?: return false
        val other = layers.getOrNull(i + step) ?: return false
        if (l.locked || other.locked || floating != null) return false
        rememberStack()
        layers[i] = other
        layers[i + step] = l
        active = i + step
        touch(); bump()
        return true
    }

    fun canMergeDown(i: Int): Boolean {
        val top = layers.getOrNull(i) ?: return false
        val below = layers.getOrNull(i + 1) ?: return false
        return !top.locked && !below.locked && top.visible && below.visible && below.shape == null && floating == null
    }

    /** Folds layer [i] into the layer below it. */
    fun mergeDown(i: Int): Boolean {
        if (!canMergeDown(i)) return false
        val top = layers[i]
        val below = layers[i + 1]
        val paint = Paint().apply {
            alpha = (top.opacity * 255).toInt()
            xfermode = top.xfermode()
        }
        val before = HashMap<Int, Bitmap?>()
        val merged = HashMap<Int, Bitmap>()
        for (idx in top.surface.filledTiles()) {
            val tile = top.surface.tiles[idx]!!
            val old = below.surface.tiles[idx]
            val out = old?.copy(Bitmap.Config.ARGB_8888, true)
                ?: Bitmap.createBitmap(tile.width, tile.height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(tile, 0f, 0f, paint)
            before[idx] = old
            merged[idx] = out
        }
        rememberStack(below, before, top.surface.filledTiles().size * TILE_BYTES)
        if (top === paintInside) paintInside = null
        for ((idx, bmp) in merged) {
            below.surface.setTile(idx, bmp)
            below.dirty.add(idx)
        }
        layers.removeAt(i)
        active = i.coerceAtMost(layers.size - 1)
        touch(); bump()
        return true
    }

    /** A small picture of one layer on its own, for the layer list. Safe to call from any thread with captured tiles. */
    fun layerThumb(tiles: Array<Bitmap?>, cols: Int, maxPx: Int): Bitmap {
        val k = maxPx.toFloat() / max(width, height)
        val bmp = Bitmap.createBitmap(max(1, (width * k).toInt()), max(1, (height * k).toInt()), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        val dst = RectF()
        for (idx in tiles.indices) {
            val t = tiles[idx] ?: continue
            val x = (idx % cols) * TILE
            val y = (idx / cols) * TILE
            dst.set(x * k, y * k, (x + t.width) * k, (y + t.height) * k)
            c.drawBitmap(t, null, dst, p)
        }
        return bmp
    }

    // ---------- shapes ----------

    /** The paint a shape is drawn (and previewed) with. */
    fun shapePaint(o: ShapeOptions, color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color or (0xFF shl 24)
        val stroked = o.kind.open || o.style == ShapeStyle.Outline
        style = if (stroked) Paint.Style.STROKE else Paint.Style.FILL
        strokeWidth = o.width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = if (o.kind == ShapeKind.Rounded || o.kind == ShapeKind.Heart || o.kind.open) Paint.Join.ROUND else Paint.Join.MITER
        if (o.style == ShapeStyle.Cutout) xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    /** The dragged shape plus its copies under the mirror guide. */
    fun shapePaths(o: ShapeOptions, x0: Float, y0: Float, x1: Float, y1: Float, params: BrushParams): List<Path> {
        val base = Shapes.path(o.kind, x0, y0, x1, y1, o.proportional, o.width)
        val a = FloatArray(2)
        return symmetry(params.guide, params.axis, params.radial).map { s ->
            // every symmetry is an isometry, so three mapped points are enough to rebuild it as a matrix
            s.xf(0f, 0f, a); val tx = a[0]; val ty = a[1]
            s.xf(1f, 0f, a); val ax = a[0] - tx; val ay = a[1] - ty
            s.xf(0f, 1f, a); val bx = a[0] - tx; val by = a[1] - ty
            val m = Matrix().apply { setValues(floatArrayOf(ax, bx, tx, ay, by, ty, 0f, 0f, 1f)) }
            Path(base).apply { transform(m) }
        }
    }

    /** Draws (or cuts out) shapes on the active layer as one undo step. */
    fun addShape(paths: List<Path>, paint: Paint): Boolean {
        val cut = paint.xfermode != null
        val layer = (if (cut) activeLayer()?.takeIf { it.shape == null } else paintLayer()) ?: return false
        val all = RectF()
        val one = RectF()
        paths.forEachIndexed { i, p -> p.computeBounds(one, true); if (i == 0) all.set(one) else all.union(one) }
        val grow = if (paint.style == Paint.Style.STROKE) paint.strokeWidth * 2f + 2f else 2f
        all.inset(-grow, -grow)
        if (all.right <= 0f || all.bottom <= 0f || all.left >= width || all.top >= height) return false
        val entry = HashMap<Int, Bitmap?>()
        for (idx in tilesOver(all)) {
            val old = layer.surface.tiles[idx]
            if (cut && old == null) continue
            val nb = old?.copy(Bitmap.Config.ARGB_8888, true)
                ?: Bitmap.createBitmap(layer.surface.tileWidth(idx), layer.surface.tileHeight(idx), Bitmap.Config.ARGB_8888)
            val cv = Canvas(nb)
            cv.translate(-layer.surface.originX(idx).toFloat(), -layer.surface.originY(idx).toFloat())
            paths.forEach { cv.drawPath(it, paint) }
            // the hollow middle of a big outline must not cost memory
            if (old == null && isBlank(nb)) { nb.recycle(); continue }
            entry[idx] = old
            layer.surface.setTile(idx, nb)
            layer.dirty.add(idx)
        }
        if (entry.isEmpty()) return false
        push(UndoEntry(layer, entry))
        bump(); touch()
        if (!cut) onStrokeCommitted?.invoke()
        return true
    }

    private fun isBlank(b: Bitmap): Boolean {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return px.all { it ushr 24 == 0 }
    }

    /** The color you see at a canvas point, for the eyedropper (normal blending over the paper). */
    fun sample(x: Int, y: Int, paper: Int): Int {
        if (x !in 0 until width || y !in 0 until height) return paper
        var r = Color.red(paper).toFloat()
        var g = Color.green(paper).toFloat()
        var b = Color.blue(paper).toFloat()
        val idx = (y / TILE) * layers[0].surface.cols + (x / TILE)
        for (i in layers.indices.reversed()) {
            val l = layers[i]
            if (l.locked || !l.visible) continue
            val tile = l.surface.tiles[idx] ?: continue
            val px = tile.getPixel(x % TILE, y % TILE)
            val a = Color.alpha(px) / 255f * l.opacity
            r += (Color.red(px) - r) * a
            g += (Color.green(px) - g) * a
            b += (Color.blue(px) - b) * a
        }
        return Color.rgb(r.toInt(), g.toInt(), b.toInt())
    }

    /** Adds pre-painted tile patches (from the paint bucket) onto the active layer, as one undo step. */
    fun applyOverlay(overlays: Map<Int, Bitmap>) {
        val layer = paintLayer() ?: return
        val entry = HashMap<Int, Bitmap?>()
        for ((idx, ov) in overlays) {
            val old = layer.surface.tiles[idx]
            val nb = old?.copy(Bitmap.Config.ARGB_8888, true) ?: Bitmap.createBitmap(ov.width, ov.height, Bitmap.Config.ARGB_8888)
            Canvas(nb).drawBitmap(ov, 0f, 0f, null)
            entry[idx] = old
            layer.surface.setTile(idx, nb)
            layer.dirty.add(idx)
        }
        if (entry.isEmpty()) return
        push(UndoEntry(layer, entry))
        bump(); touch()
    }

    // ---------- editable shapes ----------

    /** A shape (or the pieces of one ready part) open for reshaping. It becomes one undo step when it is closed. */
    class ShapeSession(val before: List<Layer>, val beforeActive: Int, val isNew: Boolean) {
        var members by mutableStateOf<List<Layer>>(emptyList())
        /** the piece whose dots are showing */
        var piece by mutableStateOf<Layer?>(null)
        var dot by mutableIntStateOf(-1)
        /** moving a dot moves its partner on the other side too */
        var bothSides by mutableStateOf(false)
        /** move and resize only the selected piece of a part */
        var onePiece by mutableStateOf(false)
        /** what every touched layer was before the session */
        val original = HashMap<Layer, ShapeData?>()
        /** earlier states, for undo while the shape is open */
        val steps = mutableStateListOf<Map<Layer, ShapeData>>()

        val targets: List<Layer> get() = if (onePiece) listOfNotNull(piece) else members
    }

    var editing by mutableStateOf<ShapeSession?>(null)
        private set

    /** While set, brush and eraser work inside this shape only. */
    var paintInside by mutableStateOf<Layer?>(null)
        private set

    private fun renderShape(l: Layer) {
        val data = l.shape ?: return
        val made = ShapeRenderer.rasterize(data, l.surface)
        for (idx in (l.surface.filledTiles() + made.keys).toSet()) {
            l.surface.setTile(idx, made[idx])
            l.dirty.add(idx)
        }
    }

    /** Opens the shape on [layer] for reshaping, with the other pieces of its part. */
    fun openShape(layer: Layer): Boolean {
        if (floating != null || liveStroke != null) return false
        closeShape(true)
        val data = layer.shape ?: return false
        if (layer !in layers || !layer.visible) return false
        paintInside = null
        val s = ShapeSession(layers.toList(), active, isNew = false)
        s.members = if (data.group == null) listOf(layer) else layers.filter { it.visible && it.shape?.group == data.group }
        s.piece = layer
        for (l in s.members) s.original[l] = l.shape
        active = layers.indexOf(layer)
        editing = s
        touch()
        return true
    }

    /** New shapes (bottom to top), each on a layer of its own just above the current one, left open for reshaping. */
    fun addShapes(items: List<Pair<String, ShapeData>>): Boolean {
        if (floating != null || items.isEmpty()) return false
        closeShape(true)
        if (layers.size + items.size > 60) return false
        paintInside = null
        val s = ShapeSession(layers.toList(), active, isNew = true)
        var at = active.coerceIn(0, layers.lastIndex)
        // line art from a photo stays on top of the colours
        if (at == 0 && layers[0].name == "Outline") at = 1
        val made = items.map { (name, data) ->
            val l = Layer(nextShapeName(name), width = width, height = height)
            l.shape = data
            layers.add(at, l)
            s.original[l] = null
            l
        }
        s.members = made
        s.piece = made.first()
        active = layers.indexOf(made.first())
        editing = s
        touch(); bump()
        return true
    }

    private fun nextShapeName(name: String): String {
        if (name != "Shape") return name
        val used = layers.mapNotNull { Regex("^Shape (\\d+)").find(it.name)?.groupValues?.get(1)?.toIntOrNull() }
        return "Shape ${(used.maxOrNull() ?: 0) + 1}"
    }

    /** Changes a shape while it is open (and so drawn live). */
    fun setShape(layer: Layer, data: ShapeData) {
        val s = editing ?: return
        if (layer !in s.original) s.original[layer] = layer.shape
        layer.shape = data
        touch()
    }

    fun checkpoint() {
        val s = editing ?: return
        s.steps.add(s.members.mapNotNull { l -> l.shape?.let { l to it } }.toMap())
        if (s.steps.size > 40) s.steps.removeAt(0)
    }

    fun dropCheckpoint() { editing?.steps?.removeLastOrNull() }

    fun sessionUndo() {
        val s = editing ?: return
        val last = s.steps.removeLastOrNull() ?: return
        for ((l, d) in last) l.shape = d
        s.dot = -1
        touch()
    }

    /** Puts the open shape down ([keep]) or throws away everything done since it was opened. */
    fun closeShape(keep: Boolean) {
        val s = editing ?: return
        editing = null
        if (!keep) {
            if (layers.toList() != s.before) {
                layers.clear()
                layers.addAll(s.before)
                active = s.beforeActive.coerceIn(0, layers.lastIndex)
            }
            for ((l, d) in s.original) {
                val changed = l.shape !== d
                l.shape = d
                if (changed && d != null) { l.paintDirty = true; renderShape(l) }
            }
            touch(); bump()
            return
        }
        var changed = layers.toList() != s.before
        for ((l, d) in s.original) {
            if (l !in layers || l.shape === d) continue
            changed = true
            l.paintDirty = true
            renderShape(l)
        }
        if (changed) {
            val e = UndoEntry(null, null, s.before, s.beforeActive)
            e.shapes = HashMap(s.original.filterKeys { it in s.before })
            push(e)
            bump()
            if (s.isNew) onStrokeCommitted?.invoke()
        }
        touch()
    }

    /** Removes the open shape (or the selected piece of it). */
    fun removeShapes() {
        val s = editing ?: return
        val gone = s.targets.toSet()
        layers.removeAll { it in gone }
        if (layers.none { !it.locked }) layers.add(0, Layer(nextLayerName(), width = width, height = height))
        active = active.coerceIn(0, layers.lastIndex)
        if (layers[active].locked) active = (active - 1).coerceAtLeast(0)
        s.members = s.members.filter { it !in gone }
        s.steps.clear()
        s.dot = -1
        s.piece = s.members.firstOrNull()
        if (s.members.isEmpty()) closeShape(true) else { s.onePiece = false; active = layers.indexOf(s.piece) }
        bump(); touch()
    }

    /** A mirrored twin of the open shape, which becomes the open one: draw one eye, get the other. */
    fun flipCopy() {
        val s = editing ?: return
        val from = s.members
        if (from.isEmpty() || layers.size + from.size > 60) return
        val box = RectF()
        for (l in from) box.union(Outlines.bounds(l.shape!!))
        // mirrored across the middle of the face (or whatever larger shape it sits on), else across the canvas
        var axis = width / 2f
        var best = Float.MAX_VALUE
        for (l in layers) {
            val d = l.shape ?: continue
            if (l in from || !d.closed) continue
            val b = Outlines.bounds(d)
            val area = b.width() * b.height()
            if (area > box.width() * box.height() * 1.5f && area < best && b.contains(box.centerX(), box.centerY())) { best = area; axis = b.centerX() }
        }
        // already in the middle: put the twin beside it instead of on top
        if (kotlin.math.abs(box.centerX() - axis) < box.width() * 0.4f) axis = box.right + box.width() * 0.08f
        val m = Matrix().apply { setScale(-1f, 1f, axis, 0f) }
        val group = if (from.size > 1) java.util.UUID.randomUUID().toString().take(8) else null
        val top = from.minOf { layers.indexOf(it) }
        // drawn from the bottom up, each at the same place, keeps their order
        val copies = from.sortedByDescending { layers.indexOf(it) }.map { src ->
            val d = src.shape!!
            val l = Layer(if (src.name.startsWith("Shape ")) nextShapeName("Shape") else src.name, src.blend, src.opacity, true, false, width, height)
            l.shape = d.moved(m).copy(group = group)
            layers.add(top, l)
            s.original[l] = null
            src to l
        }.toMap()
        for (l in from) if (l.shape !== s.original[l]) renderShape(l)
        s.members = from.map { copies.getValue(it) }
        s.piece = copies[s.piece] ?: s.members.first()
        s.steps.clear()
        s.dot = -1
        active = layers.indexOf(s.piece)
        bump(); touch()
    }

    /** Moves the open shape behind (+1) or in front of (-1) the next thing in the stack. */
    fun restack(step: Int) {
        val s = editing ?: return
        while (true) {
            val at = s.members.map { layers.indexOf(it) }
            val j = if (step > 0) at.max() + 1 else at.min() - 1
            val other = layers.getOrNull(j)?.takeIf { !it.locked } ?: break
            layers.removeAt(j)
            layers.add(if (step > 0) at.min() else at.max(), other)
            // passing an empty layer would look like nothing happened
            if (other.shape != null || other.surface.filledTiles().isNotEmpty()) break
        }
        active = layers.indexOf(s.piece)
        bump(); touch()
    }

    /** Turns the open shape into ordinary paint, so it can be erased and filled like a drawing. */
    fun flatten() {
        val s = editing ?: return
        val who = s.members
        closeShape(true)
        val e = UndoEntry(null, null)
        e.shapes = HashMap(who.associateWith { it.shape })
        for (l in who) { l.shape = null; l.paintDirty = true }
        push(e)
        bump(); touch()
    }

    fun startPaintInside() {
        val piece = editing?.piece ?: return
        closeShape(true)
        paintInside = piece
        active = layers.indexOf(piece)
        touch()
    }

    fun stopPaintInside() {
        paintInside = null
        touch()
    }

    /** The bucket on an editable shape just changes its colour. */
    fun recolor(layer: Layer, color: Int) {
        val d = layer.shape ?: return
        val now = d.copy(color = color)
        if (now == d) return
        layer.shape = now
        renderShape(layer)
        val e = UndoEntry(null, null)
        e.shapes = hashMapOf(layer to d)
        push(e)
        bump(); touch()
        onStrokeCommitted?.invoke()
    }

    /**
     * The topmost editable shape under a point. Unless [through], ordinary paint lying over it hides it (for the bucket).
     */
    fun shapeAt(x: Float, y: Float, reach: Float, through: Boolean = true): Layer? {
        for (l in layers) {
            if (l.locked || !l.visible) continue
            val d = l.shape
            if (d != null) { if (Outlines.hit(d, x, y, reach)) return l }
            else if (!through && Color.alpha(l.sampleAt(x.toInt(), y.toInt())) > 128) return null
        }
        return null
    }

    /** Paint inside a shape that has since been moved, redrawn where it now is. */
    private fun settledPaint(d: ShapeData): Map<Int, Bitmap> {
        val m = d.paintMatrix()
        if (m.isIdentity || d.paint.isEmpty()) return d.paint
        fun rectOf(key: Int, b: Bitmap) = RectF(((key and 0xFFFF) * TILE).toFloat(), ((key shr 16) * TILE).toFloat(), ((key and 0xFFFF) * TILE + b.width).toFloat(), ((key shr 16) * TILE + b.height).toFloat())
        val targets = LinkedHashSet<Int>()
        for ((key, b) in d.paint) {
            val r = rectOf(key, b)
            m.mapRect(r)
            if (r.right > 0 && r.bottom > 0 && r.left < width && r.top < height) targets += tilesOver(r)
        }
        val out = HashMap<Int, Bitmap>()
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        for (idx in targets) {
            val bmp = Bitmap.createBitmap(strokeBuffer.tileWidth(idx), strokeBuffer.tileHeight(idx), Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            cv.translate(-strokeBuffer.originX(idx).toFloat(), -strokeBuffer.originY(idx).toFloat())
            cv.concat(m)
            for ((key, b) in d.paint) cv.drawBitmap(b, null, rectOf(key, b), p)
            if (isBlank(bmp)) bmp.recycle() else out[ShapeRenderer.paintKey(idx % strokeBuffer.cols, idx / strokeBuffer.cols)] = bmp
        }
        return out
    }

    /** A finished stroke inside a shape becomes part of the shape. */
    private fun commitInside(layer: Layer, p: Paint, eraser: Boolean) {
        val d = layer.shape ?: return
        val map = HashMap(settledPaint(d))
        val box = Outlines.bounds(d)
        var weight = 0L
        for (idx in strokeBuffer.filledTiles()) {
            val sb = strokeBuffer.tiles[idx]!!
            val x = strokeBuffer.originX(idx).toFloat()
            val y = strokeBuffer.originY(idx).toFloat()
            if (!RectF.intersects(box, RectF(x, y, x + sb.width, y + sb.height))) continue
            val key = ShapeRenderer.paintKey(idx % strokeBuffer.cols, idx / strokeBuffer.cols)
            val old = map[key]
            if (eraser && old == null) continue
            val nb = old?.copy(Bitmap.Config.ARGB_8888, true) ?: Bitmap.createBitmap(sb.width, sb.height, Bitmap.Config.ARGB_8888)
            Canvas(nb).drawBitmap(sb, 0f, 0f, p)
            map[key] = nb
            weight += TILE_BYTES
        }
        if (weight == 0L) return
        layer.shape = d.copy(paint = map, paintM = ShapeData(emptyList(), color = 0).paintM)
        layer.paintDirty = true
        renderShape(layer)
        val e = UndoEntry(null, null)
        e.shapes = hashMapOf(layer to d)
        push(e, weight)
        bump()
        onStrokeCommitted?.invoke()
    }

    // ---------- move / scale / rotate (whole layer or a lasso selection) ----------

    /** Pixels lifted off a layer while they are being moved. [originals] is how every touched tile looked before. */
    class FloatState(val layer: Layer, val floating: TiledSurface, val originals: HashMap<Int, Bitmap?>, val bounds: RectF)

    var floating by mutableStateOf<FloatState?>(null)
        private set

    private fun tilesOver(r: RectF): List<Int> {
        val cols = strokeBuffer.cols
        val rows = strokeBuffer.rows
        val c0 = kotlin.math.floor(r.left / TILE).toInt().coerceIn(0, cols - 1)
        val c1 = kotlin.math.floor((r.right - 0.01f) / TILE).toInt().coerceIn(0, cols - 1)
        val r0 = kotlin.math.floor(r.top / TILE).toInt().coerceIn(0, rows - 1)
        val r1 = kotlin.math.floor((r.bottom - 0.01f) / TILE).toInt().coerceIn(0, rows - 1)
        val out = ArrayList<Int>()
        for (y in r0..r1) for (x in c0..c1) out += y * cols + x
        return out
    }

    /** Lifts the whole active layer (path == null) or the part inside [path] so it can be moved, scaled and rotated. */
    fun beginFloat(path: Path?): Boolean {
        val layer = activeLayer()?.takeIf { it.shape == null } ?: return false
        if (floating != null) return false
        val originals = HashMap<Int, Bitmap?>()
        val lifted = TiledSurface(width, height)
        val bounds = RectF()
        if (path == null) {
            for (idx in layer.surface.filledTiles()) {
                val t = layer.surface.tiles[idx]!!
                originals[idx] = t
                lifted.setTile(idx, t)
                layer.surface.setTile(idx, null)
                layer.dirty.add(idx)
                bounds.union(RectF(strokeBuffer.originX(idx).toFloat(), strokeBuffer.originY(idx).toFloat(), (strokeBuffer.originX(idx) + t.width).toFloat(), (strokeBuffer.originY(idx) + t.height).toFloat()))
            }
        } else {
            path.computeBounds(bounds, true)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val keep = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
            val cut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
            for (idx in tilesOver(bounds)) {
                val t = layer.surface.tiles[idx] ?: continue
                val mask = Bitmap.createBitmap(t.width, t.height, Bitmap.Config.ARGB_8888)
                Canvas(mask).apply {
                    translate(-strokeBuffer.originX(idx).toFloat(), -strokeBuffer.originY(idx).toFloat())
                    drawPath(path, fill)
                }
                val inside = t.copy(Bitmap.Config.ARGB_8888, true).also { Canvas(it).drawBitmap(mask, 0f, 0f, keep) }
                val rest = t.copy(Bitmap.Config.ARGB_8888, true).also { Canvas(it).drawBitmap(mask, 0f, 0f, cut) }
                mask.recycle()
                originals[idx] = t
                lifted.setTile(idx, inside)
                layer.surface.setTile(idx, rest)
                layer.dirty.add(idx)
            }
        }
        if (originals.isEmpty()) return false
        // the handles hug what is really painted, not the 256 px tiles around it
        val ink = inkBounds(lifted)
        floating = FloatState(layer, lifted, originals, ink ?: bounds)
        if (ink == null) { cancelFloat(); return false }
        touch()
        return true
    }

    /** The smallest rectangle holding every painted pixel, or null when there is none. */
    private fun inkBounds(s: TiledSurface): RectF? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = 0
        var bottom = 0
        val px = IntArray(TILE * TILE)
        for (idx in s.filledTiles()) {
            val t = s.tiles[idx]!!
            t.getPixels(px, 0, t.width, 0, 0, t.width, t.height)
            for (y in 0 until t.height) for (x in 0 until t.width) {
                if (px[y * t.width + x] ushr 24 == 0) continue
                left = min(left, s.originX(idx) + x)
                top = min(top, s.originY(idx) + y)
                right = max(right, s.originX(idx) + x + 1)
                bottom = max(bottom, s.originY(idx) + y + 1)
            }
        }
        return if (right > 0) RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()) else null
    }

    // ---------- tap to select ----------

    /**
     * Picks up the drawing under a tap so it can be moved and stretched: everything joined to the touched paint on one
     * layer. A tap in the empty middle of a shape picks the smallest one around the finger. [reach] is how far off the
     * finger may be, in canvas pixels.
     */
    fun selectAt(x: Float, y: Float, reach: Float): Boolean {
        if (floating != null || liveStroke != null) return false
        // paint is followed on a coarser grid: quick, and it bridges the soft edges of a line
        val cell = ceil(max(width, height) / 1600f).toInt().coerceAtLeast(1)
        val gw = (width + cell - 1) / cell
        val gh = (height + cell - 1) / cell
        val grids = HashMap<Int, ByteArray>()
        val queue = IntArray(gw * gh)
        fun grid(i: Int) = grids.getOrPut(i) { inkGrid(layers[i].surface, cell, gw, gh) }
        val usable = layers.indices.filter { !layers[it].locked && layers[it].visible && layers[it].shape == null }

        // first whatever the finger is actually on, top layer first
        val cx = (x / cell).toInt()
        val cy = (y / cell).toInt()
        val r = ceil(reach / cell).toInt().coerceAtLeast(1)
        for (i in usable) {
            val g = grid(i)
            var best = -1
            var bestD = r * r + 1
            for (gy in max(0, cy - r)..min(gh - 1, cy + r)) for (gx in max(0, cx - r)..min(gw - 1, cx + r)) {
                val d = (gx - cx) * (gx - cx) + (gy - cy) * (gy - cy)
                if (d < bestD && g[gy * gw + gx] == INK) { bestD = d; best = gy * gw + gx }
            }
            if (best >= 0) {
                flood(g, gw, gh, best, INK, PICKED, queue)
                return lift(i, g, cell, gw)
            }
        }
        // nothing under the finger: a hollow shape drawn around it
        if (cx !in 0 until gw || cy !in 0 until gh) return false
        for (i in usable) {
            val g = grid(i)
            var seed = -1
            var area = Long.MAX_VALUE
            for (start in g.indices) {
                if (g[start] != INK) continue
                val b = flood(g, gw, gh, start, INK, SEEN, queue)
                val a = (b[2] - b[0] + 1L) * (b[3] - b[1] + 1L)
                if (cx >= b[0] && cx <= b[2] && cy >= b[1] && cy <= b[3] && a < area) { area = a; seed = start }
            }
            if (seed >= 0) {
                flood(g, gw, gh, seed, SEEN, PICKED, queue)
                return lift(i, g, cell, gw)
            }
        }
        return false
    }

    /** One byte per [cell] x [cell] block: does it hold any paint? */
    private fun inkGrid(s: TiledSurface, cell: Int, gw: Int, gh: Int): ByteArray {
        val g = ByteArray(gw * gh)
        val px = IntArray(TILE * TILE)
        for (idx in s.filledTiles()) {
            val t = s.tiles[idx]!!
            t.getPixels(px, 0, t.width, 0, 0, t.width, t.height)
            for (y in 0 until t.height) {
                val row = (s.originY(idx) + y) / cell * gw
                for (x in 0 until t.width) if (px[y * t.width + x] ushr 24 > 8) g[row + (s.originX(idx) + x) / cell] = INK
            }
        }
        return g
    }

    /** Repaints the joined cells of value [from] around [start] as [to]; returns their left, top, right, bottom. */
    private fun flood(g: ByteArray, gw: Int, gh: Int, start: Int, from: Byte, to: Byte, queue: IntArray): IntArray {
        val box = intArrayOf(gw, gh, 0, 0)
        var head = 0
        var tail = 0
        g[start] = to
        queue[tail++] = start
        while (head < tail) {
            val at = queue[head++]
            val x = at % gw
            val y = at / gw
            box[0] = min(box[0], x); box[1] = min(box[1], y); box[2] = max(box[2], x); box[3] = max(box[3], y)
            for (ny in max(0, y - 1)..min(gh - 1, y + 1)) for (nx in max(0, x - 1)..min(gw - 1, x + 1)) {
                val n = ny * gw + nx
                if (g[n] == from) { g[n] = to; queue[tail++] = n }
            }
        }
        return box
    }

    /** Lifts the picked cells of layer [i] into a floating object and makes that layer the active one. */
    private fun lift(i: Int, g: ByteArray, cell: Int, gw: Int): Boolean {
        val layer = layers[i]
        val originals = HashMap<Int, Bitmap?>()
        val lifted = TiledSurface(width, height)
        val px = IntArray(TILE * TILE)
        for (idx in layer.surface.filledTiles()) {
            val t = layer.surface.tiles[idx]!!
            val w = t.width
            val h = t.height
            t.getPixels(px, 0, w, 0, 0, w, h)
            val inside = IntArray(w * h)
            var taken = false
            var left = false
            for (y in 0 until h) {
                val row = (layer.surface.originY(idx) + y) / cell * gw
                for (x in 0 until w) {
                    val p = y * w + x
                    if (px[p] ushr 24 == 0) continue
                    if (g[row + (layer.surface.originX(idx) + x) / cell] == PICKED) { inside[p] = px[p]; px[p] = 0; taken = true } else left = true
                }
            }
            if (!taken) continue
            originals[idx] = t
            lifted.setTile(idx, Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(inside, 0, w, 0, 0, w, h) })
            layer.surface.setTile(idx, if (left) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) } else null)
            layer.dirty.add(idx)
        }
        val ink = inkBounds(lifted) ?: return false
        active = i
        floating = FloatState(layer, lifted, originals, ink)
        touch()
        return true
    }

    /** Puts the lifted pixels back down, moved by [t]. One undo step. */
    fun commitFloat(t: Matrix) {
        val fs = floating ?: return
        val layer = fs.layer
        val targets = LinkedHashSet<Int>()
        for (idx in fs.floating.filledTiles()) {
            val r = RectF(fs.floating.originX(idx).toFloat(), fs.floating.originY(idx).toFloat(),
                (fs.floating.originX(idx) + fs.floating.tileWidth(idx)).toFloat(), (fs.floating.originY(idx) + fs.floating.tileHeight(idx)).toFloat())
            t.mapRect(r)
            if (r.right < 0 || r.bottom < 0 || r.left > width || r.top > height) continue
            targets += tilesOver(r)
        }
        val entry = HashMap<Int, Bitmap?>(fs.originals)
        for (idx in targets) if (idx !in entry) entry[idx] = layer.surface.tiles[idx]
        for (idx in targets) {
            val cur = layer.surface.tiles[idx]
            val nb = cur?.copy(Bitmap.Config.ARGB_8888, true)
                ?: Bitmap.createBitmap(layer.surface.tileWidth(idx), layer.surface.tileHeight(idx), Bitmap.Config.ARGB_8888)
            val cv = Canvas(nb)
            cv.translate(-layer.surface.originX(idx).toFloat(), -layer.surface.originY(idx).toFloat())
            cv.concat(t)
            fs.floating.drawTurned(cv, null)
            layer.surface.setTile(idx, nb)
            layer.dirty.add(idx)
        }
        floating = null
        push(UndoEntry(layer, entry))
        bump(); touch()
    }

    fun cancelFloat() {
        val fs = floating ?: return
        for ((idx, b) in fs.originals) {
            fs.layer.surface.setTile(idx, b)
            fs.layer.dirty.add(idx)
        }
        floating = null
        touch()
    }

    /**
     * Drops a photo, sticker or piece of text onto the page as a movable object (same Done / Cancel bar as Move layer).
     * It is sized to fit about [fit] of the page and centered.
     */
    fun beginFloatBitmap(bmp: Bitmap, fit: Float = 0.6f): Boolean {
        if (floating != null) return false
        val layer = paintLayer() ?: return false
        val k = minOf(width * fit / bmp.width, height * fit / bmp.height)
        val w = bmp.width * k
        val h = bmp.height * k
        val bounds = RectF((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
        val lifted = TiledSurface(width, height)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        lifted.drawShape(bounds) { it.drawBitmap(bmp, null, bounds, p) }
        floating = FloatState(layer, lifted, HashMap(), inkBounds(lifted) ?: bounds)
        touch()
        return true
    }

    // ---------- stamps (a sticker repeated along a touch) ----------

    private var stampEntry: HashMap<Int, Bitmap?>? = null
    private val stampOwned = HashSet<Int>()

    fun stampBegin() { paintLayer(); stampEntry = HashMap(); stampOwned.clear() }

    /** Stamps [bmp] centered at (x, y), [sizePx] wide, repeated by the mirror guide. */
    fun stampAt(bmp: Bitmap, x: Float, y: Float, sizePx: Float, params: BrushParams) {
        val layer = activeLayer() ?: return
        val entry = stampEntry ?: return
        val half = sizePx / 2f
        val h = sizePx * bmp.height / bmp.width / 2f
        val o = FloatArray(2)
        val dst = RectF(-half, -h, half, h)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (params.opacity.coerceIn(0.05f, 1f) * 255).toInt() }
        for (s in symmetry(params.guide, params.axis, params.radial)) {
            // every symmetry is an isometry, so three mapped points are enough to rebuild it as a matrix
            s.xf(0f, 0f, o); val tx = o[0]; val ty = o[1]
            s.xf(1f, 0f, o); val ax = o[0] - tx; val ay = o[1] - ty
            s.xf(0f, 1f, o); val bx = o[0] - tx; val by = o[1] - ty
            // center of the stamp after the symmetry; the sticker itself is only rotated / flipped, then moved there
            s.xf(x, y, o)
            val lin = Matrix().apply { setValues(floatArrayOf(ax, bx, 0f, ay, by, 0f, 0f, 0f, 1f)) }
            val place = Matrix(lin).apply { postTranslate(o[0], o[1]) }
            val r = RectF(dst); place.mapRect(r)
            for (idx in tilesOver(r)) {
                if (idx !in entry) entry[idx] = layer.surface.tiles[idx]
                if (idx !in stampOwned) {
                    val cur = layer.surface.tiles[idx]
                    val nb = cur?.copy(Bitmap.Config.ARGB_8888, true)
                        ?: Bitmap.createBitmap(layer.surface.tileWidth(idx), layer.surface.tileHeight(idx), Bitmap.Config.ARGB_8888)
                    layer.surface.setTile(idx, nb)
                    stampOwned += idx
                }
                val cv = Canvas(layer.surface.tiles[idx]!!)
                cv.translate(-layer.surface.originX(idx).toFloat(), -layer.surface.originY(idx).toFloat())
                cv.concat(place)
                cv.drawBitmap(bmp, null, dst, paint)
                layer.dirty.add(idx)
            }
        }
        touch()
    }

    fun stampEnd() {
        val entry = stampEntry ?: return
        stampEntry = null
        stampOwned.clear()
        val layer = activeLayer() ?: return
        if (entry.isEmpty()) return
        push(UndoEntry(layer, entry))
        bump(); touch()
    }

    // ---------- color adjustments ----------

    /** Bakes a color matrix (hue, saturation, brightness, contrast) into the active layer. One undo step. */
    fun applyAdjust(cm: ColorMatrix) {
        val layer = activeLayer()?.takeIf { it.shape == null } ?: return
        val p = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        val entry = HashMap<Int, Bitmap?>()
        for (idx in layer.surface.filledTiles()) {
            val old = layer.surface.tiles[idx]!!
            val nb = Bitmap.createBitmap(old.width, old.height, Bitmap.Config.ARGB_8888)
            Canvas(nb).drawBitmap(old, 0f, 0f, p)
            entry[idx] = old
            layer.surface.setTile(idx, nb)
            layer.dirty.add(idx)
        }
        if (entry.isEmpty()) return
        push(UndoEntry(layer, entry))
        bump(); touch()
    }

    // ---------- strokes ----------

    fun beginStroke(params: BrushParams, eraser: Boolean, stylus: Boolean, x: Float, y: Float): Stroke? {
        val inside = paintInside
        val layer = when {
            inside != null -> inside.takeIf { it.visible }
            // erasing with a shape selected: rub out whatever painting is under the pen
            eraser && activeLayer()?.shape != null -> layers.firstOrNull { !it.locked && it.visible && it.shape == null && Color.alpha(it.sampleAt(x.toInt(), y.toInt())) > 0 }
                ?.also { active = layers.indexOf(it) }
                ?: layers.firstOrNull { !it.locked && it.visible && it.shape == null && it.surface.filledTiles().isNotEmpty() }
            eraser -> activeLayer()
            else -> paintLayer()
        } ?: return null
        return Stroke(params, eraser, stylus, layer).also { liveStroke = it }
    }

    private sealed class Shape {
        class Line(val x0: Float, val y0: Float) : Shape()
        object Round : Shape()
    }

    inner class Stroke(
        private val params: BrushParams,
        val eraser: Boolean,
        private val pressureSensitive: Boolean,
        private val layer: Layer,
    ) {
        private val spec = params.spec
        // an eraser always takes everything away: using the brush opacity left a faint ghost behind
        val opacity = if (eraser) 1f else (params.opacity * spec.opacityScale).coerceIn(0f, 1f)
        private val color = params.color or (0xFF shl 24)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = this@Stroke.color }
        private val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(this@Stroke.color, PorterDuff.Mode.SRC_IN)
        }
        private val syms: List<Sym> = symmetry(params.guide, params.axis, params.radial)
        private val out = FloatArray(2)
        private val rect = RectF()
        private val random = Random(System.nanoTime())
        private val smooth = (params.stabilize * 0.9f).coerceIn(0f, 0.92f)
        private var fx = 0f
        private var fy = 0f
        private var fp = 0f
        private var started = false
        private var lastX = 0f
        private var lastY = 0f
        private var lastR = 0f
        private var lastFlow = 1f
        private var rawX = 0f
        private var rawY = 0f
        private var rawP = 0f
        private var rawTilt = 0f
        private var prevRawX = 0f
        private var prevRawY = 0f
        private var pseudo = 0.7f
        private var dir = 0f

        // bristle streaks stay in the same place across the brush so they leave long clean lines
        private val bristleOffset = FloatArray(max(spec.bristles, 1)) { i -> if (spec.bristles <= 1) 0f else (i / (spec.bristles - 1f)) * 2f - 1f + (random.nextFloat() - .5f) * .12f }
        private val bristleAlpha = FloatArray(max(spec.bristles, 1)) { .55f + random.nextFloat() * .45f }

        // smudge: the color being dragged along
        private var carry = color

        // shape snap
        private val trace = ArrayList<FloatArray>()
        var snapped = false
            private set
        private var shape: Shape? = null

        /** Pen lifted: let the smoothed point catch up with where the pen really ended. */
        fun flush() {
            if (!started || snapped) return
            var n = 0
            while (hypot(rawX - fx, rawY - fy) > 0.5f && n++ < 24) add(rawX, rawY, rawP, rawTilt)
        }

        fun add(x: Float, y: Float, pressure: Float, tilt: Float) {
            prevRawX = rawX; prevRawY = rawY
            rawX = x; rawY = y; rawP = pressure; rawTilt = tilt
            if (snapped) {
                // a snapped line keeps following the finger; a snapped circle stays put
                (shape as? Shape.Line)?.let { drawLine(it.x0, it.y0, x, y) }
                return
            }
            // fingers have no pressure: fake a little from how fast they move, so inking brushes still taper
            val p = if (pressureSensitive) pressure else {
                val speed = if (started) hypot(x - prevRawX, y - prevRawY) else 0f
                val target = (0.9f - min(0.55f, speed / 70f))
                pseudo += (target - pseudo) * 0.25f
                pseudo
            }
            if (!started) {
                fx = x; fy = y; fp = p
            } else {
                fx += (x - fx) * (1f - smooth)
                fy += (y - fy) * (1f - smooth)
                fp += (p - fp) * 0.5f
            }
            val r = radius(fp, tilt)
            val flow = flow(fp)
            trace += floatArrayOf(fx, fy)
            if (!started) {
                if (spec.smudge) startCarry(fx, fy)
                stamp(fx, fy, r, flow)
                started = true
            } else {
                dir = atan2(fy - lastY, fx - lastX)
                segment(lastX, lastY, lastR, lastFlow, fx, fy, r, flow)
            }
            lastX = fx; lastY = fy; lastR = r; lastFlow = flow
            touch()
        }

        private fun radius(pressure: Float, tilt: Float): Float {
            val pf = 1f - spec.sizePressure * (1f - pressure.coerceIn(0f, 1f).pow(0.8f))
            val tf = 1f + spec.tilt * 0.8f * (tilt / 1.5708f).coerceIn(0f, 1f)
            return max(0.4f, params.diameter / 2f * pf * tf)
        }

        private fun flow(pressure: Float): Float =
            spec.flow * (1f - spec.flowPressure * (1f - pressure.coerceIn(0f, 1f)))

        private fun segment(x0: Float, y0: Float, r0: Float, f0: Float, x1: Float, y1: Float, r1: Float, f1: Float) {
            val dx = x1 - x0
            val dy = y1 - y0
            val dist = hypot(dx, dy)
            val step = max(0.75f, min(r0, r1) * 2f * spec.spacing)
            val n = max(1, ceil(dist / step).toInt())
            for (i in 1..n) {
                val t = i / n.toFloat()
                stamp(x0 + dx * t, y0 + dy * t, r0 + (r1 - r0) * t, f0 + (f1 - f0) * t)
            }
        }

        private fun startCarry(x: Float, y: Float) {
            val s = layer.sampleAt(x.toInt(), y.toInt())
            carry = if (Color.alpha(s) > 24) (s or (0xFF shl 24)) else color
        }

        private fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
        )

        private fun stamp(x: Float, y: Float, r: Float, flow: Float) {
            if (spec.smudge) {
                val s = layer.sampleAt(x.toInt(), y.toInt())
                carry = if (Color.alpha(s) > 24) mix(carry, s, 0.3f) else mix(carry, color, 0.06f)
                paint.color = carry or (0xFF shl 24)
                maskPaint.colorFilter = PorterDuffColorFilter(carry or (0xFF shl 24), PorterDuff.Mode.SRC_IN)
            }
            // randomness is decided once so mirrored copies stay identical
            val jx = if (spec.scatter > 0f) (random.nextFloat() - .5f) * 2f * r * spec.scatter else 0f
            val jy = if (spec.scatter > 0f) (random.nextFloat() - .5f) * 2f * r * spec.scatter else 0f
            val rough = if (spec.grain > 0f) 1f - spec.grain * 0.6f * random.nextFloat() else 1f
            val a = (flow * rough).coerceIn(0f, 1f)
            for (s in syms) {
                s.xf(x + jx, y + jy, out)
                val cx = out[0]
                val cy = out[1]
                val ext = if (spec.glow) r * 2.4f else r
                rect.set(cx - ext - 1, cy - ext - 1, cx + ext + 1, cy + ext + 1)
                // marks that fall completely off the page leave no trace (and no empty undo step)
                if (rect.right < 0 || rect.bottom < 0 || rect.left > width || rect.top > height) continue
                val ang = s.angle(dir)
                val nib = s.angle(-0.698f)
                strokeBuffer.drawShape(rect) { drawOne(it, cx, cy, r, a, ang, nib) }
            }
        }

        private fun drawOne(cv: Canvas, cx: Float, cy: Float, r: Float, a: Float, ang: Float, nib: Float) {
            when {
                spec.spray -> {
                    paint.alpha = (a * 255).toInt()
                    val dot = max(0.8f, r * 0.07f)
                    repeat(7) {
                        val th = random.nextFloat() * 2f * PI.toFloat()
                        val d = r * sqrt(random.nextFloat())
                        cv.drawCircle(cx + cos(th) * d, cy + sin(th) * d, dot * (0.6f + random.nextFloat()), paint)
                    }
                }
                spec.bristles > 0 -> {
                    val px = -sin(ang)
                    val py = cos(ang)
                    val br = max(0.8f, r * 2f / spec.bristles * 0.62f)
                    for (i in 0 until spec.bristles) {
                        paint.alpha = (a * bristleAlpha[i] * 255).toInt()
                        val off = bristleOffset[i] * (r - br * 0.5f)
                        cv.drawCircle(cx + px * off, cy + py * off, br, paint)
                    }
                }
                spec.glow -> {
                    maskPaint.alpha = (a * 0.35f * 255).toInt()
                    cv.drawBitmap(StampMasks.get(0f), null, RectF(cx - r * 2.4f, cy - r * 2.4f, cx + r * 2.4f, cy + r * 2.4f), maskPaint)
                    paint.alpha = (a * 255).toInt()
                    cv.drawCircle(cx, cy, r * 0.5f, paint)
                }
                spec.nib -> {
                    paint.alpha = (a * 255).toInt()
                    cv.save()
                    cv.rotate(Math.toDegrees(nib.toDouble()).toFloat(), cx, cy)
                    cv.drawOval(cx - r, cy - r * 0.28f, cx + r, cy + r * 0.28f, paint)
                    cv.restore()
                }
                spec.hardness >= 0.97f -> {
                    paint.alpha = (a * 255).toInt()
                    cv.drawCircle(cx, cy, r, paint)
                }
                else -> {
                    maskPaint.alpha = (a * 255).toInt()
                    cv.drawBitmap(StampMasks.get(spec.hardness), null, RectF(cx - r, cy - r, cx + r, cy + r), maskPaint)
                    if (spec.edge > 0f) {
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = max(1f, r * 0.14f)
                        paint.alpha = (a * spec.edge * 255).toInt()
                        cv.drawCircle(cx, cy, r * 0.9f, paint)
                        paint.style = Paint.Style.FILL
                    }
                }
            }
        }

        // ---------- shape snap ----------

        /** Called when the pen has rested at the end of a stroke: turn the scribble into a clean line or circle. */
        fun trySnap(): Boolean {
            if (!params.snap || snapped || trace.size < 4) return false
            val pts = trace
            var path = 0f
            for (i in 1 until pts.size) path += hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1])
            if (path < 60f) return false
            val a = pts.first()
            val b = pts.last()
            val chord = hypot(b[0] - a[0], b[1] - a[1])
            // straight?
            var maxDev = 0f
            if (chord > 1f) {
                for (p in pts) {
                    val dev = abs((b[0] - a[0]) * (a[1] - p[1]) - (a[0] - p[0]) * (b[1] - a[1])) / chord
                    maxDev = max(maxDev, dev)
                }
            }
            if (chord > path * 0.85f && maxDev < chord * 0.08f + 6f) {
                snapped = true
                shape = Shape.Line(a[0], a[1])
                drawLine(a[0], a[1], b[0], b[1])
                return true
            }
            // closed loop -> circle or ellipse
            if (chord < path * 0.3f) {
                var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
                for (p in pts) { minX = min(minX, p[0]); maxX = max(maxX, p[0]); minY = min(minY, p[1]); maxY = max(maxY, p[1]) }
                val cx = (minX + maxX) / 2
                val cy = (minY + maxY) / 2
                var rx = (maxX - minX) / 2
                var ry = (maxY - minY) / 2
                if (rx < 12f || ry < 12f) return false
                var err = 0f
                for (p in pts) {
                    val e = sqrt(((p[0] - cx) / rx).pow(2) + ((p[1] - cy) / ry).pow(2))
                    err += abs(e - 1f)
                }
                if (err / pts.size > 0.22f) return false
                if (abs(rx - ry) < max(rx, ry) * 0.14f) { val m = (rx + ry) / 2; rx = m; ry = m }
                snapped = true
                shape = Shape.Round
                drawEllipse(cx, cy, rx, ry)
                return true
            }
            return false
        }

        private fun redrawStart() {
            strokeBuffer.clear()
            started = true
        }

        private fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float) {
            dir = atan2(y1 - y0, x1 - x0)
            strokeBuffer.clear()
            val r = if (lastR > 0f) lastR else radius(0.7f, 0f)
            val f = lastFlow
            stamp(x0, y0, r, f)
            segment(x0, y0, r, f, x1, y1, r, f)
            touch()
        }

        private fun drawEllipse(cx: Float, cy: Float, rx: Float, ry: Float) {
            redrawStart()
            val r = if (lastR > 0f) lastR else radius(0.7f, 0f)
            val f = lastFlow
            val n = 96
            var px = cx + rx
            var py = cy
            stamp(px, py, r, f)
            for (i in 1..n) {
                val t = (2 * PI * i / n).toFloat()
                val x = cx + rx * cos(t)
                val y = cy + ry * sin(t)
                dir = atan2(y - py, x - px)
                segment(px, py, r, f, x, y, r, f)
                px = x; py = y
            }
            touch()
        }

        /** Pen lifted: fold the stroke into the layer and remember how to undo it. */
        fun commit() {
            val p = Paint().apply {
                alpha = (opacity * 255).toInt().coerceIn(0, 255)
                if (eraser) xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            if (layer.shape != null) {
                commitInside(layer, p, eraser)
                strokeBuffer.clear()
                liveStroke = null
                touch()
                return
            }
            val entry = HashMap<Int, Bitmap?>()
            for (idx in strokeBuffer.filledTiles()) {
                val sb = strokeBuffer.tiles[idx]!!
                val old = layer.surface.tiles[idx]
                if (eraser && old == null) continue
                val nb = old?.copy(Bitmap.Config.ARGB_8888, true)
                    ?: Bitmap.createBitmap(sb.width, sb.height, Bitmap.Config.ARGB_8888)
                Canvas(nb).drawBitmap(sb, 0f, 0f, p)
                entry[idx] = old
                layer.surface.setTile(idx, nb)
                layer.dirty.add(idx)
            }
            strokeBuffer.clear()
            liveStroke = null
            if (entry.isNotEmpty()) {
                push(UndoEntry(layer, entry))
                bump()
                onStrokeCommitted?.invoke()
            } else if (eraser) {
                onNothingErased?.invoke()
            }
            touch()
        }

        fun cancel() {
            strokeBuffer.clear()
            liveStroke = null
            touch()
        }
    }

    private fun symmetry(guide: Guide, axis: Float, radial: Int): List<Sym> {
        val ax = (if (guide == Guide.Face) 0.5f else axis) * width
        val ay = axis * height
        val id = Sym({ x, y, o -> o[0] = x; o[1] = y }) { it }
        val flipX = { a: Float -> (PI - a).toFloat() }
        val flipY = { a: Float -> -a }
        return when (guide) {
            Guide.Off -> listOf(id)
            Guide.Vertical, Guide.Face -> listOf(id, Sym({ x, y, o -> o[0] = 2 * ax - x; o[1] = y }, flipX))
            Guide.Horizontal -> listOf(id, Sym({ x, y, o -> o[0] = x; o[1] = 2 * ay - y }, flipY))
            Guide.Quadrant -> listOf(
                id,
                Sym({ x, y, o -> o[0] = 2 * ax - x; o[1] = y }, flipX),
                Sym({ x, y, o -> o[0] = x; o[1] = height - y }, flipY),
                Sym({ x, y, o -> o[0] = 2 * ax - x; o[1] = height - y }) { (it + PI).toFloat() },
            )
            Guide.Radial -> {
                val n = radial.coerceIn(2, 24)
                val cx = width / 2f
                val cy = height / 2f
                List(n) { k ->
                    val a = (2 * PI * k / n).toFloat()
                    val c = cos(a)
                    val s = sin(a)
                    Sym({ x, y, o ->
                        val dx = x - cx
                        val dy = y - cy
                        o[0] = cx + dx * c - dy * s
                        o[1] = cy + dx * s + dy * c
                    }) { it + a }
                }
            }
        }
    }

    // ---------- history ----------

    /** undo keeps old tiles alive; this is how much memory it may hold before the oldest steps are dropped */
    private val historyBudget = Runtime.getRuntime().maxMemory() / 4

    private fun push(e: UndoEntry, extraWeight: Long = 0) {
        e.weight = (e.tiles?.values?.count { it != null } ?: 0) * TILE_BYTES + extraWeight
        undoStack.addLast(e)
        redoStack.clear()
        var held = undoStack.sumOf { it.weight }
        while (undoStack.size > MAX_STEPS || (undoStack.size > MIN_STEPS && held > historyBudget)) held -= undoStack.removeFirst().weight
        sync()
    }

    private fun sync() {
        undoCount = undoStack.size
        redoCount = redoStack.size
    }

    private fun clearHistory() {
        editing = null
        paintInside = null
        undoStack.clear()
        redoStack.clear()
        sync()
    }

    private fun swap(e: UndoEntry) {
        val layer = e.layer
        val tiles = e.tiles
        if (layer != null && tiles != null) for ((idx, bmp) in tiles.entries.toList()) {
            val cur = layer.surface.tiles[idx]
            layer.surface.setTile(idx, bmp)
            layer.dirty.add(idx)
            tiles[idx] = cur
        }
        val shapes = e.shapes
        if (shapes != null) for ((l, data) in shapes.entries.toList()) {
            shapes[l] = l.shape
            l.shape = data
            l.paintDirty = true
            if (data != null) renderShape(l)
        }
        val stack = e.stack
        if (stack != null) {
            val now = layers.toList()
            val nowActive = active
            layers.clear()
            layers.addAll(stack)
            active = e.stackActive.coerceIn(0, layers.lastIndex)
            // a layer coming back has had its files deleted by autosave: write all of it again
            stack.filter { it !in now }.forEach { it.dirty.addAll(it.surface.filledTiles()) }
            e.stack = now
            e.stackActive = nowActive
        }
        paintInside?.let { if (it !in layers || it.shape == null) paintInside = null }
        bump()
    }

    fun undo() {
        if (editing != null) { sessionUndo(); return }
        if (liveStroke != null || floating != null) return
        val e = undoStack.removeLastOrNull() ?: return
        swap(e)
        redoStack.addLast(e)
        sync()
        touch()
    }

    fun redo() {
        if (liveStroke != null || floating != null || editing != null) return
        val e = redoStack.removeLastOrNull() ?: return
        swap(e)
        undoStack.addLast(e)
        sync()
        touch()
    }

    private companion object {
        const val TILE_BYTES = TILE * TILE * 4L
        const val MAX_STEPS = 80
        const val MIN_STEPS = 10

        // cell states while following the paint under a tap
        const val INK: Byte = 1
        const val SEEN: Byte = 2
        const val PICKED: Byte = 3
    }
}
