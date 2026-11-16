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

/**
 * A rate as shown to the user and saved with an expense.
 * [checkedAt] is when the app downloaded it; null for a rate taken from a saved expense.
 */
data class RateQuote(
    val baseCode: String,
    val currencyCode: String,
    /** One unit of [baseCode] buys this many units of [currencyCode]. */
    val rate: BigDecimal,
    /** When the provider published the rate; this is what "Rates from …" describes. */
    val ratesFrom: Instant,
    val checkedAt: Instant?,
)

/** What happened when the app tried to download rates. */
enum class RefreshOutcome {
    UPDATED,

    /** No network connection; the stored rates are still used. */
    OFFLINE,

    /** The server failed, refused, sent unusable data, or the rates couldn't be stored. */
    FAILED,
}

/**
 * Exchange rates against [HOME_CURRENCY]. Room is the source of truth: the screens observe
 * stored snapshots, and [refresh] downloads new ones into Room. When the network fails, the
 * last stored rates remain visible, with their age, so the app keeps working offline.
 */
class RateRepository(
    private val api: ExchangeRateApi,
    private val dao: RateDao,
    private val clock: () -> Instant = Instant::now,
) {
    /**
     * Downloads rates only if none are stored or the newest are older than [MAX_AGE].
     * Returns null when nothing needed downloading. Used when a screen opens, when a foreign
     * currency is picked and by the daily job, so they don't each hit the network.
     */
    suspend fun refreshIfStale(): RefreshOutcome? {
        val last = dao.latestFetch(HOME_CURRENCY)
        if (last != null && Duration.between(last.fetchedAt, clock()) < MAX_AGE) return null
        return refresh()
    }

    /** Downloads the latest rates now and stores them as today's snapshot. */
    suspend fun refresh(): RefreshOutcome =
        try {
            val valid = api.latest(HOME_CURRENCY).validate(requestedBase = HOME_CURRENCY)
            val date = valid.providerUpdatedAt.atZone(ZoneOffset.UTC).toLocalDate()
            val now = clock()
            dao.upsertAll(
                valid.rates.map { (code, rate) ->
                    RateEntity(
                        baseCode = HOME_CURRENCY,
                        currencyCode = code,
                        date = date,
                        rate = rate,
                        providerUpdatedAt = valid.providerUpdatedAt,
                        fetchedAt = now,
                    )
                },
            )
            RefreshOutcome.UPDATED
        } catch (e: IOException) {
            RefreshOutcome.OFFLINE
        } catch (e: HttpException) {
            RefreshOutcome.FAILED
        } catch (e: SerializationException) {
            RefreshOutcome.FAILED
        } catch (e: InvalidRatesException) {
            RefreshOutcome.FAILED
        } catch (e: SQLException) {
            RefreshOutcome.FAILED
        }

    /** The newest stored rate from the home currency to [code], or null if none was ever downloaded. */
    fun observeRate(code: String): Flow<RateQuote?> =
        if (code == HOME_CURRENCY) {
            flowOf(null)
        } else {
            dao.observeLatest(HOME_CURRENCY, code).map { it?.toQuote() }
        }

    /** Up to 30 daily snapshots for [code], oldest first. */
    fun observeHistory(code: String): Flow<List<RateQuote>> =
        dao.observeHistory(HOME_CURRENCY, code, HISTORY_DAYS).map { rows -> rows.map { it.toQuote() } }

    /**
     * Currencies the user can pick. Once rates have been downloaded this is exactly the set
     * the provider supports (plus the home currency); before that, every currency the device
     * knows, so the user can still pick one and be told no rate is available yet.
     */
    fun observeCurrencies(): Flow<List<String>> =
        dao.observeCurrencyCodes(HOME_CURRENCY).map { codes ->
            if (codes.isEmpty()) allSupportedCurrencyCodes() else (codes + HOME_CURRENCY).distinct().sorted()
        }

    private fun RateEntity.toQuote() = RateQuote(
        baseCode = baseCode,
        currencyCode = currencyCode,
        rate = rate,
        ratesFrom = providerUpdatedAt,
        checkedAt = fetchedAt,
    )

    private companion object {
        const val HISTORY_DAYS = 30

        // The provider publishes new rates about once a day; 12 hours keeps rates no more
        // than half a day behind without downloading on every screen visit.
        val MAX_AGE: Duration = Duration.ofHours(12)
    }
}
