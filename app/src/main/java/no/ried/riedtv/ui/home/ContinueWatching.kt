@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package no.ried.riedtv.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import no.ried.riedtv.ui.theme.focusGlow
import no.ried.riedtv.data.suggest.Film
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import no.ried.riedtv.data.stremio.ContinueItem
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts
import no.ried.riedtv.ui.theme.RiedFocus
import no.ried.riedtv.ui.theme.RiedButton

/**
 * Hero (left) + "Up next" cards (right). Renders nothing for an empty list and no "Up next" for a single item.
 * Enter on a card makes it the hero.
 */
@OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
fun ContinueWatching(items: List<ContinueItem>, onPlay: (ContinueItem) -> Unit, down: FocusRequester, onRightEdge: () -> Unit = {}, resume: FocusRequester = remember { FocusRequester() }, modifier: Modifier = Modifier, loading: Boolean = false,
    paused: Boolean = false, // an overlay is open: the side column doesn't flip under it (focus goes back there)
    episodes: FocusRequester = remember { FocusRequester() },
    picks: List<Film> = emptyList(), onPick: (Film) -> Unit = {}, onMore: () -> Unit = {}) {
    if (items.isEmpty()) {
        if (loading) ContinueSkeleton(modifier)
        // No Stremio list: the machine's picks still get the right column.
        else if (picks.isNotEmpty()) Box(modifier.fillMaxWidth()) {
            SideColumn(emptyList(), picks, {}, onPick, onMore, down, null, onRightEdge, Modifier.align(Alignment.TopEnd), paused)
        }
        return
    }
    var heroId by remember { mutableStateOf(items.first().id) }
    val hero = items.firstOrNull { it.id == heroId } ?: items.first()
    val side = items.filter { it.id != hero.id }.take(3)

    Box(modifier.fillMaxWidth()) {
        // Hero text crossfades when another show becomes the hero.
        androidx.compose.animation.core.updateTransition(hero, label = "hero").Crossfade(animationSpec = androidx.compose.animation.core.tween(350), contentKey = { it.id }) { hero ->
        Column(Modifier.padding(start = 64.dp).width(1000.dp)) {
            Text("CONTINUE ON ${hero.source.uppercase()}", color = RiedColors.Green, fontFamily = RiedFonts.Display,
                fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 4.sp)
            Spacer(Modifier.height(16.dp))
            Text(hero.title.uppercase(), color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Black,
                fontSize = 72.sp, lineHeight = 76.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(18.dp))
            Text(hero.subtitle, color = Color(0xFFCFD9DC), fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Medium, fontSize = 34.sp)
            Spacer(Modifier.height(30.dp))
            // Down goes to whatever app lies below (Android's normal geometric search): RESUME → 1st, EPISODES → 2nd.
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RiedButton(onClick = { onPlay(hero) }, text = "RESUME", icon = no.ried.riedtv.R.drawable.ic_play, height = 68.dp, fontSize = 22.sp, display = true,
                    modifier = Modifier.focusRequester(resume))
                RiedButton(onClick = { onPlay(hero) }, text = "EPISODES", height = 68.dp, fontSize = 22.sp, display = true,
                    modifier = Modifier.focusRequester(episodes))
            }
            Spacer(Modifier.height(28.dp))
            Box(Modifier.width(420.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(hero.progress.coerceIn(0f, 1f)).background(RiedColors.Green))
            }
        }
        }
        SideColumn(side, picks, { heroId = it.id }, onPick, onMore, down, resume, onRightEdge, Modifier.align(Alignment.TopEnd), paused)
    }
}

@Composable
private fun PillButton(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = Modifier.height(68.dp),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(containerColor = RiedColors.Glass, focusedContainerColor = Color.White,
            contentColor = Color.White, focusedContentColor = Color.Black),
        border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, RiedColors.Glass2), shape = CircleShape), focusedBorder = RiedFocus.border(CircleShape)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 36.dp), contentAlignment = Alignment.Center) {
            Text(text, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 2.sp)
        }
    }
}

enum class Side { UpNext, Picks }

/** Which side the right column shows next: flips every 30 s, stays put while focused, falls back to what exists. */
fun nextSide(current: Side, hasUpNext: Boolean, hasPicks: Boolean, focusedInside: Boolean): Side = when {
    !hasPicks -> Side.UpNext
    !hasUpNext -> Side.Picks
    focusedInside -> current
    else -> if (current == Side.UpNext) Side.Picks else Side.UpNext
}

/** Right column: Stremio's Up next ⇄ the Suggestion Machine's picks (+ "More suggestions…"), every 30 s. */
@Composable
private fun SideColumn(
    side: List<ContinueItem>, picks: List<Film>, onUpNext: (ContinueItem) -> Unit,
    onPick: (Film) -> Unit, onMore: () -> Unit,
    down: FocusRequester, resume: FocusRequester?, onRightEdge: () -> Unit, modifier: Modifier, paused: Boolean = false,
) {
    val isPaused by androidx.compose.runtime.rememberUpdatedState(paused)
    if (side.isEmpty() && picks.isEmpty()) return
    var current by remember { mutableStateOf(Side.UpNext) }
    var focusedInside by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(0) } // switched by hand: restarts the 30 s timer, focus follows the link
    // What can be shown right now (no flip): falls back when one side has nothing.
    val shown = nextSide(current, side.isNotEmpty(), picks.isNotEmpty(), focusedInside = true)
    val toPicks = remember { FocusRequester() }
    val toUpNext = remember { FocusRequester() }
    fun switchTo(s: Side) { current = s; manual++ }
    // After a manual switch the link that was pressed is gone: focus the matching link on the new side,
    // so OK, OK, OK flips back and forth in place.
    LaunchedEffect(manual) {
        if (manual == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(80)
        runCatching { (if (shown == Side.Picks) toUpNext else toPicks).requestFocus() }
    }
    LaunchedEffect(side.isNotEmpty(), picks.isNotEmpty(), manual) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            if (isPaused) continue
            current = nextSide(nextSide(current, side.isNotEmpty(), picks.isNotEmpty(), true), side.isNotEmpty(), picks.isNotEmpty(), focusedInside)
        }
    }
    Column(
        // No focusRestorer / fixed Left target: entering the column lands on the card in line (Android's geometric
        // search); Right past its edge opens Settings through HOME's right-edge rule.
        modifier.padding(end = 64.dp).width(560.dp)
            .onFocusChanged { focusedInside = it.hasFocus },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        androidx.compose.animation.Crossfade(targetState = shown, animationSpec = androidx.compose.animation.core.tween(600), label = "side") { s ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Both headings look the same (UP NEXT's style); only the word changes.
                Text(if (s == Side.UpNext) "UP NEXT" else "SUGGESTIONS", color = RiedColors.Ink,
                    style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 12f)),
                    fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 4.sp, modifier = Modifier.padding(start = 4.dp))
                if (s == Side.UpNext) {
                    side.forEachIndexed { i, item ->
                        UpNextCard(item) { onUpNext(item) }
                    }
                    if (picks.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        LinkLine("Suggestions  ▸", { switchTo(Side.Picks) }, Modifier.focusRequester(toPicks))
                        LinkLine("More…", onMore, Modifier.focusProperties { left = toPicks; right = FocusRequester.Cancel })
                    }
                } else {
                    picks.take(3).forEachIndexed { i, f -> PickCard(f) { onPick(f) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (side.isNotEmpty()) LinkLine("◂  Up next", { switchTo(Side.UpNext) }, Modifier.focusRequester(toUpNext))
                        LinkLine("More…", onMore, Modifier.focusProperties { if (side.isNotEmpty()) left = toUpNext; right = FocusRequester.Cancel })
                    }
                }
            }
        }
    }
}

/** A machine pick in the Up next card's shape: poster over a dimmed copy of itself, title, year and scores. */
@Composable
private fun PickCard(film: Film, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick, modifier = modifier.focusGlow(focused, 18.dp).rememberedFocus().onFocusChanged { focused = it.isFocused }.fillMaxWidth().height(131.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xD1080E14), focusedContainerColor = Color(0xE61C252D),
            contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, RiedColors.Violet.copy(alpha = 0.35f)), shape = RoundedCornerShape(18.dp)),
            focusedBorder = RiedFocus.border(RoundedCornerShape(18.dp))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            // The poster zoomed in to fill the thumbnail (upper part: faces and title art usually sit there).
            Box(Modifier.size(190.dp, 107.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A1A1A))) {
                AsyncImage(film.posterUrl, film.title, contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.45f),
                    modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f)) {
                Text(film.title.uppercase(), fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 23.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Year + critics + audience only (IMDb too made long lines wrap); the machine shows all three.
                Text(listOfNotNull(film.year?.toString(), film.tomatometer?.let { "🍅 $it%" }, film.audience?.let { "🍿 $it%" }).joinToString("  ·  "),
                    color = Color(0xFFCFD9DC), fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Medium, fontSize = 23.sp, maxLines = 1)
                Text("Movie Roulette", color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 21.sp)
            }
        }
    }
}

/** Soft link line under the column (like the voice hint): switch side, or open Movie Roulette. */
@Composable
private fun LinkLine(text: String, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick, modifier = modifier.rememberedFocus(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        // A dark glass pill with light text: readable on any background photo.
        colors = ClickableSurfaceDefaults.colors(containerColor = RiedColors.Glass, focusedContainerColor = Color.White.copy(alpha = 0.18f),
            contentColor = Color(0xFFDCE4E8), focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(focusedBorder = RiedFocus.border(RoundedCornerShape(14.dp))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        // Fixed line height: the ◂ ▸ arrows come from a fallback font with a taller line, which pushed one link lower.
        Text(text, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 28.sp, maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}

/** Placeholder with the hero's and Up next's shapes while Stremio's list loads (not focusable). */
@Composable
private fun ContinueSkeleton(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 64.dp)) {
            LoadingShimmer(Modifier.width(330.dp).height(22.dp).clip(shape))
            Spacer(Modifier.height(24.dp))
            LoadingShimmer(Modifier.width(560.dp).height(66.dp).clip(shape))
            Spacer(Modifier.height(24.dp))
            LoadingShimmer(Modifier.width(260.dp).height(32.dp).clip(shape))
            Spacer(Modifier.height(34.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LoadingShimmer(Modifier.width(210.dp).height(68.dp).clip(shape))
                LoadingShimmer(Modifier.width(190.dp).height(68.dp).clip(shape))
            }
        }
        Column(Modifier.align(Alignment.TopEnd).padding(end = 64.dp).width(560.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("UP NEXT", color = RiedColors.Dim, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold,
                fontSize = 22.sp, letterSpacing = 4.sp, modifier = Modifier.padding(start = 4.dp))
            repeat(3) { LoadingShimmer(Modifier.fillMaxWidth().height(131.dp).clip(RoundedCornerShape(18.dp)).graphicsLayer { alpha = 0.8f }) }
        }
    }
}

/** Soft moving highlight while an image is still downloading. */
@Composable
fun LoadingShimmer(modifier: Modifier = Modifier) {
    val x by androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer").animateFloat(
        -1f, 2f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400)), label = "x")
    Box(modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(
        0f to Color(0xFF1A2229), 0.5f to Color(0xFF2A3640), 1f to Color(0xFF1A2229),
        start = androidx.compose.ui.geometry.Offset(x * 600f - 300f, 0f), end = androidx.compose.ui.geometry.Offset(x * 600f + 300f, 0f))))
}

@Composable
private fun UpNextCard(item: ContinueItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick, modifier = modifier.focusGlow(focused, 18.dp).rememberedFocus().onFocusChanged { focused = it.isFocused }.fillMaxWidth().height(131.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xD1080E14), focusedContainerColor = Color(0xE61C252D),
            contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, RiedColors.Glass2), shape = RoundedCornerShape(18.dp)),
            focusedBorder = RiedFocus.border(RoundedCornerShape(18.dp))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.size(190.dp, 107.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A1A1A))) {
                var loaded by remember(item.id) { mutableStateOf(false) }
                if (!loaded) LoadingShimmer(Modifier.fillMaxSize())
                AsyncImage(item.backdropUrl ?: item.posterUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    onSuccess = { loaded = true })
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(item.progress.coerceIn(0f, 1f)).height(5.dp).background(RiedColors.Green))
            }
            Column(Modifier.weight(1f)) {
                Text(item.title.uppercase(), fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 23.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.subtitle, color = Color(0xFFCFD9DC), fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Medium, fontSize = 25.sp, maxLines = 1)
                Text(item.source, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 21.sp)
            }
        }
    }
}
