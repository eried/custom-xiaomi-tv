package no.ried.riedtv.data.apps

import no.ried.riedtv.data.keys.KeyMap
import no.ried.riedtv.data.keys.KeyTarget
import no.ried.riedtv.data.keys.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The quick panel's running apps, "Close app", and the remote-key badges on the app tiles. */
class TaskManagerTest {
    // Real `ps -A -o RSS,NAME` lines from the box.
    private val ps = """
   RSS NAME
173404 com.google.android.youtube.tv
106240 no.nrk.tv
 91196 com.stremio.one
 35492 com.stremio.one:stremio_server_process
 61812 com.google.android.youtube.tv.recommendations
169200 no.ried.riedtv
  4120 /system/bin/surfaceflinger
"""
    private val apps = setOf("com.google.android.youtube.tv", "no.nrk.tv", "com.stremio.one", "com.netflix.ninja")

    @Test fun runningAppsAreLaunchableOnesWithTheirProcessesAddedUpBiggestFirst() = assertEquals(
        listOf(RunningApp("com.google.android.youtube.tv", 173404), RunningApp("com.stremio.one", 126688), RunningApp("no.nrk.tv", 106240)),
        TaskManager.parse(ps, apps, self = "no.ried.riedtv"),
    )

    @Test fun riedtvItselfIsNeverListed() =
        assertEquals(emptyList<RunningApp>(), TaskManager.parse(ps, setOf("no.ried.riedtv"), self = "no.ried.riedtv"))

    @Test fun closeStopsTheAppAndAsksWhetherItIsGone() =
        assertEquals("am force-stop no.nrk.tv; pidof no.nrk.tv", TaskManager.closeCommand("no.nrk.tv"))

    @Test fun aNameThatIsNotAPackageRunsNothing() = assertNull(TaskManager.closeCommand("x; reboot"))

    @Test fun closedWhenNoProcessIsLeft() {
        assertEquals(true, TaskManager.closed(""))
        assertEquals(false, TaskManager.closed("15495\n"))
    }

    @Test fun afterClosingFocusGoesToThePreviousAppThenTheNextThenNowhere() {
        assertEquals("a", TaskManager.focusAfterClose(listOf("a", "b", "c"), "b"))
        assertEquals("b", TaskManager.focusAfterClose(listOf("a", "b", "c"), "c"))
        assertEquals("b", TaskManager.focusAfterClose(listOf("a", "b", "c"), "a"))
        assertNull(TaskManager.focusAfterClose(listOf("a"), "a"))
    }

    @Test fun badgesNameTheRemoteKeyThatOpensEachApp() {
        val m = KeyMap.defaults + (RemoteKey.XIAOMI to KeyTarget.SwitchInput)
        assertEquals(mapOf("com.netflix.ninja" to "Netflix", "com.stremio.one" to "Prime Video", "com.google.android.youtube.tv" to "YouTube"), KeyMap.badges(m))
    }
}
