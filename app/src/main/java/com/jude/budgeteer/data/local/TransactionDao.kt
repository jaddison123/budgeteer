package com.jude.budgeteer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class CategoryTotal(val category: Category, val totalMinor: Long)

@Dao
interface TransactionDao {

    @Query(
        "SELECT * FROM transactions WHERE date BETWEEN :start AND :end " +
            "ORDER BY date DESC, createdAt DESC",
    )
    fun observeBetween(start: LocalDate, end: LocalDate): Flow<List<TransactionEntity>>

    @Query(
        "SELECT category, SUM(convertedAmountMinor) AS totalMinor FROM transactions " +
            "WHERE date BETWEEN :start AND :end GROUP BY category",
    )
    fun observeCategoryTotals(start: LocalDate, end: LocalDate): Flow<List<CategoryTotal>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: Long): Flow<TransactionEntity?>

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)
}
