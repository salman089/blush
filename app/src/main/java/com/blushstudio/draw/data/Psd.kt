package com.blushstudio.draw.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.blushstudio.draw.canvas.CanvasEngine
import com.blushstudio.draw.canvas.TILE
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.OutputStream

/**
 * Writes an Adobe Photoshop file with one real layer per layer of the drawing (name, opacity, blend mode, visibility),
 * a paper layer at the bottom, and a flattened preview. Pixels are stored uncompressed, so files are big but simple and safe.
 */
object Psd {
    private fun key(blend: String) = when (blend) {
        "Multiply" -> "mul "
        "Screen" -> "scrn"
        "Add" -> "lddg"
        "Overlay" -> "over"
        "Darken" -> "dark"
        "Lighten" -> "lite"
        else -> "norm"
    }

    private class Item(val name: String, val blend: String, val opacity: Float, val visible: Boolean, val paper: Int?, val src: CanvasEngine.ExportLayer?)

    private fun pascal(name: String): ByteArray {
        val ascii = name.filter { it.code in 32..126 }.take(31).ifEmpty { "Layer" }
        val raw = ByteArray(1 + ascii.length)
        raw[0] = ascii.length.toByte()
        ascii.forEachIndexed { i, ch -> raw[i + 1] = ch.code.toByte() }
        val padded = (raw.size + 3) / 4 * 4
        return raw.copyOf(padded)
    }

    /** The four channels (R, G, B, A) of one layer as separate byte planes. */
    private fun planes(item: Item, w: Int, h: Int): Array<ByteArray> {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (item.paper != null) c.drawColor(item.paper)
        item.src?.let { s ->
            for (idx in s.tiles.indices) {
                val t = s.tiles[idx] ?: continue
                c.drawBitmap(t, ((idx % s.cols) * TILE).toFloat(), ((idx / s.cols) * TILE).toFloat(), null)
            }
        }
        val out = Array(4) { ByteArray(w * h) }
        val row = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            val o = y * w
            for (x in 0 until w) {
                val p = row[x]
                out[0][o + x] = Color.red(p).toByte()
                out[1][o + x] = Color.green(p).toByte()
                out[2][o + x] = Color.blue(p).toByte()
                out[3][o + x] = Color.alpha(p).toByte()
            }
        }
        bmp.recycle()
        return out
    }

    fun write(stream: OutputStream, w: Int, h: Int, paper: Int, layers: List<CanvasEngine.ExportLayer>, flat: Bitmap) {
        val items = buildList {
            add(Item("Paper", "Normal", 1f, true, paper, null))
            layers.forEach { add(Item(it.name, it.blend, it.opacity, it.visible, null, it)) }
        }
        val plane = w.toLong() * h
        val names = items.map { pascal(it.name) }
        val recordsLen = items.indices.sumOf { 58L + 8 + names[it].size }
        val channelDataLen = items.size * 4L * (2 + plane)
        var layerInfoLen = 2 + recordsLen + channelDataLen
        if (layerInfoLen % 2 != 0L) layerInfoLen++
        val out = DataOutputStream(BufferedOutputStream(stream, 1 shl 16))

        // header: 3 channels, RGB, 8 bits
        out.writeBytes("8BPS"); out.writeShort(1); out.write(ByteArray(6))
        out.writeShort(3); out.writeInt(h); out.writeInt(w); out.writeShort(8); out.writeShort(3)
        out.writeInt(0) // color mode data
        out.writeInt(0) // image resources

        out.writeInt((4 + layerInfoLen + 4).toInt())
        out.writeInt(layerInfoLen.toInt())
        out.writeShort(items.size)
        items.forEachIndexed { i, it ->
            out.writeInt(0); out.writeInt(0); out.writeInt(h); out.writeInt(w) // top left bottom right: the whole page
            out.writeShort(4)
            for (id in intArrayOf(0, 1, 2, -1)) { out.writeShort(id); out.writeInt((2 + plane).toInt()) }
            out.writeBytes("8BIM"); out.writeBytes(key(it.blend))
            out.writeByte((it.opacity.coerceIn(0f, 1f) * 255f + 0.5f).toInt())
            out.writeByte(0)
            out.writeByte(if (it.visible) 0 else 2)
            out.writeByte(0)
            out.writeInt(4 + 4 + names[i].size)
            out.writeInt(0) // layer mask
            out.writeInt(0) // blending ranges
            out.write(names[i])
        }
        items.forEach { item ->
            val p = planes(item, w, h)
            for (ch in p) { out.writeShort(0); out.write(ch) }
        }
        if ((2 + recordsLen + channelDataLen) % 2 != 0L) out.writeByte(0)
        out.writeInt(0) // global layer mask info

        // flattened preview
        out.writeShort(0)
        val px = IntArray(w)
        for (chan in 0..2) {
            val row = ByteArray(w)
            for (y in 0 until h) {
                flat.getPixels(px, 0, w, 0, y, w, 1)
                for (x in 0 until w) row[x] = when (chan) { 0 -> Color.red(px[x]); 1 -> Color.green(px[x]); else -> Color.blue(px[x]) }.toByte()
                out.write(row)
            }
        }
        out.flush()
    }
}
