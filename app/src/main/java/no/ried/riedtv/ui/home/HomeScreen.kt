@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package no.ried.riedtv.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import no.ried.riedtv.ui.intro.BootIntro
import no.ried.riedtv.data.stremio.StremioResult
import no.ried.riedtv.ui.settings.StremioLogin
import no.ried.riedtv.ui.web.AuroraWebScreen
import no.ried.riedtv.ui.search.SearchScreen
import no.ried.riedtv.ui.settings.SettingsHost
import no.ried.riedtv.ui.screensaver.ScreensaverContent
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.ried.riedtv.data.apps.AppEntry

sealed interface Overlay {
    data object None : Overlay
    data object Picker : Overlay
    data class Edit(val app: AppEntry) : Overlay
    data object Stremio : Overlay
    data object Aurora : Overlay
    data object Settings : Overlay
    data object Screensaver : Overlay
    data object Search : Overlay
    data object AllApps : Overlay
    /** Left at the left edge: TV inputs and running apps. */
    data object Quick : Overlay
    /** Movie Roulette; [spin] = opened by "More…": deal three new films with the spin. */
    data class Machine(val spin: Boolean = false) : Overlay
}

private fun builtIn(app: AppEntry) = app.pkg == no.ried.riedtv.data.apps.MACHINE_ID

@Composable
fun HomeScreen(vm: HomeViewModel) {
    val aurora by vm.aurora.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val interval by vm.intervalMs.collectAsStateWithLifecycle()
    val pinned by vm.pinnedApps.collectAsStateWithLifecycle()
    val all by vm.allApps.collectAsStateWithLifecycle()
    val stremio by vm.stremio.collectAsStateWithLifecycle()
    val stremioAuth by vm.prefs.stremioAuth.collectAsStateWithLifecycle(null)
    val keyMapRaw by vm.prefs.keyMap.collectAsStateWithLifecycle(null)
    // The remote-key badges show only when Up/Down runs past the top or bottom of home, then fade away 10 s later.
    var badgesShown by remember { mutableStateOf(false) }
    var badgePulse by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(badgePulse) { if (badgePulse > 0) { badgesShown = true; kotlinx.coroutines.delay(10_000); badgesShown = false } }
    val badges = remember(keyMapRaw) { no.ried.riedtv.data.keys.KeyMap.badges(no.ried.riedtv.data.keys.KeyMap.decode(keyMapRaw)) }
    var overlay by remember { mutableStateOf<Overlay>(Overlay.None) }
    var settingsPage by remember { mutableStateOf("main") }
    val ctxApp = vm.getApplication<no.ried.riedtv.RiedApp>()
    val suggest by ctxApp.suggest.state.collectAsStateWithLifecycle()
    val suggestOnHome by vm.prefs.suggestOnHome.collectAsStateWithLifecycle(true) // "keys" when the machine asks for its keys
    val searchRequests by vm.searchRequests.collectAsStateWithLifecycle()
    LaunchedEffect(searchRequests) { if (searchRequests > 0) overlay = Overlay.Search }
    val settingsReq by vm.settingsRequest.collectAsStateWithLifecycle()
    LaunchedEffect(settingsReq) { if (settingsReq > 0) overlay = Overlay.Settings }
    val quickReq by vm.quickRequest.collectAsStateWithLifecycle()
    LaunchedEffect(quickReq) { if (quickReq > 0) overlay = Overlay.Quick }
    val machineReq by vm.machineRequest.collectAsStateWithLifecycle()
    LaunchedEffect(machineReq) { if (machineReq > 0) overlay = Overlay.Machine() }
    val homeReq by vm.homeRequest.collectAsStateWithLifecycle()
    LaunchedEffect(homeReq) { if (homeReq > 0) overlay = Overlay.None }
    val allAppsReq by vm.allAppsRequest.collectAsStateWithLifecycle()
    LaunchedEffect(allAppsReq) { if (allAppsReq > 0) overlay = Overlay.AllApps }
    val ssPreview by vm.screensaverPreview.collectAsStateWithLifecycle()
    LaunchedEffect(ssPreview) { if (ssPreview > 0) overlay = Overlay.Screensaver }
    val learnReq by vm.learnRequest.collectAsStateWithLifecycle()
    LaunchedEffect(learnReq) { if (learnReq != null) overlay = Overlay.Settings }
    val appsFocus = remember { FocusRequester() }
    val resumeFocus = remember { FocusRequester() }
    val episodesFocus = remember { FocusRequester() }
    var userMoved by remember { mutableStateOf(false) } // any key press since the home screen appeared
    var keyPresses by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val focusMemory = remember { FocusMemory() }
    // D-pad: the nearest element in line (Android's geometric search); right after a move, the opposite key goes
    // back where you came from (one-position buffer, [NavBuffer]). Overlays have their own buffer.
    val overlayMemory = remember { FocusMemory() }
    val hasHero = (stremio as? StremioResult.Items)?.items?.isNotEmpty() == true
    val hasSide = ((stremio as? StremioResult.Items)?.items?.size ?: 0) > 1 ||
        (suggestOnHome && (suggest as? no.ried.riedtv.data.suggest.SuggestState.Ready)?.deal?.isNotEmpty() == true)
    val showIntro by vm.showIntro.collectAsStateWithLifecycle()
    var logoBounds by remember { mutableStateOf<Rect?>(null) }

    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // Pressing Right where focus can't move any further (end of a row, Up next, top-right) opens Settings.
    // onKeyEvent (not preview): runs after the focused element had its chance (e.g. "+" / Up next open Settings themselves).
    val sounds = (vm.getApplication<android.app.Application>() as no.ried.riedtv.RiedApp).sounds
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
        userMoved = true
        keyPresses++
        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown)
            no.ried.riedtv.ui.theme.soundFor(e.nativeKeyEvent.keyCode, e.nativeKeyEvent.repeatCount)?.let(sounds::play)
        false
    }.homeNav({ focusMemory }, enabled = { overlay == Overlay.None && showIntro == false }, onRightEdge = { overlay = Overlay.Settings },
        onLeftEdge = { overlay = Overlay.Quick }, onVerticalEdge = { badgePulse++ })
        .navBuffer { overlayMemory }.onKeyEvent { e ->
        if (overlay != Overlay.None || showIntro != false) return@onKeyEvent false
        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.DirectionRight) {
            if (!focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Right) && e.nativeKeyEvent.repeatCount == 0) overlay = Overlay.Settings
            true
        } else false
    }) {
        BackgroundSlideshow(photos.orEmpty(), interval)
        // While an overlay is open the home controls behind it can't take focus (Left/Right must stay in the overlay).
        // The home controls form one group that remembers its last focused element (focusRestorer):
        // closing Settings/menus/search returns exactly where you were.
        Box(Modifier.fillMaxSize()) { androidx.compose.runtime.CompositionLocalProvider(LocalFocusMemory provides focusMemory) {
            TopBar(
                aurora = aurora, logoVisible = showIntro == false,
                onLogoBounds = { logoBounds = it },
                onSearch = { overlay = Overlay.Search }, onSettings = { overlay = Overlay.Settings }, onAurora = { overlay = Overlay.Aurora },
                onSystemSettings = {
                    runCatching { ctxApp.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                modifier = Modifier.align(Alignment.TopStart),
            )
            ContinueWatching(
                items = (stremio as? StremioResult.Items)?.items.orEmpty(),
                // Signed in but no answer yet (or still retrying): skeleton cards instead of an empty screen.
                loading = stremioAuth != null && (stremio == null || stremio == StremioResult.Network),
                picks = if (suggestOnHome) (suggest as? no.ried.riedtv.data.suggest.SuggestState.Ready)?.deal.orEmpty() else emptyList(),
                onPick = { no.ried.riedtv.ui.suggest.openInStremio(ctxApp, it) },
                onMore = { overlay = Overlay.Machine(spin = true) },
                onPlay = vm::play,
                down = appsFocus,
                paused = overlay != Overlay.None,
            resume = resumeFocus,
                episodes = episodesFocus,
            onRightEdge = { overlay = Overlay.Settings },
                modifier = Modifier.padding(top = 250.dp),
            )
            AppsRow(
                apps = pinned,
                badges = badges,
                badgesShown = badgesShown,
                onLaunch = { vm.launch(it.pkg) },
                onEdit = { overlay = Overlay.Edit(it) },
                onAdd = { overlay = Overlay.Picker },
            onRightEdge = { overlay = Overlay.Settings },
                firstFocus = appsFocus,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 40.dp, bottom = 44.dp),
            )
        } }

        // Overlays fade in/out instead of popping.
        androidx.compose.animation.AnimatedContent(
            targetState = overlay,
            transitionSpec = {
                // Settings has its own single slide-in; everything else fades. No SizeTransform: it grew
                // overlays out of the top-left corner.
                val spec = if (targetState == Overlay.Settings || initialState == Overlay.Settings || targetState == Overlay.Search)
                    androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200))
                spec using null
            },
            label = "overlay",
            // Overlays keep focus inside themselves (Left/Right can't leak to the home screen behind).
            // Only while one is open: during the close fade, focus must be free to go straight back to the home control
            // (trapped, it fell to the first button — search — when the overlay vanished, then jumped back).
            modifier = Modifier.fillMaxSize().focusProperties {
                exit = { if (overlay != Overlay.None) androidx.compose.ui.focus.FocusRequester.Cancel else androidx.compose.ui.focus.FocusRequester.Default }
            }.focusGroup(),
        ) { shown -> androidx.compose.runtime.CompositionLocalProvider(LocalFocusMemory provides overlayMemory) {
        when (val o = shown) {
            Overlay.None -> Unit
            Overlay.Quick -> QuickPanel(onClose = { overlay = Overlay.None })
            Overlay.AllApps -> AllAppsGrid(all, onLaunch = { if (builtIn(it)) vm.launch(it.pkg) else { vm.launch(it.pkg); overlay = Overlay.None } })
            is Overlay.Machine -> no.ried.riedtv.ui.suggest.MachineScreen(onClose = { overlay = Overlay.None }, onKeys = { settingsPage = "keys"; overlay = Overlay.Settings }, spinOnOpen = o.spin)
            Overlay.Picker -> AppPicker(all, pinned.map { it.pkg }.toSet(), onStore = { vm.launch("com.android.vending"); overlay = Overlay.None }) { vm.pin(it.pkg); overlay = Overlay.None }
            Overlay.Stremio -> StremioLogin(
                api = (vm.getApplication<android.app.Application>() as no.ried.riedtv.RiedApp).stremio,
                signedIn = stremioAuth != null, expired = stremio == StremioResult.AuthExpired,
                onAuth = { vm.setStremioAuth(it); vm.refreshStremio(); overlay = Overlay.None },
                onSignOut = { vm.signOutStremio(); overlay = Overlay.None },
                onClose = { overlay = Overlay.None },
            )
            Overlay.Aurora -> AuroraWebScreen(onBack = { overlay = Overlay.None })
            Overlay.Search -> SearchScreen((stremio as? StremioResult.Items)?.items.orEmpty(), onClose = { overlay = Overlay.None }, voicePresses = searchRequests, initialQuery = vm.pendingQuery.also { vm.pendingQuery = null })
            Overlay.Settings -> SettingsHost(
                stremioExpired = stremio == StremioResult.AuthExpired,
                initialLearn = learnReq.also { vm.learnRequest.value = null },
                initialPage = settingsPage.also { settingsPage = "main" },
                onClose = { overlay = Overlay.None },
                onStremio = { overlay = Overlay.Stremio },
                onScreensaver = { overlay = Overlay.Screensaver },
            )
            Overlay.Screensaver -> Box(Modifier.fillMaxSize().onPreviewKeyEvent { overlay = Overlay.None; true }.focusable()
                .focusRequester(remember { FocusRequester() }.also { r -> LaunchedEffect(Unit) { runCatching { r.requestFocus() } } })) {
                ScreensaverContent(vm.getApplication())
            }
            is Overlay.Edit -> AppEditDialog(o.app, onMove = { vm.move(o.app.pkg, it) }, onRemove = { vm.unpin(o.app.pkg) },
                canClose = !builtIn(o.app),
                onInfo = { vm.apps.openInfo(o.app.pkg) }.takeUnless { builtIn(o.app) },
                onStore = { vm.apps.openStore(o.app.pkg) }.takeUnless { builtIn(o.app) },
                onDone = { overlay = Overlay.None })
        }
        } }

        // Boot intro on top of everything; home content loads underneath meanwhile.
        when (showIntro) {
            true -> BootIntro(ready = aurora != null && photos != null && stremio != null, target = logoBounds, onFinished = vm::introFinished)
            null -> Box(Modifier.fillMaxSize().background(Color.Black))
            false -> Unit
        }
    }

    // Leaving HOME (an app opened by a remote button, screensaver…) closes overlays: no WebView or polling in the background.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { overlay = Overlay.None }

    // Back closes an overlay; on the bare home screen it does nothing (we are HOME).
    BackHandler(enabled = true) { overlay = Overlay.None }
    // First focus after the intro goes to the first app; afterwards, closing an overlay focuses the home group,
    // whose focusRestorer puts focus back on the element that had it before.
    var everFocused by remember { mutableStateOf(false) }
    LaunchedEffect(overlay, pinned.firstOrNull()?.pkg, showIntro) {
        overlayMemory.buffer.reset()
        if (overlay != Overlay.None) { focusMemory.snapshot(); return@LaunchedEffect }
        if (showIntro != false) return@LaunchedEffect
        kotlinx.coroutines.delay(16) // one frame: the closing overlay still holds focus, so nothing else grabs it first
        val restored = everFocused && focusMemory.restore()
        if (!restored) runCatching {
            // Default selection: Resume on the hero if something is in progress, else the first app.
            if ((stremio as? StremioResult.Items)?.items?.isNotEmpty() == true) resumeFocus.requestFocus() else appsFocus.requestFocus()
        }
        everFocused = true
        // An overlay holding a native view (the aurora WebView) is removed only after its fade-out; Android then
        // hands focus to the first button (search). Put it back once more, unless a key was pressed meanwhile.
        if (restored) {
            val presses = keyPresses
            kotlinx.coroutines.delay(350)
            if (keyPresses == presses) focusMemory.restore()
        }
    }
    // Stremio usually arrives a moment after the home screen: move to Resume then, unless the user already moved.
    LaunchedEffect(hasHero, showIntro) {
        if (hasHero && showIntro == false && overlay == Overlay.None && !userMoved) {
            kotlinx.coroutines.delay(80); runCatching { resumeFocus.requestFocus() }
        }
    }
    LaunchedEffect(showIntro) { if (showIntro == true) userMoved = false }
}
