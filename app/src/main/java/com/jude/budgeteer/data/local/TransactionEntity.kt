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
    /** Units of home currency per one unit of [currencyCode]. */
    val rateUsed: BigDecimal,
    val category: Category,
    val date: LocalDate,
    val note: String?,
    /** Orders expenses within the same day, newest first. */
    val createdAt: Instant,
)
