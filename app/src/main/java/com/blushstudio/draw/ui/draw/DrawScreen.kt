package com.blushstudio.draw.ui.draw

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.blushstudio.draw.AppHooks
import com.blushstudio.draw.canvas.CanvasEngine
import com.blushstudio.draw.canvas.FloodFill
import com.blushstudio.draw.data.Exporter
import com.blushstudio.draw.data.ProjectStore
import com.blushstudio.draw.data.Stickers
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.FloatingBtn
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.LocalReduceMotion
import com.blushstudio.draw.ui.kit.panel
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val PAPER = 0xFFFFFFFF.toInt()

/**
 * The drawing screen: the canvas fills it; a back button and a small action group float at the top,
 * and one solid tool dock sits at the bottom (or on the side of a wide screen).
 */
@Composable
fun DrawScreen(store: ProjectStore, info: ProjectStore.Info, wide: Boolean, leftHanded: Boolean, onLeftHanded: (Boolean) -> Unit, onTimelapse: (ProjectStore.Info) -> Unit, pendingOutline: android.graphics.Bitmap? = null, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var loaded by remember(info.id) { mutableStateOf<DrawState?>(null) }
    LaunchedEffect(info.id) {
        val data = withContext(Dispatchers.IO) { store.load(info.id) }
        val engine = CanvasEngine(info.width, info.height, layerLimit(ctx, info.width, info.height))
        if (data != null && data.layers.isNotEmpty()) engine.loadLayers(data.layers, data.active)
        loaded = DrawState(engine).also { it.restore(ctx) }
    }
    val st = loaded
    if (st == null) {
        BackHandler(onBack = onBack)
        Box(Modifier.fillMaxSize().background(if (info.page) Blush.colors.surround else Color.White))
    } else {
        DrawEditor(store, info, st, wide, leftHanded, onLeftHanded, onTimelapse, pendingOutline, onBack)
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun DrawEditor(store: ProjectStore, info: ProjectStore.Info, st: DrawState, wide: Boolean, left: Boolean, onLeftHanded: (Boolean) -> Unit, onTimelapse: (ProjectStore.Info) -> Unit, outline: android.graphics.Bitmap?, onBack: () -> Unit) {
    val c = Blush.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lock = remember { Mutex() }

    fun say(text: String) = Toast.makeText(ctx.applicationContext, text, Toast.LENGTH_SHORT).show()

    suspend fun saveNow() = lock.withLock {
        // pixels lifted mid-move, or a shape still open: wait until it is put down
        if (st.engine.floating != null || st.engine.editing != null) return@withLock
        val snap = st.engine.snapshot()
        val cap = st.engine.captureForRender()
        withContext(Dispatchers.IO) {
            val thumb = runCatching { st.engine.render(cap, PAPER, 480f / maxOf(st.engine.width, st.engine.height)) }.getOrNull()
            try {
                store.save(info, snap, thumb)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { st.engine.markAllDirty() }
            }
            thumb?.recycle()
        }
    }

    // autosave a moment after the last change, and whenever the app goes to the background
    LaunchedEffect(st) {
        snapshotFlow { st.engine.revision to st.engine.layers.joinToString("|") { "${it.id}${it.name}${it.blend}${it.opacity}${it.visible}" } }
            .drop(1)
            .debounce(1200)
            .collect { saveNow() }
    }

    // a photo turned into line art in Home: put it on its page only now, after the autosave watcher is running, so it gets saved
    LaunchedEffect(st) {
        if (outline != null) {
            kotlinx.coroutines.yield()
            st.guide = Guide.Off
            st.engine.addOutline(outline, fitInside = false, replaceEmpty = true)
        }
    }

    // the first real change today counts as a drawing day
    LaunchedEffect(st) {
        snapshotFlow { st.engine.revision }.drop(1).first()
        com.blushstudio.draw.data.Streak(ctx.applicationContext).markToday()
    }

    // time-lapse: a small picture after each burst of drawing (at most about 1.5 a second), plus the starting point
    LaunchedEffect(st) {
        val tl = store.timelapse(info.id)
        suspend fun snap() {
            val cap = st.engine.captureForRender()
            withContext(Dispatchers.IO) {
                val frame = runCatching { st.engine.render(cap, PAPER, 640f / maxOf(st.engine.width, st.engine.height)) }.getOrNull() ?: return@withContext
                runCatching { tl.add(frame) }
                frame.recycle()
            }
        }
        if (withContext(Dispatchers.IO) { tl.count() } == 0) snap()
        snapshotFlow { st.engine.revision }.drop(1).sample(700).collect { snap() }
    }

    /** Anything still being moved is put down where it is, so nothing is ever lost on the way out. */
    fun settle() {
        if (st.transforming) st.floatCommit?.invoke()
        st.engine.closeShape(true)
        st.persist(ctx)
    }
    DisposableEffect(st) {
        AppHooks.onPause = { settle(); MainScope().launch { saveNow() } }
        onDispose { AppHooks.onPause = null; st.persist(ctx) }
    }

    var leaving by remember { mutableStateOf(false) }
    fun leave() {
        if (leaving) return
        leaving = true
        settle()
        scope.launch { saveNow(); onBack() }
    }

    /** mode: 0 share sheet, 1 save to the phone, 2 WhatsApp, 3 Instagram. WhatsApp and Instagram get a JPEG. */
    fun export(mode: Int) {
        st.closePopups()
        settle()
        val fmt = if (mode >= 2) Exporter.Format.Jpeg else st.exportFormat
        val cap = Exporter.capture(st.engine, fmt, PAPER)
        say(I18n.t("Getting your picture ready…"))
        scope.launch {
            if (mode == 1) {
                val ok = withContext(Dispatchers.IO) { Exporter.saveToDevice(ctx, fmt, cap, info.name) }
                say(if (ok) I18n.f("Saved to %s", Exporter.saveFolder(fmt)) else I18n.t("Couldn't save the picture"))
            } else {
                val uri = withContext(Dispatchers.IO) { runCatching { Exporter.toCacheFile(ctx, fmt, cap, info.name) }.getOrNull() }
                if (uri == null) say(I18n.t("Couldn't make the picture"))
                else if (!Exporter.send(ctx, uri, fmt, when (mode) { 2 -> Exporter.WHATSAPP; 3 -> Exporter.INSTAGRAM; else -> null })) {
                    say(I18n.t(if (mode == 2) "WhatsApp isn't installed on this phone" else "Instagram isn't installed on this phone"))
                }
            }
        }
    }

    // paint bucket: flatten what you see, find the area you touched, paint it on the active layer
    var filling by remember { mutableStateOf(false) }
    st.say = ::say
    st.onFill = { x, y ->
        // the bucket on an editable shape just recolors it
        val shape = st.engine.paintInside ?: st.engine.shapeAt(x.toFloat(), y.toFloat(), 0f, through = false)
        if (shape != null) st.engine.recolor(shape, st.color.toArgb())
        else if (st.engine.activeLayer() == null) say(blockedText(st))
        else if (!filling) {
            filling = true
            val cap = st.engine.captureForRender()
            val color = st.color
            scope.launch {
                val overlay = withContext(Dispatchers.Default) {
                    val px = FloodFill.flatten(st.engine, cap, PAPER)
                    FloodFill.compute(px, st.engine.width, st.engine.height, x, y, color.toArgb(), 40, 2)
                }
                if (overlay != null) { st.engine.applyOverlay(overlay); st.pushRecent(color) }
                filling = false
            }
        }
    }

    st.onSelect = { x, y, reach ->
        val shape = st.engine.shapeAt(x, y, reach, through = false)
        if (if (shape != null) st.engine.openShape(shape) else st.engine.selectAt(x, y, reach)) st.selecting = false
        else say(I18n.t("Nothing there. Tap on a line or a filled shape."))
    }

    // the stamp follows the sticker, the color and the line settings as they are now
    LaunchedEffect(st.stamp, st.stampShape, st.color, st.stickerOutline, st.stickerWeight) {
        val shape = st.stampShape
        st.stampBitmap = if (st.stamp && shape != null) Stickers.render(shape, st.color.toArgb(), 320, st.stickerOutline, st.stickerWeight) else null
    }

    // full screen hides the system bars too
    val view = LocalView.current
    DisposableEffect(st.fullscreen) {
        val window = (view.context as? Activity)?.window
        val ctrl = window?.let { WindowCompat.getInsetsController(it, view) }
        ctrl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (st.fullscreen) ctrl?.hide(WindowInsetsCompat.Type.systemBars()) else ctrl?.show(WindowInsetsCompat.Type.systemBars())
        onDispose { ctrl?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // system Back closes the nearest thing first; the handlers declared later win
    BackHandler { leave() }
    BackHandler(enabled = st.engine.paintInside != null) { st.engine.stopPaintInside() }
    BackHandler(enabled = st.engine.editing != null) { st.engine.closeShape(true) }
    BackHandler(enabled = st.fill) { st.leaveFill() }
    BackHandler(enabled = st.stamp) { st.stamp = false }
    BackHandler(enabled = st.fullscreen) { st.fullscreen = false; st.fitTick++ }
    BackHandler(enabled = st.toolPanel) { st.closeToolPanel() }
    BackHandler(enabled = st.anyPopup) { st.closePopups() }
    BackHandler(enabled = st.lasso) { st.lasso = false }
    BackHandler(enabled = st.selecting) { st.selecting = false }
    BackHandler(enabled = st.eyedropper) { st.eyedropper = false }
    BackHandler(enabled = st.adjusting) { st.adjusting = false }
    BackHandler(enabled = st.textOpen) { st.textOpen = false }
    BackHandler(enabled = st.transforming) { st.floatCancel?.invoke() }

    val cfg = LocalConfiguration.current
    // a side dock only where there is height for it; otherwise the dock runs along the bottom
    val sideDock = cfg.screenWidthDp > cfg.screenHeightDp && cfg.screenHeightDp >= 560

    Box(Modifier.fillMaxSize().background(if (info.page) c.surround else Color.White)) {
        val ins = chromeInsets.asPaddingValues()
        val dir = LocalLayoutDirection.current
        val d = LocalDensity.current
        val box = with(d) {
            val side = if (sideDock && !st.fullscreen) 96.dp else 8.dp
            floatArrayOf(
                (ins.calculateLeftPadding(dir) + if (left) side else 8.dp).toPx(),
                (ins.calculateTopPadding() + if (st.fullscreen) 8.dp else 64.dp).toPx(),
                (ins.calculateRightPadding(dir) + if (left) 8.dp else side).toPx(),
                (ins.calculateBottomPadding() + if (st.fullscreen || sideDock) 8.dp else 84.dp).toPx(),
            )
        }
        CanvasHost(
            st, info.page, box[0], box[1], box[2], box[3],
            onBlocked = { say(blockedText(st)) },
            onNothingErased = { say(I18n.t("Nothing to erase on this layer. Pick another in Layers.")) },
        )

        if (st.fullscreen) {
            ExitFullscreen(st, left)
        } else if (!st.transforming && !st.adjusting && st.engine.editing == null) {
            TopBar(st, left, ::leave)
            ToolDock(st, sideDock, left)
            ToolPanelHost(st, sideDock, left)
        }
        if (!st.fullscreen) {
            StudioHost(st, wide, left)
            MirrorHost(st, left)
            ActionsPopup(st, left, { onLeftHanded(!left) }, ::export) { settle(); st.closePopups(); scope.launch { saveNow(); onTimelapse(info) } }
        }
        if (st.eyedropper) ModeHint(BlushIcons.Drop, "Touch the canvas to pick a color", st.fullscreen) { st.eyedropper = false }
        if (st.fill && !st.fullscreen && !st.anyPopup) ModeHint(BlushIcons.Bucket, if (filling) "Filling…" else "Tap an area to fill it", false) { st.leaveFill() }
        if (st.lasso) ModeHint(BlushIcons.Lasso, "Draw around what to move", false) { st.lasso = false }
        if (st.stamp && st.stampBitmap != null && !st.transforming && !st.anyPopup) ModeHint(BlushIcons.Sticker, "Stamping: tap or drag", st.fullscreen) { st.stamp = false }
        if (st.selecting) ModeHint(BlushIcons.Stretch, "Tap a shape to select it", false) { st.selecting = false }
        if (st.engine.paintInside != null && !st.anyPopup) ModeHint(BlushIcons.Brush, "Painting inside the shape", st.fullscreen) { st.engine.stopPaintInside() }
        st.engine.editing?.let { session ->
            if (!st.studioOpen) {
                DoneBar("Shape it", { st.engine.closeShape(true) }, { st.engine.closeShape(false) }, { st.engine.sessionUndo() }, session.steps.isNotEmpty())
                ShapeBar(st)
            }
        }
        if (st.transforming) DoneBar("Drag a side to stretch, a corner to resize",{ st.floatCommit?.invoke() }, { st.floatCancel?.invoke() })
        if (st.adjusting) AdjustPanel(st)
        if (st.textOpen) TextDialog(st)
        st.outlineSource?.let { src ->
            OutlineStudio(src, null, onCancel = { st.outlineSource = null }) { out ->
                st.outlineSource = null
                if (!st.engine.addOutline(out, fitInside = true, replaceEmpty = false)) say(I18n.t("Finish moving first"))
            }
        }
    }
}

private fun blockedText(st: DrawState): String {
    val l = st.layers.getOrNull(st.layer)
    if (l?.shape != null) return I18n.t("This is an editable shape. Flatten it to erase it.")
    return I18n.t(if (l != null && !l.visible && !l.locked) "This layer is hidden. Show it in Layers to draw." else "Pick a drawing layer in Layers.")
}

/** The drawing controls stay put when the keyboard comes up; only the box being typed in moves out of its way. */
private val chromeInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

// ---------- top ----------

@Composable
private fun TopBar(st: DrawState, left: Boolean, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(chromeInsets).padding(Space.xs)) {
        FloatingBtn("Back", BlushIcons.Back, onBack, Modifier.align(if (left) Alignment.TopEnd else Alignment.TopStart))
        Row(
            Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd).panel(RoundedCornerShape(Corner.m)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(
                if (st.mirrorOn) "Mirror is on. Hold for guides" else "Mirror is off. Hold for guides",
                BlushIcons.Mirror,
                { st.closeToolPanel(); st.toggleMirror() },
                selected = st.mirrorOn,
                onLongClick = { st.closeToolPanel(); st.closePopups(); st.mirrorOpen = true },
            )
            IconBtn("Undo", BlushIcons.Undo, { st.engine.undo() }, enabled = st.engine.undoCount > 0)
            IconBtn("Redo", BlushIcons.Redo, { st.engine.redo() }, enabled = st.engine.redoCount > 0)
            IconBtn("More", BlushIcons.More, { val open = !st.actionsOpen; st.closePopups(); st.closeToolPanel(); st.actionsOpen = open }, selected = st.actionsOpen)
        }
    }
}

// ---------- dock ----------

private class DockItem(val label: String, val icon: ImageVector?, val selected: Boolean, val onClick: () -> Unit)

@Composable
private fun DockButton(item: DockItem, color: Color, labelled: Boolean, modifier: Modifier) {
    val c = Blush.colors
    val tint = if (item.selected) c.acc else c.ink
    Column(
        modifier.height(56.dp).clip(RoundedCornerShape(Corner.m)).background(if (item.selected) c.accSoft else Color.Transparent)
            .pressable(item.label, item.onClick, isSelected = item.selected),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xxs, Alignment.CenterVertically),
    ) {
        if (item.icon != null) BlushIcon(item.icon, tint = tint, size = 22.dp)
        else Box(Modifier.size(24.dp).clip(CircleShape).background(color).border(2.dp, if (item.selected) c.acc else c.ink2, CircleShape))
        if (labelled) {
            // the dock is a fixed height with seven places, so its labels grow only a little with the system font size,
            // and Turkish uses the singular where the plural would not fit
            val d = LocalDensity.current
            val shown = if (!I18n.isTr) item.label else when (item.label) { "Layers" -> "Katman"; "Stickers" -> "Çıkartma"; else -> item.label }
            CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1f))) {
                Txt(shown, BlushType.t4.copy(letterSpacing = 0.sp), color = if (item.selected) c.acc else c.ink2, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ToolDock(st: DrawState, side: Boolean, left: Boolean) {
    fun studio(t: StudioTab) = st.studioOpen && st.studioTab == t
    val items = listOf(
        DockItem("Brush", BlushIcons.Brush, st.tool == Tool.Brush && !st.stamp) { st.choose(Tool.Brush) },
        DockItem("Eraser", BlushIcons.Eraser, st.eraser && !st.stamp) { st.choose(Tool.Eraser) },
        DockItem("Shapes", BlushIcons.Shapes, st.tool == Tool.Shape && !st.stamp) { st.choose(Tool.Shape) },
        DockItem("Fill", BlushIcons.Bucket, st.fill && !st.stamp) { if (st.fill && !st.stamp) st.leaveFill() else st.choose(Tool.Fill) },
        DockItem("Stickers", BlushIcons.Sticker, st.stamp || studio(StudioTab.Stickers)) { st.openStudio(StudioTab.Stickers) },
        DockItem("Layers", BlushIcons.Layers, studio(StudioTab.Layers)) { st.openStudio(StudioTab.Layers) },
        DockItem("Color", null, studio(StudioTab.Color)) { st.openStudio(StudioTab.Color) },
    )
    val width = LocalConfiguration.current.screenWidthDp
    Box(Modifier.fillMaxSize().windowInsetsPadding(chromeInsets).padding(Space.xs)) {
        if (side) {
            Column(
                Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).width(76.dp).panel().padding(Space.xxs),
                verticalArrangement = Arrangement.spacedBy(Space.xxs),
            ) { items.forEach { DockButton(it, st.color, true, Modifier.fillMaxWidth()) } }
        } else {
            Row(
                Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().panel().padding(Space.xxs),
            ) { (if (left) items.reversed() else items).forEach { DockButton(it, st.color, width >= 400, Modifier.weight(1f)) } }
        }
    }
}

// ---------- panels ----------

@Composable
private fun ToolPanelHost(st: DrawState, side: Boolean, left: Boolean) {
    val calm = LocalReduceMotion.current
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(
                start = if (side && left) 92.dp else Space.xs,
                end = if (side && !left) 92.dp else Space.xs,
                top = 64.dp,
                bottom = if (side) Space.xs else 80.dp,
            ),
    ) {
        AnimatedVisibility(
            visible = st.toolPanel && !st.anyPopup,
            enter = if (calm) fadeIn(tween(80)) else fadeIn(tween(140)) + slideInVertically(tween(180)) { it / 8 },
            exit = fadeOut(tween(90)),
            modifier = Modifier.align(if (!side) Alignment.BottomCenter else if (left) Alignment.CenterStart else Alignment.CenterEnd),
        ) {
            ToolPanel(st, Modifier.widthIn(max = 400.dp).fillMaxWidth().panel().pointerInput(Unit) { detectTapGestures { } })
        }
    }
}

@Composable
private fun Backdrop(visible: Boolean, dim: Boolean, onClose: () -> Unit) {
    if (!visible) return
    Box(Modifier.fillMaxSize().background(if (dim) Blush.colors.scrim else Color.Transparent).pointerInput(Unit) { detectTapGestures { onClose() } })
}

/** The studio: a sheet from the bottom on phones, a column down one side on wide screens. */
@Composable
private fun StudioHost(st: DrawState, wide: Boolean, left: Boolean) {
    val calm = LocalReduceMotion.current
    Backdrop(st.studioOpen, dim = !wide) { st.closePopups() }
    val ms = 220
    val enter = if (calm) fadeIn(tween(80)) else if (wide) fadeIn(tween(ms)) + slideInHorizontally(tween(ms)) { if (left) -it / 3 else it / 3 } else slideInVertically(tween(ms)) { it }
    val exit = if (calm) fadeOut(tween(60)) else if (wide) fadeOut(tween(140)) + slideOutHorizontally(tween(160)) { if (left) -it / 3 else it / 3 } else slideOutVertically(tween(180)) { it }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = st.studioOpen, enter = enter, exit = exit,
            modifier = Modifier.align(if (!wide) Alignment.BottomCenter else if (left) Alignment.CenterStart else Alignment.CenterEnd),
        ) {
            if (wide) {
                StudioPanel(st, Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.xs).width(420.dp).fillMaxHeight().panel(), bottomSheet = false)
            } else {
                StudioPanel(st, Modifier.fillMaxWidth().fillMaxHeight(0.82f).panel(RoundedCornerShape(topStart = Corner.l, topEnd = Corner.l)), bottomSheet = true)
            }
        }
    }
}

@Composable
private fun MirrorHost(st: DrawState, left: Boolean) {
    val calm = LocalReduceMotion.current
    Backdrop(st.mirrorOpen, dim = false) { st.mirrorOpen = false }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = Space.xs, end = Space.xs, top = 64.dp, bottom = Space.xs)) {
        AnimatedVisibility(
            visible = st.mirrorOpen,
            enter = if (calm) fadeIn(tween(80)) else fadeIn(tween(140)) + slideInVertically(tween(180)) { -it / 10 },
            exit = fadeOut(tween(90)),
            modifier = Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd),
        ) {
            MirrorPopup(st, Modifier.widthIn(max = 380.dp).fillMaxWidth().panel().pointerInput(Unit) { detectTapGestures { } })
        }
    }
}

// ---------- small overlays ----------

@Composable
private fun ExitFullscreen(st: DrawState, left: Boolean) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.s)) {
        FloatingBtn("Exit full screen", BlushIcons.Full, { st.fullscreen = false; st.fitTick++ }, Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd).graphicsLayer { alpha = 0.8f })
    }
}

@Composable
private fun ModeHint(icon: ImageVector, text: String, atTop: Boolean, onCancel: () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = Space.m)) {
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = if (atTop) 68.dp else 64.dp).panel(RoundedCornerShape(Corner.m)).padding(start = Space.m),
            horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically,
        ) {
            BlushIcon(icon, tint = Blush.colors.acc, size = 20.dp)
            Txt(text, BlushType.t2, Modifier.weight(1f, fill = false), maxLines = 2)
            IconBtn("Stop", BlushIcons.Close, onCancel)
        }
    }
}

/**
 * How many layers this phone can comfortably hold for a page of this size. A full layer is width x height x 4 bytes
 * (16 MB for a 2048 square), and undo keeps a few extra tiles, so half of the app's memory limit is the budget.
 */
internal fun layerLimit(ctx: android.content.Context, w: Int, h: Int): Int {
    val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val budget = am.largeMemoryClass * 1024L * 1024L / 2
    return (budget / (w.toLong() * h * 4)).toInt().coerceIn(3, 8)
}
