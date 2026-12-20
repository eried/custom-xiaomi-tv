package no.ried.riedtv.data.hdmi

/** Another HDMI device that answers over the HDMI cable (CEC), e.g. an Xbox. [port] is its physical address. */
data class CecSource(val logical: Int, val name: String, val port: Int)

/**
 * [onBox]: the box was showing when the button was pressed. [from]: the HDMI address showing otherwise.
 * [cameBack]: the press itself already brought the TV back to the box (Xiaomi's system does that on any key).
 */
data class CecState(val self: Int?, val onBox: Boolean, val others: List<CecSource>, val from: Int? = null, val cameBack: Boolean = false)

/** One TV input in the quick panel: [port] is its HDMI number on the TV, [command] switches the TV to it. */
data class InputChoice(val name: String, val port: Int?, val command: String, val showing: Boolean)

/** What to run (as the shell, see [AdbShell]; null = nothing, already there) and the name of where the TV goes. */
data class SwitchStep(val command: String?, val target: String)

/**
 * The "Switch input" button: from the box to the next HDMI device that speaks CEC, and from there back to the box.
 * Reads `dumpsys hdmi_control`; `deviceselect` and `onetouchplay` are Android's own HDMI controls (shell only).
 */
object InputSwitch {
    const val DUMP = "dumpsys hdmi_control"
    private val device = Regex("""CEC: logical_address: 0x([0-9a-fA-F]+) device_type: (\d+) .*?display_name: (.*?) power_status: .*?physical_address: 0x([0-9a-fA-F]+)""")

    private val poweredOn = Regex("""CEC: logical_address: 0x([0-9a-fA-F]+) device_type: .*? power_status: 0 physical_address""")

    private val record = Regex("""time=(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d) active source=\((?:0x[0-9a-fA-F]+|invalid), 0x([0-9a-fA-F]+)\) isActiveSource=(true|false) from=(\S+)""")
    private val clock get() = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)

    /** [pressedAt]: when the button went down, as the box's clock writes it ("yyyy-MM-dd HH:mm:ss"). */
    fun pressTime(ms: Long): String = clock.format(java.util.Date(ms))

    /**
     * [pressedAt] given: where the TV was just before the press, from the box's active-source history. Xiaomi's
     * system brings the TV back to the box (its own one-touch play) on any key, before RIEDTV sees it; that record,
     * in the press's second or the one before, is left out.
     */
    fun parse(dump: String, pressedAt: String? = null): CecState {
        val self = Regex("""mCecLocalDevices: (\d+)""").find(dump)?.groupValues?.get(1)?.toIntOrNull()
        val nowOnBox = Regex("""isActiveSource\(\): (true|false)""").find(dump)?.groupValues?.get(1) == "true"
        val history = record.findAll(dump).map { it.destructured }.toList()
        val since = pressedAt?.let { runCatching { pressTime(clock.parse(it)!!.time - 1000) }.getOrNull() }
        val byPress = { r: List<String> -> since != null && r[0] >= since && r[3].startsWith("OneTouchPlayAction") }
        val before = history.map { it.toList() }.let { rs ->
            val cut = rs.indexOfFirst(byPress)
            if (cut < 0) rs.lastOrNull() else rs.take(cut).lastOrNull()
        }
        val pressed = since != null && history.any { byPress(it.toList()) }
        val onBox = if (pressed) before == null || before[2] == "true" else nowOnBox
        val from = if (onBox) null else before?.get(1)?.toIntOrNull(16)
        val all = device.findAll(dump).map { m ->
            val (logical, type, name, port) = m.destructured
            Triple(logical.toInt(16), type.toInt(), CecSource(logical.toInt(16), name.trim(), port.toInt(16)))
        }.toList()
        // Not the TV (type 0) and not this box; each device once, in HDMI port order. Without a port (0xFFFF, e.g. the
        // "Secondary_TV" a TV can show up as) there is nothing to switch to.
        val ownLogical = all.firstOrNull { it.second == self }?.first
        val others = all.filter { it.second != 0 && it.first != ownLogical && it.third.port in 1 until NO_PORT }.map { it.third }.distinctBy { it.logical }.sortedBy { it.port }
        return CecState(self, onBox, others, from, cameBack = pressed && !onBox)
    }

    /** The box's own HDMI port on the TV (1 for 0x1000), or null when unknown. */
    fun boxPort(dump: String, s: CecState): Int? =
        device.findAll(dump).firstOrNull { it.groupValues[2].toIntOrNull() == s.self }?.groupValues?.get(4)?.toIntOrNull(16)?.shr(12)?.takeIf { it > 0 }

    /** The quick panel's TV inputs: the box first, then every other device in port order, and which one shows now. */
    fun inputs(s: CecState, boxName: String, boxPort: Int?): List<InputChoice> =
        listOf(InputChoice(boxName, boxPort, "cmd hdmi_control onetouchplay", s.onBox)) +
            s.others.map { InputChoice(it.name.ifBlank { "HDMI ${it.port shr 12}" }, it.port shr 12, "cmd hdmi_control deviceselect ${it.logical}", !s.onBox && s.from == it.port) }

    /**
     * "Stay on the device that turned the TV on": the box just woke at [wokeAt] and took the screen, but another
     * device (e.g. an Xbox) asked for it within [WAKE_BEFORE_S] seconds before or [WAKE_AFTER_S] after that, so it was
     * that device that turned the TV on (and the TV woke the box). A sleeping box can miss that request and only hear
     * the TV come on at the box's input; then it is the one other device that is switched on. Not when the box itself
     * asked for the screen (its remote woke it). Returns the switch back to the device, else null.
     */
    fun wakeReturn(dump: String, wokeAt: String): SwitchStep? {
        val woke = runCatching { clock.parse(wokeAt)!!.time }.getOrNull() ?: return null
        val history = record.findAll(dump).map { it.destructured.toList() }.toList()
        val last = history.lastOrNull() ?: return null
        if (last[2] != "true") return null // another device has the screen already
        val s = parse(dump)
        val (from, to) = pressTime(woke - WAKE_BEFORE_S * 1000) to pressTime(woke + WAKE_AFTER_S * 1000)
        val around = history.filter { it[0] in from..to }
        val asked = around.lastOrNull { r -> r[2] == "false" && s.others.any { it.port == r[1].toIntOrNull(16) } }
        val d = if (asked != null) s.others.first { it.port == asked[1].toIntOrNull(16) } else {
            if (around.none { "handleRoutingChange" in it[3] } || around.any { it[3].startsWith("OneTouchPlayAction") }) return null
            val on = poweredOn.findAll(dump).map { it.groupValues[1].toInt(16) }.toSet()
            s.others.singleOrNull { it.logical in on } ?: return null
        }
        return SwitchStep("cmd hdmi_control deviceselect ${d.logical}", d.name.ifBlank { "HDMI ${d.port shr 12}" })
    }

    /**
     * Does this key, pressed just after a wake, mean the owner wants the box? Not the power keys: the box presses Power
     * itself when it is woken over HDMI. (Woken by its remote's Power, the box asks for the screen: see [wakeReturn].)
     */
    fun ownerPressed(keyCode: Int): Boolean =
        keyCode != android.view.KeyEvent.KEYCODE_POWER && keyCode != android.view.KeyEvent.KEYCODE_WAKEUP

    /**
     * Did [command] (sent at [since], box clock) move the TV? Back to the box: the box has the screen (also when it
     * already had it: Android then ignores the command and writes no new record).
     * To a device: that device's HDMI address has the screen.
     */
    fun landed(dump: String, command: String, since: String): Boolean {
        val after = record.findAll(dump).map { it.destructured.toList() }.filter { it[0] >= since }.toList()
        if (command.endsWith("onetouchplay")) return parse(dump).onBox
        val logical = command.substringAfterLast(' ').toIntOrNull() ?: return true
        val port = device.findAll(dump).firstOrNull { it.groupValues[1].toInt(16) == logical }?.groupValues?.get(4)?.toIntOrNull(16)
        return after.any { r ->
            val p = r[1].toIntOrNull(16)
            r[2] == "false" && p != null && (if (port != null) p == port else p != 0 && p != 0xFFFF && p != boxPhysical(dump))
        }
    }

    private fun boxPhysical(dump: String): Int? {
        val self = Regex("""mCecLocalDevices: (\d+)""").find(dump)?.groupValues?.get(1)?.toIntOrNull()
        return device.findAll(dump).firstOrNull { it.groupValues[2].toIntOrNull() == self }?.groupValues?.get(4)?.toIntOrNull(16)
    }

    /**
     * Sends [command] and checks the TV really moved; if not, sends it again (once more: [TRIES]). Right after the
     * box wakes it is still relearning the HDMI devices, and a switch then goes to no address and is lost.
     * [run] is the box's shell; [wait] the pause between checks. True when the TV moved.
     */
    suspend fun switchAndConfirm(run: suspend (String) -> String?, command: String, now: () -> String, wait: suspend () -> Unit,
                                 onRetry: () -> Unit = {}): Boolean {
        val since = now()
        repeat(TRIES) { attempt ->
            if (attempt > 0) onRetry()
            run(command)
            repeat(CHECKS) {
                wait()
                val dump = run(DUMP) ?: return false
                if (landed(dump, command, since)) return true
            }
        }
        return false
    }

    const val TRIES = 2 // one retry
    /** Looks per try, [CHECK_MS] apart: a TV can take 5 s to change input, so it gets about 8 s before the retry. */
    const val CHECKS = 8
    const val CHECK_MS = 1_000L
    private const val NO_PORT = 0xFFFF
    const val WAKE_BEFORE_S = 30L
    const val WAKE_AFTER_S = 15L

    fun boxName(dump: String, s: CecState): String =
        device.findAll(dump).firstOrNull { it.groupValues[2].toIntOrNull() == s.self }?.groupValues?.get(3)?.trim()?.ifBlank { null } ?: "the box"

    /**
     * On the box: the first other device. On a device: the next one by HDMI port, after the last back to the box
     * (nothing to run when the press already brought it back). Nothing when no other device answers.
     */
    fun next(s: CecState, boxName: String = "Xiaomi TV Box"): SwitchStep? {
        if (s.others.isEmpty()) return null
        val go = { d: CecSource -> SwitchStep("cmd hdmi_control deviceselect ${d.logical}", d.name.ifBlank { "HDMI ${d.port shr 12}" }) }
        if (s.onBox) return go(s.others.first())
        s.from?.let { at -> s.others.firstOrNull { it.port > at }?.let { return go(it) } }
        return SwitchStep(if (s.cameBack) null else "cmd hdmi_control onetouchplay", boxName)
    }
}
