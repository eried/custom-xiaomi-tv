package no.ried.riedtv.data.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SourcesTest {
    private val discover = """{"page":1,"results":[
        {"id":1078605,"title":"Weapons","release_date":"2025-08-06","overview":"When all but one child vanish…","poster_path":"/w.jpg","vote_average":7.4,"vote_count":900,"genre_ids":[27,9648]},
        {"id":2,"title":"No Poster","release_date":"","overview":"","poster_path":null,"genre_ids":[53]}],"total_pages":3}"""

    @Test fun discoverParsesCandidates() {
        val c = parseDiscover(discover)
        assertEquals(2, c.size)
        assertEquals(Candidate(1078605, "Weapons", 2025, "2025-08-06", "When all but one child vanish…", "https://image.tmdb.org/t/p/w342/w.jpg"), c[0])
        assertNull(c[1].posterUrl); assertNull(c[1].year)
    }
    @Test fun discoverGarbageIsEmpty() = assertEquals(emptyList<Candidate>(), parseDiscover("<html>"))
    @Test fun discoverUrlHasTheFilters() {
        val u = discoverUrl("KEY", LocalDate.of(2025, 11, 21), LocalDate.of(2026, 11, 21), 2)
        // Window on the ORIGINAL release (re-releases on 4K/digital made Fight Club "recent"); a digital/physical
        // release must exist by today.
        listOf("api_key=KEY", "with_genres=27%7C53", "with_release_type=4%7C5", "primary_release_date.gte=2025-11-21",
            "release_date.lte=2026-11-21", "sort_by=popularity.desc", "include_adult=false", "page=2").forEach {
            assert(u.contains(it)) { "$it missing in $u" }
        }
        assert(!u.contains("&release_date.gte")) { "re-release window still in $u" }
    }
    @Test fun discoverUrlAsksForTheChosenGenres() {
        val u = discoverUrl("KEY", LocalDate.of(2016, 1, 1), LocalDate.of(2026, 11, 21), 1, genres = setOf(35, 878))
        assert(u.contains("with_genres=35%7C878") || u.contains("with_genres=878%7C35")) { u }
        // Every genre chosen: no genre limit at all.
        val all = discoverUrl("KEY", LocalDate.of(2016, 1, 1), LocalDate.of(2026, 11, 21), 1, genres = Genre.entries.map { it.tmdbId }.toSet())
        assert(!all.contains("with_genres")) { all }
    }
    @Test fun imdbIdFromExternalIds() {
        assertEquals("tt26581740", parseImdbId("""{"id":1078605,"imdb_id":"tt26581740"}"""))
        assertNull(parseImdbId("""{"id":1,"imdb_id":""}""")); assertNull(parseImdbId("""{"id":1,"imdb_id":null}"""))
    }
    @Test fun omdbScores() = assertEquals(Scores(7.5f, 94, "A town's children vanish.", "https://m.media-amazon.com/x.jpg"), parseOmdb(
        """{"Title":"Weapons","Year":"2025","Plot":"A town's children vanish.","Poster":"https://m.media-amazon.com/x.jpg","imdbRating":"7.5",
        "Ratings":[{"Source":"Internet Movie Database","Value":"7.5/10"},{"Source":"Rotten Tomatoes","Value":"94%"},{"Source":"Metacritic","Value":"81/100"}],"Response":"True"}"""))
    @Test fun omdbMissingValues() = assertEquals(Scores(null, null, null, null),
        parseOmdb("""{"Title":"X","Plot":"N/A","Poster":"N/A","imdbRating":"N/A","Ratings":[],"Response":"True"}"""))
    @Test fun omdbNotFound() = assertNull(parseOmdb("""{"Response":"False","Error":"Incorrect IMDb ID."}"""))

    // Trimmed from the real rottentomatoes.com pages (2026-11-21).
    private val rtSearch = """<search-page-media-row skeleton="panel" cast="Josh Brolin" data-qa="data-row" end-year="" release-year="2025" start-year="" tomatometer-score="93">
        <a href="https://www.rottentomatoes.com/m/weapons" class="unset" data-qa="thumbnail-link" slot="thumbnail"></a>
        <a href="https://www.rottentomatoes.com/m/weapons" class="unset" data-qa="info-name" slot="title"> Weapons </a></search-page-media-row>
        <search-page-media-row skeleton="panel" release-year="2007" tomatometer-score="0">
        <a href="https://www.rottentomatoes.com/m/1206853-weapons" class="unset" data-qa="info-name" slot="title"> Weapons </a></search-page-media-row>
        <search-page-media-row skeleton="panel" release-year="1974">
        <a href="https://www.rottentomatoes.com/m/deadly-weapons" class="unset" data-qa="info-name" slot="title"> Deadly Weapons </a></search-page-media-row>"""
    @Test fun rtRowByTitleAndYear() {
        assertEquals("https://www.rottentomatoes.com/m/weapons", parseRtMovieUrl(rtSearch, "Weapons", 2025))
        assertEquals("https://www.rottentomatoes.com/m/1206853-weapons", parseRtMovieUrl(rtSearch, "weapons", 2008)) // ±1 year
        assertNull(parseRtMovieUrl(rtSearch, "Weapons", 2019))
        assertNull(parseRtMovieUrl("<html>nothing</html>", "Weapons", 2025))
    }
    @Test fun rtAudienceScore() {
        assertEquals(85, parseAudienceScore("""…"audienceScore":{"averageRating":"4.2","bandedRatingCount":"10,000+ Verified Ratings","certified":true,"scorePercent":"85%","sentiment":"POSITIVE","title":"Popcornmeter"}…"""))
        assertNull(parseAudienceScore("""…"audienceScore":{"certified":false,"scorePercent":"","sentiment":""}…"""))
        assertNull(parseAudienceScore("<html>"))
    }
    @Test fun rtSearchUrlEncodes() = assertEquals("https://www.rottentomatoes.com/search?search=Bring%20Her%20Back", rtSearchUrl("Bring Her Back"))
}
