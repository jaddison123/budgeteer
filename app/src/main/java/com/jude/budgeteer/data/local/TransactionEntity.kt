package com.jude.budgeteer.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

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

// Keeps the GBP amount and the rate used, so old totals don't change when rates move.
@Entity(tableName = "transactions", indices = [Index("date")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountMinor: Long,
    val currencyCode: String,
    val convertedAmountMinor: Long,
    val homeCurrencyCode: String,
    val rateUsed: BigDecimal, // 1 home = rateUsed foreign, 1 for GBP expenses
    val rateUpdatedAt: Instant? = null,
    val category: Category,
    val date: LocalDate,
    val note: String?,
    val createdAt: Instant,
)
