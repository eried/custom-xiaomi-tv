package no.ried.riedtv.ui.search

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import no.ried.riedtv.data.search.SearchResult
import no.ried.riedtv.data.search.searchTargets
import no.ried.riedtv.data.stremio.ContinueItem
import no.ried.riedtv.ui.home.GlassChip
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts
import no.ried.riedtv.ui.theme.RiedFocus
import no.ried.riedtv.ui.theme.focusGlow
import androidx.compose.ui.focus.onFocusChanged
import no.ried.riedtv.ui.theme.RiedButton

/**
 * Full-screen search. Starts listening immediately (English); partial results show live.
 * Results: Stremio library matches, then "search in" YouTube / Stremio / NRK TV. Back closes cleanly.
 */
@OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class) // history write must outlive the closing screen
@Composable
fun SearchScreen(library: List<ContinueItem>, onClose: () -> Unit, voicePresses: Int = 0, initialQuery: String? = null) {
    val context = LocalContext.current
    var query by remember { mutableStateOf(initialQuery.orEmpty()) }
    var listenRequest by remember { mutableIntStateOf(if (initialQuery == null) 1 else 0) }
    val targets = remember(query) { searchTargets(query, library) }
    val shortcuts = targets.filter { it.subtitle.startsWith("Search in") }
    val libraryHits = targets - shortcuts.toSet()
    // Real results from Stremio (Cinemeta) and NRK TV; null while loading. Debounced while speech is partial.
    val http = (context.applicationContext as no.ried.riedtv.RiedApp).http
    var catalog by remember { mutableStateOf<List<SearchResult>?>(emptyList()) }
    LaunchedEffect(query) {
        if (query.isBlank()) { catalog = emptyList(); return@LaunchedEffect }
        catalog = null
        delay(450)
        catalog = no.ried.riedtv.data.search.CatalogSearch.search(http, query)
    }
    val results = libraryHits + catalog.orEmpty().filterNot { c -> libraryHits.any { it.title.equals(c.title, true) && it.intent.pkg == c.intent.pkg } }
    val firstResult = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    val mic = remember { FocusRequester() }

    // Shared recognizer (RiedApp.voice): the remote button already started it on key-down, so nothing is lost
    // while this screen opens. Here we only observe it, or start it for the on-screen mic / a typed-first open.
    val voice = (context.applicationContext as no.ried.riedtv.RiedApp).voice
    val vs by voice.state.collectAsState()
    val listening = vs.listening
    LaunchedEffect(vs.session, vs.text) { if (vs.session > 0 && vs.text.isNotBlank()) query = vs.text }
    LaunchedEffect(listenRequest) {
        if (listenRequest == 0) return@LaunchedEffect
        if (listenRequest == 1 && voice.startedRecently()) return@LaunchedEffect // already listening since the key press
        query = ""; voice.start()
    }
    val status = when {
        vs.listening && !vs.ready -> "One moment…"
        vs.listening -> "Listening… speak now"
        vs.error && query.isBlank() -> "Didn't catch that — press the mic to try again"
        else -> ""
    }
    // The remote's mic button toggles listening while search is open (see VoiceCapture.toggle).
    DisposableEffect(Unit) { voice.searchOpen = true; onDispose { voice.searchOpen = false } }
    // Mic pressed again while search is open. Via our remote service it was already started (or stopped, and then
    // no press arrives here); via the system voice intent we decide here: listening → stop, otherwise listen again.
    val pressesAtOpen = remember { voicePresses }
    LaunchedEffect(voicePresses) {
        if (voicePresses == pressesAtOpen) return@LaunchedEffect
        when {
            voice.startedRecently(800) -> { query = ""; runCatching { mic.requestFocus() } }
            listening -> voice.stop()
            else -> { query = ""; voice.start(); runCatching { mic.requestFocus() } }
        }
    }
    // Listening stopped by the user (mic pressed again) → text box, whether or not something was heard.
    LaunchedEffect(vs.session, vs.stopped) { if (vs.stopped) { delay(60); runCatching { field.requestFocus() } } }

    // Speech ended with nothing heard → text box, ready to type or press the remote's mic again.
    var heard by remember { mutableStateOf(false) }
    LaunchedEffect(listening) {
        if (listening) heard = true
        else if (heard && query.isBlank()) { delay(150); if (query.isBlank()) runCatching { field.requestFocus() } }
    }
    // Once speech is done by itself and there are results, put focus on the first one — unless the user has typed
    // since (results arriving while typing must not pull focus out of the text box).
    var typed by remember { mutableStateOf(false) }
    LaunchedEffect(vs.session) { typed = false } // a new voice search
    LaunchedEffect(listening, results.isNotEmpty(), shortcuts.isNotEmpty()) {
        if (!typed && !listening && !vs.stopped && (results.isNotEmpty() || shortcuts.isNotEmpty())) { delay(80); runCatching { firstResult.requestFocus() } }
    }
    val prefs = (context.applicationContext as no.ried.riedtv.RiedApp).prefs
    val history by prefs.searchHistory.collectAsState(emptyList())
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val firstRecent = remember { FocusRequester() }
    fun open(r: SearchResult) {
        voice.cancel()
        // Remember what was actually searched for (not every partial word the recognizer produced).
        val q = query
        kotlinx.coroutines.GlobalScope.launch { prefs.addSearch(q) }
        runCatching { context.startActivity(r.intent.toIntent()) }.onFailure {
            r.intent.pkg?.let { p -> context.packageManager.getLeanbackLaunchIntentForPackage(p)?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
        }
        onClose()
    }
    BackHandler { voice.cancel(); onClose() }

    val pulse by rememberInfiniteTransition(label = "mic").animateFloat(1f, 0.35f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "p")

    Column(Modifier.fillMaxSize().background(Color(0xFC030609)).padding(start = 44.dp, end = 64.dp, top = 150.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // Mic: OK starts listening; OK while listening stops (keeping what was said so far).
            // Stopping moves to the text box (the remote's mic button starts listening again from anywhere).
            RiedButton(onClick = { if (listening) voice.stop() else listenRequest++ }, modifier = Modifier.focusRequester(mic), height = 84.dp) {
                androidx.tv.material3.Icon(androidx.compose.ui.res.painterResource(no.ried.riedtv.R.drawable.ic_mic), "Microphone",
                    tint = if (listening) RiedColors.Red else RiedColors.Ink,
                    modifier = Modifier.size(40.dp).alpha(if (listening) pulse else 0.85f))
            }
            Box(Modifier.weight(1f).height(84.dp).background(Color.White.copy(alpha = 0.08f), RiedFocus.Shape).padding(horizontal = 34.dp),
                contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text(status.ifEmpty { "Say or type a title…" }, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 34.sp)
                BasicTextField(
                    value = query, onValueChange = { query = it; typed = true }, singleLine = true,
                    textStyle = TextStyle(color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 34.sp),
                    cursorBrush = SolidColor(RiedColors.Green),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runCatching { firstResult.requestFocus() } }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field),
                )
            }
            if (query.isNotEmpty()) RiedButton(
                onClick = { voice.cancel(); query = ""; runCatching { mic.requestFocus() } },
                icon = no.ried.riedtv.R.drawable.ic_close, text = null, height = 84.dp,
            )
        }
        if (query.isBlank() && history.isNotEmpty() && !listening) {
            SectionTitle("RECENT")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(start = 20.dp, top = 14.dp, bottom = 14.dp, end = 64.dp)) {
                itemsIndexed(history) { i, h ->
                    RecentEntry(h, if (i == 0) Modifier.focusRequester(firstRecent) else Modifier) { voice.cancel(); query = h }
                }
                item {
                    // A real button (filled, with an icon) so it reads differently from the plain-text entries.
                    RiedButton(onClick = { scope.launch { prefs.clearSearchHistory() }; runCatching { mic.requestFocus() } },
                        text = "Clear history", icon = no.ried.riedtv.R.drawable.ic_close, height = 64.dp, fontSize = 24.sp,
                        container = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(start = 16.dp))
                }
            }
        }
        if (status.isNotEmpty() && query.isNotEmpty()) Text(status, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 22.sp, modifier = Modifier.padding(top = 14.dp, start = 100.dp))
        val firstIsShortcut = results.isEmpty() && catalog != null
        if (query.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            // Start padding leaves room for the focused card's scale + focus ring (it was clipped on the left).
            LazyRow(horizontalArrangement = Arrangement.spacedBy(22.dp), contentPadding = PaddingValues(start = 20.dp, top = 14.dp, bottom = 14.dp, end = 64.dp)) {
                itemsIndexed(results) { i, r -> PosterCard(r, if (i == 0) Modifier.focusRequester(firstResult) else Modifier) { open(r) } }
                if (catalog == null) items(4) { no.ried.riedtv.ui.home.LoadingShimmer(Modifier.width(190.dp).height(285.dp).clip(RiedFocus.Shape)) }
                else if (results.isEmpty()) item { Text("No matches in Stremio or NRK TV", color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 26.sp, modifier = Modifier.padding(top = 20.dp)) }
            }
            SectionTitle("SEARCH IN")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(22.dp), contentPadding = PaddingValues(start = 20.dp, top = 14.dp, bottom = 14.dp, end = 64.dp)) {
                itemsIndexed(shortcuts) { i, r -> ResultCard(r, if (i == 0 && firstIsShortcut) Modifier.focusRequester(firstResult) else Modifier) { open(r) } }
            }
        }
    }
    // Focus the mic, not the text box: the on-screen keyboard only appears if the owner moves to the box.
    LaunchedEffect(Unit) { delay(60); runCatching { mic.requestFocus() } }
}

/** A recent search: just the text (no box); focus shows a soft highlight and the aurora ring. */
@Composable
private fun RecentEntry(text: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.height(64.dp),
        shape = ClickableSurfaceDefaults.shape(RiedFocus.Shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.White.copy(alpha = 0.10f),
            contentColor = RiedColors.Dim, focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(focusedBorder = RiedFocus.border()),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text, fontFamily = RiedFonts.Ui, fontSize = 28.sp, maxLines = 1)
        }
    }
}

@Composable
private fun SectionTitle(t: String) = Text(t, color = RiedColors.Dim, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold,
    fontSize = 22.sp, letterSpacing = 4.sp, modifier = Modifier.padding(start = 24.dp, top = 26.dp))

/** Poster result (Stremio / NRK / library): image with title + source underneath on a dark gradient. */
@Composable
private fun PosterCard(r: SearchResult, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick, modifier = modifier.focusGlow(focused).onFocusChanged { focused = it.isFocused }.width(190.dp).height(285.dp),
        shape = ClickableSurfaceDefaults.shape(RiedFocus.Shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF141B22), focusedContainerColor = Color(0xFF141B22),
            contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(focusedBorder = RiedFocus.border()),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(Modifier.fillMaxSize()) {
            // 0 = loading, 1 = shown, 2 = failed/no image → a title card in aurora colours instead of an endless shimmer.
            var img by remember(r.imageUrl) { mutableIntStateOf(if (r.imageUrl == null) 2 else 0) }
            if (img == 0) no.ried.riedtv.ui.home.LoadingShimmer(Modifier.fillMaxSize())
            if (img == 2) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0E2A24), Color(0xFF1B1530)))))
            if (r.imageUrl != null && img != 2) coil.compose.AsyncImage(r.imageUrl, r.title, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(), onSuccess = { img = 1 }, onError = { img = 2 })
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
                .padding(start = 12.dp, end = 12.dp, top = 30.dp, bottom = 10.dp)) {
                Text(r.title, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, maxLines = 2, lineHeight = 24.sp)
                Text(r.subtitle, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 17.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ResultCard(r: SearchResult, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.width(300.dp).height(110.dp),
        shape = ClickableSurfaceDefaults.shape(RiedFocus.Shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.07f), focusedContainerColor = Color.White.copy(alpha = 0.18f),
            contentColor = RiedColors.Ink, focusedContentColor = RiedColors.Ink),
        border = ClickableSurfaceDefaults.border(focusedBorder = RiedFocus.border(RoundedCornerShape(16.dp))),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.Bottom) {
            Text(r.title, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, maxLines = 1)
            Text(r.subtitle, color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 23.sp, maxLines = 1)
        }
    }
}
