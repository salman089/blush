package com.blushstudio.draw.ui.draw

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.canvas.BlendModes
import com.blushstudio.draw.canvas.Layer
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "Layer 3" and "Layer 3 copy" are generated names, so they are translated; anything else is shown as it is. */
private fun shownName(name: String): String {
    val m = Regex("^(Layer|Shape) (\\d+)(.*)$").find(name) ?: return I18n.t(name)
    val rest = m.groupValues[3].replace("copy", I18n.t("copy"))
    return I18n.f("${m.groupValues[1]} %d", m.groupValues[2].toInt()) + rest
}

@Composable
private fun Thumb(st: DrawState, layer: Layer) {
    val c = Blush.colors
    val image by produceState<ImageBitmap?>(null, layer, st.engine.revision) {
        val tiles = layer.surface.tiles.copyOf()
        val cols = layer.surface.cols
        value = withContext(Dispatchers.Default) { runCatching { st.engine.layerThumb(tiles, cols, 144).asImageBitmap() }.getOrNull() }
    }
    val shape = RoundedCornerShape(Corner.s)
    Box(Modifier.size(52.dp).clip(shape).background(c.paper).border(1.dp, c.ink.copy(alpha = .16f), shape).padding(2.dp)) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}

@Composable
private fun LayerRow(st: DrawState, i: Int, layer: Layer) {
    val c = Blush.colors
    val on = st.layer == i && !layer.locked
    val shape = RoundedCornerShape(Corner.m)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(shape).background(if (on) c.accSoft else c.field)
            .then(if (on) Modifier.border(1.5.dp, c.acc, shape) else Modifier)
            .then(if (layer.locked) Modifier else Modifier.pressable(shownName(layer.name), { st.layer = i }, role = Role.RadioButton, isSelected = on))
            .padding(start = Space.xs, end = Space.xxs),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(st, layer)
        Column(Modifier.weight(1f)) {
            Txt(shownName(layer.name), BlushType.t1, maxLines = 1)
            Txt(
                if (layer.locked) I18n.t("White background, always at the bottom")
                else if (layer.shape != null) I18n.t("Editable shape") + if (layer.visible) "" else ", ${I18n.t("hidden")}"
                else "${I18n.t(layer.blend)}, ${(layer.opacity * 100).roundToInt()}%" + if (layer.visible) "" else ", ${I18n.t("hidden")}",
                BlushType.t3, maxLines = 2,
            )
        }
        if (layer.locked) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { BlushIcon(BlushIcons.Lock, tint = c.ink2, size = 20.dp) }
        else IconBtn(if (layer.visible) "Hide layer" else "Show layer", BlushIcons.Eye, { layer.visible = !layer.visible }, tint = if (layer.visible) c.ink else c.ink2.copy(alpha = .35f))
    }
}

private class Act(val label: String, val icon: ImageVector, val enabled: Boolean, val onClick: () -> Unit)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LayersTab(st: DrawState) {
    val c = Blush.colors
    val ctx = LocalContext.current
    fun say(text: String) = Toast.makeText(ctx.applicationContext, I18n.t(text), Toast.LENGTH_SHORT).show()
    val full = "That is the most layers this paper size can hold."
    val count = st.layers.count { !it.locked }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Column(Modifier.weight(1f)) {
            Txt("Layers", BlushType.d3)
            Txt(I18n.f("%d layers", count), BlushType.t3)
        }
        Btn("Add layer", { if (!st.engine.addLayer()) say(full) }, kind = ButtonKind.Primary, icon = BlushIcons.Plus)
    }

    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        st.layers.forEachIndexed { i, l -> key(l.id) { LayerRow(st, i, l) } }
    }

    val i = st.layer
    val layer = st.layers.getOrNull(i)?.takeIf { !it.locked } ?: return
    val below = st.layers.getOrNull(i + 1)
    if (layer.shape != null) Btn("Edit shape", { st.closePopups(); layer.visible = true; st.engine.openShape(layer) }, Modifier.fillMaxWidth(), ButtonKind.Secondary, BlushIcons.Shapes)
    val actions = listOf(
        Act("Move up", BlushIcons.Up, i > 0) { st.engine.moveLayer(i, -1) },
        Act("Move down", BlushIcons.ArrowDown, below != null && !below.locked) { st.engine.moveLayer(i, 1) },
        Act("Copy", BlushIcons.Copy, true) { if (!st.engine.duplicate(i)) say(full) },
        Act("Merge", BlushIcons.Merge, below != null && !below.locked && below.shape == null) { if (!st.engine.mergeDown(i)) say("Show both layers before merging them.") },
        Act("Delete", BlushIcons.Trash, count > 1) { st.engine.removeLayer(i) },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
        actions.forEach { a ->
            Column(
                Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(Corner.m)).background(c.field)
                    .pressable(a.label, a.onClick, enabled = a.enabled)
                    .graphicsLayer { alpha = if (a.enabled) 1f else 0.35f }
                    .padding(vertical = Space.xs, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.xxs, Alignment.CenterVertically),
            ) {
                BlushIcon(a.icon, tint = if (a.label == "Delete") c.danger else c.ink, size = 20.dp)
                Txt(a.label, BlushType.t4, textAlign = TextAlign.Center, maxLines = 2)
            }
        }
    }
    Txt("Deleted a layer by mistake? Undo brings it back.", BlushType.t3)

    SliderRow("Layer opacity", "${(layer.opacity * 100).roundToInt()}%", layer.opacity, { layer.opacity = it })
    Txt("Blend mode", BlushType.d3)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        BlendModes.forEach { mode -> Chip(mode, layer.blend == mode, { layer.blend = mode }) }
    }
}
