package no.ried.riedtv.data.stremio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryMapperTest {
    private val sample = javaClass.classLoader!!.getResource("stremio_library_sample.json")!!.readText()
    private val items = mapLibrary(sample)

    @Test fun keepsInProgressOnly() {
        val titles = items.map { it.title }
        listOf("Finished Movie", "Removed Show", "Temp Item", "Never Started").forEach { assertTrue("$it should be excluded", it !in titles) }
    }
    @Test fun sortsByLastWatchedDesc() = assertEquals(listOf("Stranger Things", "Shōgun", "Dune: Part Two", "Old A"), items.map { it.title })
    @Test fun maxFourItems() = assertEquals(4, items.size)
    @Test fun seriesSubtitle() = assertEquals("S1 · E6 · 30 min left", items.first { it.title == "Shōgun" }.subtitle)
    @Test fun movieSubtitle() = assertEquals("1 h 12 min left", items.first { it.title == "Dune: Part Two" }.subtitle)
    @Test fun progressFraction() = assertEquals(5040f / 9360f, items.first { it.title == "Dune: Part Two" }.progress, 0.001f)
    @Test fun deepLinkFormat() {
        assertEquals("stremio:///detail/series/tt2788316/tt2788316%3A1%3A6", items.first { it.title == "Shōgun" }.deepLink)
        assertEquals("stremio:///detail/movie/tt15239678/tt15239678", items.first { it.title == "Dune: Part Two" }.deepLink)
    }
    @Test fun backdropFromImdbId() = assertEquals(
        "https://images.metahub.space/background/medium/tt2788316/img", items.first { it.title == "Shōgun" }.backdropUrl)
    @Test fun emptyOnBadJson() { assertEquals(emptyList<ContinueItem>(), mapLibrary("nope")); assertEquals(emptyList<ContinueItem>(), mapLibrary("""{"result":null}""")) }
}

class LibraryMapperVideoIdTest {
    @Test fun seasonEpisodeFromVideoIdWhenStateLacksThem() {
        val json = """{"result":[{"_id":"tt0121955","name":"South Park","type":"series","removed":false,"temp":false,
            "state":{"lastWatched":"2026-11-20T10:00:00.000Z","timeOffset":300000,"duration":1620000,"video_id":"tt0121955:26:4"}}]}"""
        assertEquals("S26 · E4 · 22 min left", mapLibrary(json).single().subtitle)
    }
}

/** Same rule as Stremio's own Continue Watching: in the library or temporary (watched without adding), part-watched. */
class LibraryMapperContinueRuleTest {
    private fun item(name: String, removed: Boolean, temp: Boolean, type: String = "movie", last: String = "2026-12-01T20:00:00.000Z") =
        """{"_id":"tt$name","name":"$name","type":"$type","removed":$removed,"temp":$temp,
            "state":{"lastWatched":"$last","timeOffset":600000,"duration":6000000}}"""
    private fun map(vararg items: String) = mapLibrary("""{"result":[${items.joinToString(",")}]}""").map { it.title }

    @Test fun somethingWatchedWithoutAddingItToTheLibraryShows() = assertEquals(listOf("New"), map(item("New", removed = true, temp = true)))
    @Test fun removedFromTheLibraryDoesNotShow() = assertEquals(emptyList<String>(), map(item("Gone", removed = true, temp = false)))
    @Test fun typeOtherDoesNotShow() = assertEquals(emptyList<String>(), map(item("Clip", removed = false, temp = false, type = "other")))
    @Test fun newestFirstAcrossLibraryAndTemporary() = assertEquals(listOf("Tonight", "LastWeek"), map(
        item("LastWeek", removed = false, temp = false, last = "2026-12-01T20:00:00.000Z"),
        item("Tonight", removed = true, temp = true, last = "2026-12-08T20:00:00.000Z")))
}
