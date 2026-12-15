package no.ried.riedtv.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRowsTest {
    private fun t(n: String, wide: Boolean = false) = SettingsTile(n, "", wide = wide) {}

    @Test fun pairsTilesAndKeepsHeadersAndWideAlone() {
        val tiles = listOf(t("Net", true), section("Customize"), t("a"), t("b"), t("c"), section("Accounts"), t("d"))
        assertEquals(listOf(listOf("Net"), listOf("Customize"), listOf("a", "b"), listOf("c"), listOf("Accounts"), listOf("d")),
            settingsRows(tiles).map { r -> r.map { it.title } })
    }
}
