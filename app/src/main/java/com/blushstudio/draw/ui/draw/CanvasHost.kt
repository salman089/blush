package com.blushstudio.draw.ui.draw

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.blushstudio.draw.canvas.CanvasView
import com.blushstudio.draw.canvas.ShapePen
import com.blushstudio.draw.ui.theme.Blush

/**
 * Hosts the drawing view and keeps it in sync with Compose state (theme, guide, layers, fit area).
 * [page] = the drawing has edges (A4, A5, a photo); the four numbers are the area a page is fitted into, in pixels.
 */
@Composable
fun CanvasHost(st: DrawState, page: Boolean, left: Float, top: Float, right: Float, bottom: Float, onBlocked: () -> Unit, onNothingErased: () -> Unit, modifier: Modifier = Modifier) {
    val c = Blush.colors
    val blocked by rememberUpdatedState(onBlocked)
    val nothing by rememberUpdatedState(onNothingErased)
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            CanvasView(ctx).apply {
                engine = st.engine
                bounded = page
                paramsProvider = { st.params() }
                st.engine.onStrokeCommitted = { if (!st.eraser) st.pushRecent(st.color) }
                st.engine.onNothingErased = { nothing() }
                onEyedrop = { argb, done ->
                    st.choose(Color(argb or (0xFF shl 24)))
                    if (done) st.eyedropper = false
                }
                onAxisChange = { st.axis = it }
                onFill = { x, y -> st.onFill?.invoke(x, y) }
                onLasso = { st.onLasso(it) }
                onSelect = { x, y, reach -> st.onSelect?.invoke(x, y, reach) }
                onTouchStart = { st.closeToolPanel() }
                onPenShape = { if (!st.penShape(it)) st.say?.invoke(com.blushstudio.draw.ui.I18n.t("There are too many layers. Merge or delete some first.")) }
                st.visibleCentre = { visibleCentre() }
                this.onBlocked = { blocked() }
                onScale = { st.viewScale = it }
                st.floatCommit = { commitFloat() }
                st.floatCancel = { cancelFloat() }
                onFourFingerTap = { st.fullscreen = !st.fullscreen; st.fitTick++ }
            }
        },
        update = { v ->
            v.eyedropper = st.eyedropper
            v.fillMode = st.fill
            v.lassoMode = st.lasso
            v.selectMode = st.selecting
            v.adjust = if (st.adjusting) st.adjustMatrix() else null
            v.valuesMode = st.valuesMode
            v.stampBitmap = if (st.stamp) st.stampBitmap else null
            v.stampSize = { (80f + st.size * 500f) * maxOf(st.engine.width, st.engine.height) / 3200f }
            v.shapeProvider = if (st.tool == Tool.Shape && !st.stamp && st.shapeMode == 2) ({ st.shapeOptions() }) else null
            v.penProvider = if (st.penOn) ({ ShapePen(st.shapeMode == 0, st.color.toArgb(), st.shapeLine) }) else null
            v.reference = if (st.refOn) st.reference else null
            v.refGhost = st.refGhost
            v.refAlpha = st.refAlpha
            v.radial = st.radial
            v.setSurround(c.surround.toArgb())
            v.setFitInsets(left, top, right, bottom)
            v.mirrored = st.flipped
            if (st.fitTick != v.fitTick) { v.fitTick = st.fitTick; v.fit() }
            v.guide = st.guide
            v.axis = st.axis
            // read everything the picture depends on so a change redraws the view
            st.engine.version
            st.engine.layers.forEach { it.opacity; it.visible; it.blend }
            v.invalidate()
        },
    )
}
