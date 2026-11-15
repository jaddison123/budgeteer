package com.jude.budgeteer.ui.transactions

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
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

/** Everything the Transactions screen shows, in either layout. */
data class TransactionsUiState(
    val month: YearMonth,
    val today: LocalDate,
    val categoryFilter: Category? = null,
    val isLoading: Boolean = true,
    val days: List<DayGroup> = emptyList(),
    @param:StringRes val errorMessage: Int? = null,
    /** The expense open in the detail pane (or full screen on narrow layouts). */
    val selectedId: Long? = null,
) {
    /** Expenses can't be in the future, so there is nothing to browse past this month. */
    val canGoToNextMonth: Boolean get() = month < YearMonth.from(today)
}

/** Loads a month of expenses, applies the category filter and tracks the selected expense. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(
    private val repository: TransactionRepository,
    private val savedStateHandle: SavedStateHandle,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val today = MutableStateFlow(clock())
    private val month = MutableStateFlow(YearMonth.from(today.value))
    private val categoryFilter = MutableStateFlow<Category?>(null)

    // Kept in SavedStateHandle so the open expense also survives the process being killed.
    private val selectedId = savedStateHandle.getStateFlow<Long?>(KEY_SELECTED_ID, null)

    // Only the month and filter change the query; selection and date are layered on top so
    // that tapping an expense never re-reads the database.
    private val listState =
        combine(month, categoryFilter, ::Pair).flatMapLatest { (month, filter) ->
            repository.observeMonth(month)
                .map { transactions ->
                    TransactionsUiState(
                        month = month,
                        today = today.value,
                        categoryFilter = filter,
                        isLoading = false,
                        days = groupByDay(transactions, filter),
                    )
                }
                .onStart { emit(TransactionsUiState(month, today.value, filter)) }
                // Caught per month so that switching month after an error retries the query.
                .catch {
                    emit(
                        TransactionsUiState(
                            month = month,
                            today = today.value,
                            categoryFilter = filter,
                            isLoading = false,
                            errorMessage = R.string.error_load_transactions,
                        ),
                    )
                }
        }

    /** Current screen state; recomputed whenever the month, filter, selection or data change. */
    val uiState: StateFlow<TransactionsUiState> =
        combine(listState, today, selectedId) { list, date, selected ->
            list.copy(today = date, selectedId = selected)
        }.stateIn(
            scope = viewModelScope,
            // Keeps the query alive briefly across rotation instead of restarting it.
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransactionsUiState(month.value, today.value, selectedId = selectedId.value),
        )

    /**
     * Called when the screen resumes. If the date has changed since the screen opened (the
     * app was left open past midnight), "Today" headers and the month limit catch up.
     */
    fun onResume() {
        val now = clock()
        if (now != today.value) today.value = now
    }

    /** Shows the month before the current one. */
    fun onPreviousMonth() = month.update { it.minusMonths(1) }

    /** Shows the following month, never going past the current month. */
    fun onNextMonth() = month.update { if (it < YearMonth.from(today.value)) it.plusMonths(1) else it }

    /** Shows only [category], or everything when null. */
    fun onCategoryFilterChange(category: Category?) = categoryFilter.update { category }

    /** Opens [id] in the detail pane. */
    fun onTransactionSelected(id: Long) {
        savedStateHandle[KEY_SELECTED_ID] = id
    }

    /** Closes the detail pane, for example after Back or a delete. */
    fun onSelectionCleared() {
        savedStateHandle[KEY_SELECTED_ID] = null
    }

    companion object {
        private const val KEY_SELECTED_ID = "selected_transaction_id"

        /** Builds the ViewModel with the shared repository and this screen's saved state. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as BudgeteerApplication
                TransactionsViewModel(app.container.transactionRepository, createSavedStateHandle())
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
