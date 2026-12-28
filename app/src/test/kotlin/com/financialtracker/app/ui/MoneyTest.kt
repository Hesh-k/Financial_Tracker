package com.financialtracker.app.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    private fun format(amountMinor: Long) = formatMinor(amountMinor, Locale.US)

    @Test
    fun alwaysShowsTwoDecimals() {
        assertEquals("0.00", format(0))
        assertEquals("0.05", format(5))
        assertEquals("1,234.50", format(123_450))
    }

    @Test
    fun showsNegativeBalances() {
        assertEquals("-12.34", format(-1_234))
    }

    @Test
    fun keepsLargeAmountsExact() {
        assertEquals("90,071,992,547,409.93", format(9_007_199_254_740_993))
    }
}
