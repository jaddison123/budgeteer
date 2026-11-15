package com.jude.budgeteer.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** The app's single Room database; the source of truth for everything the UI shows. */
@Database(entities = [TransactionEntity::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class BudgeteerDatabase : RoomDatabase() {
    /** Access to stored expenses. */
    abstract fun transactionDao(): TransactionDao
}

/**
 * Column conversions for types SQLite has no native equivalent for. Dates are stored as
 * epoch days so range queries compare integers, and rates as text so no precision is lost.
 */
internal class Converters {
    @TypeConverter
    fun localDateToEpochDay(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    @TypeConverter
    fun instantToEpochMilli(instant: Instant): Long = instant.toEpochMilli()

    @TypeConverter
    fun epochMilliToInstant(epochMilli: Long): Instant = Instant.ofEpochMilli(epochMilli)

    @TypeConverter
    fun bigDecimalToString(value: BigDecimal): String = value.toPlainString()

    @TypeConverter
    fun stringToBigDecimal(value: String): BigDecimal = BigDecimal(value)
}
