package com.blushstudio.draw.ui.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.canvas.Blend
import com.blushstudio.draw.canvas.CanvasEngine
import com.blushstudio.draw.canvas.ShapeData
import com.blushstudio.draw.canvas.ShapeParts
import com.blushstudio.draw.canvas.ShapeRenderer
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.Segmented
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.panel
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

/** Skin, hair, lips, then black and white. */
private val swatches = listOf(
    0xFFFFE3D0, 0xFFF6D2B8, 0xFFE8B896, 0xFFC68A65, 0xFF8D5A3C,
    0xFF1F1512, 0xFF5A3426, 0xFFA5623A, 0xFFE0B765, 0xFF9C3D2A,
    0xFFF28AA0, 0xFFD8546E, 0xFFA81D53, 0xFF6FA8DC, 0xFF7BB274, 0xFFFFFFFF, 0xFF000000,
).map { Color(it) }

/** Gives the open piece new looks. */
private fun change(engine: CanvasEngine, remember: Boolean = true, edit: (ShapeData) -> ShapeData) {
    val piece = engine.editing?.piece ?: return
    val now = piece.shape ?: return
    val next = edit(now)
    if (next == now) return
    if (remember) engine.checkpoint()
    engine.setShape(piece, next)
}

private fun paintWith(st: DrawState, target: Int, color: Int, remember: Boolean) {
    change(st.engine, remember) {
        when (target) {
            1 -> it.copy(color2 = color)
            2 -> it.copy(lineColor = color)
            else -> it.copy(color = color)
        }
    }
}

/**
 * The controls of the open shape, along the bottom: what to do with its dots, its colours, and its shading.
 * The bar at the top (Undo, Cancel, Done) is the same one used for moving things.
 */
@Composable
fun ShapeBar(st: DrawState) {
    val session = st.engine.editing ?: return
    val data = session.piece?.shape ?: return
    val c = Blush.colors
    var tab by remember { mutableIntStateOf(0) }
    var target by remember { mutableIntStateOf(0) }
    val targets = buildList {
        add(0 to if (data.closed) "Fill" else "Line color")
        if (data.blend != Blend.None) add(1 to "Second color")
        if (data.closed && data.outline) add(2 to "Line color")
    }
    if (targets.none { it.first == target }) target = 0

    // choosing a colour anywhere (the wheel, the eyedropper, a swatch) repaints the open shape
    LaunchedEffect(session) {
        snapshotFlow { st.color }.drop(1).collect { paintWith(st, target, it.toArgb(), remember = false) }
    }

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.xs)) {
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().panel().pointerInput(Unit) { detectTapGestures { } }.padding(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Segmented(listOf("Shape", "Color", "Effects"), tab, { tab = it }, Modifier.fillMaxWidth())
            when (tab) {
                0 -> ShapeActions(st, session, data)
                1 -> {
                    if (targets.size > 1) Scroller { targets.forEach { (id, label) -> Chip(label, target == id, { target = id }) } }
                    Scroller {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(c.field).pressable("More colors", { st.openStudio(StudioTab.Color) }),
                            contentAlignment = Alignment.Center,
                        ) { BlushIcon(BlushIcons.Palette, size = 22.dp) }
                        val now = when (target) { 1 -> data.color2; 2 -> data.lineColor; else -> data.color }
                        (st.recent.take(4) + swatches).distinct().forEach { color ->
                            val on = color.toArgb() == now
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(color)
                                    .border(if (on) 3.dp else 1.dp, if (on) c.acc else c.ink2.copy(alpha = .5f), CircleShape)
                                    .pressable("Color", { paintWith(st, target, color.toArgb(), remember = true); st.choose(color) }, role = Role.RadioButton, isSelected = on),
                            )
                        }
                    }
                }
                else -> Effects(st, data)
            }
        }
    }
}

@Composable
private fun Scroller(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun ShapeActions(st: DrawState, session: CanvasEngine.ShapeSession, data: ShapeData) {
    val engine = st.engine
    val dot = session.dot.takeIf { it in data.nodes.indices }
    Scroller {
        Chip("Both sides", session.bothSides, { session.bothSides = !session.bothSides }, icon = BlushIcons.Mirror)
        if (dot != null) {
            Chip(if (data.nodes[dot].sharp) "Make curve" else "Make corner", false, {
                change(engine) { d -> d.copy(nodes = d.nodes.mapIndexed { i, n -> if (i == dot) n.copy(sharp = !n.sharp) else n }) }
            })
            if (data.nodes.size > if (data.closed) 3 else 2) Chip("Remove dot", false, {
                change(engine) { d -> d.copy(nodes = d.nodes.filterIndexed { i, _ -> i != dot }) }
                session.dot = -1
            })
        }
        if (session.members.size > 1) Chip("Just this piece", session.onePiece, { session.onePiece = !session.onePiece })
        Chip("Copy and flip", false, { engine.flipCopy() }, icon = BlushIcons.Flip)
        if (data.closed) Chip("Paint inside", false, { st.startPaintInside() }, icon = BlushIcons.Brush)
        Chip("In front", false, { engine.restack(-1) }, icon = BlushIcons.Up)
        Chip("Behind", false, { engine.restack(1) }, icon = BlushIcons.ArrowDown)
        Chip("Flatten", false, { engine.flatten() }, icon = BlushIcons.Merge)
        Chip("Delete", false, { engine.removeShapes() }, icon = BlushIcons.Trash)
    }
    Txt("Drag to move. Drag a dot to reshape. Tap the line to add a dot.", BlushType.t3, maxLines = 2)
}

@Composable
private fun Effects(st: DrawState, data: ShapeData) {
    val engine = st.engine
    Scroller {
        if (data.closed) {
            Blend.entries.forEach { b ->
                Chip(b.label, data.blend == b, {
                    change(engine) {
                        val second = when {
                            b == Blend.Cheeks -> 0xFFF28AA0.toInt()
                            b != Blend.None && (it.blend == Blend.None || it.blend == Blend.Cheeks) -> ShapeRenderer.shadowOf(it.color)
                            else -> it.color2
                        }
                        it.copy(blend = b, color2 = second)
                    }
                })
            }
        } else Chip("Thin ends", data.taper, { change(engine) { it.copy(taper = !it.taper) } })
    }
    if (data.closed) Scroller {
        Chip("Shadow", data.shade, { change(engine) { it.copy(shade = !it.shade) } })
        Chip("Shine", data.shine, { change(engine) { it.copy(shine = !it.shine) } }, icon = BlushIcons.Sparkle)
        Chip("Outline", data.outline, { change(engine) { it.copy(outline = !it.outline) } })
    }
    if (!data.closed || data.outline) {
        val scale = maxOf(engine.width, engine.height) / 3200f
        val at = kotlin.math.sqrt(((data.line / scale - 3f) / 90f).coerceIn(0f, 1f))
        SliderRow("Line width", "${(at * 100).roundToInt()}", at, { v -> change(engine, remember = false) { it.copy(line = (3f + 90f * v * v) * scale) } })
    }
}

/** Ready-made faces, eyes, hair and more: tap one and it lands in the middle of the screen, ready to reshape. */
@Composable
fun ReadyParts(st: DrawState) {
    val c = Blush.colors
    Txt("Ready parts", BlushType.d3)
    Cells(ShapeParts.all, 4) { _, part ->
        val picture = remember(part) {
            val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val width = minOf(100f, 100f / part.tall)
            ShapeParts.build(part, 60f, 60f, width).forEach { ShapeRenderer.draw(canvas, it.second) }
            bmp.asImageBitmap()
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.m)).background(c.field)
                .pressable(part.name, { if (!st.addPart(part)) st.say?.invoke(I18n.t("There are too many layers. Merge or delete some first.")) })
                .padding(vertical = Space.xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // on white, like the canvas, so white eyes and dark hair both show in either theme
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(Corner.s)).background(Color.White), contentAlignment = Alignment.Center) {
                Image(picture, null, Modifier.size(52.dp))
            }
            Txt(part.name, BlushType.t4, Modifier.height(18.dp), maxLines = 1)
        }
    }
}
