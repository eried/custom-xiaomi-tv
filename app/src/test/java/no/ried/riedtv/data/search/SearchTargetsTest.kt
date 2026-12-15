package no.ried.riedtv.data.search

import no.ried.riedtv.data.stremio.ContinueItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTargetsTest {
    private val lib = listOf(
        ContinueItem("tt2788316", "series", "Shōgun", "S1 · E6", null, null, 0.5f, "stremio:///detail/series/tt2788316/x"),
        ContinueItem("tt1", "movie", "Dune: Part Two", "", null, null, 0.5f, "stremio:///detail/movie/tt1/tt1"),
    )

    @Test fun libraryMatchesFirst() {
        val r = searchTargets("shogun", lib)
        assertEquals("Shōgun", r.first().title)
        assertEquals("stremio:///detail/series/tt2788316/x", r.first().intent.data)
    }
    @Test fun appSearchesAlwaysPresentInOrder() =
        // No Netflix: it ignores search links (tested on the box: it only shows its home screen).
        assertEquals(listOf("YouTube", "Stremio", "NRK TV"), searchTargets("zzz", lib).map { it.subtitle.removePrefix("Search in ") })
    @Test fun youtubeIntent() = assertEquals(
        // YouTube for TV has no SEARCH filter (that just opened the app); the results URL lands on its search page.
        IntentSpec("android.intent.action.VIEW", "https://www.youtube.com/results?search_query=stranger%20things", "com.google.android.youtube.tv"),
        searchTargets("stranger things", emptyList()).first { it.subtitle.endsWith("YouTube") }.intent)
    // Stremio takes "+" literally (its search history showed "stranger+things"): spaces must be %20.
    @Test fun stremioIntent() = assertEquals("stremio:///search?search=stranger%20things",
        searchTargets("stranger things", emptyList()).first { it.subtitle.endsWith("Stremio") }.intent.data)
    @Test fun nrkIntent() = assertEquals("https://tv.nrk.no/sok?q=stranger%20things",
        searchTargets("stranger things", emptyList()).first { it.subtitle.endsWith("NRK TV") }.intent.data)
    @Test fun blankQueryGivesNothing() = assertEquals(0, searchTargets("  ", lib).size)
}
