package no.ried.riedtv.ui.home

import android.app.Application
import android.os.Environment
import android.content.Intent
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.transformLatest
import no.ried.riedtv.BuildConfig
import no.ried.riedtv.data.stremio.ContinueItem
import no.ried.riedtv.data.stremio.StremioResult
import no.ried.riedtv.data.stremio.stremioNextMs
import android.provider.Settings
import no.ried.riedtv.ui.intro.shouldPlayIntro
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.ried.riedtv.RiedApp
import no.ried.riedtv.data.apps.AppEntry
import no.ried.riedtv.data.apps.resolvePinned
import no.ried.riedtv.data.apps.MACHINE_ID
import no.ried.riedtv.data.aurora.AuroraUi
import no.ried.riedtv.data.photos.Photo
import java.io.File

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val g = app as RiedApp
    val prefs get() = g.prefs
    private val auroraTick = MutableStateFlow(0)
    private val photosTick = MutableStateFlow(0)
    val apps get() = g.apps

    /** null until the first reading arrives (used by the boot intro gate). Polls only while subscribed. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val aurora: StateFlow<AuroraUi?> = auroraTick.flatMapLatest { g.aurora.observe() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val photos: StateFlow<List<Photo>?> = combine(prefs.bgSources, photosTick) { s, _ -> s }.flatMapLatest { g.photos.photos(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val intervalMs: StateFlow<Long> = prefs.bgIntervalMin.map { it * 60_000L }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 5 * 60_000L)

    private val installed = MutableStateFlow<Set<String>>(emptySet())
    private val _allApps = MutableStateFlow<List<AppEntry>>(emptyList())
    val allApps: StateFlow<List<AppEntry>> = _allApps.asStateFlow()

    val pinnedApps: StateFlow<List<AppEntry>> = combine(prefs.pinned, _allApps) { pinned, all ->
        val byPkg = all.associateBy { it.pkg }
        resolvePinned(pinned, byPkg.keys).mapNotNull { byPkg[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val stremioTick = MutableStateFlow(0)
    @Volatile private var lastStremio: StremioResult? = null

    /** null until the first answer (intro gate). Refreshes on resume and every 15 min while visible. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val stremio: StateFlow<StremioResult?> = combine(prefs.stremioAuth, stremioTick) { auth, _ -> auth }
        .transformLatest { auth ->
            // Show the last known list immediately (a restart otherwise means an empty hero until Stremio answers).
            if (auth != null && lastStremio == null) prefs.cachedLibrary().takeIf { it.isNotEmpty() }?.let { cached ->
                g.library = cached; lastStremio = StremioResult.Items(cached); emit(lastStremio)
            }
            var failures = 0
            var justReturned = true
            while (true) {
                val r = g.stremio.library(auth)
                if (BuildConfig.DEBUG) Log.d("RiedStremio", "library -> ${r::class.simpleName} ${(r as? StremioResult.Items)?.items?.map { it.title + " / " + it.subtitle + " / " + it.deepLink }}")
                if (r is StremioResult.Items) { g.library = r.items; prefs.setCachedLibrary(r.items) }
                if (r == StremioResult.AuthExpired || r == StremioResult.NoAccount) prefs.setCachedLibrary(null)
                failures = if (r == StremioResult.Network) failures + 1 else 0
                // A network hiccup keeps showing the last list instead of blanking the hero.
                if (!(r == StremioResult.Network && lastStremio is StremioResult.Items)) { lastStremio = r; emit(r) }
                delay(stremioNextMs(r, failures, justReturned) ?: break)
                if (r is StremioResult.Items) justReturned = false
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshStremio() { stremioTick.value++ }
    fun setStremioAuth(key: String) = viewModelScope.launch { prefs.setStremio(key, "Stremio account") }
    fun signOutStremio() = viewModelScope.launch { prefs.setStremio(null, null) }

    /** Opens the item in Stremio; falls back to just launching Stremio. */
    fun play(item: ContinueItem) {
        val ctx = getApplication<Application>()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.deepLink)).setPackage("com.stremio.one").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(intent) }.isFailure) apps.launch("com.stremio.one")
    }

    /** null = not decided yet, true = play the boot intro now, false = go straight to home. */
    val showIntro = MutableStateFlow<Boolean?>(null)

    init {
        viewModelScope.launch { prefs.migrateMachinePin() }
        refreshApps()
        viewModelScope.launch {
            val play = shouldPlayIntro(bootCount(), prefs.lastIntroBoot())
            showIntro.compareAndSet(null, play) // a forced replay (adb extra) wins
        }
    }

    fun forceIntro() { showIntro.value = true }

    /** Incremented each time the Voice button / search intent asks for the search overlay. */
    val searchRequests = MutableStateFlow(0)
    /** Debug: `--ez screensaver true` opens the screensaver preview. */
    val screensaverPreview = MutableStateFlow(0)
    /** The remote's Apps button (ACTION_ALL_APPS) opens the all-apps grid. */
    val allAppsRequest = MutableStateFlow(0)
    val settingsRequest = MutableStateFlow(0)
    /** Back held on the home screen: the left panel. */
    val quickRequest = MutableStateFlow(0)

    /** Easter egg refresh: aurora status, Stremio, apps and a fresh shuffle of the photos. */
    fun refreshEverything() { auroraTick.value++; photosTick.value++; refreshStremio(); refreshApps() }
    /** Debug: `--es learn PRIME` opens Settings in learn mode for that remote button. */
    val learnRequest = MutableStateFlow<String?>(null)
    var pendingQuery: String? = null
    fun requestSearch(query: String? = null) { pendingQuery = query; searchRequests.value++ }

    fun introFinished() {
        showIntro.value = false
        viewModelScope.launch { prefs.setLastIntroBoot(bootCount()) }
    }

    private fun bootCount(): Int =
        Settings.Global.getInt(getApplication<Application>().contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** Called on every resume: apps may have been installed/removed meanwhile. */
    fun refreshApps() = viewModelScope.launch {
        val fresh = withContext(Dispatchers.IO) { apps.launchable() } + machineEntry
        if (fresh != _allApps.value) _allApps.value = fresh // same cached entries → no recomposition, no blink
    }

    /** The machine is part of RIEDTV: launching it opens its screen instead of another app. */
    val machineRequest = MutableStateFlow(0)
    /** Home pressed while RIEDTV is already in front: close whatever is open (roulette, settings, search…). */
    val homeRequest = MutableStateFlow(0)
    fun launch(pkg: String) { if (pkg == MACHINE_ID) machineRequest.value++ else apps.launch(pkg) }


    // Edits use the saved list, not the shown one: pins of apps not installed now are kept.
    fun pin(pkg: String) = viewModelScope.launch { prefs.setPinned(no.ried.riedtv.data.apps.pinAdd(prefs.pinned.first(), pkg)) }
    fun unpin(pkg: String) = viewModelScope.launch { prefs.setPinned(no.ried.riedtv.data.apps.pinRemove(prefs.pinned.first(), pkg)) }
    fun move(pkg: String, delta: Int) = viewModelScope.launch {
        val raw = prefs.pinned.first()
        val moved = no.ried.riedtv.data.apps.pinMove(raw, pinnedApps.value.map { it.pkg }, pkg, delta)
        if (moved != raw) prefs.setPinned(moved)
    }

    companion object {
        val machineEntry = AppEntry(MACHINE_ID, "Movie Roulette", null, null)
        val folder: File get() = File(Environment.getExternalStorageDirectory(), "RIEDTV/backgrounds")
    }
}
