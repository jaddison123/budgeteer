package com.jude.budgeteer.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.BudgetSummary
import com.jude.budgeteer.data.CategorySpend
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.percentOf
import com.jude.budgeteer.data.summarise
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import com.jude.budgeteer.ui.theme.appBarColors
import com.jude.budgeteer.ui.transactions.CategoryIcon
import com.jude.budgeteer.ui.transactions.labelRes
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val monthNameFormatter = DateTimeFormatter.ofPattern("MMMM")

@Composable
fun DashboardScreen(
    onSetBudgetClick: () -> Unit,
    viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardContent(state = state, onSetBudgetClick = onSetBudgetClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardContent(
    state: DashboardUiState,
    onSetBudgetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.title_dashboard)) }, colors = appBarColors()) },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        val summary = state.summary
        when {
            state.isLoading -> Box(contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.errorMessage != null || summary == null -> Box(
                contentModifier.padding(Spacing.medium),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(state.errorMessage ?: R.string.error_load_dashboard),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            else -> Column(
                modifier = contentModifier
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.large),
            ) {
                BudgetHeader(state.month, summary, HOME_CURRENCY, onSetBudgetClick)
                if (summary.categories.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dashboard_no_expenses, state.month.format(monthNameFormatter)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    CategoryList(summary.categories, summary.spentMinor, HOME_CURRENCY)
                }
            }
        }
    }
}

@Composable
private fun BudgetHeader(
    month: YearMonth,
    summary: BudgetSummary,
    currency: String,
    onSetBudgetClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.large),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Text(text = month.format(monthFormatter), style = MaterialTheme.typography.labelLarge)
            Text(
                text = formatAmount(summary.spentMinor, currency),
                style = MaterialTheme.typography.headlineLarge,
            )
            val budget = summary.budgetMinor
            val remaining = summary.remainingMinor
            if (budget == null || remaining == null) {
                Text(text = stringResource(R.string.dashboard_no_budget), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onSetBudgetClick) { Text(stringResource(R.string.action_set_budget)) }
                return@Column
            }
            Text(
                text = stringResource(R.string.dashboard_spent_of, formatAmount(budget, currency)),
                style = MaterialTheme.typography.bodyLarge,
            )
            val over = summary.isOverBudget
            LinearProgressIndicator(
                progress = { ((summary.percentOfBudget ?: 0) / 100f).coerceIn(0f, 1f) },
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
            )
            Text(
                text = if (over) {
                    stringResource(R.string.dashboard_over_budget, formatAmount(-remaining, currency))
                } else {
                    stringResource(R.string.dashboard_left, formatAmount(remaining, currency))
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun CategoryList(categories: List<CategorySpend>, totalMinor: Long, currency: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(text = stringResource(R.string.dashboard_by_category), style = MaterialTheme.typography.titleMedium)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.medium),
            ) {
                categories.forEach { CategoryRow(it, totalMinor, currency) }
            }
        }
    }
}

// The bar shows the category's share of this month's spending.
@Composable
private fun CategoryRow(spend: CategorySpend, totalMinor: Long, currency: String) {
    // Read as one item by TalkBack rather than separate pieces.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        CategoryIcon(spend.category)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            Row {
                Text(
                    text = stringResource(spend.category.labelRes),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(text = formatAmount(spend.spentMinor, currency), style = MaterialTheme.typography.titleMedium)
            }
            LinearProgressIndicator(
                progress = { percentOf(spend.spentMinor, totalMinor) / 100f },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DashboardContentPreview() {
    BudgeteerTheme {
        DashboardContent(
            state = DashboardUiState(
                month = YearMonth.of(2026, 11),
                isLoading = false,
                summary = summarise(
                    totals = mapOf(
                        Category.RENT to 45_000,
                        Category.GROCERIES to 18_200,
                        Category.EATING_OUT to 6_200,
                        Category.TRANSPORT to 2_400,
                    ),
                    budgetMinor = 60_000,
                ),
            ),
            onSetBudgetClick = {},
        )
    }
}
