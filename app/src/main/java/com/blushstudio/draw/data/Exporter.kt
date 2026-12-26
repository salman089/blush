package com.blushstudio.draw.data

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.blushstudio.draw.canvas.CanvasEngine
import java.io.File
import java.io.OutputStream

/** Getting a finished picture out of the app. */
object Exporter {
    enum class Format(val label: String, val ext: String, val mime: String) {
        Png("PNG", "png", "image/png"),
        Jpeg("JPEG", "jpg", "image/jpeg"),
        Transparent("Transparent PNG", "png", "image/png"),
        Psd("Layered PSD", "psd", "image/vnd.adobe.photoshop"),
    }

    const val WHATSAPP = "com.whatsapp"
    const val INSTAGRAM = "com.instagram.android"

    val canSaveToDevice: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** What the picture is made of, grabbed on the UI thread so the heavy part can run anywhere. */
    class Capture(val engine: CanvasEngine, val flat: List<CanvasEngine.RenderLayer>, val layers: List<CanvasEngine.ExportLayer>, val paper: Int)

    fun capture(engine: CanvasEngine, format: Format, paper: Int) =
        Capture(engine, engine.captureForRender(), if (format == Format.Psd) engine.captureForExport() else emptyList(), paper)

    /** Draws the picture at full size and writes it in [format]. Slow for big pictures: call off the UI thread. */
    fun encode(format: Format, cap: Capture, out: OutputStream) {
        val e = cap.engine
        when (format) {
            Format.Png -> e.render(cap.flat, cap.paper, 1f).also { it.compress(Bitmap.CompressFormat.PNG, 100, out); it.recycle() }
            Format.Jpeg -> e.render(cap.flat, cap.paper, 1f).also { it.compress(Bitmap.CompressFormat.JPEG, 100, out); it.recycle() }
            Format.Transparent -> e.render(cap.flat, 0, 1f).also { it.compress(Bitmap.CompressFormat.PNG, 100, out); it.recycle() }
            Format.Psd -> {
                val flat = e.render(cap.flat, cap.paper, 1f)
                Psd.write(out, e.width, e.height, cap.paper, cap.layers, flat)
                flat.recycle()
            }
        }
    }

    /** Writes the picture into the app's cache and returns a link other apps may read. */
    fun toCacheFile(context: Context, format: Format, cap: Capture, name: String): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, safe(name) + "." + format.ext)
        file.outputStream().use { encode(format, cap, it) }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /** Opens the share sheet, or sends straight to one app when [pkg] is given. False if that app is not installed. */
    fun send(context: Context, uri: Uri, format: Format, pkg: String? = null): Boolean {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = format.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (pkg != null) setPackage(pkg)
        }
        return try {
            if (pkg != null) context.startActivity(send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else context.startActivity(Intent.createChooser(send, "Share drawing").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Saves into Pictures/Blush (images) or Download/Blush (PSD). Android 10 and newer, no permission needed. */
    fun saveToDevice(context: Context, format: Format, cap: Capture, name: String): Boolean {
        if (!canSaveToDevice) return false
        val isPsd = format == Format.Psd
        val collection = if (isPsd) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safe(name) + "." + format.ext)
            put(MediaStore.MediaColumns.MIME_TYPE, format.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (isPsd) "Download/Blush" else "Pictures/Blush")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return false
        return runCatching {
            resolver.openOutputStream(uri)?.use { encode(format, cap, it) }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrElse {
            resolver.delete(uri, null, null)
            false
        }
    }

    fun saveFolder(format: Format) = if (format == Format.Psd) "Download/Blush" else "Pictures/Blush"

    private fun safe(name: String) = name.replace(Regex("""[^\p{L}\p{N} _-]"""), "").trim().ifEmpty { "drawing" }.replace(' ', '_')
}
