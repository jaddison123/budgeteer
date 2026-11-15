package com.jude.budgeteer.ui.transactions

import com.jude.budgeteer.FakeExchangeRateApi
import com.jude.budgeteer.FakeRateDao
import com.jude.budgeteer.FakeTransactionDao
import com.jude.budgeteer.R
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.RateEntity
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * The Add expense screen's ViewModel against real repositories backed by in-memory fakes,
 * so validation, conversion and saving are tested together.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddTransactionViewModelTest {

    private val today = LocalDate.of(2026, 11, 15)
    private val now = Instant.parse("2026-11-15T12:00:00Z")
    private val ratesFrom = Instant.parse("2026-11-15T00:02:32Z")

    private val transactionDao = FakeTransactionDao()
    private val rateDao = FakeRateDao()
    private val api = FakeExchangeRateApi()
    private val homeCurrency = MutableStateFlow("GBP")
    private var savedCallbacks = 0

    private val transactionRepository = TransactionRepository(
        dao = transactionDao,
        homeCurrency = { homeCurrency.value },
        now = { now },
    )
    private val rateRepository = RateRepository(api, rateDao, clock = { now })

    @Before
    fun setUp() {
        // Unconfined runs viewModelScope work immediately, so each call's effects are visible
        // on the next line without manual scheduling.
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = AddTransactionViewModel(
        transactionRepository = transactionRepository,
        rateRepository = rateRepository,
        homeCurrency = homeCurrency,
        onExpenseSaved = { savedCallbacks++ },
        today = { today },
    )

    private fun storeRate(code: String, rate: String) {
        rateDao.rows.value += RateEntity(
            baseCode = "GBP",
            currencyCode = code,
            date = today,
            rate = BigDecimal(rate),
            providerUpdatedAt = ratesFrom,
            // Still in the future, so the ViewModel's refresh won't go to the network.
            nextUpdateAt = now.plusSeconds(3_600),
            fetchedAt = now,
        )
    }

    @Test
    fun `form starts in the home currency once settings load`() {
        val state = createViewModel().uiState.value
        assertFalse(state.isLoading)
        assertEquals("GBP", state.form.currencyCode)
        assertEquals(today, state.form.date)
    }

    @Test
    fun `saving an empty form shows every error and stores nothing`() {
        val viewModel = createViewModel()
        viewModel.onSave()

        val errors = viewModel.uiState.value.form.errors
        assertEquals(R.string.error_amount_required, errors.amount)
        assertEquals(R.string.error_category_required, errors.category)
        assertNull(errors.currency)
        assertTrue(transactionDao.rows.value.isEmpty())
        assertEquals(0, savedCallbacks)
    }

    @Test
    fun `valid home-currency expense is saved with rate 1`() {
        val viewModel = createViewModel()
        viewModel.onAmountChange("12.50")
        viewModel.onCategoryChange(Category.GROCERIES)
        viewModel.onNoteChange("  Weekly shop ")
        viewModel.onSave()

        val saved = transactionDao.rows.value.single()
        assertEquals(1250, saved.amountMinor)
        assertEquals(1250, saved.convertedAmountMinor)
        assertEquals(BigDecimal.ONE, saved.rateUsed)
        assertEquals("Weekly shop", saved.note)
        assertTrue(viewModel.uiState.value.saved)
        assertEquals(1, savedCallbacks)
    }

    @Test
    fun `foreign currency with no rate cannot be saved`() {
        val viewModel = createViewModel()
        viewModel.onCurrencyChange("THB")
        viewModel.onAmountChange("500")
        viewModel.onCategoryChange(Category.SOCIAL)
        viewModel.onSave()

        val state = viewModel.uiState.value
        assertEquals(1, api.calls)
        assertFalse(state.conversion.isFetchingRate)
        assertNull(state.conversion.quote)
        assertEquals(R.string.error_rate_missing, state.form.errors.currency)
        assertTrue(transactionDao.rows.value.isEmpty())
    }

    @Test
    fun `foreign expense is saved with the rate shown in the preview`() {
        storeRate("USD", "1.25")
        val viewModel = createViewModel()
        viewModel.onCurrencyChange("USD")
        viewModel.onAmountChange("12.50")
        viewModel.onCategoryChange(Category.EATING_OUT)

        assertEquals(BigDecimal("1.25"), viewModel.uiState.value.conversion.quote?.rate)
        viewModel.onSave()

        val saved = transactionDao.rows.value.single()
        assertEquals("USD", saved.currencyCode)
        assertEquals(1250, saved.amountMinor)
        assertEquals(1000, saved.convertedAmountMinor)
        assertEquals(BigDecimal("1.25"), saved.rateUsed)
        assertEquals(ratesFrom, saved.rateUpdatedAt)
        assertEquals(0, api.calls)
    }

    @Test
    fun `switching currency drops the previous rate at once`() {
        storeRate("USD", "1.25")
        val viewModel = createViewModel()
        viewModel.onCurrencyChange("USD")
        viewModel.onCurrencyChange("EUR")

        assertNull(viewModel.uiState.value.conversion.quote)
        viewModel.onAmountChange("10")
        viewModel.onCategoryChange(Category.OTHER)
        viewModel.onSave()
        assertEquals(R.string.error_rate_missing, viewModel.uiState.value.form.errors.currency)
    }
}
