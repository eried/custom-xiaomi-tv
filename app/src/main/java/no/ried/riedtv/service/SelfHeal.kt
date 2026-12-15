package no.ried.riedtv.service

import android.content.Context
import android.provider.Settings
import android.util.Log

/**
 * The box sometimes clears enabled accessibility services (seen on 2026-11-20). If RIEDTV was granted
 * WRITE_SECURE_SETTINGS over ADB (install.ps1 does this), it switches its remote-button service back on.
 */
object SelfHeal {
    const val SERVICE = "no.ried.riedtv/no.ried.riedtv.service.KeyRemapService"

    /** Is the service in [list] (Android writes it as "pkg/.service.X" or "pkg/pkg.service.X")? */
    fun listed(list: String): Boolean = list.split(':').any { entry ->
        val (pkg, cls) = entry.trim().split('/', limit = 2).takeIf { it.size == 2 } ?: return@any false
        val full = if (cls.startsWith(".")) pkg + cls else cls
        "$pkg/$full".equals(SERVICE, ignoreCase = true)
    }

    fun ensureRemoteService(context: Context) {
        val cr = context.contentResolver
        val cur = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        if (listed(cur)) return
        runCatching {
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, if (cur.isBlank()) SERVICE else "$cur:$SERVICE")
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            Log.i("RiedSelfHeal", "remote-button service re-enabled")
        }.onFailure { Log.w("RiedSelfHeal", "cannot re-enable (WRITE_SECURE_SETTINGS not granted?)") }
    }
}
