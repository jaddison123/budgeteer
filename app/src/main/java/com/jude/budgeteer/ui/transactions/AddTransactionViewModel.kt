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
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Everything the Add expense screen shows. */
data class AddTransactionUiState(
    val form: TransactionFormState,
    val currencyCode: String,
    val today: LocalDate,
    val isSaving: Boolean = false,
    /** Set once the expense is stored; the screen then navigates back. */
    val saved: Boolean = false,
    @param:StringRes val errorMessage: Int? = null,
)

/** Holds the add form, validates it and saves the new expense. */
class AddTransactionViewModel(
    private val repository: TransactionRepository,
    today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        today().let { date ->
            AddTransactionUiState(
                form = TransactionFormState(date = date),
                currencyCode = repository.currencyCode,
                today = date,
            )
        },
    )

    /** Current screen state. */
    val uiState: StateFlow<AddTransactionUiState> = _uiState.asStateFlow()

    /** Updates the amount text and clears its error so the message doesn't linger. */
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

    /** Validates and, if everything is valid, saves the expense. */
    fun onSave() {
        val state = _uiState.value
        if (state.isSaving) return
        when (val result = state.form.validate(state.currencyCode, state.today)) {
            is FormValidation.Invalid -> updateForm { it.copy(errors = result.errors) }
            is FormValidation.Valid -> save(result.transaction)
        }
    }

    /** Called after the screen has shown [AddTransactionUiState.errorMessage]. */
    fun onErrorShown() = _uiState.update { it.copy(errorMessage = null) }

    private fun save(transaction: ValidTransaction) {
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = repository.add(
                amountMinor = transaction.amountMinor,
                category = transaction.category,
                date = transaction.date,
                note = transaction.note,
            )
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(isSaving = false, saved = true)
                } else {
                    it.copy(isSaving = false, errorMessage = R.string.error_save_failed)
                }
            }
        }
    }

    private fun updateForm(change: (TransactionFormState) -> TransactionFormState) =
        _uiState.update { it.copy(form = change(it.form)) }

    companion object {
        /** Builds the ViewModel with the shared repository from the app container. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as BudgeteerApplication
                AddTransactionViewModel(app.container.transactionRepository)
            }
        }
    }
}
