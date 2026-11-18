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

@Database(
    entities = [TransactionEntity::class, RateEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = DropNextUpdateAt::class),
    ],
)
@TypeConverters(Converters::class)
abstract class BudgeteerDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun rateDao(): RateDao
}

@DeleteColumn(tableName = "rates", columnName = "nextUpdateAt")
class DropNextUpdateAt : AutoMigrationSpec

// Rates are stored as text so no precision is lost.
class Converters {
    @TypeConverter
    fun localDateToEpochDay(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    @TypeConverter
    fun instantToEpochMilli(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun epochMilliToInstant(epochMilli: Long?): Instant? = epochMilli?.let { Instant.ofEpochMilli(it) }

    @TypeConverter
    fun bigDecimalToString(value: BigDecimal): String = value.toPlainString()

    @TypeConverter
    fun stringToBigDecimal(value: String): BigDecimal = BigDecimal(value)
}
