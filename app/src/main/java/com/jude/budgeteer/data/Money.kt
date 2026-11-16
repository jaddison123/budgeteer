package com.jude.budgeteer.data

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * The currency every total, budget and limit is kept in. Fixed to GBP because the app is
 * written for UK students; expenses paid in other currencies are converted into it.
 */
const val HOME_CURRENCY = "GBP"

/** Outcome of reading an amount the user typed. */
sealed interface ParsedAmount {
    /** A well-formed, non-negative amount in minor units. */
    data class Valid(val minor: Long) : ParsedAmount

    /** Not a number at all. */
    data object Invalid : ParsedAmount

    /** A number, but with more decimal places than the currency has (e.g. 1.234 GBP). */
    data object TooManyDecimals : ParsedAmount
}

// Long enough for any realistic amount, short enough that BigDecimal never sees huge input.
private const val MAX_INPUT_LENGTH = 15
private val AMOUNT_PATTERN = Regex("""\d+(\.\d*)?|\.\d+""")

/**
 * Number of decimal places [currencyCode] uses: 2 for GBP, 0 for JPY. ISO 4217 marks a few
 * pseudo-currencies with -1; those are treated as 0.
 */
fun fractionDigits(currencyCode: String): Int =
    Currency.getInstance(currencyCode).defaultFractionDigits.coerceAtLeast(0)

/**
 * Reads [text] as an amount of [currencyCode] and returns it in minor units. Both "." and ","
 * are accepted as the decimal separator because many European keyboards produce ",".
 * Extra decimal places are rejected rather than rounded, so the stored value is always
 * exactly what the user typed.
 */
fun parseAmount(text: String, currencyCode: String): ParsedAmount {
    val normalised = text.trim().replace(',', '.')
    if (normalised.length > MAX_INPUT_LENGTH || !AMOUNT_PATTERN.matches(normalised)) {
        return ParsedAmount.Invalid
    }
    val digits = fractionDigits(currencyCode)
    val value = BigDecimal(normalised).stripTrailingZeros()
    if (value.scale() > digits) return ParsedAmount.TooManyDecimals
    // UNNECESSARY documents (and enforces) that no rounding can happen here.
    return ParsedAmount.Valid(value.setScale(digits, RoundingMode.UNNECESSARY).unscaledValue().toLong())
}

/** Converts minor units to a [BigDecimal] in major units, e.g. 1250 GBP becomes 12.50. */
fun toMajorUnits(minor: Long, currencyCode: String): BigDecimal =
    BigDecimal.valueOf(minor, fractionDigits(currencyCode))

/** Plain number for an editable text field, e.g. "12.50", with no symbol or grouping. */
fun formatAmountForInput(minor: Long, currencyCode: String): String =
    toMajorUnits(minor, currencyCode).toPlainString()

/** Display text such as "£12.50", using [locale] for symbol position and separators. */
fun formatAmount(minor: Long, currencyCode: String, locale: Locale = Locale.getDefault()): String {
    val digits = fractionDigits(currencyCode)
    val format = NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance(currencyCode)
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }
    return format.format(toMajorUnits(minor, currencyCode))
}

private val CURRENCY_CODE_PATTERN = Regex("[A-Z]{3}")

/**
 * True if [code] is a three-letter code that Java knows. Unknown codes are refused
 * everywhere because their number of decimal places, and so their minor unit, is unknown.
 */
fun isSupportedCurrency(code: String): Boolean =
    CURRENCY_CODE_PATTERN.matches(code) &&
        try {
            Currency.getInstance(code).defaultFractionDigits >= 0
        } catch (e: IllegalArgumentException) {
            false
        }

/** Every currency the device knows, sorted by code; the fallback before any rates exist. */
fun allSupportedCurrencyCodes(): List<String> =
    Currency.getAvailableCurrencies().map { it.currencyCode }.filter(::isSupportedCurrency).sorted()

/**
 * Converts a foreign amount into the home currency. [rate] is as quoted (1 home = rate
 * foreign), so the amount is divided by it. There is one rounding step, straight to the home
 * currency's minor unit, using HALF_EVEN: it rounds exact halves to the even digit so that,
 * across many expenses, rounding doesn't drift totals upward the way HALF_UP does.
 */
fun convertToHome(amountMinor: Long, fromCode: String, homeCode: String, rate: BigDecimal): Long =
    toMajorUnits(amountMinor, fromCode)
        .divide(rate, fractionDigits(homeCode), RoundingMode.HALF_EVEN)
        .unscaledValue()
        .longValueExact()

/** The reverse of [convertToHome]: a home-currency amount expressed in [toCode]. */
fun convertFromHome(amountMinor: Long, homeCode: String, toCode: String, rate: BigDecimal): Long =
    toMajorUnits(amountMinor, homeCode)
        .multiply(rate)
        .setScale(fractionDigits(toCode), RoundingMode.HALF_EVEN)
        .unscaledValue()
        .longValueExact()

/** A rate rounded to 6 significant figures for display, e.g. 1.32207 or 0.00756144. */
fun formatRate(rate: BigDecimal): String =
    rate.round(MathContext(6, RoundingMode.HALF_EVEN)).stripTrailingZeros().toPlainString()
