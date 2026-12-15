package no.ried.riedtv.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Movie Roulette's "Major-7th bloom" (chosen in the third sound page): must be the page's genMaj7Bloom exactly. */
class Maj7BloomTest {
    private val rate = 44_100

    @Test fun sameSamplesAsTheProposalPage() {
        // genMaj7Bloom(full) from the page, run in Node: samples at 0.5 s, 1 s, 2 s and ~2.49 s.
        val full = UiSounds.maj7Bloom(full = true)
        assertEquals(176_400, full.size)
        listOf(22050 to -0.010345, 44100 to -0.071859, 88200 to -0.281225, 110000 to 0.316443).forEach { (i, v) -> assertEquals("full[$i]", v, full[i], 2e-4) }
        val one = UiSounds.maj7Bloom(full = false)
        assertEquals(149_940, one.size)
        listOf(22050 to -0.015874, 44100 to -0.111307, 88200 to 0.079418, 110000 to 0.012482).forEach { (i, v) -> assertEquals("one[$i]", v, one[i], 2e-4) }
    }
    @Test fun appearsFromSilence() {
        val pcm = UiSounds.toPcm(UiSounds.maj7Bloom(full = true))
        assertTrue(pcm.take(rate / 50).maxOf { kotlin.math.abs(it.toInt()) } < 300)
    }
    @Test fun lengthsFollowTheSpin() {
        assertEquals(UiSounds.ROULETTE_SPIN_S + 2 * UiSounds.ROULETTE_STAGGER_S + 1.54, UiSounds.maj7Bloom(true).size.toDouble() / rate, 0.01)
        assertEquals(UiSounds.ROULETTE_SPIN_S + 1.5, UiSounds.maj7Bloom(false).size.toDouble() / rate, 0.01)
    }
    @Test fun loudButNeverClipped() {
        val peak = UiSounds.toPcm(UiSounds.maj7Bloom(true)).maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("peak $peak", peak in 25_000..Short.MAX_VALUE.toInt())
    }
}
