package com.jude.budgeteer.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.BudgetSummary
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.repository.Settings
import com.jude.budgeteer.data.repository.SettingsRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import com.jude.budgeteer.data.summarise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

data class DashboardUiState(
    val month: YearMonth,
    val isLoading: Boolean = true,
    val summary: BudgetSummary? = null,
    val errorMessage: Int? = null,
)

class DashboardViewModel(
    transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState(month = YearMonth.now()))
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    // The summary needs both of these, so it is only built once both have loaded.
    private var settings: Settings? = null
    private var totals: Map<Category, Long>? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect {
                settings = it
                updateSummary()
            }
        }
        viewModelScope.launch {
            transactionRepository.observeCategoryTotals(_uiState.value.month)
                .catch { _uiState.update { it.copy(isLoading = false, errorMessage = R.string.error_load_dashboard) } }
                .collect {
                    totals = it
                    updateSummary()
                }
        }
    }

    private fun updateSummary() {
        val settings = settings ?: return
        val totals = totals ?: return
        val summary = summarise(totals, settings.monthlyBudgetMinor, settings.categoryLimits)
        _uiState.update { it.copy(isLoading = false, summary = summary) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                DashboardViewModel(container.transactionRepository, container.settingsRepository)
            }
        }
    }
}
