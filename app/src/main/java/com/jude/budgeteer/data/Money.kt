package com.jude.budgeteer.data

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

const val HOME_CURRENCY = "GBP"

sealed interface ParsedAmount {
    data class Valid(val minor: Long) : ParsedAmount
    data object Invalid : ParsedAmount
    data object TooManyDecimals : ParsedAmount
}

private const val MAX_INPUT_LENGTH = 15
private val AMOUNT_PATTERN = Regex("""\d+(\.\d*)?|\.\d+""")
private val CURRENCY_CODE_PATTERN = Regex("[A-Z]{3}")

// e.g. 2 for GBP, 0 for JPY
fun fractionDigits(currencyCode: String): Int =
    Currency.getInstance(currencyCode).defaultFractionDigits.coerceAtLeast(0)

// Accepts "," as a decimal point too. Extra decimals are rejected, not rounded.
fun parseAmount(text: String, currencyCode: String): ParsedAmount {
    val normalised = text.trim().replace(',', '.')
    if (normalised.length > MAX_INPUT_LENGTH || !AMOUNT_PATTERN.matches(normalised)) {
        return ParsedAmount.Invalid
    }
    val digits = fractionDigits(currencyCode)
    val value = BigDecimal(normalised).stripTrailingZeros()
    if (value.scale() > digits) return ParsedAmount.TooManyDecimals
    return ParsedAmount.Valid(value.setScale(digits, RoundingMode.UNNECESSARY).unscaledValue().toLong())
}

fun toMajorUnits(minor: Long, currencyCode: String): BigDecimal =
    BigDecimal.valueOf(minor, fractionDigits(currencyCode))

fun formatAmountForInput(minor: Long, currencyCode: String): String =
    toMajorUnits(minor, currencyCode).toPlainString()

fun formatAmount(minor: Long, currencyCode: String, locale: Locale = Locale.getDefault()): String {
    val digits = fractionDigits(currencyCode)
    val format = NumberFormat.getCurrencyInstance(locale)
    format.currency = Currency.getInstance(currencyCode)
    format.minimumFractionDigits = digits
    format.maximumFractionDigits = digits
    return format.format(toMajorUnits(minor, currencyCode))
}

fun isSupportedCurrency(code: String): Boolean {
    if (!CURRENCY_CODE_PATTERN.matches(code)) return false
    return try {
        Currency.getInstance(code).defaultFractionDigits >= 0
    } catch (e: IllegalArgumentException) {
        false
    }
}

fun allSupportedCurrencyCodes(): List<String> =
    Currency.getAvailableCurrencies().map { it.currencyCode }.filter { isSupportedCurrency(it) }.sorted()

// Rate is 1 home = rate foreign, so divide. HALF_EVEN stops totals drifting up over many expenses.
fun convertToHome(amountMinor: Long, fromCode: String, homeCode: String, rate: BigDecimal): Long =
    toMajorUnits(amountMinor, fromCode)
        .divide(rate, fractionDigits(homeCode), RoundingMode.HALF_EVEN)
        .unscaledValue()
        .longValueExact()

fun convertFromHome(amountMinor: Long, homeCode: String, toCode: String, rate: BigDecimal): Long =
    toMajorUnits(amountMinor, homeCode)
        .multiply(rate)
        .setScale(fractionDigits(toCode), RoundingMode.HALF_EVEN)
        .unscaledValue()
        .longValueExact()

fun formatRate(rate: BigDecimal): String =
    rate.round(MathContext(6, RoundingMode.HALF_EVEN)).stripTrailingZeros().toPlainString()
