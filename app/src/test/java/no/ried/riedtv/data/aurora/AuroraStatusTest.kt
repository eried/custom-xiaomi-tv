package no.ried.riedtv.data.aurora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuroraStatusTest {
    @Test fun parsesQuiet() {
        val s = AuroraStatus.parse("ts=1795194071\ndark=1\ndetected=0\ncount=0\ncameras=7\ngreen=0.00\nred=0.00\nviolet=0.00\nweighted=0.00\nintensity=0\nsky=1")!!
        assertEquals(7, s.cameras); assertFalse(s.detected); assertEquals(AuroraUi.Quiet, s.toUi())
    }
    @Test fun activeWhenDetected() {
        val ui = AuroraStatus.parse("ts=1\ndark=1\ndetected=1\nintensity=2\ngreen=0.34\nred=0.08\nviolet=0.14")!!.toUi()
        assertEquals(AuroraUi.Active(2, 0.34f, 0.08f, 0.14f), ui)
    }
    @Test fun daylightWhenNotDark() = assertEquals(AuroraUi.Daylight, AuroraStatus.parse("ts=1\ndark=0\ndetected=0")!!.toUi())
    @Test fun garbageIsNull() {
        assertNull(AuroraStatus.parse("")); assertNull(AuroraStatus.parse("<html>502</html>")); assertNull(AuroraStatus.parse("ts=abc\ndetected=0"))
    }
    @Test fun nullIsOffline() = assertEquals(AuroraUi.Offline, (null as AuroraStatus?).toUi())
    @Test fun toleratesCrlfAndSpaces() { assertNotNull(AuroraStatus.parse("ts = 5\r\ndetected= 0\r\n")) }
}

class AuroraPollTest {
    @org.junit.Test fun offlineRetriesFast() = org.junit.Assert.assertEquals(20_000L, nextPollMs(AuroraUi.Offline, 120_000))
    @org.junit.Test fun onlineUsesPeriod() = org.junit.Assert.assertEquals(120_000L, nextPollMs(AuroraUi.Quiet, 120_000))
}
