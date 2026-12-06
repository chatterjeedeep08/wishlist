package com.saveup.app.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object Money {
    private val currency: Currency
        get() = runCatching { Currency.getInstance(Locale.getDefault()) }.getOrDefault(Currency.getInstance("USD"))

    private val digits: Int get() = currency.defaultFractionDigits.coerceAtLeast(0)

    /** Formats minor units for display, dropping the fraction when it is zero. */
    fun format(minor: Long): String {
        val fmt = NumberFormat.getCurrencyInstance(Locale.getDefault())
        fmt.currency = currency
        val major = BigDecimal.valueOf(minor).movePointLeft(digits)
        val whole = major.stripTrailingZeros().scale() <= 0
        fmt.minimumFractionDigits = if (whole) 0 else digits
        fmt.maximumFractionDigits = if (whole) 0 else digits
        return fmt.format(major)
    }

    val symbol: String get() = currency.getSymbol(Locale.getDefault())

    /** Parses user input such as "1,299.50" into minor units; null if it isn't a positive number. */
    fun parse(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace(symbol, "").trim()
        if (cleaned.isEmpty()) return null
        val value = cleaned.toBigDecimalOrNull() ?: return null
        if (value.signum() <= 0) return null
        return value.setScale(digits, RoundingMode.HALF_UP).movePointRight(digits).toLong()
    }

    /** Minor units back to an editable string, e.g. 129950 -> "1299.5". */
    fun toInput(minor: Long): String =
        BigDecimal.valueOf(minor).movePointLeft(digits).stripTrailingZeros().toPlainString()
}
