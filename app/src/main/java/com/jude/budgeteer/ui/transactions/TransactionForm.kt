package com.jude.budgeteer.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jude.budgeteer.R
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.ParsedAmount
import com.jude.budgeteer.data.convertToHome
import com.jude.budgeteer.data.formatAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.toMajorUnits
import com.jude.budgeteer.ui.currency.CurrencyField
import com.jude.budgeteer.ui.currency.isStale
import com.jude.budgeteer.ui.currency.rateLine
import com.jude.budgeteer.ui.currency.ratesFromText
import com.jude.budgeteer.ui.theme.BudgeteerTheme
import com.jude.budgeteer.ui.theme.Spacing
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

const val NOTE_MAX_LENGTH = 200
private val MAX_AMOUNT = BigDecimal(1_000_000)

val Category.labelRes: Int
    get() = when (this) {
        Category.RENT -> R.string.category_rent
        Category.GROCERIES -> R.string.category_groceries
        Category.EATING_OUT -> R.string.category_eating_out
        Category.TRANSPORT -> R.string.category_transport
        Category.COURSE_MATERIALS -> R.string.category_course_materials
        Category.SOCIAL -> R.string.category_social
        Category.SUBSCRIPTIONS -> R.string.category_subscriptions
        Category.OTHER -> R.string.category_other
    }

val Category.iconRes: Int
    get() = when (this) {
        Category.RENT -> R.drawable.ic_category_rent
        Category.GROCERIES -> R.drawable.ic_category_groceries
        Category.EATING_OUT -> R.drawable.ic_category_eating_out
        Category.TRANSPORT -> R.drawable.ic_category_transport
        Category.COURSE_MATERIALS -> R.drawable.ic_category_course_materials
        Category.SOCIAL -> R.drawable.ic_category_social
        Category.SUBSCRIPTIONS -> R.drawable.ic_category_subscriptions
        Category.OTHER -> R.drawable.ic_category_other
    }

// Always shown next to the category name, so TalkBack doesn't need to read it.
@Composable
fun CategoryIcon(category: Category, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(category.iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(20.dp),
        )
    }
}

// Amount is kept as text so something half-typed like "12." survives rotation.
data class TransactionFormState(
    val amountText: String = "",
    val currencyCode: String,
    val category: Category? = null,
    val date: LocalDate,
    val note: String = "",
    val showDatePicker: Boolean = false,
    val errors: TransactionFormErrors = TransactionFormErrors(),
)

// String resource ids, null when the field is fine.
data class TransactionFormErrors(
    val amount: Int? = null,
    val currency: Int? = null,
    val category: Int? = null,
    val date: Int? = null,
) {
    val isEmpty: Boolean get() = amount == null && currency == null && category == null && date == null
}

data class ConversionState(
    val currencies: List<String>,
    val quote: RateQuote? = null,
    val isFetchingRate: Boolean = false,
)

// Also used by the budget dialog in Settings.
fun amountInputError(text: String, currencyCode: String): Int? {
    val parsed = parseAmount(text, currencyCode)
    return when {
        text.isBlank() -> R.string.error_amount_required
        parsed == ParsedAmount.TooManyDecimals -> R.string.error_amount_decimals
        parsed !is ParsedAmount.Valid -> R.string.error_amount_invalid
        parsed.minor == 0L -> R.string.error_amount_zero
        toMajorUnits(parsed.minor, currencyCode) > MAX_AMOUNT -> R.string.error_amount_too_large
        else -> null
    }
}

// hasRate is false for a foreign currency we have no rate for; saving is blocked then.
fun TransactionFormState.validate(today: LocalDate, hasRate: Boolean) = TransactionFormErrors(
    amount = amountInputError(amountText, currencyCode),
    currency = if (hasRate) null else R.string.error_rate_missing,
    category = if (category == null) R.string.error_category_required else null,
    date = if (date.isAfter(today)) R.string.error_date_future else null,
)

// Removes control characters that can come in through paste.
fun sanitiseNote(raw: String): String? =
    raw.filterNot { it.isISOControl() }.trim().take(NOTE_MAX_LENGTH).ifEmpty { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionFormFields(
    form: TransactionFormState,
    conversion: ConversionState,
    isSaving: Boolean,
    today: LocalDate,
    onAmountChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onCategoryChange: (Category) -> Unit,
    onDateClick: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onDatePickerDismiss: () -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        OutlinedTextField(
            value = form.amountText,
            onValueChange = onAmountChange,
            label = { Text(stringResource(R.string.field_amount)) },
            suffix = { Text(form.currencyCode) },
            isError = form.errors.amount != null,
            supportingText = form.errors.amount?.let { { Text(stringResource(it)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )

        CurrencyField(
            selected = form.currencyCode,
            currencies = conversion.currencies,
            onSelect = onCurrencyChange,
            label = stringResource(R.string.field_currency),
            errorRes = form.errors.currency,
        )
        if (form.currencyCode != HOME_CURRENCY) {
            ConversionPreview(form, conversion, today)
        }

        CategoryField(form.category, form.errors.category, onCategoryChange)

        OutlinedTextField(
            value = form.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.field_date)) },
            trailingIcon = {
                IconButton(onClick = onDateClick) {
                    Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.action_choose_date))
                }
            },
            isError = form.errors.date != null,
            supportingText = form.errors.date?.let { { Text(stringResource(it)) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.note,
            onValueChange = onNoteChange,
            label = { Text(stringResource(R.string.field_note)) },
            supportingText = { Text(stringResource(R.string.note_counter, form.note.length, NOTE_MAX_LENGTH)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(onClick = onSave, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_save))
        }
    }

    if (form.showDatePicker) {
        ExpenseDatePicker(form.date, today, onDateSelected, onDatePickerDismiss)
    }
}

// Uses the same conversion as saving, so the preview always matches what gets stored.
@Composable
private fun ConversionPreview(form: TransactionFormState, conversion: ConversionState, today: LocalDate) {
    val quote = conversion.quote
    if (quote == null) {
        if (conversion.isFetchingRate) {
            Text(
                text = stringResource(R.string.rate_fetching),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = stringResource(R.string.rate_missing_explained, form.currencyCode),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        return
    }

    Column {
        val parsed = parseAmount(form.amountText, form.currencyCode)
        if (parsed is ParsedAmount.Valid) {
            val converted = convertToHome(parsed.minor, form.currencyCode, HOME_CURRENCY, quote.rate)
            Text(
                text = stringResource(R.string.conversion_preview, formatAmount(converted, HOME_CURRENCY)),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = rateLine(quote),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // No checkedAt means it's the rate saved with the expense being edited.
        val savedRate = quote.checkedAt == null
        Text(
            text = if (savedRate) stringResource(R.string.rate_original_kept) else ratesFromText(quote.ratesFrom, today),
            style = MaterialTheme.typography.bodyMedium,
            color = if (!savedRate && isStale(quote.ratesFrom, today)) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryField(selected: Category?, errorRes: Int?, onCategoryChange: (Category) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = {
            // Closing the keyboard gives the list room in landscape.
            if (it) focusManager.clearFocus()
            expanded = it
        },
    ) {
        OutlinedTextField(
            value = if (selected == null) "" else stringResource(selected.labelRes),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.field_category)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = errorRes != null,
            supportingText = errorRes?.let { { Text(stringResource(it)) } },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (category in Category.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(category.labelRes)) },
                    onClick = {
                        onCategoryChange(category)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseDatePicker(
    initial: LocalDate,
    today: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    // The picker works in UTC millis, so convert at UTC or the day can shift.
    val todayMillis = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis == null) {
                        onDismiss()
                    } else {
                        onDateSelected(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    ) {
        // The dialog keeps its buttons visible on short screens, so scrolling the
        // calendar is enough for it to fit in landscape.
        DatePicker(state = state, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}

@Preview(showBackground = true)
@Composable
private fun TransactionFormFieldsPreview() {
    BudgeteerTheme {
        TransactionFormFields(
            form = TransactionFormState(
                amountText = "12.5",
                currencyCode = "USD",
                date = LocalDate.of(2026, 11, 9),
                errors = TransactionFormErrors(category = R.string.error_category_required),
            ),
            conversion = ConversionState(
                currencies = listOf("EUR", "GBP", "USD"),
                quote = RateQuote(
                    baseCode = "GBP",
                    currencyCode = "USD",
                    rate = BigDecimal("1.322067"),
                    ratesFrom = Instant.parse("2026-11-13T00:02:32Z"),
                    checkedAt = Instant.parse("2026-11-15T09:00:00Z"),
                ),
            ),
            isSaving = false,
            today = LocalDate.of(2026, 11, 15),
            onAmountChange = {},
            onCurrencyChange = {},
            onCategoryChange = {},
            onDateClick = {},
            onDateSelected = {},
            onDatePickerDismiss = {},
            onNoteChange = {},
            onSave = {},
        )
    }
}
