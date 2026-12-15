package no.ried.riedtv.data.keys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyMapTest {
    @Test fun defaultsMatchSpec() {
        val m = KeyMap.decode(null)
        assertEquals(KeyTarget.App("com.netflix.ninja"), m[RemoteKey.NETFLIX])
        assertEquals(KeyTarget.App("com.google.android.youtube.tv"), m[RemoteKey.YOUTUBE])
        assertEquals(KeyTarget.App("com.stremio.one"), m[RemoteKey.PRIME])
        assertEquals(KeyTarget.App("no.nrk.tv"), m[RemoteKey.XIAOMI])
        assertEquals(KeyTarget.Search, m[RemoteKey.VOICE])
    }
    @Test fun roundTrip() {
        val m = KeyMap.decode(null) + (RemoteKey.PRIME to KeyTarget.Default) + (RemoteKey.XIAOMI to KeyTarget.App("com.mitv.gallery"))
        assertEquals(m, KeyMap.decode(KeyMap.encode(m)))
    }
    @Test fun unparsableEntryFallsBackToDefault() =
        assertEquals(KeyTarget.Default, KeyMap.decode("PRIME=???;NETFLIX=app:com.netflix.ninja")[RemoteKey.PRIME])
    @Test fun missingEntryUsesSpecDefault() =
        assertEquals(KeyTarget.Search, KeyMap.decode("PRIME=default")[RemoteKey.VOICE])
    @Test fun learnedCodesRoundTrip() {
        val codes = mapOf(RemoteKey.PRIME to setOf(193, 194), RemoteKey.XIAOMI to setOf(195, 180))
        assertEquals(codes, KeyMap.decodeCodes(KeyMap.encodeCodes(codes)).filterKeys { it in codes })
    }
    @Test fun lookupUsesLearnedCodes() {
        val codes = KeyMap.decodeCodes("PRIME=193;XIAOMI=195")
        assertEquals(RemoteKey.PRIME, RemoteKey.fromKeyCode(193, codes))
        assertEquals(RemoteKey.XIAOMI, RemoteKey.fromKeyCode(195, codes))
        assertNull(RemoteKey.fromKeyCode(19, codes)) // DPAD_UP is never remapped
    }
    @Test fun voiceDefaultsToAssistKeys() {
        val codes = KeyMap.decodeCodes(null)
        assertEquals(RemoteKey.VOICE, RemoteKey.fromKeyCode(219, codes)) // KEYCODE_ASSIST
    }
    @Test fun voiceIncludesXiaomiMicButton() =
        assertEquals(RemoteKey.VOICE, RemoteKey.fromKeyCode(186, KeyMap.decodeCodes(null))) // KEY_SEARCH → PROG_BLUE in Vendor_2717_Product_32b9.kl
    @Test fun voiceIncludesSearchKeyFromXiaomiRemote() =
        assertEquals(RemoteKey.VOICE, RemoteKey.fromKeyCode(84, KeyMap.decodeCodes(null))) // KEY_SEARCH → KEYCODE_SEARCH
    @Test fun navigationKeysCannotBeLearned() {
        listOf(19, 20, 21, 22, 23, 4, 3, 66).forEach { assertEquals(false, KeyMap.isLearnable(it)) }
        assertEquals(true, KeyMap.isLearnable(193))
    }
    @Test fun appsButtonOpensAllAppsByDefault() {
        assertEquals(KeyTarget.AllApps, KeyMap.decode(null)[RemoteKey.APPS])
        assertEquals(RemoteKey.APPS, RemoteKey.fromKeyCode(284, KeyMap.decodeCodes(null))) // KEYCODE_ALL_APPS
        assertEquals(KeyTarget.AllApps, KeyMap.decode(KeyMap.encode(mapOf(RemoteKey.APPS to KeyTarget.AllApps)))[RemoteKey.APPS])
    }
    @Test fun storedOldCodesDoNotHideNewDefaults() {
        // Saved before PROG_BLUE was known: VOICE=219,231 must still match the Xiaomi mic (186).
        val codes = KeyMap.decodeCodes("PRIME=87;VOICE=219,231")
        assertEquals(RemoteKey.VOICE, RemoteKey.fromKeyCode(186, codes))
        assertEquals(RemoteKey.PRIME, RemoteKey.fromKeyCode(87, codes))
    }
    @Test fun primeButtonWorksWithoutLearning() =
        // Prime Video sends scan 207 → KEYCODE_BUTTON_7 (194); unclaimed, mitv.service sends it to the (absent) Prime Video app.
        assertEquals(RemoteKey.PRIME, RemoteKey.fromKeyCode(194, KeyMap.decodeCodes(null)))
}
