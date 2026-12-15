package no.ried.riedtv.data.apps

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager

data class AppDetails(
    val version: String?,
    val lastUsedMs: Long?,       // epoch ms of last time in front (needs usage access)
    val todayMs: Long?,          // foreground time today
    val sizeBytes: Long?,        // app + data + cache (needs usage access)
)

/** Per-app info for the long-press menu. Usage/storage need GET_USAGE_STATS (install.ps1 grants it via appops). */
fun readAppDetails(context: Context, pkg: String, now: Long = System.currentTimeMillis()): AppDetails {
    val pm = context.packageManager
    val version = runCatching { pm.getPackageInfo(pkg, 0).versionName }.getOrNull()
    val usm = context.getSystemService(UsageStatsManager::class.java)
    val dayStart = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0)
    }.timeInMillis
    val stats = runCatching { usm.queryAndAggregateUsageStats(dayStart, now)[pkg] }.getOrNull()
    val week = runCatching { usm.queryAndAggregateUsageStats(now - 7 * 86_400_000L, now)[pkg] }.getOrNull()
    val size = runCatching {
        val ssm = context.getSystemService(StorageStatsManager::class.java)
        val s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle())
        s.appBytes + s.dataBytes + s.cacheBytes
    }.getOrNull()
    return AppDetails(version, week?.lastTimeUsed?.takeIf { it > 0 }, stats?.totalTimeInForeground, size)
}

fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
    val m = (now - ms) / 60_000
    return when { m < 1 -> "just now"; m < 60 -> "$m min ago"; m < 1440 -> "${m / 60} h ago"; else -> "${m / 1440} d ago" }
}

fun duration(ms: Long): String { val m = ms / 60_000; return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min" }
/** Number and unit joined by a non-breaking space so they never wrap apart. */
fun bytes(b: Long): String = if (b >= 1L shl 30) "%.1f GB".format(b / (1024.0 * 1024 * 1024)) else "${b / (1024 * 1024)} MB"

/** One line for the Settings "System" tile. */
fun systemSummary(context: Context): String {
    val mi = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    val fs = StatFs(Environment.getDataDirectory().path)
    val up = SystemClock.elapsedRealtime() / 60_000
    return listOf(
        "Android ${Build.VERSION.RELEASE}",
        "RAM ${bytes(mi.availMem)} free of ${bytes(mi.totalMem)}",
        "Storage ${bytes(fs.availableBytes)} free",
        "Up " + if (up >= 60) "${up / 60} h ${up % 60} min" else "$up min",
    ).joinToString("  ·  ")
}
