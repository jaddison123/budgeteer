package com.jude.budgeteer.ui.transactions

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.formatAmountForInput
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Everything the expense detail screen shows, in view or edit mode. */
data class TransactionDetailUiState(
    val today: LocalDate,
    val conversion: ConversionState,
    val isLoading: Boolean = true,
    val transaction: TransactionEntity? = null,
    /** True when no expense has this id (for example, it was deleted elsewhere). */
    val notFound: Boolean = false,
    @param:StringRes val loadError: Int? = null,
    /** Non-null while editing; holds the in-progress changes. */
    val editForm: TransactionFormState? = null,
    val isSaving: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    val isDeleting: Boolean = false,
    /** Set once the expense is deleted; the screen then navigates back. */
    val deleted: Boolean = false,
    @param:StringRes val errorMessage: Int? = null,
)

/** Loads one expense and handles editing and deleting it. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionDetailViewModel(
    private val transactionId: Long,
    private val transactionRepository: TransactionRepository,
    private val rateRepository: RateRepository,
    homeCurrency: Flow<String>,
    /** Called after edits are saved; the app uses it to check budgets for alerts. */
    private val onExpenseSaved: () -> Unit = {},
    today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    // The home currency is empty until settings load; it is only needed once editing starts.
    private val _uiState = MutableStateFlow(
        TransactionDetailUiState(
            today = today(),
            conversion = ConversionState(homeCurrency = "", currencies = emptyList()),
        ),
    )

    /** Current screen state. */
    val uiState: StateFlow<TransactionDetailUiState> = _uiState.asStateFlow()

    private val home: String get() = _uiState.value.conversion.homeCurrency

    init {
        viewModelScope.launch {
            transactionRepository.observe(transactionId)
                .catch {
                    _uiState.update { it.copy(isLoading = false, loadError = R.string.error_load_transaction) }
                }
                .collect { transaction ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            transaction = transaction,
                            // Our own delete also makes the row disappear; that is not "not found".
                            notFound = transaction == null && !it.isDeleting,
                        )
                    }
                }
        }
        viewModelScope.launch {
            homeCurrency.collect { code -> updateConversion { it.copy(homeCurrency = code) } }
        }
        viewModelScope.launch {
            homeCurrency
                .flatMapLatest { code -> rateRepository.observeCurrencies(code) }
                .catch { emit(listOf(home)) }
                .collect { codes -> updateConversion { it.copy(currencies = codes) } }
        }
        // While editing, follow the latest stored rate for whichever currency is selected.
        viewModelScope.launch {
            _uiState.map { it.conversion.homeCurrency to it.editForm?.currencyCode }
                .distinctUntilChanged()
                .flatMapLatest { (base, code) ->
                    if (code == null || base.isEmpty() || code == base) flowOf(null) else rateRepository.observeRate(base, code)
                }
                .catch { emit(null) }
                .collect { latest -> _uiState.update { it.withQuote(latest) } }
        }
    }

    /** Switches to edit mode, starting from the stored values. */
    fun onEditClick() {
        val transaction = _uiState.value.transaction ?: return
        if (home.isEmpty()) return
        _uiState.update {
            it.copy(
                editForm = TransactionFormState(
                    amountText = formatAmountForInput(transaction.amountMinor, transaction.currencyCode),
                    currencyCode = transaction.currencyCode,
                    category = transaction.category,
                    date = transaction.date,
                    note = transaction.note.orEmpty(),
                ),
            ).withQuote(it.conversion.quote)
        }
    }

    /** Leaves edit mode and discards unsaved changes. */
    fun onCancelEdit() = _uiState.update { it.copy(editForm = null) }

    /** Updates the amount text and clears its error. */
    fun onAmountChange(text: String) = updateForm {
        it.copy(amountText = text, errors = it.errors.copy(amount = null))
    }

    /** Switches currency; a new foreign currency triggers a rate check. */
    fun onCurrencyChange(code: String) {
        if (code == _uiState.value.editForm?.currencyCode) return
        // One update for both, so the rate observer's new value can't be overwritten by a
        // second update afterwards. withQuote(null) keeps the stored rate if the user has
        // switched back to the expense's original currency.
        _uiState.update { state ->
            val form = state.editForm ?: return@update state
            state.copy(
                editForm = form.copy(currencyCode = code, errors = form.errors.copy(amount = null, currency = null)),
            ).withQuote(null)
        }
        val original = _uiState.value.transaction?.currencyCode
        if (code != home && code != original) fetchRates()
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

    /** Validates the edits and, if they are valid, saves them. */
    fun onSave() {
        val state = _uiState.value
        val existing = state.transaction ?: return
        val form = state.editForm ?: return
        if (state.isSaving) return
        val hasRate = form.currencyCode == state.conversion.homeCurrency ||
            form.currencyCode == existing.currencyCode ||
            state.conversion.quote?.currencyCode == form.currencyCode

        when (val result = form.validate(state.today, hasRate)) {
            is FormValidation.Invalid -> updateForm { it.copy(errors = result.errors) }
            is FormValidation.Valid -> save(existing, result.transaction, state.conversion.quote)
        }
    }

    /** Asks for confirmation before deleting. */
    fun onDeleteClick() = _uiState.update { it.copy(showDeleteConfirm = true) }

    /** Closes the delete confirmation without deleting. */
    fun onDeleteDismiss() = _uiState.update { it.copy(showDeleteConfirm = false) }

    /** Deletes the expense after the user confirmed. */
    fun onDeleteConfirm() {
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(showDeleteConfirm = false, isDeleting = true) }
        viewModelScope.launch {
            val result = transactionRepository.delete(transactionId)
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(deleted = true)
                } else {
                    it.copy(isDeleting = false, errorMessage = R.string.error_delete_failed)
                }
            }
        }
    }

    /** Called after the screen has shown [TransactionDetailUiState.errorMessage]. */
    fun onErrorShown() = _uiState.update { it.copy(errorMessage = null) }

    /**
     * Picks the rate the preview should show. While the currency is unchanged the expense
     * keeps its original rate (see TransactionRepository.update), so that stored rate is
     * shown; for any other currency, [latest] downloaded rate is used.
     */
    private fun TransactionDetailUiState.withQuote(latest: RateQuote?): TransactionDetailUiState {
        val original = transaction
        val code = editForm?.currencyCode
        val quote = if (original != null && code == original.currencyCode && code != original.homeCurrencyCode) {
            RateQuote(
                baseCode = original.homeCurrencyCode,
                currencyCode = original.currencyCode,
                rate = original.rateUsed,
                ratesFrom = original.rateUpdatedAt ?: original.createdAt,
                checkedAt = null,
            )
        } else {
            latest
        }
        return copy(conversion = conversion.copy(quote = quote))
    }

    private fun fetchRates() {
        val base = home
        updateConversion { it.copy(isFetchingRate = true) }
        viewModelScope.launch {
            rateRepository.refresh(base)
            updateConversion { it.copy(isFetchingRate = false) }
        }
    }

    private fun save(existing: TransactionEntity, edits: ValidTransaction, quote: RateQuote?) {
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = transactionRepository.update(
                existing = existing,
                amountMinor = edits.amountMinor,
                currencyCode = edits.currencyCode,
                quote = quote,
                category = edits.category,
                date = edits.date,
                note = edits.note,
            )
            if (result.isSuccess) onExpenseSaved()
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(isSaving = false, editForm = null)
                } else {
                    it.copy(isSaving = false, errorMessage = saveErrorMessage(result.exceptionOrNull()))
                }
            }
        }
    }

    private fun updateForm(change: (TransactionFormState) -> TransactionFormState) =
        _uiState.update { state -> state.editForm?.let { state.copy(editForm = change(it)) } ?: state }

    private fun updateConversion(change: (ConversionState) -> ConversionState) =
        _uiState.update { it.copy(conversion = change(it.conversion)) }

    companion object {
        /** Builds the ViewModel for one expense; each id gets its own instance. */
        fun factory(transactionId: Long) = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                TransactionDetailViewModel(
                    transactionId = transactionId,
                    transactionRepository = container.transactionRepository,
                    rateRepository = container.rateRepository,
                    homeCurrency = container.settingsRepository.homeCurrency,
                    onExpenseSaved = container.workScheduler::checkBudgetsSoon,
                )
            }
        }
    }
}
