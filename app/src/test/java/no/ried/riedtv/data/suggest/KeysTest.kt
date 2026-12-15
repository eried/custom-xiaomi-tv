package no.ried.riedtv.data.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class KeysTest {
    @Test fun readsBothKeys() = assertEquals("ab12cd34" to "0123456789abcdef0123456789abcdef",
        parseKeyForm("omdb=ab12cd34&tmdb=0123456789abcdef0123456789abcdef"))
    @Test fun blankMeansKeep() = assertEquals("ab12cd34" to null, parseKeyForm("omdb=ab12cd34&tmdb="))
    @Test fun trimsPastedSpaces() = assertEquals("ab12" to null, parseKeyForm("omdb=%20ab12%20"))
    @Test fun plusIsASpaceToo() = assertEquals("ab12" to null, parseKeyForm("omdb=+ab12+"))
    @Test fun rejectsOddCharacters() = assertEquals(null to null, parseKeyForm("omdb=%3Cscript%3E&tmdb=a%27b"))
    @Test fun rejectsHugeBody() = assertEquals(null to null, parseKeyForm("omdb=" + "a".repeat(10_000)))
    @Test fun pageHasSignUpLinksAndPostsToToken() {
        val page = keysPage("t0k", omdbSet = false, tmdbSet = true)
        assertTrue(page.contains("https://www.omdbapi.com/apikey.aspx"))
        assertTrue(page.contains("https://www.themoviedb.org/signup"))
        assertTrue(page.contains("action=\"/t0k\""))
    }
    @Test fun omdbDailyLimitIsNotAWrongKey() {
        // OMDb answers its daily limit with HTTP 401 too: that must not look like a rejected key.
        assertTrue(omdbLimitReached(401, """{"Response":"False","Error":"Request limit reached!"}"""))
        assertFalse(omdbLimitReached(401, """{"Response":"False","Error":"Invalid API key!"}"""))
        assertFalse(omdbLimitReached(200, """{"Response":"True"}"""))
        assertFalse(omdbLimitReached(401, null))
    }
}
