package com.blushstudio.draw.ui.icons

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.ui.theme.Blush

private fun circ(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

private fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r $r v${h - 2 * r}a$r $r 0 0 1 ${-r} $r h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

private fun stroke(name: String, vararg d: String) = build(name, false, d)
private fun solid(name: String, vararg d: String) = build(name, true, d)

private fun build(name: String, fill: Boolean, d: Array<out String>): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        d.forEach { p ->
            addPath(
                pathData = PathParser().parsePathString(p).toNodes(),
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = if (fill) null else SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

object BlushIcons {
    val Home = stroke("home", "M4 11 12 4l8 7v8a1 1 0 0 1-1 1h-4v-6h-6v6H5a1 1 0 0 1-1-1z")
    val Grid = stroke("grid", rr(4f, 4f, 6.5f, 6.5f, 2f), rr(13.5f, 4f, 6.5f, 6.5f, 2f), rr(4f, 13.5f, 6.5f, 6.5f, 2f), rr(13.5f, 13.5f, 6.5f, 6.5f, 2f))
    val Plus = stroke("plus", "M12 5v14M5 12h14")
    val Check = stroke("check", "m5 12.5 4.5 4.5L19 7")
    val Move = stroke("move", "M12 3v18M3 12h18", "M9 6l3-3 3 3", "M9 18l3 3 3-3", "M6 9l-3 3 3 3", "M18 9l3 3-3 3")
    val Stretch = stroke("stretch", "M3 12h18", "M7 8l-4 4 4 4", "M17 8l4 4-4 4")
    val Lasso = stroke("lasso", "M12 5c4.4 0 8 2 8 4.5S16.4 14 12 14 4 12 4 9.5 7.6 5 12 5z", "M9 14c0 3 1 4 3 5")
    val Sliders = stroke("sliders", "M4 8h10", "M18 8h2", "M4 16h2", "M10 16h10", circ(16f, 8f, 2f), circ(8f, 16f, 2f))
    val Bucket = stroke("bucket", "m5 12 7-7 7 7-7 7z", "M19 16c1 1.4 1.5 2.3 1.5 3a1.5 1.5 0 0 1-3 0c0-.7.5-1.6 1.5-3z")
    val Contrast = solid("contrast", "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 6v12a6 6 0 0 0 0-12z")
    val Flip = stroke("flip", "M12 3v18", "M8 7 3 17h5z", "M16 7l5 10h-5z")
    val Down = stroke("down", "M12 4v11M7 10l5 5 5-5M5 20h14")
    val Full = stroke("full", "M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")
    val Search = stroke("search", circ(11f, 11f, 6.5f), "m16 16 4 4")
    val User = stroke("user", circ(12f, 8f, 3.6f), "M4.5 20c.8-4 3.8-6 7.5-6s6.7 2 7.5 6")
    val Gear = stroke("gear", circ(12f, 12f, 3f), "M12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M18.4 5.6l-1.8 1.8M7.4 16.6l-1.8 1.8")
    val Brush = stroke("brush", "M14.5 4.5l5 5-8 8-5-5z", "M6.5 12.5 4 20l7.5-2.5")
    val Eraser = stroke("eraser", "m7 20-3.5-3.5a2 2 0 0 1 0-2.8L13 4.2a2 2 0 0 1 2.8 0l4 4a2 2 0 0 1 0 2.8L11 20z", "M8 20h12")
    val Mirror = stroke("mirror", "M12 3v2M12 7v2M12 11v2M12 15v2M12 19v2", "M9 7 4 17h5z", "M15 7l5 10h-5z")
    val Layers = stroke("layers", "m12 3 9 5-9 5-9-5z", "m3 13 9 5 9-5")
    val Heart = stroke("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val HeartFilled = solid("heartFilled", "M12 20.5S4.5 16 4.5 10A4.2 4.2 0 0 1 12 7.4 4.2 4.2 0 0 1 19.5 10c0 6-7.5 10.5-7.5 10.5z")
    val Palette = stroke("palette", "M12 3a9 9 0 1 0 0 18c1.4 0 2-1 1.6-2.2-.4-1.2.4-2.3 1.6-2.3H17a4 4 0 0 0 4-4C21 6.6 17 3 12 3z", circ(7.5f, 11f, 1.2f), circ(11f, 7f, 1.2f), circ(16f, 8f, 1.2f))
    val Undo = stroke("undo", "M9 8 4.5 12.5 9 17", "M5 12.5h9a4.5 4.5 0 0 1 0 9H10")
    val Close = stroke("close", "M6 6l12 12M18 6 6 18")
    val Back = stroke("back", "M15 5l-7 7 7 7")
    val Chevron = stroke("chevron", "M9 5l7 7-7 7")
    val More = solid("more", circ(6f, 12f, 1.8f), circ(12f, 12f, 1.8f), circ(18f, 12f, 1.8f))
    val Share = stroke("share", "M12 15V4M8 8l4-4 4 4M5 13v6h14v-6")
    val Bell = stroke("bell", "M6 17h12l-1.5-2V11a4.5 4.5 0 0 0-9 0v4zM10 20h4")
    val Flame = stroke("flame", "M12 3c1 3 5 5 5 10a5 5 0 0 1-10 0c0-2 1-3 2-4 0 2 1 3 2 3 0-3-1-5 1-9z")
    val Sparkle = stroke("sparkle", "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z", "M19 16v4M17 18h4")
    val Eye = stroke("eye", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", circ(12f, 12f, 2.8f))
    val Drop = stroke("drop", "m14 6 4 4", "M16 4l4 4-2 2-4-4z", "M14 8l-9 9v2h2l9-9")
    val Copy = stroke("copy", rr(8f, 8f, 12f, 12f, 3f), "M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2")
    val Merge = stroke("merge", "M6 4v6a6 6 0 0 0 6 6m6-12v6a6 6 0 0 1-6 6m0 0v4")
    val Trash = stroke("trash", "M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13")
    val Lock = stroke("lock", rr(5f, 11f, 14f, 9f, 3f), "M8 11V8a4 4 0 0 1 8 0v3")
    val Image = stroke("image", rr(3.5f, 4.5f, 17f, 15f, 3f), circ(9f, 10f, 1.6f), "m4 17 5-5 4 4 3-3 4 4")
    val Text = stroke("text", "M5 19 11 5h2l6 14M7.5 14h9")
    val Camera = stroke("camera", "M4 8h3l1.5-2h7L17 8h3v11H4z", circ(12f, 13f, 3.5f))
    val Bow = solid("bow", "M12 12 4.5 7c-1.5 3-1.5 7 0 10zM12 12l7.5-5c1.5 3 1.5 7 0 10z", circ(12f, 12f, 2.2f))
    val Flower = solid("flower", circ(12f, 12f, 2.6f), circ(12f, 5.8f, 3.2f), circ(17.6f, 9f, 3.2f), circ(17.6f, 15f, 3.2f), circ(12f, 18.2f, 3.2f), circ(6.4f, 15f, 3.2f), circ(6.4f, 9f, 3.2f))
    val Star = solid("star", "m12 3.5 2.6 5.4 5.9.8-4.3 4.2 1 5.8-5.2-2.8-5.2 2.8 1-5.8-4.3-4.2 5.9-.8z")
    val Moon = solid("moon", "M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z")
    val Cloud = solid("cloud", "M7 19a4.5 4.5 0 0 1-.8-8.9A6 6 0 0 1 17.6 8.5 5.3 5.3 0 0 1 18 19z")
    val Rotate = stroke("rotate", "M20 11a8 8 0 1 0-2.3 5.6", "M20 5v6h-6")
    val Shapes = stroke("shapes", "M12 3 16.5 10.5h-9z", rr(3.5f, 13.5f, 7f, 7f, 1.2f), circ(17f, 17f, 3.8f))
    val Sticker = stroke("sticker", "M12 3.5l2.4 5 5.5.7-4 3.8 1 5.5-4.9-2.7-4.9 2.7 1-5.5-4-3.8 5.5-.7z")
    val Up = stroke("up", "M12 19V6M7 11l5-5 5 5")
    val ArrowDown = stroke("arrowDown", "M12 5v13M7 13l5 5 5-5")
    val Redo = stroke("redo", "M15 8l4.5 4.5L15 17", "M19 12.5h-9a4.5 4.5 0 0 0 0 9h4")
    val Minus = stroke("minus", "M5 12h14")
    val Butterfly = solid("butterfly", "M12 12C9 4 3 5 4 10c.6 3.2 5 3 8 2zM12 12c3-8 9-7 8-2-.6 3.2-5 3-8 2zM12 12c-4 1-6 6-3 8 2 1 3-3 3-8zM12 12c4 1 6 6 3 8-2 1-3-3-3-8z")
}

@Composable
fun BlushIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = Blush.colors.ink,
    size: Dp = 24.dp,
) {
    Image(
        imageVector = icon,
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}
