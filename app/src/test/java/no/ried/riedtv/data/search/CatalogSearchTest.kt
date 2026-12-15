package no.ried.riedtv.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSearchTest {
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()

    @Test fun cinemetaHitsOpenInStremio() {
        val hits = CatalogSearch.parseCinemeta(res("cinemeta_series_sample.json"), "series")
        assertEquals("South Park", hits.first().title)
        assertEquals("stremio:///detail/series/tt0121955", hits.first().intent.data)
        assertEquals("com.stremio.one", hits.first().intent.pkg)
        assertEquals("https://images.metahub.space/poster/small/tt0121955/img", hits.first().imageUrl)
        assertTrue(hits.first().subtitle.startsWith("Stremio"))
    }
    @Test fun nrkHitsOpenInNrkApp() {
        val hits = CatalogSearch.parseNrk(res("nrk_search_sample.json"))
        assertEquals("Exit", hits.first().title)
        assertEquals("https://tv.nrk.no/serie/exit", hits.first().intent.data)
        assertEquals("no.nrk.tv", hits.first().intent.pkg)
        assertTrue(hits.first().imageUrl!!.startsWith("https://gfx.nrk.no/"))
    }
    @Test fun badJsonGivesNothing() {
        assertEquals(0, CatalogSearch.parseCinemeta("<html>", "movie").size)
        assertEquals(0, CatalogSearch.parseNrk("{}").size)
    }
    @Test fun capsAtTenPerSource() = assertTrue(CatalogSearch.parseNrk(res("nrk_search_sample.json")).size <= 10)
}

class CatalogMergeTest {
    private fun r(t: String) = SearchResult(t, "", IntentSpec("a", null, null))
    @Test fun interleavesSources() = assertEquals(
        listOf("s1", "n1", "s2", "n2", "s3"),
        CatalogSearch.interleave(listOf(r("s1"), r("s2"), r("s3")), listOf(r("n1"), r("n2"))).map { it.title })
}
