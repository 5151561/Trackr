package com.trackr.core.testing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

class FakesTest {

    @Test
    fun fakeClock_advancesWallAndMonotonicTogether() {
        val clock = FakeClock()
        val wall0 = clock.now().toEpochMilliseconds()
        val mono0 = clock.elapsedMillis()

        clock.advanceBy(90.seconds)

        assertEquals(wall0 + 90_000L, clock.now().toEpochMilliseconds())
        assertEquals(mono0 + 90_000L, clock.elapsedMillis())
    }

    @Test
    fun fakeClock_wallClockChangeDoesNotMoveMonotonic() {
        val clock = FakeClock()
        val mono0 = clock.elapsedMillis()

        clock.setWallClock(0L)

        assertEquals(0L, clock.now().toEpochMilliseconds())
        assertEquals(mono0, clock.elapsedMillis())
        assertFailsWith<IllegalArgumentException> { clock.advanceBy((-1).seconds) }
    }
}
