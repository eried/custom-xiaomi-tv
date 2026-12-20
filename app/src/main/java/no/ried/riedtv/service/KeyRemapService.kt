package no.ried.riedtv.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import no.ried.riedtv.BuildConfig
import no.ried.riedtv.MainActivity
import no.ried.riedtv.RiedApp
import no.ried.riedtv.data.keys.KeyMap
import no.ried.riedtv.data.keys.KeyTarget
import no.ried.riedtv.data.keys.RemoteKey

/**
 * Intercepts the remote's app/voice buttons and launches what the owner mapped in Settings → Remote buttons.
 * Also performs the sleep timer (GLOBAL_ACTION_LOCK_SCREEN puts the box to sleep).
 */
class KeyRemapService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var map: Map<RemoteKey, KeyTarget> = KeyMap.defaults
    private val home = HoldButton(scope, LONG_PRESS_MS,
        onTap = { overlay.dismiss(); performGlobalAction(GLOBAL_ACTION_HOME) },
        onHold = { if (MainActivity.inFront) openInHome(MainActivity.EXTRA_SETTINGS) else overlay.show() })
    private val back = HoldButton(scope, LONG_PRESS_MS,
        onTap = { performGlobalAction(GLOBAL_ACTION_BACK) },
        onHold = { if (MainActivity.inFront) openInHome(MainActivity.EXTRA_QUICK) else overlay.show(left = true) })
    @Volatile private var holdBack = true
    private val overlay by lazy { SettingsOverlay(this) }
    private val dictation by lazy { Dictation(this, (application as RiedApp).voice, scope) }
    @Volatile private var codes: Map<RemoteKey, Set<Int>> = KeyMap.decodeCodes(null)

    override fun onServiceConnected() {
        instance = this
        // Ask for key filtering explicitly as well (the XML flag alone was not applied on this firmware).
        serviceInfo = serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or
                android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        Log.i(TAG, "connected, key filtering requested")
        val prefs = (application as RiedApp).prefs
        prefs.keyMap.onEach { map = KeyMap.decode(it) }.launchIn(scope)
        prefs.keyCodes.onEach { codes = KeyMap.decodeCodes(it) }.launchIn(scope)
        // Aurora alert over any app: the monitor is checked every 2 minutes; pops up once each time it turns active.
        val auroraGate = no.ried.riedtv.data.aurora.AuroraAlertGate()
        (application as RiedApp).aurora.observe().onEach { ui ->
            if (auroraGate.next(ui) && ui is no.ried.riedtv.data.aurora.AuroraUi.Active) AuroraBanner.show(this, ui)
        }.launchIn(scope)
        prefs.followWaker.onEach { followWaker = it; Log.i(TAG, "device that turns the TV on keeps the screen: $it") }.launchIn(scope)
        prefs.holdBack.onEach { holdBack = it }.launchIn(scope)
        // RIEDTV does the idle sleep (with its own message at the top), so the box's own one is switched off.
        prefs.idleSleepMin.onEach { idleLimitMs = it * 60_000L; shell.run("settings put secure sleep_timeout -1") }.launchIn(scope)
        scope.launch { while (true) { kotlinx.coroutines.delay(15_000); idleTick() } }
        registerReceiver(wakeReceiver, android.content.IntentFilter(Intent.ACTION_SCREEN_ON))
        // Debug builds: `adb shell settings put global riedtv_test_aurora 1`, then restart the service, shows the banner.
        if (no.ried.riedtv.BuildConfig.DEBUG && android.provider.Settings.Global.getString(contentResolver, "riedtv_test_aurora") == "1")
            AuroraBanner.show(this, no.ried.riedtv.data.aurora.AuroraUi.Active(4, 0.6f, 0.1f, 0.1f))
    }

    @Volatile private var followWaker = true
    private var wakeWatch: kotlinx.coroutines.Job? = null
    private val wakeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: Intent) {
            lastKeyMs = System.currentTimeMillis()
            Log.i(TAG, "wake: screen on, device that turns the TV on keeps the screen: $followWaker")
            if (followWaker) watchWake(lastKeyMs)
        }
    }

    @Volatile private var lastKeyMs = System.currentTimeMillis()
    @Volatile private var idleLimitMs = 0L
    private var idleNote = false

    /** Sleep when idle: "Sleeping in N mins" for the last minutes, then sleep. Any button press, or something playing, starts the count again. */
    private fun idleTick() {
        val now = System.currentTimeMillis()
        if (getSystemService(android.os.PowerManager::class.java)?.isInteractive != true) { lastKeyMs = now; return }
        val playing = getSystemService(android.media.AudioManager::class.java)?.isMusicActive == true
        lastKeyMs = IdleSleep.lastActive(lastKeyMs, now, playing)
        when (val s = IdleSleep.check(lastKeyMs, now, idleLimitMs)) {
            is IdleSleep.Warn -> { idleNote = true; InputPill.note(this, IdleSleep.text(s.minutes)) }
            IdleSleep.Sleep -> { if (idleNote) InputPill.dismiss(); idleNote = false; lastKeyMs = now; sleepNow() }
            IdleSleep.Quiet -> if (idleNote) { idleNote = false; InputPill.dismiss() }
        }
    }

    /**
     * The box just woke. If another HDMI device turned the TV on (the TV then woke the box, which takes the screen),
     * hand the screen back to that device. Watched for a few seconds, since the box takes the screen a little after
     * waking; any remote key in that time means the owner wants the box, and stops it.
     */
    private fun watchWake(wokeMs: Long) {
        wakeWatch?.cancel()
        wakeWatch = scope.launch {
            val hdmi = no.ried.riedtv.data.hdmi.InputSwitch
            repeat(8) {
                kotlinx.coroutines.delay(1_500)
                val dump = shell.run(hdmi.DUMP)
                if (dump == null) { Log.w(TAG, "wake: the box's shell didn't answer"); return@repeat }
                val step = hdmi.wakeReturn(dump, hdmi.pressTime(wokeMs))
                Log.i(TAG, "wake: look ${it + 1}, back to ${step?.target}")
                if (step == null) return@repeat
                step.command?.let { send(step.target, it) }
                return@launch
            }
        }
    }

    /** Opens one of the home screen's own panes, when it is already in front. */
    private fun openInHome(extra: String) = startActivity(Intent(this, MainActivity::class.java)
        .putExtra(extra, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (wakeWatch?.isActive == true) {
                val owner = no.ried.riedtv.data.hdmi.InputSwitch.ownerPressed(event.keyCode)
                Log.i(TAG, "wake: ${KeyEvent.keyCodeToString(event.keyCode)} ${if (owner) "pressed, staying on the box" else "ignored"}")
                if (owner) wakeWatch?.cancel()
            }
            lastKeyMs = System.currentTimeMillis()
            if (idleNote) { idleNote = false; InputPill.dismiss() }
        }
        if (BuildConfig.DEBUG && event.action == KeyEvent.ACTION_DOWN) Log.i(TAG, "key ${event.keyCode} ${KeyEvent.keyCodeToString(event.keyCode)}")
        // Home: short press → home (via the accessibility home action, on release like the system);
        // hold ≥ 0.7 s → the Settings pane appears while still holding — floating over the current app,
        // or the normal pane when RIEDTV's home screen is already in front.
        if (event.keyCode == KeyEvent.KEYCODE_HOME) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) home.down()
            else if (event.action == KeyEvent.ACTION_UP) { if (event.isCanceled) home.cancel() else home.up() }
            return true
        }
        // Back: short press → back, on release; held → the left panel over any app. A pane already open, or a wait for
        // a button to learn, gets Back as usual.
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (holdBack && !overlay.isShowing && !learner.waiting()) back.down() else back.cancel()
            }
            if (back.pressed) {
                if (event.action == KeyEvent.ACTION_UP) { if (event.isCanceled) back.cancel() else back.up() }
                return true
            }
            return false
        }
        if (learner.waiting() && KeyMap.isLearnable(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) learner.offer(event.keyCode)
            return true
        }
        val key = RemoteKey.fromKeyCode(event.keyCode, codes) ?: return false
        val target = map[key] ?: return false
        if (target == KeyTarget.Default) return false
        // Mapped app missing: let the system handle both DOWN and UP as usual.
        if (target is KeyTarget.App && !(application as RiedApp).apps.canLaunch(target.pkg)) return false
        // Another app's on-screen keyboard is open: the mic types by voice into its text box (Google's keyboard
        // dictation needs the disabled Google voice app, so RIEDTV does it). Act on the press, swallow the release.
        if (target == KeyTarget.Search && (dictation.active || keyboardInOtherApp())) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) dictation.toggle()
            return true
        }
        // Consume both down and up; act once on the first down.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (target) {
                is KeyTarget.App -> (application as RiedApp).apps.launch(target.pkg)
                KeyTarget.Search -> {
                    // Listen from the key press, before the UI opens. Pressed again while listening in search → stop
                    // (the screen then moves focus to the text box) and nothing else.
                    if ((application as RiedApp).voice.toggle()) return true
                    // On the home screen: its own search overlay. Inside an app: open search directly over it.
                    if (MainActivity.inFront) startActivity(
                        Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_SEARCH, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                    else no.ried.riedtv.QuickActivity.search(this)
                }
                KeyTarget.AllApps ->
                    if (MainActivity.inFront) startActivity(
                        Intent(this, MainActivity::class.java).setAction(Intent.ACTION_ALL_APPS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                    else no.ried.riedtv.QuickActivity.allApps(this)
                KeyTarget.SwitchInput -> switchInput(System.currentTimeMillis() - (android.os.SystemClock.uptimeMillis() - event.eventTime))
                KeyTarget.Default -> Unit
            }
        }
        return true
    }

    /** True when an input method window is showing over an app that isn't RIEDTV (RIEDTV's own search keeps the mic). */
    private fun keyboardInOtherApp(): Boolean = runCatching {
        val ws = windows
        if (ws.none { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }) return false
        val app = ws.firstOrNull { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION && (it.isFocused || it.isActive) }
        val pkg = app?.root?.packageName?.toString()
        pkg != null && pkg != packageName
    }.getOrDefault(false)

    private val shell get() = (application as RiedApp).shell
    private var switching: kotlinx.coroutines.Job? = null
    private var pick: no.ried.riedtv.data.hdmi.InputPick? = null
    private var pickWait: kotlinx.coroutines.Job? = null

    /**
     * TV input, like Alt-Tab: the first press shows "Switching to" the next input (judged by where the TV was
     * at [pressedMs], since Xiaomi's system already brings the TV back to the box on any key); each press within 1 s
     * names the next one instead; landing on the input showing calls it off. 1 s without a press sends the switch.
     * A press while a switch is on its way starts over from where the TV is.
     */
    private fun switchInput(pressedMs: Long) {
        val p = pick
        if (p != null && pickWait?.isActive == true) {
            pickWait?.cancel()
            val next = p.press()
            if (next == null) { pick = null; InputPill.vanish() } else choose(next)
            return
        }
        switching?.cancel(); pick = null
        switching = scope.launch {
            val hdmi = no.ried.riedtv.data.hdmi.InputSwitch
            val dump = shell.run(hdmi.DUMP)
            if (dump == null) { InputToast.show(this@KeyRemapService, "TV input: allow RIEDTV's debugging on the TV first"); return@launch }
            val state = hdmi.parse(dump, hdmi.pressTime(pressedMs))
            val inputs = hdmi.inputs(state, hdmi.boxName(dump, state), hdmi.boxPort(dump, state))
            val first = no.ried.riedtv.data.hdmi.InputPicker.first(state, inputs)
            when {
                first == null -> InputToast.show(this@KeyRemapService, "No other HDMI device answers")
                first.pick == first.current -> InputPill.vanish() // the press already came back
                else -> choose(first)
            }
        }
    }

    private fun choose(p: no.ried.riedtv.data.hdmi.InputPick) {
        pick = p
        InputPill.switching(this, p.target.name)
        pickWait = scope.launch {
            kotlinx.coroutines.delay(PICK_MS)
            pick = null
            sendInput(p.target.name, p.target.command)
        }
    }

    /** Switches the TV to [name] with the pill: "Switching to", one retry if the TV didn't move, then it fades or says it couldn't. */
    fun sendInput(name: String, command: String) {
        switching?.cancel(); pickWait?.cancel(); pick = null
        switching = scope.launch { send(name, command) }
    }

    private suspend fun send(name: String, command: String) {
        InputPill.switching(this, name)
        val ok = no.ried.riedtv.data.hdmi.InputSwitch.switchAndConfirm(
            shell::run, command, now = { no.ried.riedtv.data.hdmi.InputSwitch.pressTime(System.currentTimeMillis()) },
            wait = { kotlinx.coroutines.delay(no.ried.riedtv.data.hdmi.InputSwitch.CHECK_MS) }, onRetry = { InputPill.retrying(this) })
        if (ok) InputPill.done() else InputPill.failed(this, name)
    }

    fun sleepNow() = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        overlay.dismiss()
        dictation.dismiss()
        instance = null
        runCatching { unregisterReceiver(wakeReceiver) }
        InputPill.dismiss()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "KeyRemap"
        private const val LONG_PRESS_MS = 700L
        @Volatile var instance: KeyRemapService? = null
        /** How long the TV-input pill waits for another press before sending the switch. */
        const val PICK_MS = 1_000L
        /** While waiting, the next learnable key press is reported there (and swallowed) instead of being handled. */
        val learner = KeyLearner()
        val isRunning get() = instance != null
    }
}
