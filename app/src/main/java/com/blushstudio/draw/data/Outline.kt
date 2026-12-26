package com.blushstudio.draw.data

import android.graphics.Bitmap
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Turns a photo into a coloring-book outline: dark lines on a see-through background, so color painted on a layer underneath shows
 * through between the lines. Everything is measured relative to the picture size, so a small preview looks like the full-size result.
 */
object Outline {

    /**
     * Canny-style line finder: colour gradients -> thin ridges -> strong lines plus the weak edges attached to them -> short specks dropped
     * -> every line grown to one even, soft-edged width. That is what makes it look like a coloring-book page and not a smudged photo.
     *
     * @param detail 0..1: how many lines to keep (higher = more fine detail)
     * @param thickness 0..1: how bold the lines are
     * @param smooth 0..1: how much to calm photo noise before finding edges (higher = cleaner, fewer scribbles)
     */
    fun make(src: Bitmap, detail: Float, thickness: Float, smooth: Float, lineColor: Int = 0xFF2A1722.toInt()): Bitmap {
        val w = src.width
        val h = src.height
        val n = w * h
        val unit = max(w, h) / 1000f // 1 at 1000 px, so settings feel the same at any size
        val px = IntArray(n)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // 1. colour gradient: blur each channel a little, Sobel it, and add up the structure tensor of the three channels
        val blurR = max(1, ((0.5f + smooth * 2.2f) * unit).roundToInt())
        val ch = FloatArray(n)
        val tmp = FloatArray(n)
        val gxx = FloatArray(n)
        val gyy = FloatArray(n)
        val gxy = FloatArray(n)
        for (c in 0 until 3) {
            val shift = 16 - 8 * c
            for (i in 0 until n) {
                val p = px[i]
                val a = p ushr 24
                // see-through parts of a picture count as white paper
                ch[i] = (((p shr shift) and 255) * a / 255 + (255 - a)).toFloat()
            }
            boxBlurF(ch, tmp, w, h, blurR)
            boxBlurF(ch, tmp, w, h, blurR)
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val i = row + x
                    val gx = (ch[i - w + 1] + 2 * ch[i + 1] + ch[i + w + 1]) - (ch[i - w - 1] + 2 * ch[i - 1] + ch[i + w - 1])
                    val gy = (ch[i + w - 1] + 2 * ch[i + w] + ch[i + w + 1]) - (ch[i - w - 1] + 2 * ch[i - w] + ch[i - w + 1])
                    gxx[i] += gx * gx; gyy[i] += gy * gy; gxy[i] += gx * gy
                }
            }
        }

        // 2. strength and direction of the strongest change at each pixel
        val mag = tmp
        val dir = ByteArray(n)
        var maxMag = 1f
        for (i in 0 until n) {
            val a = gxx[i]; val b = gyy[i]; val c = gxy[i]
            val l1 = 0.5f * (a + b + sqrt((a - b) * (a - b) + 4f * c * c))
            val m = sqrt(l1)
            mag[i] = m
            if (m > maxMag) maxMag = m
            val deg = Math.toDegrees(0.5 * atan2((2f * c).toDouble(), (a - b).toDouble())) // -90..90, the direction across the edge
            dir[i] = when {
                deg > -22.5 && deg <= 22.5 -> 0
                deg > 22.5 && deg <= 67.5 -> 1
                deg > -67.5 && deg <= -22.5 -> 3
                else -> 2
            }.toByte()
        }

        // 3. thin the edges to one pixel: keep a pixel only if it is the strongest across the edge
        val ridge = gxx // reuse
        java.util.Arrays.fill(ridge, 0f)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val m = mag[i]
                if (m <= 0f) continue
                val off = when (dir[i].toInt()) { 0 -> 1; 1 -> w + 1; 2 -> w; else -> w - 1 }
                if (m >= mag[i - off] && m >= mag[i + off]) ridge[i] = m
            }
        }

        // 4. what is "strong" is judged against the picture itself, from the ridge pixels
        val bins = 1024
        val hist = IntArray(bins)
        var ridgeCount = 0
        for (i in 0 until n) { val m = ridge[i]; if (m > 0f) { hist[min(bins - 1, (m / maxMag * (bins - 1)).toInt())]++; ridgeCount++ } }
        val keep = (0.08f + 0.42f * detail) // share of ridge pixels that start a line
        var acc = 0
        var hiBin = 0
        val want = (ridgeCount * (1f - keep)).toInt()
        for (b in 0 until bins) { acc += hist[b]; if (acc >= want) { hiBin = b; break } }
        val high = max(18f, hiBin.toFloat() / (bins - 1) * maxMag)
        val low = high * 0.42f

        // 5. hysteresis: strong ridge pixels, plus weaker ones touching them
        val edge = ByteArray(n) // 0 none, 1 line, 2 seen
        val stack = IntArray(n)
        var sp = 0
        for (i in 0 until n) if (ridge[i] >= high) { edge[i] = 1; stack[sp++] = i }
        val nb = intArrayOf(-w - 1, -w, -w + 1, -1, 1, w - 1, w, w + 1)
        while (sp > 0) {
            val i = stack[--sp]
            for (k in nb) {
                val j = i + k
                if (j < 0 || j >= n || edge[j].toInt() != 0) continue
                if (ridge[j] >= low) { edge[j] = 1; stack[sp++] = j }
            }
        }

        // 6. drop short specks (they are noise, not drawing)
        val minLen = max(3, ((24f - 18f * detail) * unit).roundToInt())
        for (s in 0 until n) {
            if (edge[s].toInt() != 1) continue
            var head = 0
            var tail = 0
            stack[tail++] = s; edge[s] = 2
            while (head < tail) {
                val i = stack[head++]
                for (k in nb) {
                    val j = i + k
                    if (j < 0 || j >= n || edge[j].toInt() != 1) continue
                    edge[j] = 2; stack[tail++] = j
                }
            }
            if (tail < minLen) for (q in 0 until tail) edge[stack[q]] = 0
        }

        // 7. grow every line to the same width: distance to the nearest line, then a soft edge at the radius
        val dist = ridge
        val far = 1e9f
        for (i in 0 until n) dist[i] = if (edge[i].toInt() == 2) 0f else far
        val d1 = 1f
        val d2 = 1.41421356f
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                var d = dist[i]
                if (x > 0) d = min(d, dist[i - 1] + d1)
                if (y > 0) {
                    d = min(d, dist[i - w] + d1)
                    if (x > 0) d = min(d, dist[i - w - 1] + d2)
                    if (x < w - 1) d = min(d, dist[i - w + 1] + d2)
                }
                dist[i] = d
            }
        }
        for (y in h - 1 downTo 0) {
            val row = y * w
            for (x in w - 1 downTo 0) {
                val i = row + x
                var d = dist[i]
                if (x < w - 1) d = min(d, dist[i + 1] + d1)
                if (y < h - 1) {
                    d = min(d, dist[i + w] + d1)
                    if (x < w - 1) d = min(d, dist[i + w + 1] + d2)
                    if (x > 0) d = min(d, dist[i + w - 1] + d2)
                }
                dist[i] = d
            }
        }
        val radius = max(0.9f, (0.7f + thickness * 2.6f) * unit)
        val rgb = lineColor and 0xFFFFFF
        val out = IntArray(n)
        for (i in 0 until n) {
            val a = (radius + 0.5f - dist[i]).coerceIn(0f, 1f)
            out[i] = if (a <= 0.02f) 0 else (((a * 255f).toInt()) shl 24) or rgb
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    /** Horizontal then vertical running average, in place ([tmp] is scratch). Edges repeat the border pixel. */
    private fun boxBlurF(a: FloatArray, tmp: FloatArray, w: Int, h: Int, r: Int) {
        val d = (2 * r + 1).toFloat()
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (x in -r..r) sum += a[row + x.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[row + x] = sum / d
                sum += a[row + min(w - 1, x + r + 1)] - a[row + max(0, x - r)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (y in -r..r) sum += tmp[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                a[y * w + x] = sum / d
                sum += tmp[min(h - 1, y + r + 1) * w + x] - tmp[max(0, y - r) * w + x]
            }
        }
    }

    /** A smaller copy for the live preview. */
    fun shrink(src: Bitmap, longSide: Int): Bitmap {
        val k = longSide.toFloat() / max(src.width, src.height)
        if (k >= 1f) return src
        return Bitmap.createScaledBitmap(src, (src.width * k).roundToInt().coerceAtLeast(1), (src.height * k).roundToInt().coerceAtLeast(1), true)
    }
}
