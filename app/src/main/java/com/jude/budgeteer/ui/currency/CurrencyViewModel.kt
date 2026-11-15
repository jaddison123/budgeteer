package com.jude.budgeteer.ui.currency

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jude.budgeteer.BudgeteerApplication
import com.jude.budgeteer.R
import com.jude.budgeteer.data.ParsedAmount
import com.jude.budgeteer.data.convertFromHome
import com.jude.budgeteer.data.convertToHome
import com.jude.budgeteer.data.parseAmount
import com.jude.budgeteer.data.repository.RateQuote
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.RefreshOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** Everything the Currency screen shows. */
data class CurrencyUiState(
    val homeCurrency: String,
    val targetCurrency: String,
    val today: LocalDate,
    /** Reference time for "Checked 5 minutes ago". */
    val now: Instant,
    val currencies: List<String> = emptyList(),
    val amountText: String = "100",
    /** True converts home to target; false converts target to home. */
    val fromHome: Boolean = true,
    val quote: RateQuote? = null,
    val history: List<RateQuote> = emptyList(),
    /** True until the first read from Room completes. */
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    /** Result of the last download, shown once as a Snackbar when it needs the user's attention. */
    val refreshMessage: RefreshOutcome? = null,
) {
    /** Currency the typed amount is in. */
    val sourceCurrency: String get() = if (fromHome) homeCurrency else targetCurrency

    /** Currency the result is in. */
    val resultCurrency: String get() = if (fromHome) targetCurrency else homeCurrency

    private val parsedAmount: ParsedAmount get() = parseAmount(amountText, sourceCurrency)

    /** Problem with the typed amount, or null. A blank field is not an error. */
    @get:StringRes
    val amountError: Int?
        get() = when {
            amountText.isBlank() -> null
            parsedAmount == ParsedAmount.TooManyDecimals -> R.string.error_amount_decimals
            parsedAmount !is ParsedAmount.Valid -> R.string.error_amount_invalid
            else -> null
        }

    /** Converted amount in minor units of [resultCurrency], or null if there is nothing to show. */
    val resultMinor: Long?
        get() {
            val amount = parsedAmount as? ParsedAmount.Valid ?: return null
            val rate = quote?.rate ?: return null
            return if (fromHome) {
                convertFromHome(amount.minor, homeCurrency, targetCurrency, rate)
            } else {
                convertToHome(amount.minor, targetCurrency, homeCurrency, rate)
            }
        }
}

/** USD is the most common second currency; EUR when USD is already home. */
private fun defaultTarget(home: String): String = if (home == "USD") "EUR" else "USD"

/** Converter, current rate and stored history for one currency against the home currency. */
@OptIn(ExperimentalCoroutinesApi::class)
class CurrencyViewModel(
    private val rateRepository: RateRepository,
    homeCurrency: Flow<String>,
    private val clock: () -> Instant = Instant::now,
    today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    // Both codes stay empty until settings load; the screen shows a spinner meanwhile.
    private val _uiState = MutableStateFlow(
        CurrencyUiState(homeCurrency = "", targetCurrency = "", today = today(), now = clock()),
    )

    /** Current screen state. */
    val uiState: StateFlow<CurrencyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            homeCurrency.collect { home ->
                _uiState.update {
                    it.copy(
                        homeCurrency = home,
                        targetCurrency = if (it.targetCurrency.isEmpty() || it.targetCurrency == home) {
                            defaultTarget(home)
                        } else {
                            it.targetCurrency
                        },
                    )
                }
                refresh(force = false)
            }
        }
        viewModelScope.launch {
            homeCurrency
                .flatMapLatest { home -> rateRepository.observeCurrencies(home).map { it - home } }
                .catch { emit(emptyList()) }
                .collect { codes -> _uiState.update { it.copy(currencies = codes) } }
        }
        viewModelScope.launch {
            _uiState.map { it.homeCurrency to it.targetCurrency }
                .filter { (home, target) -> home.isNotEmpty() && target.isNotEmpty() }
                .distinctUntilChanged()
                .flatMapLatest { (home, target) ->
                    combine(
                        rateRepository.observeRate(home, target),
                        rateRepository.observeHistory(home, target),
                        ::Pair,
                    )
                }
                .catch { emit(null to emptyList()) }
                .collect { (quote, history) ->
                    _uiState.update {
                        it.copy(quote = quote, history = history, isLoading = false, now = clock())
                    }
                }
        }
    }

    /** Changes the currency being compared with the home currency. */
    fun onTargetCurrencyChange(code: String) = _uiState.update { it.copy(targetCurrency = code) }

    /** Updates the amount to convert. */
    fun onAmountChange(text: String) = _uiState.update { it.copy(amountText = text) }

    /** Reverses the conversion direction. */
    fun onSwapDirection() = _uiState.update { it.copy(fromHome = !it.fromHome) }

    /** Refresh button: downloads rates even if the provider's next update isn't due. */
    fun onRefresh() = refresh(force = true)

    /** Called after the screen has shown [CurrencyUiState.refreshMessage]. */
    fun onRefreshMessageShown() = _uiState.update { it.copy(refreshMessage = null) }

    private fun refresh(force: Boolean) {
        val state = _uiState.value
        if (state.isRefreshing || state.homeCurrency.isEmpty()) return
        _uiState.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val outcome = rateRepository.refresh(state.homeCurrency, force)
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    now = clock(),
                    // A silent "up to date" on screen open is expected; only a tap deserves a reply.
                    refreshMessage = when {
                        outcome.isFailure -> outcome
                        force && outcome == RefreshOutcome.UP_TO_DATE -> outcome
                        else -> null
                    },
                )
            }
        }
    }

    companion object {
        /** Builds the ViewModel with the shared rate repository from the app container. */
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BudgeteerApplication).container
                CurrencyViewModel(container.rateRepository, container.settingsRepository.homeCurrency)
            }
        }
    }
}
