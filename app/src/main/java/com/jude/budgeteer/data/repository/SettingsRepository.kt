package com.jude.budgeteer.data.repository

import android.database.SQLException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.room.withTransaction
import com.jude.budgeteer.data.convertToHome
import com.jude.budgeteer.data.isSupportedCurrency
import com.jude.budgeteer.data.local.BudgeteerDatabase
import com.jude.budgeteer.data.local.Category
import com.jude.budgeteer.data.local.TransactionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.math.BigDecimal
import java.time.YearMonth

/** The user's budget settings. All amounts are minor units of [homeCurrency]. */
data class Settings(
    val homeCurrency: String = DEFAULT_HOME_CURRENCY,
    /** Null until the user sets a budget. */
    val monthlyBudgetMinor: Long? = null,
    /** Only categories with a limit appear here. */
    val categoryLimits: Map<Category, Long> = emptyMap(),
    /** Off until the user turns them on, which is when notification permission is requested. */
    val budgetAlertsEnabled: Boolean = false,
    val weeklySummaryEnabled: Boolean = false,
) {
    companion object {
        /** Used until the user picks another; the app was written for UK students. */
        const val DEFAULT_HOME_CURRENCY = "GBP"
    }
}

/** Outcome of [SettingsRepository.changeHomeCurrency]. */
sealed interface HomeCurrencyChange {
    /** Everything was converted and the new home currency is in effect. */
    data object Changed : HomeCurrencyChange

    /** Today's rates for the new currency could not be downloaded; nothing changed. */
    data class RatesUnavailable(val outcome: RefreshOutcome) : HomeCurrencyChange

    /** Some stored currencies have no rate against the new one; nothing changed. */
    data class MissingRates(val currencies: List<String>) : HomeCurrencyChange

    /** The database or settings file could not be written; nothing changed. */
    data object StorageError : HomeCurrencyChange
}

/**
 * Budget settings, stored with Preferences DataStore. Values are checked when read as well
 * as when written, so a corrupted or hand-edited file can't put nonsense on screen.
 */
class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
    private val database: BudgeteerDatabase,
    private val rateRepository: RateRepository,
) {
    /** Current settings; falls back to defaults if the file can't be read. */
    val settings: Flow<Settings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map(::settingsFrom)
        .distinctUntilChanged()

    /** Just the home currency, emitting only when it changes. */
    val homeCurrency: Flow<String> = settings.map { it.homeCurrency }.distinctUntilChanged()

    /** Sets the monthly budget, or clears it when [minor] is null. */
    suspend fun setMonthlyBudget(minor: Long?): Result<Unit> {
        require(minor == null || minor > 0) { "Budget must be positive" }
        return edit { prefs -> if (minor == null) prefs.remove(MONTHLY_BUDGET) else prefs[MONTHLY_BUDGET] = minor }
    }

    /** Sets the limit for [category], or removes it when [minor] is null. */
    suspend fun setCategoryLimit(category: Category, minor: Long?): Result<Unit> {
        require(minor == null || minor > 0) { "Limit must be positive" }
        val key = limitKey(category)
        return edit { prefs -> if (minor == null) prefs.remove(key) else prefs[key] = minor }
    }

    /** Turns budget alert notifications on or off. */
    suspend fun setBudgetAlertsEnabled(enabled: Boolean): Result<Unit> = edit { it[BUDGET_ALERTS] = enabled }

    /** Turns the weekly summary notification on or off. */
    suspend fun setWeeklySummaryEnabled(enabled: Boolean): Result<Unit> = edit { it[WEEKLY_SUMMARY] = enabled }

    /** Keys of budget alerts already sent (see [com.jude.budgeteer.data.alertKey]). */
    suspend fun sentAlerts(): Set<String> =
        try {
            dataStore.data.first()[SENT_ALERTS].orEmpty()
        } catch (e: IOException) {
            emptySet()
        }

    /**
     * Remembers that alerts with [keys] were sent in [month]. Keys from earlier months are
     * dropped at the same time, so the set never grows beyond one month's worth.
     */
    suspend fun recordSentAlerts(keys: Set<String>, month: YearMonth): Result<Unit> = edit { prefs ->
        val thisMonth = prefs[SENT_ALERTS].orEmpty().filter { it.startsWith("$month:") }
        prefs[SENT_ALERTS] = (thisMonth + keys).toSet()
    }

    /**
     * Switches the home currency and converts everything stored in the old one, using
     * today's rates for [newHome]. Original amounts are never changed; only the converted
     * values, rates, budget and limits are. Nothing at all changes unless every expense
     * (and the budget, if any) can be converted.
     */
    suspend fun changeHomeCurrency(newHome: String): HomeCurrencyChange {
        require(isSupportedCurrency(newHome)) { "Unsupported currency $newHome" }
        val current = settings.first()
        if (newHome == current.homeCurrency) return HomeCurrencyChange.Changed

        val outcome = rateRepository.refresh(newHome)
        if (outcome.isFailure) return HomeCurrencyChange.RatesUnavailable(outcome)
        val rates = rateRepository.latestRates(newHome)

        return try {
            // The settings write happens inside the Room transaction: if it fails, the
            // expense updates roll back too, so expenses and settings never disagree.
            database.withTransaction {
                val dao = database.transactionDao()
                val existing = dao.getAll()
                val converted = existing.map { rehome(it, newHome, rates) }
                val needsBudgetRate = current.monthlyBudgetMinor != null || current.categoryLimits.isNotEmpty()
                val oldHomeRate = rates[current.homeCurrency]?.rate
                val missing = existing.zip(converted).filter { it.second == null }.map { it.first.currencyCode } +
                    (if (needsBudgetRate && oldHomeRate == null) listOf(current.homeCurrency) else emptyList())
                if (missing.isNotEmpty()) return@withTransaction HomeCurrencyChange.MissingRates(missing.distinct())

                dao.updateAll(converted.filterNotNull())
                dataStore.edit { prefs ->
                    prefs[HOME_CURRENCY] = newHome
                    if (oldHomeRate != null) {
                        current.monthlyBudgetMinor?.let {
                            prefs[MONTHLY_BUDGET] = convertBudget(it, current.homeCurrency, newHome, oldHomeRate)
                        }
                        current.categoryLimits.forEach { (category, limit) ->
                            prefs[limitKey(category)] = convertBudget(limit, current.homeCurrency, newHome, oldHomeRate)
                        }
                    }
                }
                HomeCurrencyChange.Changed
            }
        } catch (e: SQLException) {
            HomeCurrencyChange.StorageError
        } catch (e: IOException) {
            HomeCurrencyChange.StorageError
        }
    }

    private suspend fun edit(change: (MutablePreferences) -> Unit): Result<Unit> =
        try {
            dataStore.edit(change)
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }

    internal companion object {
        val HOME_CURRENCY = stringPreferencesKey("home_currency")
        val MONTHLY_BUDGET = longPreferencesKey("monthly_budget_minor")
        val BUDGET_ALERTS = booleanPreferencesKey("budget_alerts_enabled")
        val WEEKLY_SUMMARY = booleanPreferencesKey("weekly_summary_enabled")
        val SENT_ALERTS = stringSetPreferencesKey("sent_alerts")

        fun limitKey(category: Category) = longPreferencesKey("limit_minor_${category.name}")
    }
}

/** Reads [Settings] from stored preferences, replacing anything invalid with a default. */
internal fun settingsFrom(prefs: Preferences): Settings =
    Settings(
        homeCurrency = prefs[SettingsRepository.HOME_CURRENCY]?.takeIf(::isSupportedCurrency)
            ?: Settings.DEFAULT_HOME_CURRENCY,
        monthlyBudgetMinor = prefs[SettingsRepository.MONTHLY_BUDGET]?.takeIf { it > 0 },
        categoryLimits = Category.entries
            .mapNotNull { category ->
                prefs[SettingsRepository.limitKey(category)]?.takeIf { it > 0 }?.let { category to it }
            }
            .toMap(),
        budgetAlertsEnabled = prefs[SettingsRepository.BUDGET_ALERTS] ?: false,
        weeklySummaryEnabled = prefs[SettingsRepository.WEEKLY_SUMMARY] ?: false,
    )

/**
 * [transaction] re-expressed in [newHome], or null if there is no rate for its currency.
 * An expense already in [newHome] becomes exact (rate 1), so switching to the currency an
 * expense was paid in never introduces rounding.
 */
internal fun rehome(
    transaction: TransactionEntity,
    newHome: String,
    rates: Map<String, RateQuote>,
): TransactionEntity? {
    if (transaction.currencyCode == newHome) {
        return transaction.copy(
            convertedAmountMinor = transaction.amountMinor,
            homeCurrencyCode = newHome,
            rateUsed = BigDecimal.ONE,
            rateUpdatedAt = null,
        )
    }
    val quote = rates[transaction.currencyCode] ?: return null
    return transaction.copy(
        convertedAmountMinor = convertToHome(transaction.amountMinor, transaction.currencyCode, newHome, quote.rate),
        homeCurrencyCode = newHome,
        rateUsed = quote.rate,
        rateUpdatedAt = quote.ratesFrom,
    )
}

/**
 * A budget or limit in [oldHome] expressed in [newHome]. [rate] is as quoted for the new
 * base (1 newHome = rate oldHome). The exact converted value is kept rather than rounded to
 * a whole number, as agreed; the user can tidy it in Settings. It never drops below one minor
 * unit, because zero is not a valid budget.
 */
internal fun convertBudget(minor: Long, oldHome: String, newHome: String, rate: BigDecimal): Long =
    convertToHome(minor, oldHome, newHome, rate).coerceAtLeast(1)
