package no.ried.riedtv.data.apps

/** An app with live processes; [kb] = their memory added up (RSS). */
data class RunningApp(val pkg: String, val kb: Long)

/**
 * The quick panel's task manager and "Close app". Both run as the box's shell (see AdbShell): an ordinary app may
 * only ask Android to trim background processes, which it ignores for apps in use; the shell's `am force-stop`
 * really stops one, and `pidof` afterwards tells whether it's gone.
 */
object TaskManager {
    const val LIST = "ps -A -o RSS,NAME"
    private val pkgName = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+""")

    /** Launchable apps (not [self]) with a running process (`pkg` or `pkg:sub`), biggest first. */
    fun parse(ps: String, launchable: Set<String>, self: String): List<RunningApp> =
        ps.lines().mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            val kb = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val pkg = parts.getOrNull(1)?.substringBefore(':') ?: return@mapNotNull null
            if (pkg in launchable && pkg != self) pkg to kb else null
        }.groupBy({ it.first }, { it.second }).map { (p, kbs) -> RunningApp(p, kbs.sum()) }.sortedByDescending { it.kb }

    /** Stops [pkg] and prints whatever is left of it; null when [pkg] isn't a package name. */
    fun closeCommand(pkg: String): String? = if (pkgName.matches(pkg)) "am force-stop $pkg; pidof $pkg" else null

    /** [closeCommand]'s output: nothing printed = no process left. */
    fun closed(out: String): Boolean = out.isBlank()

    /** Where focus lands after [closed] leaves the list: the app above it, else the one below, else none (null). */
    fun focusAfterClose(pkgs: List<String>, closed: String): String? {
        val i = pkgs.indexOf(closed)
        return pkgs.getOrNull(i - 1) ?: pkgs.getOrNull(i + 1)?.takeIf { i >= 0 }
    }
}
