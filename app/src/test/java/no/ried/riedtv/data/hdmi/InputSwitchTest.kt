package no.ried.riedtv.data.hdmi

import no.ried.riedtv.data.keys.KeyMap
import no.ried.riedtv.data.keys.KeyTarget
import no.ried.riedtv.data.keys.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Switch input" button: the box ⇄ the other HDMI devices, over the HDMI cable (CEC). Dumps are from the real box. */
class InputSwitchTest {
    private fun dump(active: Boolean, extra: String = "") = """
mCecLocalDevices: 4 
  mDeviceInfos:
    CEC: logical_address: 0x00 device_type: 0 cec_version: 5 vendor_id: 53461 display_name:  power_status: 0 physical_address: 0x0000 port_id: -1
    CEC: logical_address: 0x04 device_type: 4 cec_version: 5 vendor_id: 1877008 display_name: Xiaomi TV Box power_status: 0 physical_address: 0x1000 port_id: 0
    CEC: logical_address: 0x08 device_type: 4 cec_version: 5 vendor_id: 1023 display_name: XBOX power_status: 0 physical_address: 0x3000 port_id: -1
$extra
  HdmiCecLocalDevice #4:
    mActiveSource: (0x04, 0x1000)
    isActiveSource(): $active
"""

    @Test fun findsTheOtherDevicesButNotTheTvOrTheBox() =
        assertEquals(listOf(CecSource(8, "XBOX", 0x3000)), InputSwitch.parse(dump(true)).others)

    @Test fun onTheBoxItSwitchesToTheXbox() =
        assertEquals(SwitchStep("cmd hdmi_control deviceselect 8", "XBOX"), InputSwitch.next(InputSwitch.parse(dump(true))))

    @Test fun onTheXboxItComesBackToTheBox() =
        assertEquals(SwitchStep("cmd hdmi_control onetouchplay", "Xiaomi TV Box"), InputSwitch.next(InputSwitch.parse(dump(false))))

    @Test fun withNoOtherDeviceItStaysOnTheBox() {
        val onlyBox = dump(true).lines().filterNot { "XBOX" in it }.joinToString("\n")
        assertEquals(null, InputSwitch.next(InputSwitch.parse(onlyBox)))
    }

    @Test fun moreDevicesAreVisitedInHdmiPortOrderThenBackToTheBox() {
        val ps = "    CEC: logical_address: 0x09 device_type: 4 cec_version: 5 vendor_id: 1 display_name: PlayStation 5 power_status: 0 physical_address: 0x2000 port_id: -1"
        val s = InputSwitch.parse(dump(true, ps))
        assertEquals(listOf("PlayStation 5", "XBOX"), s.others.map { it.name })
        assertEquals("cmd hdmi_control deviceselect 9", InputSwitch.next(s)!!.command)
    }

    // Real history from the box: on the Xbox, then the press itself (Xiaomi's system brings the TV back on any key) at 21:38:02.
    private val history = """
      time=2026-12-10 21:37:54 active source=(invalid, 0x3000) isActiveSource=false from=HdmiCecLocalDevicePlayback#handleRoutingChangeAndInformation()
      time=2026-12-10 21:37:55 active source=(0x08, 0x3000) isActiveSource=false from=HdmiCecLocalDeviceSource#handleActiveSource()
      time=2026-12-10 21:38:02 active source=(0x04, 0x1000) isActiveSource=true from=OneTouchPlayAction#broadcastActiveSource()
      time=2026-12-10 21:38:02 active source=(0x04, 0x1000) isActiveSource=true from=ActiveSourceAction"""

    @Test fun whenThePressItselfBroughtTheTvBackItDoesNotSwitchAway() {
        val s = InputSwitch.parse(dump(true, history), pressedAt = "2026-12-10 21:38:02")
        assertEquals(SwitchStep(null, "Xiaomi TV Box"), InputSwitch.next(s))
    }

    @Test fun aPressOnTheBoxAfterAnEarlierReturnStillGoesToTheXbox() {
        val s = InputSwitch.parse(dump(true, history), pressedAt = "2026-12-10 21:40:00")
        assertEquals("cmd hdmi_control deviceselect 8", InputSwitch.next(s)!!.command)
    }

    @Test fun ifTheSystemDidNotBringItBackItAsksForTheBox() {
        val onXbox = history.lines().filterNot { "21:38:02" in it }.joinToString("\n")
        val s = InputSwitch.parse(dump(false, onXbox), pressedAt = "2026-12-10 21:39:00")
        assertEquals(SwitchStep("cmd hdmi_control onetouchplay", "Xiaomi TV Box"), InputSwitch.next(s))
    }

    @Test fun fromTheFirstOfTwoDevicesItGoesOnToTheSecond() {
        val ps = "    CEC: logical_address: 0x09 device_type: 4 cec_version: 5 vendor_id: 1 display_name: PlayStation 5 power_status: 0 physical_address: 0x2000 port_id: -1\n" +
            "      time=2026-12-10 21:37:55 active source=(0x09, 0x2000) isActiveSource=false from=HdmiCecLocalDeviceSource#handleActiveSource()\n" +
            "      time=2026-12-10 21:38:02 active source=(0x04, 0x1000) isActiveSource=true from=OneTouchPlayAction#broadcastActiveSource()"
        val s = InputSwitch.parse(dump(true, ps), pressedAt = "2026-12-10 21:38:02")
        assertEquals(SwitchStep("cmd hdmi_control deviceselect 8", "XBOX"), InputSwitch.next(s))
    }

    // Real: the TV answering from its spare address, with no HDMI port of its own.
    @Test fun aDeviceWithoutAnHdmiPortIsNotAnInput() {
        val ghost = "    CEC: logical_address: 0x0E device_type: 2 cec_version: 5 vendor_id: 16777215 display_name: Secondary_TV power_status: -1 physical_address: 0xFFFF port_id: -1"
        assertEquals(listOf("XBOX"), InputSwitch.parse(dump(true, ghost)).others.map { it.name })
    }

    @Test fun switchingToTheBoxWhileItShowsHasAlreadyLanded() =
        assertEquals(true, InputSwitch.landed(dump(true, history), "cmd hdmi_control onetouchplay", since = "2026-12-10 22:00:00"))

    @Test fun theInputListIsTheBoxThenEveryOtherDeviceInPortOrder() {
        val ps = "    CEC: logical_address: 0x09 device_type: 4 cec_version: 5 vendor_id: 1 display_name: PlayStation 5 power_status: 0 physical_address: 0x2000 port_id: -1"
        val d = dump(true, ps)
        val s = InputSwitch.parse(d)
        assertEquals(listOf(
            InputChoice("Xiaomi TV Box", 1, "cmd hdmi_control onetouchplay", showing = true),
            InputChoice("PlayStation 5", 2, "cmd hdmi_control deviceselect 9", showing = false),
            InputChoice("XBOX", 3, "cmd hdmi_control deviceselect 8", showing = false),
        ), InputSwitch.inputs(s, InputSwitch.boxName(d, s), boxPort = InputSwitch.boxPort(d, s)))
    }

    // The Xbox turns the TV on (21:50:00); the TV wakes the box, which takes the screen (21:50:06).
    private val xboxBoot = """
      time=2026-12-10 21:50:00 active source=(0x08, 0x3000) isActiveSource=false from=HdmiCecLocalDeviceSource#handleActiveSource()
      time=2026-12-10 21:50:06 active source=(0x04, 0x1000) isActiveSource=true from=OneTouchPlayAction#broadcastActiveSource()"""

    @Test fun whenTheXboxWokeTheBoxTheScreenGoesBackToTheXbox() = assertEquals(
        SwitchStep("cmd hdmi_control deviceselect 8", "XBOX"),
        InputSwitch.wakeReturn(dump(true, xboxBoot), wokeAt = "2026-12-10 21:50:04"),
    )

    @Test fun turningTheBoxOnLongAfterTheXboxStaysOnTheBox() =
        assertEquals(null, InputSwitch.wakeReturn(dump(true, xboxBoot.replace("21:50:06", "22:20:06")), wokeAt = "2026-12-10 22:20:05"))

    @Test fun whenTheXboxStillHasTheScreenNothingIsDone() {
        val stillXbox = xboxBoot.lines().filterNot { "21:50:06" in it }.joinToString("\n")
        assertEquals(null, InputSwitch.wakeReturn(dump(false, stillXbox), wokeAt = "2026-12-10 21:50:04"))
    }

    @Test fun wakingWithNoOtherDeviceInvolvedStaysOnTheBox() {
        val alone = xboxBoot.lines().filterNot { "21:50:00" in it }.joinToString("\n")
        assertEquals(null, InputSwitch.wakeReturn(dump(true, alone), wokeAt = "2026-12-10 21:50:04"))
    }

    // Real: the Xbox turned the TV on, but the sleeping box never heard it ask for the screen. All it got was the TV
    // coming on at its last input, the box's (10:05:23); the Xbox was found, switched on, at 10:05:29.
    private val tvCameOn = """
      time=2026-12-20 02:49:19 active source=(invalid, invalid) isActiveSource=false from=HdmiCecLocalDevicePlayback#onStandby()
      time=2026-12-20 10:05:23 active source=(invalid, 0x1000) isActiveSource=false from=HdmiCecLocalDevicePlayback#handleRoutingChangeAndInformation()
      time=2026-12-20 10:05:23 active source=(0x04, 0x1000) isActiveSource=true from=HdmiCecLocalDevicePlayback#handleRoutingChangeAndInformation()
      time=2026-12-20 10:05:25 active source=(0x04, 0x1000) isActiveSource=true from=ActiveSourceAction"""
    private val wokeByTv = "2026-12-20 10:05:24"

    @Test fun whenTheTvWokeTheBoxAndTheXboxIsOnTheScreenGoesToTheXbox() = assertEquals(
        SwitchStep("cmd hdmi_control deviceselect 8", "XBOX"),
        InputSwitch.wakeReturn(dump(true, tvCameOn), wokeByTv),
    )

    @Test fun whenTheTvWokeTheBoxAndTheXboxIsOffItStaysOnTheBox() =
        assertEquals(null, InputSwitch.wakeReturn(dump(true, tvCameOn).replace("XBOX power_status: 0", "XBOX power_status: 1"), wokeByTv))

    @Test fun whenTheRemoteWokeTheBoxItStaysOnTheBoxEvenWithTheXboxOn() {
        val remote = """
      time=2026-12-20 10:05:24 active source=(0x04, 0x1000) isActiveSource=true from=OneTouchPlayAction#broadcastActiveSource()"""
        assertEquals(null, InputSwitch.wakeReturn(dump(true, remote), wokeByTv))
        assertEquals(null, InputSwitch.wakeReturn(dump(true, tvCameOn + remote), wokeByTv))
    }

    // Real: woken over HDMI, the box presses its own Power key right after the screen comes on.
    @Test fun thePowerKeyTheBoxPressesWhenWokenIsNotTheOwner() {
        assertEquals(false, InputSwitch.ownerPressed(android.view.KeyEvent.KEYCODE_POWER))
        assertEquals(false, InputSwitch.ownerPressed(android.view.KeyEvent.KEYCODE_WAKEUP))
        assertEquals(true, InputSwitch.ownerPressed(android.view.KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(true, InputSwitch.ownerPressed(android.view.KeyEvent.KEYCODE_HOME))
    }

    @Test fun withTwoOtherDevicesOnNoneIsGuessed() {
        val ps = "    CEC: logical_address: 0x09 device_type: 4 cec_version: 5 vendor_id: 1 display_name: PlayStation 5 power_status: 0 physical_address: 0x2000 port_id: -1"
        assertEquals(null, InputSwitch.wakeReturn(dump(true, ps + tvCameOn), wokeByTv))
    }

    @Test fun anUnreadableWakeTimeDoesNothing() = assertEquals(null, InputSwitch.wakeReturn(dump(true, xboxBoot), wokeAt = "soon"))

    // Real history: the box woke at 21:49:14 and was still relearning the devices when the button sent the switch at
    // 21:49:21 (it went to address FF:FF, nowhere); the switch that worked landed at 21:49:30.
    private val lost = """
      time=2026-12-13 21:49:14 active source=(0x04, 0x1000) isActiveSource=true from=OneTouchPlayAction#broadcastActiveSource()
      time=2026-12-13 21:49:16 active source=(0x04, 0x1000) isActiveSource=true from=ActiveSourceAction"""
    private val landedLine = "\n      time=2026-12-13 21:49:30 active source=(0x08, 0x3000) isActiveSource=false from=HdmiCecLocalDeviceSource#handleActiveSource()"

    @Test fun aSwitchThatWentNowhereHasNotLanded() =
        assertEquals(false, InputSwitch.landed(dump(true, lost), "cmd hdmi_control deviceselect 8", since = "2026-12-13 21:49:21"))

    @Test fun aSwitchLandsWhenTheXboxTakesTheScreen() =
        assertEquals(true, InputSwitch.landed(dump(false, lost + landedLine), "cmd hdmi_control deviceselect 8", since = "2026-12-13 21:49:21"))

    @Test fun backToTheBoxLandsWhenTheBoxHasTheScreen() {
        val back = "\n      time=2026-12-13 21:50:00 active source=(0x04, 0x1000) isActiveSource=true from=OneTouchPlayAction#broadcastActiveSource()"
        assertEquals(true, InputSwitch.landed(dump(true, lost + landedLine + back), "cmd hdmi_control onetouchplay", since = "2026-12-13 21:50:00"))
        assertEquals(false, InputSwitch.landed(dump(false, lost + landedLine), "cmd hdmi_control onetouchplay", since = "2026-12-13 21:50:00"))
    }

    @Test fun aLostSwitchIsSentAgainUntilTheTvMoves() = kotlinx.coroutines.runBlocking {
        val sent = mutableListOf<String>()
        var dumps = 0
        val run: suspend (String) -> String? = { cmd ->
            if (cmd == InputSwitch.DUMP) { dumps++; dump(dumps < 9, if (dumps < 9) lost else lost + landedLine) } else { sent += cmd; "" }
        }
        val ok = InputSwitch.switchAndConfirm(run, "cmd hdmi_control deviceselect 8", now = { "2026-12-13 21:49:21" }, wait = {})
        assertEquals(true, ok)
        assertEquals(listOf("cmd hdmi_control deviceselect 8", "cmd hdmi_control deviceselect 8"), sent)
    }

    // Real: the TV took up to 5 s to change input; that is slow, not lost.
    @Test fun aSlowTvGetsTimeBeforeTheSwitchIsSentAgain() = kotlinx.coroutines.runBlocking {
        val sent = mutableListOf<String>()
        var dumps = 0
        val run: suspend (String) -> String? = { cmd ->
            if (cmd == InputSwitch.DUMP) { dumps++; dump(dumps < 7, if (dumps < 7) lost else lost + landedLine) } else { sent += cmd; "" }
        }
        assertEquals(true, InputSwitch.switchAndConfirm(run, "cmd hdmi_control deviceselect 8", now = { "2026-12-13 21:49:21" }, wait = {}))
        assertEquals(1, sent.size)
    }

    @Test fun itRetriesOnceThenGivesUp() = kotlinx.coroutines.runBlocking {
        val sent = mutableListOf<String>()
        var retries = 0
        val run: suspend (String) -> String? = { cmd -> if (cmd == InputSwitch.DUMP) dump(true, lost) else { sent += cmd; "" } }
        assertEquals(false, InputSwitch.switchAndConfirm(run, "cmd hdmi_control deviceselect 8", now = { "2026-12-13 21:49:21" }, wait = {}, onRetry = { retries++ }))
        assertEquals(2, sent.size)
        assertEquals(1, retries)
    }

    @Test fun garbageMeansNothingToDo() = assertEquals(null, InputSwitch.next(InputSwitch.parse("nope")))

    @Test fun switchInputIsAButtonChoiceThatSurvivesSaving() {
        val m = KeyMap.decode(KeyMap.encode(KeyMap.defaults + (RemoteKey.XIAOMI to KeyTarget.SwitchInput)))
        assertEquals(KeyTarget.SwitchInput, m[RemoteKey.XIAOMI])
    }
}
