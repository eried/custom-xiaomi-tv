package no.ried.riedtv.data.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class RecencyTest {
    private val today = LocalDate.of(2026, 11, 21)
    private fun f(id: String, date: String) = Film(id, id, date.take(4).toInt(), "", null, 7f, 90, null, date)

    @Test fun bands() {
        assertEquals(0, band(f("a", "2026-03-01"), today)) // ≤ 1 year
        assertEquals(1, band(f("b", "2025-06-01"), today)) // ≤ 2 years
        assertEquals(2, band(f("c", "2022-01-01"), today)) // ≤ 5 years
    }
    @Test fun newestFirstWhileTheyLast() {
        val pool = (1..4).map { f("new$it", "2026-0$it-01") } + (1..6).map { f("old$it", "2023-0$it-01") }
        val (picks, _) = dealByRecency(pool, emptySet(), today, random = Random(1))
        assertTrue(picks.count { it.imdbId.startsWith("new") } == 3)
    }
    @Test fun olderWhenNewRunOut() {
        val pool = (1..4).map { f("new$it", "2026-0$it-01") } + (1..6).map { f("old$it", "2023-0$it-01") }
        val shown = setOf("new1", "new2", "new3") // one new left: not enough for a deal of three from that band
        val (picks, _) = dealByRecency(pool, shown, today, random = Random(2))
        assertTrue(picks.none { it.imdbId in shown })
        assertEquals(3, picks.size)
        assertTrue("new4" in picks.map { it.imdbId }) // the last new one still comes first
    }
    @Test fun resetsWhenAllShown() {
        val pool = (1..3).map { f("n$it", "2026-0$it-01") }
        val (picks, shown) = dealByRecency(pool, pool.map { it.imdbId }.toSet(), today, random = Random(3))
        assertEquals(3, picks.size); assertEquals(picks.map { it.imdbId }.toSet(), shown)
    }
    @Test fun startingOverNeverRedealsWhatIsOnScreen() {
        val pool = (1..6).map { f("n$it", "2026-0$it-01") }
        val onScreen = setOf("n1", "n2", "n3")
        repeat(20) { seed ->
            val (picks, _) = dealByRecency(pool, pool.map { it.imdbId }.toSet(), today, random = Random(seed), avoid = onScreen)
            assertEquals(setOf("n4", "n5", "n6"), picks.map { it.imdbId }.toSet())
        }
    }
    @Test fun omdbGenreActorsRuntime() {
        val s = parseOmdb("""{"Genre":"Action, Drama, Horror","Actors":"Michael B. Jordan, Hailee Steinfeld, Miles Caton","Runtime":"137 min","imdbRating":"7.5","Ratings":[],"Response":"True"}""")!!
        assertEquals("Action, Drama, Horror", s.genre); assertEquals("Michael B. Jordan, Hailee Steinfeld, Miles Caton", s.actors); assertEquals(137, s.runtime)
    }
    @Test fun oldCacheEntriesWithoutCastAreRefetched() {
        val old = CachedFilm(f("a", "2026-01-01"), omdbDay = 100)
        assertEquals(true, old.omdbStale(today = 100)) // no cast/genre yet: fetch again
        val full = CachedFilm(f("a", "2026-01-01").copy(genre = "Horror", cast = "X"), omdbDay = 100)
        assertEquals(false, full.omdbStale(today = 100))
    }
}

class OmdbCleanupTest {
    private fun f(id: String, genre: String?) = Film(id, id, 2026, "", null, 7f, 90, null, "2026-01-01", genre = genre)
    @Test fun htmlEntitiesDecoded() = assertEquals("Rachel McAdams, Dylan O'Brien & \"Edyll\"",
        parseOmdb("""{"Actors":"Rachel McAdams, Dylan O&apos;Brien &amp; &quot;Edyll&quot;","Response":"True"}""")!!.actors)
    @Test fun mustBeHorrorOrThrillerPerOmdb() = assertEquals(listOf("h", "t", "unknown"),
        eligible(listOf(f("h", "Adventure, Horror"), f("t", "Drama, Mystery, Thriller"), f("marty", "Comedy, Drama, Sport"), f("unknown", null)), emptySet()).map { it.imdbId })
}

class ReplaceOneTest {
    private val today = LocalDate.of(2026, 11, 21)
    private fun f(id: String, date: String = "2026-03-01") = Film(id, id, 2026, "", null, 7f, 90, null, date)
    private val pool = (1..6).map { f("n$it") }
    @Test fun replacesOnlyThatSlot() {
        val deal = listOf("n1", "n2", "n3")
        val (newDeal, shown) = replaceOne(pool, deal, setOf("n1", "n2", "n3"), index = 1, today = today, random = Random(4))
        assertEquals("n1", newDeal[0]); assertEquals("n3", newDeal[2])
        assertTrue(newDeal[1] !in deal)
        assertTrue(newDeal[1] in shown)
    }
    @Test fun neverDuplicatesWhatIsOnScreen() {
        val deal = listOf("n1", "n2", "n3")
        val shown = pool.map { it.imdbId }.toSet() // everything seen: starts over, but not with the two still showing
        val (newDeal, _) = replaceOne(pool, deal, shown, index = 0, today = today, random = Random(5))
        assertTrue(newDeal[0] !in setOf("n2", "n3"))
        assertEquals(3, newDeal.distinct().size)
    }
}
