package no.ried.riedtv.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Text the field should hold after dictating [spoken] into it ([current] is what it holds now, null if empty). */
fun dictatedText(current: CharSequence?, spoken: String, hint: CharSequence? = null): String {
    val said = spoken.trim()
    // An empty field often reports its hint as its text ("You can search anything…"): never keep that.
    val base = current?.toString()?.takeUnless { it.isBlank() || it == hint?.toString() }.orEmpty()
    return when {
        said.isEmpty() -> base
        base.isEmpty() -> said
        base.endsWith(" ") -> base + said
        else -> "$base $said"
    }
}

/**
 * Voice typing into another app's text box. Google's keyboard dictation needs Google's voice app (Katniss), which is
 * disabled so the mic reaches RIEDTV; this does the same with RIEDTV's recognizer: a small "Listening…" pill at the
 * bottom (not focusable, so the keyboard stays usable) and the words are written into the focused text field.
 */
class Dictation(private val service: AccessibilityService, private val voice: VoiceCapture, private val scope: CoroutineScope) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var pill: TextView? = null
    private var job: Job? = null
    val active get() = job?.isActive == true

    /** Mic pressed with another app's keyboard open: start, or stop if already listening. */
    fun toggle() {
        if (active && voice.state.value.listening) { voice.stop(); return }
        val target = findField()
        job?.cancel()
        voice.start()
        show("Listening…")
        job = scope.launch {
            // drop(1): skip the state that was current when collecting began.
            var fallback: Job? = null
            voice.state.drop(1).collect { s ->
                when {
                    s.final -> { fallback?.cancel(); if (s.text.isNotBlank()) write(target, s.text); finish() }
                    s.error -> { show("Didn't catch that"); delay(1500); finish() }
                    else -> {
                        if (s.text.isNotBlank()) show(s.text) else if (s.ready) show("Listening…")
                        // Ended (or errored after some words) without a final result: use what was heard.
                        if (!s.listening && fallback == null) fallback = launch {
                            delay(3000)
                            voice.state.value.text.takeIf { it.isNotBlank() }?.let { write(target, it) }
                            finish()
                        }
                    }
                }
            }
        }
    }

    private fun write(target: AccessibilityNodeInfo?, spoken: String) {
        val node = target?.takeIf { it.refresh() } ?: findField() ?: return
        val text = dictatedText(node.text, spoken, node.hintText)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        })
        // Cursor to the end, so the next words (typed or spoken) follow.
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, text.length)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, text.length)
        })
    }

    /**
     * The text box being typed into. With the on-screen keyboard open the remote's focus is on the keyboard's window,
     * so look inside the app windows: the focused editable field, else the only/first editable field.
     */
    private fun findField(): AccessibilityNodeInfo? = runCatching {
        val apps = service.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
            .sortedByDescending { it.isFocused || it.isActive }
        for (w in apps) {
            val root = w.root ?: continue
            if (root.packageName == service.packageName) continue
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }?.let { return@runCatching it }
            val editables = mutableListOf<AccessibilityNodeInfo>()
            collectEditable(root, editables, 0)
            // Never a password field (with nothing focused, the first field could be one).
            val safe = editables.filterNot { it.isPassword }
            (safe.firstOrNull { it.isFocused } ?: safe.firstOrNull())?.let { return@runCatching it }
        }
        null
    }.getOrNull()

    private fun collectEditable(n: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>, depth: Int) {
        if (depth > 40 || out.size > 8) return
        if (n.isEditable) out += n
        for (i in 0 until n.childCount) n.getChild(i)?.let { collectEditable(it, out, depth + 1) }
    }

    private fun show(text: String) {
        val v = pill ?: TextView(service).apply {
            setTextColor(0xFFEAF2F5.toInt()); textSize = 22f; typeface = Typeface.DEFAULT_BOLD
            setPadding(48, 22, 48, 22)
            background = GradientDrawable().apply { cornerRadius = 60f; setColor(0xF0080E14.toInt()); setStroke(3, 0xFF3DDC97.toInt()) }
            runCatching {
                wm.addView(this, WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT,
                ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 140 })
            }
            pill = this
        }
        v.text = "🎤  $text"
    }

    private fun finish() {
        pill?.let { runCatching { wm.removeView(it) } }
        pill = null
        job?.cancel()
    }

    fun dismiss() { if (active) voice.cancel(); finish() }
}
