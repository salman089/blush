package com.blushstudio.draw.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.blushstudio.draw.canvas.CanvasEngine
import com.blushstudio.draw.canvas.ShapeData
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Drawings live in the app's private storage, one folder each:
 *   meta.json, thumb.png and layers/<layerId>/<tileIndex>.png
 * Only tiles that changed are rewritten, so autosave stays quick.
 */
class ProjectStore(context: Context) {
    /** [page] = the drawing has edges (a paper size or a photo outline); otherwise it is an edge-to-edge screen canvas. */
    class Info(
        val id: String, val name: String, val created: Long, val modified: Long, val width: Int, val height: Int,
        val favorite: Boolean = false, val page: Boolean = false, val paper: String = "",
    )

    class Loaded(val info: Info, val layers: List<CanvasEngine.LoadedLayer>, val active: Int)

    private val root = File(context.filesDir, "projects").apply { mkdirs() }

    /** short side / long side of this device, to recognise old drawings that were not screen-shaped */
    private val screenAspect: Float = context.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels).toFloat() / maxOf(it.widthPixels, it.heightPixels) }

    private fun dir(id: String) = File(root, id)
    fun thumbFile(id: String) = File(dir(id), "thumb.png")

    fun list(): List<Info> =
        (root.listFiles() ?: emptyArray())
            .mapNotNull { readInfo(File(it, "meta.json")) }
            .sortedByDescending { it.modified }

    fun create(width: Int = 2048, height: Int = 2048, name: String? = null, page: Boolean = false, paper: String = ""): Info {
        val id = UUID.randomUUID().toString().take(10)
        // one past the highest number in use, so deleting a drawing never produces two with the same name
        val n = (list().mapNotNull { Regex("""^Untitled (\d+)""").find(it.name)?.groupValues?.get(1)?.toIntOrNull() }.maxOrNull() ?: 0) + 1
        val now = System.currentTimeMillis()
        val info = Info(id, name?.take(40) ?: "Untitled $n", now, now, width, height, page = page, paper = paper)
        dir(id).mkdirs()
        writeAtomic(File(dir(id), "meta.json"), meta(info, emptyList(), 0).toString())
        return info
    }

    fun delete(id: String) {
        dir(id).deleteRecursively()
    }

    fun timelapse(id: String) = Timelapse(File(dir(id), "timelapse"))

    private fun rewriteMeta(id: String, change: (JSONObject) -> Unit) {
        val f = File(dir(id), "meta.json")
        val o = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return
        change(o)
        writeAtomic(f, o.toString())
    }

    fun rename(id: String, name: String) = rewriteMeta(id) { it.put("name", name.trim().ifEmpty { "Untitled" }.take(40)) }

    fun setFavorite(id: String, favorite: Boolean) = rewriteMeta(id) { it.put("favorite", favorite) }

    /** Makes a full copy (layers, thumbnail and time-lapse) under a new id. */
    fun duplicate(id: String): Info? {
        val from = dir(id)
        if (!from.exists()) return null
        val newId = UUID.randomUUID().toString().take(10)
        val to = dir(newId)
        from.copyRecursively(to, overwrite = true)
        val now = System.currentTimeMillis()
        val old = readInfo(File(from, "meta.json")) ?: return null
        rewriteMeta(newId) { it.put("id", newId); it.put("name", (old.name + " copy").take(40)); it.put("created", now); it.put("modified", now); it.put("favorite", false) }
        return readInfo(File(to, "meta.json"))
    }

    fun load(id: String): Loaded? {
        val f = File(dir(id), "meta.json")
        val json = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return null
        val info = readInfo(f) ?: return null
        val arr = json.optJSONArray("layers") ?: JSONArray()
        val layers = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val lid = o.getString("id")
            val meta = CanvasEngine.LayerMeta(lid, o.getString("name"), o.optString("blend", "Normal"), o.optDouble("opacity", 1.0).toFloat(), o.optBoolean("visible", true), o.optBoolean("locked", false))
            val tiles = HashMap<Int, Bitmap>()
            val paint = HashMap<Int, Bitmap>()
            File(dir(id), "layers/$lid").listFiles()?.forEach { tf ->
                if (tf.extension != "png") return@forEach
                val name = tf.nameWithoutExtension
                val inside = name.startsWith("p")
                val idx = name.removePrefix("p").toIntOrNull() ?: return@forEach
                BitmapFactory.decodeFile(tf.path)?.let { if (inside) paint[idx] = it else tiles[idx] = it }
            }
            val shape = o.optJSONObject("shape")?.let { ShapeData.fromJson(it, paint) }
            CanvasEngine.LoadedLayer(meta, tiles, shape)
        }
        return Loaded(info, layers, json.optInt("active", 0))
    }

    /** Writes the changed tiles, the layer list and a thumbnail. Run off the UI thread. */
    fun save(info: Info, snap: CanvasEngine.SaveSnapshot, thumb: Bitmap?) {
        val base = dir(info.id)
        for (w in snap.tiles) {
            val f = File(base, "layers/${w.layerId}/${if (w.inside) "p" else ""}${w.index}.png")
            if (w.bitmap == null) {
                f.delete()
            } else {
                f.parentFile?.mkdirs()
                val tmp = File(f.path + ".tmp")
                tmp.outputStream().use { w.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                tmp.renameTo(f)
            }
        }
        // paint that is no longer inside its shape
        for ((layerId, keep) in snap.paintKept) {
            File(base, "layers/$layerId").listFiles()
                ?.filter { it.name.startsWith("p") && it.name.removePrefix("p").removeSuffix(".png").toIntOrNull() !in keep }
                ?.forEach { it.delete() }
        }
        // layers that no longer exist
        val keep = snap.layers.map { it.id }.toSet()
        File(base, "layers").listFiles()?.filter { it.name !in keep }?.forEach { it.deleteRecursively() }
        if (thumb != null) {
            val tmp = File(thumbFile(info.id).path + ".tmp")
            tmp.outputStream().use { thumb.compress(Bitmap.CompressFormat.PNG, 90, it) }
            tmp.renameTo(thumbFile(info.id))
        }
        val onDisk = readInfo(File(base, "meta.json")) // name and favorite may have been changed from the gallery since this drawing was opened
        val now = Info(info.id, onDisk?.name ?: info.name, info.created, System.currentTimeMillis(), info.width, info.height, onDisk?.favorite ?: info.favorite, info.page, info.paper)
        writeAtomic(File(base, "meta.json"), meta(now, snap.layers, snap.active).toString())
    }

    private fun meta(info: Info, layers: List<CanvasEngine.LayerMeta>, active: Int) = JSONObject().apply {
        put("id", info.id)
        put("name", info.name)
        put("created", info.created)
        put("modified", info.modified)
        put("width", info.width)
        put("height", info.height)
        put("favorite", info.favorite)
        put("page", info.page)
        put("paper", info.paper)
        put("active", active)
        put("layers", JSONArray().apply {
            layers.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id); put("name", l.name); put("blend", l.blend)
                    put("opacity", l.opacity.toDouble()); put("visible", l.visible); put("locked", l.locked)
                    l.shape?.let { put("shape", it.toJson()) }
                })
            }
        })
    }

    private fun readInfo(f: File): Info? = runCatching {
        val o = JSONObject(f.readText())
        val w = o.getInt("width")
        val h = o.getInt("height")
        val page = if (o.has("page")) o.getBoolean("page") else looksLikePage(w, h, o.optJSONArray("layers"))
        Info(o.getString("id"), o.getString("name"), o.getLong("created"), o.getLong("modified"), w, h, o.optBoolean("favorite", false), page, o.optString("paper", ""))
    }.getOrNull()

    /** Drawings from before pages were recorded: a photo outline, or a shape clearly unlike the screen, has edges. */
    private fun looksLikePage(w: Int, h: Int, layers: JSONArray?): Boolean {
        if (layers != null && (0 until layers.length()).any { layers.getJSONObject(it).optString("name") == "Outline" }) return true
        val ratio = (minOf(w, h).toFloat() / maxOf(w, h)) / screenAspect
        // 2.0's A4 and Story sizes come close to a tablet's own shape, so they are known by their exact pixels
        if (((w == 2480 && h == 3508) || (w == 1620 && h == 2880)) && (ratio > 1.02f || ratio < 0.98f)) return true
        return ratio > 1.15f || ratio < 1f / 1.15f
    }

    private fun writeAtomic(f: File, text: String) {
        val tmp = File(f.path + ".tmp")
        tmp.writeText(text)
        tmp.renameTo(f)
    }
}
