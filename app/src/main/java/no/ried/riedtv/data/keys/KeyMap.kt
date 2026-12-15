package no.ried.riedtv.data.keys

/**
 * Remote app/voice buttons. The Xiaomi RC sends generic BUTTON_n codes for its app buttons, so their codes are
 * learned on the device (Settings → Remote buttons → press the button). Voice defaults to the assist keys.
 */
enum class RemoteKey(val title: String, val defaultCodes: Set<Int>) {
    NETFLIX("Netflix", emptySet()),
    PRIME("Prime Video", setOf(194)), // BUTTON_7 (scan 207 in Vendor_2717_Product_32b9.kl); otherwise mitv.service sends it to Prime Video
    YOUTUBE("YouTube", emptySet()),
    XIAOMI("Xiaomi TV", emptySet()),
    // The Xiaomi BLE remote sends a single KEY_SEARCH tap (even when held); others send ASSIST / VOICE_ASSIST.
    VOICE("Voice", setOf(186, 84, 219, 231)), // PROG_BLUE (Xiaomi mic button, see Vendor_2717_Product_32b9.kl), SEARCH, ASSIST, VOICE_ASSIST
    APPS("Apps", setOf(284)), // KEYCODE_ALL_APPS (the remote's Apps button)
    ;

    companion object {
        fun fromKeyCode(code: Int, codes: Map<RemoteKey, Set<Int>>): RemoteKey? = entries.firstOrNull { code in (codes[it] ?: emptySet()) }
    }
}

sealed interface KeyTarget {
    data class App(val pkg: String) : KeyTarget
    data object Search : KeyTarget
    /** RIEDTV's all-apps grid. */
    data object AllApps : KeyTarget
    /** TV input: the box ⇄ the other HDMI devices (e.g. an Xbox), over the HDMI cable. */
    data object SwitchInput : KeyTarget
    /** Let the system handle the button as it normally would. */
    data object Default : KeyTarget
}

/** Serialised as `NETFLIX=app:com.netflix.ninja;VOICE=search;PRIME=default`. */
object KeyMap {
    val defaults: Map<RemoteKey, KeyTarget> = mapOf(
        RemoteKey.NETFLIX to KeyTarget.App("com.netflix.ninja"),
        RemoteKey.PRIME to KeyTarget.App("com.stremio.one"),
        RemoteKey.YOUTUBE to KeyTarget.App("com.google.android.youtube.tv"),
        RemoteKey.XIAOMI to KeyTarget.App("no.nrk.tv"),
        RemoteKey.VOICE to KeyTarget.Search,
        RemoteKey.APPS to KeyTarget.AllApps,
    )

    fun decode(raw: String?): Map<RemoteKey, KeyTarget> {
        val out = defaults.toMutableMap()
        raw?.split(';')?.forEach { entry ->
            val (k, v) = entry.split('=', limit = 2).takeIf { it.size == 2 } ?: return@forEach
            val key = RemoteKey.entries.firstOrNull { it.name == k.trim() } ?: return@forEach
            out[key] = parseTarget(v.trim())
        }
        return out
    }

    fun encode(map: Map<RemoteKey, KeyTarget>): String = map.entries.joinToString(";") { (k, t) ->
        "${k.name}=" + when (t) {
            is KeyTarget.App -> "app:${t.pkg}"
            KeyTarget.Search -> "search"
            KeyTarget.AllApps -> "allapps"
            KeyTarget.SwitchInput -> "input"
            KeyTarget.Default -> "default"
        }
    }

    /** Learned key codes, serialised as `PRIME=193;XIAOMI=194,180`; keys without learned codes use their defaults. */
    fun decodeCodes(raw: String?): Map<RemoteKey, Set<Int>> {
        val out = RemoteKey.entries.associateWith { it.defaultCodes }.toMutableMap()
        raw?.split(';')?.forEach { entry ->
            val (k, v) = entry.split('=', limit = 2).takeIf { it.size == 2 } ?: return@forEach
            val key = RemoteKey.entries.firstOrNull { it.name == k.trim() } ?: return@forEach
            val set = v.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
            // Learned codes add to the built-in defaults (a stored list from an older version must never hide new defaults).
            if (set.isNotEmpty()) out[key] = set + key.defaultCodes
        }
        return out
    }

    /** Only the learned part is stored; defaults come from the app version that is installed. */
    fun encodeCodes(codes: Map<RemoteKey, Set<Int>>): String =
        codes.mapValues { (k, v) -> v - k.defaultCodes }.filterValues { it.isNotEmpty() }
            .entries.joinToString(";") { (k, v) -> "${k.name}=${v.joinToString(",")}" }

    /** Package → the remote key that opens it ("YouTube"), for the badges on the app tiles. */
    fun badges(map: Map<RemoteKey, KeyTarget>): Map<String, String> =
        map.entries.mapNotNull { (k, t) -> (t as? KeyTarget.App)?.let { it.pkg to k.title } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, keys) -> keys.joinToString(" · ") }

    /** D-pad, OK, Back, Home, Enter, menu and volume/power keys are never remappable. */
    fun isLearnable(code: Int): Boolean = code !in setOf(3, 4, 19, 20, 21, 22, 23, 24, 25, 26, 66, 82, 164, 85)

    private fun parseTarget(v: String): KeyTarget = when {
        v == "search" -> KeyTarget.Search
        v == "allapps" -> KeyTarget.AllApps
        v == "input" -> KeyTarget.SwitchInput
        v.startsWith("app:") && v.length > 4 -> KeyTarget.App(v.removePrefix("app:"))
        else -> KeyTarget.Default
    }
}
