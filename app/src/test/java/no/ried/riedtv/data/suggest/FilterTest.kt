package no.ried.riedtv.data.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Movie Roulette's filter panel: genres, how recent, score ranges. */
class FilterTest {
    private val today = LocalDate.of(2026, 11, 22)
    private fun f(id: String, genre: String? = "Horror", date: String = "2026-06-01", imdb: Float? = 7f, rt: Int? = 85, aud: Int? = 80) =
        Film(id, id, date.take(4).toInt(), "", null, imdb, rt, aud, date, genre = genre)
    private fun ids(x: FilmFilter, films: List<Film>) = x.pool(films, emptySet(), today).map { it.imdbId }.toSet()

    @Test fun defaultIsTheOriginalBar() {
        val films = listOf(f("ok"), f("lowImdb", imdb = 6.2f), f("lowRt", rt = 65), f("lowAud", aud = 60), f("comedy", genre = "Comedy")) +
            (1..9).map { f("x$it") } // plenty pass → no relaxing to IMDb 6.0
        assertEquals(setOf("ok") + (1..9).map { "x$it" }, ids(FilmFilter(), films))
    }
    @Test fun defaultGenresAreHorrorAndThriller() = assertEquals(setOf(Genre.HORROR, Genre.THRILLER), FilmFilter().genres)
    @Test fun everyGenreCanBeChosen() {
        val films = listOf(f("c", "Comedy, Romance"), f("s", "Sci-Fi"), f("h", "Horror"))
        assertEquals(setOf("c", "s"), ids(FilmFilter(genres = setOf(Genre.COMEDY, Genre.SCIFI)), films))
    }
    @Test fun noCriticsScoreYetPassesWhenImdbIsHigh() {
        val films = listOf(f("newGood", rt = null, imdb = 7.2f), f("newMeh", rt = null, imdb = 6.8f), f("rated", rt = 85, imdb = 6.8f)) +
            (1..9).map { f("x$it") }
        val got = ids(FilmFilter(), films) // default: no critics score passes from IMDb 7.0
        assertTrue("newGood" in got); assertTrue("newMeh" !in got); assertTrue("rated" in got)
        assertTrue("newGood" !in ids(FilmFilter(noCriticsImdb = 7.5f), films))
        assertTrue("newGood" !in ids(FilmFilter(noCriticsImdb = NEVER), films)) // "never": only films with a score
    }
    @Test fun noCriticsSettingDefaultsToSevenForOldSavedFilters() =
        assertEquals(7f, FilmFilter.decode("""{"genres":["HORROR"]}""").noCriticsImdb)
    @Test fun musicIsNotMusical() {
        val films = listOf(f("music", "Documentary, Music"), f("musical", "Comedy, Musical"))
        assertEquals(setOf("music"), ids(FilmFilter(genres = setOf(Genre.MUSIC)), films))
    }
    @Test fun horrorOnly() {
        val films = listOf(f("h", "Horror"), f("t", "Thriller"), f("ht", "Horror, Thriller"))
        assertEquals(setOf("h", "ht"), ids(FilmFilter(genres = setOf(Genre.HORROR)), films))
    }
    @Test fun releasedBetweenTwoYears() {
        // Calendar years, kept relative to this year (2026): fromYear = 2026 − oldestAgo, toYear = 2026 − newestAgo.
        val films = listOf(f("new", date = "2026-03-01"), f("old", date = "2024-03-01"), f("y2016", date = "2016-07-01"), f("ancient", date = "1985-03-01"))
        assertEquals(setOf("new"), ids(FilmFilter(oldestAgo = 0, newestAgo = 0), films))
        assertEquals(setOf("new", "old"), ids(FilmFilter(oldestAgo = 10, newestAgo = 0).copy(oldestAgo = 2), films))
        assertEquals(setOf("old", "y2016"), ids(FilmFilter(oldestAgo = 10, newestAgo = 1), films)) // 2016 – 2025
        assertEquals(setOf("new", "old", "y2016", "ancient"), ids(FilmFilter(oldestAgo = MAX_AGO, newestAgo = 0), films))
        assertEquals(2016 to 2025, FilmFilter(oldestAgo = 10, newestAgo = 1).yearRange(today))
    }
    @Test fun defaultIsTheLastFiveYears() = assertEquals(2021 to 2026, FilmFilter().yearRange(today))
    @Test fun scoreRangesHaveAMinimumAndAMaximum() {
        val films = listOf(f("mid", imdb = 7f, rt = 80, aud = 75), f("top", imdb = 8.6f, rt = 98, aud = 95), f("low", imdb = 6.6f, rt = 72, aud = 71))
        // Not the obvious crowd-pleasers: IMDb 6.5–7.5, critics up to 90, audience 70–80.
        val x = FilmFilter(minImdb = 6.5f, maxImdb = 7.5f, minTomato = 0, maxTomato = 90, minAudience = 70, maxAudience = 80)
        assertEquals(setOf("mid", "low"), ids(x, films))
        assertEquals(setOf("top"), ids(FilmFilter(minImdb = 8f, minTomato = 95, minAudience = 90), films))
    }
    @Test fun anyAcceptsUnknownScores() {
        val films = listOf(f("unknown", imdb = null, rt = null, aud = null))
        assertEquals(setOf("unknown"), ids(FilmFilter(minImdb = 0f, minTomato = 0, minAudience = 0), films))
    }
    @Test fun unknownGenrePasses() {
        // TMDB already picked it by genre; OMDb just had no genre text.
        assertEquals(setOf("x"), ids(FilmFilter(genres = setOf(Genre.WESTERN)), listOf(f("x", genre = null))))
    }
    @Test fun queryKeyChangesOnlyWithWhatTmdbIsAskedFor() {
        val a = FilmFilter()
        assertEquals(a.queryKey, a.copy(minImdb = 8f, prefer = Prefer.OLDEST).queryKey) // scores: no new lookup needed
        assertNotEquals(a.queryKey, a.copy(genres = setOf(Genre.COMEDY)).queryKey)
        assertNotEquals(a.queryKey, a.copy(oldestAgo = 10).queryKey)
        assertNotEquals(a.queryKey, a.copy(newestAgo = 2).queryKey)
    }
    @Test fun roundTripsThroughText() {
        val x = FilmFilter(genres = setOf(Genre.THRILLER, Genre.DRAMA), oldestAgo = 30, newestAgo = 3, minImdb = 7f, maxImdb = 8.5f, minTomato = 80, maxTomato = 95,
            minAudience = 0, maxAudience = 90, prefer = Prefer.TOP)
        assertEquals(x, FilmFilter.decode(x.encode()))
        assertEquals(FilmFilter(), FilmFilter.decode(null))
        assertEquals(FilmFilter(), FilmFilter.decode("garbage"))
    }
    @Test fun oldSavedFiltersStillLoad() {
        // Saved before the maximums existed.
        val old = """{"genres":["HORROR"],"years":2,"minImdb":7.0,"minTomato":80,"minAudience":70,"prefer":"TOP"}"""
        val x = FilmFilter.decode(old)
        assertEquals(setOf(Genre.HORROR), x.genres); assertEquals(10f, x.maxImdb); assertEquals(100, x.maxTomato)
    }
    @Test fun tmdbGenreIdsForTheQuery() {
        assertEquals(setOf(27, 53), FilmFilter().genres.map { it.tmdbId }.toSet())
        assertTrue(Genre.entries.size >= 18)
    }
}
