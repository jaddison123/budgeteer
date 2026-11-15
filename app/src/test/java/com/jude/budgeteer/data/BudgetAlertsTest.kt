package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/** Which budget alerts are due, and how sent alerts are remembered. */
class BudgetAlertsTest {

    private val november = YearMonth.of(2026, 11)

    private fun due(
        totals: Map<Category, Long>,
        budget: Long? = null,
        limits: Map<Category, Long> = emptyMap(),
        sent: Set<String> = emptySet(),
        month: YearMonth = november,
    ) = alertsDue(summarise(totals, budget, limits), sent, month)

    @Test
    fun `nothing is due below 80 percent`() {
        assertTrue(due(mapOf(Category.RENT to 47_999L), budget = 60_000L).isEmpty())
    }

    @Test
    fun `80 percent of the budget sends the near alert`() {
        val alerts = due(mapOf(Category.RENT to 48_000L), budget = 60_000L)
        assertEquals(listOf(BudgetAlert(null, AlertLevel.NEAR, 48_000L, 60_000L)), alerts)
        assertEquals(80, alerts.single().percent)
    }

    @Test
    fun `jumping past 100 percent sends only the 100 percent alert`() {
        val alerts = due(mapOf(Category.GROCERIES to 25_000L), limits = mapOf(Category.GROCERIES to 20_000L))
        assertEquals(listOf(AlertLevel.REACHED), alerts.map { it.level })
    }

    @Test
    fun `an alert is not sent twice in the same month`() {
        val sent = setOf(alertKey(november, null, AlertLevel.NEAR))
        assertTrue(due(mapOf(Category.RENT to 50_000L), budget = 60_000L, sent = sent).isEmpty())
    }

    @Test
    fun `after the near alert the 100 percent alert can still follow`() {
        val sent = setOf(alertKey(november, null, AlertLevel.NEAR))
        val alerts = due(mapOf(Category.RENT to 60_000L), budget = 60_000L, sent = sent)
        assertEquals(listOf(AlertLevel.REACHED), alerts.map { it.level })
    }

    @Test
    fun `a new month starts fresh`() {
        val sentInOctober = setOf(alertKey(YearMonth.of(2026, 10), null, AlertLevel.NEAR))
        assertEquals(1, due(mapOf(Category.RENT to 50_000L), budget = 60_000L, sent = sentInOctober).size)
    }

    @Test
    fun `categories without a limit never alert`() {
        assertTrue(due(mapOf(Category.SOCIAL to 1_000_000L)).isEmpty())
    }

    @Test
    fun `budget and categories are checked independently`() {
        val alerts = due(
            totals = mapOf(Category.GROCERIES to 18_000L, Category.RENT to 32_000L),
            budget = 60_000L,
            limits = mapOf(Category.GROCERIES to 20_000L),
        )
        assertEquals(listOf<Category?>(null, Category.GROCERIES), alerts.map { it.category })
    }

    @Test
    fun `sending the 100 percent alert also marks the 80 percent one as sent`() {
        val alert = BudgetAlert(Category.GROCERIES, AlertLevel.REACHED, 21_000L, 20_000L)
        assertEquals(
            setOf("2026-11:GROCERIES:80", "2026-11:GROCERIES:100"),
            alert.sentKeys(november),
        )
    }
}
