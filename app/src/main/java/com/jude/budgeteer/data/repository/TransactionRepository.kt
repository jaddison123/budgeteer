package com.jude.budgeteer.data.repository

import android.database.SQLException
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

/** Returned (inside a failed [Result]) when a foreign expense is saved without a usable rate. */
class MissingRateException : Exception("No exchange rate for this currency")

/**
 * Reads and writes expenses and works out their home-currency value. Writes return [Result]
 * so a failure becomes a message in the UI rather than a crash. Reads are Flows straight
 * from Room; callers handle their errors with `catch`.
 */
class TransactionRepository(
    private val dao: TransactionDao,
    /** Reads the current home currency; it can change in Settings. */
    private val homeCurrency: suspend () -> String,
    private val now: () -> Instant = Instant::now,
) {
    /** Home-currency spending per category in [month]; categories with none are absent. */
    fun observeCategoryTotals(month: YearMonth): Flow<Map<Category, Long>> =
        dao.observeCategoryTotals(month.atDay(1), month.atEndOfMonth())
            .map { rows -> rows.associate { it.category to it.totalMinor } }

    /** Expenses dated within [month], newest first. */
    fun observeMonth(month: YearMonth): Flow<List<TransactionEntity>> =
        dao.observeBetween(month.atDay(1), month.atEndOfMonth())

    /** Total home-currency spending on expenses dated between [start] and [end] inclusive. */
    suspend fun totalBetween(start: LocalDate, end: LocalDate): Long = dao.totalBetween(start, end)

    /** One expense, or null if it does not exist (for example, after deletion). */
    fun observe(id: Long): Flow<TransactionEntity?> = dao.observeById(id)

    /**
     * Saves a new expense and returns its id. For a foreign currency, [quote] must be the
     * rate the user was shown, so the stored converted amount matches the preview exactly.
     */
    suspend fun add(
        amountMinor: Long,
        currencyCode: String,
        quote: RateQuote?,
        category: Category,
        date: LocalDate,
        note: String?,
    ): Result<Long> {
        val conversion = conversionFor(amountMinor, currencyCode, quote, homeCurrency())
            ?: return Result.failure(MissingRateException())
        return databaseCall {
            dao.insert(
                TransactionEntity(
                    amountMinor = amountMinor,
                    currencyCode = currencyCode,
                    convertedAmountMinor = conversion.amountMinor,
                    homeCurrencyCode = conversion.homeCurrency,
                    rateUsed = conversion.rate,
                    rateUpdatedAt = conversion.ratesFrom,
                    category = category,
                    date = date,
                    note = note,
                    createdAt = now(),
                ),
            )
        }
    }

    /**
     * Saves edits to [existing]. If the currency is unchanged its original rate is kept, so
     * fixing a typo never silently changes a past total; [quote] is only used when the
     * currency itself changes.
     */
    suspend fun update(
        existing: TransactionEntity,
        amountMinor: Long,
        currencyCode: String,
        quote: RateQuote?,
        category: Category,
        date: LocalDate,
        note: String?,
    ): Result<Unit> {
        val conversion = if (currencyCode == existing.currencyCode) {
            Conversion(
                amountMinor = if (currencyCode == existing.homeCurrencyCode) {
                    amountMinor
                } else {
                    convertToHome(amountMinor, currencyCode, existing.homeCurrencyCode, existing.rateUsed)
                },
                rate = existing.rateUsed,
                ratesFrom = existing.rateUpdatedAt,
                homeCurrency = existing.homeCurrencyCode,
            )
        } else {
            conversionFor(amountMinor, currencyCode, quote, homeCurrency())
                ?: return Result.failure(MissingRateException())
        }
        return databaseCall {
            dao.update(
                existing.copy(
                    amountMinor = amountMinor,
                    currencyCode = currencyCode,
                    convertedAmountMinor = conversion.amountMinor,
                    homeCurrencyCode = conversion.homeCurrency,
                    rateUsed = conversion.rate,
                    rateUpdatedAt = conversion.ratesFrom,
                    category = category,
                    date = date,
                    note = note,
                ),
            )
        }
    }

    /** Deletes the expense with [id]. */
    suspend fun delete(id: Long): Result<Unit> = databaseCall { dao.deleteById(id) }

    private data class Conversion(
        val amountMinor: Long,
        val rate: BigDecimal,
        val ratesFrom: Instant?,
        val homeCurrency: String,
    )

    // Null when a foreign currency has no matching quote: the app never guesses a rate.
    // The base check also catches a quote from before the home currency was changed.
    private fun conversionFor(amountMinor: Long, currencyCode: String, quote: RateQuote?, home: String): Conversion? {
        if (currencyCode == home) {
            return Conversion(amountMinor, BigDecimal.ONE, null, home)
        }
        if (quote == null || quote.baseCode != home || quote.currencyCode != currencyCode) return null
        return Conversion(
            amountMinor = convertToHome(amountMinor, currencyCode, home, quote.rate),
            rate = quote.rate,
            ratesFrom = quote.ratesFrom,
            homeCurrency = home,
        )
    }

    // Only SQLException is caught: catching everything (as runCatching does) would also
    // swallow coroutine cancellation and hide programming errors.
    private inline fun <T> databaseCall(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: SQLException) {
            Result.failure(e)
        }
}
