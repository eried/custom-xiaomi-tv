@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package no.ried.riedtv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import no.ried.riedtv.ui.theme.RiedButton
import androidx.tv.material3.Text
import no.ried.riedtv.data.apps.AppEntry
import no.ried.riedtv.ui.theme.RiedColors
import no.ried.riedtv.ui.theme.RiedFonts

/** "+" tile: grid of every launchable app that is not pinned yet. */
@Composable
fun AppPicker(apps: List<AppEntry>, pinned: Set<String>, onStore: () -> Unit, onPick: (AppEntry) -> Unit) {
    val first = remember { FocusRequester() }
    val choices = apps.filter { it.pkg !in pinned }
    Column(Modifier.fillMaxSize().background(Color(0xE6030609)).padding(start = 64.dp, end = 64.dp, top = 80.dp)) {
        Text("ADD AN APP", color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = 4.sp)
        LazyVerticalGrid(
            GridCells.Fixed(5), contentPadding = PaddingValues(vertical = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item(key = "store") {
                AppTile(onClick = onStore, modifier = Modifier.focusRequester(first)) {
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                        Text("Get more apps · Play Store", color = RiedColors.Ink, fontFamily = RiedFonts.Ui, fontWeight = FontWeight.SemiBold, fontSize = 24.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            itemsIndexed(choices, key = { _, a -> a.pkg }) { _, app ->
                AppTile(onClick = { onPick(app) }) { AppBanner(app) }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

/**
 * Long-press (hold OK) on a tile: move, remove (pinned row only: [onMove]/[onRemove] null hides them),
 * close app, app info, Play Store.
 */
@Composable
fun AppEditDialog(
    app: AppEntry, onMove: ((Int) -> Unit)?, onRemove: (() -> Unit)?,
    onInfo: (() -> Unit)?, onStore: (() -> Unit)?, onDone: () -> Unit,
    canClose: Boolean = onInfo != null,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var closeNote by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val details by androidx.compose.runtime.produceState<no.ried.riedtv.data.apps.AppDetails?>(null, app.pkg) {
        value = if (app.pkg == no.ried.riedtv.data.apps.MACHINE_ID) no.ried.riedtv.data.apps.AppDetails(null, null, null, null)
            else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { no.ried.riedtv.data.apps.readAppDetails(ctx, app.pkg) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xF0030609)).ignoreHeldOk()
        .focusProperties { exit = { FocusRequester.Cancel } }.focusGroup(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(app.label, color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 40.sp)
            val d = details
            val lines = listOfNotNull(
                d?.version?.let { "Version $it" },
                d?.lastUsedMs?.let { "Last used " + no.ried.riedtv.data.apps.ago(it) } ?: d?.let { "Not used this week" },
                d?.todayMs?.takeIf { it > 60_000 }?.let { "Today " + no.ried.riedtv.data.apps.duration(it) },
                d?.sizeBytes?.let { "Size " + no.ried.riedtv.data.apps.bytes(it) },
            )
            Text(if (app.pkg == no.ried.riedtv.data.apps.MACHINE_ID) "Built into RIEDTV" else if (d == null) "…" else lines.joinToString("  ·  "), color = RiedColors.Dim, fontFamily = RiedFonts.Ui, fontSize = 25.sp)
            if (onMove != null && onRemove != null) MenuGroup("Arrange") {
                RiedButton(onClick = { onMove(-1) }, text = "◀  Move left")
                RiedButton(onClick = { onMove(1) }, text = "Move right  ▶")
                RiedButton(onClick = { onRemove(); onDone() }, text = "Remove from row")
            }
            // Built-in entries (the Suggestion Machine) have no process, settings page or store listing.
            // Close app: Android's real force stop, run as the box's shell (an ordinary app can't stop another one);
            // afterwards it checks that no process is left, so "Closed" is only said when it's true.
            if (onInfo != null && onStore != null) MenuGroup("App") {
                if (canClose) RiedButton(onClick = {
                    scope.launch {
                        val shell = (ctx.applicationContext as no.ried.riedtv.RiedApp).shell
                        val cmd = no.ried.riedtv.data.apps.TaskManager.closeCommand(app.pkg) ?: return@launch
                        val out = shell.run(cmd)
                        closeNote = when {
                            out == null -> "Allow RIEDTV's debugging on the TV first (tick Always allow)"
                            no.ried.riedtv.data.apps.TaskManager.closed(out) -> "Closed ✓"
                            else -> "It started again by itself"
                        }
                    }
                }, text = "Close app")
                RiedButton(onClick = { onInfo(); onDone() }, text = "App info")
                RiedButton(onClick = { onStore(); onDone() }, text = "Play Store")
            }
            closeNote?.let { Text(it, color = RiedColors.Green, fontFamily = RiedFonts.Ui, fontSize = 22.sp) }
            androidx.compose.foundation.layout.Spacer(Modifier.size(18.dp))
            // Close is preselected: an accidental long-press is undone with a single OK.
            RiedButton(onClick = onDone, text = "Close", modifier = Modifier.focusRequester(first))
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

/**
 * The menu opens while OK is still held (long-press), with Close focused: without this, releasing OK
 * "clicks" Close and the menu vanishes. Swallows OK until it is pressed again inside the menu.
 */
@Composable
private fun Modifier.ignoreHeldOk(): Modifier {
    var armed by remember { mutableStateOf(false) }
    return onPreviewKeyEvent { e ->
        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
        when {
            !ok || armed -> false
            e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0 -> { armed = true; false }
            else -> true // the held key's repeats and its release
        }
    }
}

/** Labelled row of buttons in the app menu (left-aligned label above, buttons below). */
@Composable
private fun MenuGroup(title: String, buttons: @Composable () -> Unit) {
    Column(Modifier.padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title.uppercase(), color = RiedColors.Dim, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 3.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { buttons() }
    }
}

/** The remote's Apps button: every launchable app in a grid; OK opens it, hold OK for its menu. */
@Composable
fun AllAppsGrid(apps: List<AppEntry>, onLaunch: (AppEntry) -> Unit) {
    val first = remember { FocusRequester() }
    val repo = (androidx.compose.ui.platform.LocalContext.current.applicationContext as no.ried.riedtv.RiedApp).apps
    var editing by remember { mutableStateOf<AppEntry?>(null) }
    val tileFocus = remember { mutableMapOf<String, FocusRequester>() }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color(0xF5030609)).padding(start = 64.dp, end = 64.dp, top = 80.dp)) {
        Text("ALL APPS", color = RiedColors.Ink, fontFamily = RiedFonts.Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = 4.sp)
        LazyVerticalGrid(
            GridCells.Fixed(5), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 40.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            itemsIndexed(apps, key = { _, a -> a.pkg }) { i, app ->
                val r = if (i == 0) first else remember(app.pkg) { FocusRequester() }
                tileFocus[app.pkg] = r
                AppTile(onClick = { onLaunch(app) }, onLongClick = { editing = app }, modifier = Modifier.focusRequester(r)) { AppBanner(app) }
            }
            // No separate "Get more apps" tile: the Play Store is already in the grid as an app.
        }
    }
    editing?.takeIf { it.pkg != no.ried.riedtv.data.apps.MACHINE_ID }?.let { app ->
        val close = { editing = null }
        androidx.activity.compose.BackHandler { close() }
        // Same menu as the pinned row, minus Arrange (nothing to move or remove here).
        AppEditDialog(app, onMove = null, onRemove = null,
            onInfo = { repo.openInfo(app.pkg) }, onStore = { repo.openStore(app.pkg) },
            onDone = close)
        androidx.compose.runtime.DisposableEffect(app.pkg) {
            onDispose { tileFocus[app.pkg]?.let { r -> runCatching { r.requestFocus() } } }
        }
    }
    }
    LaunchedEffect(apps.isNotEmpty()) { kotlinx.coroutines.delay(60); runCatching { first.requestFocus() } }
}
