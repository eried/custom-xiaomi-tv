package no.ried.riedtv.ui.intro

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.sp
import no.ried.riedtv.ui.home.Logo
import kotlin.math.PI

/** Play the intro once per device boot. */
fun shouldPlayIntro(currentBootCount: Int, lastShownBootCount: Int?): Boolean = currentBootCount != lastShownBootCount

/** When the logo starts flying to the corner: never before 2.5 s, never after 6 s, otherwise as soon as data is ready. */
fun flyAtMs(readyAtMs: Long?): Long = readyAtMs?.coerceIn(2500, 6000) ?: 6000

private const val FLY_MS = 750f
private val FlyEasing = CubicBezierEasing(0.7f, 0f, 0.2f, 1f)

private fun ramp(t: Long, from: Long, to: Long): Float = ((t - from).toFloat() / (to - from)).coerceIn(0f, 1f)

/**
 * Black screen → "RIED" fades in → "TV" ignites and pulses while data loads → logo flies into the
 * top-bar slot [target] (bounds of the resting logo in root coordinates). Any key skips to the fly.
 */
@Composable
fun BootIntro(ready: Boolean, target: Rect?, onFinished: () -> Unit) {
    val readyState by rememberUpdatedState(ready)
    val finish by rememberUpdatedState(onFinished)
    var t by remember { mutableLongStateOf(0L) }
    var readyAt by remember { mutableStateOf<Long?>(null) }
    var flyStart by remember { mutableStateOf<Long?>(null) }
    var skipped by remember { mutableStateOf(false) }
    var selfBounds by remember { mutableStateOf<Rect?>(null) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        // Cold start / boot is janky: start the timeline only once two consecutive frames are smooth
        // (or after 1.5 s at most), so the animation is actually seen.
        val first = withFrameMillis { it }
        var prev = first; var smooth = 0
        while (smooth < 2 && prev - first < 1500) {
            val now = withFrameMillis { it }
            smooth = if (now - prev < 40) smooth + 1 else 0
            prev = now
        }
        val start = prev
        while (true) {
            t = withFrameMillis { it } - start
            if (readyState && readyAt == null) readyAt = t
            if (flyStart == null && (skipped || t >= flyAtMs(readyAt))) flyStart = t
            val fs = flyStart
            if (fs != null && t - fs >= FLY_MS) { finish(); break }
        }
    }

    val fly = flyStart?.let { FlyEasing.transform(((t - it) / FLY_MS).coerceIn(0f, 1f)) } ?: 0f
    val riedAlpha = if (skipped) 1f else ramp(t, 200, 1200)
    val tvAlpha = if (skipped) 1f else ramp(t, 900, 2000)
    val pulse = if (t < 2000) tvAlpha * 0.4f else 0.4f + 0.6f * ((1 - kotlin.math.cos(2 * PI * (t - 2000) / 1600.0)) / 2).toFloat()
    val glow = pulse * (1f - fly) + fly * 0.4f
    val backdrop = 1f - (if (flyStart != null) ((t - flyStart!!) / 500f).coerceIn(0f, 1f) else 0f)

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = backdrop))
            .focusRequester(focus).focusable()
            .onPreviewKeyEvent { skipped = true; if (flyStart == null) flyStart = t; true },
        contentAlignment = Alignment.Center,
    ) {
        Logo(
            130.sp, riedAlpha = riedAlpha, tvAlpha = tvAlpha, glow = glow, origin = TransformOrigin.Center,
            modifier = Modifier
                .onGloballyPositioned { if (selfBounds == null) selfBounds = it.boundsInRoot() }
                .graphicsLayer {
                    val from = selfBounds; val to = target
                    if (from != null && to != null && fly > 0f) {
                        val s = to.height / from.height
                        val scale = 1f + (s - 1f) * fly
                        scaleX = scale; scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                        // the intro logo is stretched ×1.18 around its centre, so its visual left edge sits
                        // stretchShift left of its layout box; after scaling that offset shrinks by s.
                        val stretchShift = from.width * (1.18f - 1f) / 2f
                        translationX = (to.left - from.left + stretchShift * s) * fly
                        translationY = (to.top - from.top) * fly
                    }
                },
        )
    }
}
