package com.blushstudio.draw.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.AppPrefs
import com.blushstudio.draw.data.Images
import com.blushstudio.draw.data.Paper
import com.blushstudio.draw.data.Papers
import com.blushstudio.draw.data.ProjectStore
import com.blushstudio.draw.data.Reminder
import com.blushstudio.draw.data.Streak
import com.blushstudio.draw.ui.draw.DrawScreen
import com.blushstudio.draw.ui.draw.OutlineStudio
import com.blushstudio.draw.ui.home.ActivityContent
import com.blushstudio.draw.ui.home.GalleryContent
import com.blushstudio.draw.ui.home.HomeContent
import com.blushstudio.draw.ui.home.NewCanvasSheet
import com.blushstudio.draw.ui.home.ProfileContent
import com.blushstudio.draw.ui.home.ProjectMenu
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Haptics
import com.blushstudio.draw.ui.kit.LocalHaptics
import com.blushstudio.draw.ui.kit.LocalReduceMotion
import com.blushstudio.draw.ui.kit.SlideSelector
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushTheme
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab(val label: String, val icon: ImageVector) {
    Home("Home", BlushIcons.Home),
    Gallery("Gallery", BlushIcons.Grid),
    Activity("Activity", BlushIcons.Flame),
    Profile("Profile", BlushIcons.User),
}

@Composable
fun BlushApp() {
    val ctx = LocalContext.current
    val appCtx = ctx.applicationContext
    val prefs = remember { AppPrefs(appCtx).also { I18n.lang = it.lang; Haptics.init(appCtx); Haptics.enabled = it.haptics } }
    var themeMode by remember { mutableIntStateOf(prefs.themeMode) } // 0 light, 1 dark, 2 follow system
    val system = isSystemInDarkTheme()
    val dark = when (themeMode) { 0 -> false; 1 -> true; else -> system }
    var leftHanded by remember { mutableStateOf(prefs.leftHanded) }
    var reduceMotion by remember { mutableStateOf(prefs.reduceMotion) }
    var haptics by remember { mutableStateOf(prefs.haptics) }
    var rotation by remember { mutableStateOf(Rotation.current(appCtx)) }
    val systemCalm = remember { android.provider.Settings.Global.getFloat(appCtx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val comfort = Comfort(leftHanded, reduceMotion, haptics) { key, v ->
        when (key) {
            "left" -> { leftHanded = v; prefs.leftHanded = v }
            "motion" -> { reduceMotion = v; prefs.reduceMotion = v }
            "haptics" -> { haptics = v; prefs.haptics = v; Haptics.enabled = v; if (v) Haptics.click() }
        }
    }
    var splash by rememberSaveable { mutableStateOf(true) }
    BlushTheme(dark) {
        CompositionLocalProvider(LocalReduceMotion provides (reduceMotion || systemCalm), LocalHaptics provides haptics) {
            // tablets, foldables and phones held sideways get the wide layout
            val wide = LocalConfiguration.current.screenWidthDp >= 600
            var tab by rememberSaveable { mutableStateOf(MainTab.Home) }
            val store = remember { ProjectStore(appCtx) }
            val scope = rememberCoroutineScope()
            var open by remember { mutableStateOf<ProjectStore.Info?>(null) }
            // "Color a photo": the picture being turned into line art, and the line art waiting for its new page
            var outlinePhoto by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
            var pendingOutline by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
            var loadingPhoto by remember { mutableStateOf(false) }
            val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null) scope.launch {
                    loadingPhoto = true
                    val bmp = withContext(Dispatchers.IO) { Images.load(appCtx, uri, 3000)?.let { Images.forOutline(it) } }
                    loadingPhoto = false
                    if (bmp != null) outlinePhoto = bmp
                    else Toast.makeText(appCtx, I18n.t("That picture could not be opened"), Toast.LENGTH_SHORT).show()
                }
            }
            var projects by remember { mutableStateOf<List<ProjectStore.Info>?>(null) }
            val streak = remember { Streak(appCtx) }
            var days by remember { mutableStateOf(streak.days()) }
            // refresh the list and the streak whenever we come back from a drawing
            LaunchedEffect(open) {
                if (open == null) { projects = withContext(Dispatchers.IO) { store.list() }; days = streak.days() }
            }
            var name by remember { mutableStateOf(prefs.name) }
            var reminderOn by remember { mutableStateOf(prefs.reminderOn && Reminder.canNotify(appCtx)) }
            var onboarding by remember { mutableStateOf(!prefs.onboarded) }
            var tips by remember { mutableStateOf(false) }
            var newSheet by rememberSaveable { mutableStateOf(false) }
            var creating by remember { mutableStateOf(false) }

            fun create(make: () -> ProjectStore.Info) {
                if (creating) return // a double tap must not make two drawings
                creating = true
                newSheet = false
                scope.launch { open = withContext(Dispatchers.IO) { make() }; creating = false }
            }
            fun newCanvas(paper: Paper, landscape: Boolean) {
                if (paper.isScreen) {
                    val (w, h) = screenCanvas(ctx, landscape)
                    create { store.create(w, h) }
                } else {
                    val (w, h) = paper.size(landscape)
                    create { store.create(w, h, page = true, paper = paper.name) }
                }
            }
            fun enableReminder() {
                prefs.reminderOn = true; reminderOn = true
                Reminder.schedule(appCtx)
                Reminder.show(appCtx, I18n.t("Reminders are on"), I18n.t("I'll give you a gentle nudge around 7 pm on days you haven't drawn yet."))
            }
            val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) enableReminder() else Toast.makeText(appCtx, I18n.t("Notifications are off for this app, so I can't remind you"), Toast.LENGTH_LONG).show()
            }
            val onReminder: (Boolean) -> Unit = { on ->
                if (!on) {
                    prefs.reminderOn = false; reminderOn = false; Reminder.cancel(appCtx)
                    Toast.makeText(appCtx, I18n.t("Daily reminder is off"), Toast.LENGTH_SHORT).show()
                } else if (Reminder.canNotify(appCtx)) enableReminder()
                else askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val hub = Hub(
                days = days, name = name, sinceYear = prefs.sinceYear, reminderOn = reminderOn,
                onName = { name = it; prefs.name = it },
                onReminder = onReminder,
                onTips = { tips = true },
                onTour = { onboarding = true },
                onDaily = { prompt -> val (w, h) = screenCanvas(ctx); create { store.create(w, h, I18n.t(prompt)) } },
                comfort = comfort,
                lang = I18n.lang,
                onLang = { I18n.lang = it; prefs.lang = it },
                themeMode = themeMode,
                onThemeMode = { themeMode = it; prefs.themeMode = it },
                rotation = rotation,
                onRotation = { rotation = it; Rotation.set(ctx, it) },
            )
            val current = open
            var menuFor by remember { mutableStateOf<ProjectStore.Info?>(null) }
            var player by remember { mutableStateOf<ProjectStore.Info?>(null) }
            fun refresh() { scope.launch { projects = withContext(Dispatchers.IO) { store.list() } } }
            fun edit(block: () -> Unit) { menuFor = null; scope.launch { withContext(Dispatchers.IO) { block() }; refresh() } }

            // status and navigation bar icons must contrast with whatever is behind them
            val overDark = when {
                splash || player != null -> true
                current != null -> current.page && dark // the edge-to-edge canvas is white paper
                else -> dark
            }
            SystemBars(overDark)

            Box(Modifier.fillMaxSize().background(Blush.colors.bg)) {
                if (current != null) {
                    DrawScreen(store, current, wide, leftHanded = leftHanded, onLeftHanded = { comfort.onChange("left", it) }, onTimelapse = { player = it }, pendingOutline = pendingOutline) { open = null; pendingOutline = null }
                } else {
                    BackHandler(enabled = tab != MainTab.Home) { tab = MainTab.Home }
                    MainShell(wide, tab, { tab = it }, { newSheet = true }) {
                        val list = projects ?: emptyList()
                        when (tab) {
                            MainTab.Home -> HomeContent(
                                wide, store, list, projects != null, hub, onNew = { newSheet = true }, onPaper = { p -> newCanvas(p, isLandscape(ctx)) },
                                onColorPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                onOpen = { open = it }, onMenu = { menuFor = it }, onSeeAll = { tab = MainTab.Gallery },
                            )
                            MainTab.Gallery -> GalleryContent(wide, store, list, onNew = { newSheet = true }, onOpen = { open = it }, onMenu = { menuFor = it })
                            MainTab.Activity -> ActivityContent(wide, days, list.size)
                            MainTab.Profile -> ProfileContent(wide, hub, list.size)
                        }
                    }
                    if (newSheet) NewCanvasSheet(wide, onDismiss = { newSheet = false }) { paper, landscape -> newCanvas(paper, landscape) }
                    if (loadingPhoto) BusyOverlay("Opening your picture…")
                    outlinePhoto?.let { photo ->
                        OutlineStudio(photo, screenCanvas(ctx), onCancel = { outlinePhoto = null }) { out ->
                            outlinePhoto = null
                            pendingOutline = out
                            // filling the screen makes an ordinary endless canvas; a photo kept whole has edges
                            val (sw, sh) = screenCanvas(ctx)
                            create { store.create(out.width, out.height, I18n.t("Colored photo"), page = !(out.width == sw && out.height == sh)) }
                        }
                    }
                }
                menuFor?.let { m ->
                    ProjectMenu(
                        m, onDismiss = { menuFor = null },
                        onTimelapse = { menuFor = null; player = m },
                        onFavorite = { edit { store.setFavorite(m.id, !m.favorite) } },
                        onRename = { n -> edit { store.rename(m.id, n) } },
                        onDuplicate = { edit { store.duplicate(m.id) } },
                        onDelete = { edit { store.delete(m.id) } },
                    )
                }
                player?.let { p -> TimelapsePlayer(store, p) { player = null } }
                if (tips) TipsScreen { tips = false }
                if (onboarding) Onboarding(name, onLang = { I18n.lang = it; prefs.lang = it }) { n -> if (n.isNotBlank()) { name = n.trim(); prefs.name = n.trim() }; prefs.onboarded = true; onboarding = false }
                if (splash) Splash { splash = false }
            }
        }
    }
}

/** Keeps the system bar icons readable: light icons over dark surfaces, dark icons over light ones. */
@Composable
private fun SystemBars(overDark: Boolean) {
    val activity = LocalContext.current as? ComponentActivity ?: return
    LaunchedEffect(overDark) {
        val clear = Color.Transparent.toArgb()
        val style = if (overDark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

/** A short wait with a name on it, so a tap never looks ignored. */
@Composable
fun BusyOverlay(text: String) {
    val c = Blush.colors
    Box(Modifier.fillMaxSize().background(c.scrim).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
        Box(Modifier.clip(RoundedCornerShape(Corner.l)).background(c.surface).padding(horizontal = Space.l, vertical = Space.m)) {
            Txt(text, BlushType.t1)
        }
    }
}

/** Phone: content above a solid bar. Wide: a rail on the left, content beside it. Nothing ever hides behind navigation. */
@Composable
private fun MainShell(wide: Boolean, tab: MainTab, onTab: (MainTab) -> Unit, onNew: () -> Unit, content: @Composable () -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            SideRail(tab, onTab, onNew)
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            BottomNav(tab, onTab, onNew)
        }
    }
}

private val navTabs = MainTab.entries

@Composable
private fun NavOption(t: MainTab, hot: Boolean) {
    val c = Blush.colors
    val tint by animateColorAsState(if (hot) c.acc else c.ink2, tween(150), label = "navTint")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xxs, Alignment.CenterVertically)) {
        BlushIcon(t.icon, tint = tint, size = 24.dp)
        Txt(t.label, BlushType.t4, color = tint, maxLines = 1)
    }
}

@Composable
private fun NavMarker(modifier: Modifier) {
    Box(modifier.padding(horizontal = Space.xxs, vertical = 2.dp).clip(RoundedCornerShape(Corner.m)).background(Blush.colors.accSoft))
}

@Composable
private fun NewButton(onNew: () -> Unit, modifier: Modifier = Modifier) {
    val c = Blush.colors
    Box(modifier.size(56.dp).clip(RoundedCornerShape(Corner.m)).background(c.acc).pressable("New canvas", onNew), contentAlignment = Alignment.Center) {
        BlushIcon(BlushIcons.Plus, tint = c.onAcc, size = 26.dp)
    }
}

@Composable
private fun BottomNav(tab: MainTab, onTab: (MainTab) -> Unit, onNew: () -> Unit) {
    val c = Blush.colors
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.hair))
        Row(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = Space.xs, vertical = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SlideSelector(
                count = navTabs.size, selected = navTabs.indexOf(tab), onSelect = { onTab(navTabs[it]) },
                modifier = Modifier.weight(1f).height(56.dp), labels = navTabs.map { it.label },
                indicator = { NavMarker(it) },
            ) { i, hot -> NavOption(navTabs[i], hot) }
            NewButton(onNew)
        }
    }
}

@Composable
private fun SideRail(tab: MainTab, onTab: (MainTab) -> Unit, onNew: () -> Unit) {
    val c = Blush.colors
    Row(Modifier.fillMaxHeight().background(c.surface)) {
        Column(
            Modifier.fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Left))
                .width(96.dp).padding(vertical = Space.l, horizontal = Space.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.xl),
        ) {
            NewButton(onNew)
            SlideSelector(
                count = navTabs.size, selected = navTabs.indexOf(tab), onSelect = { onTab(navTabs[it]) },
                modifier = Modifier.fillMaxWidth().height((navTabs.size * 72).dp), vertical = true, labels = navTabs.map { it.label },
                indicator = { NavMarker(it) },
            ) { i, hot -> NavOption(navTabs[i], hot) }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.hair))
    }
}

/** Everything the Home, Activity and Profile screens need to know about streaks, her name and settings. */
class Hub(
    val days: Set<Long>,
    val name: String,
    val sinceYear: Int,
    val reminderOn: Boolean,
    val onName: (String) -> Unit,
    val onReminder: (Boolean) -> Unit,
    val onTips: () -> Unit,
    val onTour: () -> Unit,
    val onDaily: (String) -> Unit,
    val comfort: Comfort,
    val lang: String,
    val onLang: (String) -> Unit,
    val themeMode: Int,
    val onThemeMode: (Int) -> Unit,
    val rotation: String,
    val onRotation: (String) -> Unit,
)

/** The comfort switches in Profile. [onChange] takes "left", "motion" or "haptics". */
class Comfort(
    val leftHanded: Boolean,
    val reduceMotion: Boolean,
    val haptics: Boolean,
    val onChange: (String, Boolean) -> Unit,
)

fun isLandscape(ctx: android.content.Context): Boolean = ctx.resources.displayMetrics.let { it.widthPixels > it.heightPixels }

/** A canvas shaped like this device's screen, 3200 px on the long side: white edge to edge, sharp when you zoom in. */
fun screenCanvas(ctx: android.content.Context, landscape: Boolean = isLandscape(ctx)): Pair<Int, Int> {
    val dm = ctx.resources.displayMetrics
    val short = minOf(dm.widthPixels, dm.heightPixels)
    val long = maxOf(dm.widthPixels, dm.heightPixels)
    val s = (short * 3200f / long).toInt() / 2 * 2
    return if (landscape) 3200 to s else s to 3200
}
