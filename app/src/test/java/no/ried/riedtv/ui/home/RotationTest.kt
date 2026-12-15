package no.ried.riedtv.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class RotationTest {
    @Test fun flipsWhenBothExist() {
        assertEquals(Side.Picks, nextSide(Side.UpNext, hasUpNext = true, hasPicks = true, focusedInside = false))
        assertEquals(Side.UpNext, nextSide(Side.Picks, hasUpNext = true, hasPicks = true, focusedInside = false))
    }
    @Test fun freezesWhileFocused() = assertEquals(Side.Picks, nextSide(Side.Picks, hasUpNext = true, hasPicks = true, focusedInside = true))
    @Test fun noPicksMeansUpNext() = assertEquals(Side.UpNext, nextSide(Side.Picks, hasUpNext = true, hasPicks = false, focusedInside = true))
    @Test fun noUpNextMeansPicks() = assertEquals(Side.Picks, nextSide(Side.UpNext, hasUpNext = false, hasPicks = true, focusedInside = false))
}
