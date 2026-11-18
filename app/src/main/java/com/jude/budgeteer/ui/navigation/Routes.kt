package com.jude.budgeteer.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object DashboardRoute

@Serializable
object TransactionsRoute

@Serializable
object CurrencyRoute

@Serializable
object SettingsRoute

@Serializable
object AddTransactionRoute

@Serializable
data class TransactionDetailRoute(val id: Long)
