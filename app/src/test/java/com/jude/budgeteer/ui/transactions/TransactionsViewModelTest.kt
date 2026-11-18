package com.jude.budgeteer.ui.transactions

import com.jude.budgeteer.FakeTransactionDao
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModelTest {

    private val dao = FakeTransactionDao()
    private val repository = TransactionRepository(dao)
    private val today = LocalDate.of(2026, 11, 15)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun expense(id: Long, date: LocalDate, category: Category, createdSecond: Long) = TransactionEntity(
        id = id,
        amountMinor = 100 * id,
        currencyCode = "GBP",
        convertedAmountMinor = 100 * id,
        homeCurrencyCode = "GBP",
        rateUsed = BigDecimal.ONE,
        category = category,
        date = date,
        note = null,
        createdAt = Instant.ofEpochSecond(createdSecond),
    )

    private fun createViewModel() = TransactionsViewModel(repository, today)

    @Test
    fun `expenses are grouped by day, newest first`() {
        dao.rows.value = listOf(
            expense(1, LocalDate.of(2026, 11, 10), Category.RENT, createdSecond = 1),
            expense(2, LocalDate.of(2026, 11, 15), Category.GROCERIES, createdSecond = 2),
            expense(3, LocalDate.of(2026, 11, 15), Category.SOCIAL, createdSecond = 3),
            expense(4, LocalDate.of(2026, 10, 31), Category.OTHER, createdSecond = 4),
        )
        val state = createViewModel().uiState.value

        assertFalse(state.isLoading)
        assertEquals(listOf(LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 10)), state.days.map { it.date })
        assertEquals(listOf(3L, 2L), state.days.first().transactions.map { it.id })
    }

    @Test
    fun `category filter keeps only matching expenses`() {
        dao.rows.value = listOf(
            expense(1, today, Category.GROCERIES, createdSecond = 1),
            expense(2, today, Category.SOCIAL, createdSecond = 2),
        )
        val viewModel = createViewModel()
        viewModel.onCategoryFilterChange(Category.GROCERIES)
        assertEquals(listOf(1L), viewModel.uiState.value.days.single().transactions.map { it.id })

        viewModel.onCategoryFilterChange(Category.RENT)
        val state = viewModel.uiState.value
        assertTrue(state.days.isEmpty())
        assertFalse(state.isLoading)
        assertEquals(Category.RENT, state.categoryFilter)
    }

    @Test
    fun `month navigation stops at the current month`() {
        dao.rows.value = listOf(expense(1, LocalDate.of(2026, 10, 3), Category.TRANSPORT, createdSecond = 1))
        val viewModel = createViewModel()
        assertFalse(viewModel.uiState.value.canGoToNextMonth)

        viewModel.onNextMonth()
        assertEquals(YearMonth.of(2026, 11), viewModel.uiState.value.month)

        viewModel.onPreviousMonth()
        val october = viewModel.uiState.value
        assertEquals(YearMonth.of(2026, 10), october.month)
        assertTrue(october.canGoToNextMonth)
        assertEquals(listOf(1L), october.days.single().transactions.map { it.id })
    }
}
