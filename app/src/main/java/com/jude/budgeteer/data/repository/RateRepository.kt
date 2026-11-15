package com.jude.budgeteer.data.repository

import android.database.SQLException
import com.jude.budgeteer.data.allSupportedCurrencyCodes
import com.jude.budgeteer.data.local.RateDao
import com.jude.budgeteer.data.local.RateEntity
import com.jude.budgeteer.data.remote.ExchangeRateApi
import com.jude.budgeteer.data.remote.InvalidRatesException
import com.jude.budgeteer.data.remote.validate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /** Nothing fetched because the provider has not published anything newer. */
    UP_TO_DATE,
    NO_CONNECTION,
    RATE_LIMITED,
    SERVER_ERROR,
    INVALID_RESPONSE,
    STORAGE_ERROR,
    ;

    /** True for outcomes the user should be told about. */
    val isFailure: Boolean get() = this != UPDATED && this != UP_TO_DATE
}

/**
 * Exchange rates. Room is the source of truth: the screens observe stored snapshots, and
 * [refresh] downloads new ones into Room. When the network fails, the last stored rates
 * remain visible, with their age, so the app keeps working offline.
 */
class RateRepository(
    private val api: ExchangeRateApi,
    private val dao: RateDao,
    private val clock: () -> Instant = Instant::now,
) {
    // Add and Currency can both ask for a refresh at once; one download is enough.
    private val refreshLock = Mutex()

    /**
     * Downloads the latest rates for [base] if that can produce anything new.
     * Without [force], nothing is fetched until the provider's announced next update time.
     * With [force] (the Refresh button), the only limit is one download per minute, which
     * stops repeated taps from hitting the provider's rate limit.
     */
    suspend fun refresh(base: String, force: Boolean = false): RefreshOutcome = refreshLock.withLock {
        val now = clock()
        val last = dao.latestFetch(base)
        if (last != null) {
            val fresh = if (force) {
                Duration.between(last.fetchedAt, now) < MIN_FORCED_INTERVAL
            } else {
                now.isBefore(last.nextUpdateAt)
            }
            if (fresh) return@withLock RefreshOutcome.UP_TO_DATE
        }
        try {
            val valid = api.latest(base).validate(requestedBase = base)
            val date = valid.providerUpdatedAt.atZone(ZoneOffset.UTC).toLocalDate()
            dao.upsertAll(
                valid.rates.map { (code, rate) ->
                    RateEntity(
                        baseCode = base,
                        currencyCode = code,
                        date = date,
                        rate = rate,
                        providerUpdatedAt = valid.providerUpdatedAt,
                        nextUpdateAt = valid.nextUpdateAt,
                        fetchedAt = now,
                    )
                },
            )
            RefreshOutcome.UPDATED
        } catch (e: IOException) {
            RefreshOutcome.NO_CONNECTION
        } catch (e: HttpException) {
            if (e.code() == HTTP_TOO_MANY_REQUESTS) RefreshOutcome.RATE_LIMITED else RefreshOutcome.SERVER_ERROR
        } catch (e: SerializationException) {
            RefreshOutcome.INVALID_RESPONSE
        } catch (e: InvalidRatesException) {
            RefreshOutcome.INVALID_RESPONSE
        } catch (e: SQLException) {
            RefreshOutcome.STORAGE_ERROR
        }
    }

    /** The newest stored rate from [base] to [code], or null if none was ever downloaded. */
    fun observeRate(base: String, code: String): Flow<RateQuote?> =
        if (base == code) {
            flowOf(null)
        } else {
            dao.observeLatest(base, code).map { it?.toQuote() }
        }

    /** Newest stored rate for every currency against [base], keyed by currency code. */
    suspend fun latestRates(base: String): Map<String, RateQuote> =
        dao.latestRatesFor(base).associate { it.currencyCode to it.toQuote() }

    /** Up to 30 daily snapshots for the pair, oldest first. */
    fun observeHistory(base: String, code: String): Flow<List<RateQuote>> =
        dao.observeHistory(base, code, HISTORY_DAYS).map { rows -> rows.map { it.toQuote() } }

    /**
     * Currencies the user can pick. Once rates have been downloaded this is exactly the set
     * the provider supports (plus [base]); before that, every currency the device knows, so
     * the user can still pick one and be told no rate is available yet.
     */
    fun observeCurrencies(base: String): Flow<List<String>> =
        dao.observeCurrencyCodes(base).map { codes ->
            if (codes.isEmpty()) allSupportedCurrencyCodes() else (codes + base).distinct().sorted()
        }

    private fun RateEntity.toQuote() = RateQuote(
        baseCode = baseCode,
        currencyCode = currencyCode,
        rate = rate,
        ratesFrom = providerUpdatedAt,
        checkedAt = fetchedAt,
    )

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HISTORY_DAYS = 30
        val MIN_FORCED_INTERVAL: Duration = Duration.ofMinutes(1)
    }
}
