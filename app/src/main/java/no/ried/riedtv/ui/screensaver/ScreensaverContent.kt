package no.ried.riedtv.ui.screensaver

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import no.ried.riedtv.RiedApp
import no.ried.riedtv.data.aurora.AuroraUi
import no.ried.riedtv.data.photos.BgSource
import no.ried.riedtv.ui.home.AuroraChip
import no.ried.riedtv.ui.home.BackgroundSlideshow
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Screensaver: aurora photo slideshow + big clock + live aurora monitor status (still polling).
 * Everything else of the launcher is gone; the content fades in over 1.5 s.
 */
@Composable
fun ScreensaverContent(app: RiedApp) {
    val sources by app.prefs.bgSources.collectAsState(setOf(BgSource.COMMONS, BgSource.FOLDER))
    val photos by remember(sources) { app.photos.photos(sources) }.collectAsState(emptyList())
    val interval by app.prefs.bgIntervalMin.collectAsState(5)
    val aurora by remember { app.aurora.observe() }.collectAsState(null)
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fade.animateTo(1f, tween(1500)) }

    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }

    Box(Modifier.fillMaxSize().background(Color.Black).graphicsLayer { alpha = fade.value }) {
        BackgroundSlideshow(photos, interval * 60_000L, shade = false)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 80.dp, bottom = 70.dp)) {
            Text(SimpleDateFormat("HH:mm", Locale("nb", "NO")).format(now), color = RiedColors.Ink,
                fontFamily = RiedFonts.Display, fontWeight = FontWeight.Medium, fontSize = 150.sp, letterSpacing = 4.sp)
            Text(SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(now), color = RiedColors.Ink.copy(alpha = 0.8f),
                fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Medium, fontSize = 34.sp, modifier = Modifier.padding(start = 8.dp))
        }
        AuroraChip(aurora ?: AuroraUi.Quiet, onClick = {}, modifier = Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 64.dp).focusProperties { canFocus = false })
    }
}
