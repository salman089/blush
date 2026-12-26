package com.blushstudio.draw.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Paper
import com.blushstudio.draw.data.Papers
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.Segmented
import com.blushstudio.draw.ui.kit.Sheet
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt

/** A little white sheet in the true proportions of [paper], fitted into a [box] square. */
@Composable
internal fun PaperShape(paper: Paper, landscape: Boolean, box: Dp) {
    val c = Blush.colors
    val cfg = LocalConfiguration.current
    val ratio = if (paper.isScreen) {
        val short = minOf(cfg.screenWidthDp, cfg.screenHeightDp).toFloat()
        val long = maxOf(cfg.screenWidthDp, cfg.screenHeightDp).toFloat()
        if (landscape) long / short else short / long
    } else paper.size(landscape).let { it.first.toFloat() / it.second }
    val w = if (ratio >= 1f) box else box * ratio
    val h = if (ratio >= 1f) box / ratio else box
    val shape = RoundedCornerShape(if (paper.isScreen) 6.dp else 2.dp)
    Box(Modifier.size(box), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(w, h).shadow(2.dp, shape, ambientColor = c.shadow, spotColor = c.shadow).clip(shape).background(c.paper)
                .border(if (paper.isScreen) 2.dp else 1.dp, if (paper.isScreen) c.acc else c.hair, shape),
        )
    }
}

/** One paper to start from: its shape, its name and its real size. */
@Composable
internal fun PaperTile(paper: Paper, landscape: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Corner.m)
    Column(
        modifier.clip(shape).background(Blush.colors.field).pressable(paper.name, onClick).padding(horizontal = Space.xs, vertical = Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xxs),
    ) {
        PaperShape(paper, landscape, 52.dp)
        Spacer(Modifier.height(Space.xxs))
        Txt(paper.name, BlushType.t2, maxLines = 2, textAlign = TextAlign.Center)
        Txt(paper.note, BlushType.t4, color = Blush.colors.ink2, maxLines = 2, textAlign = TextAlign.Center)
    }
}

/** "New drawing": pick which way up, then a paper. */
@Composable
fun NewCanvasSheet(wide: Boolean, onDismiss: () -> Unit, onPick: (Paper, Boolean) -> Unit) {
    val c = Blush.colors
    val cfg = LocalConfiguration.current
    var landscape by rememberSaveable { mutableStateOf(cfg.screenWidthDp > cfg.screenHeightDp) }
    BackHandler { onDismiss() }
    Sheet(onDismiss, bottom = !wide) {
        val shape = if (wide) RoundedCornerShape(Corner.l) else RoundedCornerShape(topStart = Corner.l, topEnd = Corner.l)
        Column(
            Modifier
                .then(if (wide) Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.l) else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).padding(top = Space.xl))
                .widthIn(max = 640.dp).fillMaxWidth()
                .clip(shape).background(c.surface)
                .pointerInput(Unit) { detectTapGestures { } }
                .then(if (wide) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)))
                .padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt("New drawing", BlushType.d2, Modifier.weight(1f).padding(start = Space.xxs))
                IconBtn("Close", BlushIcons.Close, onDismiss)
            }
            Segmented(listOf("Portrait", "Landscape"), if (landscape) 1 else 0, { landscape = it == 1 }, Modifier.fillMaxWidth())
            val columns = if (wide) 4 else 3
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Papers.all.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        row.forEach { p -> PaperTile(p, landscape, Modifier.weight(1f).fillMaxHeight()) { onPick(p, landscape) } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Txt("\"This screen\" is an endless-feeling canvas. Paper sizes are print quality, with a visible edge.", BlushType.t3, Modifier.fillMaxWidth().padding(horizontal = Space.xxs))
        }
    }
}

