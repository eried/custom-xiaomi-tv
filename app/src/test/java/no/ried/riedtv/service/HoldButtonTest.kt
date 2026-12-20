package no.ried.riedtv.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class HoldButtonTest {
    private val log = mutableListOf<String>()
    private fun button(scope: CoroutineScope) = HoldButton(scope, 100, onTap = { log += "tap" }, onHold = { log += "hold" })

    @Test fun a_short_press_is_a_tap_on_release() = runBlocking {
        val b = button(this)
        b.down(); assertEquals(emptyList<String>(), log)
        b.up(); delay(200)
        assertEquals(listOf("tap"), log)
    }

    @Test fun holding_acts_while_still_held_and_the_release_does_nothing() = runBlocking {
        val b = button(this)
        b.down(); delay(250)
        assertEquals(listOf("hold"), log)
        b.up()
        assertEquals(listOf("hold"), log)
    }

    @Test fun a_release_without_its_press_does_nothing() = runBlocking {
        val b = button(this)
        b.up()
        assertEquals(emptyList<String>(), log)
    }

    @Test fun a_press_cancelled_by_the_system_is_not_a_tap() = runBlocking {
        val b = button(this)
        b.down(); b.cancel(); b.up(); delay(200)
        assertEquals(emptyList<String>(), log)
    }
}
