package com.blushstudio.draw.data

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Turns the saved time-lapse frames into an MP4 (H.264). */
object TimelapseVideo {
    private const val FPS = 12

    /** Encodes into [out]. [progress] gets 0..1. Run off the UI thread. */
    fun encode(frames: List<File>, out: File, progress: (Float) -> Unit) {
        require(frames.isNotEmpty())
        val first = BitmapFactory.decodeFile(frames.first().path) ?: error("unreadable frame")
        val w = (first.width / 2) * 2
        val h = (first.height / 2) * 2
        first.recycle()
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 3_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var started = false
        var written = 0
        val info = MediaCodec.BufferInfo()

        // Frames are posted with the wall clock by the surface, so the real timestamps are set here, from the frame count.
        fun drain(end: Boolean) {
            while (true) {
                val i = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                when {
                    i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return else if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start(); started = true }
                    i >= 0 -> {
                        val buf = codec.getOutputBuffer(i)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && started) {
                            info.presentationTimeUs = written * 1_000_000L / FPS
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info)
                            written++
                        }
                        codec.releaseOutputBuffer(i, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        try {
            val dst = Rect(0, 0, w, h)
            // the last picture is held for a second so the finished drawing stays on screen
            val list = frames + List(FPS) { frames.last() }
            list.forEachIndexed { n, f ->
                val bmp = BitmapFactory.decodeFile(f.path) ?: return@forEachIndexed
                val c = surface.lockCanvas(null)
                c.drawColor(Color.WHITE)
                c.drawBitmap(bmp, null, dst, null)
                surface.unlockCanvasAndPost(c)
                bmp.recycle()
                drain(false)
                progress((n + 1f) / list.size)
            }
            codec.signalEndOfInputStream()
            drain(true)
        } finally {
            runCatching { codec.stop() }
            codec.release()
            surface.release()
            if (started) runCatching { muxer.stop() }
            muxer.release()
        }
    }

    /** Copies the finished video to Movies/Blush (Android 10+). Returns where it went, or null. */
    fun saveToMovies(context: Context, file: File, name: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name.replace(Regex("""[^\p{L}\p{N} _-]"""), "").trim().ifEmpty { "drawing" }.replace(' ', '_') + "_timelapse.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Blush")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val r = context.contentResolver
        val uri = r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            r.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } }
            values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0); r.update(uri, values, null, null)
            uri
        }.getOrElse { r.delete(uri, null, null); null }
    }

    fun cacheFile(context: Context, id: String) = File(File(context.cacheDir, "exports").apply { mkdirs() }, "timelapse_$id.mp4")

    fun shareUri(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
