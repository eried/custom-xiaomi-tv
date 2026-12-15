package no.ried.riedtv.data.hdmi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The TV-input button while its pill shows: each press picks the next input; landing on the one showing dismisses. */
class InputPickerTest {
    private val box = InputChoice("Xiaomi TV Box", 1, "cmd hdmi_control onetouchplay", showing = true)
    private val ps5 = InputChoice("PlayStation 5", 2, "cmd hdmi_control deviceselect 9", showing = false)
    private val xbox = InputChoice("XBOX", 3, "cmd hdmi_control deviceselect 8", showing = false)

    @Test fun theFirstPressPicksTheInputAfterTheOneShowing() =
        assertEquals("PlayStation 5", InputPicker.start(listOf(box, ps5, xbox), current = 0)!!.target.name)

    @Test fun onTheLastDeviceTheFirstPressPicksTheBox() =
        assertEquals("Xiaomi TV Box", InputPicker.start(listOf(box, ps5, xbox), current = 2)!!.target.name)

    @Test fun pressingAgainWalksOnInHdmiOrder() =
        assertEquals("XBOX", InputPicker.start(listOf(box, ps5, xbox), current = 0)!!.press()!!.target.name)

    @Test fun landingOnTheInputShowingDismisses() =
        assertNull(InputPicker.start(listOf(box, xbox), current = 0)!!.press())

    @Test fun withNothingElseToPickThereIsNoPick() = assertNull(InputPicker.start(listOf(box), current = 0))

    private val onXbox = CecState(4, onBox = false, others = listOf(CecSource(9, "PlayStation 5", 0x2000), CecSource(8, "XBOX", 0x3000)), from = 0x3000)

    @Test fun aPressThatAlreadyBroughtTheTvBackIsDone() {
        // On the last device, Xiaomi's system took the TV back to the box: the pick is the box, which is showing.
        val p = InputPicker.first(onXbox.copy(cameBack = true), listOf(box, ps5, xbox))!!
        assertEquals(0, p.pick)
        assertEquals(0, p.current)
    }

    @Test fun fromAMiddleDeviceItStillGoesOnToTheNext() {
        val p = InputPicker.first(onXbox.copy(from = 0x2000, cameBack = true), listOf(box, ps5, xbox))!!
        assertEquals("XBOX", p.target.name)
        assertNull(p.press()) // then the box, which is showing now: called off
    }

    @Test fun onTheBoxTheFirstPickIsTheNextDevice() =
        assertEquals("PlayStation 5", InputPicker.first(onXbox.copy(onBox = true, from = null), listOf(box, ps5, xbox))!!.target.name)

    @Test fun whereTheTvIsNow() {
        val s = CecState(4, onBox = false, others = listOf(CecSource(9, "PlayStation 5", 0x2000), CecSource(8, "XBOX", 0x3000)), from = 0x3000)
        assertEquals(2, InputPicker.current(s))
        assertEquals(0, InputPicker.current(s.copy(onBox = true, from = null)))
        // The press itself already brought the TV back to the box (Xiaomi's system does that on any key).
        assertEquals(0, InputPicker.current(s.copy(cameBack = true)))
    }
}
