package no.ried.riedtv.data.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PinsTest {
    @Test fun machineSurvivesInstalledFilter() = assertEquals(listOf("a", MACHINE_ID), resolvePinned(listOf("a", MACHINE_ID, "gone"), setOf("a")))
    @Test fun migrationAppendsOnce() = assertEquals(listOf("a", "b", MACHINE_ID), migratePins(listOf("a", "b"), migrated = false))
    @Test fun migrationDoneDoesNothing() = assertNull(migratePins(listOf("a"), migrated = true))
    @Test fun alreadyPinnedStaysPut() = assertEquals(listOf(MACHINE_ID, "a"), migratePins(listOf(MACHINE_ID, "a"), migrated = false))
}
