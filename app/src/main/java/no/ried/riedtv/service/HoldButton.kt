package no.ried.riedtv.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A remote button with two jobs: a short press ([onTap], on release) and holding it ([onHold], while still held). */
class HoldButton(private val scope: CoroutineScope, private val holdMs: Long, private val onTap: () -> Unit, private val onHold: () -> Unit) {
    private var wait: Job? = null
    private var held = false
    /** Between its press and its release. */
    var pressed = false
        private set

    fun down() {
        wait?.cancel()
        pressed = true; held = false
        wait = scope.launch { delay(holdMs); held = true; onHold() }
    }

    fun up() {
        val tap = pressed && !held
        cancel()
        if (tap) onTap()
    }

    fun cancel() { wait?.cancel(); pressed = false; held = false }
}
