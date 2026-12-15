package no.ried.riedtv.data.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PoolTest {
    private fun f(id: String, imdb: Float? = 7f, tomato: Int? = 85, audience: Int? = null) =
        Film(id, "T$id", 2026, "brief", null, imdb, tomato, audience, "2026-05-01")

    @Test fun thresholds() {
        val films = listOf(f("ok"), f("lowImdb", imdb = 6.4f), f("noTomato", tomato = null), f("lowTomato", tomato = 69),
            f("lowAudience", audience = 65), f("audienceUnknown", audience = null), f("noImdb", imdb = null))
        assertEquals(listOf("ok", "audienceUnknown"), eligible(films, emptySet()).map { it.imdbId })
    }
    @Test fun excludesWatched() = assertEquals(listOf("b"), eligible(listOf(f("a"), f("b")), setOf("a")).map { it.imdbId })
    @Test fun relaxesImdbWhenFew() {
        val films = listOf(f("a", imdb = 6.2f)) + (1..3).map { f("g$it") }
        assertTrue("a" in pickPool(films, emptySet()).map { it.imdbId }) // < 9 at 6.5 → 6.0 allowed
        val many = listOf(f("a", imdb = 6.2f)) + (1..9).map { f("g$it") }
        assertFalse("a" in pickPool(many, emptySet()).map { it.imdbId }) // 9 already pass at 6.5
    }
    @Test fun rankUsesAudienceElseCritics() = assertEquals(listOf("c95", "a90", "a80"),
        rank(listOf(f("a80", audience = 80, tomato = 99), f("c95", tomato = 95), f("a90", audience = 90))).map { it.imdbId })
    @Test fun rankTieBreaksOnImdb() = assertEquals(listOf("hi", "lo"),
        rank(listOf(f("lo", imdb = 6.6f, tomato = 90), f("hi", imdb = 7.9f, tomato = 90))).map { it.imdbId })

    @Test fun dealsThreeUnshownDistinct() {
        val pool = (1..12).map { f("f$it") }
        val (picks, shown) = deal(pool, setOf("f1", "f2"), random = Random(1))
        assertEquals(3, picks.map { it.imdbId }.distinct().size)
        assertTrue(picks.none { it.imdbId in setOf("f1", "f2") })
        assertEquals(setOf("f1", "f2") + picks.map { it.imdbId }, shown)
    }
    @Test fun neverRepeatsUntilExhausted() {
        val pool = (1..9).map { f("f$it") }
        var shown = emptySet<String>(); val seen = mutableListOf<String>()
        repeat(3) { val (p, s) = deal(pool, shown, random = Random(it)); seen += p.map { x -> x.imdbId }; shown = s }
        assertEquals(9, seen.distinct().size)
        val (again, reset) = deal(pool, shown, random = Random(9)) // exhausted → starts over
        assertEquals(3, again.size); assertEquals(again.map { it.imdbId }.toSet(), reset)
    }
    @Test fun smallPoolDealsWhatExists() = assertEquals(2, deal(listOf(f("a"), f("b")), emptySet(), random = Random(0)).first.size)
    @Test fun emptyPoolDealsNothing() = assertEquals(0, deal(emptyList(), emptySet(), random = Random(0)).first.size)
    @Test fun dealsFromTheTop() {
        val pool = rank((1..30).map { f("f$it", tomato = 70 + it) }) // best first
        val (picks, _) = deal(pool, emptySet(), random = Random(3))
        val top = pool.take(10).map { it.imdbId } // top ⌈max(9, 30/3)⌉ = 10
        assertTrue(picks.all { it.imdbId in top })
    }

    @Test fun budgetStopsAt950AndResetsNextDay() {
        var b = Budget("2026-11-21", 949)
        assertTrue(b.canCall("2026-11-21")); b = b.spend("2026-11-21")
        assertFalse(b.canCall("2026-11-21"))
        assertTrue(b.canCall("2026-11-22"))
        assertEquals(Budget("2026-11-22", 1), b.spend("2026-11-22"))
    }
}
