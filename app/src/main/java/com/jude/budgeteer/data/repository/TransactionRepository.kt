package com.jude.budgeteer.data.repository

import android.database.SQLException
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionDao
import com.jude.budgeteer.data.local.TransactionEntity
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * Reads and writes expenses. Writes return [Result] so a database failure becomes a
 * message in the UI rather than a crash. Reads are Flows straight from Room; callers
 * handle their errors with `catch`.
 *
 * At this stage every expense is in [homeCurrency], so the converted amount equals the
 * original and the rate is 1. Foreign currencies are added with the rates API.
 */
class TransactionRepository(
    private val dao: TransactionDao,
    private val homeCurrency: String,
    private val now: () -> Instant = Instant::now,
) {
    /** The currency new expenses are entered and totalled in. */
    val currencyCode: String get() = homeCurrency

    /** Expenses dated within [month], newest first. */
    fun observeMonth(month: YearMonth): Flow<List<TransactionEntity>> =
        dao.observeBetween(month.atDay(1), month.atEndOfMonth())

    /** One expense, or null if it does not exist (for example, after deletion). */
    fun observe(id: Long): Flow<TransactionEntity?> = dao.observeById(id)

    /** Saves a new expense and returns its id. */
    suspend fun add(
        amountMinor: Long,
        category: Category,
        date: LocalDate,
        note: String?,
    ): Result<Long> = databaseCall {
        dao.insert(
            TransactionEntity(
                amountMinor = amountMinor,
                currencyCode = homeCurrency,
                convertedAmountMinor = amountMinor,
                homeCurrencyCode = homeCurrency,
                rateUsed = BigDecimal.ONE,
                category = category,
                date = date,
                note = note,
                createdAt = now(),
            ),
        )
    }

    /** Saves edits to [existing], keeping its id and creation time. */
    suspend fun update(
        existing: TransactionEntity,
        amountMinor: Long,
        category: Category,
        date: LocalDate,
        note: String?,
    ): Result<Unit> = databaseCall {
        dao.update(
            existing.copy(
                amountMinor = amountMinor,
                convertedAmountMinor = amountMinor,
                category = category,
                date = date,
                note = note,
            ),
        )
    }

    /** Deletes the expense with [id]. */
    suspend fun delete(id: Long): Result<Unit> = databaseCall { dao.deleteById(id) }

    // Only SQLException is caught: catching everything (as runCatching does) would also
    // swallow coroutine cancellation and hide programming errors.
    private inline fun <T> databaseCall(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: SQLException) {
            Result.failure(e)
        }
}
