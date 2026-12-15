package no.ried.riedtv.ui.suggest

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** The poster's colours, coarse to fine, for the mosaic reveal. */
class MosaicTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun blocksAverageTheirPixels() {
        // 4×2 image: left half black/white checks → mid grey; right half pure red.
        val w = 4; val h = 2
        val px = intArrayOf(
            argb(0, 0, 0), argb(255, 255, 255), argb(255, 0, 0), argb(255, 0, 0),
            argb(255, 255, 255), argb(0, 0, 0), argb(255, 0, 0), argb(255, 0, 0),
        )
        assertArrayEquals(intArrayOf(argb(127, 127, 127), argb(255, 0, 0)), averageBlocks(px, w, h, cols = 2, rows = 1))
    }
    @Test fun fullResolutionIsTheImageItself() {
        val px = IntArray(24 * 36) { argb(it % 256, 0, 0) }
        assertArrayEquals(px, averageBlocks(px, 24, 36, 24, 36))
    }
    @Test fun allMosaicLevelsHaveTheirSizes() {
        val levels = mosaicLevels(IntArray(24 * 36) { argb(10, 20, 30) })
        assertEquals(listOf(24, 96, 216, 864), levels.map { it.size })
    }
}
