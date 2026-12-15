package no.ried.riedtv.data.aurora

/** One reading of check.ried.no (plain `key=value` lines). */
data class AuroraStatus(
    val ts: Long,
    val dark: Boolean,
    val detected: Boolean,
    val count: Int,
    val cameras: Int,
    val green: Float,
    val red: Float,
    val violet: Float,
    val weighted: Float,
    val intensity: Int,
) {
    companion object {
        /** Returns null unless `ts` and `detected` are present and numeric. */
        fun parse(body: String): AuroraStatus? {
            val kv = body.lineSequence()
                .mapNotNull { line -> line.split('=', limit = 2).takeIf { it.size == 2 } }
                .associate { (k, v) -> k.trim() to v.trim() }
            val ts = kv["ts"]?.toLongOrNull() ?: return null
            val detected = kv["detected"]?.toIntOrNull() ?: return null
            fun i(k: String) = kv[k]?.toIntOrNull() ?: 0
            fun f(k: String) = kv[k]?.toFloatOrNull() ?: 0f
            return AuroraStatus(
                ts = ts, dark = i("dark") == 1, detected = detected == 1, count = i("count"), cameras = i("cameras"),
                green = f("green"), red = f("red"), violet = f("violet"), weighted = f("weighted"), intensity = i("intensity"),
            )
        }
    }
}

sealed interface AuroraUi {
    data object Quiet : AuroraUi
    data object Daylight : AuroraUi
    data object Offline : AuroraUi
    data class Active(val intensity: Int, val green: Float, val red: Float, val violet: Float) : AuroraUi
}

fun AuroraStatus?.toUi(): AuroraUi = when {
    this == null -> AuroraUi.Offline
    detected -> AuroraUi.Active(intensity, green, red, violet)
    !dark -> AuroraUi.Daylight
    else -> AuroraUi.Quiet
}

/**
 * When to pop the aurora alert up over other apps: each time it turns active, once. Quiet or daylight re-arms it;
 * Offline (a network hiccup) doesn't, so a dropped reading never repeats the alert for the same aurora.
 */
class AuroraAlertGate {
    private var armed = true
    fun next(ui: AuroraUi): Boolean = when (ui) {
        is AuroraUi.Active -> armed.also { armed = false }
        AuroraUi.Quiet, AuroraUi.Daylight -> { armed = true; false }
        AuroraUi.Offline -> false
    }
}
