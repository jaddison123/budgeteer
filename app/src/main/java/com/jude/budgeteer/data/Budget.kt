package com.jude.budgeteer.data

import com.jude.budgeteer.data.local.Category
import java.time.YearMonth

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

/** How far through a budget or limit an alert reports. */
enum class AlertLevel(val percent: Int) {
    /** The early warning, at [ALERT_THRESHOLD_PERCENT]. */
    NEAR(ALERT_THRESHOLD_PERCENT),

    /** The whole budget or limit has been used. */
    REACHED(100),
}

/**
 * One notification to send: [category] is null for the overall monthly budget.
 * Amounts are minor units of the home currency.
 */
data class BudgetAlert(
    val category: Category?,
    val level: AlertLevel,
    val spentMinor: Long,
    val limitMinor: Long,
) {
    /** Whole percent of the budget or limit used. */
    val percent: Int get() = percentOf(spentMinor, limitMinor)

    /**
     * Keys recorded once this alert is sent. Reaching 100% also marks the 80% alert as
     * sent, so lowering spending afterwards (by editing an expense) can't trigger it late.
     */
    fun sentKeys(month: YearMonth): Set<String> =
        AlertLevel.entries.filter { it.percent <= level.percent }.map { alertKey(month, category, it) }.toSet()
}

/** Identifies one alert in one month, e.g. "2026-11:GROCERIES:80" or "2026-11:BUDGET:100". */
fun alertKey(month: YearMonth, category: Category?, level: AlertLevel): String =
    "$month:${category?.name ?: "BUDGET"}:${level.percent}"

/**
 * Alerts that should be sent now: the highest level reached for the budget and for each
 * category with a limit, unless that alert was already sent this month. Jumping straight
 * past 100% sends only the 100% alert, not both.
 */
fun alertsDue(summary: BudgetSummary, alreadySent: Set<String>, month: YearMonth): List<BudgetAlert> {
    val targets = buildList {
        summary.budgetMinor?.let { add(Triple<Category?, Long, Long>(null, summary.spentMinor, it)) }
        summary.categories.forEach { spend ->
            spend.limitMinor?.let { add(Triple<Category?, Long, Long>(spend.category, spend.spentMinor, it)) }
        }
    }
    return targets.mapNotNull { (category, spent, limit) ->
        val percent = percentOf(spent, limit)
        val level = AlertLevel.entries.lastOrNull { percent >= it.percent } ?: return@mapNotNull null
        BudgetAlert(category, level, spent, limit).takeIf { alertKey(month, category, level) !in alreadySent }
    }
}
