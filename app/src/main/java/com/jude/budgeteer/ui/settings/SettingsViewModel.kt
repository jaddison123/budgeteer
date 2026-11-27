package com.jude.budgeteer.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.ParsedAmount
import com.jude.budgeteer.data.formatAmountForInput
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.SettingsRepository
import com.jude.budgeteer.ui.transactions.amountInputError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BudgetDialogState(
    val text: String,
    val canRemove: Boolean,
    val error: Int? = null,
)

data class SettingsUiState(
    val isLoading: Boolean = true,
    val monthlyBudgetMinor: Long? = null,
    val dialog: BudgetDialogState? = null,
    val message: Int? = null,
)

class SettingsViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.monthlyBudgetMinor.collect { budget ->
                _uiState.update { it.copy(isLoading = false, monthlyBudgetMinor = budget) }
            }
        }
    }

    fun onBudgetClick() {
        val current = _uiState.value.monthlyBudgetMinor
        val text = if (current == null) "" else formatAmountForInput(current, HOME_CURRENCY)
        _uiState.update { it.copy(dialog = BudgetDialogState(text, canRemove = current != null)) }
    }

    fun onDialogTextChange(text: String) =
        _uiState.update { it.copy(dialog = it.dialog?.copy(text = text, error = null)) }

    fun onDialogDismiss() = _uiState.update { it.copy(dialog = null) }

    fun onDialogSave() {
        val dialog = _uiState.value.dialog ?: return
        val error = amountInputError(dialog.text, HOME_CURRENCY)
        val parsed = parseAmount(dialog.text, HOME_CURRENCY)
        if (error != null || parsed !is ParsedAmount.Valid) {
            _uiState.update { it.copy(dialog = dialog.copy(error = error ?: R.string.error_amount_invalid)) }
            return
        }
        store(parsed.minor)
    }

    fun onDialogRemove() = store(null)

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    private fun store(minor: Long?) {
        viewModelScope.launch {
            val result = settingsRepository.setMonthlyBudget(minor)
            if (result.isSuccess) {
                _uiState.update { it.copy(dialog = null) }
            } else {
                _uiState.update { it.copy(message = R.string.error_settings_save) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                SettingsViewModel(container.settingsRepository)
            }
        }
    }
}
