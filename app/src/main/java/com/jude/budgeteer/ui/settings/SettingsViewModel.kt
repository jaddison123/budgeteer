package com.jude.budgeteer.ui.settings

import androidx.annotation.StringRes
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

/** Which amount the budget dialog is editing. */
sealed interface BudgetTarget {
    /** The overall monthly budget. */
    data object Monthly : BudgetTarget

    /** The limit for one category. */
    data class Limit(val category: Category) : BudgetTarget
}

/** The open budget or limit dialog and what has been typed into it. */
data class AmountDialogState(
    val target: BudgetTarget,
    val text: String,
    /** True when a value is already stored, so "Remove" makes sense. */
    val canRemove: Boolean,
    @param:StringRes val error: Int? = null,
)

/** Why a notification switch could not be turned on. */
enum class PermissionDenial {
    /** Refused, but Android will ask again next time. */
    CAN_ASK_AGAIN,

    /** Refused permanently; only system settings can change it now. */
    BLOCKED,
}

/** Everything the Settings screen shows. */
data class SettingsUiState(
    val isLoading: Boolean = true,
    val settings: Settings = Settings(),
    val dialog: AmountDialogState? = null,
    /** A one-off error for the Snackbar, such as a failed save. */
    @param:StringRes val message: Int? = null,
    /** Set when the screen should show the system permission prompt; cleared once shown. */
    val requestPermission: Boolean = false,
    val permissionDenial: PermissionDenial? = null,
    /** True when notifications are switched off for the app in system settings. */
    val notificationsBlocked: Boolean = false,
) {
    /** True when alerts are on but the user won't actually see them. */
    val showBlockedWarning: Boolean
        get() = notificationsBlocked && permissionDenial == null && settings.budgetAlertsEnabled

    /** Sum of all category limits, for the "more than your budget" note. */
    val limitsTotalMinor: Long get() = settings.categoryLimits.values.sum()
}

/** Monthly budget, category limits and the budget alerts switch. */
class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    /** Runs a budget check now, so turning alerts on reports anything already due. */
    private val checkBudgetsNow: () -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())

    /** Current screen state. */
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(isLoading = false, settings = settings) }
            }
        }
    }

    /** Opens the dialog for the monthly budget. */
    fun onBudgetClick() = openDialog(BudgetTarget.Monthly, _uiState.value.settings.monthlyBudgetMinor)

    /** Opens the dialog for one category's limit. */
    fun onLimitClick(category: Category) =
        openDialog(BudgetTarget.Limit(category), _uiState.value.settings.categoryLimits[category])

    /** Updates the dialog's text and clears its error. */
    fun onDialogTextChange(text: String) =
        _uiState.update { state -> state.copy(dialog = state.dialog?.copy(text = text, error = null)) }

    /** Closes the dialog without saving. */
    fun onDialogDismiss() = _uiState.update { it.copy(dialog = null) }

    /** Validates and stores the dialog's amount. */
    fun onDialogSave() {
        val state = _uiState.value
        val dialog = state.dialog ?: return
        val error = amountInputError(dialog.text, HOME_CURRENCY)
        val parsed = parseAmount(dialog.text, HOME_CURRENCY)
        if (error != null || parsed !is ParsedAmount.Valid) {
            _uiState.update { it.copy(dialog = dialog.copy(error = error ?: R.string.error_amount_invalid)) }
            return
        }
        store(dialog.target, parsed.minor)
    }

    /** Clears the stored budget or limit. */
    fun onDialogRemove() {
        val dialog = _uiState.value.dialog ?: return
        store(dialog.target, null)
    }

    /** Called after the screen has shown [SettingsUiState.message]. */
    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    /**
     * The budget alerts switch was flipped. Turning it on is the moment the permission is
     * needed, so if it isn't granted yet the screen is asked to request it first.
     */
    fun onBudgetAlertsToggle(enabled: Boolean, hasPermission: Boolean) {
        when {
            !enabled -> setBudgetAlertsEnabled(false)
            hasPermission -> setBudgetAlertsEnabled(true)
            else -> _uiState.update { it.copy(requestPermission = true, permissionDenial = null) }
        }
    }

    /** The screen has launched the permission prompt. */
    fun onPermissionRequestLaunched() = _uiState.update { it.copy(requestPermission = false) }

    /**
     * Result of the permission prompt. [canAskAgain] is false when Android will no longer
     * show the prompt, in which case the user is pointed to system settings instead.
     */
    fun onPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        _uiState.update {
            it.copy(
                permissionDenial = when {
                    granted -> null
                    canAskAgain -> PermissionDenial.CAN_ASK_AGAIN
                    else -> PermissionDenial.BLOCKED
                },
            )
        }
        if (granted) setBudgetAlertsEnabled(true)
    }

    /** Called whenever the screen resumes, since the user may have changed system settings. */
    fun onNotificationAvailabilityChecked(allowed: Boolean) = _uiState.update {
        it.copy(notificationsBlocked = !allowed, permissionDenial = if (allowed) null else it.permissionDenial)
    }

    private fun setBudgetAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val result = settingsRepository.setBudgetAlertsEnabled(enabled)
            when {
                result.isFailure -> _uiState.update { it.copy(message = R.string.error_settings_save) }
                enabled -> checkBudgetsNow()
            }
        }
    }

    private fun openDialog(target: BudgetTarget, currentMinor: Long?) {
        _uiState.update {
            it.copy(
                dialog = AmountDialogState(
                    target = target,
                    text = currentMinor?.let { minor -> formatAmountForInput(minor, HOME_CURRENCY) }.orEmpty(),
                    canRemove = currentMinor != null,
                ),
            )
        }
    }

    private fun store(target: BudgetTarget, minor: Long?) {
        viewModelScope.launch {
            val result = when (target) {
                BudgetTarget.Monthly -> settingsRepository.setMonthlyBudget(minor)
                is BudgetTarget.Limit -> settingsRepository.setCategoryLimit(target.category, minor)
            }
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(dialog = null)
                } else {
                    it.copy(message = R.string.error_settings_save)
                }
            }
        }
    }

    companion object {
        /** Builds the ViewModel with the shared repositories from the app container. */
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                SettingsViewModel(
                    settingsRepository = container.settingsRepository,
                    checkBudgetsNow = container.workScheduler::checkBudgetsSoon,
                )
            }
        }
    }
}
