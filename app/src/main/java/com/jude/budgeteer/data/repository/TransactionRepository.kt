package com.jude.budgeteer.data.repository

import android.database.SQLException
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.convertToHome
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionDao
import com.jude.budgeteer.data.local.TransactionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class MissingRateException : Exception("No exchange rate for this currency")

class TransactionRepository(
    private val dao: TransactionDao,
    private val now: () -> Instant = { Instant.now() },
) {
    fun observeCategoryTotals(month: YearMonth): Flow<Map<Category, Long>> =
        dao.observeCategoryTotals(month.atDay(1), month.atEndOfMonth())
            .map { rows -> rows.associate { it.category to it.totalMinor } }

    fun observeMonth(month: YearMonth): Flow<List<TransactionEntity>> =
        dao.observeBetween(month.atDay(1), month.atEndOfMonth())

    fun observe(id: Long): Flow<TransactionEntity?> = dao.observeById(id)

    // quote must be the rate shown in the preview, so the saved amount matches it.
    suspend fun add(
        amountMinor: Long,
        currencyCode: String,
        quote: RateQuote?,
        category: Category,
        date: LocalDate,
        note: String?,
    ): Result<Long> {
        val (rate, ratesFrom) = findRate(currencyCode, quote) ?: return Result.failure(MissingRateException())
        val transaction = TransactionEntity(
            amountMinor = amountMinor,
            currencyCode = currencyCode,
            convertedAmountMinor = convertToHome(amountMinor, currencyCode, HOME_CURRENCY, rate),
            homeCurrencyCode = HOME_CURRENCY,
            rateUsed = rate,
            rateUpdatedAt = ratesFrom,
            category = category,
            date = date,
            note = note,
            createdAt = now(),
        )
        return try {
            Result.success(dao.insert(transaction))
        } catch (e: SQLException) {
            Result.failure(e)
        }
    }

    // Keeps the original rate if the currency didn't change, so fixing a typo
    // doesn't change an old total.
    suspend fun update(
        existing: TransactionEntity,
        amountMinor: Long,
        currencyCode: String,
        quote: RateQuote?,
        category: Category,
        date: LocalDate,
        note: String?,
    ): Result<Unit> {
        val (rate, ratesFrom) = if (currencyCode == existing.currencyCode) {
            existing.rateUsed to existing.rateUpdatedAt
        } else {
            findRate(currencyCode, quote) ?: return Result.failure(MissingRateException())
        }
        val updated = existing.copy(
            amountMinor = amountMinor,
            currencyCode = currencyCode,
            convertedAmountMinor = convertToHome(amountMinor, currencyCode, HOME_CURRENCY, rate),
            homeCurrencyCode = HOME_CURRENCY,
            rateUsed = rate,
            rateUpdatedAt = ratesFrom,
            category = category,
            date = date,
            note = note,
        )
        return try {
            dao.update(updated)
            Result.success(Unit)
        } catch (e: SQLException) {
            Result.failure(e)
        }
    }

    suspend fun delete(id: Long): Result<Unit> {
        return try {
            dao.deleteById(id)
            Result.success(Unit)
        } catch (e: SQLException) {
            Result.failure(e)
        }
    }

    // Null means no usable rate, in which case we refuse to save rather than guess.
    private fun findRate(currencyCode: String, quote: RateQuote?): Pair<BigDecimal, Instant?>? {
        if (currencyCode == HOME_CURRENCY) return BigDecimal.ONE to null
        if (quote == null || quote.baseCode != HOME_CURRENCY || quote.currencyCode != currencyCode) return null
        return quote.rate to quote.ratesFrom
    }
}
