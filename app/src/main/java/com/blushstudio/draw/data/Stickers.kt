package com.blushstudio.draw.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Stickers as geometry in a 24 x 24 box. [body] pieces are merged into one silhouette, so an outline sticker is a single clean
 * edge with an empty middle, ready to be coloured by hand. [detail] lines are drawn on top (a flower's heart, a leaf's vein).
 */
class StickerShape(val name: String, val body: List<String>, val detail: List<String> = emptyList())

private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

private fun ring(petals: Int, distance: Float, r: Float): List<String> = List(petals) { i ->
    val a = -PI / 2 + i * 2 * PI / petals
    circle(12f + (cos(a) * distance).toFloat(), 12f + (sin(a) * distance).toFloat(), r)
}

private fun star(points: Int, outer: Float, inner: Float): String {
    val sb = StringBuilder()
    for (i in 0 until points * 2) {
        val a = -PI / 2 + i * PI / points
        val r = if (i % 2 == 0) outer else inner
        sb.append(if (i == 0) "M" else "L").append(12f + (cos(a) * r).toFloat()).append(' ').append(12f + (sin(a) * r).toFloat())
    }
    return sb.append('z').toString()
}

object Stickers {
    val sets: List<Pair<String, List<StickerShape>>> = listOf(
        "Stars" to listOf(
            StickerShape("Star", listOf(star(5, 10.5f, 4.6f))),
            StickerShape("Round star", listOf(star(5, 10.5f, 6.2f))),
            StickerShape("Twinkle", listOf("M12 1.5C13 8 16 11 22.5 12 16 13 13 16 12 22.5 11 16 8 13 1.5 12 8 11 11 8 12 1.5z")),
            StickerShape("Burst", listOf(star(8, 10.5f, 5.6f))),
            StickerShape("Six point", listOf(star(6, 10.5f, 5.4f))),
            StickerShape("Sunshine", listOf(star(12, 10.5f, 7.6f)), listOf(circle(12f, 12f, 4f))),
            StickerShape("Moon", listOf("M20 15A9 9 0 0 1 9 3.9 9 9 0 1 0 20 15z")),
            StickerShape("Cloud", listOf("M7 19a4.6 4.6 0 0 1-.8-9.1A6.1 6.1 0 0 1 17.7 8.4 5.4 5.4 0 0 1 17.8 19z")),
        ),
        "Hearts" to listOf(
            StickerShape("Heart", listOf("M12 21S3 15.8 3 9.2A4.8 4.8 0 0 1 12 6.8 4.8 4.8 0 0 1 21 9.2C21 15.8 12 21 12 21z")),
            StickerShape("Plump heart", listOf("M12 21C5 17 2 13 2 9a5 5 0 0 1 10-1 5 5 0 0 1 10 1c0 4-3 8-10 12z")),
            StickerShape("Two hearts", listOf("M9 19S2 15 2 10a3.7 3.7 0 0 1 7-1.8A3.7 3.7 0 0 1 16 10c0 5-7 9-7 9z", "M17 11s-4-2.3-4-5.2A2.1 2.1 0 0 1 17 4.7a2.1 2.1 0 0 1 4 1.1C21 8.7 17 11 17 11z")),
            StickerShape("Bow", listOf("M12 12C9 8 5 6 3.5 7.5 2.5 10 2.5 14 3.5 16.5 5 18 9 16 12 12z", "M12 12c3-4 7-6 8.5-4.5 1 2.5 1 6.5 0 9C19 18 15 16 12 12z"), listOf(circle(12f, 12f, 2.1f))),
        ),
        "Garden" to listOf(
            StickerShape("Flower", ring(6, 5.6f, 3.7f) + circle(12f, 12f, 5f), listOf(circle(12f, 12f, 3f))),
            StickerShape("Daisy", ring(10, 7.2f, 2.5f) + circle(12f, 12f, 7f), listOf(circle(12f, 12f, 3.4f))),
            StickerShape("Blossom", ring(5, 5f, 4.6f) + circle(12f, 12f, 4f), listOf(circle(12f, 12f, 2.2f))),
            StickerShape("Butterfly", listOf("M12 12C9 4 2.5 3 3 8.5c.4 4 5 5 9 3.5z", "M12 12c3-8 9.5-9 9-3.5-.4 4-5 5-9 3.5z", "M12 12c-5 0-8 4-6 7.5 2 2.5 5-.5 6-7.5z", "M12 12c5 0 8 4 6 7.5-2 2.5-5-.5-6-7.5z"), listOf("M12 7v13", "M12 7 9.5 3.5", "M12 7l2.5-3.5")),
            StickerShape("Leaf", listOf("M4 20C4 9.5 10.5 4 20.5 3.5 20.5 14 14.5 20.5 4 20z"), listOf("M4 20 15 9")),
            StickerShape("Tulip", listOf("M5 4l3.5 3L12 3l3.5 4L19 4v6a7 7 0 0 1-14 0z", "M11 16h2v6h-2z")),
        ),
        "Fun" to listOf(
            StickerShape("Crown", listOf("M4 19 2.5 7l6 4.5L12 4l3.500 7.500 6-4.500L20 19z"), listOf("M5 16h14")),
            StickerShape("Lightning", listOf("M13.500 2 4 14h6l-1.500 8L19 9.500h-6.500z")),
            StickerShape("Speech", listOf("M5 4h14a2.500 2.500 0 0 1 2.500 2.500v7A2.500 2.500 0 0 1 19 16h-7l-5.500 5v-5H5a2.500 2.500 0 0 1-2.500-2.500v-7A2.500 2.500 0 0 1 5 4z")),
            StickerShape("Drop", listOf("M12 2.500S5 10.500 5 15a7 7 0 0 0 14 0c0-4.500-7-12.500-7-12.500z")),
            StickerShape("Gem", listOf("M7 4h10l4.500 6L12 21 2.500 10z"), listOf("M2.500 10h19", "M7 4l5 17 5-17")),
            StickerShape("Cat", listOf("M4 3l5 3.500h6L20 3v9.500a8 8 0 0 1-16 0z"), listOf(circle(9f, 12f, 0.8f), circle(15f, 12f, 0.8f), "M10.500 15.500 12 16.500l1.500-1")),
        ),
    )

    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath().asAndroidPath()

    /**
     * The sticker as a [px] square picture in [argb]. With [outline] only the edge is drawn and the inside stays see-through.
     * [weight] (0..1) is the line thickness.
     */
    fun render(shape: StickerShape, argb: Int, px: Int, outline: Boolean, weight: Float): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val line = 0.45f + weight.coerceIn(0f, 1f) * 1.45f // in sticker units
        val pad = 1.5f
        val k = px / (24f + pad * 2)
        c.scale(k, k)
        c.translate(pad, pad)
        val body = Path()
        for (d in shape.body) {
            val piece = parse(d)
            if (body.isEmpty) body.set(piece) else body.op(piece, Path.Op.UNION)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argb
            strokeWidth = line
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        paint.style = if (outline) Paint.Style.STROKE else Paint.Style.FILL
        c.drawPath(body, paint)
        if (shape.detail.isNotEmpty()) {
            paint.style = Paint.Style.STROKE
            // on a solid sticker the details are cut out of it, so they stay visible in any colour
            if (!outline) paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
            shape.detail.forEach { c.drawPath(parse(it), paint) }
        }
        return bmp
    }
}
