package no.ried.riedtv.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SynthTest {
    @Test fun overlappingNotesAreScaledNotClipped() {
        // Three notes at once sum to ~3× full scale: they must be scaled down (clean) rather than flattened (distorted).
        val pcm = UiSounds.synth(listOf(523.0 to 0.0, 659.0 to 0.0, 784.0 to 0.0), ms = 300, gain = 0.5, decayPerSec = 4.0)
        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("peak $peak above the gain", peak <= (0.5 * Short.MAX_VALUE).toInt() + 1)
        val atPeak = pcm.count { abs(it.toInt()) >= peak - 2 }
        assertTrue("flattened (clipped) run of $atPeak samples", atPeak < 6)
    }
}
