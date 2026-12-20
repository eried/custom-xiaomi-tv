package no.ried.riedtv.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import no.ried.riedtv.RiedApp
import no.ried.riedtv.data.keys.KeyMap
import no.ried.riedtv.data.keys.KeyTarget
import no.ried.riedtv.data.keys.RemoteKey
import no.ried.riedtv.data.photos.BgSource
import no.ried.riedtv.service.KeyRemapService
import no.ried.riedtv.service.SleepTimer
import no.ried.riedtv.data.net.summary

/** Settings panel + its sub-pages. [onStremio]/[onScreensaver] open full-screen overlays owned by the home screen. */
@Composable
fun SettingsHost(stremioExpired: Boolean, initialLearn: String? = null, initialPage: String = "main", onClose: () -> Unit, onStremio: () -> Unit, onScreensaver: () -> Unit, onExternal: () -> Unit = {}) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as RiedApp
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(initialPage) }
    var opened by remember { mutableStateOf(false) } // slide in once; sub-pages switch in place
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(400); opened = true }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val sources by app.prefs.bgSources.collectAsStateWithLifecycle(setOf(BgSource.COMMONS, BgSource.FOLDER))
    val interval by app.prefs.bgIntervalMin.collectAsStateWithLifecycle(5)
    val auth by app.prefs.stremioAuth.collectAsStateWithLifecycle(null)
    val keyMapRaw by app.prefs.keyMap.collectAsStateWithLifecycle(null)
    val sleepAt by SleepTimer.endsAt.collectAsStateWithLifecycle()
    val soundsOn by app.prefs.sounds.collectAsStateWithLifecycle(true)
    val followWaker by app.prefs.followWaker.collectAsStateWithLifecycle(true)
    val idleSleep by app.prefs.idleSleepMin.collectAsStateWithLifecycle(60)
    val holdBack by app.prefs.holdBack.collectAsStateWithLifecycle(true)
    val omdbKey by app.prefs.omdbKey.collectAsStateWithLifecycle(null)
    val suggestOnHome by app.prefs.suggestOnHome.collectAsStateWithLifecycle(true)
    val tmdbKey by app.prefs.tmdbKey.collectAsStateWithLifecycle(null)
    // Network status refreshes every few seconds while Settings is open.
    val net by androidx.compose.runtime.produceState(no.ried.riedtv.data.net.readNetworkStatus(ctx)) {
        while (true) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { no.ried.riedtv.data.net.readNetworkStatus(ctx) }; kotlinx.coroutines.delay(3000) }
    }
    val sys by androidx.compose.runtime.produceState(no.ried.riedtv.data.apps.systemSummary(ctx)) {
        while (true) { kotlinx.coroutines.delay(5000); value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { no.ried.riedtv.data.apps.systemSummary(ctx) } }
    }
    val keyMap = KeyMap.decode(keyMapRaw)
    var pickingFor by remember { mutableStateOf<RemoteKey?>(null) }
    // Package manager work off the main thread (slow on this box).
    val launchable by androidx.compose.runtime.produceState(emptyList<no.ried.riedtv.data.apps.AppEntry>()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.apps.launchable() }
    }
    val labels = remember(launchable) { launchable.associate { it.pkg to it.label } }
    var learning by remember { mutableStateOf(RemoteKey.entries.firstOrNull { it.name == initialLearn }) }
    val keyCodesRaw by app.prefs.keyCodes.collectAsStateWithLifecycle(null)
    val codes = KeyMap.decodeCodes(keyCodesRaw)
    androidx.compose.runtime.DisposableEffect(learning) {
        val k = learning
        if (k != null) KeyRemapService.learner.start { code ->
            scope.launch { app.prefs.setKeyCodes(KeyMap.encodeCodes(codes.mapValues { (kk, v) -> if (kk == k) setOf(code) else v - code })) }
            learning = null; pickingFor = k
        }
        onDispose { KeyRemapService.learner.stop() }
    }
    // Leaving RIEDTV (screen off, another app) while waiting for a button: stop waiting, or it would swallow keys there.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        KeyRemapService.learner.stop(); learning = null
    }

    fun back() { if (learning != null) learning = null else if (pickingFor != null) pickingFor = null else if (page != "main") page = "main" else onClose() }
    BackHandler { back() }

    fun label(t: KeyTarget) = when (t) {
        is KeyTarget.App -> labels[t.pkg] ?: t.pkg.substringAfterLast('.')
        KeyTarget.Search -> "RIEDTV search"
        KeyTarget.AllApps -> "All apps"
        KeyTarget.SwitchInput -> "Switch TV input"
        KeyTarget.Default -> "System default"
    }

    // Left where focus can't move any further closes the pane (or goes back from a sub-page).
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.onPreviewKeyEvent { e ->
        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.DirectionLeft &&
            !focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Left)) { back(); true } else false
    }) {
    when {
        learning != null -> SettingsPanel(slideIn = !opened, title = "Learn button", listOf(
            SettingsTile("Press the ${learning!!.title} button now", if (KeyRemapService.isRunning) "Waiting… (Back to cancel)" else "Remote service is off — enable it first") { },
        ))
        pickingFor != null -> {
            val k = pickingFor!!
            val choices = listOf(KeyTarget.Search, KeyTarget.AllApps, KeyTarget.SwitchInput, KeyTarget.Default) + launchable.map { KeyTarget.App(it.pkg) }
            SettingsPanel(slideIn = !opened, title = "${k.title} button", choices.map { t ->
                SettingsTile(label(t), if (keyMap[k] == t) "current" else "") {
                    scope.launch { app.prefs.setKeyMap(KeyMap.encode(keyMap + (k to t))) }; pickingFor = null
                }
            })
        }
        page == "main" -> SettingsPanel(slideIn = !opened, title = null, listOf(
            SettingsTile("Network", net.summary(), wide = true) { onExternal(); SystemLinks.wifi(ctx) },
            SettingsTile("All settings", sys, wide = true) { onExternal(); SystemLinks.all(ctx) },
            section("Customize"),
            SettingsTile("Background", (if (BgSource.COMMONS in sources) "Tromsø aurora" else "Own photos") + " · $interval min") { page = "background" },
            SettingsTile("Remote buttons", if (KeyRemapService.isRunning) "Prime → ${label(keyMap[RemoteKey.PRIME]!!)}" else "Service off") { page = "remote" },
            SettingsTile("Screensaver", "Preview") { onScreensaver() },
            SettingsTile("Sleep timer", sleepAt?.let { "Sleeping at " + java.text.SimpleDateFormat("HH:mm").format(java.util.Date(it)) } ?: "Off") { page = "sleep" },
            SettingsTile("Sleep when idle", if (idleSleep == 0) "Never" else "After " + idleLabel(idleSleep) + " without a button") { page = "idle" },
            SettingsTile("Sounds", if (soundsOn) "Soft blips on" else "Off") { scope.launch { app.prefs.setSounds(!soundsOn) } },
            SettingsTile("Suggestions on home", if (suggestOnHome) "Machine picks ⇄ Up next" else "Off") { scope.launch { app.prefs.setSuggestOnHome(!suggestOnHome) } },
            section("Accounts"),
            SettingsTile("Stremio", when { auth == null -> "Sign in"; stremioExpired -> "Sign in again"; else -> "Signed in" }) { onStremio() },
            SettingsTile("Suggestion keys", if (omdbKey != null && tmdbKey != null) "Both set" else "Set up with your phone") { page = "keys" },
            section("TV"),
            SettingsTile("Cast / Miracast", "Screen mirroring") { onExternal(); app.apps.launch("com.xiaomi.mitv.smartshare") },
            SettingsTile("Display & sound", "Picture, HDR, audio") { onExternal(); SystemLinks.displaySound(ctx) },
            SettingsTile("Device that turns the TV on", if (followWaker) "Keeps the screen" else "Off: the box takes it") { scope.launch { app.prefs.setFollowWaker(!followWaker) } },
        ), fill = true)
        page == "keys" -> KeysScreen(slideIn = !opened)
        page == "background" -> SettingsPanel(slideIn = !opened, title = "Background", listOf(
            SettingsTile("Tromsø aurora photos", if (BgSource.COMMONS in sources) "On" else "Off") {
                scope.launch { app.prefs.setBgSources(toggle(sources, BgSource.COMMONS)) }
            },
            SettingsTile("Own photos", if (BgSource.FOLDER in sources) "On · /sdcard/RIEDTV/backgrounds" else "Off") {
                scope.launch { app.prefs.setBgSources(toggle(sources, BgSource.FOLDER)) }
            },
        ) + listOf(1, 5, 15, 30).map { m ->
            SettingsTile("Change every $m min", if (m == interval) "current" else "") { scope.launch { app.prefs.setBgIntervalMin(m) } }
        })
        page == "sleep" -> SettingsPanel(slideIn = !opened, title = "Sleep timer", listOf(0, 30, 60, 90, 120).map { m ->
            SettingsTile(if (m == 0) "Off" else "$m minutes", "") { SleepTimer.set(ctx, m); page = "main" }
        })
        page == "idle" -> SettingsPanel(slideIn = !opened, title = "Sleep when idle", listOf(30, 60, 120, 240, 0).map { m ->
            SettingsTile(if (m == 0) "Never" else idleLabel(m), if (m == idleSleep) "current" else "") { scope.launch { app.prefs.setIdleSleepMin(m) }; page = "main" }
        })
        page == "remote" -> SettingsPanel(slideIn = !opened, title = "Remote buttons", RemoteKey.entries.map { k ->
            val known = !codes[k].isNullOrEmpty()
            SettingsTile(k.title, if (known) "→ " + label(keyMap[k] ?: KeyTarget.Default) else "Press OK, then the button") {
                if (known) pickingFor = k else learning = k
            }
        } + SettingsTile("Hold Back", if (holdBack) "→ Left panel" else "Off") { scope.launch { app.prefs.setHoldBack(!holdBack) } }
            + SettingsTile("Re-learn a button", "Pick, then press it") { page = "relearn" })
        page == "relearn" -> SettingsPanel(slideIn = !opened, title = "Re-learn", RemoteKey.entries.map { k -> SettingsTile(k.title, "") { learning = k; page = "remote" } })
    }
}
}

private fun idleLabel(m: Int) = if (m % 60 == 0) (m / 60).let { h -> if (h == 1) "1 hour" else "$h hours" } else "$m min"

private fun toggle(set: Set<BgSource>, s: BgSource): Set<BgSource> {
    val n = if (s in set) set - s else set + s
    return n.ifEmpty { setOf(BgSource.COMMONS) } // never leave the background empty
}