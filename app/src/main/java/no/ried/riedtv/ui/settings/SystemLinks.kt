package no.ried.riedtv.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Deep links into this firmware's TV Settings (resolved on the MiTV-AFMU0, Android 14).
 * Each tries its targets in order and always falls back to the main Settings screen.
 */
object SystemLinks {
    private const val TV = "com.android.tv.settings"

    fun wifi(c: Context) = open(c, Intent("android.settings.WIFI_SETTINGS"))
    fun bluetooth(c: Context) = open(c, Intent().setComponent(ComponentName(TV, "$TV.accessories.AddAccessoryActivity")))
    fun displaySound(c: Context) = open(c, Intent("android.settings.SOUND_SETTINGS"))
    fun all(c: Context) = open(c, Intent("android.settings.SETTINGS"))

    private fun open(c: Context, vararg intents: Intent): Boolean {
        for (i in intents.toList() + Intent("android.settings.SETTINGS")) {
            if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return true
        }
        return false
    }
}
