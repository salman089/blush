package com.blushstudio.draw.ui.draw

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.blushstudio.draw.canvas.BrushCatalog
import com.blushstudio.draw.canvas.BrushParams
import com.blushstudio.draw.canvas.CanvasEngine
import com.blushstudio.draw.canvas.ColorAdjust
import com.blushstudio.draw.canvas.Layer
import com.blushstudio.draw.canvas.Outlines
import com.blushstudio.draw.canvas.ShapeData
import com.blushstudio.draw.canvas.ShapeParts
import com.blushstudio.draw.canvas.ShapeRenderer
import com.blushstudio.draw.canvas.ShapeKind
import com.blushstudio.draw.canvas.ShapeOptions
import com.blushstudio.draw.canvas.ShapeStyle
import com.blushstudio.draw.data.StickerShape

enum class Guide(val label: String) {
    Off("Off"), Vertical("Vertical"), Horizontal("Horizontal"), Quadrant("Quadrant"), Radial("Radial"), Face("Face guide")
}

enum class Tool { Brush, Eraser, Shape, Fill }

enum class StudioTab(val label: String) { Brushes("Brushes"), Color("Color"), Layers("Layers"), Stickers("Stickers"), Tools("Tools") }

/** The accent she starts drawing with. */
private val FirstColor = Color(0xFFE9548A)

/** Everything the drawing page and its panels share. */
@Stable
class DrawState(val engine: CanvasEngine) {

    // ---------- tools ----------

    var tool by mutableStateOf(Tool.Brush)
        private set
    val eraser get() = tool == Tool.Eraser
    val fill get() = tool == Tool.Fill

    /** the small settings panel of the current tool is showing */
    var toolPanel by mutableStateOf(false)

    var category by mutableIntStateOf(2)
    var brush by mutableIntStateOf(0)
    var size by mutableFloatStateOf(0.3f)
    var opacity by mutableFloatStateOf(1f)
    var stabilize by mutableFloatStateOf(0.35f)
    var eraserSize by mutableFloatStateOf(0.45f)

    var shapeKind by mutableStateOf(ShapeKind.Rectangle)
    var shapeStyle by mutableStateOf(ShapeStyle.Outline)
    var shapeWidth by mutableFloatStateOf(0.35f)
    var shapeProportional by mutableStateOf(false)

    /** Shapes tool: 0 = draw your own filled shape, 1 = a bendable line, 2 = drag out a geometric shape. */
    var shapeMode by mutableIntStateOf(0)
    var penOutline by mutableStateOf(false)
    var penTaper by mutableStateOf(true)
    val penOn get() = tool == Tool.Shape && !stamp && shapeMode < 2
    /** set by the canvas: the middle of the screen on the page, and how much page it shows */
    var visibleCentre: (() -> FloatArray)? = null
    var say: ((String) -> Unit)? = null

    fun penShape(points: FloatArray): Boolean {
        val closed = shapeMode == 0 && !Outlines.isStraight(points)
        val nodes = Outlines.fromStroke(points, closed) ?: return true
        val data = ShapeData(nodes, closed, color.toArgb(), line = shapeLine, outline = closed && penOutline, taper = !closed && penTaper)
        return engine.addShapes(listOf("Shape" to data))
    }

    fun addPart(part: ShapeParts.Part): Boolean {
        val at = visibleCentre?.invoke() ?: floatArrayOf(engine.width / 2f, engine.height / 2f, engine.width.toFloat())
        closeToolPanel()
        val width = part.width * minOf(at[2], engine.width.toFloat(), engine.height.toFloat())
        return engine.addShapes(ShapeParts.build(part, at[0], at[1], width))
    }

    fun startPaintInside() {
        engine.startPaintInside()
        // the shape's own colour would not show on it: start on its shadow shade
        engine.paintInside?.shape?.let { if (color.toArgb() == it.color) choose(Color(ShapeRenderer.shadowOf(it.color))) }
        if (tool != Tool.Eraser) tool = Tool.Brush
        stamp = false
    }

    /** Tapping a tool picks it; tapping the one in use shows or hides its settings. Eraser and shapes show them at once. */
    fun choose(t: Tool) {
        val again = tool == t && !stamp
        val wasOpen = toolPanel
        closePopups()
        endModes()
        // painting inside a shape goes on while she switches between brush and eraser
        if (t != Tool.Brush && t != Tool.Eraser) engine.stopPaintInside()
        stamp = false
        tool = t
        toolPanel = when (t) {
            Tool.Eraser, Tool.Shape -> !(again && wasOpen)
            Tool.Brush -> again && !wasOpen
            Tool.Fill -> false
        }
    }

    fun closeToolPanel() { toolPanel = false }

    /** Picks a brush from the studio's full list and puts it in her hand, leaving the studio open. */
    fun useBrush(cat: Int, index: Int) {
        category = cat
        brush = index
        tool = Tool.Brush
        stamp = false
    }

    fun leaveFill() { if (tool == Tool.Fill) tool = Tool.Brush }

    // ---------- colour ----------

    var color by mutableStateOf(FirstColor)
        private set
    var hue by mutableFloatStateOf(338f)
    var saturation by mutableFloatStateOf(0.64f)
    var value by mutableFloatStateOf(0.91f)
    var palette by mutableIntStateOf(0)
    var photoPalette by mutableStateOf<List<Color>?>(null)
    val recent = mutableStateListOf(Color(0xFF000000), Color(0xFFFFFFFF), FirstColor, Color(0xFF8156DB), Color(0xFF2F74E6), Color(0xFF43A047), Color(0xFFF7C600))

    /** Picks a colour from anywhere (chart, eyedropper, recents) and keeps the wheel pointing at it. */
    fun choose(c: Color) {
        color = c
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
        // greys have no hue of their own: keep the wheel where it was
        if (hsv[1] > 0.001f) hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
    }

    /** Picks from the wheel and brightness slider. */
    fun wheel(h: Float = hue, s: Float = saturation, v: Float = value) {
        hue = h; saturation = s.coerceIn(0f, 1f); value = v.coerceIn(0f, 1f)
        color = Color.hsv(hue.coerceIn(0f, 359.9f), saturation, value)
    }

    fun pushRecent(c: Color) {
        if (recent.firstOrNull() == c) return
        recent.remove(c)
        recent.add(0, c)
        while (recent.size > 8) recent.removeAt(recent.lastIndex)
    }

    // ---------- page ----------

    var guide by mutableStateOf(Guide.Off)
    var lastGuide = Guide.Vertical
    var axis by mutableFloatStateOf(0.5f)
    var radial by mutableIntStateOf(8)
    var valuesMode by mutableStateOf(false)
    var flipped by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var shapeSnap by mutableStateOf(true)
    var fitTick by mutableIntStateOf(0)
    /** screen pixels per canvas pixel, for true-size previews */
    var viewScale by mutableFloatStateOf(1f)

    var onFill: ((Int, Int) -> Unit)? = null

    // ---------- modes ----------

    var lasso by mutableStateOf(false)
    /** waiting for a tap on the drawing to pick up and stretch */
    var selecting by mutableStateOf(false)
    var onSelect: ((Float, Float, Float) -> Unit)? = null
    var adjusting by mutableStateOf(false)
    var adjHue by mutableFloatStateOf(0.5f)
    var adjSat by mutableFloatStateOf(0.5f)
    var adjBright by mutableFloatStateOf(0.5f)
    var adjContrast by mutableFloatStateOf(0.5f)
    var floatCommit: (() -> Unit)? = null
    var floatCancel: (() -> Unit)? = null
    val transforming get() = engine.floating != null
    var eyedropper by mutableStateOf(false)

    // ---------- popups ----------

    var studioOpen by mutableStateOf(false)
    var studioTab by mutableStateOf(StudioTab.Brushes)
    var mirrorOpen by mutableStateOf(false)
    var actionsOpen by mutableStateOf(false)
    val anyPopup get() = studioOpen || mirrorOpen || actionsOpen

    fun openStudio(tab: StudioTab) {
        val same = studioOpen && studioTab == tab
        if (tab == StudioTab.Layers || tab == StudioTab.Stickers) engine.stopPaintInside()
        closePopups()
        closeToolPanel()
        studioTab = tab
        studioOpen = !same
    }

    fun closePopups() {
        studioOpen = false
        mirrorOpen = false
        actionsOpen = false
    }

    // ---------- stickers, text, photos ----------

    var stickerSet by mutableIntStateOf(0)
    var stickerOutline by mutableStateOf(true)
    var stickerWeight by mutableFloatStateOf(0.35f)
    var stamp by mutableStateOf(false)
    /** the sticker the stamp brush repeats */
    var stampShape by mutableStateOf<StickerShape?>(null)
    var stampBitmap by mutableStateOf<android.graphics.Bitmap?>(null)
    var reference by mutableStateOf<android.graphics.Bitmap?>(null)
    var refOn by mutableStateOf(true)
    var refGhost by mutableStateOf(true)
    var refAlpha by mutableFloatStateOf(0.4f)
    var textOpen by mutableStateOf(false)
    /** a photo waiting in the "Outline from photo" screen */
    var outlineSource by mutableStateOf<android.graphics.Bitmap?>(null)
    var exportFormat by mutableStateOf(com.blushstudio.draw.data.Exporter.Format.Png)

    val layers: List<Layer> get() = engine.layers
    var layer: Int
        get() = engine.active
        set(v) { engine.active = v }

    val mirrorOn get() = guide != Guide.Off

    fun params(): BrushParams {
        val spec = if (eraser) BrushCatalog.eraser else BrushCatalog.spec(category, brush)
        return BrushParams(color.toArgb(), if (eraser) eraserSize else size, if (eraser) 1f else opacity, stabilize, eraser, guide, axis, spec, radial, shapeSnap)
    }

    /** Line width of outline shapes in canvas pixels; scales with the canvas so it looks the same on any paper. */
    val shapeLine: Float get() = (3f + 90f * shapeWidth * shapeWidth) * maxOf(engine.width, engine.height) / 3200f

    fun shapeOptions() = ShapeOptions(shapeKind, shapeStyle, shapeLine, shapeProportional)

    fun toggleMirror() {
        if (guide == Guide.Off) guide = lastGuide else { lastGuide = guide; guide = Guide.Off }
    }

    fun pick(g: Guide) {
        guide = g
        if (g != Guide.Off) lastGuide = g
    }

    fun adjustMatrix() = ColorAdjust.matrix((adjHue - 0.5f) * 360f, adjSat * 2f, (adjBright - 0.5f), 0.5f + adjContrast)

    fun resetAdjust() { adjHue = 0.5f; adjSat = 0.5f; adjBright = 0.5f; adjContrast = 0.5f }

    private fun endModes() {
        lasso = false
        selecting = false
        eyedropper = false
    }

    private fun enterMode() {
        engine.closeShape(true)
        closePopups()
        closeToolPanel()
        leaveFill()
        endModes()
    }

    fun startEyedropper() { enterMode(); eyedropper = true }

    fun startTransform(): Boolean {
        enterMode()
        engine.stopPaintInside()
        val l = engine.activeLayer()
        return if (l?.shape != null) engine.openShape(l) else engine.beginFloat(null)
    }

    fun startLasso() { enterMode(); engine.stopPaintInside(); lasso = true }

    fun startSelect() { enterMode(); engine.stopPaintInside(); stamp = false; selecting = true }

    fun onLasso(path: android.graphics.Path) { lasso = false; engine.beginFloat(path) }

    fun startAdjust() { enterMode(); engine.stopPaintInside(); resetAdjust(); adjusting = true }

    fun startFullscreen() { enterMode(); fullscreen = true; fitTick++ }

    /** Puts a photo, sticker or text on the page as an object you can move, pinch and turn. */
    fun placeBitmap(b: android.graphics.Bitmap, fit: Float = 0.6f): Boolean { enterMode(); engine.stopPaintInside(); stamp = false; return engine.beginFloatBitmap(b, fit) }

    // ---------- what she had in her hand last time ----------

    fun restore(ctx: Context) {
        val p = ctx.getSharedPreferences("blush_draw", Context.MODE_PRIVATE)
        category = p.getInt("category", category).coerceIn(0, BrushCatalog.sets.lastIndex)
        brush = p.getInt("brush", brush).coerceIn(0, BrushCatalog.sets[category].lastIndex)
        size = p.getFloat("size", size)
        opacity = p.getFloat("opacity", opacity)
        stabilize = p.getFloat("stabilize", stabilize)
        eraserSize = p.getFloat("eraser", eraserSize)
        shapeKind = ShapeKind.entries.getOrElse(p.getInt("shape", 0)) { ShapeKind.Rectangle }
        shapeStyle = ShapeStyle.entries.getOrElse(p.getInt("shapeStyle", 0)) { ShapeStyle.Outline }
        shapeWidth = p.getFloat("shapeWidth", shapeWidth)
        shapeProportional = p.getBoolean("shapeProportional", false)
        shapeMode = p.getInt("shapeMode", 0).coerceIn(0, 2)
        penOutline = p.getBoolean("penOutline", false)
        penTaper = p.getBoolean("penTaper", true)
        shapeSnap = p.getBoolean("snap", true)
        stickerOutline = p.getBoolean("stickerOutline", true)
        stickerWeight = p.getFloat("stickerWeight", stickerWeight)
        stickerSet = p.getInt("stickerSet", 0)
        p.getString("recent", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.isNotEmpty() }?.let { list ->
            recent.clear(); recent.addAll(list.map { Color(it) })
        }
        if (p.contains("color")) choose(Color(p.getInt("color", 0)))
    }

    fun persist(ctx: Context) {
        ctx.getSharedPreferences("blush_draw", Context.MODE_PRIVATE).edit()
            .putInt("category", category).putInt("brush", brush)
            .putFloat("size", size).putFloat("opacity", opacity).putFloat("stabilize", stabilize).putFloat("eraser", eraserSize)
            .putInt("shape", shapeKind.ordinal).putInt("shapeStyle", shapeStyle.ordinal).putFloat("shapeWidth", shapeWidth)
            .putBoolean("shapeProportional", shapeProportional).putBoolean("snap", shapeSnap)
            .putInt("shapeMode", shapeMode).putBoolean("penOutline", penOutline).putBoolean("penTaper", penTaper)
            .putBoolean("stickerOutline", stickerOutline).putFloat("stickerWeight", stickerWeight).putInt("stickerSet", stickerSet)
            .putString("recent", recent.joinToString(",") { it.toArgb().toString() })
            .putInt("color", color.toArgb())
            .apply()
    }
}
