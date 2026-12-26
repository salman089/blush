package com.blushstudio.draw.ui.draw

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Exporter
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.Rotation
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.Hairline
import com.blushstudio.draw.ui.kit.ListRow
import com.blushstudio.draw.ui.kit.LocalReduceMotion
import com.blushstudio.draw.ui.kit.Toggle
import com.blushstudio.draw.ui.kit.panel
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt

/** The "More" menu: get the picture out of the app (pick a format first), and settings for this drawing. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionsPopup(st: DrawState, left: Boolean, onToggleHand: () -> Unit, onExport: (Int) -> Unit, onTimelapse: () -> Unit) {
    val calm = LocalReduceMotion.current
    val ctx = LocalContext.current
    val cfg = LocalConfiguration.current
    val sideways = cfg.screenWidthDp > cfg.screenHeightDp
    val fmt = st.exportFormat
    if (st.actionsOpen) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { st.actionsOpen = false } })
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = Space.xs, end = Space.xs, top = 64.dp, bottom = Space.xs)) {
        AnimatedVisibility(
            visible = st.actionsOpen,
            enter = if (calm) fadeIn(tween(80)) else fadeIn(tween(140)) + slideInVertically(tween(180)) { -it / 12 },
            exit = fadeOut(tween(90)),
            modifier = Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd),
        ) {
            Column(
                Modifier.widthIn(max = 340.dp).fillMaxWidth().panel().pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState()).padding(vertical = Space.xs),
            ) {
                Column(Modifier.padding(horizontal = Space.m, vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Txt("Save as", BlushType.d3)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        listOf(Exporter.Format.Png to "PNG", Exporter.Format.Jpeg to "JPEG", Exporter.Format.Transparent to "Transparent PNG", Exporter.Format.Psd to "Layered PSD")
                            .forEach { (f, label) -> Chip(label, fmt == f, { st.exportFormat = f }) }
                    }
                    Txt(
                        when (fmt) {
                            Exporter.Format.Png -> "Sharp, full size, on a white background."
                            Exporter.Format.Jpeg -> "Smaller file, on a white background."
                            Exporter.Format.Transparent -> "No background: only what you drew."
                            Exporter.Format.Psd -> "Every layer kept, for Photoshop and similar apps. Big file."
                        },
                        BlushType.t3,
                    )
                }
                if (Exporter.canSaveToDevice) ListRow(BlushIcons.Down, if (fmt == Exporter.Format.Psd) "Save to Downloads" else "Save to Photos", onClick = { onExport(1) })
                ListRow(BlushIcons.Share, "Share…", onClick = { onExport(0) })
                ListRow(BlushIcons.Share, "Send to WhatsApp", onClick = { onExport(2) })
                ListRow(BlushIcons.Share, "Send to Instagram", onClick = { onExport(3) })
                Hairline(Modifier.padding(vertical = Space.xs))
                ListRow(BlushIcons.Eye, "Watch time-lapse", onClick = onTimelapse)
                ListRow(BlushIcons.Move, "Fit to screen", onClick = { st.actionsOpen = false; st.fitTick++ })
                ListRow(BlushIcons.Rotate, if (sideways) "Hold it upright" else "Turn it sideways", onClick = {
                    st.actionsOpen = false
                    Rotation.set(ctx, if (sideways) Rotation.PORTRAIT else Rotation.LANDSCAPE)
                })
                ListRow(BlushIcons.Full, "Full screen", note = "Four fingers bring the tools back", onClick = { st.startFullscreen() })
                ListRow(BlushIcons.Sliders, "More tools", note = "Stretch, move, lasso, adjust", onClick = { st.openStudio(StudioTab.Tools) })
                ListRow(BlushIcons.Flip, "Left-handed layout", trailing = { Toggle(left, { onToggleHand() }, "Left-handed layout") })
                val n = st.layers.count { !it.locked }
                Txt(
                    "${st.engine.width} × ${st.engine.height} px, ${I18n.n(n, "%d layer", "%d layers")}",
                    BlushType.t3, Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                )
            }
        }
    }
}
