package com.jude.budgeteer.ui.currency

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatRate
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RefreshOutcome
import com.jude.budgeteer.ui.theme.Spacing
import com.jude.budgeteer.ui.theme.appBarColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale

fun RefreshOutcome.messageRes(): Int = when (this) {
    RefreshOutcome.UPDATED -> R.string.refresh_updated
    RefreshOutcome.OFFLINE -> R.string.refresh_offline
    RefreshOutcome.FAILED -> R.string.refresh_failed
}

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

private const val STALE_AFTER_DAYS = 2L

fun currencyName(code: String): String =
    Currency.getInstance(code).getDisplayName(Locale.getDefault())

@Composable
fun rateLine(quote: RateQuote): String =
    stringResource(R.string.rate_line, quote.baseCode, formatRate(quote.rate), quote.currencyCode)

fun rateAgeDays(ratesFrom: Instant, today: LocalDate): Long =
    ChronoUnit.DAYS.between(ratesFrom.atZone(ZoneId.systemDefault()).toLocalDate(), today).coerceAtLeast(0)

fun isStale(ratesFrom: Instant, today: LocalDate): Boolean = rateAgeDays(ratesFrom, today) >= STALE_AFTER_DAYS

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

// Listed first in the picker, in this order, when they have rates.
private val COMMON_CURRENCIES = listOf("GBP", "EUR", "USD", "JPY", "CAD", "AUD", "CHF", "CNY", "INR")

fun pickerOrder(currencies: List<String>): List<String> {
    val common = COMMON_CURRENCIES.filter { it in currencies }
    return common + (currencies - common.toSet())
}

// Opens a full-screen picker rather than a dropdown: in landscape a dropdown has no room
// once the top bar, the field and the keyboard are on screen.
@Composable
fun CurrencyField(
    selected: String,
    currencies: List<String>,
    onSelect: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorRes: Int? = null,
) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = stringResource(R.string.currency_option, selected, currencyName(selected)),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
            isError = errorRes != null,
            supportingText = errorRes?.let { { Text(stringResource(it)) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // A read-only text field doesn't report taps, so a clickable layer on top opens the picker.
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClickLabel = label) { pickerOpen = true },
        )
    }

    if (pickerOpen) {
        CurrencyPickerDialog(
            title = label,
            currencies = currencies,
            onSelect = {
                onSelect(it)
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyPickerDialog(
    title: String,
    currencies: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val matches = pickerOrder(currencies).filter { code ->
        query.isBlank() ||
            code.contains(query.trim(), ignoreCase = true) ||
            currencyName(code).contains(query.trim(), ignoreCase = true)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                        }
                    },
                    colors = appBarColors(),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.currency_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.medium),
                )
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (matches.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.currency_no_match),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(Spacing.medium),
                            )
                        }
                    }
                    items(matches, key = { it }) { code ->
                        ListItem(
                            headlineContent = { Text(code, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text(currencyName(code)) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onSelect(code) },
                        )
                    }
                }
            }
        }
    }
}
