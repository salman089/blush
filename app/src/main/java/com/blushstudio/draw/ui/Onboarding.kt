package com.blushstudio.draw.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Btn
import com.blushstudio.draw.ui.kit.ButtonKind
import com.blushstudio.draw.ui.kit.Card
import com.blushstudio.draw.ui.kit.Hairline
import com.blushstudio.draw.ui.kit.IconBtn
import com.blushstudio.draw.ui.kit.Section
import com.blushstudio.draw.ui.kit.Segmented
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlinx.coroutines.launch

private const val PAGES = 5

@Composable
private fun Mark(icon: ImageVector) {
    val c = Blush.colors
    Box(Modifier.size(104.dp).clip(RoundedCornerShape(Corner.l)).background(c.wall), contentAlignment = Alignment.Center) { BlushIcon(icon, tint = c.onWall, size = 48.dp) }
}

@Composable
private fun Words(title: String, body: String) {
    Spacer(Modifier.height(Space.xl))
    Txt(title, BlushType.d2, textAlign = TextAlign.Center)
    Spacer(Modifier.height(Space.s))
    Txt(body, BlushType.t1.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), textAlign = TextAlign.Center, color = Blush.colors.ink2)
}

/** First-run tutorial: five short pages with little animations. Skip at any time; it can be watched again from Profile. */
@Composable
fun Onboarding(initialName: String, onLang: (String) -> Unit, onDone: (String) -> Unit) {
    val c = Blush.colors
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    val last = pager.currentPage == PAGES - 1
    // system Back steps back through the pages, and skips from the first one
    BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onDone(name) }
    Box(Modifier.fillMaxSize().background(c.bg).pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.fillMaxSize().padding(horizontal = Space.l, vertical = Space.m), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (!last) Btn("Skip", { onDone(name) }, kind = ButtonKind.Quiet)
            }
            HorizontalPager(pager, Modifier.weight(1f).widthIn(max = 520.dp)) { page ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when (page) {
                            0 -> {
                                Mark(BlushIcons.HeartFilled)
                                Words("Welcome to Blush", "Your own little studio. Everything you draw saves by itself.")
                                Spacer(Modifier.height(Space.l))
                                Segmented(listOf("English", "Türkçe"), if (I18n.isTr) 1 else 0, { onLang(if (it == 1) "tr" else "en") }, Modifier.widthIn(max = 300.dp).fillMaxWidth())
                            }
                            1 -> {
                                MirrorDemo()
                                Words("Draw one side, get both", "Tap Mirror at the top to switch it on. Hold it to choose other guides: face, radial, quadrant.")
                            }
                            2 -> {
                                GestureDemo()
                                Words("Your fingers know the shortcuts", "Two fingers tap: undo. Three fingers tap: redo. Four fingers tap: full screen. Pinch and twist to move the page.")
                            }
                            3 -> {
                                ToolsDemo()
                                Words("Every tool has its own settings", "Eraser and Shapes open their sizes as soon as you tap them. Tap Brush again for brush settings.")
                            }
                            else -> {
                                Mark(BlushIcons.Sparkle)
                                Words("What should I call you?", "Only used to say hello. It stays on this device.")
                                Spacer(Modifier.height(Space.l))
                                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(Corner.m)).background(c.field).padding(horizontal = Space.m, vertical = Space.m), contentAlignment = Alignment.Center) {
                                    BasicTextField(
                                        value = name, onValueChange = { name = it.take(24) }, singleLine = true,
                                        textStyle = BlushType.t1.copy(color = c.ink, textAlign = TextAlign.Center), cursorBrush = SolidColor(c.acc),
                                        modifier = Modifier.fillMaxWidth(),
                                        decorationBox = { inner ->
                                            Box(contentAlignment = Alignment.Center) {
                                                if (name.isEmpty()) Txt("Your name (optional)", BlushType.t1, color = c.ink2)
                                                inner()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(vertical = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                repeat(PAGES) { i ->
                    val col by animateColorAsState(if (i == pager.currentPage) c.acc else c.hair, label = "dot")
                    Box(Modifier.width(if (i == pager.currentPage) 24.dp else 8.dp).height(8.dp).clip(CircleShape).background(col))
                }
            }
            Btn(if (last) "Let's draw" else "Next", {
                if (last) onDone(name) else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }, Modifier.widthIn(max = 420.dp).fillMaxWidth(), height = 56.dp)
        }
    }
}

private class Tip(val head: String, val body: String)

private val gestures = listOf(
    Tip("Two-finger tap", "Undo the last thing you did."),
    Tip("Three-finger tap", "Redo it."),
    Tip("Four-finger tap", "Full screen, with only the page. Tap again to come back."),
    Tip("Pinch and twist", "Zoom and move with two fingers. Pages with edges can be turned too. \"Fit to screen\" in the … menu brings it back."),
    Tip("Hold at the end of a line", "Shape Snap: a wobbly line straightens, a loop becomes a circle."),
    Tip("Pen and fingers", "Once your pen touches the screen, fingers only move the page, so your palm never draws."),
    Tip("Pen eraser or side button", "Erases while you hold it."),
)

private val tips = listOf(
    Tip("Tools", "Eraser and Shapes open their settings at once: eraser size, shape and style. Tap Brush again for brush size."),
    Tip("Shapes", "Drag from one corner to the other. Cut out removes that shape from your drawing."),
    Tip("Shape pen", "Draw a loop and it fills with your color. Drag its dots to change the shape, or tap it later to change it again."),
    Tip("Ready parts", "In the Shapes panel: faces, eyes, lips and hair you can reshape."),
    Tip("Select and stretch", "Tap a shape to pick it up. Drag a side handle to make it wider or taller, a corner to resize it."),
    Tip("Colors", "Tap the color circle for black, white, every color in light and very dark shades, and a color wheel."),
    Tip("Mirror", "Tap Mirror to switch it on or off. Hold it for vertical, horizontal, quadrant, radial and face guides. Drag the little handle on the page to move the line."),
    Tip("Stickers and stamps", "Outline stickers have an empty middle for you to color. Tap one to place it, then drag, pinch and turn."),
    Tip("Reference image", "Pick a photo to trace over, or keep it in a corner while you draw. It is never saved into your drawing."),
    Tip("Time-lapse", "Every drawing records itself. Watch it from the … menu and save it as a video."),
    Tip("Export", "The … menu exports PNG, JPEG, transparent PNG or a layered PSD, and sends to WhatsApp or Instagram."),
)

@Composable
private fun TipList(title: String, list: List<Tip>) {
    Section(title) {
        Card(Modifier.fillMaxWidth()) {
            list.forEachIndexed { i, t ->
                if (i > 0) Hairline()
                Column(Modifier.fillMaxWidth().padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Txt(t.head, BlushType.t1)
                    Txt(t.body, BlushType.t3)
                }
            }
        }
    }
}

/** A list of gestures and little tricks. */
@Composable
fun TipsScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Blush.colors.bg).pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 680.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.m, vertical = Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt("Gestures & tips", BlushType.d2, Modifier.weight(1f))
                IconBtn("Close", BlushIcons.Close, onClose)
            }
            TipList("Gestures", gestures)
            TipList("Good to know", tips)
        }
    }
}
