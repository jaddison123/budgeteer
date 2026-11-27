package com.jude.budgeteer.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.jude.budgeteer.R
import com.jude.budgeteer.ui.currency.CurrencyScreen
import com.jude.budgeteer.ui.dashboard.DashboardScreen
import com.jude.budgeteer.ui.navigation.AddTransactionRoute
import com.jude.budgeteer.ui.navigation.CurrencyRoute
import com.jude.budgeteer.ui.navigation.DashboardRoute
import com.jude.budgeteer.ui.navigation.SettingsRoute
import com.jude.budgeteer.ui.navigation.TransactionDetailRoute
import com.jude.budgeteer.ui.navigation.TransactionsRoute
import com.jude.budgeteer.ui.settings.SettingsScreen
import com.jude.budgeteer.ui.theme.navigationBarColor
import com.jude.budgeteer.ui.theme.navigationBarItemColors
import com.jude.budgeteer.ui.transactions.AddTransactionScreen
import com.jude.budgeteer.ui.transactions.TransactionDetailScreen
import com.jude.budgeteer.ui.transactions.TransactionsScreen

private class Tab(val route: Any, val label: Int, val icon: Int)

private val tabs = listOf(
    Tab(DashboardRoute, R.string.nav_dashboard, R.drawable.ic_dashboard),
    Tab(TransactionsRoute, R.string.nav_transactions, R.drawable.ic_receipt),
    Tab(CurrencyRoute, R.string.nav_currency, R.drawable.ic_currency_exchange),
    Tab(SettingsRoute, R.string.nav_settings, R.drawable.ic_settings),
)

@Composable
fun BudgeteerApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val selectedTab = tabs.firstOrNull { tab ->
        destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    }

    Scaffold(
        // Screens handle their own top insets.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // Only shown on the four tabs, not on Add or Detail.
            if (selectedTab != null) {
                NavigationBar(containerColor = navigationBarColor()) {
                    for (tab in tabs) {
                        NavigationBarItem(
                            selected = tab == selectedTab,
                            onClick = { navController.navigateToTab(tab.route) },
                            // The label already describes it.
                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                            label = { Text(stringResource(tab.label)) },
                            colors = navigationBarItemColors(),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = DashboardRoute,
            // Stops nested Scaffolds adding the nav bar inset again.
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<DashboardRoute> {
                DashboardScreen(onSetBudgetClick = { navController.navigateToTab(SettingsRoute) })
            }
            composable<TransactionsRoute> {
                TransactionsScreen(
                    onAddClick = { navController.navigate(AddTransactionRoute) },
                    onTransactionClick = { id ->
                        navController.navigate(TransactionDetailRoute(id)) { launchSingleTop = true }
                    },
                )
            }
            composable<CurrencyRoute> { CurrencyScreen() }
            composable<SettingsRoute> { SettingsScreen() }
            // Popping by route does nothing if the screen is already gone, so a double
            // tap on Back can't also close the Transactions tab.
            composable<AddTransactionRoute> {
                AddTransactionScreen(onNavigateUp = { navController.popBackStack<AddTransactionRoute>(inclusive = true) })
            }
            composable<TransactionDetailRoute> {
                TransactionDetailScreen(onNavigateUp = { navController.popBackStack<TransactionDetailRoute>(inclusive = true) })
            }
        }
    }
}

// Each tab keeps its own back stack.
private fun NavHostController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
