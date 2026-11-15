package com.jude.budgeteer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Currency conversion and its rounding. Rates are as quoted by the API: 1 home = rate foreign,
 * so converting into the home currency divides by the rate.
 */
class ConversionTest {

    @Test
    fun `foreign amount is divided by the quoted rate`() {
        // $12.50 at 1 GBP = 1.25 USD is exactly £10.00.
        assertEquals(1000, convertToHome(1250, "USD", "GBP", BigDecimal("1.25")))
    }

    @Test
    fun `result is rounded once to the home currency minor unit`() {
        // 12.50 / 1.322067 = 9.45487... -> £9.45
        assertEquals(945, convertToHome(1250, "USD", "GBP", BigDecimal("1.322067")))
    }

    @Test
    fun `exact halves round to the even penny`() {
        // 0.01 / 2 = 0.005 -> 0.00 (0 is even); 0.03 / 2 = 0.015 -> 0.02 (2 is even).
        assertEquals(0, convertToHome(1, "USD", "GBP", BigDecimal("2")))
        assertEquals(2, convertToHome(3, "USD", "GBP", BigDecimal("2")))
        // 0.05 / 2 = 0.025 -> 0.02, where HALF_UP would give 0.03.
        assertEquals(2, convertToHome(5, "USD", "GBP", BigDecimal("2")))
    }

    @Test
    fun `currencies without minor units convert correctly in both directions`() {
        // 1500 JPY at 1 GBP = 200 JPY is £7.50.
        assertEquals(750, convertToHome(1500, "JPY", "GBP", BigDecimal("200")))
        // £7.50 into JPY is 1500, with no decimal places.
        assertEquals(1500, convertFromHome(750, "GBP", "JPY", BigDecimal("200")))
        // Home currency JPY: £12.34 at 1 JPY = 0.005 GBP is 2468 JPY.
        assertEquals(2468, convertToHome(1234, "GBP", "JPY", BigDecimal("0.005")))
    }

    @Test
    fun `very small and very large rates`() {
        // 1,000,000 VND at 1 GBP = 33,000 VND is £30.30 (30.3030...).
        assertEquals(3030, convertToHome(1_000_000, "VND", "GBP", BigDecimal("33000")))
        // The largest allowed amount at a tiny rate still fits in a Long.
        assertEquals(
            10_000_000_000_000_000,
            convertToHome(100_000_000, "GBP", "USD", BigDecimal("0.00000001")),
        )
    }

    @Test
    fun `converting from home multiplies and rounds`() {
        // £100.00 at 1.322067 = $132.2067 -> $132.21
        assertEquals(13221, convertFromHome(10000, "GBP", "USD", BigDecimal("1.322067")))
    }

    @Test
    fun `rates display with six significant figures`() {
        assertEquals("1.32207", formatRate(BigDecimal("1.322067")))
        assertEquals("120000", formatRate(BigDecimal("120000")))
        assertEquals("0.033233", formatRate(BigDecimal("0.033233")))
    }

    @Test
    fun `only real three-letter codes are supported`() {
        assertTrue(isSupportedCurrency("GBP"))
        assertTrue(isSupportedCurrency("JPY"))
        assertFalse(isSupportedCurrency("gbp"))
        assertFalse(isSupportedCurrency("ABC"))
        assertFalse(isSupportedCurrency("GBPX"))
        assertFalse(isSupportedCurrency(""))
    }
}
