package no.ried.riedtv.data.hdmi

/**
 * The TV-input button's choice while its pill shows ("Alt-Tab"): [inputs] are the box then every other device in
 * HDMI order (see [InputSwitch.inputs]), [current] the one showing now, [pick] where the switch will go.
 */
data class InputPick(val inputs: List<InputChoice>, val current: Int, val pick: Int) {
    val target: InputChoice get() = inputs[pick]

    /** The next press: the input after [pick]; null when that is the one showing (the switch is called off). */
    fun press(): InputPick? = copy(pick = (pick + 1) % inputs.size).takeIf { it.pick != current }
}

object InputPicker {
    /** The first press: the input after the one showing; null when there is nothing else to pick. */
    fun start(inputs: List<InputChoice>, current: Int): InputPick? =
        if (inputs.size < 2) null else InputPick(inputs, current, (current + 1) % inputs.size)

    /**
     * The button's first press, judged by where the TV was before it: the input after that one. A press on a device
     * already brought the TV back to the box (Xiaomi's system), so the box counts as showing; a pick of the box is
     * then already done ([InputPick.pick] == [InputPick.current]).
     */
    fun first(s: CecState, inputs: List<InputChoice>): InputPick? {
        if (inputs.size < 2) return null
        val now = current(s)
        val was = if (s.cameBack) s.others.indexOfFirst { it.port == s.from }.let { if (it < 0) 0 else it + 1 } else now
        return InputPick(inputs, now, (was + 1) % inputs.size)
    }

    /** Which of [InputSwitch.inputs] shows now (0 = the box), counting a press that already brought the TV back. */
    fun current(s: CecState): Int {
        if (s.onBox || s.cameBack) return 0
        val i = s.others.indexOfFirst { it.port == s.from }
        return if (i < 0) 0 else i + 1
    }
}
