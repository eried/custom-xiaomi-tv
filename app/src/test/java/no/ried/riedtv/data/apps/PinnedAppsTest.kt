package no.ried.riedtv.data.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedAppsTest {
    @Test fun dropsUninstalled() = assertEquals(listOf("a", "c"), resolvePinned(listOf("a", "b", "c"), setOf("a", "c")))
    @Test fun keepsOrder() = assertEquals(listOf("c", "a"), resolvePinned(listOf("c", "a"), setOf("a", "c")))
    @Test fun emptyWhenNothingInstalled() = assertEquals(emptyList<String>(), resolvePinned(listOf("a"), emptySet()))
    @Test fun dropsDuplicates() = assertEquals(listOf("a"), resolvePinned(listOf("a", "a"), setOf("a")))
    @Test fun defaultsAreTheSpecApps() = assertEquals(
        listOf("com.netflix.ninja", "com.google.android.youtube.tv", "com.stremio.one", "no.nrk.tv", "com.google.android.youtube.tvmusic", MACHINE_ID), // + the built-in Suggestion Machine
        DefaultPins.list,
    )
}
