package no.ried.riedtv

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.ried.riedtv.data.apps.AppEntry
import no.ried.riedtv.ui.home.AllAppsGrid
import no.ried.riedtv.ui.search.SearchScreen
import no.ried.riedtv.ui.theme.RiedTheme
import no.ried.riedtv.ui.theme.soundFor

/**
 * Voice search / All apps opened from inside another app (mic or Apps button while in Netflix…).
 * Its own task, so the home screen never flashes first, and Back returns straight to the app you were in.
 */
class QuickActivity : ComponentActivity() {
    private var allApps by mutableStateOf(false)
    private var opened by mutableIntStateOf(0) // a new open while showing → fresh screen
    private var voicePresses by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val g = application as RiedApp
        allApps = intent?.action == Intent.ACTION_ALL_APPS
        setContent {
            RiedTheme {
                key(allApps, opened) {
                    if (allApps) {
                        val apps by produceState(emptyList<AppEntry>()) {
                            value = withContext(Dispatchers.IO) { g.apps.launchable() } + no.ried.riedtv.ui.home.HomeViewModel.machineEntry
                        }
                        BackHandler { finish() } // before the grid, so the grid's app menu can take Back first
                        AllAppsGrid(apps, onLaunch = {
                            if (it.pkg == no.ried.riedtv.data.apps.MACHINE_ID) startActivity(Intent(this, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_MACHINE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                            else g.apps.launch(it.pkg)
                            finish()
                        })
                    } else {
                        SearchScreen(g.library, onClose = { finish() }, voicePresses = voicePresses)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val wantAll = intent.action == Intent.ACTION_ALL_APPS
        when {
            wantAll != allApps -> { allApps = wantAll; opened++ }
            !wantAll -> voicePresses++ // mic pressed again while search is open → listen again
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) soundFor(event.keyCode, event.repeatCount)?.let((application as RiedApp).sounds::play)
        return super.dispatchKeyEvent(event)
    }

    // Leaving it (Home, opening a result) ends it: it is never something to come back to.
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }

    companion object {
        private fun open(c: Context, intent: Intent) = c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ActivityOptions.makeCustomAnimation(c, android.R.anim.fade_in, android.R.anim.fade_out).toBundle())
        fun search(c: Context) = open(c, Intent(c, QuickActivity::class.java))
        fun allApps(c: Context) = open(c, Intent(c, QuickActivity::class.java).setAction(Intent.ACTION_ALL_APPS))
    }
}
