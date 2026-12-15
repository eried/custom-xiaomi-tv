package no.ried.riedtv.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** In-process sleep timer; fires through the accessibility service (no root needed). Cleared by a reboot. */
object SleepTimer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _endsAt = MutableStateFlow<Long?>(null)
    val endsAt: StateFlow<Long?> = _endsAt

    fun set(context: android.content.Context, minutes: Int) {
        val app = context.applicationContext
        job?.cancel(); _endsAt.value = null
        if (minutes <= 0) return
        val ms = minutes * 60_000L
        _endsAt.value = System.currentTimeMillis() + ms
        job = scope.launch {
            delay(ms)
            _endsAt.value = null
            // The remote-button service does the sleeping; if the system switched it off, switch it back on and retry once.
            if (KeyRemapService.instance == null) { SelfHeal.ensureRemoteService(app); delay(2_000) }
            KeyRemapService.instance?.sleepNow()
        }
    }
}
