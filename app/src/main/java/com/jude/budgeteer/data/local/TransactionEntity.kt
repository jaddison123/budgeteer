package com.jude.budgeteer.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Spending categories. Fixed so budgets and charts can rely on a known set. */
enum class Category {
    RENT,
    GROCERIES,
    EATING_OUT,
    TRANSPORT,
    COURSE_MATERIALS,
    SOCIAL,
    SUBSCRIPTIONS,
    OTHER,
}

/**
 * One expense. Both the amount as entered and its value in the home currency are stored,
 * together with the rate used, so totals for past months never change when rates move.
 * Amounts are minor units (pence, cents) because floating point cannot represent money exactly.
 */
@Entity(tableName = "transactions", indices = [Index("date")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountMinor: Long,
    val currencyCode: String,
    val convertedAmountMinor: Long,
    val homeCurrencyCode: String,
    /**
     * The rate exactly as quoted: one unit of [homeCurrencyCode] buys this many units of
     * [currencyCode]. Kept as quoted rather than inverted, because inverting would add a
     * rounding error before any conversion happens. 1 when both currencies are the same.
     */
    val rateUsed: BigDecimal,
    /** When the provider published [rateUsed]; null for home-currency expenses. */
    val rateUpdatedAt: Instant? = null,
    val category: Category,
    val date: LocalDate,
    val note: String?,
    /** Orders expenses within the same day, newest first. */
    val createdAt: Instant,
)
