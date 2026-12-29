package com.financialtracker.app.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {
    @Test
    fun showsRupees() {
        assertEquals("Rs. 0.00", rupees(0))
        assertEquals("Rs. 0.05", rupees(5))
        assertEquals("Rs. 1,234.50", rupees(123_450))
        assertEquals("\u2212Rs. 12.34", rupees(-1_234))
        assertEquals("Rs. 90,071,992,547,409.93", rupees(9_007_199_254_740_993))
    }

    @Test
    fun readsAmountsExactly() {
        assertEquals(123_450L, parseMinor("1234.5"))
        assertEquals(1_200L, parseMinor("12."))
        assertEquals(5L, parseMinor(".05"))
        assertEquals(-50L, parseMinor("-0.50"))
        assertEquals(999_999_999_999L, parseMinor("9999999999.99"))
    }

    @Test
    fun rejectsIncompleteOrInvalidAmounts() {
        listOf("", ".", "-", "-.", "1.234", "1,000", "abc", "12345678901").forEach { assertNull(it, parseMinor(it)) }
    }

    @Test
    fun negativeInputOnlyWhereAllowed() {
        assertTrue(isAmountInput("-5", allowNegative = true))
        assertFalse(isAmountInput("-5", allowNegative = false))
    }

    @Test
    fun amountInputRoundTrips() {
        listOf(0L, 5L, 100L, 123_450L, -50L, -123_456L).forEach { assertEquals(it, parseMinor(amountInput(it))) }
        assertEquals("1234", amountInput(123_400))
    }

    @Test
    fun namesRecentDays() {
        val today = LocalDate.of(2026, 1, 1)
        assertEquals("Today", dayLabel(today, today))
        assertEquals("Yesterday", dayLabel(LocalDate.of(2025, 12, 31), today))
        assertEquals("Tue, 30 Dec 2025", dayLabel(LocalDate.of(2025, 12, 30), today))
    }
}
