package no.ried.riedtv.ui.home

import no.ried.riedtv.ui.home.NavBuffer.Dir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Home D-pad: a ray from the button's centre, widened step by step into a cone; the first, nearest hit wins. */
class ConeSearchTest {
    private fun r(l: Int, t: Int, w: Int, h: Int) = NavRect(l.toFloat(), t.toFloat(), (l + w).toFloat(), (t + h).toFloat())

    @Test fun straightLineHitsTheNearestInLine() {
        val from = r(100, 100, 100, 50)
        val c = listOf("far" to r(100, 500, 100, 50), "near" to r(120, 300, 100, 50))
        assertEquals("near", coneSearch(from, Dir.Down, c))
    }
    @Test fun inLineBeatsCloserButOffToTheSide() {
        val from = r(100, 100, 100, 50) // centre x = 150
        val c = listOf("inLine" to r(100, 600, 100, 50), "aside" to r(400, 200, 100, 50))
        assertEquals("inLine", coneSearch(from, Dir.Down, c))
    }
    @Test fun straightRaysFromTheEdgesTooNearestWins() {
        // "More…" Down: an app right under its edge beats one far away on the centre line.
        val from = r(100, 100, 200, 50) // spans x 100..300
        val c = listOf("centreFar" to r(180, 700, 40, 50), "edgeNear" to r(280, 200, 120, 50))
        assertEquals("edgeNear", coneSearch(from, Dir.Down, c))
    }
    @Test fun straightRaysBeatTheAngle() {
        // Something straight ahead (under the edge) wins over something nearer but only reachable at an angle.
        val from = r(100, 100, 200, 50)
        val c = listOf("straight" to r(290, 500, 100, 50), "angled" to r(320, 160, 100, 50))
        assertEquals("straight", coneSearch(from, Dir.Down, c))
    }
    @Test fun onlyAFreshRightPressAtTheEdgeOpensSettings() {
        assertEquals(true, edgeOpensSettings(Dir.Right, repeatCount = 0))
        assertEquals(false, edgeOpensSettings(Dir.Right, repeatCount = 3)) // held: stop at the last app
        assertEquals(false, edgeOpensSettings(Dir.Left, repeatCount = 0))
        assertEquals(false, edgeOpensSettings(Dir.Down, repeatCount = 0))
        assertEquals(true, edgeOpensQuick(Dir.Left, repeatCount = 0))
        assertEquals(false, edgeOpensQuick(Dir.Left, repeatCount = 2)) // held: stop at the first app
        assertEquals(false, edgeOpensQuick(Dir.Right, repeatCount = 0))
        assertEquals(true, edgeShowsBadges(Dir.Down)) // past the bottom or the top: show which remote button opens what
        assertEquals(true, edgeShowsBadges(Dir.Up))
        assertEquals(false, edgeShowsBadges(Dir.Left))
    }
    @Test fun widensWhenNothingIsInLine() {
        val from = r(100, 100, 100, 50)
        val c = listOf("aside" to r(400, 400, 100, 50))
        assertEquals("aside", coneSearch(from, Dir.Down, c))
    }
    @Test fun ofTwoInTheSameConeTheNearestWins() {
        val from = r(0, 0, 100, 100) // centre (50, 50), going Right; nothing on the line itself
        val c = listOf("upper" to r(600, -300, 80, 80), "lower" to r(300, 200, 80, 80))
        assertEquals("lower", coneSearch(from, Dir.Right, c))
    }
    @Test fun ignoresWhatIsNotBeyondThisElement() {
        val from = r(100, 100, 300, 60)
        // Overlaps the element's own column/row or lies behind: not "up".
        val c = listOf("behind" to r(100, 300, 100, 50), "sameRow" to r(450, 100, 100, 60))
        assertNull(coneSearch(from, Dir.Up, c))
    }
    @Test fun farOffToTheSideIsNothing() {
        // The cog at the top right, Right: the "+" far below-right is not "right" → quick settings instead.
        val cog = r(1630, 40, 64, 64)
        val plus = r(1760, 880, 96, 147)
        assertNull(coneSearch(cog, Dir.Right, listOf("plus" to plus)))
    }
    @Test fun firstUpNextCardLeftGoesToEpisodes() {
        val card = r(1296, 300, 560, 131)
        val c = listOf("search" to r(380, 40, 64, 64), "resume" to r(64, 560, 210, 68), "episodes" to r(290, 560, 190, 68))
        assertEquals("episodes", coneSearch(card, Dir.Left, c))
    }
}
