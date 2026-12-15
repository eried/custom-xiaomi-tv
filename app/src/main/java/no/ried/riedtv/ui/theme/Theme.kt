package no.ried.riedtv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import no.ried.riedtv.R

object RiedColors {
    val Ink = Color(0xFFEEF2F4)
    val Dim = Color(0xFF98A6AD)
    val Glass = Color(0xFF080E14).copy(alpha = 0.58f)
    val Glass2 = Color.White.copy(alpha = 0.10f)
    val Green = Color(0xFF5DFFB0)
    val Teal = Color(0xFF3FD6D0)
    val Violet = Color(0xFFB07CFF)
    val Red = Color(0xFFFF4B55)
    val TvGradient = Brush.linearGradient(listOf(Green, Teal, Violet))
}

/**
 * One focus style for everything: an aurora-gradient ring (green → teal → violet) just outside the shape.
 * White tiles (Netflix, YouTube…) stay readable because the ring is coloured, not white.
 */
object RiedFocus {
    val Ring = Brush.linearGradient(listOf(RiedColors.Green, RiedColors.Teal, RiedColors.Violet))
    val Shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    fun border(shape: androidx.compose.ui.graphics.Shape = Shape, width: Dp = 4.dp) =
        androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(width, Ring), inset = -width, shape = shape)
}

/**
 * Aurora glow around the focused element: fades in when focus arrives (≈250 ms), then "breathes" slowly
 * while focus stays. Drawn as soft concentric rounded-rect rings (no platform shadow → no square artifacts).
 */
@Composable
fun Modifier.focusGlow(focused: Boolean, corner: Dp = 16.dp): Modifier {
    // Only the focused element animates, and values are read in the draw phase only (no recomposition per frame).
    val on = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val breath = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0.55f) }
    androidx.compose.runtime.LaunchedEffect(focused) {
        if (focused) {
            // Cursor stays snappy: nothing happens until the selection rests ~0.9 s, then the glow fades in
            // slowly from zero (1.2 s) and only afterwards starts a gentle breathing — no pop.
            kotlinx.coroutines.delay(900)
            breath.snapTo(1f)
            on.animateTo(1f, androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            while (true) {
                breath.animateTo(0.6f, androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                breath.animateTo(1f, androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
        } else {
            on.snapTo(0f) // cancelled instantly when the cursor moves on
        }
    }
    return this.drawBehind {
        val o = on.value
        if (o <= 0.01f) return@drawBehind
        val b = breath.value
        val spread = (6f + 4f * b).dp.toPx() // small halo
        val rings = 6
        val step = spread / rings
        for (i in 1..rings) {
            val grow = step * i
            val a = o * b * 0.12f * (1f - i / (rings + 1f)) // faint
            drawRoundRect(
                color = (if (i % 2 == 0) RiedColors.Green else RiedColors.Teal).copy(alpha = a),
                topLeft = androidx.compose.ui.geometry.Offset(-grow, -grow),
                size = androidx.compose.ui.geometry.Size(size.width + 2 * grow, size.height + 2 * grow),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner.toPx() + grow),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = step * 1.2f),
            )
        }
    }
}

@OptIn(ExperimentalTextApi::class)
object RiedFonts {
    private fun orbitron(w: Int) = Font(
        R.font.orbitron, FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)),
    )
    val Display = FontFamily(orbitron(500), orbitron(700), orbitron(900))
    val Ui = FontFamily(
        Font(R.font.rajdhani_medium, FontWeight.Medium),
        Font(R.font.rajdhani_semibold, FontWeight.SemiBold),
        Font(R.font.rajdhani_bold, FontWeight.Bold),
    )
}

/**
 * The UI is authored on a 1920x1080 canvas (1 dp = 1 design px, like the mockup).
 * The box reports density 2.0, so we override density from the real screen width.
 */
@Composable
fun RiedTheme(content: @Composable () -> Unit) {
    val widthPx = LocalContext.current.resources.displayMetrics.widthPixels.coerceAtLeast(1)
    CompositionLocalProvider(LocalDensity provides Density(density = widthPx / 1920f, fontScale = 1f)) {
        MaterialTheme(
            colorScheme = darkColorScheme(background = Color.Black, onBackground = RiedColors.Ink, surface = Color.Black),
            content = content,
        )
    }
}
