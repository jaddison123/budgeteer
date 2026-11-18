package com.jude.budgeteer.ui.transactions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.ParsedAmount
import com.jude.budgeteer.data.formatAmountForInput
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import com.jude.budgeteer.ui.navigation.TransactionDetailRoute
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TransactionDetailUiState(
    val today: LocalDate,
    val conversion: ConversionState,
    val isLoading: Boolean = true,
    val transaction: TransactionEntity? = null,
    val notFound: Boolean = false,
    val loadError: Int? = null,
    val editForm: TransactionFormState? = null, // null when not editing
    val isSaving: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    val isDeleting: Boolean = false,
    val deleted: Boolean = false,
    val errorMessage: Int? = null,
)

class TransactionDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val transactionRepository: TransactionRepository,
    private val rateRepository: RateRepository,
    private val onExpenseSaved: () -> Unit,
) : ViewModel() {

    private val transactionId = savedStateHandle.toRoute<TransactionDetailRoute>().id

    private val _uiState = MutableStateFlow(
        TransactionDetailUiState(today = LocalDate.now(), conversion = ConversionState(currencies = emptyList())),
    )
    val uiState: StateFlow<TransactionDetailUiState> = _uiState.asStateFlow()

    private var rateJob: Job? = null

    init {
        viewModelScope.launch {
            transactionRepository.observe(transactionId)
                .catch { _uiState.update { it.copy(isLoading = false, loadError = R.string.error_load_transaction) } }
                .collect { transaction ->
                    _uiState.update {
                        // Our own delete also removes the row, that isn't "not found".
                        it.copy(isLoading = false, transaction = transaction, notFound = transaction == null && !it.isDeleting)
                    }
                }
        }
        viewModelScope.launch {
            rateRepository.observeCurrencies()
                .catch { emit(listOf(HOME_CURRENCY)) }
                .collect { codes -> _uiState.update { it.copy(conversion = it.conversion.copy(currencies = codes)) } }
        }
    }

    // Only runs while editing. Stops watching the old currency before watching the new one.
    private fun watchRate(code: String?) {
        rateJob?.cancel()
        if (code == null) return
        rateJob = viewModelScope.launch {
            rateRepository.observeRate(code)
                .catch { emit(null) }
                .collect { latest -> _uiState.update { it.withQuote(latest) } }
        }
    }

    fun onEditClick() {
        val transaction = _uiState.value.transaction ?: return
        val form = TransactionFormState(
            amountText = formatAmountForInput(transaction.amountMinor, transaction.currencyCode),
            currencyCode = transaction.currencyCode,
            category = transaction.category,
            date = transaction.date,
            note = transaction.note.orEmpty(),
        )
        _uiState.update { it.copy(editForm = form).withQuote(null) }
        watchRate(form.currencyCode)
    }

    fun onCancelEdit() {
        _uiState.update { it.copy(editForm = null) }
        watchRate(null)
    }

    fun onAmountChange(text: String) = updateForm {
        it.copy(amountText = text, errors = it.errors.copy(amount = null))
    }

    fun onCurrencyChange(code: String) {
        val form = _uiState.value.editForm ?: return
        if (code == form.currencyCode) return
        _uiState.update {
            it.copy(
                editForm = form.copy(currencyCode = code, errors = form.errors.copy(amount = null, currency = null)),
            ).withQuote(null)
        }
        watchRate(code)
        if (code != HOME_CURRENCY && code != _uiState.value.transaction?.currencyCode) {
            _uiState.update { it.copy(conversion = it.conversion.copy(isFetchingRate = true)) }
            viewModelScope.launch {
                rateRepository.refreshIfStale()
                _uiState.update { it.copy(conversion = it.conversion.copy(isFetchingRate = false)) }
            }
        }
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
        val existing = state.transaction ?: return
        val form = state.editForm ?: return
        if (state.isSaving) return
        val hasRate = form.currencyCode == HOME_CURRENCY ||
            form.currencyCode == existing.currencyCode ||
            state.conversion.quote?.currencyCode == form.currencyCode
        val errors = form.validate(state.today, hasRate)
        val amount = parseAmount(form.amountText, form.currencyCode)
        if (!errors.isEmpty || form.category == null || amount !is ParsedAmount.Valid) {
            updateForm { it.copy(errors = errors) }
            return
        }

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = transactionRepository.update(
                existing = existing,
                amountMinor = amount.minor,
                currencyCode = form.currencyCode,
                quote = state.conversion.quote,
                category = form.category,
                date = form.date,
                note = sanitiseNote(form.note),
            )
            if (result.isSuccess) {
                onExpenseSaved()
                _uiState.update { it.copy(isSaving = false, editForm = null) }
                watchRate(null)
            } else {
                _uiState.update { it.copy(isSaving = false, errorMessage = saveErrorMessage(result.exceptionOrNull())) }
            }
        }
    }

    fun onDeleteClick() = _uiState.update { it.copy(showDeleteConfirm = true) }

    fun onDeleteDismiss() = _uiState.update { it.copy(showDeleteConfirm = false) }

    fun onDeleteConfirm() {
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(showDeleteConfirm = false, isDeleting = true) }
        viewModelScope.launch {
            val result = transactionRepository.delete(transactionId)
            if (result.isSuccess) {
                _uiState.update { it.copy(deleted = true) }
            } else {
                _uiState.update { it.copy(isDeleting = false, errorMessage = R.string.error_delete_failed) }
            }
        }
    }

    fun onErrorShown() = _uiState.update { it.copy(errorMessage = null) }

    // While the currency is unchanged the expense keeps its saved rate (see
    // TransactionRepository.update), so show that instead of the latest one.
    private fun TransactionDetailUiState.withQuote(latest: RateQuote?): TransactionDetailUiState {
        val original = transaction
        val code = editForm?.currencyCode
        var quote = latest
        if (original != null && code == original.currencyCode && code != original.homeCurrencyCode) {
            quote = RateQuote(
                baseCode = original.homeCurrencyCode,
                currencyCode = original.currencyCode,
                rate = original.rateUsed,
                ratesFrom = original.rateUpdatedAt ?: original.createdAt,
                checkedAt = null,
            )
        }
        return copy(conversion = conversion.copy(quote = quote))
    }

    private fun updateForm(change: (TransactionFormState) -> TransactionFormState) {
        _uiState.update { state ->
            if (state.editForm == null) state else state.copy(editForm = change(state.editForm))
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                TransactionDetailViewModel(
                    createSavedStateHandle(),
                    container.transactionRepository,
                    container.rateRepository,
                    onExpenseSaved = { container.workScheduler.checkBudgetsSoon() },
                )
            }
        }
    }
}
