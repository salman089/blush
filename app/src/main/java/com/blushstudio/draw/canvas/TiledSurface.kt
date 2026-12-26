package com.blushstudio.draw.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import kotlin.math.floor

const val TILE = 256

/**
 * A big raster split into 256 px tiles. Empty tiles cost nothing, only touched tiles are uploaded to the GPU,
 * and undo is just swapping tile references.
 */
class TiledSurface(val width: Int, val height: Int) {
    val cols = (width + TILE - 1) / TILE
    val rows = (height + TILE - 1) / TILE
    val tiles: Array<Bitmap?> = arrayOfNulls(cols * rows)
    private val canvases: Array<Canvas?> = arrayOfNulls(cols * rows)

    private companion object {
        val summed = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    }

    fun originX(idx: Int) = (idx % cols) * TILE
    fun originY(idx: Int) = (idx / cols) * TILE
    fun tileWidth(idx: Int) = minOf(TILE, width - originX(idx))
    fun tileHeight(idx: Int) = minOf(TILE, height - originY(idx))

    fun setTile(idx: Int, bmp: Bitmap?) {
        tiles[idx] = bmp
        canvases[idx] = null
    }

    private fun ensure(idx: Int): Bitmap {
        tiles[idx]?.let { return it }
        val b = Bitmap.createBitmap(tileWidth(idx), tileHeight(idx), Bitmap.Config.ARGB_8888)
        tiles[idx] = b
        canvases[idx] = null
        return b
    }

    /** Runs [block] in canvas coordinates on every tile that [bounds] overlaps. */
    fun drawShape(bounds: RectF, block: (Canvas) -> Unit) {
        val c0 = floor(bounds.left / TILE).toInt().coerceIn(0, cols - 1)
        val c1 = floor(bounds.right / TILE).toInt().coerceIn(0, cols - 1)
        val r0 = floor(bounds.top / TILE).toInt().coerceIn(0, rows - 1)
        val r1 = floor(bounds.bottom / TILE).toInt().coerceIn(0, rows - 1)
        for (r in r0..r1) for (c in c0..c1) {
            val idx = r * cols + c
            val bmp = ensure(idx)
            val cv = canvases[idx] ?: Canvas(bmp).also { canvases[idx] = it }
            cv.save()
            cv.translate(-originX(idx).toFloat(), -originY(idx).toFloat())
            block(cv)
            cv.restore()
        }
    }

    fun draw(to: Canvas, paint: Paint?) {
        for (idx in tiles.indices) {
            val b = tiles[idx] ?: continue
            to.drawBitmap(b, originX(idx).toFloat(), originY(idx).toFloat(), paint)
        }
    }

    /**
     * Draws every tile on whole screen pixels, so neighbours meet exactly and zooming never leaves hairline gaps between them.
     * [m] maps canvas to screen (zoom, move and mirroring, but no turning) and [inv] is its inverse.
     */
    fun drawAligned(to: Canvas, paint: Paint?, m: android.graphics.Matrix, inv: android.graphics.Matrix) {
        val v = FloatArray(9)
        m.getValues(v)
        val sx = v[android.graphics.Matrix.MSCALE_X]
        val sy = v[android.graphics.Matrix.MSCALE_Y]
        val tx = v[android.graphics.Matrix.MTRANS_X]
        val ty = v[android.graphics.Matrix.MTRANS_Y]
        val r = android.graphics.Rect()
        to.save()
        to.concat(inv)
        for (idx in tiles.indices) {
            val b = tiles[idx] ?: continue
            val x0 = originX(idx)
            val y0 = originY(idx)
            val ax = Math.round(tx + sx * x0)
            val bx = Math.round(tx + sx * (x0 + b.width))
            val ay = Math.round(ty + sy * y0)
            val by = Math.round(ty + sy * (y0 + b.height))
            r.set(minOf(ax, bx), minOf(ay, by), maxOf(ax, bx), maxOf(ay, by))
            if (r.right <= r.left) r.right = r.left + 1
            if (r.bottom <= r.top) r.bottom = r.top + 1
            if (sx < 0f || sy < 0f) {
                // mirrored: flip the tile inside its own whole-pixel box
                to.save()
                to.scale(if (sx < 0f) -1f else 1f, if (sy < 0f) -1f else 1f, r.exactCenterX(), r.exactCenterY())
                to.drawBitmap(b, null, r, paint)
                to.restore()
            } else {
                to.drawBitmap(b, null, r, paint)
            }
        }
        to.restore()
    }

    /**
     * Draws a turned canvas without hairlines between tiles. Two soft tile edges laid over each other would only add up to
     * part of the colour, so the tiles are summed in their own layer first and [paint] is applied to the finished picture.
     */
    fun drawTurned(to: Canvas, paint: Paint?) {
        // the extra layer covers only the painted tiles, so dragging a small sticker stays cheap
        var left = width
        var top = height
        var right = 0
        var bottom = 0
        for (idx in tiles.indices) {
            if (tiles[idx] == null) continue
            left = minOf(left, originX(idx))
            top = minOf(top, originY(idx))
            right = maxOf(right, originX(idx) + tileWidth(idx))
            bottom = maxOf(bottom, originY(idx) + tileHeight(idx))
        }
        if (right <= left) return
        val layer = to.saveLayer(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), paint)
        draw(to, summed)
        to.restoreToCount(layer)
    }

    fun filledTiles(): List<Int> = tiles.indices.filter { tiles[it] != null }

    fun clear() {
        for (i in tiles.indices) {
            tiles[i]?.recycle()
            tiles[i] = null
            canvases[i] = null
        }
    }

    fun copy(): TiledSurface {
        val out = TiledSurface(width, height)
        for (i in tiles.indices) tiles[i]?.let { out.tiles[i] = it.copy(Bitmap.Config.ARGB_8888, true) }
        return out
    }
}
