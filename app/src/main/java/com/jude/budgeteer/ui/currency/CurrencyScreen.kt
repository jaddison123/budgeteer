package com.jude.budgeteer.ui.currency

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RefreshOutcome
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import com.jude.budgeteer.ui.theme.appBarColors
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

@Composable
fun CurrencyScreen(viewModel: CurrencyViewModel = viewModel(factory = CurrencyViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CurrencyContent(
        state = state,
        onTargetCurrencyChange = viewModel::onTargetCurrencyChange,
        onAmountChange = viewModel::onAmountChange,
        onSwapDirection = viewModel::onSwapDirection,
        onRefresh = viewModel::onRefresh,
        onRefreshMessageShown = viewModel::onRefreshMessageShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyContent(
    state: CurrencyUiState,
    onTargetCurrencyChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onSwapDirection: () -> Unit,
    onRefresh: () -> Unit,
    onRefreshMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = state.refreshMessage?.let { refreshMessageText(it, state.quote, state.today) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onRefreshMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_currency)) },
                colors = appBarColors(),
                actions = {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(horizontal = Spacing.medium)
                                .size(24.dp),
                            color = LocalContentColor.current,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_refresh_rates))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.medium),
        ) {
            SectionCard {
                CurrencyField(
                    selected = state.targetCurrency,
                    currencies = state.currencies,
                    onSelect = onTargetCurrencyChange,
                    label = stringResource(R.string.field_compare_with, HOME_CURRENCY),
                )
                Converter(state, onAmountChange, onSwapDirection)
            }
            SectionCard { RatePanel(state) }
            RatesAttribution(modifier = Modifier.padding(horizontal = Spacing.small))
        }
    }
}

@Composable
private fun Converter(state: CurrencyUiState, onAmountChange: (String) -> Unit, onSwapDirection: () -> Unit) {
    val focusManager = LocalFocusManager.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = state.amountText,
            onValueChange = onAmountChange,
            label = { Text(stringResource(R.string.field_amount)) },
            suffix = { Text(state.sourceCurrency) },
            isError = state.amountError != null,
            supportingText = state.amountError?.let { { Text(stringResource(it)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(
            onClick = onSwapDirection,
            modifier = Modifier.padding(start = Spacing.small),
        ) {
            Icon(
                painterResource(R.drawable.ic_swap_vert),
                contentDescription = stringResource(R.string.action_swap_direction),
            )
        }
    }
    val result = state.resultMinor
    if (result != null) {
        Text(
            text = stringResource(R.string.conversion_result, formatAmount(result, state.resultCurrency)),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.medium),
        ) { content() }
    }
}

@Composable
private fun RatePanel(state: CurrencyUiState) {
    val quote = state.quote
    if (quote == null) {
        Text(
            text = stringResource(
                if (state.isRefreshing) R.string.rates_downloading else R.string.rates_none_yet,
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.small / 2)) {
        Text(text = rateLine(quote), style = MaterialTheme.typography.titleLarge)
        Text(
            text = ratesFromText(quote.ratesFrom, state.today),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isStale(quote.ratesFrom, state.today)) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        quote.checkedAt?.let { checkedAt ->
            Text(
                text = stringResource(
                    R.string.rates_checked,
                    DateUtils.getRelativeTimeSpanString(
                        checkedAt.toEpochMilli(),
                        state.now.toEpochMilli(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun refreshMessageText(outcome: RefreshOutcome, quote: RateQuote?, today: LocalDate): String {
    val reason = stringResource(outcome.messageRes())
    if (outcome == RefreshOutcome.UPDATED || quote == null) return reason
    return stringResource(R.string.refresh_failed_with_fallback, reason, ratesFromText(quote.ratesFrom, today))
}

@Preview(showBackground = true)
@Composable
private fun CurrencyContentPreview() {
    val today = LocalDate.of(2026, 11, 15)
    val quote = RateQuote(
        baseCode = "GBP",
        currencyCode = "USD",
        rate = BigDecimal("1.3221"),
        ratesFrom = Instant.parse("2026-11-15T00:02:00Z"),
        checkedAt = Instant.parse("2026-11-15T09:00:00Z"),
    )
    BudgeteerTheme {
        CurrencyContent(
            state = CurrencyUiState(
                targetCurrency = "USD",
                today = today,
                now = Instant.parse("2026-11-15T09:05:00Z"),
                currencies = listOf("EUR", "USD"),
                quote = quote,
                isLoading = false,
            ),
            onTargetCurrencyChange = {},
            onAmountChange = {},
            onSwapDirection = {},
            onRefresh = {},
            onRefreshMessageShown = {},
        )
    }
}
