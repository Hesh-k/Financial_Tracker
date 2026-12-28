package com.financialtracker.app.ui

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Formats minor units for display, without a currency symbol: 123456 becomes 1,234.56. */
fun formatMinor(amountMinor: Long, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(BigDecimal.valueOf(amountMinor, 2))
