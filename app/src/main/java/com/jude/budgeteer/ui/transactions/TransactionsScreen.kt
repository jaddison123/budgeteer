package com.jude.budgeteer.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dayFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

// 56dp FAB plus its 16dp margin and 16dp breathing room, so the last row is never covered.
private val FabClearance = 88.dp

/**
 * Transactions tab: connects [TransactionsViewModel] to [TransactionsContent]. Tapping an
 * expense calls [onTransactionClick], which opens it as its own destination.
 */
@Composable
fun TransactionsScreen(
    onAddClick: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    viewModel: TransactionsViewModel = viewModel(factory = TransactionsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    TransactionsContent(
        state = state,
        onAddClick = onAddClick,
        onTransactionClick = onTransactionClick,
        onPreviousMonth = viewModel::onPreviousMonth,
        onNextMonth = viewModel::onNextMonth,
        onCategoryFilterChange = viewModel::onCategoryFilterChange,
    )
}

/** Stateless list layout: month switcher, category filter, then the grouped list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsContent(
    state: TransactionsUiState,
    onAddClick: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCategoryFilterChange: (Category?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.title_transactions)) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClick) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.transactions_add))
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            MonthSwitcher(
                month = state.month,
                canGoNext = state.canGoToNextMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
            )
            CategoryFilterRow(selected = state.categoryFilter, onSelect = onCategoryFilterChange)
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.errorMessage != null -> ListMessage(stringResource(state.errorMessage))
                state.days.isEmpty() -> ListMessage(emptyMessage(state))
                else -> TransactionList(
                    days = state.days,
                    today = state.today,
                    onTransactionClick = onTransactionClick,
                )
            }
        }
    }
}

@Composable
private fun MonthSwitcher(
    month: YearMonth,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.action_previous_month),
            )
        }
        Text(
            text = month.format(monthFormatter),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.action_next_month),
            )
        }
    }
}

@Composable
private fun CategoryFilterRow(selected: Category?, onSelect: (Category?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.filter_all)) },
            )
        }
        items(Category.entries) { category ->
            FilterChip(
                selected = selected == category,
                // Tapping the active chip again clears the filter, which is what users expect.
                onClick = { onSelect(if (selected == category) null else category) },
                label = { Text(stringResource(category.labelRes)) },
            )
        }
    }
}

@Composable
private fun TransactionList(
    days: List<DayGroup>,
    today: LocalDate,
    onTransactionClick: (Long) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(top = Spacing.small, bottom = FabClearance)) {
        days.forEach { day ->
            stickyHeader(key = "header-${day.date}") {
                Text(
                    text = dayLabel(day.date, today),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = Spacing.medium, vertical = Spacing.small),
                )
            }
            items(day.transactions, key = { it.id }) { transaction ->
                TransactionRow(
                    transaction = transaction,
                    onClick = { onTransactionClick(transaction.id) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun TransactionRow(transaction: TransactionEntity, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(transaction.category.labelRes)) },
        supportingContent = transaction.note?.let { note -> { Text(note, maxLines = 1) } },
        // The home-currency value is the main figure so a day's amounts can be compared at a
        // glance; a foreign expense also shows what was actually paid.
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatAmount(transaction.convertedAmountMinor, transaction.homeCurrencyCode),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (transaction.currencyCode != transaction.homeCurrencyCode) {
                    Text(
                        text = formatAmount(transaction.amountMinor, transaction.currencyCode),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun ListMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.medium),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun emptyMessage(state: TransactionsUiState): String {
    val month = state.month.format(monthFormatter)
    val filter = state.categoryFilter
    return if (filter == null) {
        stringResource(R.string.transactions_empty, month)
    } else {
        stringResource(R.string.transactions_empty_filtered, stringResource(filter.labelRes), month)
    }
}

@Composable
private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.day_today)
    today.minusDays(1) -> stringResource(R.string.day_yesterday)
    else -> date.format(dayFormatter)
}

@Preview(showBackground = true)
@Composable
private fun TransactionsContentPreview() {
    val today = LocalDate.of(2026, 11, 15)
    fun sample(id: Long, minor: Long, category: Category, date: LocalDate, note: String?) =
        TransactionEntity(
            id = id, amountMinor = minor, currencyCode = "GBP", convertedAmountMinor = minor,
            homeCurrencyCode = "GBP", rateUsed = BigDecimal.ONE, category = category,
            date = date, note = note, createdAt = Instant.EPOCH,
        )
    BudgeteerTheme {
        TransactionsContent(
            state = TransactionsUiState(
                month = YearMonth.of(2026, 11),
                today = today,
                isLoading = false,
                days = listOf(
                    DayGroup(today, listOf(sample(1, 450, Category.EATING_OUT, today, "Lunch"))),
                    DayGroup(
                        today.minusDays(3),
                        listOf(sample(2, 3820, Category.GROCERIES, today.minusDays(3), null)),
                    ),
                ),
            ),
            onAddClick = {},
            onTransactionClick = {},
            onPreviousMonth = {},
            onNextMonth = {},
            onCategoryFilterChange = {},
        )
    }
}
