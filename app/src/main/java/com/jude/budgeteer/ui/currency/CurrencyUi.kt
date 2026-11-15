package com.jude.budgeteer.ui.currency

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatRate
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RefreshOutcome
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale

/** Short explanation of a download result, for Snackbars and messages. */
@StringRes
fun RefreshOutcome.messageRes(): Int = when (this) {
    RefreshOutcome.UPDATED, RefreshOutcome.UP_TO_DATE -> R.string.rates_up_to_date
    RefreshOutcome.NO_CONNECTION -> R.string.refresh_no_connection
    RefreshOutcome.RATE_LIMITED -> R.string.refresh_rate_limited
    RefreshOutcome.SERVER_ERROR -> R.string.refresh_server_error
    RefreshOutcome.INVALID_RESPONSE -> R.string.refresh_invalid_response
    RefreshOutcome.STORAGE_ERROR -> R.string.refresh_storage_error
}

/** Credit and link required by the rate provider's terms of use. */
@Composable
fun RatesAttribution(modifier: Modifier = Modifier) {
    val linkStyle = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    val label = stringResource(R.string.attribution_rates)
    Text(
        text = buildAnnotatedString {
            withLink(LinkAnnotation.Url(ATTRIBUTION_URL, linkStyle)) { append(label) }
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier,
    )
}

private const val ATTRIBUTION_URL = "https://www.exchangerate-api.com"

/** Rates at least this many days old are highlighted as out of date. */
private const val STALE_AFTER_DAYS = 2L

/** Localised currency name, e.g. "US Dollar" for USD. */
fun currencyName(code: String): String =
    Currency.getInstance(code).getDisplayName(Locale.getDefault())

/** "1 GBP = 1.32207 USD". */
@Composable
fun rateLine(quote: RateQuote): String =
    stringResource(R.string.rate_line, quote.baseCode, formatRate(quote.rate), quote.currencyCode)

/** Whole days between the provider publishing [ratesFrom] and [today], in local time. */
fun rateAgeDays(ratesFrom: Instant, today: LocalDate): Long =
    ChronoUnit.DAYS.between(ratesFrom.atZone(ZoneId.systemDefault()).toLocalDate(), today).coerceAtLeast(0)

/** True when a rate is old enough that the user should be warned about it. */
fun isStale(ratesFrom: Instant, today: LocalDate): Boolean = rateAgeDays(ratesFrom, today) >= STALE_AFTER_DAYS

/** "Rates from today", "Rates from yesterday" or "Rates from 3 days ago". */
@Composable
fun ratesFromText(ratesFrom: Instant, today: LocalDate): String {
    val days = rateAgeDays(ratesFrom, today)
    val age = when (days) {
        0L -> stringResource(R.string.age_today)
        1L -> stringResource(R.string.age_yesterday)
        else -> pluralStringResource(R.plurals.age_days_ago, days.toInt(), days.toInt())
    }
    return stringResource(R.string.rates_from, age)
}

/**
 * Searchable currency picker. Typing filters by code or name, which matters with around
 * 150 currencies. The search text is purely visual, so it lives here (saved across
 * rotation) rather than in a ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyField(
    selected: String,
    currencies: List<String>,
    onSelect: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    @StringRes errorRes: Int? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val matches = currencies.filter { code ->
        query.isBlank() ||
            code.contains(query.trim(), ignoreCase = true) ||
            currencyName(code).contains(query.trim(), ignoreCase = true)
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = {
            expanded = it
            if (!it) query = ""
        },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = if (expanded) query else stringResource(R.string.currency_option, selected, currencyName(selected)),
            onValueChange = {
                query = it
                expanded = true
            },
            label = { Text(label) },
            placeholder = { Text(stringResource(R.string.currency_search_hint)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = errorRes != null,
            supportingText = errorRes?.let { { Text(stringResource(it)) } },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                query = ""
            },
        ) {
            if (matches.isEmpty()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.currency_no_match)) },
                    onClick = {},
                    enabled = false,
                )
            }
            matches.forEach { code ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.currency_option, code, currencyName(code))) },
                    onClick = {
                        onSelect(code)
                        expanded = false
                        query = ""
                    },
                )
            }
        }
    }
}
