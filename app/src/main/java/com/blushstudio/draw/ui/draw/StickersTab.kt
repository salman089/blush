package com.blushstudio.draw.ui.draw

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Images
import com.blushstudio.draw.data.StickerShape
import com.blushstudio.draw.data.Stickers
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.Hairline
import com.blushstudio.draw.ui.kit.ListRow
import com.blushstudio.draw.ui.kit.Segmented
import com.blushstudio.draw.ui.kit.SliderRow
import com.blushstudio.draw.ui.kit.Toggle
import com.blushstudio.draw.ui.kit.card
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun StickerCell(st: DrawState, shape: StickerShape, onPick: () -> Unit) {
    val c = Blush.colors
    val ink = c.ink.toArgb()
    // the line weight is stepped so dragging the slider doesn't redraw every sticker at every pixel
    val weight = (st.stickerWeight * 10).roundToInt() / 10f
    val preview = remember(shape, ink, st.stickerOutline, weight) { Stickers.render(shape, ink, 144, st.stickerOutline, weight).asImageBitmap() }
    val on = st.stamp && st.stampShape === shape
    val box = RoundedCornerShape(Corner.m)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(box).background(if (on) c.accSoft else c.field)
            .then(if (on) Modifier.border(1.5.dp, c.acc, box) else Modifier)
            .pressable(shape.name, onPick, role = Role.RadioButton, isSelected = on)
            .padding(Space.s),
        contentAlignment = Alignment.Center,
    ) { Image(preview, null, Modifier.fillMaxWidth().aspectRatio(1f)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StickersTab(st: DrawState) {
    val c = Blush.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun say(text: String) = Toast.makeText(ctx.applicationContext, I18n.t(text), Toast.LENGTH_SHORT).show()
    var pickFor by remember { mutableStateOf("photo") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { Images.load(ctx, uri) }
            if (bmp == null) { say("Couldn't open that picture"); return@launch }
            when (pickFor) {
                "photo" -> { st.closePopups(); if (!st.placeBitmap(bmp)) say("Pick a drawing layer in Layers.") }
                "outline" -> { st.closePopups(); st.outlineSource = Images.forOutline(bmp) }
                else -> { st.reference = bmp; st.refOn = true }
            }
        }
    }
    fun pickPhoto(target: String) {
        pickFor = target
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Column(Modifier.weight(1f)) {
            Txt("Stickers", BlushType.d3)
            Txt("They take your current color.", BlushType.t3)
        }
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(Corner.s)).background(st.color).border(1.dp, c.ink.copy(alpha = .16f), RoundedCornerShape(Corner.s)))
        Btn("Add text", { st.closePopups(); st.textOpen = true }, kind = ButtonKind.Secondary, icon = BlushIcons.Text)
    }

    Segmented(listOf("Outline only", "Filled in"), if (st.stickerOutline) 0 else 1, { st.stickerOutline = it == 0 }, Modifier.fillMaxWidth())
    if (st.stickerOutline) SliderRow("Line thickness", "${(st.stickerWeight * 100).roundToInt()}", st.stickerWeight, { st.stickerWeight = it })

    val set = st.stickerSet.coerceIn(0, Stickers.sets.lastIndex)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Stickers.sets.forEachIndexed { i, s -> Chip(s.first, set == i, { st.stickerSet = i }) }
    }
    Txt(if (st.stamp) "Stamp brush is on: pick a sticker, close this, then tap or drag on the canvas." else "Tap a sticker to place it, then move, pinch and turn it.", BlushType.t3)
    Cells(Stickers.sets[set].second, 4) { _, s ->
        StickerCell(st, s) {
            st.stampShape = s
            if (!st.stamp) {
                st.closePopups()
                if (!st.placeBitmap(Stickers.render(s, st.color.toArgb(), 1024, st.stickerOutline, st.stickerWeight), 0.45f)) say("Pick a drawing layer in Layers.")
            }
        }
    }

    Column(Modifier.fillMaxWidth().card()) {
        ListRow(BlushIcons.Brush, "Stamp brush", note = "Repeat one sticker as you drag", trailing = {
            Toggle(st.stamp, { on ->
                if (on && st.stampShape == null) st.stampShape = Stickers.sets[set].second.first()
                st.leaveFill()
                st.stamp = on
            }, "Stamp brush")
        })
        Hairline()
        ListRow(BlushIcons.Image, "Insert photo", onClick = { pickPhoto("photo") })
        Hairline()
        ListRow(BlushIcons.Sparkle, "Outline from photo", note = "Clean lines you can color in", onClick = { pickPhoto("outline") })
        Hairline()
        ListRow(BlushIcons.Eye, if (st.reference == null) "Reference image" else "Change reference", note = "A picture to trace or look at", onClick = { pickPhoto("reference") })
    }

    if (st.reference != null) {
        Column(Modifier.fillMaxWidth().card().padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt("Show reference", BlushType.t1, Modifier.weight(1f))
                Toggle(st.refOn, { st.refOn = it }, "Show reference")
            }
            Segmented(listOf("Trace over it", "Small corner"), if (st.refGhost) 0 else 1, { st.refGhost = it == 0 }, Modifier.fillMaxWidth())
            if (st.refGhost) SliderRow("Visibility", "${(st.refAlpha * 100).roundToInt()}%", st.refAlpha, { st.refAlpha = it.coerceIn(0.05f, 1f) })
            Btn("Remove reference", { st.reference = null }, Modifier.fillMaxWidth(), ButtonKind.Secondary, BlushIcons.Trash)
        }
    }
}
