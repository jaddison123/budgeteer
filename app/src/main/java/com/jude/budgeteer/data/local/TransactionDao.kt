package com.jude.budgeteer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Queries for the `transactions` table. Reads are Flows so the UI updates on every write. */
@Dao
interface TransactionDao {

    /** Expenses dated between [start] and [end] inclusive, newest first. */
    @Query(
        "SELECT * FROM transactions WHERE date BETWEEN :start AND :end " +
            "ORDER BY date DESC, createdAt DESC",
    )
    fun observeBetween(start: LocalDate, end: LocalDate): Flow<List<TransactionEntity>>

    /** One expense, or null once it has been deleted. */
    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: Long): Flow<TransactionEntity?>

    /** Inserts a new expense and returns its generated id. */
    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    /** Replaces an existing expense with the same id. */
    @Update
    suspend fun update(transaction: TransactionEntity)

    /** Deletes the expense with [id], if it exists. */
    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)
}
