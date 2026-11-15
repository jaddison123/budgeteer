package com.jude.budgeteer.ui.transactions

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.repository.MissingRateException
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Everything the Add expense screen shows. */
data class AddTransactionUiState(
    val form: TransactionFormState,
    val conversion: ConversionState,
    val today: LocalDate,
    val isSaving: Boolean = false,
    /** Set once the expense is stored; the screen then navigates back. */
    val saved: Boolean = false,
    @param:StringRes val errorMessage: Int? = null,
)

/** Holds the add form, keeps the conversion preview current, validates and saves. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddTransactionViewModel(
    private val transactionRepository: TransactionRepository,
    private val rateRepository: RateRepository,
    private val homeCurrency: String,
    today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        today().let { date ->
            AddTransactionUiState(
                form = TransactionFormState(currencyCode = homeCurrency, date = date),
                conversion = ConversionState(homeCurrency = homeCurrency, currencies = listOf(homeCurrency)),
                today = date,
            )
        },
    )

    /** Current screen state. */
    val uiState: StateFlow<AddTransactionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            rateRepository.observeCurrencies(homeCurrency)
                .catch { emit(listOf(homeCurrency)) }
                .collect { codes -> updateConversion { it.copy(currencies = codes) } }
        }
        // Follows whichever currency is selected, so the preview updates as soon as a new
        // rate lands in Room, whether from this screen's fetch or anywhere else.
        viewModelScope.launch {
            _uiState.map { it.form.currencyCode }
                .distinctUntilChanged()
                .flatMapLatest { code -> rateRepository.observeRate(homeCurrency, code) }
                .catch { emit(null) }
                .collect { quote -> updateConversion { it.copy(quote = quote) } }
        }
    }

    /** Updates the amount text and clears its error so the message doesn't linger. */
    fun onAmountChange(text: String) = updateForm {
        it.copy(amountText = text, errors = it.errors.copy(amount = null))
    }

    /**
     * Switches currency. The amount error is cleared too, because whether "12.50" is valid
     * depends on the currency (it isn't for JPY). A foreign currency triggers a rate check.
     */
    fun onCurrencyChange(code: String) {
        if (code == _uiState.value.form.currencyCode) return
        updateForm { it.copy(currencyCode = code, errors = it.errors.copy(amount = null, currency = null)) }
        // Drop the previous currency's rate at once; the observer supplies the new one.
        updateConversion { it.copy(quote = null) }
        if (code != homeCurrency) fetchRates()
    }

    /** Sets the chosen category. */
    fun onCategoryChange(category: Category) = updateForm {
        it.copy(category = category, errors = it.errors.copy(category = null))
    }

    /** Opens the date picker. */
    fun onDateClick() = updateForm { it.copy(showDatePicker = true) }

    /** Applies the picked date and closes the picker. */
    fun onDateSelected(date: LocalDate) = updateForm {
        it.copy(date = date, showDatePicker = false, errors = it.errors.copy(date = null))
    }

    /** Closes the date picker without changing the date. */
    fun onDatePickerDismiss() = updateForm { it.copy(showDatePicker = false) }

    /** Updates the note, stopping at the maximum length. */
    fun onNoteChange(text: String) = updateForm { it.copy(note = text.take(NOTE_MAX_LENGTH)) }

    /** Validates and, if everything is valid, saves the expense. */
    fun onSave() {
        val state = _uiState.value
        if (state.isSaving) return
        val hasRate = state.form.currencyCode == homeCurrency ||
            state.conversion.quote?.currencyCode == state.form.currencyCode

        when (val result = state.form.validate(state.today, hasRate)) {
            is FormValidation.Invalid -> updateForm { it.copy(errors = result.errors) }
            is FormValidation.Valid -> save(result.transaction, state.conversion)
        }
    }

    /** Called after the screen has shown [AddTransactionUiState.errorMessage]. */
    fun onErrorShown() = _uiState.update { it.copy(errorMessage = null) }

    // The outcome is not shown here: if the download fails, the preview keeps showing the
    // stored rate with its age, or explains that there is none.
    private fun fetchRates() {
        updateConversion { it.copy(isFetchingRate = true) }
        viewModelScope.launch {
            rateRepository.refresh(homeCurrency)
            updateConversion { it.copy(isFetchingRate = false) }
        }
    }

    private fun save(transaction: ValidTransaction, conversion: ConversionState) {
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = transactionRepository.add(
                amountMinor = transaction.amountMinor,
                currencyCode = transaction.currencyCode,
                quote = conversion.quote,
                category = transaction.category,
                date = transaction.date,
                note = transaction.note,
            )
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(isSaving = false, saved = true)
                } else {
                    it.copy(isSaving = false, errorMessage = saveErrorMessage(result.exceptionOrNull()))
                }
            }
        }
    }

    private fun updateForm(change: (TransactionFormState) -> TransactionFormState) =
        _uiState.update { it.copy(form = change(it.form)) }

    private fun updateConversion(change: (ConversionState) -> ConversionState) =
        _uiState.update { it.copy(conversion = change(it.conversion)) }

    companion object {
        /** Builds the ViewModel with the shared repositories from the app container. */
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                AddTransactionViewModel(
                    transactionRepository = container.transactionRepository,
                    rateRepository = container.rateRepository,
                    homeCurrency = container.homeCurrency,
                )
            }
        }
    }
}

/** User-facing message for a failed save. */
@StringRes
internal fun saveErrorMessage(error: Throwable?): Int =
    if (error is MissingRateException) R.string.error_rate_missing else R.string.error_save_failed
