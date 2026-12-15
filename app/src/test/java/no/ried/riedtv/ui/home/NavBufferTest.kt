package no.ried.riedtv.ui.home

import no.ried.riedtv.ui.home.NavBuffer.Dir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The one-position D-pad buffer: right after a move, the opposite key goes back where you came from. */
class NavBufferTest {
    /** A normal (geometric) move: the key passes through, then focus lands on [to]. */
    private fun NavBuffer<String>.move(d: Dir, to: String) { assertNull(key(d)); focused(to) }
    /** The buffer answers the key itself: focus goes to the returned element. */
    private fun NavBuffer<String>.back(d: Dir): String? = key(d)?.also { focused(it) }

    @Test fun downThenUpReturnsToAurora() {
        val b = NavBuffer<String>(); b.focused("aurora")
        b.move(Dir.Down, "card1")
        assertEquals("aurora", b.back(Dir.Up))
    }
    @Test fun worksForLeftAndRightToo() {
        val b = NavBuffer<String>(); b.focused("card1")
        b.move(Dir.Left, "episodes")
        assertEquals("card1", b.back(Dir.Right))
    }
    @Test fun settingsPaneRemembersRemoteButtons() {
        // All settings → Down → Right → Up → Down goes back to Remote buttons.
        val b = NavBuffer<String>(); b.focused("all")
        b.move(Dir.Down, "background"); b.move(Dir.Right, "remote"); b.move(Dir.Up, "all")
        assertEquals("remote", b.back(Dir.Down))
    }
    @Test fun goingBackAndForthToggles() {
        val b = NavBuffer<String>(); b.focused("resume")
        b.move(Dir.Up, "search")
        assertEquals("resume", b.back(Dir.Down))
        assertEquals("search", b.back(Dir.Up))
    }
    @Test fun sameDirectionAgainIsANormalMove() {
        val b = NavBuffer<String>(); b.focused("a")
        b.move(Dir.Right, "b")
        assertNull(b.key(Dir.Right))
    }
    @Test fun aKeyThatMovedNothingForgetsTheWayBack() {
        val b = NavBuffer<String>(); b.focused("a")
        b.move(Dir.Down, "b")
        assertNull(b.key(Dir.Right)) // edge: focus didn't move (nothing reported)
        assertNull(b.key(Dir.Up))    // so Up is a normal move again, not a return to "a"
    }
    @Test fun focusMovedWithoutAKeyForgets() {
        val b = NavBuffer<String>(); b.focused("a")
        b.move(Dir.Down, "b")
        b.focused("c") // e.g. a dialog closed and focus was put back somewhere
        assertNull(b.key(Dir.Up))
    }
    @Test fun resetForgets() {
        val b = NavBuffer<String>(); b.focused("a")
        b.move(Dir.Down, "b"); b.reset()
        assertNull(b.key(Dir.Up))
    }
}
