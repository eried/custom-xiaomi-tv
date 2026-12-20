package no.ried.riedtv

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import no.ried.riedtv.ui.home.HomeScreen
import no.ried.riedtv.ui.home.HomeViewModel
import no.ried.riedtv.ui.theme.RiedTheme

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(EXTRA_INTRO, false) == true) vm.forceIntro()
        if (intent?.action == Intent.ACTION_ALL_APPS) vm.allAppsRequest.value++
        if (intent?.getBooleanExtra(EXTRA_MACHINE, false) == true) vm.machineRequest.value++
        if (intent?.getBooleanExtra(EXTRA_QUICK, false) == true) vm.quickRequest.value++
        if (intent?.getBooleanExtra(EXTRA_SETTINGS, false) == true) vm.settingsRequest.value++
        else if (intent?.getBooleanExtra(EXTRA_SEARCH, false) == true || intent?.action in VOICE_ACTIONS) vm.requestSearch()
        if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_QUERY)?.let { vm.requestSearch(it) }
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("screensaver", false) == true) vm.screensaverPreview.value++
        if (BuildConfig.DEBUG) intent?.getStringExtra("learn")?.let { vm.learnRequest.value = it }
        if (BuildConfig.DEBUG && intent?.hasExtra("offline") == true) (application as RiedApp).simulateOffline = intent.getBooleanExtra("offline", false)
        setContent { RiedTheme { HomeScreen(vm) } }
    }

    // Easter egg: 10 Home presses within 6 s while already on the home screen → boot intro + refresh everything.
    private val homeTaps = ArrayDeque<Long>()

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME) && intent.action == Intent.ACTION_MAIN) {
            vm.homeRequest.value++ // back to the bare home screen (closes the roulette, settings, search…)
            val now = android.os.SystemClock.elapsedRealtime()
            homeTaps.addLast(now)
            while (homeTaps.isNotEmpty() && now - homeTaps.first() > 6_000) homeTaps.removeFirst()
            if (homeTaps.size >= 10) { homeTaps.clear(); vm.refreshEverything(); vm.forceIntro() }
        }
        if (intent.getBooleanExtra(EXTRA_SETTINGS, false)) vm.settingsRequest.value++
        if (intent.getBooleanExtra(EXTRA_QUICK, false)) vm.quickRequest.value++
        if (intent.getBooleanExtra(EXTRA_INTRO, false)) vm.forceIntro()
        if (intent.action == Intent.ACTION_ALL_APPS) vm.allAppsRequest.value++
        if (intent.getBooleanExtra(EXTRA_MACHINE, false)) vm.machineRequest.value++
        else if (intent.getBooleanExtra(EXTRA_SEARCH, false) || intent.action in VOICE_ACTIONS) vm.requestSearch()
        if (BuildConfig.DEBUG) intent.getStringExtra(EXTRA_QUERY)?.let { vm.requestSearch(it) }
        if (BuildConfig.DEBUG && intent.getBooleanExtra("screensaver", false)) vm.screensaverPreview.value++
        if (BuildConfig.DEBUG) intent.getStringExtra("learn")?.let { vm.learnRequest.value = it }
        if (BuildConfig.DEBUG && intent.hasExtra("offline")) (application as RiedApp).simulateOffline = intent.getBooleanExtra("offline", false)
    }

    override fun onPause() {
        super.onPause()
        inFront = false
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        vm.refreshApps()
        (application as RiedApp).suggest.ensureFresh() // cheap when today's list exists; rebuilds once a day
        (application as RiedApp).voice.warmUp() // recognizer ready before the mic button is pressed
        no.ried.riedtv.service.SelfHeal.ensureRemoteService(this)
    }

    companion object {
        /** `adb shell am start -n no.ried.riedtv/.MainActivity --ez intro true` replays the boot intro. */
        const val EXTRA_INTRO = "intro"
        /** True while the home screen is the resumed activity (Home long-press then uses the in-app pane). */
        @Volatile var inFront = false
        /** Opens the voice search overlay (sent by the remapped Voice button). */
        const val EXTRA_SEARCH = "search"
        /** Opens the Suggestion Machine (its tile in All apps when shown over another app). */
        const val EXTRA_MACHINE = "machine"
        /** Long-press Home (anywhere) → home screen with the settings pane open. */
        const val EXTRA_SETTINGS = "settings"
        /** Back held on the home screen → the left panel (TV inputs, running apps). */
        const val EXTRA_QUICK = "quick"
        /** Debug builds: `--es q "south park"` opens search with that text (for on-device tests). */
        const val EXTRA_QUERY = "q"
        private val VOICE_ACTIONS = setOf(
            "android.intent.action.VOICE_ASSIST", "android.intent.action.ASSIST", "android.intent.action.SEARCH_LONG_PRESS",
            "android.intent.action.VOICE_COMMAND", "android.speech.action.WEB_SEARCH",
        )
    }
}
