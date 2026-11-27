package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetSummaryTest {

    @Test
    fun `remaining is budget minus spending`() {
        val summary = summarise(mapOf(Category.RENT to 45_000, Category.GROCERIES to 5_000), 60_000)
        assertEquals(50_000, summary.spentMinor)
        assertEquals(10_000L, summary.remainingMinor)
        assertEquals(83, summary.percentOfBudget)
        assertFalse(summary.isOverBudget)
    }

    @Test
    fun `over budget gives a negative remainder`() {
        val summary = summarise(mapOf(Category.RENT to 62_310), 60_000)
        assertEquals(-2_310L, summary.remainingMinor)
        assertTrue(summary.isOverBudget)
        assertEquals(103, summary.percentOfBudget)
    }

    @Test
    fun `spending exactly the budget is not over it`() {
        val summary = summarise(mapOf(Category.RENT to 60_000), 60_000)
        assertEquals(0L, summary.remainingMinor)
        assertFalse(summary.isOverBudget)
        assertEquals(100, summary.percentOfBudget)
    }

    @Test
    fun `no budget means no remainder or percentage`() {
        val summary = summarise(mapOf(Category.SOCIAL to 1_000), null)
        assertNull(summary.remainingMinor)
        assertNull(summary.percentOfBudget)
        assertFalse(summary.isOverBudget)
    }

    @Test
    fun `percentages round down and a zero budget gives 0`() {
        assertEquals(79, percentOf(7_999, 10_000))
        assertEquals(0, percentOf(5, 0))
    }

    @Test
    fun `categories are sorted by spending and empty ones are left out`() {
        val summary = summarise(
            mapOf(Category.EATING_OUT to 500, Category.RENT to 40_000, Category.OTHER to 0),
            null,
        )
        assertEquals(listOf(Category.RENT, Category.EATING_OUT), summary.categories.map { it.category })
        assertEquals(40_500, summary.spentMinor)
    }
}
