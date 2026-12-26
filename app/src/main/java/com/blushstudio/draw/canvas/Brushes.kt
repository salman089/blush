package com.blushstudio.draw.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader

/** How a brush set is previewed in the popup. */
enum class Look { Pencil, Thin, Thick, Soft, Taper, Dashed, Dots, Flat, Bristle, Water, Glow }

/**
 * Everything that makes one brush feel different. Sizes are relative to the size slider.
 *
 * @param hardness 1 = crisp edge, 0 = fully soft
 * @param spacing distance between stamps as a fraction of the brush diameter
 * @param flow opacity of each stamp (low values build up like an airbrush)
 * @param sizePressure how much pressure (or finger speed) changes the width, 0..1
 * @param flowPressure how much pressure changes the opacity, 0..1
 * @param tilt how much holding the pen on its side widens the mark
 * @param grain random roughness of the mark
 * @param scatter random sideways jitter as a fraction of the radius
 */
class BrushSpec(
    val name: String,
    val look: Look,
    val hardness: Float = 1f,
    val spacing: Float = 0.1f,
    val flow: Float = 1f,
    val sizePressure: Float = 0f,
    val flowPressure: Float = 0f,
    val tilt: Float = 0f,
    val grain: Float = 0f,
    val scatter: Float = 0f,
    val sizeScale: Float = 1f,
    val opacityScale: Float = 1f,
    val nib: Boolean = false,
    val spray: Boolean = false,
    val glow: Boolean = false,
    /** Number of separate bristle streaks (0 = a solid round tip). */
    val bristles: Int = 0,
    /** Darker rim around each wet stamp, like pigment pooling at the edge of a watercolor wash. */
    val edge: Float = 0f,
    /** Picks up the colors already on the layer and drags them along. */
    val smudge: Boolean = false,
)

object BrushCatalog {
    val categories = listOf("Sketching", "Inking", "Painting", "Airbrush", "Texture", "Calligraphy", "Markers", "Effects")

    val sets: List<List<BrushSpec>> = listOf(
        listOf( // Sketching
            BrushSpec("HB Pencil", Look.Pencil, hardness = .8f, spacing = .1f, flow = .9f, sizePressure = .45f, flowPressure = .5f, tilt = .8f, grain = .5f, scatter = .12f, sizeScale = .55f),
            BrushSpec("6B Pencil", Look.Thick, hardness = .7f, spacing = .1f, flow = .95f, sizePressure = .5f, flowPressure = .4f, tilt = 1f, grain = .6f, scatter = .15f, sizeScale = .9f),
            BrushSpec("Mechanical Pencil", Look.Thin, hardness = .95f, flow = 1f, sizePressure = .15f, grain = .15f, sizeScale = .3f),
            BrushSpec("Soft Sketch", Look.Soft, hardness = .3f, spacing = .08f, flow = .3f, sizePressure = .3f, flowPressure = .6f, grain = .3f, sizeScale = .8f),
            BrushSpec("Blue Line", Look.Thin, hardness = .95f, flow = 1f, sizePressure = .1f, sizeScale = .3f),
        ),
        listOf( // Inking
            BrushSpec("Ink Liner", Look.Taper, hardness = 1f, spacing = .06f, sizePressure = .85f, sizeScale = .5f),
            BrushSpec("Fineliner", Look.Thin, hardness = 1f, spacing = .06f, sizePressure = .1f, sizeScale = .3f),
            BrushSpec("Rough Ink", Look.Dashed, hardness = .9f, sizePressure = .6f, grain = .5f, scatter = .1f, sizeScale = .55f),
            BrushSpec("Brush Pen", Look.Taper, hardness = 1f, spacing = .06f, sizePressure = .9f, sizeScale = .9f),
            BrushSpec("Gel Pen", Look.Thick, hardness = 1f, spacing = .06f, sizePressure = .15f, sizeScale = .45f),
            // one width from start to end, whatever the pressure or speed
            BrushSpec("Monoline", Look.Thick, hardness = 1f, spacing = .04f, sizeScale = .4f),
        ),
        listOf( // Painting
            BrushSpec("Round Brush", Look.Taper, hardness = .9f, spacing = .07f, sizePressure = .5f, flowPressure = .2f),
            BrushSpec("Gouache", Look.Thick, hardness = .95f, spacing = .07f, sizePressure = .2f, sizeScale = 1.2f),
            BrushSpec("Oil Bristle", Look.Bristle, hardness = 1f, spacing = .05f, sizePressure = .3f, bristles = 9, sizeScale = 1.3f),
            BrushSpec("Flat Acrylic", Look.Flat, hardness = 1f, spacing = .08f, sizeScale = 1.2f),
            BrushSpec("Watercolor", Look.Water, hardness = .35f, spacing = .08f, flow = .2f, sizePressure = .3f, flowPressure = .7f, grain = .2f, edge = .5f, sizeScale = 1.3f),
            BrushSpec("Wet Blend", Look.Soft, hardness = .3f, spacing = .06f, flow = .45f, sizePressure = .2f, smudge = true, sizeScale = 1.4f),
        ),
        listOf( // Airbrush
            BrushSpec("Soft Airbrush", Look.Soft, hardness = 0f, spacing = .08f, flow = .12f, flowPressure = .8f, sizeScale = 1.5f),
            BrushSpec("Hard Airbrush", Look.Thick, hardness = .55f, spacing = .08f, flow = .14f, flowPressure = .8f, sizeScale = 1.2f),
            BrushSpec("Spray Paint", Look.Dots, spray = true, spacing = .2f, flow = .9f, sizeScale = 1.4f, scatter = 1f),
        ),
        listOf( // Texture
            BrushSpec("Charcoal", Look.Dashed, hardness = .5f, spacing = .1f, flow = .8f, sizePressure = .4f, grain = .9f, scatter = .25f, sizeScale = 1f),
            BrushSpec("Chalk", Look.Dashed, hardness = .6f, spacing = .12f, flow = .85f, sizePressure = .2f, grain = .9f, scatter = .2f, sizeScale = 1.1f),
            BrushSpec("Soft Pastel", Look.Soft, hardness = .4f, spacing = .1f, flow = .55f, sizePressure = .2f, flowPressure = .4f, grain = .7f, scatter = .15f, sizeScale = 1.2f),
            BrushSpec("Stipple", Look.Dots, spray = true, spacing = .5f, flow = 1f, scatter = 1f, sizeScale = 1f),
            BrushSpec("Grain", Look.Dashed, hardness = .8f, spacing = .12f, flow = .7f, grain = 1f, scatter = .3f, sizeScale = 1f),
        ),
        listOf( // Calligraphy
            BrushSpec("Even Line", Look.Thin, hardness = 1f, spacing = .06f, sizePressure = .2f, sizeScale = .45f),
            BrushSpec("Chisel Nib", Look.Flat, hardness = 1f, spacing = .05f, nib = true, sizeScale = .9f),
            BrushSpec("Lettering", Look.Taper, hardness = 1f, spacing = .05f, sizePressure = .6f, nib = true, sizeScale = .8f),
        ),
        listOf( // Markers
            BrushSpec("Felt Marker", Look.Thick, hardness = 1f, spacing = .08f, sizeScale = .8f),
            BrushSpec("Highlighter", Look.Flat, hardness = 1f, spacing = .05f, nib = true, opacityScale = .5f, sizeScale = 1.4f),
            BrushSpec("Alcohol Marker", Look.Soft, hardness = .9f, spacing = .08f, opacityScale = .85f, sizeScale = 1.1f),
        ),
        listOf( // Effects
            BrushSpec("Neon Glow", Look.Glow, glow = true, hardness = 1f, spacing = .08f, sizeScale = .7f),
            BrushSpec("Sparkle", Look.Dots, spray = true, spacing = .6f, scatter = 1f, sizeScale = 1.2f),
            BrushSpec("Light Bloom", Look.Glow, hardness = 0f, spacing = .08f, flow = .2f, flowPressure = .5f, sizeScale = 1.8f),
        ),
    )

    /** Used by the eraser, whichever brush is selected. */
    val eraser = BrushSpec("Eraser", Look.Thick, hardness = .92f, spacing = .05f, sizePressure = .2f, sizeScale = 2.2f)

    fun spec(category: Int, index: Int): BrushSpec {
        val set = sets[category.coerceIn(0, sets.lastIndex)]
        return set[index.coerceIn(0, set.lastIndex)]
    }
}

/** Soft round stamps, cached per hardness (white with an alpha falloff; tinted when drawn). */
object StampMasks {
    private val cache = HashMap<Int, Bitmap>()
    private const val SIZE = 96

    fun get(hardness: Float): Bitmap {
        val key = (hardness * 20).toInt()
        return cache.getOrPut(key) {
            val h = key / 20f
            val b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val r = SIZE / 2f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    r, r, r,
                    intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF),
                    floatArrayOf(0f, h.coerceIn(0f, 0.98f), 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            Canvas(b).drawCircle(r, r, r, p)
            b
        }
    }
}
