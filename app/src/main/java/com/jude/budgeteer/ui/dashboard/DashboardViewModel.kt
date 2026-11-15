package com.jude.budgeteer.ui.dashboard

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.BudgetSummary
import com.jude.budgeteer.data.repository.SettingsRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import com.jude.budgeteer.data.summarise
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

/** Everything the Dashboard shows. */
data class DashboardUiState(
    val month: YearMonth,
    val isLoading: Boolean = true,
    val homeCurrency: String = "",
    val summary: BudgetSummary? = null,
    @param:StringRes val errorMessage: Int? = null,
)

/** This month's spending against the budget and category limits. */
class DashboardViewModel(
    transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
    today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val month = YearMonth.from(today())

    /** Current screen state; recalculated whenever an expense or a setting changes. */
    val uiState: StateFlow<DashboardUiState> =
        combine(
            settingsRepository.settings,
            transactionRepository.observeCategoryTotals(month),
        ) { settings, totals ->
            DashboardUiState(
                month = month,
                isLoading = false,
                homeCurrency = settings.homeCurrency,
                summary = summarise(totals, settings.monthlyBudgetMinor, settings.categoryLimits),
            )
        }
            .catch { emit(DashboardUiState(month, isLoading = false, errorMessage = R.string.error_load_dashboard)) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = DashboardUiState(month),
            )

    companion object {
        /** Builds the ViewModel with the shared repositories from the app container. */
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                DashboardViewModel(container.transactionRepository, container.settingsRepository)
            }
        }
    }
}
