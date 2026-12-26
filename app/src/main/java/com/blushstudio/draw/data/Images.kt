package com.blushstudio.draw.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas

import android.graphics.Matrix
import android.graphics.Paint

import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.blushstudio.draw.R

object Images {

    /** Reads a photo the user picked, shrunk so its longest side is at most [maxSide], and turned upright. */
    fun load(ctx: Context, uri: Uri, maxSide: Int = 2048): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (raw == null) null else {
            val deg = ctx.contentResolver.openInputStream(uri)?.use { s ->
                when (android.media.ExifInterface(s).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    6 -> 90f
                    3 -> 180f
                    8 -> 270f
                    else -> 0f
                }
            } ?: 0f
            val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
            val m = Matrix().apply { postRotate(deg); postScale(scale, scale) }
            if (deg == 0f && scale == 1f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        }
    } catch (_: Throwable) {
        null
    }

    /** A picture prepared for line art: not tiny (lines would look blocky) and not huge (memory), long side kept between 2048 and 3000. */
    fun forOutline(bmp: Bitmap): Bitmap {
        val long = maxOf(bmp.width, bmp.height)
        val target = long.coerceIn(2048, 3000)
        if (target == long) return bmp
        val k = target.toFloat() / long
        return Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
    }

    /**
     * Finds the [n] main colors of a picture (k-means on a tiny copy), softly lightened so they sit well on a blush page.
     * Returned from darkest to lightest.
     */
    fun palette(bmp: Bitmap, n: Int = 12): List<Int> {
        val small = Bitmap.createScaledBitmap(bmp, 48, (48f * bmp.height / bmp.width).toInt().coerceIn(8, 96), true)
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        val pts = px.filter { (it ushr 24) > 128 }.map { floatArrayOf(((it shr 16) and 255).toFloat(), ((it shr 8) and 255).toFloat(), (it and 255).toFloat()) }
        if (pts.isEmpty()) return emptyList()
        val k = minOf(n, pts.size)
        // start from evenly spaced pixels along the brightness order so the result is always the same
        val sorted = pts.sortedBy { it[0] * 0.3f + it[1] * 0.59f + it[2] * 0.11f }
        val centers = Array(k) { sorted[(it * (sorted.size - 1)) / maxOf(1, k - 1)].copyOf() }
        val owner = IntArray(pts.size)
        repeat(10) {
            for (i in pts.indices) {
                var best = 0
                var bd = Float.MAX_VALUE
                for (c in 0 until k) {
                    val dr = pts[i][0] - centers[c][0]; val dg = pts[i][1] - centers[c][1]; val db = pts[i][2] - centers[c][2]
                    val d = dr * dr + dg * dg + db * db
                    if (d < bd) { bd = d; best = c }
                }
                owner[i] = best
            }
            val sum = Array(k) { FloatArray(4) }
            for (i in pts.indices) { val s = sum[owner[i]]; s[0] += pts[i][0]; s[1] += pts[i][1]; s[2] += pts[i][2]; s[3] += 1f }
            for (c in 0 until k) if (sum[c][3] > 0f) for (j in 0..2) centers[c][j] = sum[c][j] / sum[c][3]
        }
        return centers.sortedBy { it[0] * 0.3f + it[1] * 0.59f + it[2] * 0.11f }
            .map { 0xFF000000.toInt() or (it[0].toInt().coerceIn(0, 255) shl 16) or (it[1].toInt().coerceIn(0, 255) shl 8) or it[2].toInt().coerceIn(0, 255) }
            .distinct()
    }

    enum class TextStyle(val label: String) { Serif("Serif"), Clean("Clean"), Bold("Bold") }

    /** Draws [text] (may have several lines) into a transparent bitmap, tight around the letters. */
    fun text(ctx: Context, text: String, style: TextStyle, argb: Int): Bitmap {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argb
            textSize = 160f
            typeface = ctx.resources.getFont(if (style == TextStyle.Serif) R.font.fraunces else R.font.plus_jakarta_sans)
            if (Build.VERSION.SDK_INT >= 26) {
                fontVariationSettings = when (style) {
                    TextStyle.Serif -> "'wght' 700, 'opsz' 72"
                    TextStyle.Clean -> "'wght' 500"
                    TextStyle.Bold -> "'wght' 800"
                }
            }
        }
        val lines = text.lines()
        val widest = lines.maxOf { paint.measureText(it) }.coerceIn(80f, 1800f)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, widest.toInt() + 4)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.05f).build()
        val pad = 24
        val bmp = Bitmap.createBitmap(layout.width + pad * 2, layout.height + pad * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate(pad.toFloat(), pad.toFloat())
        layout.draw(c)
        return bmp
    }

    /** Draws a Compose icon into a bitmap, filled with [argb] (used to turn a sticker icon into pixels). */
    fun icon(painter: Painter, argb: Int, px: Int): Bitmap {
        val img = ImageBitmap(px, px)
        val size = Size(px.toFloat(), px.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(img), size) {
            with(painter) { draw(size, colorFilter = ColorFilter.tint(androidx.compose.ui.graphics.Color(argb))) }
        }
        return img.asAndroidBitmap()
    }
}
