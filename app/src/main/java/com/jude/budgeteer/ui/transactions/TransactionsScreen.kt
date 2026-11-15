package com.jude.budgeteer.ui.transactions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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

/** Width from which the list and the detail are shown side by side (Material's medium width). */
private val TWO_PANE_MIN_WIDTH = 600.dp

/** Share of the width given to the list in the two-pane layout. */
private const val LIST_PANE_WEIGHT = 0.4f

/**
 * Transactions tab. With at least [TWO_PANE_MIN_WIDTH] of space (phones in landscape,
 * tablets) the list and the selected expense sit side by side; otherwise the selected
 * expense replaces the list. The selection lives in [TransactionsViewModel], so rotating
 * moves between the two layouts without losing the open expense or an edit in progress.
 * [onFullScreenDetailChange] lets the app hide the bottom bar while a detail fills the screen.
 */
@Composable
fun TransactionsScreen(
    onAddClick: () -> Unit,
    onFullScreenDetailChange: (Boolean) -> Unit,
    viewModel: TransactionsViewModel = viewModel(factory = TransactionsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    BoxWithConstraints {
        val twoPane = maxWidth >= TWO_PANE_MIN_WIDTH
        val selectedId = state.selectedId
        val fullScreenDetail = !twoPane && selectedId != null
        DisposableEffect(fullScreenDetail) {
            onFullScreenDetailChange(fullScreenDetail)
            onDispose { onFullScreenDetailChange(false) }
        }
        // Back closes a full-screen detail; while editing, the detail's own handler runs first.
        BackHandler(enabled = fullScreenDetail, onBack = viewModel::onSelectionCleared)

        val list: @Composable (Modifier) -> Unit = { modifier ->
            TransactionsContent(
                state = state,
                onAddClick = onAddClick,
                onTransactionClick = viewModel::onTransactionSelected,
                onPreviousMonth = viewModel::onPreviousMonth,
                onNextMonth = viewModel::onNextMonth,
                onCategoryFilterChange = viewModel::onCategoryFilterChange,
                highlightSelection = twoPane,
                modifier = modifier,
            )
        }
        when {
            selectedId != null && !twoPane -> TransactionDetailScreen(
                transactionId = selectedId,
                onNavigateUp = viewModel::onSelectionCleared,
            )
            twoPane -> Row {
                // Each pane only pads for the screen edge it touches, so a side navigation bar
                // or camera cutout doesn't leave a gap between the panes.
                list(
                    Modifier
                        .weight(LIST_PANE_WEIGHT)
                        .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End)),
                )
                VerticalDivider()
                val detailModifier = Modifier
                    .weight(1f - LIST_PANE_WEIGHT)
                    .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                if (selectedId == null) {
                    NoSelectionPane(detailModifier)
                } else {
                    TransactionDetailScreen(
                        transactionId = selectedId,
                        onNavigateUp = viewModel::onSelectionCleared,
                        showUpButton = false,
                        modifier = detailModifier,
                    )
                }
            }
            else -> list(Modifier)
        }
    }
}

/** Placeholder for the detail pane before anything is selected. */
@Composable
private fun NoSelectionPane(modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(Spacing.medium),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.transactions_select_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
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
    /** Marks the selected row; only meaningful when the detail is shown beside the list. */
    highlightSelection: Boolean = false,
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
                    selectedId = state.selectedId.takeIf { highlightSelection },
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
    selectedId: Long?,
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
                    selected = transaction.id == selectedId,
                    onClick = { onTransactionClick(transaction.id) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun TransactionRow(transaction: TransactionEntity, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        colors = if (selected) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            ListItemDefaults.colors()
        },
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
        modifier = Modifier.selectable(selected = selected, onClick = onClick),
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
