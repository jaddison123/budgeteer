package com.jude.budgeteer.ui.currency

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.formatRate
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RefreshOutcome
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val chartDateFormatter = DateTimeFormatter.ofPattern("d MMM")
private const val ATTRIBUTION_URL = "https://www.exchangerate-api.com"

/** Currency tab: connects [CurrencyViewModel] to [CurrencyContent]. */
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

/** Stateless Currency layout: converter, current rate, history chart and attribution. */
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
                actions = {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(horizontal = Spacing.medium)
                                .size(24.dp),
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
            CurrencyField(
                selected = state.targetCurrency,
                currencies = state.currencies,
                onSelect = onTargetCurrencyChange,
                label = stringResource(R.string.field_compare_with, state.homeCurrency),
            )
            Converter(state, onAmountChange, onSwapDirection)
            HorizontalDivider()
            RatePanel(state)
            if (state.quote != null) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                RateHistoryChart(state.history)
            }
            Attribution()
        }
    }
}

@Composable
private fun Converter(state: CurrencyUiState, onAmountChange: (String) -> Unit, onSwapDirection: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = state.amountText,
            onValueChange = onAmountChange,
            label = { Text(stringResource(R.string.field_amount)) },
            suffix = { Text(state.sourceCurrency) },
            isError = state.amountError != null,
            supportingText = state.amountError?.let { { Text(stringResource(it)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSwapDirection) {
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
            style = MaterialTheme.typography.headlineMedium,
        )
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

/**
 * Line chart of stored daily rates, drawn with Canvas. Doubles are used only to place points
 * on screen; no money is calculated from them. The whole chart is one accessibility node
 * whose description states the range, since a line can't be read out.
 */
@Composable
private fun RateHistoryChart(history: List<RateQuote>) {
    if (history.size < 2) {
        Text(
            text = stringResource(R.string.history_building),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val rates = history.map { it.rate }
    val low = rates.min()
    val high = rates.max()
    val first = history.first()
    val last = history.last()
    val description = stringResource(
        R.string.history_description,
        history.size,
        formatRate(first.rate),
        formatRate(last.rate),
        formatRate(low),
        formatRate(high),
    )
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Text(
            text = formatRate(high),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .padding(vertical = Spacing.small),
        ) {
            val span = (high - low).toDouble()
            val stepX = size.width / (history.size - 1)
            fun yFor(rate: BigDecimal): Float =
                // A flat history (span 0) is drawn across the middle rather than dividing by zero.
                if (span == 0.0) size.height / 2 else (size.height * (1 - (rate - low).toDouble() / span)).toFloat()

            drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f))
            drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height))
            val path = Path()
            history.forEachIndexed { index, point ->
                val x = index * stepX
                val y = yFor(point.rate)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx()))
            drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(size.width, yFor(last.rate)))
        }
        Text(
            text = formatRate(low),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = chartDate(first.ratesFrom),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = chartDate(last.ratesFrom),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun chartDate(instant: Instant): String =
    instant.atZone(ZoneId.systemDefault()).toLocalDate().format(chartDateFormatter)

/** Credit and link required by the rate provider's terms of use. */
@Composable
private fun Attribution() {
    val linkStyle = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    val label = stringResource(R.string.attribution_rates)
    Text(
        text = buildAnnotatedString {
            withLink(LinkAnnotation.Url(ATTRIBUTION_URL, linkStyle)) { append(label) }
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Snackbar text for a refresh result, including the age of the rates still being shown. */
@Composable
private fun refreshMessageText(outcome: RefreshOutcome, quote: RateQuote?, today: LocalDate): String {
    val reason = when (outcome) {
        RefreshOutcome.UPDATED, RefreshOutcome.UP_TO_DATE -> return stringResource(R.string.rates_up_to_date)
        RefreshOutcome.NO_CONNECTION -> stringResource(R.string.refresh_no_connection)
        RefreshOutcome.RATE_LIMITED -> stringResource(R.string.refresh_rate_limited)
        RefreshOutcome.SERVER_ERROR -> stringResource(R.string.refresh_server_error)
        RefreshOutcome.INVALID_RESPONSE -> stringResource(R.string.refresh_invalid_response)
        RefreshOutcome.STORAGE_ERROR -> stringResource(R.string.refresh_storage_error)
    }
    if (quote == null) return reason
    return stringResource(R.string.refresh_failed_with_fallback, reason, ratesFromText(quote.ratesFrom, today))
}

@Preview(showBackground = true)
@Composable
private fun CurrencyContentPreview() {
    val today = LocalDate.of(2026, 11, 15)
    val history = listOf("1.3100", "1.3152", "1.3088", "1.3204", "1.3221").mapIndexed { i, rate ->
        RateQuote(
            baseCode = "GBP",
            currencyCode = "USD",
            rate = BigDecimal(rate),
            ratesFrom = Instant.parse("2026-11-11T00:02:00Z").plusSeconds(86_400L * i),
            checkedAt = Instant.parse("2026-11-15T09:00:00Z"),
        )
    }
    BudgeteerTheme {
        CurrencyContent(
            state = CurrencyUiState(
                homeCurrency = "GBP",
                targetCurrency = "USD",
                today = today,
                now = Instant.parse("2026-11-15T09:05:00Z"),
                currencies = listOf("EUR", "USD"),
                quote = history.last(),
                history = history,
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
