package com.jude.budgeteer.ui.navigation

import kotlinx.serialization.Serializable

/** Dashboard tab: this month's spending against the budget. */
@Serializable
data object DashboardRoute

/** Transactions tab: the month's expenses. */
@Serializable
data object TransactionsRoute

/** Currency tab: converter, current rate and rate history. */
@Serializable
data object CurrencyRoute

/** Settings tab. */
@Serializable
data object SettingsRoute

/** Form for logging a new expense. */
@Serializable
data object AddTransactionRoute

/** One expense, shown for viewing, editing or deleting. */
@Serializable
data class TransactionDetailRoute(val transactionId: Long)
