package no.ried.riedtv.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import no.ried.riedtv.ui.home.rememberedFocus
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts
import no.ried.riedtv.ui.theme.RiedFocus
import no.ried.riedtv.ui.theme.focusGlow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

data class SettingsTile(val title: String, val detail: String, val wide: Boolean = false, val header: Boolean = false, val onClick: () -> Unit)

/** Section title inside the settings grid (spans both columns, not focusable). */
fun section(title: String) = SettingsTile(title, "", wide = true, header = true) {}

/** Groups tiles into display rows: headers and wide tiles alone, other tiles in pairs (a section break ends a pair). */
internal fun settingsRows(tiles: List<SettingsTile>): List<List<SettingsTile>> {
    val rows = mutableListOf<List<SettingsTile>>()
    var pair = mutableListOf<SettingsTile>()
    fun flush() { if (pair.isNotEmpty()) { rows += pair; pair = mutableListOf() } }
    for (t in tiles) {
        if (t.header || t.wide) { flush(); rows += listOf(t) }
        else { pair += t; if (pair.size == 2) flush() }
    }
    flush()
    return rows
}

/**
 * Slide-in glass panel from the right with a 2-column grid of tiles. Also used for sub-screens.
 * [fill]: the tiles stretch to use the full height (fixed content like the main page); otherwise a scrolling grid.
 */
@Composable
fun SettingsPanel(slideIn: Boolean = true, title: String?, tiles: List<SettingsTile>, columns: Int = 2, fill: Boolean = false) {
    if (fill) { FilledPanel(slideIn, tiles); return }
    val slide = remember { Animatable(if (slideIn) 1f else 0f) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterEnd).width(700.dp).fillMaxHeight()
                .graphicsLayer { translationX = size.width * slide.value }
                .background(Color(0xFF060B0F))
                .padding(start = 44.dp, end = 44.dp, top = 26.dp),
        ) {
            if (title != null) Text(title.uppercase(), color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold,
                fontSize = 34.sp, letterSpacing = 4.sp)
            LazyVerticalGrid(
                GridCells.Fixed(columns), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val firstTile = tiles.indexOfFirst { !it.header }
                itemsIndexed(tiles, span = { _, t -> androidx.compose.foundation.lazy.grid.GridItemSpan(if (t.wide) maxLineSpan else 1) }) { i, t ->
                    if (t.header) {
                        Text(t.title.uppercase(), color = RiedColors.Dim, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold,
                            fontSize = 18.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
                        return@itemsIndexed
                    }
                    Tile(t, Modifier.fillMaxWidth().height(if (t.wide) 104.dp else 86.dp).then(if (i == firstTile) Modifier.focusRequester(first) else Modifier))
                }
            }
        }
    }
    LaunchedEffect(tiles.size) { delay(60); runCatching { first.requestFocus() } }
}

/** The settings pane's frame: slides in from the right, or from the left ([fromStart], the quick panel). */
@Composable
fun PanelFrame(slideIn: Boolean, fromStart: Boolean = false, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val slide = remember { Animatable(if (slideIn) 1f else 0f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier.align(if (fromStart) Alignment.CenterStart else Alignment.CenterEnd).width(700.dp).fillMaxHeight()
                .graphicsLayer { translationX = size.width * slide.value * (if (fromStart) -1 else 1) }
                .background(Color(0xFF060B0F))
                .padding(start = 44.dp, end = 44.dp, top = 30.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Main page: every row stretches so the tiles fill the pane from top to bottom (wide rows a bit taller). */
@Composable
private fun FilledPanel(slideIn: Boolean, tiles: List<SettingsTile>) {
    val first = remember { FocusRequester() }
    val firstTile = tiles.firstOrNull { !it.header }
    PanelFrame(slideIn) {
        for (row in settingsRows(tiles)) {
            val h = row.first()
            if (h.header) {
                Text(h.title.uppercase(), color = RiedColors.Dim, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold,
                    fontSize = 18.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
                continue
            }
            Row(Modifier.fillMaxWidth().weight(if (h.wide) 1.2f else 1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (t in row) Tile(t, Modifier.weight(1f).fillMaxHeight().then(if (t === firstTile) Modifier.focusRequester(first) else Modifier))
                if (!h.wide && row.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) // half-width tile stays half
            }
        }
    }
    LaunchedEffect(tiles.size) { delay(60); runCatching { first.requestFocus() } }
}

/** One settings tile (title + detail), also used by the quick panel. */
@Composable
fun PanelTile(t: SettingsTile, modifier: Modifier) = Tile(t, modifier)

@Composable
private fun Tile(t: SettingsTile, modifier: Modifier) {
    var focused by remember { androidx.compose.runtime.mutableStateOf(false) }
    Surface(
        onClick = t.onClick,
        modifier = Modifier.focusGlow(focused).rememberedFocus().onFocusChanged { focused = it.isFocused }.then(modifier),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF141B22),
            focusedContainerColor = Color.White.copy(alpha = 0.18f), contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, RiedColors.Glass2), shape = RoundedCornerShape(16.dp)),
            focusedBorder = RiedFocus.border(RoundedCornerShape(16.dp))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.Center) {
            Text(t.title, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 27.sp, maxLines = 2, lineHeight = 29.sp)
            if (t.detail.isNotBlank()) Text(t.detail, color = RiedColors.Dim, fontFamily = RiedFonts.Ui,
                fontWeight = FontWeight.Medium, fontSize = 23.sp, maxLines = if (t.wide) 2 else 1, lineHeight = 26.sp)
        }
    }
}
