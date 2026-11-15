package com.jude.budgeteer.ui.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.ParsedAmount
import com.jude.budgeteer.data.formatAmountForInput
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.HomeCurrencyChange
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.Settings
import com.jude.budgeteer.data.repository.SettingsRepository
import com.jude.budgeteer.ui.currency.messageRes
import com.jude.budgeteer.ui.transactions.amountInputError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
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

/**
 * A one-off message for the Snackbar: [text] with [args] inserted, optionally followed by a
 * [detail] sentence such as why a download failed.
 */
data class SettingsMessage(
    @param:StringRes val text: Int,
    val args: List<String> = emptyList(),
    @param:StringRes val detail: Int? = null,
)

/** Everything the Settings screen shows. */
data class SettingsUiState(
    val isLoading: Boolean = true,
    val settings: Settings = Settings(),
    val currencies: List<String> = emptyList(),
    val dialog: AmountDialogState? = null,
    /** A home currency the user picked and has not yet confirmed. */
    val pendingHomeCurrency: String? = null,
    /** The currency being switched to while the conversion runs. */
    val changingTo: String? = null,
    val message: SettingsMessage? = null,
) {
    /** Sum of all category limits, for the "more than your budget" note. */
    val limitsTotalMinor: Long get() = settings.categoryLimits.values.sum()
}

/** Home currency, monthly budget and category limits. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    rateRepository: RateRepository,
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
        viewModelScope.launch {
            settingsRepository.homeCurrency
                .flatMapLatest { home -> rateRepository.observeCurrencies(home) }
                .catch { emit(emptyList()) }
                .collect { codes -> _uiState.update { it.copy(currencies = codes) } }
        }
    }

    /** Asks for confirmation before switching, because every stored amount is converted. */
    fun onHomeCurrencySelected(code: String) {
        val state = _uiState.value
        if (state.changingTo != null || code == state.settings.homeCurrency) return
        _uiState.update { it.copy(pendingHomeCurrency = code) }
    }

    /** Closes the confirmation without changing anything. */
    fun onHomeCurrencyDismiss() = _uiState.update { it.copy(pendingHomeCurrency = null) }

    /** Converts everything to the confirmed currency and reports the result. */
    fun onHomeCurrencyConfirm() {
        val code = _uiState.value.pendingHomeCurrency ?: return
        _uiState.update { it.copy(pendingHomeCurrency = null, changingTo = code) }
        viewModelScope.launch {
            val message = when (val result = settingsRepository.changeHomeCurrency(code)) {
                HomeCurrencyChange.Changed -> SettingsMessage(R.string.home_currency_changed, listOf(code))
                is HomeCurrencyChange.RatesUnavailable ->
                    SettingsMessage(R.string.home_currency_rates_failed, listOf(code), result.outcome.messageRes())
                is HomeCurrencyChange.MissingRates ->
                    SettingsMessage(R.string.home_currency_missing_rates, listOf(code, result.currencies.joinToString()))
                HomeCurrencyChange.StorageError -> SettingsMessage(R.string.home_currency_storage_error)
            }
            _uiState.update { it.copy(changingTo = null, message = message) }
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
        val currency = state.settings.homeCurrency
        val error = amountInputError(dialog.text, currency)
        val parsed = parseAmount(dialog.text, currency)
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

    private fun openDialog(target: BudgetTarget, currentMinor: Long?) {
        val currency = _uiState.value.settings.homeCurrency
        _uiState.update {
            it.copy(
                dialog = AmountDialogState(
                    target = target,
                    text = currentMinor?.let { minor -> formatAmountForInput(minor, currency) }.orEmpty(),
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
                    it.copy(message = SettingsMessage(R.string.error_settings_save))
                }
            }
        }
    }

    companion object {
        /** Builds the ViewModel with the shared repositories from the app container. */
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                SettingsViewModel(container.settingsRepository, container.rateRepository)
            }
        }
    }
}
