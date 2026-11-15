package com.jude.budgeteer.di

import android.content.Context
import androidx.room.Room
import com.jude.budgeteer.data.local.BudgeteerDatabase
import com.jude.budgeteer.data.repository.TransactionRepository

/**
 * Manual dependency container, created once in [com.jude.budgeteer.BudgeteerApplication].
 * Holds the single instances of the database and repositories so ViewModel factories can
 * share them. Everything is lazy so start-up does not open the database on the main thread.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: BudgeteerDatabase by lazy {
        Room.databaseBuilder(appContext, BudgeteerDatabase::class.java, "budgeteer.db").build()
    }

    /** Expenses, read and written by the Transactions screens. */
    val transactionRepository: TransactionRepository by lazy {
        TransactionRepository(database.transactionDao(), DEFAULT_HOME_CURRENCY)
    }

    private companion object {
        // Fixed until the Settings screen (milestone 4) lets the user choose it.
        const val DEFAULT_HOME_CURRENCY = "GBP"
    }
}
