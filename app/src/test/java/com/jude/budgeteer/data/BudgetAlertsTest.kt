package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/** When the monthly budget alert is sent: at 80%, at most once per month. */
class BudgetAlertsTest {

    private val october = YearMonth.of(2026, 10)
    private val november = YearMonth.of(2026, 11)

    private fun due(spent: Long, lastAlerted: YearMonth?, month: YearMonth = november, budget: Long? = 60_000L) =
        shouldSendBudgetAlert(summarise(mapOf(Category.RENT to spent), budget, emptyMap()), month, lastAlerted)

    @Test
    fun `below 80 percent sends nothing`() {
        assertFalse(due(spent = 47_999L, lastAlerted = null))
    }

    @Test
    fun `crossing 80 percent sends the alert`() {
        assertTrue(due(spent = 48_000L, lastAlerted = null))
        assertTrue(due(spent = 75_000L, lastAlerted = null))
    }

    @Test
    fun `already alerted this month sends nothing`() {
        assertFalse(due(spent = 59_000L, lastAlerted = november))
    }

    @Test
    fun `a new month sends the alert again`() {
        assertTrue(due(spent = 48_000L, lastAlerted = october))
    }

    @Test
    fun `no budget means no alert`() {
        assertFalse(due(spent = 1_000_000L, lastAlerted = null, budget = null))
    }
}
