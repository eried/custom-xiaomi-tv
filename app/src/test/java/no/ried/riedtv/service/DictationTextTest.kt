package no.ried.riedtv.service

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTextTest {
    @Test fun emptyFieldGetsTheWords() = assertEquals("stranger things", dictatedText(null, " stranger things "))
    @Test fun appendsWithASpace() = assertEquals("the office us", dictatedText("the office", "us"))
    @Test fun noDoubleSpace() = assertEquals("the office us", dictatedText("the office ", "us"))
    @Test fun hintIsNotKept() = assertEquals("borat", dictatedText("You can search anything...", "borat", "You can search anything..."))
    @Test fun nothingSaidKeepsText() = assertEquals("abc", dictatedText("abc", "  "))
}
