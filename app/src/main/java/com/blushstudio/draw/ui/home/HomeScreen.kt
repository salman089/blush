package com.blushstudio.draw.ui.home

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Badges
import com.blushstudio.draw.data.Paper
import com.blushstudio.draw.data.Papers
import com.blushstudio.draw.data.ProjectStore
import com.blushstudio.draw.data.Prompts
import com.blushstudio.draw.data.Streak
import com.blushstudio.draw.ui.Hub
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.Rotation
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Card
import com.blushstudio.draw.ui.kit.Chip
import com.blushstudio.draw.ui.kit.Hairline
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.ListRow
import com.blushstudio.draw.ui.kit.Section
import com.blushstudio.draw.ui.kit.Segmented
import com.blushstudio.draw.ui.kit.Toggle
import com.blushstudio.draw.ui.kit.card
import com.blushstudio.draw.ui.kit.pressable
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Space kept clear of the system bars. The navigation bar or rail already covers the bottom or left edge. */
@Composable
private fun screenInsets(wide: Boolean): Modifier = Modifier.windowInsetsPadding(
    WindowInsets.safeDrawing.only(
        if (wide) WindowInsetsSides.Top + WindowInsetsSides.Right + WindowInsetsSides.Bottom
        else WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
    ),
)

/** A scrolling screen with one column, never wider than is comfortable to read. */
@Composable
internal fun ScreenScaffold(wide: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().then(screenInsets(wide)).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 920.dp).fillMaxWidth().padding(horizontal = if (wide) Space.xl else Space.m).padding(top = Space.m, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) { content() }
    }
}

// ---------- the wall ----------

/** The one painted wall on the home screen: who she is, and the two ways to start. */
@Composable
private fun Wall(wide: Boolean, hub: Hub, onNew: () -> Unit, onColorPhoto: () -> Unit) {
    val c = Blush.colors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hour = java.time.LocalTime.now().hour
    val greeting = I18n.t(if (hour < 12) "Good morning" else if (hour < 18) "Good afternoon" else "Good evening") + (if (hub.name.isBlank()) "" else ", ${hub.name}")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.l)).background(c.wall).padding(if (wide) Space.xl else Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt(greeting, BlushType.t2, color = c.onWall2, maxLines = 1)
                Txt("Ready to draw?", BlushType.d1, color = c.onWall)
            }
            if (androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) {
                IconBtn("Rotate screen", BlushIcons.Rotate, {
                    hub.onRotation(if (com.blushstudio.draw.ui.isLandscape(ctx)) Rotation.PORTRAIT else Rotation.LANDSCAPE)
                }, tint = c.onWall)
            }
            Box {
                IconBtn(if (hub.reminderOn) "Turn daily reminder off" else "Turn daily reminder on", BlushIcons.Bell, { hub.onReminder(!hub.reminderOn) }, tint = c.onWall)
                if (hub.reminderOn) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(9.dp).clip(CircleShape).background(c.onWall))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(if (wide) Modifier.widthIn(max = 480.dp) else Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Btn("New drawing", onNew, Modifier.weight(1f), ButtonKind.OnWall, BlushIcons.Plus, height = 52.dp)
                Btn("Color a photo", onColorPhoto, Modifier.weight(1f), ButtonKind.OnWallQuiet, BlushIcons.Image, height = 52.dp)
            }
            Txt("Color a photo turns any picture into clean line art you can paint.", BlushType.t3, color = c.onWall2)
        }
    }
}

// ---------- today's doodle ----------

@Composable
private fun DayDot(letter: String, done: Boolean, today: Boolean, modifier: Modifier) {
    val c = Blush.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (done) c.acc else c.field)
                .then(if (today && !done) Modifier.border(2.dp, c.acc, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { if (done) BlushIcon(BlushIcons.Check, tint = c.onAcc, size = 16.dp) }
        Txt(letter, BlushType.t4, color = if (today) c.acc else c.ink2)
    }
}

@Composable
private fun DailyCard(days: Set<Long>, onStart: (String) -> Unit) {
    val today = Streak.today()
    val prompt = Prompts.forDay(today)
    val streak = Streak.current(days, today)
    val monday = today - (java.time.LocalDate.now().dayOfWeek.value - 1)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Txt(prompt, BlushType.d3)
                    Txt(if (today in days) "Done for today. Lovely." else if (streak == 0) "Draw something to start a streak" else I18n.f("%d day streak. Keep it going!", streak), BlushType.t3)
                }
                Btn("Start", { onStart(prompt) }, description = "Start today's doodle", kind = ButtonKind.Secondary)
            }
            Hairline()
            Row(Modifier.fillMaxWidth()) {
                I18n.weekdays().forEachIndexed { i, l -> DayDot(l, (monday + i) in days, monday + i == today, Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- works ----------

/** Thumbnails already decoded, so scrolling the gallery never waits on the disk twice. */
private val thumbCache = object : LruCache<String, ImageBitmap>(24 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = (value.width * value.height * 4) / 1024
}

private fun label(info: ProjectStore.Info): String {
    val kind = when {
        info.paper.isNotBlank() -> I18n.t(info.paper)
        info.page -> I18n.t("Page")
        else -> I18n.t("Full screen")
    }
    val date = DateTimeFormatter.ofPattern("d MMM", I18n.locale).format(Instant.ofEpochMilli(info.modified).atZone(ZoneId.systemDefault()))
    return "$kind · $date"
}

/** A drawing hung on the wall, with its label under it. */
@Composable
private fun WorkTile(store: ProjectStore, info: ProjectStore.Info, modifier: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    val c = Blush.colors
    val key = "${info.id}:${info.modified}"
    val thumb by produceState(thumbCache.get(key), key) {
        if (value == null) value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(store.thumbFile(info.id).path)?.asImageBitmap() }?.also { thumbCache.put(key, it) }
    }
    Column(modifier.card()) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.9f).background(c.field).pressable(info.name, onClick, onLongClick = onMenu).padding(Space.s),
            contentAlignment = Alignment.Center,
        ) {
            val t = thumb
            if (t != null) Image(t, null, Modifier.aspectRatio(t.width.toFloat() / t.height).border(1.dp, c.hair), contentScale = ContentScale.Fit)
            else BlushIcon(BlushIcons.Brush, tint = c.ink2, size = 28.dp)
        }
        Hairline()
        Row(Modifier.fillMaxWidth().padding(start = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = Space.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    if (info.favorite) BlushIcon(BlushIcons.HeartFilled, tint = c.acc, size = 14.dp)
                    Txt(info.name, BlushType.t2, maxLines = 1)
                }
                Txt(label(info), BlushType.t4, color = c.ink2, maxLines = 1)
            }
            IconBtn("More options", BlushIcons.More, onMenu, size = 44.dp, tint = c.ink2)
        }
    }
}

@Composable
private fun EmptyDrawings(onNew: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(Space.l), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            BlushIcon(BlushIcons.Brush, tint = Blush.colors.acc, size = 32.dp)
            Txt("No drawings yet", BlushType.d3)
            Txt("Start your first one. It saves by itself.", BlushType.t3, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Space.xxs))
            Btn("New drawing", onNew, icon = BlushIcons.Plus)
        }
    }
}

@Composable
fun HomeContent(
    wide: Boolean,
    store: ProjectStore,
    projects: List<ProjectStore.Info>,
    loaded: Boolean,
    hub: Hub,
    onNew: () -> Unit,
    onPaper: (Paper) -> Unit,
    onColorPhoto: () -> Unit,
    onOpen: (ProjectStore.Info) -> Unit,
    onMenu: (ProjectStore.Info) -> Unit,
    onSeeAll: () -> Unit,
) {
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val columns = if (screenW >= 1000) 4 else if (wide) 3 else 2
    val landscape = com.blushstudio.draw.ui.isLandscape(androidx.compose.ui.platform.LocalContext.current)
    ScreenScaffold(wide) {
        Wall(wide, hub, onNew, onColorPhoto)
        Section("Start with a size", action = "All sizes", onAction = onNew) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                // wider tiles with larger system text, so sizes stay on one line
                val tile = 112.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
                Papers.all.forEach { p -> PaperTile(p, landscape, Modifier.width(tile)) { onPaper(p) } }
            }
        }
        Section("Today's doodle") { DailyCard(hub.days, hub.onDaily) }
        if (loaded) {
            Section("Recent", action = if (projects.isNotEmpty()) "See all" else null, onAction = onSeeAll) {
                if (projects.isEmpty()) {
                    EmptyDrawings(onNew)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                        projects.take(if (columns == 2) 4 else columns).chunked(columns).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                row.forEach { p -> WorkTile(store, p, Modifier.weight(1f), { onMenu(p) }) { onOpen(p) } }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- gallery ----------

@Composable
fun GalleryContent(wide: Boolean, store: ProjectStore, projects: List<ProjectStore.Info>, onNew: () -> Unit, onOpen: (ProjectStore.Info) -> Unit, onMenu: (ProjectStore.Info) -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(projects, filter, query) {
        projects.filter { p ->
            (query.isBlank() || p.name.contains(query.trim(), ignoreCase = true)) && when (filter) {
                1 -> p.favorite
                2 -> p.page
                3 -> !p.page
                else -> true
            }
        }
    }
    val edge = if (wide) Space.xl else Space.m
    Box(Modifier.fillMaxSize().then(screenInsets(wide)), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 200.dp else 150.dp),
            modifier = Modifier.widthIn(max = 1200.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = edge, end = edge, top = Space.m, bottom = Space.xl),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.padding(bottom = Space.xxs)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt("Gallery", BlushType.d1)
                            Txt(I18n.n(projects.size, "%d drawing", "%d drawings"), BlushType.t3)
                        }
                        IconBtn("Search", if (searching) BlushIcons.Close else BlushIcons.Search, { searching = !searching; if (!searching) query = "" }, selected = searching)
                    }
                    if (searching) SearchField(query) { query = it }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        listOf("All", "Favorites", "Pages", "Full screen").forEachIndexed { i, n -> Chip(n, filter == i, { filter = i }) }
                    }
                }
            }
            if (projects.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { EmptyDrawings(onNew) }
            } else if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Txt("Nothing matches. Try another filter.", BlushType.t3, Modifier.padding(top = Space.m)) }
            } else {
                items(shown, key = { it.id }) { p -> WorkTile(store, p, Modifier, { onMenu(p) }) { onOpen(p) } }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = Blush.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(Corner.m)).background(c.field).padding(horizontal = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically,
    ) {
        BlushIcon(BlushIcons.Search, tint = c.ink2, size = 20.dp)
        BasicTextField(
            value = query, onValueChange = onChange, singleLine = true,
            textStyle = BlushType.t1.copy(color = c.ink), cursorBrush = SolidColor(c.acc),
            modifier = Modifier.weight(1f).focusRequester(focus),
            decorationBox = { inner -> if (query.isEmpty()) Txt("Search your drawings", BlushType.t1, color = c.ink2); inner() },
        )
    }
}

// ---------- profile ----------

@Composable
private fun Setting(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Txt(title, BlushType.t1)
        Segmented(options, selected, onSelect, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier.padding(vertical = Space.s), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(value, BlushType.d2)
        Txt(label, BlushType.t4, color = Blush.colors.ink2, maxLines = 1)
    }
}

@Composable
private fun Divider(height: Dp) = Box(Modifier.width(1.dp).height(height).background(Blush.colors.hair))

@Composable
fun ProfileContent(wide: Boolean, hub: Hub, drawings: Int) {
    val c = Blush.colors
    val badges = Badges.all(hub.days, drawings)
    ScreenScaffold(wide) {
        Txt("Profile", BlushType.d1)
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(c.wall), contentAlignment = Alignment.Center) {
                    if (hub.name.isBlank()) BlushIcon(BlushIcons.HeartFilled, tint = c.onWall, size = 28.dp)
                    else Txt(hub.name.take(1).uppercase(I18n.locale), BlushType.d2, color = c.onWall)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    BasicTextField(
                        value = hub.name, onValueChange = { hub.onName(it.take(24)) }, singleLine = true,
                        textStyle = BlushType.d2.copy(color = c.ink), cursorBrush = SolidColor(c.acc),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner -> if (hub.name.isEmpty()) Txt("Add your name", BlushType.d2, color = c.ink2); inner() },
                    )
                    Txt(I18n.f("Drawing since %d", hub.sinceYear), BlushType.t3)
                }
            }
            Hairline()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Stat("$drawings", "Drawings", Modifier.weight(1f))
                Divider(32.dp)
                Stat("${Streak.current(hub.days)}", "Day streak", Modifier.weight(1f))
                Divider(32.dp)
                Stat("${badges.count { it.unlocked }}", "Badges", Modifier.weight(1f))
            }
        }
        Section("Appearance") {
            Card(Modifier.fillMaxWidth()) {
                Setting("Theme", listOf("Light", "Dark", "Auto"), hub.themeMode, hub.onThemeMode)
                Hairline()
                val modes = listOf(Rotation.PORTRAIT, Rotation.LANDSCAPE, Rotation.AUTO)
                Setting("Screen rotation", listOf("Portrait", "Landscape", "Auto"), modes.indexOf(hub.rotation).coerceAtLeast(0)) { hub.onRotation(modes[it]) }
                Hairline()
                Setting("Language", listOf("English", "Türkçe"), if (hub.lang == "tr") 1 else 0) { hub.onLang(if (it == 1) "tr" else "en") }
            }
        }
        Section("Comfort") {
            Card(Modifier.fillMaxWidth()) {
                ListRow(BlushIcons.Brush, "Left-handed layout", note = "Moves the drawing buttons and menus to the other side") { Toggle(hub.comfort.leftHanded, { hub.comfort.onChange("left", it) }, "Left-handed layout") }
                Hairline()
                ListRow(BlushIcons.Move, "Reduce motion", note = "Fewer slides and bounces") { Toggle(hub.comfort.reduceMotion, { hub.comfort.onChange("motion", it) }, "Reduce motion") }
                Hairline()
                ListRow(BlushIcons.Sparkle, "Vibration feedback", note = "A tiny tick when you tap") { Toggle(hub.comfort.haptics, { hub.comfort.onChange("haptics", it) }, "Vibration feedback") }
                Hairline()
                ListRow(BlushIcons.Bell, "Daily reminder", note = "A nudge around 7 pm, only if you haven't drawn yet") { Toggle(hub.reminderOn, hub.onReminder, "Daily reminder") }
            }
        }
        Section("Help") {
            Card(Modifier.fillMaxWidth()) {
                ListRow(BlushIcons.Sparkle, "Gestures & tips", onClick = hub.onTips)
                Hairline()
                ListRow(BlushIcons.HeartFilled, "Watch the tutorial", onClick = hub.onTour)
            }
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
        Txt("Blush $version", BlushType.t3, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}
