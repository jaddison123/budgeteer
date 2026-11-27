package com.jude.budgeteer.ui.currency

import org.junit.Assert.assertEquals
import org.junit.Test

class PickerOrderTest {

    @Test
    fun commonCurrenciesComeFirstInFixedOrder() {
        val codes = listOf("AUD", "BRL", "EUR", "GBP", "NZD", "USD")
        assertEquals(listOf("GBP", "EUR", "USD", "AUD", "BRL", "NZD"), pickerOrder(codes))
    }

    @Test
    fun commonCurrenciesWithoutRatesAreLeftOut() {
        assertEquals(listOf("GBP", "BRL"), pickerOrder(listOf("BRL", "GBP")))
    }
}
