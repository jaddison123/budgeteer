package com.jude.budgeteer.di

import android.content.Context

/**
 * Manual dependency container, created once in [com.jude.budgeteer.BudgeteerApplication].
 * Holds the single instances of the database, API client and repositories so ViewModel
 * factories can share them. Those are added from milestone 2 onwards as each one is built.
 */
class AppContainer(context: Context) {
    /** Application context, kept so the database and DataStore can be created from it. */
    val appContext: Context = context.applicationContext
}
