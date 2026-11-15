package com.jude.budgeteer.data.repository

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Reading stored settings safely, and converting stored data to a new home currency. */
class SettingsConversionTest {

    private val ratesFrom = Instant.parse("2026-11-15T00:02:32Z")

    // Rates for an EUR base: 1 EUR = 0.86 GBP, 1 EUR = 1.16 USD.
    private val eurRates = mapOf(
        "GBP" to RateQuote("EUR", "GBP", BigDecimal("0.86"), ratesFrom, ratesFrom),
        "USD" to RateQuote("EUR", "USD", BigDecimal("1.16"), ratesFrom, ratesFrom),
    )

    private fun expense(amountMinor: Long, currency: String) = TransactionEntity(
        id = 1,
        amountMinor = amountMinor,
        currencyCode = currency,
        convertedAmountMinor = 999,
        homeCurrencyCode = "GBP",
        rateUsed = BigDecimal("1.5"),
        category = Category.SOCIAL,
        date = LocalDate.of(2026, 11, 1),
        note = null,
        createdAt = Instant.EPOCH,
    )

    @Test
    fun `missing settings give the defaults`() {
        assertEquals(Settings(), settingsFrom(mutablePreferencesOf()))
    }

    @Test
    fun `invalid stored values are replaced or ignored`() {
        val prefs = mutablePreferencesOf(
            SettingsRepository.HOME_CURRENCY to "XYZ",
            SettingsRepository.MONTHLY_BUDGET to -100L,
            SettingsRepository.limitKey(Category.RENT) to 0L,
            SettingsRepository.limitKey(Category.GROCERIES) to 20_000L,
        )
        val settings = settingsFrom(prefs)
        assertEquals("GBP", settings.homeCurrency)
        assertNull(settings.monthlyBudgetMinor)
        assertEquals(mapOf(Category.GROCERIES to 20_000L), settings.categoryLimits)
    }

    @Test
    fun `expense in a third currency is converted with the new base rate`() {
        // $11.60 at 1 EUR = 1.16 USD is EUR 10.00.
        val rehomed = rehome(expense(1160, "USD"), "EUR", eurRates)!!
        assertEquals(1000, rehomed.convertedAmountMinor)
        assertEquals("EUR", rehomed.homeCurrencyCode)
        assertEquals(BigDecimal("1.16"), rehomed.rateUsed)
        assertEquals(ratesFrom, rehomed.rateUpdatedAt)
        assertEquals(1160, rehomed.amountMinor)
    }

    @Test
    fun `expense already in the new home currency becomes exact`() {
        val rehomed = rehome(expense(2500, "EUR"), "EUR", eurRates)!!
        assertEquals(2500, rehomed.convertedAmountMinor)
        assertEquals(BigDecimal.ONE, rehomed.rateUsed)
        assertNull(rehomed.rateUpdatedAt)
    }

    @Test
    fun `expense with no rate for the new base cannot be converted`() {
        assertNull(rehome(expense(100_000, "THB"), "EUR", eurRates))
    }

    @Test
    fun `budget converts from the old home currency and is not rounded to whole units`() {
        // £600.00 at 1 EUR = 0.86 GBP is EUR 697.674... -> EUR 697.67
        assertEquals(69_767, convertBudget(60_000, "GBP", "EUR", BigDecimal("0.86")))
    }

    @Test
    fun `budget never converts to zero`() {
        // 1 yen at 1 GBP = 1000 JPY is £0.001, which would round to £0.00.
        assertEquals(1, convertBudget(1, "JPY", "GBP", BigDecimal("1000")))
    }
}
