package com.jude.budgeteer

import com.jude.budgeteer.data.local.CategoryTotal
import com.jude.budgeteer.data.local.RateDao
import com.jude.budgeteer.data.local.RateEntity
import com.jude.budgeteer.data.local.TransactionDao
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.data.remote.ExchangeRateApi
import com.jude.budgeteer.data.remote.RatesResponse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.time.LocalDate

/**
 * In-memory stand-in for Room's transaction table. Reads are Flows over a StateFlow, so
 * ViewModels see writes immediately, as they would with Room.
 */
class FakeTransactionDao : TransactionDao {
    /** Current table contents; tests may also set this directly. */
    val rows = MutableStateFlow<List<TransactionEntity>>(emptyList())
    private var nextId = 1L

    private fun between(start: LocalDate, end: LocalDate) =
        rows.value.filter { it.date in start..end }

    override fun observeBetween(start: LocalDate, end: LocalDate): Flow<List<TransactionEntity>> =
        rows.map { all ->
            all.filter { it.date in start..end }
                .sortedWith(compareByDescending<TransactionEntity> { it.date }.thenByDescending { it.createdAt })
        }

    override fun observeCategoryTotals(start: LocalDate, end: LocalDate): Flow<List<CategoryTotal>> =
        rows.map { all ->
            all.filter { it.date in start..end }
                .groupBy { it.category }
                .map { (category, items) -> CategoryTotal(category, items.sumOf { it.convertedAmountMinor }) }
        }

    override suspend fun totalBetween(start: LocalDate, end: LocalDate): Long =
        between(start, end).sumOf { it.convertedAmountMinor }

    override suspend fun getAll(): List<TransactionEntity> = rows.value

    override suspend fun updateAll(transactions: List<TransactionEntity>) = transactions.forEach { update(it) }

    override fun observeById(id: Long): Flow<TransactionEntity?> = rows.map { all -> all.firstOrNull { it.id == id } }

    override suspend fun insert(transaction: TransactionEntity): Long {
        val id = nextId++
        rows.update { it + transaction.copy(id = id) }
        return id
    }

    override suspend fun update(transaction: TransactionEntity) =
        rows.update { all -> all.map { if (it.id == transaction.id) transaction else it } }

    override suspend fun deleteById(id: Long) = rows.update { all -> all.filterNot { it.id == id } }
}

/** In-memory stand-in for Room's rates table. */
class FakeRateDao : RateDao {
    /** Current table contents; tests may also set this directly. */
    val rows = MutableStateFlow<List<RateEntity>>(emptyList())

    override suspend fun upsertAll(rates: List<RateEntity>) = rows.update { existing ->
        existing.filterNot { old ->
            rates.any { it.baseCode == old.baseCode && it.currencyCode == old.currencyCode && it.date == old.date }
        } + rates
    }

    override fun observeLatest(base: String, code: String): Flow<RateEntity?> =
        rows.map { all -> all.filter { it.baseCode == base && it.currencyCode == code }.maxByOrNull { it.date } }

    override fun observeHistory(base: String, code: String, limit: Int): Flow<List<RateEntity>> =
        rows.map { all ->
            all.filter { it.baseCode == base && it.currencyCode == code }.sortedBy { it.date }.takeLast(limit)
        }

    override fun observeCurrencyCodes(base: String): Flow<List<String>> =
        rows.map { all -> all.filter { it.baseCode == base }.map { it.currencyCode }.distinct() }

    override suspend fun latestRatesFor(base: String): List<RateEntity> =
        rows.value.filter { it.baseCode == base }.groupBy { it.currencyCode }.map { (_, list) -> list.maxBy { it.date } }

    override suspend fun latestFetch(base: String): RateEntity? =
        rows.value.filter { it.baseCode == base }.maxByOrNull { it.fetchedAt }
}

/** Rates API that returns [response] if set, and otherwise behaves as if offline. */
class FakeExchangeRateApi(var response: RatesResponse? = null) : ExchangeRateApi {
    /** Number of requests made, to check when the app does or doesn't go to the network. */
    var calls = 0
        private set

    override suspend fun latest(base: String): RatesResponse {
        calls++
        return response ?: throw IOException("offline")
    }
}
