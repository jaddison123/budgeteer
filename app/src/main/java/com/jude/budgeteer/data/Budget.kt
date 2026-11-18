package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category
import java.time.YearMonth

const val ALERT_THRESHOLD_PERCENT = 80

data class CategorySpend(
    val category: Category,
    val spentMinor: Long,
    val limitMinor: Long?,
) {
    val percentOfLimit: Int? get() = limitMinor?.let { percentOf(spentMinor, it) }
    val isOverLimit: Boolean get() = limitMinor != null && spentMinor > limitMinor
    val needsAttention: Boolean get() = (percentOfLimit ?: 0) >= ALERT_THRESHOLD_PERCENT
}

data class BudgetSummary(
    val spentMinor: Long,
    val budgetMinor: Long?,
    val categories: List<CategorySpend>,
) {
    val remainingMinor: Long? get() = budgetMinor?.let { it - spentMinor }
    val percentOfBudget: Int? get() = budgetMinor?.let { percentOf(spentMinor, it) }
    val isOverBudget: Boolean get() = budgetMinor != null && spentMinor > budgetMinor
    val needsAttention: List<CategorySpend>
        get() = categories.filter { it.needsAttention }.sortedByDescending { it.percentOfLimit }
}

fun summarise(totals: Map<Category, Long>, budgetMinor: Long?, limits: Map<Category, Long>): BudgetSummary =
    BudgetSummary(
        spentMinor = totals.values.sum(),
        budgetMinor = budgetMinor,
        categories = totals
            .filterValues { it > 0 }
            .map { (category, spent) -> CategorySpend(category, spent, limits[category]) }
            .sortedByDescending { it.spentMinor },
    )

// Rounds down so 79.9% doesn't count as 80%.
fun percentOf(part: Long, whole: Long): Int =
    if (whole <= 0) 0 else (part * 100 / whole).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

// Storing only the last alerted month is enough for "once a month".
fun shouldSendBudgetAlert(summary: BudgetSummary, month: YearMonth, lastAlertedMonth: YearMonth?): Boolean {
    val percent = summary.percentOfBudget ?: return false
    return percent >= ALERT_THRESHOLD_PERCENT && month != lastAlertedMonth
}
