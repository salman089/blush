package com.blushstudio.draw.canvas

import android.graphics.Bitmap
import kotlin.math.abs

/** Paint-bucket math. Pure functions, safe to run on a background thread. */
object FloodFill {
    /**
     * Finds the area around ([x], [y]) in the flattened picture [pixels] whose color is within [tolerance] of the
     * pixel you touched, grows it by [grow] pixels so it tucks under anti-aliased lines, and returns it as
     * 256 px tile overlays painted in [color]. Returns null when there is nothing to fill.
     */
    fun compute(pixels: IntArray, w: Int, h: Int, x: Int, y: Int, color: Int, tolerance: Int, grow: Int): Map<Int, Bitmap>? {
        if (x !in 0 until w || y !in 0 until h) return null
        val target = pixels[y * w + x]
        var mask = ByteArray(w * h)
        val stack = IntArray(w * h / 2 + 16)
        var sp = 0

        fun near(i: Int): Boolean {
            val p = pixels[i]
            return abs((p ushr 24) - (target ushr 24)) <= tolerance &&
                abs(((p shr 16) and 255) - ((target shr 16) and 255)) <= tolerance &&
                abs(((p shr 8) and 255) - ((target shr 8) and 255)) <= tolerance &&
                abs((p and 255) - (target and 255)) <= tolerance
        }

        stack[sp++] = y * w + x
        var filled = 0
        while (sp > 0) {
            val seed = stack[--sp]
            if (mask[seed].toInt() != 0 || !near(seed)) continue
            val row = seed / w
            var l = seed % w
            var r = l
            while (l > 0 && mask[row * w + l - 1].toInt() == 0 && near(row * w + l - 1)) l--
            while (r < w - 1 && mask[row * w + r + 1].toInt() == 0 && near(row * w + r + 1)) r++
            for (cx in l..r) mask[row * w + cx] = 1
            filled += r - l + 1
            for (ny in intArrayOf(row - 1, row + 1)) {
                if (ny < 0 || ny >= h) continue
                var inRun = false
                for (cx in l..r) {
                    val i = ny * w + cx
                    val ok = mask[i].toInt() == 0 && near(i)
                    if (ok && !inRun && sp < stack.size) { stack[sp++] = i; inRun = true } else if (!ok) inRun = false
                }
            }
        }
        if (filled == 0) return null

        repeat(grow) {
            val next = mask.copyOf()
            for (yy in 0 until h) for (xx in 0 until w) {
                val i = yy * w + xx
                if (mask[i].toInt() != 0) continue
                if ((xx > 0 && mask[i - 1].toInt() != 0) || (xx < w - 1 && mask[i + 1].toInt() != 0) ||
                    (yy > 0 && mask[i - w].toInt() != 0) || (yy < h - 1 && mask[i + w].toInt() != 0)
                ) next[i] = 1
            }
            mask = next
        }

        val cols = (w + TILE - 1) / TILE
        val rows = (h + TILE - 1) / TILE
        val out = HashMap<Int, Bitmap>()
        val solid = color or (0xFF shl 24)
        val buf = IntArray(TILE * TILE)
        for (ty in 0 until rows) for (tx in 0 until cols) {
            val tw = minOf(TILE, w - tx * TILE)
            val th = minOf(TILE, h - ty * TILE)
            var any = false
            for (yy in 0 until th) for (xx in 0 until tw) {
                val on = mask[(ty * TILE + yy) * w + tx * TILE + xx].toInt() != 0
                buf[yy * tw + xx] = if (on) solid else 0
                if (on) any = true
            }
            if (!any) continue
            val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
            bmp.setPixels(buf, 0, tw, 0, 0, tw, th)
            out[ty * cols + tx] = bmp
        }
        return out
    }

    fun flatten(engine: CanvasEngine, capture: List<CanvasEngine.RenderLayer>, paper: Int): IntArray {
        val bmp = engine.render(capture, paper, 1f)
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        bmp.recycle()
        return px
    }

}
