package com.financialtracker.app.backup

import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleTest {
    private val nine = LocalTime.of(21, 0)

    /** 27 December 2026 is a Sunday. */
    private fun at(day: Int, hour: Int) =
        ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, ZoneId.of("Asia/Colombo"))

    private fun next(now: ZonedDateTime, frequency: Frequency) = now + delayUntilNext(now, frequency, nine)

    @Test
    fun dailyRunsTodayIfTheTimeIsStillAhead() {
        assertEquals(at(28, 21), next(at(28, 8), Frequency.DAILY))
        assertEquals(at(29, 21), next(at(28, 22), Frequency.DAILY))
        assertEquals(at(29, 21), next(at(28, 21), Frequency.DAILY))
    }

    @Test
    fun weeklyRunsOnTheNextSunday() {
        assertEquals(at(27, 21), next(at(23, 8), Frequency.WEEKLY))
        assertEquals(at(27, 21), next(at(27, 8), Frequency.WEEKLY))
        assertEquals(at(27, 21).plusWeeks(1), next(at(27, 22), Frequency.WEEKLY))
    }
}
