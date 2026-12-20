package no.ried.riedtv.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import no.ried.riedtv.MainActivity
import no.ried.riedtv.ui.settings.SettingsHost
import no.ried.riedtv.ui.theme.RiedTheme

/**
 * The same Settings pane as on the home screen, shown on top of any app (hold Home inside Netflix…), or its twin on
 * the left (hold Back): TV inputs and running apps.
 * Hosted in a TYPE_ACCESSIBILITY_OVERLAY window owned by the remote-button service — no overlay permission needed.
 */
class SettingsOverlay(private val context: Context) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner, OnBackPressedDispatcherOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    private val backDispatcher = OnBackPressedDispatcher { dismiss() }
    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val onBackPressedDispatcher: OnBackPressedDispatcher get() = backDispatcher

    private val wm = context.getSystemService(WindowManager::class.java)
    private var root: FrameLayout? = null
    val isShowing get() = root != null

    init { savedState.performRestore(null) }

    private var showsLeft = false

    fun show(left: Boolean = false) {
        if (root != null) { if (showsLeft == left) return; dismiss() }
        showsLeft = left
        val compose = ComposeView(context).apply {
            setContent {
                CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides this@SettingsOverlay) {
                    RiedTheme {
                        if (left) no.ried.riedtv.ui.home.QuickPanel(onClose = { dismiss() }, onSwitched = { dismiss() })
                        else SettingsHost(
                            stremioExpired = false,
                            onClose = { dismiss() },
                            onStremio = { openHome() },
                            onScreensaver = { openHome() },
                            onExternal = { dismiss() },
                        )
                    }
                }
            }
        }
        // Back → the Compose back handlers (sub-page → main → close), like in the activity.
        val frame = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN)
                    no.ried.riedtv.ui.theme.soundFor(event.keyCode, event.repeatCount)?.let((context.applicationContext as no.ried.riedtv.RiedApp).sounds::play)
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) backDispatcher.onBackPressed()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        frame.setViewTreeLifecycleOwner(this)
        frame.setViewTreeViewModelStoreOwner(this)
        frame.setViewTreeSavedStateRegistryOwner(this)
        frame.addView(compose)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        runCatching { wm.addView(frame, lp); root = frame }.onFailure { registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY) }
    }

    fun dismiss() {
        val r = root ?: return
        root = null
        runCatching { wm.removeView(r) }
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    private fun openHome() {
        dismiss()
        runCatching {
            context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SETTINGS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }
}
