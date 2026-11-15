package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category

/**
 * Share of a budget or limit, in percent, at which the user is warned. Used by both the
 * dashboard and the budget notifications so they always agree.
 */
const val ALERT_THRESHOLD_PERCENT = 80

/** Spending in one category this month, with its optional limit. Amounts in home minor units. */
data class CategorySpend(
    val category: Category,
    val spentMinor: Long,
    val limitMinor: Long?,
) {
    /** Whole percent of the limit used, or null when there is no limit. */
    val percentOfLimit: Int? get() = limitMinor?.let { percentOf(spentMinor, it) }

    /** True once spending is strictly above the limit. */
    val isOverLimit: Boolean get() = limitMinor != null && spentMinor > limitMinor

    /** True at or above [ALERT_THRESHOLD_PERCENT] of the limit. */
    val needsAttention: Boolean get() = (percentOfLimit ?: 0) >= ALERT_THRESHOLD_PERCENT
}

/** A month's spending against the budget and category limits. */
data class BudgetSummary(
    val spentMinor: Long,
    val budgetMinor: Long?,
    /** Categories with any spending, largest first. */
    val categories: List<CategorySpend>,
) {
    /** Budget minus spending; negative when over budget. Null when no budget is set. */
    val remainingMinor: Long? get() = budgetMinor?.let { it - spentMinor }

    /** Whole percent of the budget used, or null when no budget is set. */
    val percentOfBudget: Int? get() = budgetMinor?.let { percentOf(spentMinor, it) }

    /** True once spending is strictly above the budget. */
    val isOverBudget: Boolean get() = budgetMinor != null && spentMinor > budgetMinor

    /** Categories at or over the warning threshold, most used first. */
    val needsAttention: List<CategorySpend>
        get() = categories.filter { it.needsAttention }.sortedByDescending { it.percentOfLimit }
}

/** Builds a [BudgetSummary] from per-category totals and the user's settings. */
fun summarise(totals: Map<Category, Long>, budgetMinor: Long?, limits: Map<Category, Long>): BudgetSummary =
    BudgetSummary(
        spentMinor = totals.values.sum(),
        budgetMinor = budgetMinor,
        categories = totals
            .filterValues { it > 0 }
            .map { (category, spent) -> CategorySpend(category, spent, limits[category]) }
            .sortedByDescending { it.spentMinor },
    )

/**
 * Whole percent of [whole] that [part] represents. Rounded down so 79.9% is never reported
 * as 80%, which would trigger a warning early. Integer maths keeps it exact.
 */
fun percentOf(part: Long, whole: Long): Int =
    if (whole <= 0) 0 else (part * 100 / whole).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
