package com.jude.budgeteer.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

// One row per currency per day, so the table is also the rate history.
@Entity(tableName = "rates", primaryKeys = ["baseCode", "currencyCode", "date"])
data class RateEntity(
    val baseCode: String,
    val currencyCode: String,
    val date: LocalDate,
    val rate: BigDecimal, // 1 baseCode = rate currencyCode
    val providerUpdatedAt: Instant,
    val fetchedAt: Instant,
)

@Dao
interface RateDao {

    @Upsert
    suspend fun upsertAll(rates: List<RateEntity>)

    @Query(
        "SELECT * FROM rates WHERE baseCode = :base AND currencyCode = :code " +
            "ORDER BY date DESC LIMIT 1",
    )
    fun observeLatest(base: String, code: String): Flow<RateEntity?>

    @Query(
        "SELECT * FROM (SELECT * FROM rates WHERE baseCode = :base AND currencyCode = :code " +
            "ORDER BY date DESC LIMIT :limit) ORDER BY date ASC",
    )
    fun observeHistory(base: String, code: String, limit: Int): Flow<List<RateEntity>>

    @Query("SELECT DISTINCT currencyCode FROM rates WHERE baseCode = :base")
    fun observeCurrencyCodes(base: String): Flow<List<String>>

    @Query("SELECT * FROM rates WHERE baseCode = :base ORDER BY fetchedAt DESC LIMIT 1")
    suspend fun latestFetch(base: String): RateEntity?
}
