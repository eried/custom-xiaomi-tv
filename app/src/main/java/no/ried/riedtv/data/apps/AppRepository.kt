package no.ried.riedtv.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

data class AppEntry(val pkg: String, val label: String, val banner: Drawable?, val icon: Drawable?)

object DefaultPins {
    val list = listOf(
        "com.netflix.ninja",
        "com.google.android.youtube.tv",
        "com.stremio.one",
        "no.nrk.tv",
        "com.google.android.youtube.tvmusic",
        MACHINE_ID,
    )
}

/** Pinned packages that are still installed, in the user's order, without duplicates. */
/** The built-in Suggestion Machine: a virtual app (no package), pinnable/movable/removable like the others. */
const val MACHINE_ID = "riedtv:machine"

/** Pin edits work on the saved list ([raw]), which keeps apps not installed now: installing them later brings them back. */
fun pinAdd(raw: List<String>, pkg: String): List<String> = if (pkg in raw) raw else raw + pkg
fun pinRemove(raw: List<String>, pkg: String): List<String> = raw - pkg
/** Moves [pkg] past its neighbour in the row as shown ([visible]), swapping the two in [raw]. */
fun pinMove(raw: List<String>, visible: List<String>, pkg: String, delta: Int): List<String> {
    val other = visible.getOrNull(visible.indexOf(pkg).takeIf { it >= 0 }?.plus(delta) ?: return raw) ?: return raw
    val i = raw.indexOf(pkg); val j = raw.indexOf(other)
    if (i < 0 || j < 0) return raw
    return raw.toMutableList().apply { this[i] = other; this[j] = pkg }
}

fun resolvePinned(pinned: List<String>, installed: Set<String>): List<String> =
    pinned.distinct().filter { it in installed || it == MACHINE_ID }

/**
 * Existing installs already saved their pins, so the machine would never appear: append it once.
 * Returns the list to save, or null when the migration already ran (a later "Remove from row" sticks).
 */
fun migratePins(pinned: List<String>, migrated: Boolean): List<String>? = when {
    migrated -> null
    MACHINE_ID in pinned -> pinned
    else -> pinned + MACHINE_ID
}

class AppRepository(private val context: Context) {
    private val pm: PackageManager get() = context.packageManager

    /** All apps that can be launched from a TV launcher (leanback first, normal launcher as fallback). */
    fun launchable(): List<AppEntry> {
        val seen = LinkedHashMap<String, AppEntry>()
        listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER).forEach { cat ->
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0).forEach { ri ->
                val pkg = ri.activityInfo.packageName
                if (pkg != context.packageName && pkg !in seen) seen[pkg] = entry(pkg)
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    fun installed(): Set<String> = launchable().map { it.pkg }.toSet()

    // Cache per package + update time: returning to HOME must not re-create banners (that made tiles blink).
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, AppEntry>>()

    fun entry(pkg: String): AppEntry {
        val updated = runCatching { pm.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(0L)
        cache[pkg]?.let { (t, e) -> if (t == updated) return e }
        return load(pkg).also { cache[pkg] = updated to it }
    }

    private fun load(pkg: String): AppEntry {
        val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
        return AppEntry(
            pkg = pkg,
            label = ai?.let { pm.getApplicationLabel(it).toString() } ?: pkg,
            banner = runCatching { pm.getApplicationBanner(pkg) }.getOrNull()
                ?: runCatching { pm.getLeanbackLaunchIntentForPackage(pkg)?.let { pm.getActivityBanner(it) } }.getOrNull(),
            icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull(),
        )
    }

    fun canLaunch(pkg: String): Boolean = pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null

    fun openInfo(pkg: String) {
        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openStore(pkg: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$pkg")).setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Returns false if the app is gone (caller just ignores it). */
    fun launch(pkg: String): Boolean {
        val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
