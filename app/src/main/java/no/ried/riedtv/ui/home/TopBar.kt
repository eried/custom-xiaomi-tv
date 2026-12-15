@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package no.ried.riedtv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import no.ried.riedtv.data.aurora.AuroraUi
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts
import no.ried.riedtv.ui.theme.RiedButton
import no.ried.riedtv.R
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TopBar(
    aurora: AuroraUi?,
    logoVisible: Boolean,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onAurora: () -> Unit,
    modifier: Modifier = Modifier,
    /** Holding OK on the cog: Android's own settings. */
    onSystemSettings: () -> Unit = {},
    onLogoBounds: (Rect) -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(start = 64.dp, end = 64.dp, top = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Logo(44.sp, Modifier.alpha(if (logoVisible) 1f else 0f).onGloballyPositioned { onLogoBounds(it.boundsInRoot()) })
        Spacer(Modifier.width(46.dp))
        RiedButton(onClick = onSearch, icon = R.drawable.ic_search)
        Spacer(Modifier.weight(1f))
        AuroraChip(aurora ?: AuroraUi.Quiet, onClick = onAurora)
        // Right from the cog (nothing focusable beside it) opens Settings, like every other right edge.
        RiedButton(onClick = onSettings, onLongClick = onSystemSettings, icon = R.drawable.ic_settings,
            modifier = Modifier.onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) { if (e.nativeKeyEvent.repeatCount == 0) onSettings(); true } else false
            })
        Clock()
    }
}

@Composable
fun Clock(size: Int = 40) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    val style = androidx.compose.ui.text.TextStyle(color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Medium,
        fontSize = size.sp, letterSpacing = 2.sp)
    // Fixed width = the widest time this font can show, so a changing minute never shifts the buttons beside it.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val width = remember(size, density) {
        with(density) { (0..9).maxOf { d -> measurer.measure("$d$d:$d$d", style).size.width }.toDp() }
    }
    androidx.compose.foundation.layout.Box(Modifier.width(width), contentAlignment = Alignment.CenterEnd) {
        Text(SimpleDateFormat("HH:mm", Locale("nb", "NO")).format(now), style = style, maxLines = 1, softWrap = false)
    }
}
