package com.jude.budgeteer.data.repository

import android.database.SQLException
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.allSupportedCurrencyCodes
import com.jude.budgeteer.data.local.RateDao
import com.jude.budgeteer.data.local.RateEntity
import com.jude.budgeteer.data.remote.ExchangeRateApi
import com.jude.budgeteer.data.remote.InvalidRatesException
import com.jude.budgeteer.data.remote.validate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

// checkedAt is null when the rate comes from a saved expense rather than a download.
data class RateQuote(
    val baseCode: String,
    val currencyCode: String,
    val rate: BigDecimal,
    val ratesFrom: Instant,
    val checkedAt: Instant?,
)

enum class RefreshOutcome { UPDATED, OFFLINE, FAILED }

private const val HISTORY_DAYS = 30
private val MAX_AGE: Duration = Duration.ofHours(12)

class RateRepository(
    private val api: ExchangeRateApi,
    private val dao: RateDao,
    private val clock: () -> Instant = { Instant.now() },
) {
    // Returns null if the stored rates are recent enough.
    suspend fun refreshIfStale(): RefreshOutcome? {
        val last = dao.latestFetch(HOME_CURRENCY)
        if (last != null && Duration.between(last.fetchedAt, clock()) < MAX_AGE) return null
        return refresh()
    }

    suspend fun refresh(): RefreshOutcome {
        try {
            val valid = api.latest(HOME_CURRENCY).validate(HOME_CURRENCY)
            val date = valid.providerUpdatedAt.atZone(ZoneOffset.UTC).toLocalDate()
            val now = clock()
            val rows = valid.rates.map { (code, rate) ->
                RateEntity(HOME_CURRENCY, code, date, rate, valid.providerUpdatedAt, now)
            }
            dao.upsertAll(rows)
            return RefreshOutcome.UPDATED
        } catch (e: IOException) {
            return RefreshOutcome.OFFLINE
        } catch (e: HttpException) {
            return RefreshOutcome.FAILED
        } catch (e: SerializationException) {
            return RefreshOutcome.FAILED
        } catch (e: InvalidRatesException) {
            return RefreshOutcome.FAILED
        } catch (e: SQLException) {
            return RefreshOutcome.FAILED
        }
    }

    fun observeRate(code: String): Flow<RateQuote?> {
        if (code == HOME_CURRENCY) return flowOf(null)
        return dao.observeLatest(HOME_CURRENCY, code).map { it?.toQuote() }
    }

    fun observeHistory(code: String): Flow<List<RateQuote>> =
        dao.observeHistory(HOME_CURRENCY, code, HISTORY_DAYS).map { rows -> rows.map { it.toQuote() } }

    // Before the first download, offer every currency so the user can still pick one.
    fun observeCurrencies(): Flow<List<String>> =
        dao.observeCurrencyCodes(HOME_CURRENCY).map { codes ->
            if (codes.isEmpty()) allSupportedCurrencyCodes() else (codes + HOME_CURRENCY).distinct().sorted()
        }

    private fun RateEntity.toQuote() = RateQuote(baseCode, currencyCode, rate, providerUpdatedAt, fetchedAt)
}
