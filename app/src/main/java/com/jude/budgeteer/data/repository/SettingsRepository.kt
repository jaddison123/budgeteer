package com.jude.budgeteer.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jude.budgeteer.data.local.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.YearMonth
import java.time.format.DateTimeParseException

/** The user's budget settings. All amounts are minor units of [com.jude.budgeteer.data.HOME_CURRENCY]. */
data class Settings(
    /** Null until the user sets a budget. */
    val monthlyBudgetMinor: Long? = null,
    /** Only categories with a limit appear here. */
    val categoryLimits: Map<Category, Long> = emptyMap(),
    /** Off until the user turns them on, which is when notification permission is requested. */
    val budgetAlertsEnabled: Boolean = false,
)

/**
 * Budget settings, stored with Preferences DataStore. Values are checked when read as well
 * as when written, so a corrupted or hand-edited file can't put nonsense on screen.
 */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {
    /** Current settings; falls back to defaults if the file can't be read. */
    val settings: Flow<Settings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map(::settingsFrom)
        .distinctUntilChanged()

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

    /**
     * The month the budget alert was last sent, or null if never. An unreadable file or a
     * value that isn't a valid month counts as never, so at worst one extra alert is sent.
     */
    suspend fun lastBudgetAlertMonth(): YearMonth? =
        try {
            dataStore.data.first()[LAST_ALERT_MONTH]?.let(YearMonth::parse)
        } catch (e: IOException) {
            null
        } catch (e: DateTimeParseException) {
            null
        }

    /** Remembers that the budget alert was sent in [month]. */
    suspend fun setLastBudgetAlertMonth(month: YearMonth): Result<Unit> =
        edit { it[LAST_ALERT_MONTH] = month.toString() }

    private suspend fun edit(change: (MutablePreferences) -> Unit): Result<Unit> =
        try {
            dataStore.edit(change)
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }

    internal companion object {
        val MONTHLY_BUDGET = longPreferencesKey("monthly_budget_minor")
        val BUDGET_ALERTS = booleanPreferencesKey("budget_alerts_enabled")
        val LAST_ALERT_MONTH = stringPreferencesKey("last_budget_alert_month")

        fun limitKey(category: Category) = longPreferencesKey("limit_minor_${category.name}")
    }
}

/** Reads [Settings] from stored preferences, replacing anything invalid with a default. */
internal fun settingsFrom(prefs: Preferences): Settings =
    Settings(
        monthlyBudgetMinor = prefs[SettingsRepository.MONTHLY_BUDGET]?.takeIf { it > 0 },
        categoryLimits = Category.entries
            .mapNotNull { category ->
                prefs[SettingsRepository.limitKey(category)]?.takeIf { it > 0 }?.let { category to it }
            }
            .toMap(),
        budgetAlertsEnabled = prefs[SettingsRepository.BUDGET_ALERTS] ?: false,
    )
