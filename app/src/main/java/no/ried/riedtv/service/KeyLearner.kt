package no.ried.riedtv.service

/**
 * "Press the remote button to learn": the next learnable key goes to [pending] instead of being handled. It waits
 * [TIMEOUT_MS] at most, so a wait left behind (screen closed, TV asleep) can never swallow keys in other apps.
 */
class KeyLearner {
    @Volatile var pending: ((Int) -> Unit)? = null
        private set
    @Volatile private var until = 0L

    fun start(now: Long = android.os.SystemClock.uptimeMillis(), onKey: (Int) -> Unit) { until = now + TIMEOUT_MS; pending = onKey }
    fun stop() { pending = null }

    /** A key press: true if it was taken (learned); false = handle it normally. */
    fun offer(keyCode: Int, now: Long = android.os.SystemClock.uptimeMillis()): Boolean {
        val p = pending ?: return false
        pending = null
        if (now > until) return false
        p(keyCode)
        return true
    }

    /** Still waiting (not timed out)? */
    fun waiting(now: Long = android.os.SystemClock.uptimeMillis()): Boolean = pending != null && now <= until

    companion object { const val TIMEOUT_MS = 20_000L }
}
