package no.ried.riedtv.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** From a real trace: Google's recognizer sends confirmed words + an "unstable" tail separately. */
class VoiceTextTest {
    @Test fun liveTextIncludesTheUnstableTail() = assertEquals("Tesla B15", liveText("Tesla", " B15"))
    @Test fun liveTextWhenNothingConfirmedYet() = assertEquals("Tesla version", liveText("", "Tesla version"))
    @Test fun liveTextConfirmedOnly() = assertEquals("Tesla version 15", liveText("Tesla version 15", ""))
    @Test fun finalMissingTheStartKeepsWhatWasHeard() = assertEquals("Tesla V15", finalText(lastLive = "Tesla V15", final = "V15"))
    @Test fun finalMissingTheStartCaseInsensitive() = assertEquals("Tesla v 15", finalText(lastLive = "Tesla v 15", final = "15"))
    @Test fun normalFinalWins() = assertEquals("Tesla B15", finalText(lastLive = "Tesla b", final = "Tesla B15"))
    @Test fun correctionWins() = assertEquals("Tesla version 15", finalText(lastLive = "Tesla version 15 fsd", final = "Tesla version 15"))
    @Test fun emptyFinalKeepsLive() = assertEquals("Borat", finalText(lastLive = "Borat", final = ""))
}
