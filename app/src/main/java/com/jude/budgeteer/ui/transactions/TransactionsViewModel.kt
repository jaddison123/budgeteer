package com.jude.budgeteer.ui.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class DayGroup(val date: LocalDate, val transactions: List<TransactionEntity>)

data class TransactionsUiState(
    val month: YearMonth,
    val today: LocalDate,
    val categoryFilter: Category? = null,
    val isLoading: Boolean = true,
    val days: List<DayGroup> = emptyList(),
    val errorMessage: Int? = null,
) {
    // Expenses can't be in the future, so stop at the current month.
    val canGoToNextMonth: Boolean get() = month < YearMonth.from(today)
}

class TransactionsViewModel(
    private val repository: TransactionRepository,
    today: LocalDate = LocalDate.now(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionsUiState(month = YearMonth.from(today), today = today))
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    // Kept so changing the filter doesn't need another database query.
    private var monthTransactions: List<TransactionEntity> = emptyList()
    private var loadJob: Job? = null

    init {
        loadMonth()
    }

    fun onPreviousMonth() {
        _uiState.update { it.copy(month = it.month.minusMonths(1)) }
        loadMonth()
    }

    fun onNextMonth() {
        if (!_uiState.value.canGoToNextMonth) return
        _uiState.update { it.copy(month = it.month.plusMonths(1)) }
        loadMonth()
    }

    fun onCategoryFilterChange(category: Category?) {
        _uiState.update { it.copy(categoryFilter = category, days = groupByDay(monthTransactions, category)) }
    }

    // Stops watching the old month before watching the new one.
    private fun loadMonth() {
        loadJob?.cancel()
        val month = _uiState.value.month
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        loadJob = viewModelScope.launch {
            repository.observeMonth(month)
                .catch {
                    _uiState.update { it.copy(isLoading = false, errorMessage = R.string.error_load_transactions) }
                }
                .collect { transactions ->
                    monthTransactions = transactions
                    _uiState.update { it.copy(isLoading = false, days = groupByDay(transactions, it.categoryFilter)) }
                }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as BudgeteerApplication
                TransactionsViewModel(app.container.transactionRepository)
            }
        }
    }
}

// The query already returns newest first, so the groups stay in that order.
private fun groupByDay(transactions: List<TransactionEntity>, filter: Category?): List<DayGroup> {
    val filtered = transactions.filter { filter == null || it.category == filter }
    return filtered.groupBy { it.date }.map { (date, items) -> DayGroup(date, items) }
}
