package com.jude.budgeteer.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * One exchange rate on one day. Keyed by day so repeated fetches on the same day replace
 * each other, leaving exactly one snapshot per day; those snapshots are the rate history.
 */
@Entity(tableName = "rates", primaryKeys = ["baseCode", "currencyCode", "date"])
data class RateEntity(
    val baseCode: String,
    val currencyCode: String,
    /** The provider's publication date in UTC. */
    val date: LocalDate,
    /** One unit of [baseCode] buys this many units of [currencyCode]. */
    val rate: BigDecimal,
    val providerUpdatedAt: Instant,
    /** The provider publishes nothing new before this time, so fetching earlier is wasted. */
    val nextUpdateAt: Instant,
    /** When this app last downloaded the snapshot. */
    val fetchedAt: Instant,
)

/** Queries for the `rates` table. */
@Dao
interface RateDao {

    /** Inserts or replaces a whole download in one transaction. */
    @Upsert
    suspend fun upsertAll(rates: List<RateEntity>)

    /** The newest stored rate for a currency pair, or null if none was ever downloaded. */
    @Query(
        "SELECT * FROM rates WHERE baseCode = :base AND currencyCode = :code " +
            "ORDER BY date DESC LIMIT 1",
    )
    fun observeLatest(base: String, code: String): Flow<RateEntity?>

    /** Up to [limit] most recent daily snapshots for a pair, oldest first for charting. */
    @Query(
        "SELECT * FROM (SELECT * FROM rates WHERE baseCode = :base AND currencyCode = :code " +
            "ORDER BY date DESC LIMIT :limit) ORDER BY date ASC",
    )
    fun observeHistory(base: String, code: String, limit: Int): Flow<List<RateEntity>>

    /** Every currency we have ever stored a rate for against [base]. */
    @Query("SELECT DISTINCT currencyCode FROM rates WHERE baseCode = :base")
    fun observeCurrencyCodes(base: String): Flow<List<String>>

    /** For each currency, its newest stored rate against [base]. */
    @Query(
        "SELECT r.* FROM rates r JOIN (SELECT currencyCode, MAX(date) AS latest FROM rates " +
            "WHERE baseCode = :base GROUP BY currencyCode) m " +
            "ON r.currencyCode = m.currencyCode AND r.date = m.latest WHERE r.baseCode = :base",
    )
    suspend fun latestRatesFor(base: String): List<RateEntity>

    /** The most recently downloaded row for [base]; used to decide whether to fetch again. */
    @Query("SELECT * FROM rates WHERE baseCode = :base ORDER BY fetchedAt DESC LIMIT 1")
    suspend fun latestFetch(base: String): RateEntity?
}
