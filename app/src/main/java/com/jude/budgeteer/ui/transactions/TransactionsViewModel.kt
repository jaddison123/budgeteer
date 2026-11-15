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
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

/** Expenses that share a date, shown under one header. */
data class DayGroup(val date: LocalDate, val transactions: List<TransactionEntity>)

/** Everything the Transactions list shows. */
data class TransactionsUiState(
    val month: YearMonth,
    val today: LocalDate,
    val categoryFilter: Category? = null,
    val isLoading: Boolean = true,
    val days: List<DayGroup> = emptyList(),
    @param:StringRes val errorMessage: Int? = null,
) {
    /** Expenses can't be in the future, so there is nothing to browse past this month. */
    val canGoToNextMonth: Boolean get() = month < YearMonth.from(today)
}

/** Loads a month of expenses and applies the category filter. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(
    private val repository: TransactionRepository,
    today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val todayDate = today()
    private val month = MutableStateFlow(YearMonth.from(todayDate))
    private val categoryFilter = MutableStateFlow<Category?>(null)

    /** Current screen state; recomputed whenever the month, filter or stored data change. */
    val uiState: StateFlow<TransactionsUiState> =
        combine(month, categoryFilter, ::Pair)
            .flatMapLatest { (month, filter) ->
                repository.observeMonth(month)
                    .map { transactions ->
                        TransactionsUiState(
                            month = month,
                            today = todayDate,
                            categoryFilter = filter,
                            isLoading = false,
                            days = groupByDay(transactions, filter),
                        )
                    }
                    .onStart { emit(TransactionsUiState(month, todayDate, filter)) }
                    // Caught per month so that switching month after an error retries the query.
                    .catch {
                        emit(
                            TransactionsUiState(
                                month = month,
                                today = todayDate,
                                categoryFilter = filter,
                                isLoading = false,
                                errorMessage = R.string.error_load_transactions,
                            ),
                        )
                    }
            }
            .stateIn(
                scope = viewModelScope,
                // Keeps the query alive briefly across rotation instead of restarting it.
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = TransactionsUiState(YearMonth.from(todayDate), todayDate),
            )

    /** Shows the month before the current one. */
    fun onPreviousMonth() = month.update { it.minusMonths(1) }

    /** Shows the following month, never going past the current month. */
    fun onNextMonth() = month.update { if (it < YearMonth.from(todayDate)) it.plusMonths(1) else it }

    /** Shows only [category], or everything when null. */
    fun onCategoryFilterChange(category: Category?) = categoryFilter.update { category }

    companion object {
        /** Builds the ViewModel with the shared repository from the app container. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as BudgeteerApplication
                TransactionsViewModel(app.container.transactionRepository)
            }
        }
    }
}

// The query already returns newest first, so grouping keeps that order for days and items.
private fun groupByDay(transactions: List<TransactionEntity>, filter: Category?): List<DayGroup> =
    transactions
        .filter { filter == null || it.category == filter }
        .groupBy { it.date }
        .map { (date, items) -> DayGroup(date, items) }
