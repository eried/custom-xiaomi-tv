package no.ried.riedtv.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "Press the button to learn": waits a short while only, so a forgotten wait can't swallow keys in other apps. */
class KeyLearnerTest {
    @Test fun takesTheNextKeyWhileWaiting() {
        val l = KeyLearner(); var got = -1
        l.start(now = 1_000) { got = it }
        assertEquals(true, l.offer(85, now = 5_000)); assertEquals(85, got)
        assertEquals(false, l.offer(86, now = 5_100)) // only one key
    }
    @Test fun givesUpAfterTwentySeconds() {
        val l = KeyLearner(); var got = -1
        l.start(now = 0) { got = it }
        assertEquals(false, l.offer(85, now = 20_001)); assertEquals(-1, got)
        assertNull(l.pending)
    }
    @Test fun stopForgetsIt() {
        val l = KeyLearner()
        l.start(now = 0) { }
        l.stop()
        assertEquals(false, l.offer(85, now = 1))
    }
}
