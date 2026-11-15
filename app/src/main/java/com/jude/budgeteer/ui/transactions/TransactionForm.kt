package com.jude.budgeteer.ui.transactions

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jude.budgeteer.R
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

/** Longest note accepted; enough for "Train to Leeds for interview" without becoming a diary. */
const val NOTE_MAX_LENGTH = 200

/** Window height below which the date picker's calendar grid doesn't fit. */
private val CALENDAR_MIN_HEIGHT = 560.dp

/** Upper limit in major units; anything above this is almost certainly a typing mistake. */
private val MAX_AMOUNT = BigDecimal(1_000_000)

/** User-facing label for each category. */
@get:StringRes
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

/**
 * What the user has typed into the add/edit form. The amount is kept as raw text so a
 * half-typed value such as "12." survives rotation unchanged.
 */
data class TransactionFormState(
    val amountText: String = "",
    val currencyCode: String,
    val category: Category? = null,
    val date: LocalDate,
    val note: String = "",
    val showDatePicker: Boolean = false,
    val errors: TransactionFormErrors = TransactionFormErrors(),
)

/** One optional message per field; null means the field is fine. */
data class TransactionFormErrors(
    @param:StringRes val amount: Int? = null,
    @param:StringRes val currency: Int? = null,
    @param:StringRes val category: Int? = null,
    @param:StringRes val date: Int? = null,
) {
    /** True when no field has an error. */
    val isEmpty: Boolean get() = amount == null && currency == null && category == null && date == null
}

/** A form that passed validation, ready to be saved. */
data class ValidTransaction(
    val amountMinor: Long,
    val currencyCode: String,
    val category: Category,
    val date: LocalDate,
    val note: String?,
)

/** Result of [validate]: either a saveable transaction or the errors to show. */
sealed interface FormValidation {
    /** Every field is acceptable. */
    data class Valid(val transaction: ValidTransaction) : FormValidation

    /** At least one field needs fixing. */
    data class Invalid(val errors: TransactionFormErrors) : FormValidation
}

/**
 * Problem with a typed money amount, or null if it is acceptable: present, a number, no
 * more decimal places than [currencyCode] has, above zero and at most 1,000,000. Shared by
 * the expense form and the budget and limit dialogs so they accept exactly the same input.
 */
@StringRes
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

/**
 * Checks every field and reports all problems at once, so the user can fix them in one pass.
 * [today] is passed in so the future-date rule can be tested. [hasRate] is false when the
 * chosen currency needs conversion but no rate has ever been downloaded for it; saving is
 * then refused rather than guessing a rate.
 */
fun TransactionFormState.validate(today: LocalDate, hasRate: Boolean): FormValidation {
    val parsed = parseAmount(amountText, currencyCode)
    val amountError = amountInputError(amountText, currencyCode)
    val errors = TransactionFormErrors(
        amount = amountError,
        currency = if (hasRate) null else R.string.error_rate_missing,
        category = if (category == null) R.string.error_category_required else null,
        date = if (date.isAfter(today)) R.string.error_date_future else null,
    )
    if (!errors.isEmpty || category == null || parsed !is ParsedAmount.Valid) {
        return FormValidation.Invalid(errors)
    }
    return FormValidation.Valid(
        ValidTransaction(
            amountMinor = parsed.minor,
            currencyCode = currencyCode,
            category = category,
            date = date,
            note = sanitiseNote(note),
        ),
    )
}

/**
 * Cleans a note before it is stored: control characters are removed (they can come in
 * through paste), whitespace is trimmed, the length is capped, and an empty note becomes null.
 */
fun sanitiseNote(raw: String): String? =
    raw.filterNot { it.isISOControl() }.trim().take(NOTE_MAX_LENGTH).ifEmpty { null }

/**
 * Fields shared by the add and edit screens, plus the save button. Stateless: every change
 * goes back to the ViewModel through the callbacks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionFormFields(
    form: TransactionFormState,
    conversion: ConversionState,
    isSaving: Boolean,
    onAmountChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onCategoryChange: (Category) -> Unit,
    onDateClick: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onDatePickerDismiss: () -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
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
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        CurrencyField(
            selected = form.currencyCode,
            currencies = conversion.currencies,
            onSelect = onCurrencyChange,
            label = stringResource(R.string.field_currency),
            errorRes = form.errors.currency,
        )
        if (form.currencyCode != conversion.homeCurrency) {
            ConversionPreview(form = form, conversion = conversion, today = today)
        }

        CategoryField(
            selected = form.category,
            errorRes = form.errors.category,
            onCategoryChange = onCategoryChange,
        )

        OutlinedTextField(
            value = form.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.field_date)) },
            trailingIcon = {
                IconButton(onClick = onDateClick) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = stringResource(R.string.action_choose_date),
                    )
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
            supportingText = {
                Text(stringResource(R.string.note_counter, form.note.length, NOTE_MAX_LENGTH))
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = onSave,
            enabled = !isSaving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.action_save))
        }
    }

    if (form.showDatePicker) {
        TransactionDatePickerDialog(
            initial = form.date,
            today = today,
            onDateSelected = onDateSelected,
            onDismiss = onDatePickerDismiss,
        )
    }
}

/**
 * What the form needs to know about currencies: the choices, the home currency, and the rate
 * for the selected currency (null if none has ever been downloaded).
 */
data class ConversionState(
    val homeCurrency: String,
    val currencies: List<String>,
    val quote: RateQuote? = null,
    val isFetchingRate: Boolean = false,
)

/**
 * Live home-currency value of the amount being typed, the rate behind it and its age, or an
 * explanation when no rate exists. Uses the same conversion as saving, so the preview and
 * the stored amount always agree.
 */
@Composable
private fun ConversionPreview(form: TransactionFormState, conversion: ConversionState, today: LocalDate) {
    val quote = conversion.quote
    if (quote == null) {
        Text(
            text = if (conversion.isFetchingRate) {
                stringResource(R.string.rate_fetching)
            } else {
                stringResource(R.string.rate_missing_explained, form.currencyCode)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (conversion.isFetchingRate) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
        )
        return
    }
    val parsed = parseAmount(form.amountText, form.currencyCode)
    Column {
        if (parsed is ParsedAmount.Valid) {
            val converted = convertToHome(parsed.minor, form.currencyCode, conversion.homeCurrency, quote.rate)
            Text(
                text = stringResource(R.string.conversion_preview, formatAmount(converted, conversion.homeCurrency)),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = rateLine(quote),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            // A quote without checkedAt is the rate saved with the expense being edited.
            text = if (quote.checkedAt == null) {
                stringResource(R.string.rate_original_kept)
            } else {
                ratesFromText(quote.ratesFrom, today)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (quote.checkedAt != null && isStale(quote.ratesFrom, today)) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryField(
    selected: Category?,
    @StringRes errorRes: Int?,
    onCategoryChange: (Category) -> Unit,
) {
    // Whether the menu is open is the only purely visual state on the form, so it lives here
    // rather than in the ViewModel; rememberSaveable still keeps it across rotation.
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.let { stringResource(it.labelRes) } ?: "",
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
            Category.entries.forEach { category ->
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
private fun TransactionDatePickerDialog(
    initial: LocalDate,
    today: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    // The Material date picker works in UTC milliseconds at midnight, so dates are converted
    // at UTC to avoid shifting a day in time zones behind or ahead of it.
    val todayMillis = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    // The calendar grid is taller than a phone in landscape, so short screens start in the
    // compact text-entry mode; the picker's own toggle still switches to the calendar.
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val shortScreen = windowHeight < CALENDAR_MIN_HEIGHT
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        initialDisplayMode = if (shortScreen) DisplayMode.Input else DisplayMode.Picker,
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
                    state.selectedDateMillis?.let { millis ->
                        onDateSelected(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    } ?: onDismiss()
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    ) {
        DatePicker(state = state)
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
                homeCurrency = "GBP",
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
            onAmountChange = {},
            onCurrencyChange = {},
            onCategoryChange = {},
            onDateClick = {},
            onDateSelected = {},
            onDatePickerDismiss = {},
            onNoteChange = {},
            onSave = {},
            today = LocalDate.of(2026, 11, 15),
        )
    }
}
