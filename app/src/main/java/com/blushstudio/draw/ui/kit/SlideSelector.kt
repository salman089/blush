package com.blushstudio.draw.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.ui.I18n
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Options side by side (or stacked) with a solid marker behind the chosen one. Tap an option and the marker glides there;
 * press and slide and it follows the finger, ticking over each option; let go on the one you want.
 *
 * [indicator] draws the marker into the modifier it is given. [item] draws one option; `hot` is true for the option the marker
 * is on (or under the finger). Padding and background belong on [modifier].
 */
@Composable
fun SlideSelector(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    labels: List<String> = emptyList(),
    indicator: @Composable (Modifier) -> Unit,
    item: @Composable (index: Int, hot: Boolean) -> Unit,
) {
    val calm = LocalReduceMotion.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    val marker = remember { Animatable(selected.toFloat()) }
    var hot by remember { mutableIntStateOf(selected) }
    var pressed by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(IntSize(1, 1)) }
    val glide = if (calm) tween<Float>(0) else spring<Float>(dampingRatio = 0.86f, stiffness = 500f)

    LaunchedEffect(selected) {
        hot = selected
        if (!pressed) marker.animateTo(selected.toFloat(), glide)
    }

    Box(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { box = it }
                .pointerInput(count, vertical) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        down.consume()
                        val length = (if (vertical) size.height else size.width).toFloat()
                        val cell = length / count
                        fun along(x: Float, y: Float) = if (vertical) y else x
                        fun at(p: Float) = (p / cell).toInt().coerceIn(0, count - 1)
                        pressed = true
                        val start = along(down.position.x, down.position.y)
                        var index = at(start)
                        hot = index
                        if (haptics) Haptics.tick()
                        scope.launch { marker.animateTo(index.toFloat(), glide) }
                        var dragging = false
                        var cancelled = false
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null) { cancelled = true; break }
                            if (!ch.pressed) { ch.consume(); break }
                            val p = along(ch.position.x, ch.position.y)
                            if (!dragging && abs(p - start) > 10.dp.toPx()) dragging = true
                            if (dragging) {
                                scope.launch { marker.snapTo((p / cell - 0.5f).coerceIn(0f, count - 1f)) }
                                index = at(p)
                                if (index != hot) { hot = index; if (haptics) Haptics.tick() }
                            }
                            ch.consume()
                        }
                        pressed = false
                        val end = if (cancelled) current else index
                        hot = end
                        scope.launch { marker.animateTo(end.toFloat(), glide) }
                        if (!cancelled && end != current) select(end)
                    }
                },
        ) {
            val share = 1f / count
            indicator(
                (if (vertical) Modifier.fillMaxWidth().fillMaxHeight(share) else Modifier.fillMaxHeight().fillMaxWidth(share))
                    .graphicsLayer {
                        val cell = (if (vertical) box.height else box.width).toFloat() / count
                        if (vertical) translationY = marker.value * cell else translationX = marker.value * cell
                    },
            )
            fun semanticsFor(i: Int) = Modifier.semantics {
                role = Role.Tab
                this.selected = i == selected
                labels.getOrNull(i)?.let { contentDescription = I18n.t(it) }
                onClick { select(i); true }
            }
            if (vertical) {
                Column(Modifier.fillMaxSize()) {
                    repeat(count) { i -> Box(Modifier.weight(1f).fillMaxWidth().then(semanticsFor(i)), contentAlignment = Alignment.Center) { item(i, (if (pressed) hot else selected) == i) } }
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    repeat(count) { i -> Box(Modifier.weight(1f).fillMaxHeight().then(semanticsFor(i)), contentAlignment = Alignment.Center) { item(i, (if (pressed) hot else selected) == i) } }
                }
            }
        }
    }
}
