package com.jude.budgeteer.ui.currency

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.HOME_CURRENCY
import com.jude.budgeteer.data.ParsedAmount
import com.jude.budgeteer.data.convertFromHome
import com.jude.budgeteer.data.convertToHome
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.RefreshOutcome
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

data class CurrencyUiState(
    val targetCurrency: String,
    val today: LocalDate,
    val now: Instant,
    val currencies: List<String> = emptyList(),
    val amountText: String = "100",
    val fromHome: Boolean = true,
    val quote: RateQuote? = null,
    val history: List<RateQuote> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val refreshMessage: RefreshOutcome? = null,
) {
    val sourceCurrency: String get() = if (fromHome) HOME_CURRENCY else targetCurrency

    val resultCurrency: String get() = if (fromHome) targetCurrency else HOME_CURRENCY

    private val parsedAmount: ParsedAmount get() = parseAmount(amountText, sourceCurrency)

    val amountError: Int?
        get() = when {
            amountText.isBlank() -> null
            parsedAmount == ParsedAmount.TooManyDecimals -> R.string.error_amount_decimals
            parsedAmount !is ParsedAmount.Valid -> R.string.error_amount_invalid
            else -> null
        }

    val resultMinor: Long?
        get() {
            val amount = parsedAmount as? ParsedAmount.Valid ?: return null
            val rate = quote?.rate ?: return null
            return if (fromHome) {
                convertFromHome(amount.minor, HOME_CURRENCY, targetCurrency, rate)
            } else {
                convertToHome(amount.minor, targetCurrency, HOME_CURRENCY, rate)
            }
        }
}

// Most likely second currency for UK students.
private const val DEFAULT_TARGET = "USD"

class CurrencyViewModel(
    private val rateRepository: RateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CurrencyUiState(targetCurrency = DEFAULT_TARGET, today = LocalDate.now(), now = Instant.now()),
    )

    val uiState: StateFlow<CurrencyUiState> = _uiState.asStateFlow()

    private var rateJob: Job? = null
    private var historyJob: Job? = null

    init {
        refresh(force = false)
        viewModelScope.launch {
            rateRepository.observeCurrencies()
                .map { it - HOME_CURRENCY }
                .catch { emit(emptyList()) }
                .collect { codes -> _uiState.update { it.copy(currencies = codes) } }
        }
        watchCurrency(DEFAULT_TARGET)
    }

    fun onTargetCurrencyChange(code: String) {
        if (code == _uiState.value.targetCurrency) return
        _uiState.update { it.copy(targetCurrency = code, quote = null, history = emptyList()) }
        watchCurrency(code)
    }

    fun onAmountChange(text: String) = _uiState.update { it.copy(amountText = text) }

    fun onSwapDirection() = _uiState.update { it.copy(fromHome = !it.fromHome) }

    fun onRefresh() = refresh(force = true)

    fun onRefreshMessageShown() = _uiState.update { it.copy(refreshMessage = null) }

    // Stops watching the old currency before watching the new one.
    private fun watchCurrency(code: String) {
        rateJob?.cancel()
        historyJob?.cancel()
        rateJob = viewModelScope.launch {
            rateRepository.observeRate(code)
                .catch { emit(null) }
                .collect { quote -> _uiState.update { it.copy(quote = quote, isLoading = false, now = Instant.now()) } }
        }
        historyJob = viewModelScope.launch {
            rateRepository.observeHistory(code)
                .catch { emit(emptyList()) }
                .collect { history -> _uiState.update { it.copy(history = history) } }
        }
    }

    private fun refresh(force: Boolean) {
        val state = _uiState.value
        if (state.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val outcome = if (force) rateRepository.refresh() else rateRepository.refreshIfStale()
            // Only say "updated" when the user tapped Refresh themselves.
            var message = outcome
            if (!force && outcome == RefreshOutcome.UPDATED) message = null
            _uiState.update { it.copy(isRefreshing = false, now = Instant.now(), refreshMessage = message) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                CurrencyViewModel(container.rateRepository)
            }
        }
    }
}
