package no.ried.riedtv.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Remembers the last focused control, so closing Settings / a menu / search returns exactly there, and feeds the
 * D-pad buffer. Home and the overlays each get their own; elsewhere the default remembers nothing.
 */
class FocusMemory(val active: Boolean = true) {
    var last: FocusRequester? = null
        set(v) { if (active) { field = v; v?.let { buffer.focused(it); bounds[it]?.let { b -> lastRect = b } } } }
    /** Where the focused element is (kept after it leaves the screen, so the D-pad can still search from there). */
    var lastRect: NavRect? = null
        private set
    /** D-pad one-position buffer ([NavBuffer]): the opposite key right after a move goes back. */
    val buffer = NavBuffer<FocusRequester>()
    /** Where every element on screen is (for HOME's cone search, [coneSearch]). */
    val bounds = LinkedHashMap<FocusRequester, NavRect>()

    private var saved: FocusRequester? = null

    /** An element's place on screen (re)measured. */
    fun placed(r: FocusRequester, rect: NavRect) { bounds[r] = rect; if (r == last) lastRect = rect }

    /** Called when an overlay opens: remember where we were before focus moves into the overlay. */
    fun snapshot() { saved = last; buffer.reset() }

    /** Returns true if focus could be put back where it was when the overlay opened. */
    fun restore(): Boolean = (saved ?: last)?.let { r -> runCatching { r.requestFocus() }.isSuccess.also { if (it) last = r } } ?: false
}

val LocalFocusMemory = staticCompositionLocalOf { FocusMemory(active = false) }

/** Marks this focusable as a control whose focus (and place on screen) should be remembered. */
@Composable
fun Modifier.rememberedFocus(): Modifier {
    val memory = LocalFocusMemory.current
    val r = remember { FocusRequester() }
    DisposableEffect(memory, r) { onDispose { memory.bounds.remove(r) } }
    return this.focusRequester(r)
        .onGloballyPositioned { if (memory.active) it.boundsInRoot().let { b -> memory.placed(r, NavRect(b.left, b.top, b.right, b.bottom)) } }
        .onFocusChanged { if (it.isFocused) memory.last = r }
}
