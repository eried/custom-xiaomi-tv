package no.ried.riedtv.data.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The quick panel's CPU line: two readings of /proc/stat's first line, a second apart. */
class CpuLoadTest {
    @Test fun readsIdleAndTotalFromTheCpuLine() =
        assertEquals(CpuSample(idle = 900 + 50, total = 100 + 20 + 30 + 900 + 50 + 5 + 7), CpuLoad.parse("cpu  100 20 30 900 50 5 7 0 0 0\ncpu0 1 2 3 4"))

    @Test fun busyShareBetweenTwoReadings() =
        assertEquals(25, CpuLoad.percent(CpuSample(idle = 1000, total = 2000), CpuSample(idle = 1300, total = 2400)))

    @Test fun noTimePassedMeansNoReading() = assertNull(CpuLoad.percent(CpuSample(1, 2), CpuSample(1, 2)))

    @Test fun garbageIsNoSample() = assertNull(CpuLoad.parse("error: closed"))
}
