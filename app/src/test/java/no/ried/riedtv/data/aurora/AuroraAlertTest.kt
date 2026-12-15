package no.ried.riedtv.data.aurora

import org.junit.Assert.assertEquals
import org.junit.Test

/** The pop-up over other apps: once each time the aurora turns active; again only after it was quiet. */
class AuroraAlertTest {
    private val active = AuroraUi.Active(3, 0.5f, 0.1f, 0.1f)
    private fun run(vararg s: AuroraUi): List<Boolean> { val g = AuroraAlertGate(); return s.map { g.next(it) } }

    @Test fun turningActiveAlertsOnce() = assertEquals(listOf(false, true, false, false), run(AuroraUi.Quiet, active, active, active))
    @Test fun againAfterQuiet() = assertEquals(listOf(true, false, true), run(active, AuroraUi.Quiet, active))
    @Test fun aNetworkHiccupIsNotANewAurora() = assertEquals(listOf(true, false, false), run(active, AuroraUi.Offline, active))
    @Test fun daylightResetsToo() = assertEquals(listOf(true, false, true), run(active, AuroraUi.Daylight, active))
}
