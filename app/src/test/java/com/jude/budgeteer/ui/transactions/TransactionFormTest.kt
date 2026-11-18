package com.jude.budgeteer.ui.transactions

import com.jude.budgeteer.R
import com.jude.budgeteer.data.local.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TransactionFormTest {

    private val today = LocalDate.of(2026, 11, 15)
    private val valid = TransactionFormState(
        amountText = "12.50",
        currencyCode = "GBP",
        category = Category.GROCERIES,
        date = today,
        note = "Weekly shop",
    )

    private fun errorsFor(form: TransactionFormState) = form.validate(today, hasRate = true)

    @Test
    fun `complete form is valid`() {
        assertTrue(errorsFor(valid).isEmpty)
    }

    @Test
    fun `every problem is reported at once`() {
        val errors = errorsFor(TransactionFormState(currencyCode = "GBP", date = today.plusDays(1)))
        assertEquals(R.string.error_amount_required, errors.amount)
        assertEquals(R.string.error_category_required, errors.category)
        assertEquals(R.string.error_date_future, errors.date)
    }

    @Test
    fun `amount rules`() {
        assertEquals(R.string.error_amount_invalid, errorsFor(valid.copy(amountText = "abc")).amount)
        assertEquals(R.string.error_amount_decimals, errorsFor(valid.copy(amountText = "1.234")).amount)
        assertEquals(R.string.error_amount_zero, errorsFor(valid.copy(amountText = "0.00")).amount)
        assertEquals(R.string.error_amount_too_large, errorsFor(valid.copy(amountText = "1000000.01")).amount)
    }

    @Test
    fun `the limit itself is allowed`() {
        assertTrue(errorsFor(valid.copy(amountText = "1000000")).isEmpty)
    }

    @Test
    fun `foreign currency without a rate cannot be saved`() {
        val errors = valid.copy(currencyCode = "THB").validate(today, hasRate = false)
        assertEquals(R.string.error_rate_missing, errors.currency)
    }

    @Test
    fun `decimal places follow the selected currency`() {
        val yen = valid.copy(currencyCode = "JPY", amountText = "1500.50")
        assertEquals(R.string.error_amount_decimals, errorsFor(yen).amount)
    }

    @Test
    fun `today is allowed but tomorrow is not`() {
        assertNull(errorsFor(valid).date)
        assertEquals(R.string.error_date_future, errorsFor(valid.copy(date = today.plusDays(1))).date)
    }

    @Test
    fun `note is trimmed, stripped of control characters, and empty becomes null`() {
        assertEquals("Bus pass", sanitiseNote("  Bus\u0000 pass\n "))
        assertNull(sanitiseNote("   "))
        assertEquals(NOTE_MAX_LENGTH, sanitiseNote("x".repeat(500))!!.length)
    }
}
