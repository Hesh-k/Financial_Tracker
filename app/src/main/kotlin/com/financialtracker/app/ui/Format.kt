package com.financialtracker.app.ui

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private const val MINUS = "\u2212"

/** Shows minor units as rupees: 123456 becomes "Rs. 1,234.56". */
fun rupees(amountMinor: Long): String {
    // DecimalFormat is not thread-safe, so it is not shared.
    val number = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
        .format(BigDecimal.valueOf(amountMinor, 2).abs())
    return (if (amountMinor < 0) MINUS else "") + "Rs. " + number
}

/** Accepts what can be typed on the way to a valid amount, such as "12." */
private val AMOUNT = Regex("""-?\d{0,10}(\.\d{0,2})?""")

fun isAmountInput(text: String, allowNegative: Boolean): Boolean =
    AMOUNT.matches(text) && (allowNegative || !text.startsWith('-'))

/** Reads typed text as minor units, exactly. Returns null if it is not a complete amount. */
fun parseMinor(text: String): Long? {
    if (!AMOUNT.matches(text) || text.none(Char::isDigit)) return null
    return text.toBigDecimal().movePointRight(2).longValueExact()
}

/** The text to put in an amount field, without trailing ".00". */
fun amountInput(amountMinor: Long): String {
    val cents = abs(amountMinor % 100)
    val whole = abs(amountMinor / 100)
    val sign = if (amountMinor < 0) "-" else ""
    return if (cents == 0L) "$sign$whole" else "$sign$whole.%02d".format(Locale.US, cents)
}

private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val DAY_AND_YEAR = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun dayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when {
    date == today -> "Today"
    date == today.minusDays(1) -> "Yesterday"
    date.year == today.year -> date.format(DAY)
    else -> date.format(DAY_AND_YEAR)
}

fun timeLabel(time: LocalTime): String = time.format(TIME)

fun momentLabel(epochMillis: Long): String {
    val moment = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
    return dayLabel(moment.toLocalDate()) + ", " + moment.format(TIME)
}
