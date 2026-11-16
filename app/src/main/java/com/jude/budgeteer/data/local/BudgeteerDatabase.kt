package com.jude.budgeteer.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** The app's single Room database; the source of truth for everything the UI shows. */
@Database(
    entities = [TransactionEntity::class, RateEntity::class],
    version = 3,
    exportSchema = true,
    // v2 adds the rates table and transactions.rateUpdatedAt; both are pure additions, so
    // Room can generate the migration. v3 drops rates.nextUpdateAt, which the simpler
    // 12-hour refresh rule no longer needs; the spec tells Room it was removed on purpose.
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = DropNextUpdateAt::class),
    ],
)
@TypeConverters(Converters::class)
abstract class BudgeteerDatabase : RoomDatabase() {
    /** Access to stored expenses. */
    abstract fun transactionDao(): TransactionDao

    /** Access to stored exchange-rate snapshots. */
    abstract fun rateDao(): RateDao
}

/** Migration 2 to 3: the rates table loses its nextUpdateAt column; all rows are kept. */
@DeleteColumn(tableName = "rates", columnName = "nextUpdateAt")
class DropNextUpdateAt : AutoMigrationSpec

/**
 * Column conversions for types SQLite has no native equivalent for. Dates are stored as
 * epoch days so range queries compare integers, and rates as text so no precision is lost.
 */
internal class Converters {
    @TypeConverter
    fun localDateToEpochDay(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    // Nullable because transactions.rateUpdatedAt is null for home-currency expenses.
    @TypeConverter
    fun instantToEpochMilli(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun epochMilliToInstant(epochMilli: Long?): Instant? = epochMilli?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun bigDecimalToString(value: BigDecimal): String = value.toPlainString()

    @TypeConverter
    fun stringToBigDecimal(value: String): BigDecimal = BigDecimal(value)
}
