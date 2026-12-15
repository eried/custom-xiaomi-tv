package no.ried.riedtv.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import no.ried.riedtv.ui.theme.RiedColors
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import no.ried.riedtv.data.photos.Photo

/**
 * Default background (no Wi-Fi / no photos yet): dark polar-night sky with faint drifting aurora bands.
 * Photos crossfade in on top of it once they load.
 */
fun Modifier.auroraGradient(drift: Float): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF02050A), Color(0xFF050D16), Color(0xFF02060B))))
    val w = size.width; val h = size.height
    drawRect(Brush.radialGradient(
        listOf(RiedColors.Green.copy(alpha = 0.16f), Color.Transparent),
        center = Offset(w * (0.30f + 0.08f * drift), h * 0.30f), radius = w * 0.45f))
    drawRect(Brush.radialGradient(
        listOf(RiedColors.Teal.copy(alpha = 0.10f), Color.Transparent),
        center = Offset(w * (0.62f - 0.06f * drift), h * 0.22f), radius = w * 0.35f))
    drawRect(Brush.radialGradient(
        listOf(RiedColors.Violet.copy(alpha = 0.12f), Color.Transparent),
        center = Offset(w * (0.85f - 0.05f * drift), h * 0.12f), radius = w * 0.30f))
}

/** Full-bleed slow slideshow: 3 s crossfade, gentle Ken Burns drift, small credit bottom-right. */
@Composable
fun BackgroundSlideshow(photos: List<Photo>, intervalMs: Long, modifier: Modifier = Modifier, shade: Boolean = true) {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(photos, intervalMs) {
        index = 0
        while (photos.size > 1) { delay(intervalMs); index = (index + 1) % photos.size }
    }
    // No continuous Ken Burns drift: redrawing a full-screen photo every frame made the whole UI janky on this box.
    val drift = 0.5f

    // Own offscreen layer: the photo + gradients are rendered once and reused, not repainted whenever a
    // focus glow or the clock changes (full-screen repaints made the cursor laggy on this box).
    Box(modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.auroraGradient(drift)) {
        val photo = photos.getOrNull(index)
        Crossfade(targetState = photo, animationSpec = tween(3000), label = "bg") { p ->
            if (p != null) AsyncImage(
                model = p.uri, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (shade) {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.78f), 0.45f to Color.Black.copy(alpha = 0.35f), 0.7f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.55f to Color.Transparent,
                1f to Color(0xF0030812))))
        }
        if (photo != null && photo.credit.isNotBlank()) Text(
            photo.credit, color = Color.White.copy(alpha = 0.35f), fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 14.dp),
        )
    }
}
