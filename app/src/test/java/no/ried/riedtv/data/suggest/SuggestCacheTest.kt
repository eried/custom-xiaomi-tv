package no.ried.riedtv.data.suggest

import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestCacheTest {
    private val film = Film("tt1", "Weapons", 2025, "Kids vanish.", "https://p/1.jpg", 7.5f, 94, 85, "2025-08-06", genre = "Horror", cast = "Josh Brolin")
    private val state = SuggestCache(
        films = mapOf("tt1" to CachedFilm(film, omdbDay = 20410, audienceDay = 20411)),
        imdbOf = mapOf(1078605 to "tt1", 7 to ""),
        window = listOf("tt1"),
        shown = setOf("tt1"),
        deal = listOf("tt1"),
        budget = Budget("2026-11-21", 12),
        lastRebuild = "2026-11-21",
        keysTag = "ab",
    )
    @Test fun roundTrips() = assertEquals(state, SuggestCache.decode(state.encode()))
    @Test fun corruptIsEmpty() = assertEquals(SuggestCache(), SuggestCache.decode("{oops"))
    @Test fun nullIsEmpty() = assertEquals(SuggestCache(), SuggestCache.decode(null))
    @Test fun omdbIsStaleAfter7Days() {
        val c = CachedFilm(film, omdbDay = 100, audienceDay = 100)
        assertEquals(false, c.omdbStale(today = 107)); assertEquals(true, c.omdbStale(today = 108))
    }
}

class RebuildMergeTest {
    private val film = Film("tt2", "X", 2026, "", null, 7f, 80, null, "2026-01-01")
    @Test fun keepsSpinsMadeDuringTheRebuild() {
        val fresh = SuggestCache(shown = setOf("a", "b", "c"), deal = listOf("a", "b", "c"), budget = Budget("d", 3))
        val merged = mergeRebuild(fresh, films = mapOf("tt2" to CachedFilm(film, 1)), imdbOf = mapOf(9 to "tt2"), budget = Budget("d", 7))
        assertEquals(setOf("a", "b", "c"), merged.shown)
        assertEquals(listOf("a", "b", "c"), merged.deal)
        assertEquals(Budget("d", 7), merged.budget)
        assertEquals(setOf("tt2"), merged.films.keys)
        assertEquals(mapOf(9 to "tt2"), merged.imdbOf)
    }
    @Test fun keepsFilmsSavedByAnotherLookup() {
        val other = Film("tt1", "Y", 2025, "", null, 7f, 80, null, "2025-01-01")
        val fresh = SuggestCache(films = mapOf("tt1" to CachedFilm(other, 1)), imdbOf = mapOf(8 to "tt1"))
        val merged = mergeRebuild(fresh, films = mapOf("tt2" to CachedFilm(film, 1)), imdbOf = mapOf(9 to "tt2"), budget = Budget("d", 1))
        assertEquals(setOf("tt1", "tt2"), merged.films.keys)
        assertEquals(mapOf(8 to "tt1", 9 to "tt2"), merged.imdbOf)
    }
    @Test fun budgetUsedNeverGoesDown() {
        val fresh = SuggestCache(budget = Budget("d", 9))
        assertEquals(Budget("d", 9), mergeRebuild(fresh, emptyMap(), emptyMap(), Budget("d", 7)).budget)
        assertEquals(Budget("e", 2), mergeRebuild(fresh, emptyMap(), emptyMap(), Budget("e", 2)).budget) // a new day starts over
    }
    @Test fun missingImdbIdsAreForgottenSoTheyAreAskedAgain() =
        assertEquals(mapOf(1 to "tt1"), SuggestCache(imdbOf = mapOf(1 to "tt1", 2 to "")).withoutMissingIds().imdbOf)
    @Test fun omdbMissesAreSkippedForAWeek() {
        val c = SuggestCache(omdbMiss = mapOf("tt9" to 100L))
        assertEquals(true, c.omdbMissed("tt9", today = 107)); assertEquals(false, c.omdbMissed("tt9", today = 108))
        assertEquals(false, c.omdbMissed("tt8", today = 100))
    }
    @Test fun lookupCostForTheSameFiltersCountsOnlyStaleAndMissingFilms() {
        val fresh = CachedFilm(film.copy(genre = "Horror"), omdbDay = 100)
        val old = CachedFilm(film.copy(imdbId = "tt3", genre = "Horror"), omdbDay = 90)
        val c = SuggestCache(films = mapOf("tt2" to fresh, "tt3" to old), window = listOf("tt2", "tt3", "tt4"), windowQuery = "q")
        // tt3 stale, tt4 not looked up yet, and the list can hold ~900: 897 more may be new.
        assertEquals(1 + 1 + 897, c.lookupCost("q", today = 100))
    }
    @Test fun lookupCostForNewFiltersIsAFullList() = assertEquals(LOOKUP_FILMS, SuggestCache(windowQuery = "q").lookupCost("other", today = 1))
    @Test fun rejectedKeysAreNotRetried() {
        assertEquals(true, SuggestCache(rejectedTag = "ab").rejected("ab"))
        assertEquals(false, SuggestCache(rejectedTag = "ab").rejected("cd")) // keys changed → try again
    }
}
