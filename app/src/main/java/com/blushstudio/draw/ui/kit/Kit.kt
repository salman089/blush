package com.blushstudio.draw.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import kotlin.math.roundToInt

/** Comfort settings every control listens to. */
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalHaptics = staticCompositionLocalOf { true }

// ---------- surfaces ----------

/** Something that floats over the canvas or the page: one shadow in light, a hairline in dark (shadows vanish there). */
@Composable
fun Modifier.panel(shape: Shape = RoundedCornerShape(Corner.l)): Modifier {
    val c = Blush.colors
    return this
        .shadow(if (c.dark) 16.dp else 12.dp, shape, ambientColor = c.shadow, spotColor = c.shadow)
        .clip(shape)
        .background(c.surface)
        .then(if (c.dark) Modifier.border(1.dp, c.hair, shape) else Modifier)
}

/** Something that rests on the page: a hairline, no shadow. */
@Composable
fun Modifier.card(shape: Shape = RoundedCornerShape(Corner.m)): Modifier {
    val c = Blush.colors
    return this.clip(shape).background(c.surface).border(1.dp, c.hair, shape)
}

@Composable
fun Card(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Corner.m), content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.card(shape), content = content)
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Blush.colors.hair))
}

// ---------- press ----------

/** Click with a visible pressed state and a short vibration. Clip to the control's shape *before* calling this. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressable(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    role: Role = Role.Button,
    enabled: Boolean = true,
    isSelected: Boolean? = null,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHaptics.current
    val tint = Blush.colors.ink
    return this
        .semantics {
            contentDescription = I18n.t(label)
            if (isSelected != null) selected = isSelected
        }
        .combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            role = role,
            onLongClick = onLongClick?.let { lc -> { if (haptics) Haptics.click(); lc() } },
            onClick = { if (haptics) Haptics.tick(); onClick() },
        )
        .drawWithContent {
            drawContent()
            if (pressed) drawRect(tint.copy(alpha = 0.10f))
        }
}

// ---------- buttons ----------

/** A square icon button, 48 dp unless told otherwise. [selected] shows the accent tint behind it. */
@Composable
fun IconBtn(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    tint: Color = Color.Unspecified,
    onLongClick: (() -> Unit)? = null,
) {
    val c = Blush.colors
    val bg by animateColorAsState(if (selected) c.accSoft else Color.Transparent, tween(150), label = "iconBg")
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(Corner.m))
            .background(bg)
            .pressable(label, onClick, onLongClick, enabled = enabled, isSelected = selected)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f },
        contentAlignment = Alignment.Center,
    ) {
        BlushIcon(icon, tint = if (tint != Color.Unspecified) tint else if (selected) c.acc else c.ink)
    }
}

/** A single icon button floating on its own over the canvas. */
@Composable
fun FloatingBtn(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, mirrored: Boolean = false) {
    Box(
        modifier.size(48.dp).panel(RoundedCornerShape(Corner.m)).pressable(label, onClick),
        contentAlignment = Alignment.Center,
    ) { BlushIcon(icon, Modifier.graphicsLayer { scaleX = if (mirrored) -1f else 1f }) }
}

enum class ButtonKind { Primary, Secondary, Quiet, Danger, OnWall, OnWallQuiet }

/** The one button shape of the app: 48 dp high, medium corners. [description] is the spoken name when it differs from [text]. */
@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    icon: ImageVector? = null,
    description: String = text,
    height: Dp = 48.dp,
) {
    val c = Blush.colors
    val shape = RoundedCornerShape(Corner.m)
    val bg = when (kind) {
        ButtonKind.Primary -> c.acc
        ButtonKind.Secondary -> c.field
        ButtonKind.Quiet -> Color.Transparent
        ButtonKind.Danger -> c.danger
        ButtonKind.OnWall -> c.onWall
        ButtonKind.OnWallQuiet -> c.onWall.copy(alpha = 0.14f)
    }
    val fg = when (kind) {
        ButtonKind.Primary -> c.onAcc
        ButtonKind.Danger -> if (c.dark) Color(0xFF410E0B) else Color.White
        ButtonKind.Quiet -> c.acc
        ButtonKind.OnWall -> c.wall
        ButtonKind.OnWallQuiet -> c.onWall
        ButtonKind.Secondary -> c.ink
    }
    Row(
        modifier.heightIn(min = height).clip(shape).background(bg).pressable(description, onClick).padding(horizontal = Space.m, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) BlushIcon(icon, tint = fg, size = 20.dp)
        Txt(text, BlushType.t2, color = fg, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** A selectable filter or option. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = Blush.colors
    val shape = RoundedCornerShape(Corner.s)
    Row(
        modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(if (selected) c.accSoft else c.field)
            .then(if (selected) Modifier.border(1.5.dp, c.acc, shape) else Modifier)
            .pressable(text, onClick, role = Role.Tab, isSelected = selected)
            .padding(horizontal = Space.s, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) BlushIcon(icon, tint = if (selected) c.acc else c.ink, size = 18.dp)
        Txt(text, BlushType.t2, color = if (selected) c.acc else c.ink, maxLines = 1)
    }
}

/** A row of options sharing one track: tap one, or press and slide across them. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Blush.colors
    SlideSelector(
        count = options.size, selected = selected, onSelect = onSelect, labels = options,
        modifier = modifier.height(48.dp).clip(RoundedCornerShape(Corner.m)).background(c.field).padding(Space.xxs),
        indicator = { Box(it.shadow(1.dp, RoundedCornerShape(Corner.s)).clip(RoundedCornerShape(Corner.s)).background(c.surface)) },
    ) { i, hot ->
        Txt(options[i], BlushType.t2, Modifier.padding(horizontal = Space.xxs), color = if (hot) c.acc else c.ink2, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier) {
    val c = Blush.colors
    val haptics = LocalHaptics.current
    val x by animateDpAsState(if (checked) 24.dp else 4.dp, tween(160), label = "toggle")
    val track by animateColorAsState(if (checked) c.acc else c.field, tween(160), label = "track")
    Box(
        modifier
            .size(52.dp, 48.dp)
            .semantics { contentDescription = I18n.t(label) }
            .toggleable(value = checked, role = Role.Switch, indication = null, interactionSource = remember { MutableInteractionSource() }, onValueChange = { v -> if (haptics) Haptics.click(); onChange(v) })
            .pointerInput(checked) {
                detectHorizontalDragGestures { change, _ ->
                    val on = change.position.x > size.width / 2f
                    if (on != checked) onChange(on)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.size(52.dp, 32.dp).clip(CircleShape).background(track).then(if (checked) Modifier else Modifier.border(1.5.dp, c.ink2.copy(alpha = .5f), CircleShape)))
        Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(if (checked) c.onAcc else c.ink2))
    }
}

/** A slider from 0 to 1. Tap anywhere on it or drag sideways. */
@Composable
fun BlushSlider(value: Float, onValueChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier) {
    val c = Blush.colors
    var widthPx by remember { mutableIntStateOf(1) }
    val update by rememberUpdatedState(onValueChange)
    val knob = 24.dp
    Box(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                contentDescription = I18n.t(label)
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { update(it.coerceIn(0f, 1f)); true }
            }
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                val pad = knob.toPx() / 2
                detectTapGestures { update(((it.x - pad) / (widthPx - pad * 2)).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                val pad = knob.toPx() / 2
                detectHorizontalDragGestures { change, _ -> change.consume(); update(((change.position.x - pad) / (widthPx - pad * 2)).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.padding(horizontal = knob / 2).fillMaxWidth().height(4.dp).clip(CircleShape).background(c.hair))
        Box(
            Modifier.padding(horizontal = knob / 2).fillMaxWidth().height(4.dp)
                .graphicsLayer { scaleX = value.coerceIn(0f, 1f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                .background(c.acc),
        )
        Box(
            Modifier
                .offset { IntOffset((value.coerceIn(0f, 1f) * (widthPx - knob.toPx())).roundToInt(), 0) }
                .size(knob)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
                .border(6.dp, c.acc, CircleShape),
        )
    }
}

/** Name and value on one line, the slider under them: room for long (Turkish) names. */
@Composable
fun SliderRow(label: String, valueText: String, value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt(label, BlushType.t2, Modifier.weight(1f), maxLines = 1)
            Txt(valueText, BlushType.t3, maxLines = 1)
        }
        BlushSlider(value, onValueChange, label)
    }
}

// ---------- rows and headers ----------

/** An icon, a title with an optional note, and something at the end. The whole row is pressable when [onClick] is given. */
@Composable
fun ListRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    onClick: (() -> Unit)? = null,
    tint: Color = Color.Unspecified,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Blush.colors
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(title, onClick) else Modifier)
            .heightIn(min = 56.dp).padding(horizontal = Space.m, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        BlushIcon(icon, tint = if (tint != Color.Unspecified) tint else c.acc, size = 22.dp)
        Column(Modifier.weight(1f)) {
            Txt(title, BlushType.t1, color = if (tint != Color.Unspecified) tint else c.ink)
            if (note != null) Txt(note, BlushType.t3)
        }
        if (trailing != null) trailing()
        else if (onClick != null) BlushIcon(BlushIcons.Chevron, tint = c.ink2, size = 18.dp)
    }
}

/** A section: its title, an optional action on the right, then the content. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt(title, BlushType.d3, Modifier.weight(1f))
            if (action != null) {
                if (onAction != null) Btn(action, onAction, kind = ButtonKind.Quiet, height = 40.dp)
                else Txt(action, BlushType.t3)
            }
        }
        content()
    }
}

/**
 * A dimmed backdrop with a panel in the middle (wide screens) or at the bottom (phones). Tapping outside closes it.
 * The panel rises into place; with reduced motion it simply appears.
 */
@Composable
fun Sheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, bottom: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val calm = LocalReduceMotion.current
    val shown = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
    val scrim = Blush.colors.scrim
    val dismiss by rememberUpdatedState(onDismiss)
    Box(
        modifier.fillMaxSize()
            .drawBehind { drawRect(scrim, alpha = shown.value) }
            .pointerInput(Unit) { detectTapGestures { dismiss() } },
    ) {
        Box(
            Modifier.matchParentSize().graphicsLayer {
                alpha = shown.value.coerceIn(0f, 1f)
                translationY = (1f - shown.value) * (if (bottom) 80.dp else 24.dp).toPx()
            },
            contentAlignment = if (bottom) Alignment.BottomCenter else Alignment.Center,
            content = content,
        )
    }
}
