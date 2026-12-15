package no.ried.riedtv.ui.home

import androidx.compose.ui.focus.FocusRequester
import org.junit.Assert.assertEquals
import org.junit.Test

/** When the focused element leaves the screen (Resume fading out), the D-pad still searches from where it was. */
class FocusMemoryTest {
    @Test fun keepsWhereTheFocusedElementWasAfterItLeaves() {
        val m = FocusMemory()
        val r = FocusRequester(); val rect = NavRect(10f, 20f, 110f, 80f)
        m.bounds[r] = rect
        m.last = r
        m.bounds.remove(r) // disposed
        assertEquals(rect, m.lastRect)
    }
    @Test fun followsTheFocusedElementWhenItMoves() {
        val m = FocusMemory()
        val r = FocusRequester()
        m.last = r
        m.placed(r, NavRect(0f, 0f, 5f, 5f))
        assertEquals(NavRect(0f, 0f, 5f, 5f), m.lastRect)
    }
}
