package no.ried.riedtv.service

/**
 * Sleep when idle: after [check]'s limit without a remote button press the box sleeps; for the last
 * [WARN_MS] a pill at the top says "Sleeping in N mins". Replaces the box's own inactivity sleep, whose
 * warning sits in a corner and can't be restyled.
 */
object IdleSleep {
    const val WARN_MS = 5 * 60_000L

    sealed interface State
    data object Quiet : State
    data class Warn(val minutes: Int) : State
    data object Sleep : State

    /** Something playing counts as use, so a long film isn't cut off; the count runs from when it stops. */
    fun lastActive(lastMs: Long, nowMs: Long, playing: Boolean) = if (playing) nowMs else lastMs

    fun check(lastKeyMs: Long, nowMs: Long, limitMs: Long): State {
        if (limitMs <= 0) return Quiet
        val left = limitMs - (nowMs - lastKeyMs)
        return when {
            left <= 0 -> Sleep
            left <= WARN_MS -> Warn(((left + 59_999) / 60_000).toInt())
            else -> Quiet
        }
    }

    fun text(minutes: Int) = if (minutes == 1) "Sleeping in 1 min" else "Sleeping in $minutes mins"
}
