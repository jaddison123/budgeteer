package com.jude.budgeteer.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** Parsing and formatting of money amounts, including currencies without minor units. */
class MoneyTest {

    @Test
    fun `whole and decimal amounts become pence`() {
        assertEquals(ParsedAmount.Valid(1200), parseAmount("12", "GBP"))
        assertEquals(ParsedAmount.Valid(1250), parseAmount("12.5", "GBP"))
        assertEquals(ParsedAmount.Valid(1250), parseAmount("12.50", "GBP"))
        assertEquals(ParsedAmount.Valid(5), parseAmount(".05", "GBP"))
        assertEquals(ParsedAmount.Valid(1200), parseAmount("12.", "GBP"))
    }

    @Test
    fun `comma is accepted as the decimal separator`() {
        assertEquals(ParsedAmount.Valid(1250), parseAmount("12,50", "EUR"))
    }

    @Test
    fun `surrounding whitespace is ignored`() {
        assertEquals(ParsedAmount.Valid(999), parseAmount("  9.99 ", "GBP"))
    }

    @Test
    fun `extra decimal places are rejected, not rounded`() {
        assertEquals(ParsedAmount.TooManyDecimals, parseAmount("12.345", "GBP"))
    }

    @Test
    fun `trailing zeros beyond the currency precision are allowed`() {
        assertEquals(ParsedAmount.Valid(1250), parseAmount("12.500", "GBP"))
    }

    @Test
    fun `yen has no minor unit`() {
        assertEquals(ParsedAmount.Valid(1500), parseAmount("1500", "JPY"))
        assertEquals(ParsedAmount.TooManyDecimals, parseAmount("1500.5", "JPY"))
    }

    @Test
    fun `non-numeric and malformed input is invalid`() {
        listOf("", "abc", "-5", "1.2.3", "1,234.56", "1e5", ".", "12 50", "9".repeat(16))
            .forEach { assertEquals("input '$it'", ParsedAmount.Invalid, parseAmount(it, "GBP")) }
    }

    @Test
    fun `formatting uses the currency symbol and precision`() {
        assertEquals("£12.50", formatAmount(1250, "GBP", Locale.UK))
        assertEquals("£0.05", formatAmount(5, "GBP", Locale.UK))
        assertEquals("£1,234.00", formatAmount(123400, "GBP", Locale.UK))
        assertEquals("JP¥1,500", formatAmount(1500, "JPY", Locale.UK))
    }

    @Test
    fun `input formatting round-trips through parsing`() {
        val text = formatAmountForInput(1205, "GBP")
        assertEquals("12.05", text)
        assertEquals(ParsedAmount.Valid(1205), parseAmount(text, "GBP"))
    }
}
