package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dashboard arithmetic: totals, remaining budget, percentages and the 80% warning rule. */
class BudgetSummaryTest {

    @Test
    fun `remaining is budget minus spending`() {
        val summary = summarise(mapOf(Category.RENT to 45_000, Category.GROCERIES to 5_000), 60_000, emptyMap())
        assertEquals(50_000, summary.spentMinor)
        assertEquals(10_000L, summary.remainingMinor)
        assertEquals(83, summary.percentOfBudget)
        assertFalse(summary.isOverBudget)
    }

    @Test
    fun `over budget gives a negative remainder`() {
        val summary = summarise(mapOf(Category.RENT to 62_310), 60_000, emptyMap())
        assertEquals(-2_310L, summary.remainingMinor)
        assertTrue(summary.isOverBudget)
        assertEquals(103, summary.percentOfBudget)
    }

    @Test
    fun `spending exactly the budget is not over it`() {
        val summary = summarise(mapOf(Category.RENT to 60_000), 60_000, emptyMap())
        assertEquals(0L, summary.remainingMinor)
        assertFalse(summary.isOverBudget)
        assertEquals(100, summary.percentOfBudget)
    }

    @Test
    fun `no budget means no remainder or percentage`() {
        val summary = summarise(mapOf(Category.SOCIAL to 1_000), null, emptyMap())
        assertNull(summary.remainingMinor)
        assertNull(summary.percentOfBudget)
        assertFalse(summary.isOverBudget)
    }

    @Test
    fun `warning starts at exactly 80 percent of a limit`() {
        val limits = mapOf(Category.GROCERIES to 10_000L, Category.SOCIAL to 10_000L, Category.TRANSPORT to 10_000L)
        val summary = summarise(
            mapOf(Category.GROCERIES to 7_999, Category.SOCIAL to 8_000, Category.TRANSPORT to 10_001),
            null,
            limits,
        )
        assertEquals(listOf(Category.TRANSPORT, Category.SOCIAL), summary.needsAttention.map { it.category })
        val transport = summary.categories.first { it.category == Category.TRANSPORT }
        assertTrue(transport.isOverLimit)
    }

    @Test
    fun `percentages round down so 79_9 percent does not warn`() {
        assertEquals(79, percentOf(7_999, 10_000))
        assertEquals(0, percentOf(5, 0))
    }

    @Test
    fun `categories without a limit never need attention and are sorted by spending`() {
        val summary = summarise(
            mapOf(Category.EATING_OUT to 500, Category.RENT to 40_000, Category.OTHER to 0),
            null,
            emptyMap(),
        )
        assertEquals(listOf(Category.RENT, Category.EATING_OUT), summary.categories.map { it.category })
        assertTrue(summary.needsAttention.isEmpty())
    }
}
