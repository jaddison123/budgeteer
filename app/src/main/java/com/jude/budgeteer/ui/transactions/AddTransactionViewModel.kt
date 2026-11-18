package com.jude.budgeteer.ui.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.ParsedAmount
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.MissingRateException
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class AddTransactionUiState(
    val form: TransactionFormState,
    val conversion: ConversionState,
    val today: LocalDate,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val errorMessage: Int? = null,
)

fun saveErrorMessage(error: Throwable?): Int =
    if (error is MissingRateException) R.string.error_rate_missing else R.string.error_save_failed

class AddTransactionViewModel(
    private val transactionRepository: TransactionRepository,
    private val rateRepository: RateRepository,
    private val onExpenseSaved: () -> Unit = {},
    today: LocalDate = LocalDate.now(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddTransactionUiState(
            form = TransactionFormState(currencyCode = HOME_CURRENCY, date = today),
            conversion = ConversionState(currencies = emptyList()),
            today = today,
        ),
    )
    val uiState: StateFlow<AddTransactionUiState> = _uiState.asStateFlow()

    private var rateJob: Job? = null

    init {
        viewModelScope.launch {
            rateRepository.observeCurrencies()
                .catch { emit(listOf(HOME_CURRENCY)) }
                .collect { codes -> updateConversion { it.copy(currencies = codes) } }
        }
    }

    // Stops watching the old currency's rate before watching the new one.
    private fun watchRate(code: String) {
        rateJob?.cancel()
        rateJob = viewModelScope.launch {
            rateRepository.observeRate(code)
                .catch { emit(null) }
                .collect { quote -> updateConversion { it.copy(quote = quote) } }
        }
    }

    fun onAmountChange(text: String) = updateForm {
        it.copy(amountText = text, errors = it.errors.copy(amount = null))
    }

    fun onCurrencyChange(code: String) {
        if (code == _uiState.value.form.currencyCode) return
        _uiState.update {
            it.copy(
                form = it.form.copy(currencyCode = code, errors = it.form.errors.copy(amount = null, currency = null)),
                conversion = it.conversion.copy(quote = null),
            )
        }
        watchRate(code)
        if (code != HOME_CURRENCY) fetchRates()
    }

    fun onCategoryChange(category: Category) = updateForm {
        it.copy(category = category, errors = it.errors.copy(category = null))
    }

    fun onDateClick() = updateForm { it.copy(showDatePicker = true) }

    fun onDateSelected(date: LocalDate) = updateForm {
        it.copy(date = date, showDatePicker = false, errors = it.errors.copy(date = null))
    }

    fun onDatePickerDismiss() = updateForm { it.copy(showDatePicker = false) }

    fun onNoteChange(text: String) = updateForm { it.copy(note = text.take(NOTE_MAX_LENGTH)) }

    fun onSave() {
        val state = _uiState.value
        if (state.isSaving) return
        val form = state.form
        val hasRate = form.currencyCode == HOME_CURRENCY || state.conversion.quote?.currencyCode == form.currencyCode
        val errors = form.validate(state.today, hasRate)
        val amount = parseAmount(form.amountText, form.currencyCode)
        if (!errors.isEmpty || form.category == null || amount !is ParsedAmount.Valid) {
            updateForm { it.copy(errors = errors) }
            return
        }

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = transactionRepository.add(
                amountMinor = amount.minor,
                currencyCode = form.currencyCode,
                quote = state.conversion.quote,
                category = form.category,
                date = form.date,
                note = sanitiseNote(form.note),
            )
            if (result.isSuccess) {
                onExpenseSaved()
                _uiState.update { it.copy(isSaving = false, saved = true) }
            } else {
                _uiState.update { it.copy(isSaving = false, errorMessage = saveErrorMessage(result.exceptionOrNull())) }
            }
        }
    }

    fun onErrorShown() = _uiState.update { it.copy(errorMessage = null) }

    // If this fails the preview just keeps the stored rate (or explains there isn't one).
    private fun fetchRates() {
        updateConversion { it.copy(isFetchingRate = true) }
        viewModelScope.launch {
            rateRepository.refreshIfStale()
            updateConversion { it.copy(isFetchingRate = false) }
        }
    }

    private fun updateForm(change: (TransactionFormState) -> TransactionFormState) =
        _uiState.update { it.copy(form = change(it.form)) }

    private fun updateConversion(change: (ConversionState) -> ConversionState) =
        _uiState.update { it.copy(conversion = change(it.conversion)) }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                AddTransactionViewModel(
                    container.transactionRepository,
                    container.rateRepository,
                    onExpenseSaved = { container.workScheduler.checkBudgetsSoon() },
                )
            }
        }
    }
}
