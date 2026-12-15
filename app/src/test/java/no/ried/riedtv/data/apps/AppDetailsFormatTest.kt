package no.ried.riedtv.data.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class AppDetailsFormatTest {
    @Test fun agoBuckets() {
        val now = 10_000_000_000L
        assertEquals("just now", ago(now - 30_000, now))
        assertEquals("12 min ago", ago(now - 12 * 60_000, now))
        assertEquals("3 h ago", ago(now - 3 * 3_600_000, now))
        assertEquals("2 d ago", ago(now - 2 * 86_400_000L, now))
    }
    @Test fun durationFormat() { assertEquals("12 min", duration(12 * 60_000)); assertEquals("1 h 5 min", duration(65 * 60_000)) }
    @Test fun bytesFormat() { assertEquals("110 MB", bytes(110L * 1024 * 1024)); assertEquals("1.9 GB", bytes((1.9 * 1024 * 1024 * 1024).toLong())) }
}
