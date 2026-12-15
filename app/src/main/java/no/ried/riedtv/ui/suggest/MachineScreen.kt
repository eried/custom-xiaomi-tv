package no.ried.riedtv.ui.suggest

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.togetherWith
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import no.ried.riedtv.RiedApp
import no.ried.riedtv.data.suggest.Film
import no.ried.riedtv.data.suggest.SuggestState
import no.ried.riedtv.ui.theme.RiedButton
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFocus
import no.ried.riedtv.ui.theme.RiedFonts

// Shared with the spin sound (UiSounds), so the glow lands with the cards.
private val SPIN_MS = (no.ried.riedtv.ui.theme.UiSounds.ROULETTE_SPIN_S * 1000).toLong()
private val STAGGER_MS = (no.ried.riedtv.ui.theme.UiSounds.ROULETTE_STAGGER_S * 1000).toLong()

/** Opens a film in Stremio (its page there, by IMDb id); falls back to just opening Stremio. */
fun openInStremio(ctx: android.content.Context, film: Film) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("stremio:///detail/movie/${film.imdbId}/${film.imdbId}"))
        .setPackage("com.stremio.one").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { ctx.startActivity(intent) }.isFailure)
        (ctx.applicationContext as RiedApp).apps.launch("com.stremio.one")
}

/** "🍅 94%   🍿 85%   ★ 7.5" — unknown scores left out. */
fun scoreLine(f: Film): String = listOfNotNull(
    f.tomatometer?.let { "🍅 $it%" }, f.audience?.let { "🍿 $it%" }, f.imdb?.let { "★ $it" },
).joinToString("   ")

/** "2025  ·  Horror, Thriller  ·  2 h 17 min" */
fun factsLine(f: Film): String = listOfNotNull(
    f.year?.toString(),
    f.genre?.split(", ")?.take(3)?.joinToString(", "),
    f.runtime?.let { if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min" },
).joinToString("  ·  ")

/**
 * Movie Roulette: three covers, newest good horror/thriller first. Only the cover (its own art has the title), scores
 * above it, a gold score badge on it, the story below. OK on a cover opens it in Stremio. The small ↻ button on each
 * cover's corner replaces that one film; holding it replaces all three. A gold light sweeps over each new cover.
 */
@Composable
fun MachineScreen(onClose: () -> Unit, onKeys: () -> Unit, spinOnOpen: Boolean = false) {
    BackHandler { onClose() }
    val ctx = LocalContext.current
    val app = ctx.applicationContext as RiedApp
    val repo = app.suggest
    LaunchedEffect(Unit) { repo.ensureFresh() }
    androidx.compose.runtime.DisposableEffect(Unit) { repo.screenOpen = true; onDispose { repo.screenOpen = false } }
    val state by repo.state.collectAsStateWithLifecycle()
    var allSpin by remember { mutableIntStateOf(0) } // bumps on a full deal: the three reels spin, staggered
    var stagger by remember { mutableStateOf(true) } // false after a single ↻: that card lands without waiting
    val covers = remember { List(3) { FocusRequester() } }
    val shuffleFocus = remember { FocusRequester() }
    val filterFocus = remember { FocusRequester() }
    val messageFocus = remember { FocusRequester() } // "Change filters" when nothing matches: where the panel hands back to
    // Opened as an app: the current three appear as they are (no reels, no sound). Opened by "More…": a new deal spins
    // in. Any ↻ afterwards animates.
    var animate by remember { mutableStateOf(spinOnOpen) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF05090C), Color(0xFF0B1418), Color(0xFF120A1C))))) {
        when (val s = state) {
            SuggestState.NoKeys -> Message("Movie Roulette needs two free keys (OMDb and TMDB).", "Set up keys", onKeys)
            SuggestState.KeysRejected -> Message("A key was rejected by OMDb or TMDB. Paste new ones from your phone.", "Set up keys", onKeys)
            SuggestState.Failed -> Message("Couldn't reach the film sites. Check the internet and try again later.", null, null)
            is SuggestState.Loading -> Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Covers(emptyList(), allSpin, loading = true, animate = true, onOpen = {}, onSpinOne = {}, onSpinAll = {}, covers = covers, onFocused = {}, modifier = Modifier.weight(1f))
                Progress(s.done, s.total)
            }
            is SuggestState.Ready -> {
                fun dealAll(apply: () -> Unit) { stagger = true; animate = true; app.sounds.play(no.ried.riedtv.ui.theme.UiSounds.Kind.SPIN); allSpin++; apply() }
                // Back to the covers from a panel: the one you were on.
                // With nothing matching there are no covers: back to the "Change filters" button (leaving applies the changes).
                val backToCovers = { runCatching { (if (s.deal.isEmpty()) messageFocus else covers[repo.lastCover.coerceIn(0, 2)]).requestFocus() }.isSuccess }
                if (s.deal.isEmpty()) Message(if (repo.omdbUsedToday() >= 950) "No films match yet: today's OMDb lookups are used up, more arrive tomorrow." else "No films match these filters.", "Change filters", { runCatching { filterFocus.requestFocus() } }, focus = messageFocus)
                else Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 24.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Covers(s.deal, allSpin, loading = false, stagger = stagger, animate = animate, onOpen = { openInStremio(ctx, it) },
                        onSpinOne = { i -> stagger = false; animate = true; app.sounds.play(no.ried.riedtv.ui.theme.UiSounds.Kind.SPIN_ONE, pan = (i - 1).toFloat()); repo.spinOne(i) },
                        onSpinAll = { dealAll { repo.spin() } },
                        covers = covers, onFocused = { repo.lastCover = it }, shuffleFocus = shuffleFocus, filterFocus = filterFocus,
                        modifier = Modifier.weight(1f))
                }
                // Up from a ↻: Shuffle all + how the buttons work. Down from a cover: the filters. Both slide in over the covers.
                if (s.deal.isNotEmpty()) // nothing to shuffle while nothing matches
                    ShufflePanel(onShuffle = { dealAll { repo.spin() } }, focus = shuffleFocus, onBack = backToCovers, modifier = Modifier.align(Alignment.TopCenter))
                FilterPanel(repo, focus = filterFocus, onBack = backToCovers, onApply = { f -> dealAll { repo.setFilter(f) } },
                    modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
    // Focus starts on the cover you were on last time (first visit: the first one). From "More…" a new deal spins in with the shimmer first.
    val ready = state is SuggestState.Ready
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        if (spinOnOpen) {
            app.sounds.play(no.ried.riedtv.ui.theme.UiSounds.Kind.SPIN); allSpin++; repo.spin()
            delay(SPIN_MS)
        }
        runCatching { covers[repo.lastCover.coerceIn(0, 2)].requestFocus() }
    }
}

/**
 * A strip that slides in from the top or bottom edge while focus is inside it, out again when focus leaves. Focus
 * stays inside; pressing towards the covers ([fromTop]: Down, else Up) where nothing is left to reach goes back to
 * them ([onBack]), as does Back.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun SlidePanel(fromTop: Boolean, onOpenChange: (Boolean) -> Unit = {}, onBack: () -> Unit, modifier: Modifier,
                       content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    val hidden by animateFloatAsState(if (open) 0f else 1f, tween(340, easing = FastOutSlowInEasing), label = "panel")
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // Focus is kept inside the panel (exit = Cancel), which would also block the panel's own hand-back to the covers:
    // while leaving on purpose, exit is allowed.
    val leaving = remember { booleanArrayOf(false) }
    fun leave() { leaving[0] = true; try { onBack() } finally { leaving[0] = false } }
    val towardsCovers = if (fromTop) androidx.compose.ui.input.key.Key.DirectionDown else androidx.compose.ui.input.key.Key.DirectionUp
    val solid = Color(0xFB05080A)
    val stops = if (fromTop) arrayOf(0f to solid, 0.72f to solid, 0.86f to Color(0xE605080A), 1f to Color.Transparent)
        else arrayOf(0f to Color.Transparent, 0.1f to Color(0xE605080A), 0.2f to solid, 1f to solid)
    Column(
        modifier.fillMaxWidth()
            .onFocusChanged { if (it.hasFocus != open) { open = it.hasFocus; onOpenChange(open) } }
            .onPreviewKeyEvent { e ->
                // Back closes the panel (back to the covers), not the roulette. Acted on at key-up, while focus is still
                // here: the release must not reach the covers and close the whole screen.
                if (e.key == androidx.compose.ui.input.key.Key.Back) {
                    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) leave()
                    return@onPreviewKeyEvent true
                }
                if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown || e.key != towardsCovers) return@onPreviewKeyEvent false
                val dir = if (fromTop) androidx.compose.ui.focus.FocusDirection.Down else androidx.compose.ui.focus.FocusDirection.Up
                if (!focusManager.moveFocus(dir)) leave()
                true
            }
            .focusProperties { exit = { if (leaving[0]) FocusRequester.Default else FocusRequester.Cancel } }
            .focusGroup()
            .graphicsLayer { translationY = (if (fromTop) -1f else 1f) * size.height * hidden; alpha = 1f - hidden }
            .background(Brush.verticalGradient(*stops))
            .padding(start = 96.dp, end = 96.dp, top = if (fromTop) 34.dp else 90.dp, bottom = if (fromTop) 70.dp else 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** Top panel: Shuffle all three, and what the buttons do. Down returns to the covers. */
@Composable
private fun ShufflePanel(onShuffle: () -> Unit, focus: FocusRequester, onBack: () -> Boolean, modifier: Modifier) {
    SlidePanel(fromTop = true, onBack = { onBack() }, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            RiedButton(onClick = onShuffle, text = "↻   Shuffle all three", height = 76.dp, fontSize = 26.sp,
                container = Gold.copy(alpha = 0.16f), borderColor = Gold.copy(alpha = 0.6f),
                modifier = Modifier.focusRequester(focus))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HintLine("↻", "on a cover: a new film for that one")
                HintLine("Hold ↻", "on a cover: new films for all three")
                HintLine("▼", "below the covers: filters (genre, years, scores)")
            }
        }
    }
}

@Composable
private fun HintLine(key: String, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(key, color = Gold, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.width(110.dp))
    Text(text, color = Color(0xFFDCE4E8), fontFamily = RiedFonts.Ui, fontSize = 22.sp)
}


/**
 * Bottom panel: every genre, what to prefer, how far back, and min–max for each score, with a live count. Changes
 * are tried out freely; leaving the panel (Up from the top row, or Back) applies them with a new deal. New genres
 * or years start a lookup in the background.
 */
private val FILTER_W = 1600.dp

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterPanel(repo: no.ried.riedtv.data.suggest.SuggestionRepository, focus: FocusRequester, onBack: () -> Boolean,
                        onApply: (no.ried.riedtv.data.suggest.FilmFilter) -> Unit, modifier: Modifier) {
    val saved by repo.filter.collectAsStateWithLifecycle()
    val fetching by repo.fetching.collectAsStateWithLifecycle()
    var draft by remember(saved) { mutableStateOf(saved) }
    // While a lookup runs, the count and today's OMDb use update every 2 s.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(fetching) { while (fetching) { delay(2000); tick++ } ; tick++ }
    val count = remember(draft, tick) { repo.matchCount(draft) }
    val used = remember(tick) { repo.omdbUsedToday() }
    val left = (no.ried.riedtv.data.suggest.OMDB_DAILY - used).coerceAtLeast(0)
    val estimate = remember(draft, tick) { repo.lookupEstimate(draft) }
    var lookupFocused by remember { mutableStateOf(false) }
    SlidePanel(fromTop = false, onBack = { onBack() }, modifier = modifier,
        onOpenChange = { open -> if (!open && draft != saved) onApply(draft) }) {
        // Fixed widths everywhere: a changing count, hint or button label must not re-centre (shift) the panel.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp),
            modifier = Modifier.width(FILTER_W).padding(bottom = 14.dp)) {
            Text(if (count > 0) "FILTERS  ·  $count FILMS MATCH" else "FILTERS  ·  NO FILMS MATCH YET",
                color = if (count > 0) Gold else RiedColors.Red, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold,
                fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 3.sp, maxLines = 1, modifier = Modifier.width(560.dp))
            // Look up films now (e.g. after new genres, or to pull in what's new), and how much of today's OMDb is used.
            RiedButton(onClick = { repo.refetch() }, text = if (fetching) "Looking up…" else "↻  Look up films", height = 52.dp, fontSize = 20.sp,
                modifier = Modifier.width(250.dp).onFocusChanged { lookupFocused = it.isFocused })
            RiedButton(onClick = { draft = no.ried.riedtv.data.suggest.FilmFilter() }, text = "Reset", height = 52.dp, fontSize = 20.sp,
                modifier = Modifier.width(140.dp))
            OmdbUsage(used, left)
        }
        val queryChanged = draft.queryKey != saved.queryKey
        Text(when {
                left == 0 -> "Today's OMDb lookups are used up: new films are looked up again after midnight"
                lookupFocused && !fetching -> if (estimate >= left && left < no.ried.riedtv.data.suggest.LOOKUP_FILMS)
                    "Looking up uses all $left lookups left today; the rest continues after midnight"
                    else "Looking up uses about $estimate of the $left OMDb lookups left today"
                queryChanged -> "New genres or years: looked up when you leave the panel (about ${minOf(estimate, left)} of $left lookups left today)"
                fetching -> "Looking up films in the background — the count grows as they arrive"
                else -> "◂ ▸ changes a value   ·   OK switches minimum / maximum"
            // Fixed line height + box: the ◂ ▸ glyphs come from a fallback font with a taller line; switching between hints
            // with and without them changed the panel's height and moved its top.
            }, color = Color(0xFFB8C4CA), fontFamily = RiedFonts.Ui, fontSize = 20.sp, lineHeight = 26.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.width(FILTER_W).padding(bottom = 12.dp).height(26.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(FILTER_W)) {
            FilterRow("Genre") {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    no.ried.riedtv.data.suggest.Genre.entries.forEachIndexed { i, g ->
                        Chip(g.label, g in draft.genres, if (i == 0) Modifier.focusRequester(focus) else Modifier) {
                            val next = if (g in draft.genres) draft.genres - g else draft.genres + g
                            if (next.isNotEmpty()) draft = draft.copy(genres = next) // at least one genre stays on
                        }
                    }
                }
            }
            FilterRow("Prefer") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    no.ried.riedtv.data.suggest.Prefer.entries.forEach { p -> Chip(p.label, draft.prefer == p) { draft = draft.copy(prefer = p) } }
                }
            }
            FilterRow("Released") {
                val thisYear = java.time.LocalDate.now().year
                val (fromYear, toYear) = draft.yearRange(java.time.LocalDate.now())
                RangeControl(fromYear.toDouble(), toYear.toDouble(), (thisYear - no.ried.riedtv.data.suggest.MAX_AGO).toDouble(), thisYear.toDouble(), 1.0,
                    format = { v -> "${v.toInt()}" }, lowLabel = "from", highLabel = "to",
                ) { lo, hi -> draft = draft.copy(oldestAgo = thisYear - lo.toInt(), newestAgo = thisYear - hi.toInt()) }
            }
            FilterRow("★ IMDb") {
                RangeControl(draft.minImdb.toDouble(), draft.maxImdb.toDouble(), 0.0, 10.0, 0.5,
                    format = { v -> if (v == v.toInt().toDouble()) "${v.toInt()}" else "$v" },
                ) { lo, hi -> draft = draft.copy(minImdb = lo.toFloat(), maxImdb = hi.toFloat()) }
            }
            FilterRow("🍅 Critics") {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    RangeControl(draft.minTomato.toDouble(), draft.maxTomato.toDouble(), 0.0, 100.0, 5.0, format = { v -> "${v.toInt()}%" },
                    ) { lo, hi -> draft = draft.copy(minTomato = lo.toInt(), maxTomato = hi.toInt()) }
                    NoCriticsPill(draft.noCriticsImdb) { draft = draft.copy(noCriticsImdb = it) }
                }
            }
            FilterRow("🍿 Audience") {
                RangeControl(draft.minAudience.toDouble(), draft.maxAudience.toDouble(), 0.0, 100.0, 5.0, format = { v -> "${v.toInt()}%" },
                ) { lo, hi -> draft = draft.copy(minAudience = lo.toInt(), maxAudience = hi.toInt()) }
            }
        }
    }
}

/** New films without a critics score yet: they pass when IMDb is at least this; ◂ ▸ 5.0 … 10, then "never". */
@Composable
private fun NoCriticsPill(value: Float, onChange: (Float) -> Unit) {
    val steps = (10..20).map { it / 2f } + no.ried.riedtv.data.suggest.NEVER
    val i = steps.indexOfFirst { it >= value }.let { if (it < 0) steps.lastIndex else it }
    ValuePill(onLeft = { onChange(steps[(i - 1).coerceAtLeast(0)]) }, onRight = { onChange(steps[(i + 1).coerceAtMost(steps.lastIndex)]) }) { focused ->
        Text("no score yet", color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 18.sp)
        val v = if (value >= no.ried.riedtv.data.suggest.NEVER) "never" else "★ ${if (value % 1f == 0f) value.toInt() else value}+"
        Text(if (focused) "◂ $v ▸" else v, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp,
            color = if (focused) Gold else Color(0xFFDCE4E8), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 1, softWrap = false, modifier = Modifier.width(130.dp))
    }
}

/** Today's OMDb use: a bar, "312 / 950", when the count starts over; amber when under 100 are left, red when none. */
@Composable
private fun OmdbUsage(used: Int, left: Int) {
    val total = no.ried.riedtv.data.suggest.OMDB_DAILY
    val color = when { left == 0 -> RiedColors.Red; left < 100 -> Color(0xFFFFB547); else -> Color(0xFFB8C4CA) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("OMDb today  $used / $total" + if (left in 1..99) "  ·  only $left left" else "", color = color,
            fontFamily = RiedFonts.Ui, fontSize = 19.sp, lineHeight = 24.sp, maxLines = 1)
        Box(Modifier.width(300.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.1f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((used.toFloat() / total).coerceIn(0f, 1f)).background(color))
        }
        Text("starts over at midnight", color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 1)
    }
}

@Composable
private fun FilterRow(label: String, content: @Composable () -> Unit) = Row(verticalAlignment = Alignment.Top) {
    Text(label, color = Color(0xFFDCE4E8), fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 23.sp,
        modifier = Modifier.width(240.dp).padding(top = 10.dp))
    content()
}

/** One option: gold when chosen. */
@Composable
private fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Surface(
        onClick = onClick, modifier = modifier.height(50.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Gold.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.07f),
            focusedContainerColor = if (selected) Gold else Color.White.copy(alpha = 0.2f),
            contentColor = if (selected) Color(0xFF2A1D06) else Color(0xFFDCE4E8),
            focusedContentColor = if (selected) Color(0xFF2A1D06) else RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(focusedBorder = RiedFocus.border(shape)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
            Text(text, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, maxLines = 1)
        }
    }
}

/** A focusable pill whose ◂ ▸ (Left/Right) change its value; Up/Down move on as usual. */
@Composable
private fun ValuePill(modifier: Modifier = Modifier, onLeft: () -> Unit, onRight: () -> Unit, onOk: () -> Unit = {},
                      content: @Composable (focused: Boolean) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(26.dp)
    Surface(
        onClick = onOk,
        modifier = modifier.height(50.dp).onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent { e ->
            if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
                androidx.compose.ui.input.key.Key.DirectionLeft -> { onLeft(); true }
                androidx.compose.ui.input.key.Key.DirectionRight -> { onRight(); true }
                else -> false
            }
        },
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.07f), focusedContainerColor = Color.White.copy(alpha = 0.16f),
            contentColor = Color(0xFFDCE4E8), focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(focusedBorder = RiedFocus.border(shape)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) { Row(Modifier.fillMaxHeight().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) { content(focused) } }
}

/**
 * Minimum – maximum on one control: ◂ ▸ move the active end ([step] at a time, never past the other); OK switches
 * which end is active. A bar shows the chosen span.
 */
@Composable
private fun RangeControl(lo: Double, hi: Double, min: Double, max: Double, step: Double, format: (Double) -> String,
                         lowLabel: String = "min", highLabel: String = "max", onChange: (Double, Double) -> Unit) {
    var editMax by remember { mutableStateOf(false) }
    fun move(d: Int) {
        if (editMax) onChange(lo, (hi + d * step).coerceIn(lo, max)) else onChange((lo + d * step).coerceIn(min, hi), hi)
    }
    ValuePill(onLeft = { move(-1) }, onRight = { move(1) }, onOk = { editMax = !editMax }) { focused ->
        @Composable fun End(text: String, active: Boolean) = Text(text, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Bold, fontSize = 22.sp,
            color = if (focused && active) Gold else Color(0xFFDCE4E8), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 1, softWrap = false, modifier = Modifier.width(130.dp))
        Text(lowLabel, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 18.sp)
        End(if (focused && !editMax) "◂ ${format(lo)} ▸" else format(lo), !editMax)
        androidx.compose.foundation.Canvas(Modifier.width(300.dp).height(14.dp).padding(horizontal = 12.dp)) {
            val y = size.height / 2
            drawLine(Color.White.copy(alpha = 0.15f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y),
                strokeWidth = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val a = ((lo - min) / (max - min)).toFloat() * size.width; val b = ((hi - min) / (max - min)).toFloat() * size.width
            drawLine(Gold, androidx.compose.ui.geometry.Offset(a, y), androidx.compose.ui.geometry.Offset(b, y),
                strokeWidth = 6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(if (focused && !editMax) Color(0xFFFFF0B8) else Gold, 7.dp.toPx(), androidx.compose.ui.geometry.Offset(a, y))
            drawCircle(if (focused && editMax) Color(0xFFFFF0B8) else Gold, 7.dp.toPx(), androidx.compose.ui.geometry.Offset(b, y))
        }
        End(if (focused && editMax) "◂ ${format(hi)} ▸" else format(hi), editMax)
        Text(highLabel, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 18.sp)
    }
}

/** "Checking films · 37 of about 220" with a bar, so the first build feels close to done rather than stuck. */
@Composable
private fun Progress(done: Int, total: Int) {
    val frac by animateFloatAsState(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f, tween(400), label = "progress")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 20.dp).height(68.dp)) {
        Text(if (total > 0) "Checking films · $done of about $total" else "Finding good scares…",
            color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
        Box(Modifier.width(640.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Brush.horizontalGradient(listOf(RiedColors.Green, RiedColors.Violet))))
        }
    }
}

@Composable
private fun Message(text: String, action: String?, onAction: (() -> Unit)?, focus: FocusRequester? = null) {
    val own = remember { FocusRequester() }
    val f = focus ?: own
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp),
        modifier = Modifier.fillMaxSize().padding(top = 400.dp)) {
        Text(text, color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontSize = 30.sp)
        if (action != null && onAction != null) {
            RiedButton(onClick = onAction, text = action, modifier = Modifier.focusRequester(f))
            LaunchedEffect(Unit) { runCatching { f.requestFocus() } }
        }
    }
}

@Composable
private fun Covers(deal: List<Film>, allSpin: Int, loading: Boolean, stagger: Boolean = true, animate: Boolean = true, onOpen: (Film) -> Unit, onSpinOne: (Int) -> Unit,
                   onSpinAll: () -> Unit, covers: List<FocusRequester>, onFocused: (Int) -> Unit, modifier: Modifier,
                   shuffleFocus: FocusRequester? = null, filterFocus: FocusRequester? = null) {
    // Left/Right move cover to cover (never stopping on the ↻ buttons between them); Up reaches the ↻.
    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = modifier.fillMaxWidth()) {
        repeat(3) { i ->
            FilmColumn(deal.getOrNull(i), i, allSpin, loading, stagger, animate, onOpen, { onSpinOne(i) }, onSpinAll,
                coverFocus = covers[i], onFocused = { onFocused(i) }, leftCover = covers.getOrNull(i - 1), rightCover = covers.getOrNull(i + 1),
                shuffleFocus = shuffleFocus, filterFocus = filterFocus)
        }
    }
}

private val Gold = Color(0xFFE8C46A)
private val GoldDeep = Color(0xFF9C7424)
private const val COVER_W = 510
private const val COVER_H = 765

/** One film: scores above, the cover (with ↻ and the gold badge on its corners), facts and story below. */
@Composable
private fun FilmColumn(film: Film?, index: Int, allSpin: Int, loading: Boolean, stagger: Boolean, animate: Boolean, onOpen: (Film) -> Unit,
                       onSpinOne: () -> Unit, onSpinAll: () -> Unit, coverFocus: FocusRequester, onFocused: () -> Unit,
                       leftCover: FocusRequester?, rightCover: FocusRequester?,
                       shuffleFocus: FocusRequester?, filterFocus: FocusRequester?) {
    // Reel: spins whenever this slot gets a different film (one ↻) or a full deal happens (staggered left → right).
    // Only the film that has been *revealed* is shown: a new one arriving counts as spinning from its very first frame
    // (a flag set in an effect left one frame where the next film's scores and cover peeked through).
    var revealed by remember { mutableStateOf(if (!animate && !loading) film?.imdbId else null) }
    var reeling by remember { mutableStateOf(false) } // a full deal restarted the reel for the same slot
    val spinning = loading || film == null || reeling || revealed != film.imdbId
    val sweep = remember { Animatable(-1f) }
    val settle = remember { Animatable(1f) }
    val mosaic = remember { Animatable(0f) } // the spin's progress: faint big circles → finer → the poster
    val photo = remember { Animatable(1f) }  // the real poster fading in over the finest mosaic
    // The next poster is loaded in the background as soon as the film is known; its colours drive the mosaic.
    val ctx = LocalContext.current
    var grid by remember { mutableStateOf<IntArray?>(null) }
    LaunchedEffect(film?.posterUrl) { grid = null; film?.posterUrl?.let { grid = posterGrid(ctx, it) } }
    LaunchedEffect(film?.imdbId, allSpin, loading) {
        if (!animate && !loading && film != null) { revealed = film.imdbId; reeling = false; photo.snapTo(1f); return@LaunchedEffect } // already known
        reeling = true
        if (loading || film == null) { // no film yet: the faint big circles breathe
            mosaic.snapTo(0f)
            while (true) { mosaic.animateTo(0.3f, tween(1400)); mosaic.animateTo(0.02f, tween(1400)) }
        }
        photo.snapTo(0f); mosaic.snapTo(0f)
        mosaic.animateTo(1f, tween((SPIN_MS + (if (stagger) STAGGER_MS * index else 0L)).toInt(), easing = LinearEasing))
        revealed = film.imdbId; reeling = false
        settle.snapTo(0.97f); sweep.snapTo(-1f)
        kotlinx.coroutines.coroutineScope {
            launch { photo.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
            launch { settle.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch { sweep.animateTo(2f, tween(1100, easing = LinearEasing)) }
        }
    }
    // ↻ overlaps the cover's corner, so it isn't "above" it for the D-pad: link the two explicitly.
    val spinFocus = remember { FocusRequester() }
    Column(Modifier.width(COVER_W.dp + 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Scores above the cover.
        // While spinning: shimmering placeholders ("as if deciding"); on landing the real text fades and rises in.
        Ghost(film.takeIf { !spinning }, Modifier.height(40.dp), skeleton = {
            // Three short pills where the three scores (🍅 · 🍿 · ★) will be.
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) { repeat(3) { GhostBar(104.dp, 24.dp) } }
        }) { f ->
            Text(scoreLine(f), color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Bold, fontSize = 25.sp, maxLines = 1)
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.size(COVER_W.dp, COVER_H.dp)) {
            // Behind the (transparent while spinning) cover, unclipped: the first big circles spill past its edges.
            // Read through derivedStateOf: only the moment the photo is fully in recomposes, not every frame of its fade.
            val photoIn by remember { androidx.compose.runtime.derivedStateOf { photo.value >= 1f } }
            if (spinning || film == null || !photoIn) Mosaic({ if (spinning || film == null) mosaic.value else 1f }, grid)
            var focused by remember { mutableStateOf(false) }
            // Focus: the cover grows while a gold halo and edge fade in together (no instant shadow "blink").
            val glow by animateFloatAsState(if (focused) 1f else 0f, tween(if (focused) 320 else 160), label = "glow")
            Surface(
                onClick = { if (!spinning && film != null) onOpen(film) },
                modifier = Modifier.focusRequester(coverFocus)
                    .focusProperties {
                        if (film != null) up = spinFocus
                        left = leftCover ?: FocusRequester.Cancel
                        right = rightCover ?: FocusRequester.Cancel
                        if (filterFocus != null) down = filterFocus // the filter panel slides up
                    }
                    .fillMaxSize().onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
                    .graphicsLayer { scaleX = settle.value; scaleY = settle.value }
                    .drawBehind {
                        if (glow <= 0.01f) return@drawBehind
                        val rings = 7; val spread = 22.dp.toPx(); val r = 14.dp.toPx()
                        for (k in rings downTo 1) {
                            val g = spread * k / rings
                            drawRoundRect(Gold.copy(alpha = 0.06f * glow * (rings - k + 1) / rings),
                                topLeft = androidx.compose.ui.geometry.Offset(-g, -g),
                                size = androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r + g))
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        if (glow > 0.01f) drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF0B8), Gold, GoldDeep)), alpha = glow,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(7.dp.toPx()))
                    },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                // Transparent: while spinning, the mosaic forms on the screen's own background (no coloured card).
                colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
            ) {
                if (spinning || film == null) Box(Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize()) {
                    AsyncImage(film.posterUrl, film.title, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = photo.value })
                    // Gold light sweeping across a newly revealed cover.
                    Box(Modifier.fillMaxSize().graphicsLayer { translationX = sweep.value * size.width }
                        .background(Brush.linearGradient(listOf(Color.Transparent, Color(0x55FFF3C4), Color(0x99FFF8DC), Color(0x55FFF3C4), Color.Transparent),
                            start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(260f, 600f))))
                }
            }
            // ↻ stays on screen while its card spins: it keeps focus, so pressing again just spins again.
            if (film != null) {
                // zIndex: a focused cover is lifted above its neighbours; the ↻ must stay on top of it.
                SpinButton(onSpinOne, onSpinAll, Modifier.align(Alignment.TopStart).offset(x = (-16).dp, y = (-10).dp).zIndex(2f)
                    .focusRequester(spinFocus).focusProperties { down = coverFocus; if (shuffleFocus != null) up = shuffleFocus })
            }
        }
        Spacer(Modifier.height(16.dp))
        Ghost(film.takeIf { !spinning }, Modifier.fillMaxWidth(), skeleton = {
            // Line for line where the real text goes: facts (gold, one line), cast, then up to four story lines.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GhostLine(400.dp, 28.dp, 18.dp)
                GhostLine(330.dp, 26.dp, 15.dp, Modifier.padding(top = 2.dp))
                GhostLine(560.dp, 29.dp, 18.dp, Modifier.padding(top = 8.dp))
                GhostLine(560.dp, 29.dp, 18.dp); GhostLine(530.dp, 29.dp, 18.dp); GhostLine(360.dp, 29.dp, 18.dp)
            }
        }) { film -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(factsLine(film), color = Gold, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            film.cast?.let {
                Text(it, color = Color(0xFFB8C4CA), fontFamily = RiedFonts.Ui, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp))
            }
            Text(film.brief, color = Color(0xFFDCE4E8), fontFamily = RiedFonts.Ui, fontSize = 23.sp, lineHeight = 29.sp,
                maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp))
        } }
    }
}

/**
 * Skeleton while the card spins, then the real text fades in over it once the cover lands (no sliding).
 * Keyed by film, so the next film's text never shows before its reveal.
 */
@Composable
private fun Ghost(film: Film?, modifier: Modifier, skeleton: @Composable () -> Unit, content: @Composable (Film) -> Unit) {
    androidx.compose.animation.AnimatedContent(
        targetState = film, modifier = modifier, contentAlignment = Alignment.TopCenter, contentKey = { it?.imdbId },
        transitionSpec = {
            val enter = androidx.compose.animation.fadeIn(tween(if (targetState == null) 200 else 450, delayMillis = if (targetState == null) 0 else 80))
            (enter togetherWith androidx.compose.animation.fadeOut(tween(if (targetState == null) 160 else 300))) using null
        },
        label = "ghost",
    ) { f ->
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { if (f == null) skeleton() else content(f) }
    }
}

/** A text line's placeholder: a [bar]-tall shimmer centred in a [line]-tall row (the real text's line height). */
@Composable
private fun GhostLine(width: androidx.compose.ui.unit.Dp, line: androidx.compose.ui.unit.Dp, bar: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) =
    Box(modifier.height(line), contentAlignment = Alignment.Center) { GhostBar(width, bar) }

/** One shimmering placeholder line. */
@Composable
private fun GhostBar(width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) =
    no.ried.riedtv.ui.home.LoadingShimmer(Modifier.width(width).height(height).clip(RoundedCornerShape(height / 2)))

/** ↻ on the cover's corner: press → new film for this slot; hold → all three. */
@Composable
private fun SpinButton(onSpinOne: () -> Unit, onSpinAll: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onSpinOne, onLongClick = onSpinAll,
        modifier = modifier.size(60.dp),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        // Solid dark disc with a thick gold ring: readable on any poster colour.
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xF2050809), focusedContainerColor = Gold,
            contentColor = Color(0xFFFFF0B8), focusedContentColor = Color(0xFF2A1D06)),
        border = ClickableSurfaceDefaults.border(
            border = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(4.dp, Gold), shape = CircleShape),
            focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(4.dp, Color(0xFFFFF0B8)), shape = CircleShape)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("↻", fontFamily = RiedFonts.Ui, fontWeight = FontWeight.Bold, fontSize = 32.sp)
        }
    }
}

