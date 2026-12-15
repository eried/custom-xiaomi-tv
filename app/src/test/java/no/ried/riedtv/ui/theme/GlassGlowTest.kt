package no.ried.riedtv.ui.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Movie Roulette's "Glass glows, slower" (chosen in the second proposals page). */
class GlassGlowTest {
    private val rate = 44_100

    @Test fun lastsPastTheLastLanding() {
        // All three: last card lands at 1.9 + 2 × 0.28 s; one card at 1.9 s. The glow rings on ~1.5 s after.
        assertEquals(UiSounds.ROULETTE_SPIN_S + 2 * UiSounds.ROULETTE_STAGGER_S + 1.54, UiSounds.glassGlow(full = true).size.toDouble() / rate, 0.01)
        assertEquals(UiSounds.ROULETTE_SPIN_S + 1.5, UiSounds.glassGlow(full = false).size.toDouble() / rate, 0.01)
        assertEquals(1.9, UiSounds.ROULETTE_SPIN_S, 1e-9)
    }
    @Test fun lowerPitched() {
        // An octave under the first version: no tone above ~800 Hz (zero crossings per second ≈ 2 × frequency).
        val pcm = UiSounds.glassGlow(full = true)
        var crossings = 0
        for (i in 1 until pcm.size) if ((pcm[i - 1] < 0) != (pcm[i] < 0)) crossings++
        assertTrue("${crossings / (pcm.size.toDouble() / rate) / 2} Hz", crossings / (pcm.size.toDouble() / rate) / 2 < 850)
    }
    @Test fun loudButNeverClipped() {
        for (full in listOf(true, false)) {
            val pcm = UiSounds.glassGlow(full)
            val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("peak $peak", peak in 25_000..Short.MAX_VALUE.toInt())
        }
    }
    @Test fun slowSwellNoClickAtTheStart() {
        // The first glow swells in: the first 20 ms stay very quiet.
        val pcm = UiSounds.glassGlow(full = true)
        assertTrue(pcm.take(rate / 50).maxOf { kotlin.math.abs(it.toInt()) } < 1_000)
    }
    @Test fun endsInSilence() {
        val pcm = UiSounds.glassGlow(full = false)
        assertEquals(0, pcm.last().toInt())
    }
    @Test fun sameEveryTime() = assertArrayEquals(UiSounds.glassGlow(true), UiSounds.glassGlow(true))
    @Test fun mulberry32MatchesTheProposalPage() {
        // mulberry32(1) first values, as the page's prng(1) gives them.
        val r = UiSounds.Companion.Mulberry32(1)
        assertEquals(0.6270739405881613, r.next(), 1e-12)
        assertEquals(0.002735721180215478, r.next(), 1e-12)
    }
}
