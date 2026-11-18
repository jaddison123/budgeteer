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
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.Settings
import com.jude.budgeteer.data.repository.SettingsRepository
import com.jude.budgeteer.ui.transactions.amountInputError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// category is null when editing the monthly budget.
data class AmountDialogState(
    val category: Category?,
    val text: String,
    val canRemove: Boolean,
    val error: Int? = null,
)

enum class PermissionDenial { CAN_ASK_AGAIN, BLOCKED }

data class SettingsUiState(
    val isLoading: Boolean = true,
    val settings: Settings = Settings(),
    val dialog: AmountDialogState? = null,
    val message: Int? = null,
    val requestPermission: Boolean = false,
    val permissionDenial: PermissionDenial? = null,
    val notificationsBlocked: Boolean = false,
) {
    // Alerts are on but switched off in system settings.
    val showBlockedWarning: Boolean
        get() = notificationsBlocked && permissionDenial == null && settings.budgetAlertsEnabled

    val limitsTotalMinor: Long get() = settings.categoryLimits.values.sum()
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val checkBudgetsNow: () -> Unit,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(isLoading = false, settings = settings) }
            }
        }
    }

    fun onBudgetClick() = openDialog(null, _uiState.value.settings.monthlyBudgetMinor)

    fun onLimitClick(category: Category) = openDialog(category, _uiState.value.settings.categoryLimits[category])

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
        store(dialog.category, parsed.minor)
    }

    fun onDialogRemove() {
        val dialog = _uiState.value.dialog ?: return
        store(dialog.category, null)
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    // Turning alerts on is when we ask for the notification permission.
    fun onBudgetAlertsToggle(enabled: Boolean, hasPermission: Boolean) {
        if (!enabled) {
            setBudgetAlertsEnabled(false)
        } else if (hasPermission) {
            setBudgetAlertsEnabled(true)
        } else {
            _uiState.update { it.copy(requestPermission = true, permissionDenial = null) }
        }
    }

    fun onPermissionRequestLaunched() = _uiState.update { it.copy(requestPermission = false) }

    fun onPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        val denial = when {
            granted -> null
            canAskAgain -> PermissionDenial.CAN_ASK_AGAIN
            else -> PermissionDenial.BLOCKED
        }
        _uiState.update { it.copy(permissionDenial = denial) }
        if (granted) setBudgetAlertsEnabled(true)
    }

    // Checked on every resume, since the user may have changed system settings.
    fun onNotificationAvailabilityChecked(allowed: Boolean) = _uiState.update {
        it.copy(notificationsBlocked = !allowed, permissionDenial = if (allowed) null else it.permissionDenial)
    }

    private fun setBudgetAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val result = settingsRepository.setBudgetAlertsEnabled(enabled)
            if (result.isFailure) {
                _uiState.update { it.copy(message = R.string.error_settings_save) }
            } else if (enabled) {
                // Sends the alert straight away if spending is already over 80%.
                checkBudgetsNow()
            }
        }
    }

    private fun openDialog(category: Category?, currentMinor: Long?) {
        val text = if (currentMinor == null) "" else formatAmountForInput(currentMinor, HOME_CURRENCY)
        _uiState.update { it.copy(dialog = AmountDialogState(category, text, canRemove = currentMinor != null)) }
    }

    private fun store(category: Category?, minor: Long?) {
        viewModelScope.launch {
            val result = if (category == null) {
                settingsRepository.setMonthlyBudget(minor)
            } else {
                settingsRepository.setCategoryLimit(category, minor)
            }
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
                SettingsViewModel(container.settingsRepository) { container.workScheduler.checkBudgetsSoon() }
            }
        }
    }
}
