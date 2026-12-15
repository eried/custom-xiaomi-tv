package no.ried.riedtv.data.apps

import org.junit.Assert.assertEquals
import org.junit.Test

/** Editing pins keeps pins of apps that aren't installed (yet): installing them later brings them back. */
class PinEditTest {
    private val raw = listOf("a", "netflix", "b", "c") // netflix not installed
    private val visible = listOf("a", "b", "c")
    @Test fun pinKeepsHiddenPins() = assertEquals(listOf("a", "netflix", "b", "c", "d"), pinAdd(raw, "d"))
    @Test fun pinTwiceIsOnce() = assertEquals(raw, pinAdd(raw, "b"))
    @Test fun unpinKeepsHiddenPins() = assertEquals(listOf("a", "netflix", "c"), pinRemove(raw, "b"))
    @Test fun moveSwapsWithTheVisibleNeighbour() {
        assertEquals(listOf("b", "netflix", "a", "c"), pinMove(raw, visible, "b", -1))
        assertEquals(listOf("a", "netflix", "c", "b"), pinMove(raw, visible, "b", +1))
    }
    @Test fun moveOffTheEndChangesNothing() = assertEquals(raw, pinMove(raw, visible, "c", +1))
}
