package com.jude.budgeteer.ui.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.BudgetSummary
import com.jude.budgeteer.data.CategorySpend
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.summarise
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import com.jude.budgeteer.ui.transactions.labelRes
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val monthNameFormatter = DateTimeFormatter.ofPattern("MMMM")

/** Dashboard tab: connects [DashboardViewModel] to [DashboardContent]. */
@Composable
fun DashboardScreen(
    onSetBudgetClick: () -> Unit,
    viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }
    DashboardContent(state = state, onSetBudgetClick = onSetBudgetClick)
}

/** Stateless dashboard: budget progress, category chart and categories needing attention. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardContent(
    state: DashboardUiState,
    onSetBudgetClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.title_dashboard)) }) },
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
                BudgetHeader(state.month, summary, state.homeCurrency, onSetBudgetClick)
                if (summary.categories.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dashboard_no_expenses, state.month.format(monthNameFormatter)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Section(R.string.dashboard_by_category) {
                        CategoryBars(summary.categories, state.homeCurrency)
                    }
                    if (summary.needsAttention.isNotEmpty()) {
                        Section(R.string.dashboard_needs_attention) {
                            summary.needsAttention.forEach { AttentionRow(it, state.homeCurrency) }
                        }
                    }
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
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(
            text = month.format(monthFormatter),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = formatAmount(summary.spentMinor, currency),
            style = MaterialTheme.typography.headlineLarge,
        )
        val budget = summary.budgetMinor
        val remaining = summary.remainingMinor
        if (budget == null || remaining == null) {
            Text(
                text = stringResource(R.string.dashboard_no_budget),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onSetBudgetClick) { Text(stringResource(R.string.action_set_budget)) }
            return@Column
        }
        Text(
            text = stringResource(R.string.dashboard_spent_of, formatAmount(budget, currency)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val over = summary.isOverBudget
        LinearProgressIndicator(
            progress = { ((summary.percentOfBudget ?: 0) / 100f).coerceIn(0f, 1f) },
            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = if (over) {
                stringResource(R.string.dashboard_over_budget, formatAmount(-remaining, currency))
            } else {
                stringResource(R.string.dashboard_left, formatAmount(remaining, currency))
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Section(@StringRes titleRes: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Text(text = stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
        content()
    }
}

/**
 * Horizontal bar per category, drawn with Canvas. All bars share one scale (the largest
 * amount or limit) so lengths can be compared; a tick marks each category's limit. Each row
 * is one accessibility node that reads out the name, amount and limit.
 */
@Composable
private fun CategoryBars(categories: List<CategorySpend>, currency: String) {
    val scale = categories.maxOf { maxOf(it.spentMinor, it.limitMinor ?: 0) }.toFloat()
    val barColor = MaterialTheme.colorScheme.primary
    val overColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.onSurface

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.medium)) {
        categories.forEach { spend ->
            val name = stringResource(spend.category.labelRes)
            val amount = formatAmount(spend.spentMinor, currency)
            val limit = spend.limitMinor
            val description = if (limit == null) {
                stringResource(R.string.chart_row_description, name, amount)
            } else {
                stringResource(R.string.chart_row_description_limit, name, amount, formatAmount(limit, currency))
            }
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
                verticalArrangement = Arrangement.spacedBy(Spacing.small / 2),
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(text = name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(text = amount, style = MaterialTheme.typography.bodyLarge)
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                ) {
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(trackColor, size = size, cornerRadius = radius)
                    drawRoundRect(
                        color = if (spend.isOverLimit) overColor else barColor,
                        size = Size(size.width * (spend.spentMinor / scale), size.height),
                        cornerRadius = radius,
                    )
                    if (limit != null) {
                        val x = size.width * (limit / scale)
                        drawLine(
                            color = tickColor,
                            start = Offset(x, -2.dp.toPx()),
                            end = Offset(x, size.height + 2.dp.toPx()),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttentionRow(spend: CategorySpend, currency: String) {
    val limit = spend.limitMinor ?: return
    val name = stringResource(spend.category.labelRes)
    Text(
        text = if (spend.isOverLimit) {
            stringResource(R.string.attention_over, name, formatAmount(spend.spentMinor - limit, currency))
        } else {
            stringResource(
                R.string.attention_near,
                name,
                formatAmount(spend.spentMinor, currency),
                formatAmount(limit, currency),
                spend.percentOfLimit ?: 0,
            )
        },
        style = MaterialTheme.typography.bodyLarge,
        color = if (spend.isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
}

@Preview(showBackground = true)
@Composable
private fun DashboardContentPreview() {
    BudgeteerTheme {
        DashboardContent(
            state = DashboardUiState(
                month = YearMonth.of(2026, 11),
                isLoading = false,
                homeCurrency = "GBP",
                summary = summarise(
                    totals = mapOf(
                        Category.RENT to 45_000,
                        Category.GROCERIES to 18_200,
                        Category.EATING_OUT to 6_200,
                        Category.TRANSPORT to 2_400,
                    ),
                    budgetMinor = 60_000,
                    limits = mapOf(Category.GROCERIES to 20_000, Category.EATING_OUT to 5_000),
                ),
            ),
            onSetBudgetClick = {},
        )
    }
}
