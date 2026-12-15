package no.ried.riedtv.data.apps

/** Cumulative CPU time from /proc/stat's "cpu" line: [idle] (idle + iowait) and [total]. */
data class CpuSample(val idle: Long, val total: Long)

/** CPU use for the quick panel's graph. Apps can't read /proc/stat any more, so it's read through the box's shell. */
object CpuLoad {
    const val READ = "head -1 /proc/stat"

    fun parse(out: String): CpuSample? {
        val line = out.lineSequence().firstOrNull { it.startsWith("cpu ") } ?: return null
        val n = line.removePrefix("cpu").trim().split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
        if (n.size < 4) return null
        // user nice system idle iowait irq softirq steal (guest time is already inside user/nice)
        val fields = n.take(8)
        return CpuSample(idle = n[3] + (n.getOrNull(4) ?: 0), total = fields.sum())
    }

    /** Busy share (0–100) between two readings; null when no time passed. */
    fun percent(a: CpuSample, b: CpuSample): Int? {
        val total = b.total - a.total
        if (total <= 0) return null
        return (((total - (b.idle - a.idle)) * 100) / total).toInt().coerceIn(0, 100)
    }
}
