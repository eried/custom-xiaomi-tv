package no.ried.riedtv.data.stremio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StremioLinkTest {
    @Test fun parsesCreate() = assertEquals(
        LinkCode("UG6Z", "https://link.stremio.com/UG6Z", "https://link.stremio.com/qr?data=https%3A%2F%2Flink.stremio.com%2FUG6Z"),
        StremioApi.parseCreate("""{"result":{"success":true,"code":"UG6Z","link":"https://link.stremio.com/UG6Z","qrcode":"https://link.stremio.com/qr?data=https%3A%2F%2Flink.stremio.com%2FUG6Z"}}"""),
    )
    @Test fun readPendingIsNull() = assertNull(StremioApi.parseRead("""{"error":{"code":101,"message":"Invalid or expired token"}}"""))
    @Test fun readReturnsAuthKey() = assertEquals("abc123", StremioApi.parseRead("""{"result":{"success":true,"authKey":"abc123"}}"""))
    @Test fun authErrorDetected() {
        assertEquals(true, StremioApi.isAuthError("""{"error":{"code":1,"message":"Session does not exist"}}"""))
        assertEquals(false, StremioApi.isAuthError("""{"result":[]}"""))
        // Other server errors that merely contain "auth" somewhere don't sign you out.
        assertEquals(false, StremioApi.isAuthError("""{"error":{"code":5,"message":"Upstream authority unavailable"}}"""))
    }
}

class StremioStatusTest {
    @org.junit.Test fun unauthorizedIsAuthExpired() {
        org.junit.Assert.assertEquals(StremioResult.AuthExpired, StremioApi.interpret(401, "<html>nope</html>"))
        org.junit.Assert.assertEquals(StremioResult.AuthExpired, StremioApi.interpret(403, ""))
    }
    @org.junit.Test fun serverErrorIsNetwork() = org.junit.Assert.assertEquals(StremioResult.Network, StremioApi.interpret(502, "bad gateway"))
    @org.junit.Test fun okBodyIsMapped() = org.junit.Assert.assertEquals(StremioResult.Items(emptyList()), StremioApi.interpret(200, """{"result":[]}"""))
    @org.junit.Test fun retryDelays() {
        // A failed first load (Wi-Fi not ready after a restart) retries quickly, then backs off to a minute.
        org.junit.Assert.assertEquals(listOf(3_000L, 10_000L, 30_000L, 60_000L, 60_000L), (1..5).map { stremioNextMs(StremioResult.Network, failures = it) })
        org.junit.Assert.assertEquals(15 * 60_000L, stremioNextMs(StremioResult.Items(emptyList())))
        // Right after coming back home, ask again in a minute: Stremio may not have saved the last play yet.
        org.junit.Assert.assertEquals(60_000L, stremioNextMs(StremioResult.Items(emptyList()), justReturned = true))
        org.junit.Assert.assertEquals(null, stremioNextMs(StremioResult.AuthExpired))
        org.junit.Assert.assertEquals(null, stremioNextMs(StremioResult.NoAccount))
    }
}

class LibraryCacheTest {
    private val items = listOf(
        ContinueItem("tt1", "series", "Louie", "S1 · E8 · 9 min left", "https://p/1.jpg", null, 0.4f, "stremio:///detail/series/tt1/x"),
        ContinueItem("tt2", "movie", "Dune \"Two\"", "", null, "https://b/2.jpg", 0.9f, "stremio:///detail/movie/tt2/tt2"),
    )
    @org.junit.Test fun roundTrips() = org.junit.Assert.assertEquals(items, decodeLibrary(encodeLibrary(items)))
    @org.junit.Test fun garbageIsEmpty() = org.junit.Assert.assertEquals(emptyList<ContinueItem>(), decodeLibrary("{not json"))
    @org.junit.Test fun nullIsEmpty() = org.junit.Assert.assertEquals(emptyList<ContinueItem>(), decodeLibrary(null))
}
