package no.ried.riedtv.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class UiSoundsTest {
    private val pcm = UiSounds.synth(listOf(659.3 to 0.0, 987.8 to 0.055), 170, 0.30)

    @Test fun lengthMatchesDuration() = assertEquals(44_100 * 170 / 1000, pcm.size)
    @Test fun startsAndEndsSilentNoClicks() {
        assertTrue("first sample ${pcm[0]}", abs(pcm[0].toInt()) < 200)
        assertTrue("last sample ${pcm.last()}", abs(pcm.last().toInt()) < 50)
    }
    @Test fun quietPeak() = assertTrue(pcm.maxOf { abs(it.toInt()) } < (0.40 * Short.MAX_VALUE))
    @Test fun feltClickIsShortQuietAndEndsSilent() {
        val c = UiSounds.feltClick()
        assertEquals(44_100 * 50 / 1000, c.size)
        assertTrue(c.maxOf { abs(it.toInt()) } < (0.5 * Short.MAX_VALUE))
        assertTrue(abs(c.last().toInt()) < 50)
    }
    @Test fun pebbleIsShortAndEndsSilent() {
        val c = UiSounds.pebble(640.0, 0.25, 0.010, 50)
        assertEquals(44_100 * 50 / 1000, c.size)
        assertTrue(abs(c.first().toInt()) < 200)
        assertTrue(abs(c.last().toInt()) < 50)
    }
}
