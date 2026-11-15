package com.jude.budgeteer.ui.transactions

import com.jude.budgeteer.R
import com.jude.budgeteer.data.local.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Validation rules for the add/edit expense form. */
class TransactionFormTest {

    private val today = LocalDate.of(2026, 11, 15)
    private val valid = TransactionFormState(
        amountText = "12.50",
        currencyCode = "GBP",
        category = Category.GROCERIES,
        date = today,
        note = "Weekly shop",
    )

    private fun errorsFor(form: TransactionFormState): TransactionFormErrors =
        (form.validate(today, hasRate = true) as FormValidation.Invalid).errors

    @Test
    fun `complete form is valid`() {
        val result = valid.validate(today, hasRate = true)
        assertEquals(
            FormValidation.Valid(ValidTransaction(1250, "GBP", Category.GROCERIES, today, "Weekly shop")),
            result,
        )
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
        val result = valid.copy(amountText = "1000000").validate(today, hasRate = true)
        assertEquals(100_000_000L, (result as FormValidation.Valid).transaction.amountMinor)
    }

    @Test
    fun `foreign currency without a rate cannot be saved`() {
        val form = valid.copy(currencyCode = "THB")
        val result = form.validate(today, hasRate = false) as FormValidation.Invalid
        assertEquals(R.string.error_rate_missing, result.errors.currency)
    }

    @Test
    fun `decimal places follow the selected currency`() {
        val yen = valid.copy(currencyCode = "JPY", amountText = "1500.50")
        assertEquals(R.string.error_amount_decimals, errorsFor(yen).amount)
    }

    @Test
    fun `today is allowed but tomorrow is not`() {

        assertNull(errorsFor(valid.copy(amountText = "")).date)
        assertEquals(R.string.error_date_future, errorsFor(valid.copy(date = today.plusDays(1))).date)
    }

    @Test
    fun `note is trimmed, stripped of control characters, and empty becomes null`() {
        assertEquals("Bus pass", sanitiseNote("  Bus\u0000 pass\n "))
        assertNull(sanitiseNote("   "))
        assertEquals(NOTE_MAX_LENGTH, sanitiseNote("x".repeat(500))!!.length)
    }
}
