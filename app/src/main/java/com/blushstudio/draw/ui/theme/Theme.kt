package com.blushstudio.draw.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blushstudio.draw.R

/*
 * The design system: a small private gallery. Her drawings are the hung works; the interface is quiet wall and labels.
 * Solid surfaces only (no blur, no glass), one deep madder "wall" colour, one type family, and a 4 / 8 spacing scale.
 */

/** Spacing scale. Everything on screen is built from these. */
object Space {
    val xxs = 4.dp
    val xs = 8.dp
    val s = 12.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

/** Corner scale: small controls, cards and rows, floating panels and sheets. */
object Corner {
    val s = 10.dp
    val m = 14.dp
    val l = 20.dp
}

@Immutable
class BlushColors(
    val dark: Boolean,
    /** the gallery floor and walls: the app's background */
    val bg: Color,
    /** cards, rows, toolbars, sheets */
    val surface: Color,
    /** a quieter second surface: inputs, tracks, wells */
    val field: Color,
    /** hairlines and borders */
    val hair: Color,
    val ink: Color,
    val ink2: Color,
    /** the madder accent: primary actions, selection, state */
    val acc: Color,
    val onAcc: Color,
    /** a tint of the accent behind a selected item */
    val accSoft: Color,
    /** the deep painted wall used for the one committed block on a screen */
    val wall: Color,
    val onWall: Color,
    val onWall2: Color,
    val danger: Color,
    val scrim: Color,
    val shadow: Color,
    /** the desk around a page that has edges (A4, A5, …) */
    val surround: Color,
) {
    /** The drawing paper is always white. */
    val paper: Color get() = Color.White
    /** translucent fill for pressed states and empty tracks */
    val fill: Color get() = ink.copy(alpha = 0.08f)
}

val LightColors = BlushColors(
    dark = false,
    bg = Color(0xFFF6F4F5), surface = Color(0xFFFFFFFF), field = Color(0xFFEFEBED), hair = Color(0xFFE3DDE0),
    ink = Color(0xFF1B1418), ink2 = Color(0xFF5F5159),
    acc = Color(0xFFA81D53), onAcc = Color(0xFFFFFFFF), accSoft = Color(0xFFF9E4EC),
    wall = Color(0xFF6B1136), onWall = Color(0xFFFFF5F8), onWall2 = Color(0xFFF0C3D4),
    danger = Color(0xFFB3261E), scrim = Color(0x80140A0F), shadow = Color(0xE6200C15), surround = Color(0xFFDDD7DA),
)

val DarkColors = BlushColors(
    dark = true,
    bg = Color(0xFF131013), surface = Color(0xFF1F1B1F), field = Color(0xFF2A252A), hair = Color(0xFF383137),
    ink = Color(0xFFF5EFF2), ink2 = Color(0xFFBFB2B9),
    acc = Color(0xFFF27AA5), onAcc = Color(0xFF38071A), accSoft = Color(0xFF45202F),
    wall = Color(0xFF55102D), onWall = Color(0xFFFFF0F5), onWall2 = Color(0xFFE8B3C8),
    danger = Color(0xFFFFB4AB), scrim = Color(0xB3060305), shadow = Color(0x99000000), surround = Color(0xFF2C272B),
)

val LocalBlush = staticCompositionLocalOf { LightColors }

object Blush {
    val colors: BlushColors
        @Composable get() = LocalBlush.current
}

@Composable
fun BlushTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBlush provides if (dark) DarkColors else LightColors, content = content)
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) = Font(
    resId = res,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** One family (Plus Jakarta Sans, OFL, variable). Rank is carried by size and weight. */
object BlushType {
    val ui: FontFamily = FontFamily(
        variable(R.font.plus_jakarta_sans, 400),
        variable(R.font.plus_jakarta_sans, 500),
        variable(R.font.plus_jakarta_sans, 600),
        variable(R.font.plus_jakarta_sans, 700),
        variable(R.font.plus_jakarta_sans, 800),
    )

    private val trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    private fun style(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
        fontFamily = ui, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp, lineHeightStyle = trim,
    )

    /** screen titles */
    val d1 = style(30, 36, FontWeight.ExtraBold, -0.6f)
    /** big statements and sheet titles */
    val d2 = style(24, 30, FontWeight.Bold, -0.4f)
    /** section titles */
    val d3 = style(18, 24, FontWeight.Bold, -0.2f)
    /** a single very large number */
    val d4 = style(52, 56, FontWeight.ExtraBold, -1.2f)
    /** row titles and buttons */
    val t1 = style(16, 22, FontWeight.SemiBold)
    /** controls */
    val t2 = style(14, 20, FontWeight.SemiBold)
    /** supporting text (drawn in the secondary ink) */
    val t3 = style(13, 19, FontWeight.Medium)
    /** small labels under icons and on tiles */
    val t4 = style(11, 15, FontWeight.SemiBold, 0.1f)
}

@Composable
fun Txt(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val c = Blush.colors
    val resolved = when {
        color != Color.Unspecified -> color
        style == BlushType.t3 -> c.ink2
        else -> c.ink
    }
    BasicText(
        text = com.blushstudio.draw.ui.I18n.t(text),
        modifier = modifier,
        style = style.copy(color = resolved, textAlign = textAlign ?: TextAlign.Unspecified),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
