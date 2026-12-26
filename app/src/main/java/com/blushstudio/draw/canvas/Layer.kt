package com.blushstudio.draw.canvas

import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

val BlendModes = listOf("Normal", "Multiply", "Screen", "Add", "Overlay", "Darken", "Lighten")

/** One raster layer. [locked] marks the paper, which is drawn by the page and holds no pixels. */
@Stable
class Layer(
    name: String,
    blend: String = "Normal",
    opacity: Float = 1f,
    visible: Boolean = true,
    val locked: Boolean = false,
    width: Int,
    height: Int,
    val id: String = UUID.randomUUID().toString().take(8),
) {
    /** Tiles changed since the last autosave (a null bitmap there means the tile was emptied). */
    val dirty = HashSet<Int>()
    var name by mutableStateOf(name)
    var blend by mutableStateOf(blend)
    var opacity by mutableFloatStateOf(opacity)
    var visible by mutableStateOf(visible)
    var surface = TiledSurface(width, height)

    /** Set while this layer is an editable shape; its tiles are then just a picture of it. */
    var shape by mutableStateOf<ShapeData?>(null)
    /** The painted-inside tiles changed since the last save. */
    var paintDirty = false

    /** Un-premultiplied ARGB of this layer alone at a canvas point (0 where nothing is drawn). */
    fun sampleAt(x: Int, y: Int): Int {
        if (x < 0 || y < 0 || x >= surface.width || y >= surface.height) return 0
        val t = surface.tiles[(y / TILE) * surface.cols + (x / TILE)] ?: return 0
        return t.getPixel(x % TILE, y % TILE)
    }

    fun xfermode(): PorterDuffXfermode? = when (blend) {
        "Multiply" -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        "Screen" -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        "Add" -> PorterDuffXfermode(PorterDuff.Mode.ADD)
        "Overlay" -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
        "Darken" -> PorterDuffXfermode(PorterDuff.Mode.DARKEN)
        "Lighten" -> PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
        else -> null
    }
}
