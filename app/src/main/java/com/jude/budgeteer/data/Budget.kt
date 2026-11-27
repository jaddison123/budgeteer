package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category

data class CategorySpend(
    val category: Category,
    val spentMinor: Long,
)

data class BudgetSummary(
    val spentMinor: Long,
    val budgetMinor: Long?,
    val categories: List<CategorySpend>,
) {
    val remainingMinor: Long? get() = budgetMinor?.let { it - spentMinor }
    val percentOfBudget: Int? get() = budgetMinor?.let { percentOf(spentMinor, it) }
    val isOverBudget: Boolean get() = budgetMinor != null && spentMinor > budgetMinor
}

fun summarise(totals: Map<Category, Long>, budgetMinor: Long?): BudgetSummary =
    BudgetSummary(
        spentMinor = totals.values.sum(),
        budgetMinor = budgetMinor,
        categories = totals
            .filterValues { it > 0 }
            .map { (category, spent) -> CategorySpend(category, spent) }
            .sortedByDescending { it.spentMinor },
    )

// Rounds down so the progress bar never shows more than was actually spent.
fun percentOf(part: Long, whole: Long): Int =
    if (whole <= 0) 0 else (part * 100 / whole).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
