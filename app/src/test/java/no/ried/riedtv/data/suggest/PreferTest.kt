package no.ried.riedtv.data.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** The filter panel's "Prefer": tilts the random draw towards newer, better rated or older films (it stays random). */
class PreferTest {
    private val today = LocalDate.of(2026, 11, 22)
    // 20 films: n1 newest … n20 oldest (one per ~3 months), scores rising with age so "best" = oldest ones.
    private val pool = (1..20).map { i ->
        val date = today.minusDays(i * 90L)
        Film("n$i", "n$i", date.year, "", null, 6f + i * 0.1f, 70 + i, 70 + i, date.toString())
    }

    private fun counts(prefer: Prefer): Map<String, Int> {
        val c = mutableMapOf<String, Int>()
        repeat(400) { seed ->
            dealPreferring(prefer, pool, emptySet(), today, random = Random(seed)).first.forEach { c[it.imdbId] = (c[it.imdbId] ?: 0) + 1 }
        }
        return c
    }

    @Test fun newestTiltsTowardsNew() { val c = counts(Prefer.NEWEST); assertTrue(c.getOrDefault("n1", 0) > 3 * c.getOrDefault("n20", 0)) }
    @Test fun oldestTiltsTowardsOld() { val c = counts(Prefer.OLDEST); assertTrue(c.getOrDefault("n20", 0) > 3 * c.getOrDefault("n1", 0)) }
    @Test fun bestRatedTiltsTowardsScores() { val c = counts(Prefer.TOP); assertTrue(c.getOrDefault("n20", 0) > 3 * c.getOrDefault("n1", 0)) }
    @Test fun mixGivesEveryoneAChance() { val c = counts(Prefer.MIX); assertEquals(20, c.size); assertTrue(c.values.max() < 3 * c.values.min()) }
    @Test fun stillRandomNotAFixedOrder() {
        val firsts = (0 until 50).map { dealPreferring(Prefer.NEWEST, pool, emptySet(), today, random = Random(it)).first.map { f -> f.imdbId }.toSet() }.toSet()
        assertTrue(firsts.size > 5)
    }
    @Test fun noRepeatsAndOnScreenAvoided() {
        val shown = setOf("n1", "n2", "n3")
        repeat(30) { seed ->
            val (picks, newShown) = dealPreferring(Prefer.TOP, pool, shown, today, random = Random(seed), avoid = setOf("n4"))
            assertEquals(3, picks.size)
            assertTrue(picks.none { it.imdbId in shown || it.imdbId == "n4" })
            assertEquals(shown + picks.map { it.imdbId }, newShown)
        }
    }
    @Test fun startsOverWhenAllShownButNotWithWhatIsOnScreen() {
        val all = pool.map { it.imdbId }.toSet()
        val (picks, _) = dealPreferring(Prefer.MIX, pool, all, today, random = Random(1), avoid = setOf("n1", "n2", "n3"))
        assertEquals(3, picks.size); assertTrue(picks.none { it.imdbId in setOf("n1", "n2", "n3") })
    }
    @Test fun preferIsSavedWithTheFilter() {
        val x = FilmFilter(prefer = Prefer.OLDEST)
        assertEquals(x, FilmFilter.decode(x.encode()))
    }
}
