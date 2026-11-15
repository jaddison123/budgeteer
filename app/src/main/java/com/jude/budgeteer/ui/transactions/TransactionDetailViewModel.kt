package com.jude.budgeteer.ui.transactions

import androidx.annotation.StringRes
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
import com.jude.budgeteer.data.formatAmountForInput
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.data.repository.TransactionRepository
import com.jude.budgeteer.ui.navigation.TransactionDetailRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Everything the expense detail screen shows, in view or edit mode. */
data class TransactionDetailUiState(
    val today: LocalDate,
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
class TransactionDetailViewModel(
    private val transactionId: Long,
    private val repository: TransactionRepository,
    today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionDetailUiState(today = today()))

    /** Current screen state. */
    val uiState: StateFlow<TransactionDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observe(transactionId)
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
    }

    /** Switches to edit mode, starting from the stored values. */
    fun onEditClick() {
        val transaction = _uiState.value.transaction ?: return
        _uiState.update {
            it.copy(
                editForm = TransactionFormState(
                    amountText = formatAmountForInput(transaction.amountMinor, transaction.currencyCode),
                    category = transaction.category,
                    date = transaction.date,
                    note = transaction.note.orEmpty(),
                ),
            )
        }
    }

    /** Leaves edit mode and discards unsaved changes. */
    fun onCancelEdit() = _uiState.update { it.copy(editForm = null) }

    /** Updates the amount text and clears its error. */
    fun onAmountChange(text: String) = updateForm {
        it.copy(amountText = text, errors = it.errors.copy(amount = null))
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
        when (val result = form.validate(existing.currencyCode, state.today)) {
            is FormValidation.Invalid -> updateForm { it.copy(errors = result.errors) }
            is FormValidation.Valid -> save(existing, result.transaction)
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
            val result = repository.delete(transactionId)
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

    private fun save(existing: TransactionEntity, edits: ValidTransaction) {
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = repository.update(
                existing = existing,
                amountMinor = edits.amountMinor,
                category = edits.category,
                date = edits.date,
                note = edits.note,
            )
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(isSaving = false, editForm = null)
                } else {
                    it.copy(isSaving = false, errorMessage = R.string.error_save_failed)
                }
            }
        }
    }

    private fun updateForm(change: (TransactionFormState) -> TransactionFormState) =
        _uiState.update { state -> state.editForm?.let { state.copy(editForm = change(it)) } ?: state }

    companion object {
        /** Builds the ViewModel for the expense id in the navigation route. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as BudgeteerApplication
                val route = createSavedStateHandle().toRoute<TransactionDetailRoute>()
                TransactionDetailViewModel(route.transactionId, app.container.transactionRepository)
            }
        }
    }
}
