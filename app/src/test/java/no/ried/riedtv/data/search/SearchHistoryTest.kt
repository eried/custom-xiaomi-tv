package no.ried.riedtv.data.search

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryTest {
    @Test fun newestFirst() = assertEquals(listOf("gta 6", "dune"), addToHistory(listOf("dune"), "gta 6"))
    @Test fun repeatMovesToFrontWithoutDuplicate() =
        assertEquals(listOf("Dune", "gta 6"), addToHistory(listOf("gta 6", "dune"), "Dune"))
    @Test fun trimsAndIgnoresBlank() {
        assertEquals(listOf("dune"), addToHistory(listOf("dune"), "   "))
        assertEquals(listOf("lost", "dune"), addToHistory(listOf("dune"), "  lost "))
    }
    @Test fun keepsAtMostMax() = assertEquals(listOf("e", "d", "c"), addToHistory(listOf("d", "c", "b", "a"), "e", max = 3))
    @Test fun roundTripsThroughStorage() {
        val l = listOf("stranger things", "a, b")
        assertEquals(l, decodeHistory(encodeHistory(l)))
        assertEquals(emptyList<String>(), decodeHistory(null))
    }
}
