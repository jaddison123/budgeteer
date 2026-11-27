package com.jude.budgeteer.ui.transactions

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import com.jude.budgeteer.ui.theme.appBarColors
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dayFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

// Room for the FAB so it never covers the last row.
private val FabClearance = 88.dp

private val CardCorner = 16.dp

// Lines up the divider with the text, past the 40dp icon and ListItem's 16dp paddings.
private val DividerInset = 72.dp

@Composable
fun TransactionsScreen(
    onAddClick: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    viewModel: TransactionsViewModel = viewModel(factory = TransactionsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TransactionsContent(
        state = state,
        onAddClick = onAddClick,
        onTransactionClick = onTransactionClick,
        onPreviousMonth = viewModel::onPreviousMonth,
        onNextMonth = viewModel::onNextMonth,
        onCategoryFilterChange = viewModel::onCategoryFilterChange,
    )
}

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
        topBar = { TopAppBar(title = { Text(stringResource(R.string.title_transactions)) }, colors = appBarColors()) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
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
                // Tapping the selected chip again clears it.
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
                        .padding(start = Spacing.large, end = Spacing.large, top = Spacing.medium, bottom = Spacing.small),
                )
            }
            // Each expense stays its own lazy item; rounding only the first and last
            // rows makes the day look like one card.
            itemsIndexed(day.transactions, key = { _, transaction -> transaction.id }) { index, transaction ->
                TransactionRow(
                    transaction = transaction,
                    isFirst = index == 0,
                    isLast = index == day.transactions.lastIndex,
                    onClick = { onTransactionClick(transaction.id) },
                )
            }
        }
    }
}

@Composable
private fun TransactionRow(
    transaction: TransactionEntity,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = if (isFirst) CardCorner else 0.dp,
        topEnd = if (isFirst) CardCorner else 0.dp,
        bottomStart = if (isLast) CardCorner else 0.dp,
        bottomEnd = if (isLast) CardCorner else 0.dp,
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.medium),
    ) {
        Column {
            if (!isFirst) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(start = DividerInset),
                )
            }
            ListItem(
                headlineContent = { Text(stringResource(transaction.category.labelRes)) },
                supportingContent = transaction.note?.let { note -> { Text(note, maxLines = 1) } },
                leadingContent = { CategoryIcon(transaction.category) },
                // GBP first, then the original amount for foreign expenses.
                trailingContent = {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatAmount(transaction.convertedAmountMinor, transaction.homeCurrencyCode),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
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
                // The Surface behind supplies the card colour.
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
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
