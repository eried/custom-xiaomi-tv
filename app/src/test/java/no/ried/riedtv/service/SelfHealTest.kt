package no.ried.riedtv.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** Android may list the remote-button service in its long or short form; both mean "on". */
class SelfHealTest {
    @Test fun longForm() = assertEquals(true, SelfHeal.listed("a/b.C:no.ried.riedtv/no.ried.riedtv.service.KeyRemapService"))
    @Test fun shortForm() = assertEquals(true, SelfHeal.listed("no.ried.riedtv/.service.KeyRemapService"))
    @Test fun otherServicesOnly() = assertEquals(false, SelfHeal.listed("com.x/.Svc:no.ried.riedtv/.service.Other"))
    @Test fun empty() = assertEquals(false, SelfHeal.listed(""))
}
