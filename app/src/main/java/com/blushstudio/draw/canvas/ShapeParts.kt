package com.blushstudio.draw.canvas

import java.util.UUID
import kotlin.math.max

/**
 * Ready-made things to draw with. Every piece is an ordinary editable shape, so a face or an eye can be pulled into any
 * form. Points are fractions of the part's box, three numbers each: x, y, 1 for a corner.
 */
object ShapeParts {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val INK = 0xFF2B1A1E.toInt()
    private const val SKIN = 0xFFF6D2B8.toInt()
    private const val SKIN_SHADE = 0xFFE3AC92.toInt()
    private const val HAIR = 0xFF5A3426.toInt()
    private const val LIP = 0xFFD8546E.toInt()
    private const val LIP_DARK = 0xFFB83A57.toInt()
    private const val IRIS = 0xFF6B4230.toInt()
    private const val CLOTH = 0xFFE9789E.toInt()

    /** [at] is a list of x, y, corner; an [ellipse] is (cx, cy, rx, ry) instead. [line] is a fraction of the part's width. */
    class Piece(
        val at: FloatArray = floatArrayOf(), val color: Int, val closed: Boolean = true, val ellipse: FloatArray? = null,
        val line: Float = 0.02f, val taper: Boolean = false, val shine: Boolean = false,
    )

    /** [width] is how much of the visible canvas the part takes up, [tall] its height for each unit of width. */
    class Part(val name: String, val width: Float, val tall: Float, val pieces: List<Piece>)

    private fun p(vararg v: Float) = v

    val all: List<Part> = listOf(
        Part("Soft face", 0.4f, 1.28f, listOf(Piece(p(.5f, 0f, 0f, .85f, .1f, 0f, 1f, .4f, 0f, .92f, .68f, 0f, .74f, .9f, 0f, .5f, 1f, 0f, .26f, .9f, 0f, .08f, .68f, 0f, 0f, .4f, 0f, .15f, .1f, 0f), SKIN))),
        Part("V face", 0.4f, 1.3f, listOf(Piece(p(.5f, 0f, 0f, .87f, .1f, 0f, 1f, .4f, 0f, .9f, .66f, 0f, .66f, .9f, 0f, .5f, 1f, 1f, .34f, .9f, 0f, .1f, .66f, 0f, 0f, .4f, 0f, .13f, .1f, 0f), SKIN))),
        Part("Round face", 0.42f, 1.08f, listOf(Piece(color = SKIN, ellipse = p(.5f, .5f, .5f, .5f)))),
        Part(
            "Eye", 0.17f, 0.56f,
            listOf(
                Piece(p(0f, .55f, 1f, .22f, .2f, 0f, .52f, .06f, 0f, .82f, .2f, 0f, 1f, .48f, 1f, .76f, .84f, 0f, .46f, .96f, 0f, .18f, .82f, 0f), WHITE),
                Piece(color = IRIS, ellipse = p(.52f, .52f, .23f, .41f), shine = true),
                Piece(color = INK, ellipse = p(.52f, .52f, .11f, .2f)),
                Piece(color = WHITE, ellipse = p(.6f, .34f, .055f, .1f)),
                Piece(p(-.03f, .6f, 0f, .22f, .18f, 0f, .52f, .03f, 0f, .83f, .17f, 0f, 1.08f, .36f, 0f), INK, closed = false, line = .085f, taper = true),
            ),
        ),
        Part("Closed eye", 0.16f, 0.3f, listOf(Piece(p(0f, .2f, 0f, .25f, .75f, 0f, .55f, 1f, 0f, .85f, .65f, 0f, 1f, .1f, 0f), INK, closed = false, line = .09f, taper = true))),
        Part("Brow", 0.18f, 0.22f, listOf(Piece(p(0f, 1f, 0f, .3f, .35f, 0f, .65f, .05f, 0f, 1f, .55f, 0f), HAIR, closed = false, line = .09f, taper = true))),
        Part("Nose", 0.08f, 1.1f, listOf(Piece(p(.55f, 0f, 0f, .62f, .45f, 0f, 1f, .82f, 0f, .55f, 1f, 0f, .1f, .88f, 0f), SKIN_SHADE, closed = false, line = .14f, taper = true))),
        Part(
            "Lips", 0.17f, 0.5f,
            listOf(
                Piece(p(0f, .45f, 1f, .24f, .14f, 0f, .38f, .02f, 0f, .5f, .16f, 1f, .62f, .02f, 0f, .76f, .14f, 0f, 1f, .45f, 1f, .72f, .48f, 0f, .5f, .5f, 0f, .28f, .48f, 0f), LIP_DARK),
                Piece(p(0f, .45f, 1f, .3f, .5f, 0f, .5f, .53f, 0f, .7f, .5f, 0f, 1f, .45f, 1f, .78f, .84f, 0f, .5f, 1f, 0f, .22f, .84f, 0f), LIP, shine = true),
            ),
        ),
        Part("Smile", 0.18f, 0.3f, listOf(Piece(p(0f, 0f, 0f, .22f, .62f, 0f, .5f, .9f, 0f, .78f, .62f, 0f, 1f, 0f, 0f), LIP_DARK, closed = false, line = .065f, taper = true))),
        Part("Long hair", 0.62f, 1.4f, listOf(Piece(p(.5f, 0f, 0f, .83f, .08f, 0f, .96f, .34f, 0f, .93f, .66f, 0f, 1f, .97f, 1f, .72f, .9f, 0f, .5f, .84f, 0f, .28f, .9f, 0f, 0f, .97f, 1f, .07f, .66f, 0f, .04f, .34f, 0f, .17f, .08f, 0f), HAIR, shine = true))),
        Part("Bob", 0.56f, 1.0f, listOf(Piece(p(.5f, 0f, 0f, .86f, .12f, 0f, 1f, .5f, 0f, .96f, .9f, 0f, .8f, 1f, 0f, .66f, .84f, 0f, .5f, .8f, 0f, .34f, .84f, 0f, .2f, 1f, 0f, .04f, .9f, 0f, 0f, .5f, 0f, .14f, .12f, 0f), HAIR, shine = true))),
        Part("Bangs", 0.44f, 0.46f, listOf(Piece(p(.5f, 0f, 0f, .86f, .18f, 0f, 1f, .66f, 0f, .96f, 1f, 1f, .8f, .56f, 0f, .66f, .84f, 1f, .5f, .5f, 0f, .32f, .9f, 1f, .2f, .58f, 0f, .04f, 1f, 1f, 0f, .66f, 0f, .14f, .18f, 0f), HAIR, shine = true))),
        Part("Bun", 0.24f, 0.9f, listOf(Piece(color = HAIR, ellipse = p(.5f, .5f, .5f, .5f), shine = true))),
        Part("Hair strand", 0.12f, 2.6f, listOf(Piece(p(.1f, 0f, 0f, .9f, .3f, 0f, .15f, .65f, 0f, .75f, 1f, 0f), HAIR, closed = false, line = .2f, taper = true))),
        Part("Neck", 0.2f, 1.15f, listOf(Piece(p(.16f, 0f, 1f, .84f, 0f, 1f, .8f, .62f, 0f, 1f, 1f, 1f, .5f, .93f, 0f, 0f, 1f, 1f, .2f, .62f, 0f), SKIN))),
        Part("Top", 0.6f, 0.6f, listOf(Piece(p(.36f, 0f, 1f, .5f, .2f, 0f, .64f, 0f, 1f, .86f, .16f, 0f, 1f, 1f, 1f, 0f, 1f, 1f, .14f, .16f, 0f), CLOTH))),
    )

    /** The part's shapes, bottom to top, [width] canvas pixels wide and centred on (cx, cy). */
    fun build(part: Part, cx: Float, cy: Float, width: Float): List<Pair<String, ShapeData>> {
        val height = width * part.tall
        val left = cx - width / 2f
        val top = cy - height / 2f
        val group = if (part.pieces.size > 1) UUID.randomUUID().toString().take(8) else null
        return part.pieces.map { piece ->
            val e = piece.ellipse
            val nodes = if (e != null) Outlines.ellipse(left + e[0] * width, top + e[1] * height, e[2] * width, e[3] * height)
            else (0 until piece.at.size / 3).map { Node(left + piece.at[it * 3] * width, top + piece.at[it * 3 + 1] * height, piece.at[it * 3 + 2] == 1f) }
            part.name to ShapeData(nodes, piece.closed, piece.color, line = max(2f, piece.line * width), taper = piece.taper, shine = piece.shine, group = group)
        }
    }
}
