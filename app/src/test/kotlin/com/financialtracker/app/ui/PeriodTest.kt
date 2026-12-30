package com.financialtracker.app.ui

import com.financialtracker.app.data.Period
import com.financialtracker.app.data.movedOccurrence
import com.financialtracker.app.data.nextOccurrence
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodTest {
    private fun date(text: String) = LocalDate.parse(text)
    private fun range(date: String, startDay: Int) =
        Period.containing(date(date), startDay).let { "${it.from} ${it.to}" }

    @Test
    fun periodsFollowTheStartDay() {
        assertEquals("2026-12-01 2026-12-31", range("2026-12-30", 1))
        assertEquals("2026-12-25 2027-01-24", range("2026-12-25", 25))
        assertEquals("2026-11-25 2026-12-24", range("2026-12-24", 25))
        assertEquals("2026-12-25 2027-01-24", range("2027-01-10", 25))
    }

    @Test
    fun everyDayIsInExactlyOnePeriod() {
        for (startDay in 1..31) {
            var period = Period.containing(date("2027-01-15"), startDay)
            var day = period.from
            repeat(800) {
                if (day > period.to) period = period.plusMonths(1)
                assertEquals("day $day, start $startDay", period, Period.containing(day, startDay))
                day = day.plusDays(1)
            }
        }
    }

    @Test
    fun labelsNameTheMonthOrTheDates() {
        val today = date("2026-12-30")
        assertEquals("December", periodLabel(Period.containing(today, 1), today))
        assertEquals("November 2025", periodLabel(Period.containing(date("2025-11-05"), 1), today))
        assertEquals("25 Dec – 24 Jan", periodLabel(Period.containing(today, 25), today))
    }

    @Test
    fun recurringDatesAreTodayOrLater() {
        assertEquals(date("2026-12-30"), nextOccurrence(30, date("2026-12-30")))
        assertEquals(date("2027-01-25"), nextOccurrence(25, date("2026-12-30")))
        assertEquals(date("2027-02-28"), nextOccurrence(31, date("2027-02-10")))
    }

    @Test
    fun movingTheDayDoesNotRepeatAMonth() {
        // December was already recorded on the 25th, so the 28th applies from January.
        assertEquals(date("2027-01-28"), movedOccurrence(date("2027-01-25"), 28, date("2026-12-26")))
        assertEquals(date("2027-01-05"), movedOccurrence(date("2026-12-25"), 5, date("2026-12-10")))
    }
}
