package com.financialtracker.app.data

import java.time.LocalDate
import java.time.YearMonth

/** The given day of this month, or the month's last day if it is shorter. */
fun YearMonth.dayOrLast(day: Int): LocalDate = atDay(minOf(day, lengthOfMonth()))

/** A budgeting month. It begins on [startDay] of [month] and ends the day before the next begins. */
data class Period(val month: YearMonth, val startDay: Int) {
    val from: LocalDate get() = month.dayOrLast(startDay)
    val to: LocalDate get() = month.plusMonths(1).dayOrLast(startDay).minusDays(1)

    fun plusMonths(months: Long) = copy(month = month.plusMonths(months))

    companion object {
        fun containing(date: LocalDate, startDay: Int): Period {
            val period = Period(YearMonth.from(date), startDay)
            return if (date < period.from) period.plusMonths(-1) else period
        }
    }
}

/** The next time [day] comes around, today included. */
fun nextOccurrence(day: Int, today: LocalDate): LocalDate = occurrenceFrom(YearMonth.from(today), day, today)

/**
 * The next date after a recurring entry's day changes. It stays in the month that was already due
 * next, so a month that has been recorded is not recorded twice.
 */
fun movedOccurrence(next: LocalDate, newDay: Int, today: LocalDate): LocalDate =
    occurrenceFrom(YearMonth.from(next), newDay, today)

private fun occurrenceFrom(month: YearMonth, day: Int, today: LocalDate): LocalDate {
    val date = month.dayOrLast(day)
    return if (date < today) month.plusMonths(1).dayOrLast(day) else date
}
