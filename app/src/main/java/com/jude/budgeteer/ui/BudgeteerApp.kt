package com.jude.budgeteer.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.jude.budgeteer.ui.navigation.TransactionsRoute
import com.jude.budgeteer.ui.settings.SettingsScreen
import com.jude.budgeteer.ui.transactions.AddTransactionScreen
import com.jude.budgeteer.ui.transactions.TransactionsScreen

/** The four destinations shown in the bottom navigation bar. */
private enum class TopLevelDestination(
    val route: Any,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    Dashboard(DashboardRoute, R.string.nav_dashboard, R.drawable.ic_dashboard),
    Transactions(TransactionsRoute, R.string.nav_transactions, R.drawable.ic_receipt),
    Currency(CurrencyRoute, R.string.nav_currency, R.drawable.ic_currency_exchange),
    Settings(SettingsRoute, R.string.nav_settings, R.drawable.ic_settings),
}

/**
 * Root composable: a bottom bar for the top-level tabs plus the navigation graph.
 * The bar is hidden on the Add screen and while an expense fills the screen, so they get
 * the full height. Expense detail is part of the Transactions destination, not a route,
 * so it can move between one and two panes on rotation without losing state.
 */
@Composable
fun BudgeteerApp(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val selectedTab = TopLevelDestination.entries.firstOrNull { tab ->
        currentDestination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    }
    // Reported by the Transactions screen; plain remember is enough because the screen
    // reports it again after rotation from its ViewModel state.
    var transactionDetailFullScreen by remember { mutableStateOf(false) }
    val showBottomBar = selectedTab != null &&
        !(selectedTab == TopLevelDestination.Transactions && transactionDetailFullScreen)

    Scaffold(
        // Each screen draws its own top bar and handles the status bar inset itself; this
        // outer Scaffold only reserves space for the bottom bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab == selectedTab,
                            onClick = { navController.navigateToTab(tab.route) },
                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                            // The visible label already names the tab for screen readers,
                            // so the icon has no separate description.
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = DashboardRoute,
            // Consuming the bottom bar's padding stops nested Scaffolds adding the
            // navigation-bar inset a second time.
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
                    onFullScreenDetailChange = { transactionDetailFullScreen = it },
                )
            }
            composable<CurrencyRoute> { CurrencyScreen() }
            composable<SettingsRoute> { SettingsScreen() }
            composable<AddTransactionRoute> {
                AddTransactionScreen(onNavigateUp = { navController.navigateUp() })
            }
        }
    }
}

/**
 * Switches tab the standard way: pop back to the start destination and restore the
 * tab's saved back stack, so each tab remembers where the user was and repeated taps
 * don't pile copies onto the stack.
 */
private fun NavHostController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
