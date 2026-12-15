package no.ried.riedtv.ui.intro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroPolicyTest {
    @Test fun playsOnNewBoot() = assertTrue(shouldPlayIntro(5, 4))
    @Test fun skipsSameBoot() = assertFalse(shouldPlayIntro(5, 5))
    @Test fun playsFirstEver() = assertTrue(shouldPlayIntro(5, null))
    @Test fun fastNetworkFliesAt2500() = assertEquals(2500L, flyAtMs(300))
    @Test fun slowFliesWhenReady() = assertEquals(4100L, flyAtMs(4100))
    @Test fun capsAt6000() { assertEquals(6000L, flyAtMs(null)); assertEquals(6000L, flyAtMs(9000)) }
}
