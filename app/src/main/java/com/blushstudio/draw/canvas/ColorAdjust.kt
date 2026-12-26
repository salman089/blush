package com.blushstudio.draw.canvas

import android.graphics.ColorMatrix
import kotlin.math.cos
import kotlin.math.sin

object ColorAdjust {
    /**
     * @param hue degrees to turn the colors around the color wheel, -180..180
     * @param saturation 0 = gray, 1 = unchanged, 2 = very vivid
     * @param brightness -1..1, added to every channel
     * @param contrast 0.5..1.5, 1 = unchanged
     */
    fun matrix(hue: Float, saturation: Float, brightness: Float, contrast: Float): ColorMatrix {
        val m = ColorMatrix()
        m.setSaturation(saturation)
        val r = Math.toRadians(hue.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        val rot = ColorMatrix(
            floatArrayOf(
                .213f + c * .787f - s * .213f, .715f - c * .715f - s * .715f, .072f - c * .072f + s * .928f, 0f, 0f,
                .213f - c * .213f + s * .143f, .715f + c * .285f + s * .140f, .072f - c * .072f - s * .283f, 0f, 0f,
                .213f - c * .213f - s * .787f, .715f - c * .715f + s * .715f, .072f + c * .928f + s * .072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        m.postConcat(rot)
        val shift = brightness * 255f + 128f * (1f - contrast)
        m.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, shift,
                    0f, contrast, 0f, 0f, shift,
                    0f, 0f, contrast, 0f, shift,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        return m
    }
}
