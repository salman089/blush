package com.blushstudio.draw.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.LocalReduceMotion
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt

/** A short hello when the app opens: the mark and the name on the painted wall, then the room appears. */
@Composable
fun Splash(onDone: () -> Unit) {
    val calm = LocalReduceMotion.current
    val c = Blush.colors
    val inside = remember { Animatable(if (calm) 1f else 0f) }
    val out = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        inside.animateTo(1f, tween(if (calm) 0 else 280, easing = FastOutSlowInEasing))
        kotlinx.coroutines.delay(320)
        out.animateTo(0f, tween(if (calm) 80 else 220))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = out.value }.background(c.wall).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.graphicsLayer { alpha = inside.value; translationY = (1f - inside.value) * 12.dp.toPx() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Box(Modifier.size(88.dp).clip(RoundedCornerShape(Corner.l)).background(c.onWall), contentAlignment = Alignment.Center) {
                BlushIcon(BlushIcons.HeartFilled, tint = c.wall, size = 44.dp)
            }
            Txt("Blush", BlushType.d1, color = c.onWall)
        }
    }
}
