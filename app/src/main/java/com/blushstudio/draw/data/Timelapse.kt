package com.blushstudio.draw.data

import android.graphics.Bitmap
import java.io.File

/**
 * The picture's history as small JPEG frames (about 640 px), one per burst of drawing.
 * When there are too many, every second one is dropped, so a long session is always at most [maxFrames] frames.
 */
class Timelapse(private val dir: File) {
    private val maxFrames = 300

    fun frames(): List<File> = (dir.listFiles() ?: emptyArray()).filter { it.extension == "jpg" }.sortedBy { it.name }

    fun count() = frames().size

    fun add(bmp: Bitmap) {
        dir.mkdirs()
        var list = frames()
        val next = (list.lastOrNull()?.nameWithoutExtension?.toIntOrNull() ?: -1) + 1
        val f = File(dir, "%06d.jpg".format(next))
        val tmp = File(dir, "tmp.part")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        tmp.renameTo(f)
        list = list + f
        if (list.size > maxFrames) list.filterIndexed { i, _ -> i % 2 == 1 && i != list.lastIndex }.forEach { it.delete() }
    }

    fun clear() { dir.deleteRecursively() }
}
