package no.ried.riedtv.service

import org.junit.Assert.assertEquals
import org.junit.Test

class IdleSleepTest {
    private val hour = 60 * 60_000L
    private val min = 60_000L

    @Test fun quiet_until_five_minutes_are_left() {
        assertEquals(IdleSleep.Quiet, IdleSleep.check(lastKeyMs = 0, nowMs = 54 * min, limitMs = hour))
    }

    @Test fun warns_with_the_minutes_left_rounded_up() {
        assertEquals(IdleSleep.Warn(5), IdleSleep.check(0, 55 * min, hour))
        assertEquals(IdleSleep.Warn(5), IdleSleep.check(0, 55 * min + 1, hour))
        assertEquals(IdleSleep.Warn(1), IdleSleep.check(0, 59 * min + 30_000, hour))
    }

    @Test fun sleeps_when_the_time_is_up() {
        assertEquals(IdleSleep.Sleep, IdleSleep.check(0, hour, hour))
        assertEquals(IdleSleep.Sleep, IdleSleep.check(0, 2 * hour, hour))
    }

    @Test fun off_never_warns_or_sleeps() {
        assertEquals(IdleSleep.Quiet, IdleSleep.check(0, 10 * hour, limitMs = 0))
    }

    @Test fun a_key_press_starts_the_count_again() {
        assertEquals(IdleSleep.Quiet, IdleSleep.check(lastKeyMs = 58 * min, nowMs = 59 * min, limitMs = hour))
    }

    @Test fun a_film_longer_than_the_limit_never_sleeps() {
        val last = IdleSleep.lastActive(lastMs = 0, nowMs = 2 * hour, playing = true)
        assertEquals(IdleSleep.Quiet, IdleSleep.check(last, 2 * hour, hour))
    }

    @Test fun the_count_runs_from_when_playing_stopped() {
        val stopped = IdleSleep.lastActive(lastMs = 0, nowMs = 2 * hour, playing = true)
        val later = 2 * hour + 56 * min
        assertEquals(IdleSleep.Warn(4), IdleSleep.check(IdleSleep.lastActive(stopped, later, playing = false), later, hour))
    }

    @Test fun natural_wording() {
        assertEquals("Sleeping in 5 mins", IdleSleep.text(5))
        assertEquals("Sleeping in 1 min", IdleSleep.text(1))
    }
}
